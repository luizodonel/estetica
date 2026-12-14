package com.estetica;

import com.estetica.config.JwtService;
import com.estetica.model.*;
import com.estetica.repository.*;
import com.estetica.service.NotificacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CommercialReadinessSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private ClinicaTenantRepository tenantRepository;
    @Autowired private LojistaRepository lojistaRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProcedimentoRepository procedimentoRepository;
    @Autowired private ProfissionalRepository profissionalRepository;
    @Autowired private HorarioTrabalhoRepository horarioTrabalhoRepository;
    @Autowired private AgendamentoRepository agendamentoRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;

    @MockBean private NotificacaoService notificacaoService;

    private ClinicaTenant tenantA;
    private Lojista lojistaA;
    private String tokenA;

    private ClinicaTenant tenantB;
    private Lojista lojistaB;

    private Usuario masterAdmin;
    private Usuario profissionalA;
    private Usuario clienteB;

    @BeforeEach
    void setup() {
        passwordResetTokenRepository.deleteAll();
        agendamentoRepository.deleteAll();
        horarioTrabalhoRepository.deleteAll();
        profissionalRepository.deleteAll();
        procedimentoRepository.deleteAll();
        categoriaRepository.deleteAll();
        usuarioRepository.deleteAll();
        tenantRepository.deleteAll();
        lojistaRepository.deleteAll();

        masterAdmin = usuarioRepository.save(Usuario.builder()
                .nome("Admin Master")
                .email("admin@logistadigital.com.br")
                .telefoneWhatsApp("11900000000")
                .senhaHash(passwordEncoder.encode("MasterSecret!2026"))
                .role(Role.ROLE_ADMIN)
                .tenant(null)
                .ativo(true)
                .build());

        lojistaA = lojistaRepository.save(Lojista.builder()
                .nomeEmpresa("Clinica Alpha")
                .setor(SetorAtuacao.CLINICA_ESTETICA)
                .slug("alpha")
                .linkPersonalizado("https://alpha.agendoousistemas.com.br/")
                .linkLogin("https://alpha.agendoousistemas.com.br/login")
                .nomeResponsavel("Ana Alpha")
                .login("anaalpha")
                .email("ana@alpha.com")
                .telefoneWhatsApp("11911111111")
                .senhaHash(passwordEncoder.encode("SenhaAlpha123"))
                .statusPagamento("APROVADO")
                .planoContratado("STARTER")
                .dataVencimento(LocalDateTime.now().plusDays(20))
                .ativo(true)
                .build());

        tenantA = tenantRepository.save(ClinicaTenant.builder()
                .nomeEmpresa("Clinica Alpha")
                .setor(SetorAtuacao.CLINICA_ESTETICA)
                .slug("alpha")
                .linkPersonalizado("https://alpha.agendoousistemas.com.br/")
                .lojista(lojistaA)
                .telefoneWhatsApp("11911111111")
                .statusPagamento("APROVADO")
                .planoContratado("STARTER")
                .dataVencimento(LocalDateTime.now().plusDays(20))
                .ativo(true)
                .build());

        tokenA = jwtService.gerarToken(lojistaA);

        lojistaB = lojistaRepository.save(Lojista.builder()
                .nomeEmpresa("Clinica Beta")
                .setor(SetorAtuacao.CLINICA_ESTETICA)
                .slug("beta")
                .linkPersonalizado("https://beta.agendoousistemas.com.br/")
                .linkLogin("https://beta.agendoousistemas.com.br/login")
                .nomeResponsavel("Bruno Beta")
                .login("brunobeta")
                .email("bruno@beta.com")
                .telefoneWhatsApp("11922222222")
                .senhaHash(passwordEncoder.encode("SenhaBeta123"))
                .statusPagamento("APROVADO")
                .planoContratado("PRO")
                .asaasPaymentId("pay_beta_001")
                .dataVencimento(LocalDateTime.now().plusDays(20))
                .ativo(true)
                .build());

        tenantB = tenantRepository.save(ClinicaTenant.builder()
                .nomeEmpresa("Clinica Beta")
                .setor(SetorAtuacao.CLINICA_ESTETICA)
                .slug("beta")
                .linkPersonalizado("https://beta.agendoousistemas.com.br/")
                .lojista(lojistaB)
                .telefoneWhatsApp("11922222222")
                .statusPagamento("APROVADO")
                .planoContratado("PRO")
                .asaasPaymentId("pay_beta_001")
                .dataVencimento(LocalDateTime.now().plusDays(20))
                .ativo(true)
                .build());

        profissionalA = usuarioRepository.save(Usuario.builder()
                .nome("Dra Camila")
                .login("dracamila")
                .email("camila@alpha.com")
                .telefoneWhatsApp("11933333333")
                .senhaHash(passwordEncoder.encode("MinhaSenhaForte!99"))
                .role(Role.ROLE_PROFISSIONAL)
                .tenant(tenantA)
                .ativo(true)
                .build());

        clienteB = usuarioRepository.save(Usuario.builder()
                .nome("Cliente Beta")
                .email("cliente@beta.com")
                .telefoneWhatsApp("11944444444")
                .senhaHash("SEM_LOGIN")
                .role(Role.ROLE_CLIENTE)
                .tenant(tenantB)
                .ativo(true)
                .build());
    }

    @Test
    @DisplayName("Segurança: Backdoor '123456' não deve mais autenticar especialista nem sobrescrever sua senha")
    void backdoor123456NaoDeveFuncionarParaProfissional() throws Exception {
        String hashOriginal = profissionalA.getSenhaHash();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "login": "camila@alpha.com",
                                  "senha": "123456",
                                  "slug": "alpha"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        Usuario atualizado = usuarioRepository.findById(profissionalA.getId()).orElseThrow();
        assertThat(atualizado.getSenhaHash()).isEqualTo(hashOriginal);
    }

    @Test
    @DisplayName("Segurança: Upload sem autenticação deve retornar 401 e arquivo falso .jpg deve retornar 415")
    void uploadProtegidoEValidacaoMagicBytes() throws Exception {
        MockMultipartFile fakeImage = new MockMultipartFile(
                "file", "evil.jpg", "image/jpeg", "<script>alert(1)</script>".getBytes());

        mockMvc.perform(multipart("/api/v1/uploads").file(fakeImage))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(multipart("/api/v1/uploads").file(fakeImage)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    @DisplayName("Multi-Tenant IDOR: Lojista Alpha não pode alterar Admin Master nem cliente da Clínica Beta")
    void idorUsuarioControllerBloqueado() throws Exception {
        String payload = """
                {
                  "nome": "Hacked",
                  "email": "hack@evil.com",
                  "telefoneWhatsApp": "11999998888",
                  "senha": "hackedpassword"
                }
                """;

        // Tentativa de sobrescrever senha do Admin Master (tenant == null)
        mockMvc.perform(put("/api/v1/usuarios/clientes/" + masterAdmin.getId())
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());

        // Tentativa de alterar cliente do tenant B
        mockMvc.perform(put("/api/v1/usuarios/clientes/" + clienteB.getId())
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Multi-Tenant IDOR: Lojista Alpha não pode consultar assinatura da Clínica Beta via ?slug=beta")
    void idorAssinaturaBloqueado() throws Exception {
        mockMvc.perform(get("/api/v1/onboarding/assinatura")
                        .param("slug", "beta")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest());

        // Consulta da própria assinatura funciona
        mockMvc.perform(get("/api/v1/onboarding/assinatura")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeEmpresa").value("Clinica Alpha"))
                .andExpect(jsonPath("$.planoAtual").value("STARTER"));
    }

    @Test
    @DisplayName("Planos: Plano STARTER deve bloquear cadastro do 3º profissional ativo")
    void limiteProfissionaisPlanoStarter() throws Exception {
        for (int i = 1; i <= 2; i++) {
            mockMvc.perform(post("/api/v1/profissionais")
                            .header("Authorization", "Bearer " + tokenA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "nome": "Especialista %d",
                                      "telefoneWhatsApp": "1195555000%d",
                                      "especialidade": "Estética"
                                    }
                                    """.formatted(i, i)))
                    .andExpect(status().isCreated());
        }

        // 3º profissional deve ser bloqueado pelo limite do STARTER (2)
        mockMvc.perform(post("/api/v1/profissionais")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nome": "Especialista 3",
                                  "telefoneWhatsApp": "11955550003",
                                  "especialidade": "Estética"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Limite de profissionais")));
    }

    @Test
    @DisplayName("Assinatura Vencida: Tenant vencido não pode receber novos agendamentos públicos")
    void tenantVencidoBloqueiaAgendamentosPublicos() throws Exception {
        lojistaB.setDataVencimento(LocalDateTime.now().minusDays(2));
        lojistaRepository.save(lojistaB);
        tenantB.setDataVencimento(LocalDateTime.now().minusDays(2));
        tenantRepository.save(tenantB);

        Categoria cat = categoriaRepository.save(Categoria.builder()
                .nome("Facial").tenant(tenantB).ativo(true).ordemExibicao(1).setor(SetorAtuacao.CLINICA_ESTETICA).build());
        Procedimento proc = procedimentoRepository.save(Procedimento.builder()
                .categoria(cat).tenant(tenantB).titulo("Limpeza").duracaoMinutos(60)
                .preco(new BigDecimal("150.00")).ativo(true).build());
        Profissional prof = profissionalRepository.save(Profissional.builder()
                .tenant(tenantB).nome("Prof Beta").ativo(true).procedimentos(Set.of(proc)).build());
        for (DayOfWeek d : DayOfWeek.values()) {
            horarioTrabalhoRepository.save(HorarioTrabalho.builder()
                    .profissional(prof).diaSemana(d).horaInicio(LocalTime.of(8, 0))
                    .horaFim(LocalTime.of(20, 0)).ativo(true).build());
        }

        LocalDateTime amanha = LocalDateTime.now().plusDays(1).withHour(10).withMinute(0).withSecond(0).withNano(0);
        mockMvc.perform(post("/api/v1/agendamentos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "slug": "beta",
                                  "procedimentoId": %d,
                                  "profissionalId": %d,
                                  "dataHoraInicio": "%s",
                                  "clienteNome": "Maria Teste",
                                  "clienteTelefone": "11988887777"
                                }
                                """.formatted(proc.getId(), prof.getId(), amanha)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("temporariamente indisponível")));
    }

    @Test
    @DisplayName("Asaas Webhook: Rejeita token inválido e suspende acesso em caso de PAYMENT_REFUNDED")
    void webhookAsaasSegurancaEEstorno() throws Exception {
        String refundPayload = """
                {
                  "id": "evt_1",
                  "event": "PAYMENT_REFUNDED",
                  "payment": {
                    "id": "pay_beta_001",
                    "value": 99.90,
                    "status": "REFUNDED",
                    "externalReference": "AGENDOOU|LOJISTA-%d|PRO|MENSAL"
                  }
                }
                """.formatted(lojistaB.getId());

        // Token errado rejeitado
        mockMvc.perform(post("/api/v1/onboarding/webhook-asaas")
                        .header("asaas-access-token", "token-errado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refundPayload))
                .andExpect(status().isBadRequest());

        // Token correto processa estorno e suspende conta
        mockMvc.perform(post("/api/v1/onboarding/webhook-asaas")
                        .header("asaas-access-token", "test_webhook_secret_token_2026")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refundPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processed").value(true));

        Lojista lojistaAtualizado = lojistaRepository.findById(lojistaB.getId()).orElseThrow();
        assertThat(lojistaAtualizado.getAtivo()).isFalse();
        assertThat(lojistaAtualizado.getStatusPagamento()).isEqualTo("ESTORNADO");
    }

    @Test
    @DisplayName("Autenticação: Recuperação de senha via código OTP permite redefinir e logar")
    void recuperacaoSenhaOtpCompleta() throws Exception {
        mockMvc.perform(post("/api/v1/auth/esqueci-senha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "identificador": "camila@alpha.com",
                                  "slug": "alpha"
                                }
                                """))
                .andExpect(status().isOk());

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificacaoService).enviarCodigoRecuperacaoSenha(anyString(), anyString(), otpCaptor.capture());
        String codigoGerado = otpCaptor.getValue();
        assertThat(codigoGerado).matches("\\d{6}");

        mockMvc.perform(post("/api/v1/auth/redefinir-senha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "identificador": "camila@alpha.com",
                                  "codigo": "%s",
                                  "novaSenha": "NovaSenhaSegura!2026",
                                  "slug": "alpha"
                                }
                                """.formatted(codigoGerado)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "login": "camila@alpha.com",
                                  "senha": "NovaSenhaSegura!2026",
                                  "slug": "alpha"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    @DisplayName("LGPD/Onboarding: Cadastro de lojista exige aceite dos Termos de Uso e Política de Privacidade")
    void cadastroLojistaExigeAceiteTermos() throws Exception {
        mockMvc.perform(post("/api/v1/onboarding/lojista")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nomeEmpresa": "Studio Novo",
                                  "slug": "studionovo",
                                  "nomeResponsavel": "Carla Nova",
                                  "email": "carla@studionovo.com",
                                  "telefoneWhatsApp": "11977776666",
                                  "cpfCnpj": "52998224725",
                                  "senha": "SenhaValida123",
                                  "aceiteTermos": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Termos de Uso")));
    }

    @Test
    @DisplayName("Produção: Swagger UI deve estar bloqueado quando app.swagger.public=false")
    void swaggerBloqueadoEmProducao() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().isUnauthorized());
    }
}
