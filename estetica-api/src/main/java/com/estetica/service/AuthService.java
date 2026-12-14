package com.estetica.service;

import com.estetica.config.JwtService;
import com.estetica.dto.AuthDTOs.*;
import com.estetica.exception.PagamentoPendenteException;
import com.estetica.exception.RegraNegocioException;
import com.estetica.model.ClinicaTenant;
import com.estetica.model.Lojista;
import com.estetica.model.Role;
import com.estetica.model.Usuario;
import com.estetica.repository.ClinicaTenantRepository;
import com.estetica.repository.LojistaRepository;
import com.estetica.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final LojistaRepository lojistaRepository;
    private final ClinicaTenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TenantResolverService tenantResolverService;
    private final AsaasService asaasService;
    private final NotificacaoService notificacaoService;
    private final com.estetica.repository.PasswordResetTokenRepository passwordResetTokenRepository;
    private final HttpServletRequest httpServletRequest;

    private static final java.security.SecureRandom SECURE_RANDOM = new java.security.SecureRandom();
    private static final int OTP_EXPIRACAO_MINUTOS = 15;
    private static final int OTP_MAX_TENTATIVAS = 5;

    @Transactional
    public AuthResponse registrarCliente(RegisterRequest request) {
        String slugReq = request.slug();
        if (slugReq == null || slugReq.isBlank()) {
            slugReq = tenantResolverService.extrairSlugDaRequisicaoHttp();
        }
        ClinicaTenant tenantAlvo = tenantResolverService.resolverTenantPorSlugOuAutenticado(slugReq);
        Long tenantId = tenantAlvo != null ? tenantAlvo.getId() : null;

        String telefone = request.telefoneWhatsApp().replaceAll("[^0-9]", "");
        boolean telExiste = (tenantId != null)
                ? usuarioRepository.existsByTenantIdAndTelefoneWhatsApp(tenantId, telefone)
                : usuarioRepository.existsByTelefoneWhatsApp(telefone);
        if (telExiste) {
            throw new RegraNegocioException("O WhatsApp informado já está cadastrado neste estabelecimento.");
        }

        String email = (request.email() != null && !request.email().isBlank()) 
                ? request.email().toLowerCase().trim() 
                : null;

        if (email != null) {
            boolean emailExiste = (tenantId != null)
                    ? usuarioRepository.existsByTenantIdAndEmailIgnoreCase(tenantId, email)
                    : usuarioRepository.existsByEmail(email);
            if (emailExiste) {
                throw new RegraNegocioException("O e-mail informado já está cadastrado neste estabelecimento.");
            }
        }

        Usuario usuario = Usuario.builder()
                .nome(request.nome().trim())
                .email(email)
                .telefoneWhatsApp(telefone)
                .senhaHash(passwordEncoder.encode(request.senha()))
                .role(Role.ROLE_CLIENTE)
                .tenant(tenantAlvo)
                .primeiroAcesso(false)
                .ativo(true)
                .build();

        usuario = usuarioRepository.save(usuario);
        String token = jwtService.gerarToken(usuario);

        ClinicaTenant t = usuario.getTenant();
        return new AuthResponse(
                token,
                usuario.getId(),
                usuario.getNome(),
                usuario.getEmail(),
                usuario.getTelefoneWhatsApp(),
                usuario.getRole(),
                usuario.getPrimeiroAcesso(),
                t != null ? t.getSlug() : null,
                t != null ? t.getNomeEmpresa() : null,
                t != null ? t.getLogoUrl() : null,
                t != null && t.getSetor() != null ? t.getSetor().name() : null
        );
    }

    @Transactional
    public AuthResponse registrarAdminMaster(RegisterRequest request) {
        if (usuarioRepository.countByRole(Role.ROLE_ADMIN) > 0) {
            throw new RegraNegocioException("O sistema já possui um Administrador Master cadastrado.");
        }

        String telefone = request.telefoneWhatsApp().replaceAll("[^0-9]", "");
        String email = (request.email() != null && !request.email().isBlank()) 
                ? request.email().toLowerCase().trim() 
                : "admin@estetica.local";

        if (usuarioRepository.existsByEmail(email)) {
            throw new RegraNegocioException("O e-mail informado já está cadastrado.");
        }

        Usuario admin = Usuario.builder()
                .nome(request.nome().trim())
                .email(email)
                .telefoneWhatsApp(telefone)
                .senhaHash(passwordEncoder.encode(request.senha()))
                .role(Role.ROLE_ADMIN)
                .primeiroAcesso(false)
                .ativo(true)
                .build();

        admin = usuarioRepository.save(admin);
        String token = jwtService.gerarToken(admin);

        return new AuthResponse(
                token,
                admin.getId(),
                admin.getNome(),
                admin.getEmail(),
                admin.getTelefoneWhatsApp(),
                admin.getRole(),
                admin.getPrimeiroAcesso(),
                null,
                null,
                null,
                null
        );
    }

    public AuthResponse autenticar(LoginRequest request) {
        String iden = request.getIdentificador();
        if (iden.isBlank()) {
            throw new BadCredentialsException("Informe seu login, WhatsApp ou e-mail para acessar.");
        }

        String slugAmbiente = extrairSlugDoAmbiente(request);
        if (slugAmbiente == null || slugAmbiente.isBlank()) {
            slugAmbiente = "agendoou";
        }
        slugAmbiente = slugAmbiente.toLowerCase().trim();

        // =========================================================================
        // 1. TENTA AUTENTICAR COMO LOJISTA (TABELA DEDICADA tb_lojista)
        // =========================================================================
        Lojista lojista = lojistaRepository.findByLoginIgnoreCase(iden)
                .or(() -> lojistaRepository.findByEmailIgnoreCase(iden))
                .orElse(null);

        if (lojista == null) {
            String digits = iden.replaceAll("[^0-9]", "");
            if (digits.length() >= 8) {
                lojista = lojistaRepository.findByTelefoneWhatsApp(digits)
                        .or(() -> lojistaRepository.findByTelefoneWhatsApp(iden))
                        .orElse(null);
            }
        }

        if (lojista != null) {
            return autenticarLojista(lojista, request, slugAmbiente);
        }

        // =========================================================================
        // 2. TENTA AUTENTICAR COMO USUÁRIO (tb_usuario: ADMIN MASTER, ESPECIALISTA)
        // =========================================================================
        final String targetSlug = slugAmbiente;
        Usuario usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByLoginIgnoreCase(iden), targetSlug);

        if (usuario == null) {
            usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByEmailIgnoreCase(iden.trim()), targetSlug);
        }

        if (usuario == null) {
            String digits = iden.replaceAll("[^0-9]", "");
            if (digits.length() >= 8) {
                usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByTelefoneWhatsApp(digits), targetSlug);
                if (usuario == null) {
                    usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByTelefoneWhatsApp(iden), targetSlug);
                }
            }
        }

        if (usuario == null) {
            usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByNomeIgnoreCase(iden.trim()), targetSlug);
        }

        if (usuario == null) {
            throw new BadCredentialsException("Login ou usuário inválido.");
        }

        return autenticarUsuario(usuario, request, slugAmbiente);
    }

    private boolean isSlugPortalPrincipal(String slug) {
        return "agendoou".equalsIgnoreCase(slug)
                || "estetica".equalsIgnoreCase(slug)
                || "localhost".equalsIgnoreCase(slug);
    }

    private Usuario selecionarUsuarioDoAmbiente(List<Usuario> candidatos, String slugAmbiente) {
        if (candidatos == null || candidatos.isEmpty()) return null;

        // REGRA ESTRITA DE ISOLAMENTO MULTI-TENANT POR SUBDOMÍNIO:
        // Cada usuário (Admin ou Especialista) só é localizado se pertencer exatamente ao subdomínio (slugAmbiente) acessado!
        return candidatos.stream()
                .filter(u -> {
                    boolean isMaster = "admin@logistadigital.com.br".equalsIgnoreCase(u.getEmail())
                            || (u.getTenant() == null && u.getRole() == Role.ROLE_ADMIN);
                    if (isMaster) {
                        return isSlugPortalPrincipal(slugAmbiente);
                    }
                    if (u.getTenant() != null && u.getTenant().getSlug() != null) {
                        String tSlug = u.getTenant().getSlug().trim();
                        return slugAmbiente.equalsIgnoreCase(tSlug);
                    }
                    return false;
                })
                .findFirst()
                .orElse(null);
    }

    private AuthResponse autenticarLojista(Lojista lojista, LoginRequest request, String slugAmbiente) {
        String lojistaSlug = lojista.getSlug();

        // REGRA ESTRITA DE ISOLAMENTO DE LINK / DOMÍNIO:
        // O lojista SÓ pode fazer login no seu próprio link/subdomínio (ex: https://luizodonelcoefur.agendoousistemas.com.br/login)!
        // Caso tente logar no portal principal (agendoou) ou no link de outro lojista, é estritamente barrado!
        if (lojistaSlug == null || !slugAmbiente.equalsIgnoreCase(lojistaSlug.trim())) {
            throw new BadCredentialsException("Acesso negado: Utilize o link exclusivo da sua empresa (https://" + (lojistaSlug != null ? lojistaSlug : "sua-empresa") + ".agendoousistemas.com.br/login) para entrar.");
        }

        if (!passwordEncoder.matches(request.senha(), lojista.getSenhaHash())) {
            throw new BadCredentialsException("Login ou usuário inválido.");
        }

        // Validação de Pagamento PIX Inicial OU Assinatura Mensal / Trial Vencido
        LocalDateTime agora = LocalDateTime.now();
        boolean isTrialAtivo = "TRIAL".equalsIgnoreCase(lojista.getStatusPagamento())
                && lojista.getDataVencimento() != null
                && agora.isBefore(lojista.getDataVencimento());
        boolean pendenteInicial = !isTrialAtivo && (!"APROVADO".equalsIgnoreCase(lojista.getStatusPagamento()) || Boolean.FALSE.equals(lojista.getAtivo()));
        boolean assinaturaVencida = !isTrialAtivo && lojista.getDataVencimento() != null && agora.isAfter(lojista.getDataVencimento());

        if (pendenteInicial || assinaturaVencida) {
            String payIdAtual = assinaturaVencida ? lojista.getRenovacaoPaymentId() : lojista.getAsaasPaymentId();
            String pixCopiaColaAtual = assinaturaVencida ? lojista.getRenovacaoPixCopiaCola() : lojista.getPixCopiaCola();
            String pixQrAtual = assinaturaVencida ? lojista.getRenovacaoPixQrCodeBase64() : lojista.getPixQrCodeBase64();
            boolean precisaGerarNovoPix = (pixQrAtual == null || pixCopiaColaAtual == null)
                    || (assinaturaVencida && lojista.getRenovacaoCriadaEm() != null && lojista.getRenovacaoCriadaEm().isBefore(agora.minusMinutes(25)));

            if (precisaGerarNovoPix) {
                try {
                    ClinicaTenant tenant = tenantRepository.findBySlugIgnoreCase(lojistaSlug).orElse(null);
                    if (tenant != null) {
                        BigDecimal valorCobrar = lojista.getValorAdesao() != null ? lojista.getValorAdesao() : new BigDecimal("99.90");
                        String desc = assinaturaVencida
                                ? "Renovação Mensal da Assinatura Agendoou - " + lojista.getNomeEmpresa()
                                : "Ativação Assinatura Agendoou - " + lojista.getNomeEmpresa();
                        String extRef = "AGENDOOU|LOJISTA-" + lojista.getId() + "|MENSAL";
                        AsaasService.AsaasCheckoutResult asaas = asaasService.criarCobrancaAssinatura(
                                tenant,
                                lojista,
                                valorCobrar,
                                "MENSAL",
                                "PIX",
                                1,
                                desc,
                                extRef,
                                null,
                                null
                        );
                        if (asaas != null && asaas.paymentId() != null) {
                            payIdAtual = asaas.paymentId();
                            pixCopiaColaAtual = asaas.pixCopiaCola();
                            pixQrAtual = asaas.pixQrCodeBase64();
                            if (asaas.subscriptionId() != null) {
                                lojista.setAsaasSubscriptionId(asaas.subscriptionId());
                            }
                            if (assinaturaVencida) {
                                lojista.setRenovacaoPaymentId(payIdAtual);
                                lojista.setRenovacaoPixCopiaCola(pixCopiaColaAtual);
                                lojista.setRenovacaoPixQrCodeBase64(pixQrAtual);
                                lojista.setRenovacaoCriadaEm(agora);
                            } else {
                                lojista.setAsaasPaymentId(payIdAtual);
                                lojista.setPixCopiaCola(pixCopiaColaAtual);
                                lojista.setPixQrCodeBase64(pixQrAtual);
                            }
                            lojista = lojistaRepository.save(lojista);
                        }
                    }
                } catch (Exception ex) {
                    log.warn("[AuthService] Falha ao gerar PIX Asaas no login pendente: {}", ex.getMessage());
                }
            }

            BigDecimal valorPendente = lojista.getValorAdesao() != null ? lojista.getValorAdesao() : new BigDecimal("99.90");
            String msgPendencia = assinaturaVencida
                    ? "Sua assinatura venceu. Realize o pagamento PIX de renovação (R$ " + valorPendente + ") para reativar seu painel."
                    : "O seu acesso está aguardando a confirmação do pagamento PIX de ativação (R$ " + valorPendente + ").";

            throw new PagamentoPendenteException(
                    msgPendencia,
                    payIdAtual,
                    pixCopiaColaAtual,
                    pixQrAtual,
                    valorPendente
            );
        }

        String token = jwtService.gerarToken(lojista);

        ClinicaTenant tenantLojista = tenantRepository.findBySlugIgnoreCase(lojista.getSlug()).orElse(null);
        String nomeEmp = tenantLojista != null ? tenantLojista.getNomeEmpresa() : (lojista.getNomeEmpresa() != null ? lojista.getNomeEmpresa() : lojista.getNomeResponsavel());
        String logo = tenantLojista != null ? tenantLojista.getLogoUrl() : lojista.getLogoUrl();

        String setorLojista = lojista.getSetor() != null ? lojista.getSetor().name() : (tenantLojista != null && tenantLojista.getSetor() != null ? tenantLojista.getSetor().name() : "CLINICA_ESTETICA");

        return new AuthResponse(
                token,
                lojista.getId(),
                lojista.getNomeResponsavel(),
                lojista.getEmail(),
                lojista.getTelefoneWhatsApp(),
                Role.ROLE_ADMIN,
                false,
                lojista.getSlug(),
                nomeEmp,
                logo,
                setorLojista
        );
    }

    private AuthResponse autenticarUsuario(Usuario usuario, LoginRequest request, String slugAmbiente) {
        boolean isMasterAdmin = "admin@logistadigital.com.br".equalsIgnoreCase(usuario.getEmail()) 
                || (usuario.getTenant() == null && usuario.getRole() == Role.ROLE_ADMIN);

        ClinicaTenant tenant = usuario.getTenant();
        String userSlug = tenant != null ? tenant.getSlug() : null;

        // REGRA ESTRITA DE ACESSO DE LINK / DOMÍNIO:
        if (isMasterAdmin) {
            // Administrador Master: acessa apenas pelo portal principal (agendoou) ou localhost
            if (!isSlugPortalPrincipal(slugAmbiente)) {
                throw new BadCredentialsException("Login ou usuário inválido.");
            }
        } else {
            // Especialista ou Admin da Loja: SÓ pode acessar pelo subdomínio exclusivo da própria empresa!
            boolean ambienteValido = userSlug != null && slugAmbiente.equalsIgnoreCase(userSlug.trim());
            if (!ambienteValido) {
                throw new BadCredentialsException("Acesso negado: Utilize o link exclusivo do seu estabelecimento para entrar.");
            }
        }

        if (usuario.getRole() == Role.ROLE_CLIENTE || "SEM_LOGIN".equals(usuario.getSenhaHash())) {
            throw new BadCredentialsException("Login exclusivo para Administradores e Especialistas. Clientes agendam diretamente pelo catálogo sem necessidade de login.");
        }

        // Qualquer especialista ou administrador faz login direto com a senha cadastrada
        if (Boolean.TRUE.equals(usuario.getPrimeiroAcesso())) {
            usuario.setPrimeiroAcesso(false);
            usuario = usuarioRepository.save(usuario);
        }

        boolean senhaBate = usuario.getSenhaHash() != null && passwordEncoder.matches(request.senha(), usuario.getSenhaHash());
        if (!senhaBate) {
            throw new BadCredentialsException("Login ou usuário inválido.");
        }

        if (tenant != null && Boolean.FALSE.equals(tenant.getAtivo())) {
            throw new RegraNegocioException("Este estabelecimento está temporariamente desativado. Entre em contato com o suporte.");
        }

        if (!isMasterAdmin && tenant != null) {
            Lojista lojistaDono = lojistaRepository.findBySlugIgnoreCase(tenant.getSlug()).orElse(null);
            LocalDateTime venc = lojistaDono != null && lojistaDono.getDataVencimento() != null
                    ? lojistaDono.getDataVencimento()
                    : tenant.getDataVencimento();
            if (venc != null && LocalDateTime.now().isAfter(venc)) {
                throw new RegraNegocioException("A assinatura deste estabelecimento está vencida. Solicite ao administrador a renovação no painel.");
            }
        }

        if (!usuario.isEnabled()) {
            throw new RegraNegocioException("Usuário inativo. Entre em contato com o responsável.");
        }

        String token = jwtService.gerarToken(usuario);

        ClinicaTenant t = usuario.getTenant();
        return new AuthResponse(
                token,
                usuario.getId(),
                usuario.getNome(),
                usuario.getEmail(),
                usuario.getTelefoneWhatsApp(),
                usuario.getRole(),
                usuario.getPrimeiroAcesso(),
                t != null ? t.getSlug() : null,
                t != null ? t.getNomeEmpresa() : null,
                t != null ? t.getLogoUrl() : null,
                t != null && t.getSetor() != null ? t.getSetor().name() : null
        );
    }

    private String extrairSlugDoAmbiente(LoginRequest request) {
        return extrairSlugDeParametros(
                request != null ? request.slug() : null,
                request != null ? request.host() : null,
                request != null ? request.origin() : null
        );
    }

    private String extrairSlugDeParametros(String slugBody, String hostBody, String originBody) {
        // Prioriza o cabeçalho real da requisição HTTP em produção para evitar spoofing via JSON body
        String headerSlug = tenantResolverService.extrairSlugDaRequisicaoHttp();
        if (headerSlug != null && !headerSlug.isBlank() && !isSlugPortalPrincipal(headerSlug)) {
            return headerSlug.toLowerCase().trim();
        }

        if (slugBody != null && !slugBody.isBlank()) {
            return slugBody.toLowerCase().trim();
        }

        String host = hostBody;
        if (host == null || host.isBlank()) {
            host = originBody;
        }
        if ((host == null || host.isBlank()) && httpServletRequest != null) {
            host = httpServletRequest.getHeader("X-Forwarded-Host");
            if (host == null || host.isBlank()) {
                host = httpServletRequest.getHeader("Host");
            }
            if (host == null || host.isBlank()) {
                host = httpServletRequest.getHeader("Origin");
            }
        }
        if (host == null || host.isBlank()) return "agendoou";

        host = host.toLowerCase().trim()
                .replace("https://", "")
                .replace("http://", "");

        int slashIdx = host.indexOf('/');
        if (slashIdx >= 0) host = host.substring(0, slashIdx);

        int colonIdx = host.indexOf(':');
        if (colonIdx >= 0) host = host.substring(0, colonIdx);

        if (host.endsWith(".agendoousistemas.com.br")) {
            String sub = host.substring(0, host.indexOf(".agendoousistemas.com.br")).trim();
            return (sub.isBlank() || sub.equals("www")) ? "agendoou" : sub;
        }

        if (host.endsWith(".logistadigital.com.br")) {
            String sub = host.substring(0, host.indexOf(".logistadigital.com.br")).trim();
            return (sub.isBlank() || sub.equals("www")) ? "agendoou" : sub;
        }

        if (host.equals("agendoousistemas.com.br") || host.equals("logistadigital.com.br") || host.equals("estetica.local") || host.equals("agendoou.local")) {
            return "agendoou";
        }

        if (!host.equals("localhost") && !host.equals("127.0.0.1") && !host.matches("^\\d+\\.\\d+\\.\\d+\\.\\d+$")) {
            return host;
        }

        return "agendoou";
    }

    // =========================================================================
    // PRIMEIRO ACESSO: DEFINIÇÃO DE SENHA PARA ESPECIALISTAS
    // =========================================================================
    @Transactional(readOnly = true)
    public VerificarPrimeiroAcessoResponse verificarPrimeiroAcesso(String telefone) {
        String digits = telefone != null ? telefone.replaceAll("[^0-9]", "") : "";
        if (digits.isBlank()) {
            return new VerificarPrimeiroAcessoResponse(false, "", false);
        }

        String slugAmbiente = extrairSlugDoAmbiente(null);
        Usuario usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByTelefoneWhatsApp(digits), slugAmbiente);
        if (usuario == null && telefone != null) {
            usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByTelefoneWhatsApp(telefone), slugAmbiente);
        }

        if (usuario == null || usuario.getRole() == Role.ROLE_CLIENTE) {
            return new VerificarPrimeiroAcessoResponse(false, "", false);
        }

        boolean precisaPrimeiroAcesso = Boolean.TRUE.equals(usuario.getPrimeiroAcesso()) || usuario.getSenhaHash() == null;
        return new VerificarPrimeiroAcessoResponse(true, usuario.getNome(), precisaPrimeiroAcesso);
    }

    @Transactional
    public AuthResponse primeiroAcesso(PrimeiroAcessoRequest request) {
        String digits = request.telefoneWhatsApp().replaceAll("[^0-9]", "");
        String slugAmbiente = extrairSlugDoAmbiente(null);
        Usuario usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByTelefoneWhatsApp(digits), slugAmbiente);
        if (usuario == null) {
            usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByTelefoneWhatsApp(request.telefoneWhatsApp()), slugAmbiente);
        }
        if (usuario == null || usuario.getRole() == Role.ROLE_CLIENTE) {
            throw new RegraNegocioException("Nenhum especialista cadastrado encontrado neste link com o WhatsApp: " + request.telefoneWhatsApp());
        }

        if (!usuario.isEnabled()) {
            throw new RegraNegocioException("Usuário inativo. Entre em contato com o responsável.");
        }

        if (!Boolean.TRUE.equals(usuario.getPrimeiroAcesso()) && usuario.getSenhaHash() != null) {
            throw new RegraNegocioException("Sua senha já foi definida anteriormente. Use o login normal ou peça a redefinição ao administrador.");
        }

        usuario.setSenhaHash(passwordEncoder.encode(request.novaSenha()));
        usuario.setPrimeiroAcesso(false);
        usuario = usuarioRepository.save(usuario);

        String token = jwtService.gerarToken(usuario);

        ClinicaTenant t = usuario.getTenant();
        return new AuthResponse(
                token,
                usuario.getId(),
                usuario.getNome(),
                usuario.getEmail(),
                usuario.getTelefoneWhatsApp(),
                usuario.getRole(),
                false,
                t != null ? t.getSlug() : null,
                t != null ? t.getNomeEmpresa() : null,
                t != null ? t.getLogoUrl() : null,
                t != null && t.getSetor() != null ? t.getSetor().name() : null
        );
    }

    @Transactional
    public void alterarSenhaAutenticado(Object principal, String novaSenha) {
        if (novaSenha == null || novaSenha.trim().length() < 6) {
            throw new RegraNegocioException("A nova senha deve ter no mínimo 6 caracteres.");
        }
        String hash = passwordEncoder.encode(novaSenha.trim());

        if (principal instanceof Usuario usuario) {
            Usuario u = usuarioRepository.findById(usuario.getId())
                    .orElseThrow(() -> new RegraNegocioException("Usuário não encontrado."));
            u.setSenhaHash(hash);
            u.setPrimeiroAcesso(false);
            usuarioRepository.save(u);
            return;
        }

        if (principal instanceof Lojista lojista) {
            Lojista l = lojistaRepository.findById(lojista.getId())
                    .orElseThrow(() -> new RegraNegocioException("Lojista não encontrado."));
            l.setSenhaHash(hash);
            lojistaRepository.save(l);
            return;
        }

        throw new BadCredentialsException("Sessão inválida para alteração de senha.");
    }

    // =========================================================================
    // RECUPERAÇÃO DE SENHA VIA CÓDIGO OTP (WHATSAPP)
    // =========================================================================
    private record ContaRecuperacao(String tipo, Long id, String nome, String telefoneWhatsApp) {}

    private ContaRecuperacao localizarContaParaRecuperacao(String identificador, String slugAmbiente) {
        if (identificador == null || identificador.isBlank()) return null;
        String iden = identificador.trim();
        String digits = iden.replaceAll("[^0-9]", "");

        Lojista lojista = lojistaRepository.findByLoginIgnoreCase(iden)
                .or(() -> lojistaRepository.findByEmailIgnoreCase(iden))
                .orElse(null);
        if (lojista == null && digits.length() >= 8) {
            lojista = lojistaRepository.findByTelefoneWhatsApp(digits)
                    .or(() -> lojistaRepository.findByTelefoneWhatsApp(iden))
                    .orElse(null);
        }
        if (lojista != null && lojista.getSlug() != null && lojista.getSlug().equalsIgnoreCase(slugAmbiente)) {
            return new ContaRecuperacao("LOJISTA", lojista.getId(), lojista.getNomeResponsavel(), lojista.getTelefoneWhatsApp());
        }

        Usuario usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByLoginIgnoreCase(iden), slugAmbiente);
        if (usuario == null) {
            usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByEmailIgnoreCase(iden), slugAmbiente);
        }
        if (usuario == null && digits.length() >= 8) {
            usuario = selecionarUsuarioDoAmbiente(usuarioRepository.findAllByTelefoneWhatsApp(digits), slugAmbiente);
        }
        if (usuario != null && usuario.getRole() != Role.ROLE_CLIENTE) {
            return new ContaRecuperacao("USUARIO", usuario.getId(), usuario.getNome(), usuario.getTelefoneWhatsApp());
        }
        return null;
    }

    @Transactional
    public EsqueciSenhaResponse solicitarRecuperacaoSenha(EsqueciSenhaRequest request) {
        String slugAmbiente = extrairSlugDeParametros(request.slug(), request.host(), request.origin());
        ContaRecuperacao conta = localizarContaParaRecuperacao(request.identificador(), slugAmbiente);

        String respostaGenerica = "Se os dados estiverem cadastrados neste estabelecimento, enviamos um código de 6 dígitos para o WhatsApp vinculado (válido por 15 minutos).";

        if (conta == null || conta.telefoneWhatsApp() == null || conta.telefoneWhatsApp().isBlank()) {
            log.info("[AuthService] Solicitação de recuperação ignorada silenciosamente (conta não localizada no ambiente {}).", slugAmbiente);
            return new EsqueciSenhaResponse(respostaGenerica, "WHATSAPP");
        }

        // Invalida tokens anteriores ainda abertos
        List<com.estetica.model.PasswordResetToken> abertos =
                passwordResetTokenRepository.findByTipoContaAndContaIdAndUsadoFalse(conta.tipo(), conta.id());
        for (var t : abertos) {
            t.setUsado(true);
        }
        if (!abertos.isEmpty()) {
            passwordResetTokenRepository.saveAll(abertos);
        }

        String codigo = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        com.estetica.model.PasswordResetToken resetToken = com.estetica.model.PasswordResetToken.builder()
                .tipoConta(conta.tipo())
                .contaId(conta.id())
                .slugAmbiente(slugAmbiente)
                .codigoHash(passwordEncoder.encode(codigo))
                .expiraEm(LocalDateTime.now().plusMinutes(OTP_EXPIRACAO_MINUTOS))
                .tentativas(0)
                .usado(false)
                .criadoEm(LocalDateTime.now())
                .build();
        passwordResetTokenRepository.save(resetToken);

        notificacaoService.enviarCodigoRecuperacaoSenha(conta.telefoneWhatsApp(), conta.nome(), codigo);
        log.info("[AuthService] Código OTP de recuperação gerado para {} #{} (ambiente={}).", conta.tipo(), conta.id(), slugAmbiente);

        return new EsqueciSenhaResponse(respostaGenerica, "WHATSAPP");
    }

    @Transactional
    public void redefinirSenhaComCodigo(RedefinirSenhaRequest request) {
        String slugAmbiente = extrairSlugDeParametros(request.slug(), request.host(), request.origin());
        ContaRecuperacao conta = localizarContaParaRecuperacao(request.identificador(), slugAmbiente);

        if (conta == null) {
            throw new RegraNegocioException("Código inválido ou expirado. Solicite um novo código.");
        }

        com.estetica.model.PasswordResetToken token = passwordResetTokenRepository
                .findTopByTipoContaAndContaIdAndUsadoFalseOrderByCriadoEmDesc(conta.tipo(), conta.id())
                .orElseThrow(() -> new RegraNegocioException("Código inválido ou expirado. Solicite um novo código."));

        if (LocalDateTime.now().isAfter(token.getExpiraEm())) {
            token.setUsado(true);
            passwordResetTokenRepository.save(token);
            throw new RegraNegocioException("O código expirou. Solicite um novo código de recuperação.");
        }

        if (token.getTentativas() >= OTP_MAX_TENTATIVAS) {
            token.setUsado(true);
            passwordResetTokenRepository.save(token);
            throw new RegraNegocioException("Limite de tentativas excedido. Solicite um novo código.");
        }

        String codigoLimpo = request.codigo().replaceAll("\\D", "");
        if (!passwordEncoder.matches(codigoLimpo, token.getCodigoHash())) {
            token.setTentativas(token.getTentativas() + 1);
            if (token.getTentativas() >= OTP_MAX_TENTATIVAS) {
                token.setUsado(true);
            }
            passwordResetTokenRepository.save(token);
            throw new RegraNegocioException("Código de verificação incorreto.");
        }

        String novaSenhaHash = passwordEncoder.encode(request.novaSenha().trim());
        if ("LOJISTA".equals(conta.tipo())) {
            Lojista lojista = lojistaRepository.findById(conta.id())
                    .orElseThrow(() -> new RegraNegocioException("Conta não encontrada."));
            lojista.setSenhaHash(novaSenhaHash);
            lojistaRepository.save(lojista);
        } else {
            Usuario usuario = usuarioRepository.findById(conta.id())
                    .orElseThrow(() -> new RegraNegocioException("Conta não encontrada."));
            usuario.setSenhaHash(novaSenhaHash);
            usuario.setPrimeiroAcesso(false);
            usuarioRepository.save(usuario);
        }

        token.setUsado(true);
        passwordResetTokenRepository.save(token);
        log.info("[AuthService] Senha redefinida com sucesso via OTP para {} #{}.", conta.tipo(), conta.id());
    }
}

