package com.estetica.service;

import com.estetica.model.Agendamento;
import com.estetica.model.StatusAgendamento;
import com.estetica.repository.AgendamentoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class AgendamentoScheduler {

    private final AgendamentoRepository agendamentoRepository;
    private final NotificacaoService notificacaoService;
    private final TenantResolverService tenantResolverService;
    private final TransactionTemplate transactionTemplate;

    /**
     * Roda a cada 15 minutos procurando agendamentos nas próximas 24 horas sem lembrete enviado.
     * Importante: NÃO mantém transação JDBC aberta durante o envio HTTP/sleep para não esgotar o pool HikariCP.
     */
    @Scheduled(cron = "0 */15 * * * *")
    public void processarLembretesPreConsulta() {
        LocalDateTime agora = LocalDateTime.now(DisponibilidadeService.ZONE_BRASIL);
        LocalDateTime daqui24Horas = agora.plusHours(24);

        List<Agendamento> agendamentosParaLembrar = transactionTemplate.execute(status -> {
            status.setRollbackOnly();
            return agendamentoRepository.findAgendamentosParaLembrete(
                    List.of(StatusAgendamento.PENDENTE, StatusAgendamento.CONFIRMADO),
                    agora,
                    daqui24Horas
            );
        });

        if (agendamentosParaLembrar == null || agendamentosParaLembrar.isEmpty()) {
            return;
        }

        log.info("[SCHEDULER] Encontrados {} agendamentos elegíveis para disparo de lembrete de consulta.", agendamentosParaLembrar.size());

        for (int i = 0; i < agendamentosParaLembrar.size(); i++) {
            Agendamento a = agendamentosParaLembrar.get(i);
            try {
                if (a.getTenant() != null && !tenantResolverService.isAssinaturaTenantAtiva(a.getTenant())) {
                    continue;
                }

                // Envio HTTP executado FORA de qualquer transação de banco
                boolean enviado = notificacaoService.enviarLembretePreConsulta(a);

                if (enviado) {
                    Long agendamentoId = a.getId();
                    transactionTemplate.executeWithoutResult(tx -> agendamentoRepository.findById(agendamentoId).ifPresent(ent -> {
                        ent.setLembreteEnviado(true);
                        agendamentoRepository.save(ent);
                    }));
                } else {
                    log.warn("[SCHEDULER] Lembrete do agendamento #{} não pôde ser entregue agora; ficará elegível para nova tentativa.", a.getId());
                }

                // Delay humanizado fora da transação entre lembretes consecutivos
                if (enviado && i < agendamentosParaLembrar.size() - 1) {
                    notificacaoService.aguardarDelayHumanizado(6000, 11000);
                }
            } catch (Exception e) {
                log.error("[SCHEDULER] Erro ao processar lembrete para agendamento #{}", a.getId(), e);
            }
        }
    }
}

