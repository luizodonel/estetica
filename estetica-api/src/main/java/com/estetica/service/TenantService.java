package com.estetica.service;

import com.estetica.config.JwtService;
import com.estetica.dto.AuthDTOs.UsuarioDTO;
import com.estetica.dto.TenantDTOs.*;
import com.estetica.exception.RecursoNaoEncontradoException;
import com.estetica.exception.RegraNegocioException;
import com.estetica.model.ClinicaTenant;
import com.estetica.model.Role;
import com.estetica.model.Usuario;
import com.estetica.repository.ClinicaTenantRepository;
import com.estetica.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantService {

    @PersistenceContext
    private EntityManager entityManager;

    private final ClinicaTenantRepository tenantRepository;
    private final UsuarioRepository usuarioRepository;
    private final com.estetica.repository.LojistaRepository lojistaRepository;
    private final com.estetica.repository.CategoriaRepository categoriaRepository;
    private final com.estetica.repository.ProcedimentoRepository procedimentoRepository;
    private final com.estetica.repository.AgendamentoRepository agendamentoRepository;
    private final com.estetica.repository.ProfissionalRepository profissionalRepository;
    private final com.estetica.repository.HorarioTrabalhoRepository horarioTrabalhoRepository;
    private final com.estetica.repository.BloqueioAgendaRepository bloqueioAgendaRepository;
    private final com.estetica.repository.HistoricoAtendimentoRepository historicoAtendimentoRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TenantResolverService tenantResolverService;
    private final AsaasService asaasService;
    private final CoolifyIntegrationService coolifyIntegrationService;
    private final ProcedimentoService procedimentoService;
    private final PlanoAssinaturaService planoAssinaturaService;
    private final CupomDescontoService cupomDescontoService;
    private final jakarta.servlet.http.HttpServletRequest httpServletRequest;

    private static final BigDecimal VALOR_ADESAO_PIX = new BigDecimal("99.90");
    private static final int DIAS_TRIAL_GRATIS = 7;

    private int mesesDoCiclo(String ciclo) {
        if ("ANUAL".equalsIgnoreCase(ciclo)) return 12;
        if ("SEMESTRAL".equalsIgnoreCase(ciclo)) return 6;
        return 1;
    }

    private int diasDoCiclo(String ciclo) {
        if ("ANUAL".equalsIgnoreCase(ciclo)) return 365;
        if ("SEMESTRAL".equalsIgnoreCase(ciclo)) return 180;
        return 30;
    }

    private BeneficioAtivoDTO montarBeneficioAtivoDTO(com.estetica.model.Lojista l, ClinicaTenant t) {
        Integer restantes = (l != null && l.getBeneficioMesesRestantes() != null)
                ? l.getBeneficioMesesRestantes()
                : (t != null ? t.getBeneficioMesesRestantes() : null);
        if (restantes == null || restantes <= 0) return null;

        String origem = (l != null && l.getBeneficioOrigem() != null) ? l.getBeneficioOrigem() : (t != null ? t.getBeneficioOrigem() : "PROMOCAO");
        String codigo = (l != null && l.getBeneficioCodigo() != null) ? l.getBeneficioCodigo() : (t != null ? t.getBeneficioCodigo() : null);
        String desc = (l != null && l.getBeneficioDescricao() != null) ? l.getBeneficioDescricao() : (t != null ? t.getBeneficioDescricao() : null);
        String plano = (l != null && l.getPlanoContratado() != null) ? l.getPlanoContratado() : (t != null && t.getPlanoContratado() != null ? t.getPlanoContratado() : "PRO");
        String ciclo = (l != null && l.getCicloContratado() != null) ? l.getCicloContratado() : (t != null && t.getCicloContratado() != null ? t.getCicloContratado() : "MENSAL");
        BigDecimal vOrig = (l != null && l.getBeneficioValorOriginal() != null) ? l.getBeneficioValorOriginal() : (t != null ? t.getBeneficioValorOriginal() : null);
        BigDecimal vPromo = (l != null && l.getBeneficioValorPromocional() != null) ? l.getBeneficioValorPromocional() : (t != null ? t.getBeneficioValorPromocional() : null);
        Integer totais = (l != null && l.getBeneficioMesesTotais() != null) ? l.getBeneficioMesesTotais() : (t != null ? t.getBeneficioMesesTotais() : restantes);
        LocalDateTime ativadoEm = (l != null && l.getBeneficioAtivadoEm() != null) ? l.getBeneficioAtivadoEm() : (t != null ? t.getBeneficioAtivadoEm() : null);

        return new BeneficioAtivoDTO(origem, codigo, desc, plano, ciclo, vOrig, vPromo, totais, restantes, ativadoEm);
    }

    private BigDecimal calcularValorComBeneficioAtivo(BeneficioAtivoDTO ben, String planoCodigo, String ciclo) {
        if (ben == null || ben.mesesRestantes() == null || ben.mesesRestantes() <= 0) return null;
        if (ben.planoCodigo() != null && !ben.planoCodigo().equalsIgnoreCase(planoCodigo)) return null;

        int mesesAlvo = mesesDoCiclo(ciclo);
        if (ben.ciclo() != null && ben.ciclo().equalsIgnoreCase(ciclo)
                && ben.mesesRestantes() >= mesesAlvo
                && ben.valorPromocional() != null && ben.valorPromocional().compareTo(BigDecimal.ZERO) > 0) {
            return ben.valorPromocional();
        }

        BigDecimal valorPadraoAlvo = planoAssinaturaService.resolverValorPadrao(planoCodigo, ciclo);
        if (ben.valorOriginal() == null || ben.valorPromocional() == null) return null;
        int mesesBase = Math.max(1, mesesDoCiclo(ben.ciclo() != null ? ben.ciclo() : "MENSAL"));
        BigDecimal descTotalBase = ben.valorOriginal().subtract(ben.valorPromocional()).max(BigDecimal.ZERO);
        BigDecimal descPorMes = descTotalBase.divide(BigDecimal.valueOf(mesesBase), 4, java.math.RoundingMode.HALF_UP);
        int mesesCobertos = Math.min(ben.mesesRestantes(), mesesAlvo);
        BigDecimal descAplicado = descPorMes.multiply(BigDecimal.valueOf(mesesCobertos)).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal res = valorPadraoAlvo.subtract(descAplicado).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal min = new BigDecimal("1.00");
        return res.compareTo(min) < 0 ? min : res;
    }

    private void gravarCheckoutSnapshot(
            com.estetica.model.Lojista lojista,
            ClinicaTenant tenant,
            String plano,
            String ciclo,
            String origem,
            String cupomCodigo,
            String descricao,
            String tipoDesconto,
            BigDecimal valorDesconto,
            BigDecimal valorOriginal,
            BigDecimal valorFinal,
            Integer mesesTotais
    ) {
        if (lojista != null) {
            lojista.setCheckoutPlano(plano);
            lojista.setCheckoutCiclo(ciclo);
            lojista.setCheckoutOrigem(origem);
            lojista.setCheckoutCupomCodigo(cupomCodigo);
            lojista.setCheckoutDescricao(descricao);
            lojista.setCheckoutTipoDesconto(tipoDesconto);
            lojista.setCheckoutValorDesconto(valorDesconto);
            lojista.setCheckoutValorOriginal(valorOriginal);
            lojista.setCheckoutValorFinal(valorFinal);
            lojista.setCheckoutMesesTotais(mesesTotais);
        }
        if (tenant != null) {
            tenant.setCheckoutPlano(plano);
            tenant.setCheckoutCiclo(ciclo);
            tenant.setCheckoutOrigem(origem);
            tenant.setCheckoutCupomCodigo(cupomCodigo);
            tenant.setCheckoutDescricao(descricao);
            tenant.setCheckoutTipoDesconto(tipoDesconto);
            tenant.setCheckoutValorDesconto(valorDesconto);
            tenant.setCheckoutValorOriginal(valorOriginal);
            tenant.setCheckoutValorFinal(valorFinal);
            tenant.setCheckoutMesesTotais(mesesTotais);
        }
    }

    private void limparCheckoutSnapshot(com.estetica.model.Lojista lojista, ClinicaTenant tenant) {
        gravarCheckoutSnapshot(lojista, tenant, null, null, null, null, null, null, null, null, null, null);
    }

    private BigDecimal obterValorInicialPadrao() {
        try {
            BigDecimal v = planoAssinaturaService.resolverValorEfetivo("PRO", "MENSAL");
            if (v != null && v.compareTo(BigDecimal.ZERO) > 0) return v;
        } catch (Exception ignored) {
        }
        return VALOR_ADESAO_PIX;
    }

    private int resolverDiasCicloDescricao(String descricao, BigDecimal valorRef) {
        String texto = descricao != null ? descricao.toUpperCase() : "";
        if (texto.contains("(ANUAL)") || texto.contains("|ANUAL")) return 365;
        if (texto.contains("(SEMESTRAL)") || texto.contains("|SEMESTRAL")) return 180;
        if (texto.contains("(MENSAL)") || texto.contains("|MENSAL")) return 30;
        return calcularDiasCiclo(valorRef);
    }

    public static BigDecimal calcularValorPlano(String plano, String ciclo) {
        String p = (plano != null ? plano.trim().toUpperCase() : "PRO");
        String c = (ciclo != null ? ciclo.trim().toUpperCase() : "MENSAL");
        return switch (p) {
            case "STARTER", "STUDIO" -> switch (c) {
                case "SEMESTRAL" -> new BigDecimal("485.00");
                case "ANUAL" -> new BigDecimal("899.00");
                default -> new BigDecimal("89.90");
            };
            case "VIP", "MULTISALAS" -> switch (c) {
                case "SEMESTRAL" -> new BigDecimal("647.00");
                case "ANUAL" -> new BigDecimal("1199.00");
                default -> new BigDecimal("119.90");
            };
            default -> switch (c) { // PRO / CLÍNICA PRO
                case "SEMESTRAL" -> new BigDecimal("539.00");
                case "ANUAL" -> new BigDecimal("999.00");
                default -> new BigDecimal("99.90");
            };
        };
    }

    public static int calcularDiasCiclo(BigDecimal valorPago) {
        if (valorPago == null) return 30;
        if (valorPago.compareTo(new BigDecimal("800.00")) >= 0) {
            return 365; // Plano Anual
        }
        if (valorPago.compareTo(new BigDecimal("400.00")) >= 0) {
            return 180; // Plano Semestral
        }
        return 30; // Plano Mensal
    }

    private static final Set<String> SLUGS_RESERVADOS = Set.of(
            "admin", "api", "www", "app", "dashboard", "mail", "portal", "estetica", "agendoou", "teste"
    );

    @Transactional
    public CadastroLojistaResponse cadastrarLojista(CadastroLojistaRequest request) {
        // 0. Validação de aceite dos Termos de Uso e Política de Privacidade (LGPD)
        if (!Boolean.TRUE.equals(request.aceiteTermos())) {
            throw new RegraNegocioException("É obrigatório ler e aceitar os Termos de Uso e a Política de Privacidade (LGPD) para criar sua conta.");
        }

        String cleanSlug = normalizarSlug(request.slug());

        if (cleanSlug.length() < 3) {
            throw new RegraNegocioException("O link exclusivo deve ter pelo menos 3 caracteres.");
        }

        if (SLUGS_RESERVADOS.contains(cleanSlug)) {
            throw new RegraNegocioException("Este link exclusivo é reservado pelo sistema. Por favor, escolha outro.");
        }

        String linkPersonalizado = "https://" + cleanSlug + ".agendoousistemas.com.br/";
        String linkLogin = "https://" + cleanSlug + ".agendoousistemas.com.br/login";

        // 1. VALIDAÇÃO ESTRITA DE LINK E SUBDOMÍNIO ÚNICO (Não pode existir 2 iguais)
        if (tenantRepository.existsBySlugIgnoreCase(cleanSlug)
                || lojistaRepository.existsBySlugIgnoreCase(cleanSlug)
                || tenantRepository.existsByLinkPersonalizadoIgnoreCase(linkPersonalizado)) {
            throw new RegraNegocioException("O link exclusivo " + linkPersonalizado + " já está em uso por outro estabelecimento. Cada empresa possui um link único.");
        }

        // 2. VALIDAÇÃO DE NOME DE EMPRESA ÚNICO
        String nomeEmpresaLimpo = request.nomeEmpresa().trim();
        if (tenantRepository.existsByNomeEmpresaIgnoreCase(nomeEmpresaLimpo) || lojistaRepository.existsByNomeEmpresaIgnoreCase(nomeEmpresaLimpo)) {
            throw new RegraNegocioException("A empresa '" + nomeEmpresaLimpo + "' já possui um cadastro no sistema. Caso seu período de teste tenha expirado, acesse seu link exclusivo para renovar sua assinatura.");
        }

        // 3. VALIDAÇÃO ANTI-ABUSO DE TRIAL: E-MAIL ÚNICO
        String email = request.email().toLowerCase().trim();
        if (usuarioRepository.existsByEmail(email) || lojistaRepository.existsByEmailIgnoreCase(email)) {
            throw new RegraNegocioException("Este e-mail (" + email + ") já utilizou o período de teste grátis. Faça login no link da sua empresa para renovar sua assinatura.");
        }

        // 4. VALIDAÇÃO ANTI-ABUSO DE TRIAL: WHATSAPP ÚNICO (Normaliza com e sem 9º dígito para evitar burla)
        String telefoneLimpo = request.telefoneWhatsApp().replaceAll("[^0-9]", "");
        if (telefoneLimpo.length() < 10) {
            throw new RegraNegocioException("Informe um número de WhatsApp válido com DDD.");
        }
        String telefoneAlternativo = obterVariacaoNonoDigito(telefoneLimpo);
        if (lojistaRepository.existsByTelefoneWhatsApp(telefoneLimpo)
                || tenantRepository.existsByTelefoneWhatsApp(telefoneLimpo)
                || (telefoneAlternativo != null && (lojistaRepository.existsByTelefoneWhatsApp(telefoneAlternativo) || tenantRepository.existsByTelefoneWhatsApp(telefoneAlternativo)))) {
            throw new RegraNegocioException("Este número de WhatsApp já utilizou o período de 7 dias de teste grátis em outra conta. Acesse sua conta existente para ativar seu plano.");
        }

        // 5. VALIDAÇÃO ANTI-ABUSO DE TRIAL: CPF / CNPJ ÚNICO (com validação matemática de dígitos verificadores)
        String cpfCnpjLimpo = request.cpfCnpj() != null ? request.cpfCnpj().replaceAll("[^0-9]", "") : "";
        if (cpfCnpjLimpo.isBlank() || (!isValidCpf(cpfCnpjLimpo) && !isValidCnpj(cpfCnpjLimpo))) {
            throw new RegraNegocioException("Informe um CPF ou CNPJ válido do responsável/empresa para liberar os 7 dias de teste grátis.");
        }
        if (lojistaRepository.existsByCpfCnpj(cpfCnpjLimpo)) {
            throw new RegraNegocioException("Este CPF/CNPJ já utilizou o benefício único de 7 dias de teste grátis. Faça login no seu painel para assinar um plano.");
        }

        // 6. VALIDAÇÃO ANTI-ABUSO DE TRIAL: DISPOSITIVO (FINGERPRINT) E IP DO CLIENTE
        String deviceFp = (request.deviceFingerprint() != null && !request.deviceFingerprint().isBlank())
                ? request.deviceFingerprint().trim()
                : null;
        if (deviceFp != null && lojistaRepository.existsByDeviceFingerprint(deviceFp)) {
            throw new RegraNegocioException("Identificamos que este dispositivo já utilizou o período de 7 dias de teste grátis anteriormente. O teste gratuito é limitado a 1 vez por empresa/pessoa. Acesse sua conta para ativar seu plano.");
        }

        String clientIp = extrairIpCliente();
        if (clientIp != null && !isIpLocal(clientIp) && lojistaRepository.existsByIpCadastro(clientIp)) {
            throw new RegraNegocioException("Já existe uma conta de avaliação gratuita criada a partir desta conexão/rede. O período de 7 dias grátis é permitido apenas uma única vez por lojista.");
        }

        // 7. Validação do Usuário / Login de Administrador (campo livre)
        String customLogin = (request.usuarioLogin() != null && !request.usuarioLogin().isBlank())
                ? request.usuarioLogin().trim().toLowerCase()
                : null;

        if (customLogin != null) {
            if (usuarioRepository.existsByLoginIgnoreCase(customLogin) || lojistaRepository.existsByLoginIgnoreCase(customLogin)) {
                throw new RegraNegocioException("O nome de usuário '" + customLogin + "' já está em uso. Por favor, escolha outro.");
            }
        }

        String corPrimaria = (request.corPrimaria() != null && !request.corPrimaria().isBlank())
                ? request.corPrimaria().trim() : "#e11d48";
        String corSecundaria = (request.corSecundaria() != null && !request.corSecundaria().isBlank())
                ? request.corSecundaria().trim() : "#f43f5e";

        com.estetica.model.SetorAtuacao setorAtuacao = com.estetica.model.SetorAtuacao.CLINICA_ESTETICA;
        if (request.setor() != null && !request.setor().isBlank()) {
            try {
                setorAtuacao = com.estetica.model.SetorAtuacao.valueOf(request.setor().trim().toUpperCase());
            } catch (Exception ignored) {
                setorAtuacao = com.estetica.model.SetorAtuacao.CLINICA_ESTETICA;
            }
        }

        LocalDateTime agora = LocalDateTime.now();
        LocalDateTime vencimentoTrial = agora.plusDays(DIAS_TRIAL_GRATIS);

        BigDecimal valorInicial = obterValorInicialPadrao();

        // 1. Salva o Lojista já ATIVO em período de TESTE GRÁTIS (Trial único de 7 dias blindado por CPF/CNPJ, WhatsApp, Email, IP e Fingerprint)
        com.estetica.model.Lojista lojista = com.estetica.model.Lojista.builder()
                .nomeEmpresa(nomeEmpresaLimpo)
                .setor(setorAtuacao)
                .slug(cleanSlug)
                .linkPersonalizado(linkPersonalizado)
                .linkLogin(linkLogin)
                .nomeResponsavel(request.nomeResponsavel().trim())
                .login(customLogin)
                .email(email)
                .telefoneWhatsApp(telefoneLimpo)
                .cpfCnpj(cpfCnpjLimpo)
                .ipCadastro(clientIp)
                .deviceFingerprint(deviceFp)
                .senhaHash(passwordEncoder.encode(request.senha()))
                .logoUrl(request.logoUrl() != null && !request.logoUrl().isBlank() ? request.logoUrl().trim() : null)
                .corPrimaria(corPrimaria)
                .corSecundaria(corSecundaria)
                .statusPagamento("TRIAL")
                .valorAdesao(valorInicial)
                .dataVencimento(vencimentoTrial)
                .termosAceitosEm(agora)
                .versaoTermos("2026.1")
                .ativo(true)
                .build();
        lojista = lojistaRepository.save(lojista);

        // 2. Salva o Estabelecimento / Tenant da Loja já ativo com Trial de 7 dias
        ClinicaTenant tenant = ClinicaTenant.builder()
                .nomeEmpresa(nomeEmpresaLimpo)
                .setor(setorAtuacao)
                .slug(cleanSlug)
                .linkPersonalizado(linkPersonalizado)
                .logoUrl(request.logoUrl() != null && !request.logoUrl().isBlank() ? request.logoUrl().trim() : null)
                .corPrimaria(corPrimaria)
                .corSecundaria(corSecundaria)
                .lojista(lojista)
                .telefoneWhatsApp(telefoneLimpo)
                .cpfCnpj(cpfCnpjLimpo)
                .ipCadastro(clientIp)
                .deviceFingerprint(deviceFp)
                .statusPagamento("TRIAL")
                .valorAdesao(valorInicial)
                .dataVencimento(vencimentoTrial)
                .termosAceitosEm(agora)
                .versaoTermos("2026.1")
                .ativo(true)
                .build();
        tenant = tenantRepository.save(tenant);

        // 3. Inicializa o catálogo completo do nicho (categorias e procedimentos) imediatamente
        try {
            procedimentoService.inicializarCategoriasPadraoParaTenant(tenant, setorAtuacao);
            inicializarProfissionalPadraoParaTenant(tenant, lojista);
        } catch (Exception ex) {
            log.warn("[TenantService] Nota ao inicializar catálogo/profissional padrão do trial: {}", ex.getMessage());
        }

        // 4. Provisiona subdomínio no Coolify imediatamente para que o link exclusivo já funcione no Trial
        try {
            coolifyIntegrationService.adicionarDominioLojista(cleanSlug);
        } catch (Exception ex) {
            log.warn("[TenantService] Nota ao provisionar domínio Coolify no trial: {}", ex.getMessage());
        }

        // 5. Emite token JWT imediatamente para login automático (Product-Led Growth)
        String token = jwtService.gerarToken(lojista);

        UsuarioDTO lojistaDTO = new UsuarioDTO(
                lojista.getId(),
                lojista.getNomeResponsavel(),
                lojista.getEmail(),
                lojista.getTelefoneWhatsApp(),
                Role.ROLE_ADMIN,
                true,
                false
        );
        TenantPublicDTO tenantDTO = toPublicDTO(tenant);

        return new CadastroLojistaResponse(
                null,
                null,
                null,
                VALOR_ADESAO_PIX,
                "TRIAL",
                linkPersonalizado,
                tenantDTO,
                lojistaDTO,
                token
        );
    }

    private void inicializarProfissionalPadraoParaTenant(ClinicaTenant tenant, com.estetica.model.Lojista lojista) {
        if (tenant == null || !profissionalRepository.findByTenantIdOrderByNomeAsc(tenant.getId()).isEmpty()) {
            return;
        }

        List<com.estetica.model.Procedimento> procs = procedimentoRepository.findByTenantIdOrderByTituloAsc(tenant.getId());
        java.util.Set<com.estetica.model.Procedimento> procedimentosSet = new java.util.HashSet<>(procs);

        String nomeProf = (lojista != null && lojista.getNomeResponsavel() != null && !lojista.getNomeResponsavel().isBlank())
                ? lojista.getNomeResponsavel().trim()
                : "Especialista Principal";

        com.estetica.model.Profissional prof = com.estetica.model.Profissional.builder()
                .tenant(tenant)
                .nome(nomeProf)
                .especialidade("Especialista Responsável")
                .bio("Atendimento especializado em " + tenant.getNomeEmpresa())
                .corIdentificacao("#e11d48")
                .ativo(true)
                .procedimentos(procedimentosSet)
                .build();
        prof = profissionalRepository.save(prof);

        for (java.time.DayOfWeek dia : java.time.DayOfWeek.values()) {
            if (dia == java.time.DayOfWeek.SUNDAY) continue;
            com.estetica.model.HorarioTrabalho ht = com.estetica.model.HorarioTrabalho.builder()
                    .profissional(prof)
                    .diaSemana(dia)
                    .horaInicio(java.time.LocalTime.of(8, 0))
                    .horaFim(java.time.LocalTime.of(19, 0))
                    .inicioIntervalo(null)
                    .fimIntervalo(null)
                    .ativo(true)
                    .build();
            horarioTrabalhoRepository.save(ht);
        }
        log.info("[TenantService] Profissional padrão '{}' e horários de atendimento inicializados para o tenant {}", nomeProf, tenant.getSlug());
    }

    /**
     * Consulta o status do pagamento no Asaas.
     * Se aprovado, libera o acesso imediatamente e gera o token de autenticação.
     */
    @Transactional
    public StatusPagamentoResponse verificarStatusPagamento(String paymentId) {
        if (paymentId == null || paymentId.isBlank()) {
            throw new RegraNegocioException("ID de pagamento não informado.");
        }

        AsaasService.AsaasPaymentStatus asaasStatus = asaasService.consultarStatusPagamento(paymentId);
        boolean aprovado = asaasStatus.aprovado();

        com.estetica.model.Lojista lojista = localizarLojistaPorAsaas(asaasStatus.paymentId(), asaasStatus.subscriptionId(), asaasStatus.externalReference());
        ClinicaTenant tenant = localizarTenantPorAsaas(asaasStatus.paymentId(), asaasStatus.subscriptionId(), asaasStatus.externalReference(), lojista);
        if (lojista == null && tenant != null && tenant.getSlug() != null) {
            lojista = lojistaRepository.findBySlugIgnoreCase(tenant.getSlug()).orElse(null);
        }

        if (tenant == null && lojista == null) {
            log.warn("[TenantService] Lojista e Tenant não localizados para o pagamento Asaas {}", paymentId);
            return new StatusPagamentoResponse(asaasStatus.status(), false, null, null, null, null, null);
        }

        String link = tenant != null ? tenant.getLinkPersonalizado() : lojista.getLinkPersonalizado();
        String slug = tenant != null ? tenant.getSlug() : lojista.getSlug();

        if (aprovado) {
            efetivarPagamentoAprovado(lojista, tenant, asaasStatus.paymentId(), asaasStatus.valor(), null, asaasStatus.description());
            if (tenant != null) {
                tenant = tenantRepository.findById(tenant.getId()).orElse(tenant);
            }
            if (lojista != null) {
                lojista = lojistaRepository.findById(lojista.getId()).orElse(lojista);
            }

            // Por segurança, nunca emitir token JWT administrativo em endpoint público.
            // O cliente já autenticado permanece logado, e quem estava na tela de login refaz login com sua senha.
            return new StatusPagamentoResponse(
                    "approved",
                    true,
                    null,
                    link,
                    slug,
                    tenant != null ? toPublicDTO(tenant) : null,
                    null
            );
        }

        return new StatusPagamentoResponse(
                asaasStatus.status(),
                false,
                null,
                link,
                slug,
                tenant != null ? toPublicDTO(tenant) : null,
                null
        );
    }

    /**
     * Webhook oficial do Asaas (POST /api/v1/onboarding/webhook-asaas).
     * Isolado por externalReference (AGENDOOU|...) para conviver com outros sistemas na mesma conta Asaas.
     */
    @Transactional
    public boolean processarWebhookAsaas(String tokenHeader, AsaasWebhookPayload payload) {
        if (!asaasService.isWebhookTokenValido(tokenHeader)) {
            throw new RegraNegocioException("Token de autenticação do webhook Asaas inválido.");
        }
        if (payload == null || payload.event() == null || payload.payment() == null) {
            return false;
        }

        AsaasWebhookPayment pay = payload.payment();
        String extRef = pay.externalReference();
        // Ignora eventos de outros sistemas que compartilham a conta Asaas (ex: FreelaConnect FC|...)
        if (extRef != null && !extRef.isBlank()
                && !extRef.startsWith("AGENDOOU|")
                && !extRef.startsWith("LOJISTA-")
                && !extRef.startsWith("TENANT-")) {
            return false;
        }

        com.estetica.model.Lojista lojista = localizarLojistaPorAsaas(pay.id(), pay.subscription(), extRef);
        ClinicaTenant tenant = localizarTenantPorAsaas(pay.id(), pay.subscription(), extRef, lojista);
        if (lojista == null && tenant != null && tenant.getSlug() != null) {
            lojista = lojistaRepository.findBySlugIgnoreCase(tenant.getSlug()).orElse(null);
        }

        if (lojista == null && tenant == null) {
            log.info("[ASAAS WEBHOOK] Evento {} ignorado (cobrança {} não pertence ao Agendoou).", payload.event(), pay.id());
            return false;
        }

        String evento = payload.event().toUpperCase();
        if ("PAYMENT_CONFIRMED".equals(evento) || "PAYMENT_RECEIVED".equals(evento)) {
            efetivarPagamentoAprovado(lojista, tenant, pay.id(), pay.value(), null,
                    (pay.description() != null ? pay.description() : "") + " " + (extRef != null ? extRef : ""));
            return true;
        }

        if ("PAYMENT_REFUNDED".equals(evento)
                || "PAYMENT_CHARGEBACK_REQUESTED".equals(evento)
                || "PAYMENT_CHARGEBACK_DISPUTE".equals(evento)) {
            LocalDateTime agora = LocalDateTime.now();
            log.warn("[ASAAS WEBHOOK] Evento de estorno/chargeback {} recebido para pagamento {} (lojista={}). Suspendendo acesso.",
                    evento, pay.id(), lojista != null ? lojista.getSlug() : tenant.getSlug());
            if (lojista != null) {
                lojista.setStatusPagamento("ESTORNADO");
                lojista.setAtivo(false);
                lojista.setDataVencimento(agora);
                lojista.setAsaasSubscriptionId(null);
                lojistaRepository.save(lojista);
            }
            if (tenant != null) {
                tenant.setStatusPagamento("ESTORNADO");
                tenant.setAtivo(false);
                tenant.setDataVencimento(agora);
                tenant.setAsaasSubscriptionId(null);
                tenantRepository.save(tenant);
            }
            return true;
        }

        if ("PAYMENT_OVERDUE".equals(evento)) {
            LocalDateTime agora = LocalDateTime.now();
            log.warn("[ASAAS WEBHOOK] Pagamento vencido (PAYMENT_OVERDUE) {} para lojista={}.",
                    pay.id(), lojista != null ? lojista.getSlug() : tenant.getSlug());
            if (lojista != null && (lojista.getDataVencimento() == null || agora.isAfter(lojista.getDataVencimento()))) {
                lojista.setStatusPagamento("VENCIDA");
                lojistaRepository.save(lojista);
            }
            if (tenant != null && (tenant.getDataVencimento() == null || agora.isAfter(tenant.getDataVencimento()))) {
                tenant.setStatusPagamento("VENCIDA");
                tenantRepository.save(tenant);
            }
            return true;
        }

        if ("SUBSCRIPTION_DELETED".equals(evento) || "SUBSCRIPTION_INACTIVATED".equals(evento)) {
            LocalDateTime agora = LocalDateTime.now();
            log.info("[ASAAS WEBHOOK] Recorrência cancelada ({}) para lojista={}.",
                    evento, lojista != null ? lojista.getSlug() : tenant.getSlug());
            if (lojista != null) {
                lojista.setAsaasSubscriptionId(null);
                lojista.setStatusPagamento("CANCELADA");
                if (lojista.getCancelamentoSolicitadoEm() == null) {
                    lojista.setCancelamentoSolicitadoEm(agora);
                }
                lojistaRepository.save(lojista);
            }
            if (tenant != null) {
                tenant.setAsaasSubscriptionId(null);
                tenant.setStatusPagamento("CANCELADA");
                if (tenant.getCancelamentoSolicitadoEm() == null) {
                    tenant.setCancelamentoSolicitadoEm(agora);
                }
                tenantRepository.save(tenant);
            }
            return true;
        }

        log.info("[ASAAS WEBHOOK] Evento informativo {} registrado para pagamento {} (lojista={}).",
                evento, pay.id(), lojista != null ? lojista.getSlug() : tenant.getSlug());
        return true;
    }

    private com.estetica.model.Lojista localizarLojistaPorAsaas(String paymentId, String subscriptionId, String extRef) {
        if (paymentId != null && !paymentId.isBlank()) {
            var opt = lojistaRepository.findByQualquerPaymentId(paymentId);
            if (opt.isPresent()) return opt.get();
        }
        if (subscriptionId != null && !subscriptionId.isBlank()) {
            var opt = lojistaRepository.findByQualquerPaymentId(subscriptionId);
            if (opt.isPresent()) return opt.get();
        }
        if (extRef != null && !extRef.isBlank()) {
            String target = extRef.startsWith("AGENDOOU|") ? extRef.split("\\|")[1] : extRef;
            try {
                if (target.startsWith("LOJISTA-")) {
                    Long lid = Long.parseLong(target.replace("LOJISTA-", "").trim());
                    return lojistaRepository.findById(lid).orElse(null);
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private ClinicaTenant localizarTenantPorAsaas(String paymentId, String subscriptionId, String extRef, com.estetica.model.Lojista lojista) {
        if (lojista != null && lojista.getSlug() != null) {
            var opt = tenantRepository.findBySlugIgnoreCase(lojista.getSlug());
            if (opt.isPresent()) return opt.get();
        }
        if (paymentId != null && !paymentId.isBlank()) {
            var opt = tenantRepository.findByQualquerPaymentId(paymentId);
            if (opt.isPresent()) return opt.get();
        }
        if (subscriptionId != null && !subscriptionId.isBlank()) {
            var opt = tenantRepository.findByQualquerPaymentId(subscriptionId);
            if (opt.isPresent()) return opt.get();
        }
        if (extRef != null && !extRef.isBlank()) {
            String target = extRef.startsWith("AGENDOOU|") ? extRef.split("\\|")[1] : extRef;
            try {
                if (target.startsWith("TENANT-")) {
                    Long tid = Long.parseLong(target.replace("TENANT-", "").trim());
                    return tenantRepository.findById(tid).orElse(null);
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private LocalDateTime efetivarPagamentoAprovado(
            com.estetica.model.Lojista lojista,
            ClinicaTenant tenant,
            String paymentId,
            BigDecimal valorPago,
            String cicloExplicito,
            String descricaoRef) {
        LocalDateTime agora = LocalDateTime.now();
        boolean ehRenovacao = (lojista != null && paymentId != null && paymentId.equals(lojista.getRenovacaoPaymentId()))
                || (tenant != null && paymentId != null && paymentId.equals(tenant.getRenovacaoPaymentId()));

        boolean jaProcessado = (lojista != null && paymentId != null && paymentId.equals(lojista.getUltimoPaymentIdAprovado()))
                || (tenant != null && paymentId != null && paymentId.equals(tenant.getUltimoPaymentIdAprovado()));

        if (jaProcessado) {
            log.debug("[TenantService] Pagamento {} já havia sido creditado anteriormente (idempotência).", paymentId);
            return lojista != null ? lojista.getDataVencimento() : (tenant != null ? tenant.getDataVencimento() : agora.plusDays(30));
        }

        boolean eraInativo = (tenant != null && !Boolean.TRUE.equals(tenant.getAtivo()))
                || (lojista != null && !Boolean.TRUE.equals(lojista.getAtivo()));

        LocalDateTime baseDate = agora;
        LocalDateTime vencimentoAtual = lojista != null ? lojista.getDataVencimento() : (tenant != null ? tenant.getDataVencimento() : null);
        if (vencimentoAtual != null && vencimentoAtual.isAfter(agora)) {
            baseDate = vencimentoAtual;
        }

        BigDecimal valorRef = (valorPago != null && valorPago.compareTo(BigDecimal.ZERO) > 0)
                ? valorPago
                : ((lojista != null && lojista.getValorAdesao() != null)
                        ? lojista.getValorAdesao()
                        : (tenant != null && tenant.getValorAdesao() != null ? tenant.getValorAdesao() : VALOR_ADESAO_PIX));

        String checkoutCiclo = cicloExplicito != null && !cicloExplicito.isBlank()
                ? cicloExplicito
                : ((lojista != null && lojista.getCheckoutCiclo() != null)
                        ? lojista.getCheckoutCiclo()
                        : (tenant != null ? tenant.getCheckoutCiclo() : null));
        int diasAdicionar = (checkoutCiclo != null && !checkoutCiclo.isBlank())
                ? diasDoCiclo(checkoutCiclo)
                : resolverDiasCicloDescricao(descricaoRef, valorRef);
        int mesesConsumidos = diasAdicionar >= 360 ? 12 : (diasAdicionar >= 175 ? 6 : 1);
        LocalDateTime novaDataVencimento = baseDate.plusDays(diasAdicionar);

        processarBeneficioPosPagamento(lojista, tenant, agora, valorRef, mesesConsumidos);
        limparCheckoutSnapshot(lojista, tenant);

        String slug = tenant != null ? tenant.getSlug() : (lojista != null ? lojista.getSlug() : null);

        if (tenant != null) {
            log.info("[TenantService] Pagamento Asaas {} aprovado para a loja: {}. Novo vencimento: {}", paymentId, tenant.getNomeEmpresa(), novaDataVencimento);
            tenant.setAtivo(true);
            tenant.setStatusPagamento("APROVADO");
            tenant.setDataPagamento(agora);
            tenant.setDataVencimento(novaDataVencimento);
            tenant.setUltimoPaymentIdAprovado(paymentId);
            if (ehRenovacao) {
                tenant.setRenovacaoPaymentId(null);
                tenant.setRenovacaoPixCopiaCola(null);
                tenant.setRenovacaoPixQrCodeBase64(null);
                tenant.setRenovacaoCriadaEm(null);
            }
            tenant = tenantRepository.save(tenant);

            if (eraInativo && categoriaRepository.findByTenantIdOrderByOrdemExibicaoAsc(tenant.getId()).isEmpty()) {
                com.estetica.model.SetorAtuacao setorAtivo = tenant.getSetor() != null ? tenant.getSetor() : com.estetica.model.SetorAtuacao.CLINICA_ESTETICA;
                procedimentoService.inicializarCategoriasPadraoParaTenant(tenant, setorAtivo);
            }
        }

        if (lojista != null) {
            log.info("[TenantService] Pagamento Asaas {} aprovado para o lojista: {}. Novo vencimento: {}", paymentId, lojista.getNomeEmpresa(), novaDataVencimento);
            lojista.setAtivo(true);
            lojista.setStatusPagamento("APROVADO");
            lojista.setDataPagamento(agora);
            lojista.setDataVencimento(novaDataVencimento);
            lojista.setUltimoPaymentIdAprovado(paymentId);
            if (ehRenovacao) {
                lojista.setRenovacaoPaymentId(null);
                lojista.setRenovacaoPixCopiaCola(null);
                lojista.setRenovacaoPixQrCodeBase64(null);
                lojista.setRenovacaoCriadaEm(null);
            }
            lojistaRepository.save(lojista);
        }

        if (eraInativo && slug != null) {
            coolifyIntegrationService.adicionarDominioLojista(slug);
        }

        return novaDataVencimento;
    }

    @Transactional(readOnly = true)
    public TenantPublicDTO buscarPorSlug(String slug) {
        String cleanSlug = normalizarSlug(slug);
        if ("estetica".equalsIgnoreCase(cleanSlug) || "agendoou".equalsIgnoreCase(cleanSlug)) {
            ClinicaTenant master = tenantRepository.findBySlugIgnoreCase("agendoou")
                    .or(() -> tenantRepository.findBySlugIgnoreCase("estetica"))
                    .or(() -> tenantRepository.findAll().stream().findFirst())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Estabelecimento principal não encontrado."));
            return toPublicDTO(master);
        }
        ClinicaTenant tenant = tenantRepository.findBySlugIgnoreCase(cleanSlug)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estabelecimento não encontrado com o link: " + slug));
        return toPublicDTO(tenant);
    }

    @Transactional(readOnly = true)
    public boolean verificarDisponibilidadeSlug(String slug) {
        String cleanSlug = normalizarSlug(slug);
        if (cleanSlug.length() < 3 || SLUGS_RESERVADOS.contains(cleanSlug)) {
            return false;
        }
        String linkCandidato = "https://" + cleanSlug + ".agendoousistemas.com.br/";
        return !tenantRepository.existsBySlugIgnoreCase(cleanSlug)
                && !lojistaRepository.existsBySlugIgnoreCase(cleanSlug)
                && !tenantRepository.existsByLinkPersonalizadoIgnoreCase(linkCandidato);
    }

    private String obterVariacaoNonoDigito(String fone) {
        if (fone == null) return null;
        if (fone.length() == 11 && fone.charAt(2) == '9') {
            return fone.substring(0, 2) + fone.substring(3);
        }
        if (fone.length() == 10) {
            return fone.substring(0, 2) + "9" + fone.substring(2);
        }
        return null;
    }

    private String extrairIpCliente() {
        if (httpServletRequest == null) return null;
        String xff = httpServletRequest.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = httpServletRequest.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return httpServletRequest.getRemoteAddr();
    }

    private boolean isIpLocal(String ip) {
        if (ip == null) return true;
        return ip.equals("127.0.0.1") || ip.equals("0:0:0:0:0:0:0:1") || ip.equals("::1") || ip.startsWith("172.") || ip.startsWith("10.") || ip.startsWith("192.168.");
    }

    public static boolean isValidCpf(String cpf) {
        if (cpf == null || cpf.length() != 11 || cpf.chars().distinct().count() == 1) return false;
        try {
            int d1 = 0, d2 = 0;
            for (int i = 0; i < 9; i++) {
                int digito = cpf.charAt(i) - '0';
                d1 += digito * (10 - i);
                d2 += digito * (11 - i);
            }
            int resto1 = (d1 * 10) % 11;
            if (resto1 == 10) resto1 = 0;
            if (resto1 != (cpf.charAt(9) - '0')) return false;

            d2 += resto1 * 2;
            int resto2 = (d2 * 10) % 11;
            if (resto2 == 10) resto2 = 0;
            return resto2 == (cpf.charAt(10) - '0');
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isValidCnpj(String cnpj) {
        if (cnpj == null || cnpj.length() != 14 || cnpj.chars().distinct().count() == 1) return false;
        try {
            int[] peso1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
            int[] peso2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
            int soma1 = 0, soma2 = 0;
            for (int i = 0; i < 12; i++) {
                int dig = cnpj.charAt(i) - '0';
                soma1 += dig * peso1[i];
                soma2 += dig * peso2[i];
            }
            int r1 = soma1 % 11;
            int d1 = (r1 < 2) ? 0 : 11 - r1;
            if (d1 != (cnpj.charAt(12) - '0')) return false;

            soma2 += d1 * peso2[12];
            int r2 = soma2 % 11;
            int d2 = (r2 < 2) ? 0 : 11 - r2;
            return d2 == (cnpj.charAt(13) - '0');
        } catch (Exception e) {
            return false;
        }
    }

    private String normalizarSlug(String slug) {
        if (slug == null) return "";
        return slug.toLowerCase().trim()
                .replace("https://", "")
                .replace("http://", "")
                .replace(".agendoousistemas.com.br", "")
                .replace(".logistadigital.com.br", "")
                .replaceAll("[^a-z0-9-]", "");
    }

    public TenantPublicDTO toDTO(ClinicaTenant t) {
        return toPublicDTO(t);
    }

    private String getBannerTagPadrao(com.estetica.model.SetorAtuacao setor) {
        if (setor == null) return "✨ Cuidado & Alta Tecnologia";
        return switch (setor) {
            case ESTUDIO_FOTOGRAFICO -> "📷 Fotografia & Produção";
            case BARBEARIA -> "💈 Estilo & Tradição Masculina";
            case SALAO_BELEZA -> "✨ Beleza & Autoestima";
            case ESTETICA_AUTOMOTIVA -> "🚗 Cuidado & Proteção Automotiva";
            case SPA_MASSOTERAPIA -> "🌿 Bem-Estar & Relaxamento";
            case DENTISTA -> "🦷 Saúde & Harmonia Bucal";
            case TATUAGEM -> "🎨 Arte & Expressão na Pele";
            default -> "✨ Cuidado & Alta Tecnologia";
        };
    }

    private String getBannerTituloPadrao(com.estetica.model.SetorAtuacao setor) {
        if (setor == null) return "Realce sua melhor versão com tratamentos exclusivos.";
        return switch (setor) {
            case ESTUDIO_FOTOGRAFICO -> "Eternize seus melhores momentos com ensaios inesquecíveis.";
            case BARBEARIA -> "Cortes modernos, barba alinhada e visual impecável.";
            case SALAO_BELEZA -> "Transforme seu visual com especialistas em beleza.";
            case ESTETICA_AUTOMOTIVA -> "Proteção, brilho e detalhamento de alto padrão.";
            case SPA_MASSOTERAPIA -> "Renove suas energias e equilibre corpo e mente.";
            case DENTISTA -> "Conquiste um sorriso radiante e uma saúde bucal impecável.";
            case TATUAGEM -> "Sua história e personalidade transformadas em arte corporal.";
            default -> "Realce sua melhor versão com tratamentos exclusivos.";
        };
    }

    private String getBannerSubtituloPadrao(com.estetica.model.SetorAtuacao setor) {
        if (setor == null) return "Protocolos personalizados, equipamentos de última geração e especialistas dedicados ao seu bem-estar e autoestima.";
        return switch (setor) {
            case ESTUDIO_FOTOGRAFICO -> "Estúdio climatizado, iluminação de ponta, figurinos exclusivos e direção profissional.";
            case BARBEARIA -> "Toalha quente, navalha afiada, produtos de primeira linha e ambiente exclusivo.";
            case SALAO_BELEZA -> "Cabelos, unhas, maquiagens e cuidados executados com produtos renomados.";
            case ESTETICA_AUTOMOTIVA -> "Lavagem detalhada, vitrificação de pintura, higienização interna e restauração automotiva.";
            case SPA_MASSOTERAPIA -> "Massagens relaxantes, drenagens terapêuticas e rituais de spa para aliviar o estresse.";
            case DENTISTA -> "Clareamentos, harmonização orofacial e procedimentos odontológicos modernos.";
            case TATUAGEM -> "Ambiente 100% biosseguro, materiais descartáveis e artistas qualificados.";
            default -> "Protocolos personalizados, equipamentos de última geração e especialistas dedicados ao seu bem-estar e autoestima.";
        };
    }

    private String getBannerBotaoPadrao(com.estetica.model.SetorAtuacao setor) {
        if (setor == null) return "Agendamento Online";
        return switch (setor) {
            case ESTUDIO_FOTOGRAFICO -> "Agendar Ensaio";
            case BARBEARIA -> "Agendar Horário";
            case SALAO_BELEZA -> "Agendar Horário";
            case ESTETICA_AUTOMOTIVA -> "Agendar Serviço";
            case SPA_MASSOTERAPIA -> "Agendar Sessão";
            case DENTISTA -> "Agendar Avaliação";
            case TATUAGEM -> "Agendar Sessão";
            default -> "Agendamento Online";
        };
    }

    private TenantPublicDTO toPublicDTO(ClinicaTenant t) {
        Long diasRestantes = null;
        if (t.getDataVencimento() != null) {
            diasRestantes = java.time.temporal.ChronoUnit.DAYS.between(LocalDateTime.now().toLocalDate(), t.getDataVencimento().toLocalDate());
        }
        String setorNome = t.getSetor() != null ? t.getSetor().name() : "CLINICA_ESTETICA";

        boolean usaBannerPadraoEstetica = t.getBannerTitulo() == null 
                || "Realce sua melhor versão com tratamentos exclusivos.".equalsIgnoreCase(t.getBannerTitulo().trim());
        String bannerTag = (!usaBannerPadraoEstetica && t.getBannerTag() != null) ? t.getBannerTag() : getBannerTagPadrao(t.getSetor());
        String bannerTitulo = (!usaBannerPadraoEstetica && t.getBannerTitulo() != null) ? t.getBannerTitulo() : getBannerTituloPadrao(t.getSetor());
        String bannerSubtitulo = (!usaBannerPadraoEstetica && t.getBannerSubtitulo() != null) ? t.getBannerSubtitulo() : getBannerSubtituloPadrao(t.getSetor());
        String bannerBotao = (!usaBannerPadraoEstetica && t.getBannerBotaoTexto() != null) ? t.getBannerBotaoTexto() : getBannerBotaoPadrao(t.getSetor());

        return new TenantPublicDTO(
                t.getId(),
                t.getNomeEmpresa(),
                setorNome,
                t.getSlug(),
                t.getLinkPersonalizado(),
                t.getLogoUrl(),
                t.getCorPrimaria(),
                t.getCorSecundaria(),
                t.getTelefoneWhatsApp(),
                (t.getHorarioFuncionamento() != null && !t.getHorarioFuncionamento().isBlank()) ? t.getHorarioFuncionamento() : "09:00 às 19:00",
                bannerTag,
                bannerTitulo,
                bannerSubtitulo,
                bannerBotao,
                t.getStatusPagamento() != null ? t.getStatusPagamento() : "PENDENTE",
                t.getAtivo(),
                t.getDataVencimento(),
                diasRestantes
        );
    }

    private UsuarioDTO toUsuarioDTO(Usuario u) {
        return new UsuarioDTO(
                u.getId(),
                u.getNome(),
                u.getEmail(),
                u.getTelefoneWhatsApp(),
                u.getRole(),
                u.getAtivo(),
                u.getPrimeiroAcesso()
        );
    }

    @Transactional
    public TenantPublicDTO atualizarBanner(AtualizarBannerRequest req) {
        ClinicaTenant tenant = tenantResolverService.getTenantDoUsuarioAutenticado();
        if (tenant == null) {
            throw new RecursoNaoEncontradoException("Estabelecimento não encontrado para o usuário autenticado.");
        }
        if (req.bannerTag() != null) tenant.setBannerTag(req.bannerTag().trim());
        if (req.bannerTitulo() != null) tenant.setBannerTitulo(req.bannerTitulo().trim());
        if (req.bannerSubtitulo() != null) tenant.setBannerSubtitulo(req.bannerSubtitulo().trim());
        if (req.bannerBotaoTexto() != null) tenant.setBannerBotaoTexto(req.bannerBotaoTexto().trim());

        tenant = tenantRepository.save(tenant);
        return toPublicDTO(tenant);
    }

    @Transactional
    public TenantPublicDTO atualizarIdentidadeVisual(AtualizarIdentidadeVisualRequest req) {
        ClinicaTenant tenant = tenantResolverService.getTenantDoUsuarioAutenticado();
        if (tenant == null) {
            throw new RecursoNaoEncontradoException("Estabelecimento não encontrado para o usuário autenticado.");
        }

        if (req.nomeEmpresa() != null && !req.nomeEmpresa().isBlank()) {
            tenant.setNomeEmpresa(req.nomeEmpresa().trim());
        }

        boolean mudouSetor = false;
        com.estetica.model.SetorAtuacao novoSetor = null;
        if (req.setor() != null && !req.setor().isBlank()) {
            try {
                com.estetica.model.SetorAtuacao st = com.estetica.model.SetorAtuacao.valueOf(req.setor().trim().toUpperCase());
                mudouSetor = tenant.getSetor() != null && !tenant.getSetor().equals(st);
                novoSetor = st;
                if (mudouSetor) {
                    // Preserva prontuários clínicos, agendamentos e clientes por segurança/LGPD.
                    // Só reinicia catálogo padrão se o administrador confirmar explicitamente e não houver histórico clínico.
                    if (Boolean.TRUE.equals(req.confirmarResetDados())) {
                        long qtdProntuarios = historicoAtendimentoRepository.count();
                        if (qtdProntuarios > 0) {
                            log.warn("[TenantService] Reset de dados ignorado para preservar histórico clínico/prontuários do tenant {}.", tenant.getId());
                        } else {
                            limparDadosDoTenantPorMudancaDeSetor(tenant.getId());
                        }
                    } else {
                        log.info("[TenantService] Tenant {} alterou setor de {} para {} preservando agendamentos, clientes e prontuários.",
                                tenant.getId(), tenant.getSetor(), st);
                    }
                    tenant.setBannerTag(getBannerTagPadrao(st));
                    tenant.setBannerTitulo(getBannerTituloPadrao(st));
                    tenant.setBannerSubtitulo(getBannerSubtituloPadrao(st));
                    tenant.setBannerBotaoTexto(getBannerBotaoPadrao(st));
                }
                tenant.setSetor(st);
                if (tenant.getLojista() != null) {
                    tenant.getLojista().setSetor(st);
                    lojistaRepository.save(tenant.getLojista());
                }
            } catch (Exception ex) {
                log.error("[TenantService] Erro ao atualizar setor do tenant {}: {}", tenant.getId(), ex.getMessage());
            }
        }

        if (req.logoUrl() != null) {
            tenant.setLogoUrl(req.logoUrl().isBlank() ? null : req.logoUrl().trim());
        }

        if (req.corPrimaria() != null && !req.corPrimaria().isBlank()) {
            tenant.setCorPrimaria(req.corPrimaria().trim());
        }

        if (req.corSecundaria() != null && !req.corSecundaria().isBlank()) {
            tenant.setCorSecundaria(req.corSecundaria().trim());
        }

        if (req.telefoneWhatsApp() != null && !req.telefoneWhatsApp().isBlank()) {
            tenant.setTelefoneWhatsApp(req.telefoneWhatsApp().replaceAll("[^0-9]", ""));
        }

        if (req.horarioFuncionamento() != null && !req.horarioFuncionamento().isBlank()) {
            tenant.setHorarioFuncionamento(req.horarioFuncionamento().trim());
        }

        tenant = tenantRepository.save(tenant);

        if (mudouSetor && novoSetor != null) {
            log.info("[TenantService] Inicializando catálogo padrão para o tenant {} no novo nicho {}", tenant.getId(), novoSetor);
            procedimentoService.inicializarCategoriasPadraoParaTenant(tenant, novoSetor);
        }

        log.info("[TenantService] Identidade visual e cores atualizadas para a loja: {}", tenant.getNomeEmpresa());
        return toPublicDTO(tenant);
    }

    @Transactional
    public void limparDadosDoTenantPorMudancaDeSetor(Long tenantId) {
        log.warn("[TenantService] Limpando TODOS os dados operacionais do tenant {} devido a mudanca de nicho...", tenantId);
        try {
            // 1. Histórico de atendimento
            entityManager.createNativeQuery(
                "DELETE FROM tb_historico_atendimento WHERE tenant_id = :tid " +
                "OR agendamento_id IN (SELECT a.id FROM tb_agendamento a WHERE a.tenant_id = :tid) " +
                "OR profissional_id IN (SELECT p.id FROM tb_profissional p WHERE p.tenant_id = :tid) " +
                "OR cliente_id IN (SELECT u.id FROM tb_usuario u WHERE u.tenant_id = :tid)"
            ).setParameter("tid", tenantId).executeUpdate();

            // 2. Agendamentos
            entityManager.createNativeQuery(
                "DELETE FROM tb_agendamento WHERE tenant_id = :tid " +
                "OR profissional_id IN (SELECT p.id FROM tb_profissional p WHERE p.tenant_id = :tid) " +
                "OR cliente_id IN (SELECT u.id FROM tb_usuario u WHERE u.tenant_id = :tid)"
            ).setParameter("tid", tenantId).executeUpdate();

            // 3. Bloqueios de agenda dos profissionais do tenant
            entityManager.createNativeQuery(
                "DELETE FROM tb_bloqueio_agenda WHERE profissional_id IN (SELECT p.id FROM tb_profissional p WHERE p.tenant_id = :tid)"
            ).setParameter("tid", tenantId).executeUpdate();

            // 4. Horários de trabalho dos profissionais do tenant
            entityManager.createNativeQuery(
                "DELETE FROM tb_horario_trabalho WHERE profissional_id IN (SELECT p.id FROM tb_profissional p WHERE p.tenant_id = :tid)"
            ).setParameter("tid", tenantId).executeUpdate();

            // 5. Associação de procedimentos com profissionais
            entityManager.createNativeQuery(
                "DELETE FROM tb_profissional_procedimento WHERE profissional_id IN (SELECT p.id FROM tb_profissional p WHERE p.tenant_id = :tid) " +
                "OR procedimento_id IN (SELECT pr.id FROM tb_procedimento pr WHERE pr.tenant_id = :tid)"
            ).setParameter("tid", tenantId).executeUpdate();

            // 6. Procedimentos do tenant
            entityManager.createNativeQuery("DELETE FROM tb_procedimento WHERE tenant_id = :tid")
                    .setParameter("tid", tenantId)
                    .executeUpdate();

            // 7. Categorias do tenant
            entityManager.createNativeQuery("DELETE FROM tb_categoria WHERE tenant_id = :tid")
                    .setParameter("tid", tenantId)
                    .executeUpdate();

            // 8. Desvincular e remover profissionais/especialistas e seus usuários de acesso (ROLE_PROFISSIONAL)
            entityManager.createNativeQuery(
                "UPDATE tb_profissional SET usuario_id = NULL WHERE tenant_id = :tid"
            ).setParameter("tid", tenantId).executeUpdate();

            entityManager.createNativeQuery("DELETE FROM tb_profissional WHERE tenant_id = :tid")
                    .setParameter("tid", tenantId)
                    .executeUpdate();

            entityManager.createNativeQuery(
                "DELETE FROM tb_usuario WHERE tenant_id = :tid AND role = 'ROLE_PROFISSIONAL'"
            ).setParameter("tid", tenantId).executeUpdate();

            // 9. Excluir pacientes/clientes cadastrados (ROLE_CLIENTE), mantendo intacto apenas os administradores (ROLE_ADMIN)
            entityManager.createNativeQuery(
                "DELETE FROM tb_usuario WHERE tenant_id = :tid AND role = 'ROLE_CLIENTE'"
            ).setParameter("tid", tenantId).executeUpdate();

            entityManager.flush();
            log.info("[TenantService] Limpeza total de dados operacionais do tenant {} concluída com sucesso (admin e assinatura preservados).", tenantId);
        } catch (Exception e) {
            log.error("[TenantService] Erro ao limpar dados do tenant {}: {}", tenantId, e.getMessage(), e);
        }
    }

    private void aplicarBeneficioEmEntidades(
            com.estetica.model.Lojista lojista,
            ClinicaTenant tenant,
            String plano,
            String ciclo,
            String origem,
            String codigo,
            String descricao,
            String tipoDesconto,
            BigDecimal valorDesconto,
            BigDecimal valorOriginal,
            BigDecimal valorPromocional,
            Integer mesesTotais,
            Integer mesesRestantes,
            LocalDateTime ativadoEm,
            BigDecimal novaValorAdesao
    ) {
        if (lojista != null) {
            lojista.setPlanoContratado(plano);
            lojista.setCicloContratado(ciclo);
            lojista.setBeneficioOrigem(origem);
            lojista.setBeneficioCodigo(codigo);
            lojista.setBeneficioDescricao(descricao);
            lojista.setBeneficioTipoDesconto(tipoDesconto);
            lojista.setBeneficioValorDesconto(valorDesconto);
            lojista.setBeneficioValorOriginal(valorOriginal);
            lojista.setBeneficioValorPromocional(valorPromocional);
            lojista.setBeneficioMesesTotais(mesesTotais);
            lojista.setBeneficioMesesRestantes(mesesRestantes);
            lojista.setBeneficioAtivadoEm(ativadoEm);
            if (novaValorAdesao != null) lojista.setValorAdesao(novaValorAdesao);
        }
        if (tenant != null) {
            tenant.setPlanoContratado(plano);
            tenant.setCicloContratado(ciclo);
            tenant.setBeneficioOrigem(origem);
            tenant.setBeneficioCodigo(codigo);
            tenant.setBeneficioDescricao(descricao);
            tenant.setBeneficioTipoDesconto(tipoDesconto);
            tenant.setBeneficioValorDesconto(valorDesconto);
            tenant.setBeneficioValorOriginal(valorOriginal);
            tenant.setBeneficioValorPromocional(valorPromocional);
            tenant.setBeneficioMesesTotais(mesesTotais);
            tenant.setBeneficioMesesRestantes(mesesRestantes);
            tenant.setBeneficioAtivadoEm(ativadoEm);
            if (novaValorAdesao != null) tenant.setValorAdesao(novaValorAdesao);
        }
    }

    private void processarBeneficioPosPagamento(
            com.estetica.model.Lojista lojista,
            ClinicaTenant tenant,
            LocalDateTime agora,
            BigDecimal valorPagoRef,
            int mesesConsumidos
    ) {
        String origem = (lojista != null && lojista.getCheckoutOrigem() != null)
                ? lojista.getCheckoutOrigem()
                : (tenant != null ? tenant.getCheckoutOrigem() : null);
        if (origem == null || origem.isBlank()) return;

        String plano = (lojista != null && lojista.getCheckoutPlano() != null)
                ? lojista.getCheckoutPlano()
                : (tenant != null && tenant.getCheckoutPlano() != null ? tenant.getCheckoutPlano() : "PRO");
        String ciclo = (lojista != null && lojista.getCheckoutCiclo() != null)
                ? lojista.getCheckoutCiclo()
                : (tenant != null && tenant.getCheckoutCiclo() != null
                        ? tenant.getCheckoutCiclo()
                        : (mesesConsumidos >= 12 ? "ANUAL" : (mesesConsumidos >= 6 ? "SEMESTRAL" : "MENSAL")));

        String cupomCodigo = (lojista != null && lojista.getCheckoutCupomCodigo() != null)
                ? lojista.getCheckoutCupomCodigo()
                : (tenant != null ? tenant.getCheckoutCupomCodigo() : null);
        String desc = (lojista != null && lojista.getCheckoutDescricao() != null)
                ? lojista.getCheckoutDescricao()
                : (tenant != null ? tenant.getCheckoutDescricao() : null);
        String tipoDesc = (lojista != null && lojista.getCheckoutTipoDesconto() != null)
                ? lojista.getCheckoutTipoDesconto()
                : (tenant != null ? tenant.getCheckoutTipoDesconto() : null);
        BigDecimal vDesc = (lojista != null && lojista.getCheckoutValorDesconto() != null)
                ? lojista.getCheckoutValorDesconto()
                : (tenant != null ? tenant.getCheckoutValorDesconto() : null);
        BigDecimal vOrig = (lojista != null && lojista.getCheckoutValorOriginal() != null)
                ? lojista.getCheckoutValorOriginal()
                : (tenant != null && tenant.getCheckoutValorOriginal() != null
                        ? tenant.getCheckoutValorOriginal()
                        : planoAssinaturaService.resolverValorPadrao(plano, ciclo));
        BigDecimal vFinal = (lojista != null && lojista.getCheckoutValorFinal() != null)
                ? lojista.getCheckoutValorFinal()
                : (tenant != null && tenant.getCheckoutValorFinal() != null ? tenant.getCheckoutValorFinal() : valorPagoRef);
        Integer mesesTotais = (lojista != null && lojista.getCheckoutMesesTotais() != null)
                ? lojista.getCheckoutMesesTotais()
                : (tenant != null ? tenant.getCheckoutMesesTotais() : mesesConsumidos);

        if ("CUPOM".equalsIgnoreCase(origem)) {
            cupomDescontoService.registrarUsoCupom(cupomCodigo);
            int totais = mesesTotais != null && mesesTotais > 0 ? mesesTotais : 1;
            int restantes = Math.max(0, totais - mesesConsumidos);
            BigDecimal proxValor = restantes > 0 ? vFinal : planoAssinaturaService.resolverValorPadrao(plano, ciclo);
            aplicarBeneficioEmEntidades(
                    lojista, tenant, plano, ciclo, "CUPOM", cupomCodigo, desc, tipoDesc,
                    vDesc, vOrig, vFinal, totais, restantes, agora, proxValor
            );
        } else if ("PROMOCAO".equalsIgnoreCase(origem)) {
            planoAssinaturaService.registrarUsoPromocao(plano);
            int totais = mesesTotais != null && mesesTotais > 0 ? mesesTotais : 1;
            int restantes = Math.max(0, totais - mesesConsumidos);
            BigDecimal proxValor = restantes > 0 ? vFinal : planoAssinaturaService.resolverValorPadrao(plano, ciclo);
            aplicarBeneficioEmEntidades(
                    lojista, tenant, plano, ciclo, "PROMOCAO", "PROMO-" + plano, desc, tipoDesc,
                    vDesc, vOrig, vFinal, totais, restantes, agora, proxValor
            );
        } else if ("BENEFICIO_ATIVO".equalsIgnoreCase(origem)) {
            BeneficioAtivoDTO ben = montarBeneficioAtivoDTO(lojista, tenant);
            int antes = (ben != null && ben.mesesRestantes() != null) ? ben.mesesRestantes() : 0;
            int restantes = Math.max(0, antes - mesesConsumidos);
            String planoFinal = (ben != null && ben.planoCodigo() != null) ? ben.planoCodigo() : plano;
            String cicloFinal = (ben != null && ben.ciclo() != null) ? ben.ciclo() : ciclo;
            BigDecimal proxValor = restantes > 0 && ben != null && ben.valorPromocional() != null
                    ? ben.valorPromocional()
                    : planoAssinaturaService.resolverValorPadrao(planoFinal, cicloFinal);
            if (lojista != null) {
                lojista.setBeneficioMesesRestantes(restantes);
                lojista.setValorAdesao(proxValor);
            }
            if (tenant != null) {
                tenant.setBeneficioMesesRestantes(restantes);
                tenant.setValorAdesao(proxValor);
            }
        } else if ("PADRAO".equalsIgnoreCase(origem)) {
            BigDecimal vPadrao = vFinal != null ? vFinal : planoAssinaturaService.resolverValorPadrao(plano, ciclo);
            aplicarBeneficioEmEntidades(
                    lojista, tenant, plano, ciclo, null, null, null, null,
                    null, null, null, 0, 0, null, vPadrao
            );
        }
    }

    private BigDecimal resolverCheckoutParaPlanoCicloCupom(
            com.estetica.model.Lojista lojista,
            ClinicaTenant tenant,
            String planoParam,
            String cicloParam,
            String cupomParam
    ) {
        String planoCodigo = PlanoAssinaturaService.normalizarCodigo(planoParam);
        String ciclo = PlanoAssinaturaService.normalizarCiclo(cicloParam);

        if (cupomParam != null && !cupomParam.isBlank()) {
            var calc = cupomDescontoService.resolverAplicacaoCupom(cupomParam, planoCodigo, ciclo);
            gravarCheckoutSnapshot(
                    lojista, tenant, planoCodigo, ciclo,
                    "CUPOM", calc.cupom().getCodigo(), calc.descricao(),
                    calc.cupom().getTipoDesconto(), calc.valorDescontoAplicado(),
                    calc.valorOriginal(), calc.valorFinal(), calc.duracaoMeses()
            );
            return calc.valorFinal();
        }

        BeneficioAtivoDTO ben = montarBeneficioAtivoDTO(lojista, tenant);
        BigDecimal valorBen = calcularValorComBeneficioAtivo(ben, planoCodigo, ciclo);
        if (valorBen != null && ben != null) {
            BigDecimal valorPadrao = planoAssinaturaService.resolverValorPadrao(planoCodigo, ciclo);
            gravarCheckoutSnapshot(
                    lojista, tenant, planoCodigo, ciclo,
                    "BENEFICIO_ATIVO", ben.codigo(), ben.descricao(),
                    null, valorPadrao.subtract(valorBen).max(BigDecimal.ZERO),
                    valorPadrao, valorBen, ben.mesesTotais()
            );
            return valorBen;
        }

        var resPromo = planoAssinaturaService.resolverPromocaoCheckout(planoCodigo, ciclo);
        if (resPromo.promocaoAplicada()) {
            gravarCheckoutSnapshot(
                    lojista, tenant, planoCodigo, ciclo,
                    "PROMOCAO", null, resPromo.descricao(),
                    "PERCENTUAL", resPromo.percentualDesconto(),
                    resPromo.valorOriginal(), resPromo.valorFinal(), resPromo.mesesGarantidos()
            );
        } else {
            gravarCheckoutSnapshot(
                    lojista, tenant, planoCodigo, ciclo,
                    "PADRAO", null, resPromo.descricao(),
                    null, BigDecimal.ZERO,
                    resPromo.valorOriginal(), resPromo.valorFinal(), 0
            );
        }
        return resPromo.valorFinal();
    }

    private record ContextoAssinatura(com.estetica.model.Lojista lojista, ClinicaTenant tenant) {}

    /**
     * Resolve o contexto de assinatura exclusivamente para o estabelecimento do usuário autenticado.
     * Previne IDOR cross-tenant: apenas o Administrador Master pode informar slug de outro cliente.
     */
    private ContextoAssinatura resolverContextoAssinaturaAutenticado(String slugParam) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isMaster = tenantResolverService.isUsuarioMasterAutenticado();

        com.estetica.model.Lojista lojista = null;
        ClinicaTenant tenant = null;

        if (isMaster) {
            if (slugParam != null && !slugParam.isBlank()) {
                lojista = lojistaRepository.findBySlugIgnoreCase(slugParam.trim()).orElse(null);
                tenant = tenantRepository.findBySlugIgnoreCase(slugParam.trim()).orElse(null);
            }
            if (lojista == null && tenant == null) {
                tenant = tenantResolverService.getTenantDoUsuarioAutenticado();
                if (tenant != null && tenant.getSlug() != null) {
                    lojista = lojistaRepository.findBySlugIgnoreCase(tenant.getSlug()).orElse(null);
                }
            }
            return new ContextoAssinatura(lojista, tenant);
        }

        if (auth != null && auth.getPrincipal() instanceof com.estetica.model.Lojista l) {
            lojista = lojistaRepository.findById(l.getId()).orElse(null);
            if (lojista != null && lojista.getSlug() != null) {
                tenant = tenantRepository.findBySlugIgnoreCase(lojista.getSlug()).orElse(null);
            }
        } else if (auth != null && auth.getPrincipal() instanceof Usuario u && u.getTenant() != null) {
            tenant = tenantRepository.findById(u.getTenant().getId()).orElse(u.getTenant());
            if (tenant != null && tenant.getSlug() != null) {
                lojista = lojistaRepository.findBySlugIgnoreCase(tenant.getSlug()).orElse(null);
            }
        }

        if (lojista == null && tenant == null) {
            throw new RegraNegocioException("Estabelecimento autenticado não encontrado para gerenciar assinatura.");
        }

        String slugProprio = lojista != null ? lojista.getSlug() : tenant.getSlug();
        if (slugParam != null && !slugParam.isBlank() && slugProprio != null
                && !slugParam.trim().equalsIgnoreCase(slugProprio.trim())) {
            throw new RegraNegocioException("Acesso negado: Você não tem permissão para consultar ou alterar a assinatura de outro estabelecimento.");
        }

        return new ContextoAssinatura(lojista, tenant);
    }

    @Transactional
    public AssinaturaStatusResponse obterStatusAssinatura(String slugParam) {
        ContextoAssinatura ctx = resolverContextoAssinaturaAutenticado(slugParam);
        com.estetica.model.Lojista lojista = ctx.lojista();
        ClinicaTenant tenant = ctx.tenant();

        if (lojista == null && tenant == null) {
            throw new RegraNegocioException("Nenhuma assinatura de lojista encontrada.");
        }

        String nomeEmpresa = lojista != null ? lojista.getNomeEmpresa() : tenant.getNomeEmpresa();
        LocalDateTime agora = LocalDateTime.now();
        LocalDateTime vencimento = lojista != null ? lojista.getDataVencimento() : tenant.getDataVencimento();

        // Se ainda não tinha vencimento inicial registrado, inicializa com base no pagamento/criação + 30 dias
        if (vencimento == null) {
            LocalDateTime dataBase = agora;
            if (lojista != null && lojista.getDataPagamento() != null) {
                dataBase = lojista.getDataPagamento();
            } else if (tenant != null && tenant.getDataPagamento() != null) {
                dataBase = tenant.getDataPagamento();
            } else if (lojista != null && lojista.getDataCriacao() != null) {
                dataBase = lojista.getDataCriacao();
            }
            vencimento = dataBase.plusDays(30);

            if (lojista != null) {
                lojista.setDataVencimento(vencimento);
                lojistaRepository.save(lojista);
            }
            if (tenant != null) {
                tenant.setDataVencimento(vencimento);
                tenantRepository.save(tenant);
            }
        }

        long diasRestantes = java.time.temporal.ChronoUnit.DAYS.between(agora.toLocalDate(), vencimento.toLocalDate());
        boolean vencida = agora.isAfter(vencimento);
        String statusPagAtual = lojista != null ? lojista.getStatusPagamento() : (tenant != null ? tenant.getStatusPagamento() : "PENDENTE");
        boolean emTrial = "TRIAL".equalsIgnoreCase(statusPagAtual);
        boolean cancelada = "CANCELADA".equalsIgnoreCase(statusPagAtual);
        boolean estornada = "ESTORNADO".equalsIgnoreCase(statusPagAtual);
        boolean podeRenovar = emTrial || cancelada || estornada || diasRestantes <= 5 || vencida;
        String status = estornada ? "ESTORNADO" : (vencida ? "VENCIDA" : (cancelada ? "CANCELADA" : (emTrial ? "TRIAL" : (diasRestantes <= 5 ? "VENCENDO" : "ATIVA"))));

        BeneficioAtivoDTO beneficioAtivo = montarBeneficioAtivoDTO(lojista, tenant);
        BigDecimal valorAtivo = (beneficioAtivo != null && beneficioAtivo.valorPromocional() != null)
                ? beneficioAtivo.valorPromocional()
                : ((lojista != null && lojista.getValorAdesao() != null)
                        ? lojista.getValorAdesao()
                        : (tenant != null && tenant.getValorAdesao() != null ? tenant.getValorAdesao() : VALOR_ADESAO_PIX));

        String paymentId = null;
        String pixCopiaCola = null;
        String pixQrCodeBase64 = null;

        // Reutiliza PIX pendente recente (últimos 25 min), sem criar cobranças automáticas no Asaas apenas ao abrir a página
        if (podeRenovar
                && lojista != null
                && lojista.getRenovacaoPaymentId() != null
                && lojista.getRenovacaoCriadaEm() != null
                && lojista.getRenovacaoCriadaEm().isAfter(agora.minusMinutes(25))
                && lojista.getRenovacaoPixQrCodeBase64() != null) {
            paymentId = lojista.getRenovacaoPaymentId();
            pixCopiaCola = lojista.getRenovacaoPixCopiaCola();
            pixQrCodeBase64 = lojista.getRenovacaoPixQrCodeBase64();
            BigDecimal checkoutVal = lojista.getCheckoutValorFinal() != null
                    ? lojista.getCheckoutValorFinal()
                    : (tenant != null ? tenant.getCheckoutValorFinal() : null);
            if (checkoutVal != null && checkoutVal.compareTo(BigDecimal.ZERO) > 0) {
                valorAtivo = checkoutVal;
            }
        }

        LocalDateTime dataPagamento = lojista != null ? lojista.getDataPagamento() : (tenant != null ? tenant.getDataPagamento() : null);
        String planoAtual = (lojista != null && lojista.getPlanoContratado() != null)
                ? lojista.getPlanoContratado()
                : (tenant != null && tenant.getPlanoContratado() != null ? tenant.getPlanoContratado() : "PRO");
        boolean recorrenciaAtiva = (lojista != null && lojista.getAsaasSubscriptionId() != null && !lojista.getAsaasSubscriptionId().isBlank())
                || (tenant != null && tenant.getAsaasSubscriptionId() != null && !tenant.getAsaasSubscriptionId().isBlank());
        LocalDateTime cancelamentoSolicitadoEm = lojista != null ? lojista.getCancelamentoSolicitadoEm() : tenant.getCancelamentoSolicitadoEm();

        return new AssinaturaStatusResponse(
                nomeEmpresa,
                status,
                vencimento,
                dataPagamento,
                diasRestantes,
                podeRenovar,
                vencida,
                valorAtivo,
                paymentId,
                pixCopiaCola,
                pixQrCodeBase64,
                beneficioAtivo,
                planoAtual,
                recorrenciaAtiva,
                cancelamentoSolicitadoEm
        );
    }

    @Transactional
    public AssinaturaStatusResponse forcarGerarPixRenovacao(String slugParam) {
        return forcarGerarPixRenovacao(slugParam, null, null, null);
    }

    @Transactional
    public AssinaturaStatusResponse forcarGerarPixRenovacao(String slugParam, String planoParam, String cicloParam) {
        return forcarGerarPixRenovacao(slugParam, planoParam, cicloParam, null);
    }

    @Transactional
    public AssinaturaStatusResponse forcarGerarPixRenovacao(String slugParam, String planoParam, String cicloParam, String cupomParam) {
        ContextoAssinatura ctx = resolverContextoAssinaturaAutenticado(slugParam);
        com.estetica.model.Lojista lojista = ctx.lojista();
        ClinicaTenant tenant = ctx.tenant();

        String nomeEmpresa = lojista != null ? lojista.getNomeEmpresa() : (tenant != null ? tenant.getNomeEmpresa() : "Estabelecimento");
        LocalDateTime agora = LocalDateTime.now();
        BeneficioAtivoDTO beneficioAtivo = montarBeneficioAtivoDTO(lojista, tenant);

        try {
            BigDecimal valor = resolverCheckoutParaPlanoCicloCupom(lojista, tenant, planoParam, cicloParam, cupomParam);

            String planoNorm = PlanoAssinaturaService.normalizarCodigo(planoParam);
            String cicloNorm = PlanoAssinaturaService.normalizarCiclo(cicloParam);
            String labelPlano = planoNorm + " (" + cicloNorm + ")"
                    + (cupomParam != null && !cupomParam.isBlank() ? " [CUPOM " + cupomParam.trim().toUpperCase() + "]" : "");
            String alvoId = lojista != null ? ("LOJISTA-" + lojista.getId()) : (tenant != null ? ("TENANT-" + tenant.getId()) : "CLIENTE");
            String extRef = "AGENDOOU|" + alvoId + "|" + planoNorm + "|" + cicloNorm;

            AsaasService.AsaasCheckoutResult asaas = asaasService.criarCobrancaAssinatura(
                    tenant,
                    lojista,
                    valor,
                    cicloNorm,
                    "PIX",
                    1,
                    "Assinatura Agendoou Plano " + labelPlano + " - " + nomeEmpresa,
                    extRef,
                    null,
                    null
            );

            if (asaas != null && asaas.paymentId() != null) {
                String paymentId = asaas.paymentId();
                String pixCopiaCola = asaas.pixCopiaCola();
                String pixQrCodeBase64 = asaas.pixQrCodeBase64();

                if (lojista != null) {
                    lojista.setRenovacaoPaymentId(paymentId);
                    if (asaas.subscriptionId() != null) {
                        lojista.setAsaasSubscriptionId(asaas.subscriptionId());
                    }
                    lojista.setRenovacaoPixCopiaCola(pixCopiaCola);
                    lojista.setRenovacaoPixQrCodeBase64(pixQrCodeBase64);
                    lojista.setRenovacaoCriadaEm(agora);
                    lojistaRepository.save(lojista);
                }
                if (tenant != null) {
                    tenant.setRenovacaoPaymentId(paymentId);
                    if (asaas.subscriptionId() != null) {
                        tenant.setAsaasSubscriptionId(asaas.subscriptionId());
                    }
                    tenant.setRenovacaoPixCopiaCola(pixCopiaCola);
                    tenant.setRenovacaoPixQrCodeBase64(pixQrCodeBase64);
                    tenant.setRenovacaoCriadaEm(agora);
                    tenantRepository.save(tenant);
                }

                LocalDateTime vencimento = lojista != null ? lojista.getDataVencimento() : (tenant != null ? tenant.getDataVencimento() : agora.plusDays(7));
                long diasRestantes = java.time.temporal.ChronoUnit.DAYS.between(agora.toLocalDate(), vencimento.toLocalDate());
                boolean vencida = agora.isAfter(vencimento);
                String stAtual = lojista != null ? lojista.getStatusPagamento() : (tenant != null ? tenant.getStatusPagamento() : "TRIAL");
                String stResp = vencida ? "VENCIDA" : ("TRIAL".equalsIgnoreCase(stAtual) ? "TRIAL" : "VENCENDO");
                boolean recorrenciaAtiva = asaas.subscriptionId() != null
                        || (lojista != null && lojista.getAsaasSubscriptionId() != null);
                LocalDateTime cancelSol = lojista != null ? lojista.getCancelamentoSolicitadoEm() : (tenant != null ? tenant.getCancelamentoSolicitadoEm() : null);

                return new AssinaturaStatusResponse(
                        nomeEmpresa,
                        stResp,
                        vencimento,
                        lojista != null ? lojista.getDataPagamento() : null,
                        diasRestantes,
                        true,
                        vencida,
                        valor,
                        paymentId,
                        pixCopiaCola,
                        pixQrCodeBase64,
                        beneficioAtivo,
                        planoNorm,
                        recorrenciaAtiva,
                        cancelSol
                );
            }
        } catch (RegraNegocioException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("[TenantService] Erro ao gerar Pix de assinatura no Asaas: {}", ex.getMessage(), ex);
            throw new RegraNegocioException("Não foi possível gerar o PIX no momento: " + ex.getMessage());
        }

        return obterStatusAssinatura(slugParam);
    }

    @Transactional
    public CheckoutCartaoResponse pagarComCartaoTransparente(CheckoutCartaoRequest request, String remoteIp) {
        if (request == null) {
            throw new RegraNegocioException("Dados do pagamento não informados.");
        }

        ContextoAssinatura ctx = resolverContextoAssinaturaAutenticado(request.slug());
        com.estetica.model.Lojista lojista = ctx.lojista();
        ClinicaTenant tenant = ctx.tenant();

        if (lojista == null && tenant == null) {
            throw new RegraNegocioException("Estabelecimento não encontrado para processar a assinatura.");
        }

        String planoNorm = PlanoAssinaturaService.normalizarCodigo(request.plano());
        String cicloNorm = PlanoAssinaturaService.normalizarCiclo(request.ciclo());
        BigDecimal valor = resolverCheckoutParaPlanoCicloCupom(lojista, tenant, planoNorm, cicloNorm, request.cupom());
        if (lojista != null) lojistaRepository.save(lojista);
        if (tenant != null) tenantRepository.save(tenant);

        int maxParcelas = "ANUAL".equals(cicloNorm) ? 12 : ("SEMESTRAL".equals(cicloNorm) ? 6 : 1);
        int parcelas = request.parcelas() != null ? Math.min(maxParcelas, Math.max(1, request.parcelas())) : 1;
        BigDecimal valorParcela = valor.divide(BigDecimal.valueOf(parcelas), 2, java.math.RoundingMode.HALF_UP);

        String nomeEmpresa = lojista != null ? lojista.getNomeEmpresa() : tenant.getNomeEmpresa();
        String labelPlano = planoNorm + " (" + cicloNorm + ")"
                + (request.cupom() != null && !request.cupom().isBlank() ? " [CUPOM " + request.cupom().trim().toUpperCase() + "]" : "");
        String alvoId = lojista != null ? ("LOJISTA-" + lojista.getId()) : ("TENANT-" + tenant.getId());
        String extRef = "AGENDOOU|" + alvoId + "|" + planoNorm + "|" + cicloNorm;

        AsaasService.AsaasCheckoutResult asaas = asaasService.criarCobrancaAssinatura(
                tenant,
                lojista,
                valor,
                cicloNorm,
                "CARTAO_CREDITO",
                parcelas,
                "Assinatura Agendoou Plano " + labelPlano + " - " + nomeEmpresa,
                extRef,
                request.cartao(),
                remoteIp
        );

        LocalDateTime agora = LocalDateTime.now();
        if (lojista != null) {
            lojista.setRenovacaoPaymentId(asaas.paymentId());
            if (asaas.subscriptionId() != null) lojista.setAsaasSubscriptionId(asaas.subscriptionId());
            lojista.setRenovacaoCriadaEm(agora);
            lojistaRepository.save(lojista);
        }
        if (tenant != null) {
            tenant.setRenovacaoPaymentId(asaas.paymentId());
            if (asaas.subscriptionId() != null) tenant.setAsaasSubscriptionId(asaas.subscriptionId());
            tenant.setRenovacaoCriadaEm(agora);
            tenantRepository.save(tenant);
        }

        LocalDateTime novoVenc = lojista != null ? lojista.getDataVencimento() : tenant.getDataVencimento();
        if (asaas.pagamentoConfirmado()) {
            novoVenc = efetivarPagamentoAprovado(lojista, tenant, asaas.paymentId(), valor, cicloNorm, extRef);
        }

        return new CheckoutCartaoResponse(
                asaas.paymentId(),
                asaas.subscriptionId(),
                asaas.pagamentoConfirmado() ? "PAGO_CONFIRMADO" : "AGUARDANDO_CONFIRMACAO",
                asaas.pagamentoConfirmado(),
                valor,
                parcelas,
                valorParcela,
                novoVenc,
                asaas.pagamentoConfirmado()
                        ? "Assinatura aprovada e ativada com sucesso!"
                        : "Pagamento enviado para confirmação da operadora. Assim que aprovado, seu plano será liberado automaticamente."
        );
    }

    /**
     * Cancelamento self-service da recorrência de assinatura do estabelecimento autenticado.
     * Cancela cobranças futuras no Asaas e mantém acesso ativo até o fim do período já contratado.
     */
    @Transactional
    public CancelarAssinaturaResponse cancelarAssinatura(CancelarAssinaturaRequest request) {
        ContextoAssinatura ctx = resolverContextoAssinaturaAutenticado(null);
        com.estetica.model.Lojista lojista = ctx.lojista();
        ClinicaTenant tenant = ctx.tenant();

        if (lojista == null && tenant == null) {
            throw new RegraNegocioException("Nenhuma assinatura encontrada para cancelar.");
        }

        String subId = (lojista != null && lojista.getAsaasSubscriptionId() != null && !lojista.getAsaasSubscriptionId().isBlank())
                ? lojista.getAsaasSubscriptionId()
                : (tenant != null ? tenant.getAsaasSubscriptionId() : null);

        if (subId != null && !subId.isBlank()) {
            asaasService.cancelarAssinatura(subId);
        }

        LocalDateTime agora = LocalDateTime.now();
        String motivo = (request != null && request.motivo() != null && !request.motivo().isBlank())
                ? request.motivo().trim().substring(0, Math.min(request.motivo().trim().length(), 280))
                : "Cancelamento solicitado pelo administrador no painel.";

        LocalDateTime acessoAte = lojista != null ? lojista.getDataVencimento() : tenant.getDataVencimento();

        if (lojista != null) {
            lojista.setAsaasSubscriptionId(null);
            lojista.setStatusPagamento("CANCELADA");
            lojista.setCancelamentoSolicitadoEm(agora);
            lojista.setMotivoCancelamento(motivo);
            lojistaRepository.save(lojista);
        }
        if (tenant != null) {
            tenant.setAsaasSubscriptionId(null);
            tenant.setStatusPagamento("CANCELADA");
            tenant.setCancelamentoSolicitadoEm(agora);
            tenant.setMotivoCancelamento(motivo);
            tenantRepository.save(tenant);
        }

        log.info("[TenantService] Assinatura cancelada pelo cliente (slug={}). Acesso preservado até {}.",
                lojista != null ? lojista.getSlug() : tenant.getSlug(), acessoAte);

        return new CancelarAssinaturaResponse(
                true,
                "CANCELADA",
                acessoAte,
                acessoAte != null && acessoAte.isAfter(agora)
                        ? "Assinatura cancelada com sucesso. Não haverá novas cobranças e seu acesso continua ativo até o final do período pago."
                        : "Assinatura cancelada com sucesso. Não haverá novas cobranças."
        );
    }
}
