package com.estetica.service;

import com.estetica.dto.DisponibilidadeDTOs.*;
import com.estetica.exception.RecursoNaoEncontradoException;
import com.estetica.model.*;
import com.estetica.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class DisponibilidadeService {

    public static final ZoneId ZONE_BRASIL = ZoneId.of("America/Sao_Paulo");

    private final ProcedimentoRepository procedimentoRepository;
    private final ProfissionalRepository profissionalRepository;
    private final HorarioTrabalhoRepository horarioTrabalhoRepository;
    private final BloqueioAgendaRepository bloqueioAgendaRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final TenantResolverService tenantResolverService;

    private static final int STEP_MINUTOS = 15; // Granularidade da grade (15 em 15 minutos)
    private static final int ANTECEDENCIA_MINIMA_MINUTOS = 0; // Permite agendar imediatamente a partir do horário atual

    @Transactional(readOnly = true)
    public DisponibilidadeResponseDTO calcularSlots(Long procedimentoId, Long profissionalId, LocalDate data) {
        return calcularSlots(procedimentoId, profissionalId, data, null);
    }

    @Transactional(readOnly = true)
    public DisponibilidadeResponseDTO calcularSlots(Long procedimentoId, Long profissionalId, LocalDate data, Integer duracaoCustomizada) {
        Procedimento procedimento = procedimentoRepository.findById(procedimentoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Procedimento não encontrado com ID: " + procedimentoId));

        int duracaoEfetiva = (duracaoCustomizada != null && duracaoCustomizada > 0)
                ? duracaoCustomizada
                : procedimento.getDuracaoMinutos();

        if (!tenantResolverService.isAssinaturaTenantAtiva(procedimento.getTenant())) {
            return new DisponibilidadeResponseDTO(data, procedimentoId, procedimento.getTitulo(), duracaoEfetiva, List.of());
        }

        LocalDate hoje = LocalDate.now(ZONE_BRASIL);
        if (data.isBefore(hoje)) {
            return new DisponibilidadeResponseDTO(data, procedimentoId, procedimento.getTitulo(), duracaoEfetiva, List.of());
        }

        List<Profissional> profissionaisAlvo;
        if (profissionalId != null && profissionalId > 0) {
            Profissional prof = profissionalRepository.findById(profissionalId)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Profissional não encontrado com ID: " + profissionalId));
            profissionaisAlvo = List.of(prof);
        } else if (procedimento.getTenant() != null) {
            profissionaisAlvo = profissionalRepository.findHabilitadosParaProcedimentoETenant(procedimentoId, procedimento.getTenant().getId());
            if (profissionaisAlvo.isEmpty()) {
                profissionaisAlvo = profissionalRepository.findByTenantIdAndAtivoTrueOrderByNomeAsc(procedimento.getTenant().getId());
            }
        } else {
            profissionaisAlvo = profissionalRepository.findHabilitadosParaProcedimento(procedimentoId);
            if (profissionaisAlvo.isEmpty()) {
                profissionaisAlvo = profissionalRepository.findByAtivoTrueOrderByNomeAsc();
            }
        }

        DayOfWeek diaSemana = data.getDayOfWeek();
        LocalDateTime inicioDia = data.atStartOfDay();
        LocalDateTime fimDia = data.atTime(23, 59, 59);
        LocalDateTime agora = LocalDateTime.now(ZONE_BRASIL);

        List<SlotDisponivelDTO> slotsDisponiveis = new ArrayList<>();
        int duracao = duracaoEfetiva;

        for (Profissional prof : profissionaisAlvo) {
            Optional<HorarioTrabalho> horarioOpt = horarioTrabalhoRepository.findByProfissionalIdAndDiaSemanaAndAtivoTrue(prof.getId(), diaSemana);
            if (horarioOpt.isEmpty()) {
                continue; // Não trabalha neste dia da semana
            }

            HorarioTrabalho jornada = horarioOpt.get();
            LocalTime horaAtual = jornada.getHoraInicio();
            LocalTime horaLimite = jornada.getHoraFim();

            // Buscar agendamentos existentes ativos do profissional no dia
            List<Agendamento> agendamentos = agendamentoRepository.findByProfissionalAndIntervalo(
                    prof.getId(),
                    inicioDia,
                    fimDia,
                    List.of(StatusAgendamento.PENDENTE, StatusAgendamento.CONFIRMADO)
            );

            // Buscar bloqueios de agenda do profissional no intervalo
            List<BloqueioAgenda> bloqueios = bloqueioAgendaRepository.findBloqueiosNoIntervalo(
                    prof.getId(),
                    inicioDia,
                    fimDia
            );

            while (!horaAtual.plusMinutes(duracao).isAfter(horaLimite)) {
                LocalTime slotInicio = horaAtual;
                LocalTime slotFim = slotInicio.plusMinutes(duracao);
                LocalDateTime slotDataHoraInicio = data.atTime(slotInicio);
                LocalDateTime slotDataHoraFim = data.atTime(slotFim);

                // Se for hoje, ignora horários que já passaram (com tolerância de 5 min para o horário atual)
                if (data.isEqual(hoje) && slotDataHoraInicio.isBefore(agora.minusMinutes(5))) {
                    horaAtual = horaAtual.plusMinutes(STEP_MINUTOS);
                    continue;
                }

                // Verifica colisão com intervalo de almoço/descanso (somente se inicioIntervalo < fimIntervalo)
                boolean colideAlmoco = false;
                if (jornada.getInicioIntervalo() != null && jornada.getFimIntervalo() != null
                        && jornada.getInicioIntervalo().isBefore(jornada.getFimIntervalo())) {
                    if (slotInicio.isBefore(jornada.getFimIntervalo()) && slotFim.isAfter(jornada.getInicioIntervalo())) {
                        colideAlmoco = true;
                    }
                }

                // Verifica colisão com agendamentos existentes
                boolean colideAgendamento = agendamentos.stream().anyMatch(a ->
                        slotDataHoraInicio.isBefore(a.getDataHoraFim()) && slotDataHoraFim.isAfter(a.getDataHoraInicio())
                );

                // Verifica colisão com bloqueios de folga/férias
                boolean colideBloqueio = bloqueios.stream().anyMatch(b ->
                        slotDataHoraInicio.isBefore(b.getDataFim()) && slotDataHoraFim.isAfter(b.getDataInicio())
                );

                if (!colideAlmoco && !colideAgendamento && !colideBloqueio) {
                    slotsDisponiveis.add(new SlotDisponivelDTO(
                            slotInicio,
                            slotFim,
                            prof.getId(),
                            prof.getNome(),
                            prof.getFotoUrl(),
                            prof.getCorIdentificacao()
                    ));
                }

                horaAtual = horaAtual.plusMinutes(STEP_MINUTOS);
            }
        }

        // Ordenar os slots cronologicamente e garantir que não existam horários duplicados na grade
        slotsDisponiveis.sort(Comparator.comparing(SlotDisponivelDTO::horarioInicio));
        Map<LocalTime, SlotDisponivelDTO> slotsUnicos = new LinkedHashMap<>();
        for (SlotDisponivelDTO s : slotsDisponiveis) {
            slotsUnicos.putIfAbsent(s.horarioInicio(), s);
        }

        return new DisponibilidadeResponseDTO(
                data,
                procedimento.getId(),
                procedimento.getTitulo(),
                duracaoEfetiva,
                new ArrayList<>(slotsUnicos.values())
        );
    }
}

