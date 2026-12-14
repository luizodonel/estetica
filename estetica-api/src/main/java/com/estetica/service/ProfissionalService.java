package com.estetica.service;

import com.estetica.dto.ProfissionalDTOs.*;
import com.estetica.exception.RecursoNaoEncontradoException;
import com.estetica.exception.RegraNegocioException;
import com.estetica.model.*;
import com.estetica.repository.BloqueioAgendaRepository;
import com.estetica.repository.HorarioTrabalhoRepository;
import com.estetica.repository.ProcedimentoRepository;
import com.estetica.repository.ProfissionalRepository;
import com.estetica.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProfissionalService {

    private final ProfissionalRepository profissionalRepository;
    private final HorarioTrabalhoRepository horarioTrabalhoRepository;
    private final BloqueioAgendaRepository bloqueioAgendaRepository;
    private final UsuarioRepository usuarioRepository;
    private final ProcedimentoRepository procedimentoRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantResolverService tenantResolverService;
    private final com.estetica.repository.LojistaRepository lojistaRepository;

    @Transactional(readOnly = true)
    public List<ProfissionalDTO> listarTodos() {
        ClinicaTenant tenant = tenantResolverService.getTenantDoUsuarioAutenticado();
        List<Profissional> profs = (tenant != null)
                ? profissionalRepository.findByTenantIdAndAtivoTrueOrderByNomeAsc(tenant.getId())
                : profissionalRepository.findByAtivoTrueOrderByNomeAsc();

        return profs.stream()
                .map(this::toDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProfissionalDTO> listarTodosAdmin() {
        ClinicaTenant tenant = tenantResolverService.getTenantDoUsuarioAutenticado();
        List<Profissional> profs = (tenant != null)
                ? profissionalRepository.findByTenantIdOrderByNomeAsc(tenant.getId())
                : profissionalRepository.findAll();

        return profs.stream()
                .map(this::toDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProfissionalDTO> listarHabilitados(Long procedimentoId) {
        ClinicaTenant tenant = tenantResolverService.getTenantDoUsuarioAutenticado();
        List<Profissional> profs = (tenant != null)
                ? profissionalRepository.findHabilitadosParaProcedimentoETenant(procedimentoId, tenant.getId())
                : profissionalRepository.findHabilitadosParaProcedimento(procedimentoId);

        return profs.stream()
                .map(this::toDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<HorarioTrabalhoDTO> listarJornada(Long profissionalId) {
        return horarioTrabalhoRepository.findByProfissionalId(profissionalId)
                .stream()
                .map(this::toHorarioDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProfissionalDTO obterMeuPerfil(Usuario usuario) {
        Profissional prof = profissionalRepository.findByUsuarioId(usuario.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Perfil de especialista não encontrado para o usuário logado."));
        return toDTO(prof);
    }

    @Transactional
    public ProfissionalDTO criarProfissional(CriarProfissionalRequest request) {
        String cleanPhone = request.telefoneWhatsApp().replaceAll("[^0-9]", "");
        if (cleanPhone.length() < 8) {
            throw new RegraNegocioException("Número de WhatsApp inválido.");
        }

        ClinicaTenant adminTenant = tenantResolverService.getTenantDoUsuarioAutenticado();
        Long tenantId = adminTenant != null ? adminTenant.getId() : null;
        validarLimiteProfissionaisDoPlano(adminTenant);

        boolean telExiste = (tenantId != null)
                ? usuarioRepository.existsByTenantIdAndTelefoneWhatsApp(tenantId, cleanPhone)
                : usuarioRepository.existsByTelefoneWhatsApp(cleanPhone);
        if (telExiste) {
            throw new RegraNegocioException(
                    "Já existe um especialista ou usuário cadastrado neste estabelecimento com o WhatsApp: " + cleanPhone);
        }

        String email = (request.email() != null && !request.email().isBlank())
                ? request.email().toLowerCase().trim()
                : null;

        if (email != null) {
            boolean emailExiste = (tenantId != null)
                    ? usuarioRepository.existsByTenantIdAndEmailIgnoreCase(tenantId, email)
                    : usuarioRepository.existsByEmail(email);
            if (emailExiste) {
                throw new RegraNegocioException("Já existe um usuário neste estabelecimento com o e-mail: " + email);
            }
        }

        // Senha padrão 123456 caso não informada
        String senha = (request.senha() != null && !request.senha().isBlank())
                ? request.senha().trim()
                : "123456";

        String cleanLogin = (request.login() != null && !request.login().isBlank())
                ? request.login().trim().toLowerCase()
                : null;

        if (cleanLogin == null || cleanLogin.isBlank()) {
            cleanLogin = request.nome().trim().toLowerCase().replaceAll("[^a-z0-9]", "");
        }

        if (cleanLogin != null && !cleanLogin.isBlank()) {
            boolean loginExiste = (tenantId != null)
                    ? usuarioRepository.existsByTenantIdAndLoginIgnoreCase(tenantId, cleanLogin)
                    : usuarioRepository.existsByLoginIgnoreCase(cleanLogin);
            if (loginExiste) {
                // Se já existir com esse login gerado, adiciona sufixo dos últimos 4 dígitos do telefone
                String sufixo = cleanPhone.length() >= 4 ? cleanPhone.substring(cleanPhone.length() - 4) : "1";
                cleanLogin = cleanLogin + sufixo;
            }
        }

        // Cria a conta de acesso como ROLE_PROFISSIONAL pronta para login imediato (sem bloqueio de primeiro acesso)
        Usuario usuario = Usuario.builder()
                .nome(request.nome().trim())
                .login(cleanLogin)
                .email(email)
                .telefoneWhatsApp(cleanPhone)
                .senhaHash(passwordEncoder.encode(senha))
                .role(Role.ROLE_PROFISSIONAL)
                .tenant(adminTenant)
                .primeiroAcesso(false)
                .ativo(true)
                .build();
        usuario = usuarioRepository.save(usuario);

        // Procedimentos habilitados
        Set<Procedimento> procedimentos = new HashSet<>();
        if (request.procedimentosIds() != null && !request.procedimentosIds().isEmpty()) {
            procedimentos.addAll(procedimentoRepository.findAllById(request.procedimentosIds()));
        }

        Profissional prof = Profissional.builder()
                .usuario(usuario)
                .tenant(adminTenant)
                .nome(request.nome().trim())
                .especialidade(request.especialidade())
                .bio(request.bio())
                .fotoUrl(request.fotoUrl())
                .corIdentificacao(request.corIdentificacao() != null ? request.corIdentificacao() : "#f43f5e")
                .ativo(true)
                .procedimentos(procedimentos)
                .build();

        prof = profissionalRepository.save(prof);

        // Cria jornada semanal padrão (Segunda a Sábado, 08:00 às 19:00, sem bloquear almoço por padrão)
        List<DayOfWeek> diasUteis = List.of(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
                DayOfWeek.SATURDAY);

        for (DayOfWeek dia : diasUteis) {
            HorarioTrabalho ht = HorarioTrabalho.builder()
                    .profissional(prof)
                    .diaSemana(dia)
                    .horaInicio(LocalTime.of(8, 0))
                    .horaFim(LocalTime.of(19, 0))
                    .inicioIntervalo(null)
                    .fimIntervalo(null)
                    .ativo(true)
                    .build();
            horarioTrabalhoRepository.save(ht);
        }

        return toDTO(prof);
    }

    @Transactional
    public ProfissionalDTO atualizarProfissional(Long id, CriarProfissionalRequest request) {
        Profissional prof = profissionalRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Profissional não encontrado com ID: " + id));

        tenantResolverService.validarPertenceAoTenantAtual(prof.getTenant(),
                "Acesso negado: Este especialista pertence a outro estabelecimento parceiro.");
        ClinicaTenant adminTenant = tenantResolverService.getTenantDoUsuarioAutenticado();

        prof.setNome(request.nome().trim());
        prof.setEspecialidade(request.especialidade());
        prof.setBio(request.bio());
        prof.setFotoUrl(request.fotoUrl());
        if (request.corIdentificacao() != null) {
            prof.setCorIdentificacao(request.corIdentificacao());
        }

        Long tenantId = adminTenant != null ? adminTenant.getId() : null;
        if (prof.getUsuario() != null) {
            prof.getUsuario().setNome(request.nome().trim());
            if (request.login() != null && !request.login().isBlank()) {
                String cleanLogin = request.login().trim().toLowerCase();
                boolean loginExiste = (tenantId != null)
                        ? usuarioRepository.existsByTenantIdAndLoginIgnoreCase(tenantId, cleanLogin)
                        : usuarioRepository.existsByLoginIgnoreCase(cleanLogin);
                if (!cleanLogin.equalsIgnoreCase(prof.getUsuario().getLogin()) && loginExiste) {
                    throw new RegraNegocioException("Já existe um usuário com o login: " + cleanLogin);
                }
                prof.getUsuario().setLogin(cleanLogin);
            }
            if (request.email() != null && !request.email().isBlank()) {
                String novoEmail = request.email().toLowerCase().trim();
                boolean emailExiste = (tenantId != null)
                        ? usuarioRepository.existsByTenantIdAndEmailIgnoreCase(tenantId, novoEmail)
                        : usuarioRepository.existsByEmail(novoEmail);
                if (!novoEmail.equalsIgnoreCase(prof.getUsuario().getEmail()) && emailExiste) {
                    throw new RegraNegocioException("Já existe um usuário com o e-mail: " + novoEmail);
                }
                prof.getUsuario().setEmail(novoEmail);
            }
            if (request.telefoneWhatsApp() != null && !request.telefoneWhatsApp().isBlank()) {
                String cleanPhone = request.telefoneWhatsApp().replaceAll("[^0-9]", "");
                boolean telExiste = (tenantId != null)
                        ? usuarioRepository.existsByTenantIdAndTelefoneWhatsApp(tenantId, cleanPhone)
                        : usuarioRepository.existsByTelefoneWhatsApp(cleanPhone);
                if (!cleanPhone.equals(prof.getUsuario().getTelefoneWhatsApp()) && telExiste) {
                    throw new RegraNegocioException("Já existe um usuário cadastrado com este WhatsApp: " + cleanPhone);
                }
                prof.getUsuario().setTelefoneWhatsApp(cleanPhone);
            }
            if (request.senha() != null && !request.senha().isBlank()) {
                prof.getUsuario().setSenhaHash(passwordEncoder.encode(request.senha()));
                prof.getUsuario().setPrimeiroAcesso(false);
            }
            usuarioRepository.save(prof.getUsuario());
        }

        if (request.procedimentosIds() != null) {
            prof.getProcedimentos().clear();
            prof.getProcedimentos().addAll(procedimentoRepository.findAllById(request.procedimentosIds()));
        }

        prof = profissionalRepository.save(prof);
        return toDTO(prof);
    }

    @Transactional
    public void alternarStatus(Long id) {
        Profissional prof = profissionalRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Profissional não encontrado com ID: " + id));
        tenantResolverService.validarPertenceAoTenantAtual(prof.getTenant(),
                "Acesso negado: Este especialista pertence a outro estabelecimento.");
        boolean novoStatus = !Boolean.TRUE.equals(prof.getAtivo());
        if (novoStatus) {
            validarLimiteProfissionaisDoPlano(prof.getTenant());
        }
        prof.setAtivo(novoStatus);
        if (prof.getUsuario() != null) {
            prof.getUsuario().setAtivo(novoStatus);
            usuarioRepository.save(prof.getUsuario());
        }
        profissionalRepository.save(prof);
    }

    private void validarLimiteProfissionaisDoPlano(ClinicaTenant tenant) {
        if (tenant == null || tenant.getId() == null) return;
        String slug = tenant.getSlug();
        if ("agendoou".equalsIgnoreCase(slug) || "estetica".equalsIgnoreCase(slug)) return;

        com.estetica.model.Lojista lojista = (slug != null)
                ? lojistaRepository.findBySlugIgnoreCase(slug).orElse(null)
                : null;

        String planoAtual = (lojista != null && lojista.getPlanoContratado() != null)
                ? lojista.getPlanoContratado()
                : tenant.getPlanoContratado();

        if (planoAtual == null || planoAtual.isBlank()) {
            planoAtual = "PRO";
        }

        int limite = PlanoAssinaturaService.obterLimiteProfissionais(planoAtual);
        if (limite == Integer.MAX_VALUE) return;

        long ativosAtuais = profissionalRepository.countByTenantIdAndAtivoTrue(tenant.getId());
        if (ativosAtuais >= limite) {
            String nomePlano = switch (PlanoAssinaturaService.normalizarCodigo(planoAtual)) {
                case "STARTER" -> "Studio / Starter";
                case "PRO" -> "Clínica Pro";
                default -> planoAtual;
            };
            throw new RegraNegocioException(
                    "Limite de profissionais do plano " + nomePlano + " atingido (" + limite + " ativos). " +
                    "Faça upgrade na aba Assinatura para cadastrar mais especialistas."
            );
        }
    }

    private ProfissionalDTO toDTO(Profissional p) {
        List<Long> procIds = p.getProcedimentos().stream().map(Procedimento::getId).toList();
        String login = p.getUsuario() != null ? p.getUsuario().getLogin() : null;
        String email = p.getUsuario() != null ? p.getUsuario().getEmail() : null;
        String telefone = p.getUsuario() != null ? p.getUsuario().getTelefoneWhatsApp() : null;
        return new ProfissionalDTO(
                p.getId(),
                p.getUsuario() != null ? p.getUsuario().getId() : null,
                p.getNome(),
                login,
                email,
                telefone,
                p.getEspecialidade(),
                p.getBio(),
                p.getFotoUrl(),
                p.getCorIdentificacao(),
                p.getAtivo(),
                procIds);
    }

    private HorarioTrabalhoDTO toHorarioDTO(HorarioTrabalho h) {
        return new HorarioTrabalhoDTO(
                h.getId(),
                h.getProfissional().getId(),
                h.getDiaSemana(),
                h.getHoraInicio(),
                h.getHoraFim(),
                h.getInicioIntervalo(),
                h.getFimIntervalo(),
                h.getAtivo());
    }

    // =========================================================================
    // BLOQUEIOS DE AGENDA (TRAVAR HORÁRIOS / FOLGAS)
    // =========================================================================
    @Transactional(readOnly = true)
    public List<BloqueioAgendaDTO> listarBloqueios(Long profissionalId) {
        Profissional prof = profissionalRepository.findById(profissionalId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Profissional não encontrado com ID: " + profissionalId));
        tenantResolverService.validarPertenceAoTenantAtual(prof.getTenant(),
                "Acesso negado: Este especialista pertence a outro estabelecimento.");
        return bloqueioAgendaRepository.findByProfissionalIdOrderByDataInicioDesc(profissionalId)
                .stream()
                .map(b -> new BloqueioAgendaDTO(
                        b.getId(),
                        b.getProfissional().getId(),
                        b.getDataInicio(),
                        b.getDataFim(),
                        b.getMotivo()))
                .toList();
    }

    @Transactional
    public BloqueioAgendaDTO criarBloqueio(Long profissionalId, CriarBloqueioRequest request) {
        Profissional prof = profissionalRepository.findById(profissionalId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Profissional não encontrado com ID: " + profissionalId));
        tenantResolverService.validarPertenceAoTenantAtual(prof.getTenant(),
                "Acesso negado: Este especialista pertence a outro estabelecimento.");

        if (request.dataInicio() == null || request.dataFim() == null) {
            throw new RegraNegocioException("Data de início e data de término são obrigatórias para travar a agenda.");
        }
        if (request.dataFim().isBefore(request.dataInicio())) {
            throw new RegraNegocioException("A data de término não pode ser anterior à data de início.");
        }

        BloqueioAgenda bloqueio = BloqueioAgenda.builder()
                .profissional(prof)
                .dataInicio(request.dataInicio())
                .dataFim(request.dataFim())
                .motivo(request.motivo() != null && !request.motivo().isBlank() ? request.motivo().trim()
                        : "Agenda travada / Indisponível")
                .build();

        bloqueio = bloqueioAgendaRepository.save(bloqueio);
        return new BloqueioAgendaDTO(
                bloqueio.getId(),
                prof.getId(),
                bloqueio.getDataInicio(),
                bloqueio.getDataFim(),
                bloqueio.getMotivo());
    }

    @Transactional
    public void removerBloqueio(Long bloqueioId) {
        BloqueioAgenda bloqueio = bloqueioAgendaRepository.findById(bloqueioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Bloqueio de agenda não encontrado com ID: " + bloqueioId));
        if (bloqueio.getProfissional() != null) {
            tenantResolverService.validarPertenceAoTenantAtual(bloqueio.getProfissional().getTenant(),
                    "Acesso negado: Este bloqueio pertence a outro estabelecimento.");
        }
        bloqueioAgendaRepository.delete(bloqueio);
    }

    // =========================================================================
    // CONFIGURAÇÃO DE DIAS E HORÁRIOS DE ATENDIMENTO (JORNADA)
    // =========================================================================
    @Transactional
    public List<HorarioTrabalhoDTO> salvarJornada(Long profissionalId, List<SalvarJornadaItemRequest> itens) {
        Profissional prof = profissionalRepository.findById(profissionalId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Profissional não encontrado com ID: " + profissionalId));
        tenantResolverService.validarPertenceAoTenantAtual(prof.getTenant(),
                "Acesso negado: Este especialista pertence a outro estabelecimento.");

        if (itens != null) {
            for (SalvarJornadaItemRequest item : itens) {
                HorarioTrabalho jornada = horarioTrabalhoRepository
                        .findByProfissionalIdAndDiaSemana(profissionalId, item.diaSemana())
                        .orElse(HorarioTrabalho.builder()
                                .profissional(prof)
                                .diaSemana(item.diaSemana())
                                .build());

                jornada.setHoraInicio(item.horaInicio());
                jornada.setHoraFim(item.horaFim());
                jornada.setInicioIntervalo(item.inicioIntervalo());
                jornada.setFimIntervalo(item.fimIntervalo());
                jornada.setAtivo(Boolean.TRUE.equals(item.ativo()));
                horarioTrabalhoRepository.save(jornada);
            }
        }

        return horarioTrabalhoRepository.findByProfissionalId(profissionalId)
                .stream()
                .map(this::toHorarioDTO)
                .toList();
    }
}
