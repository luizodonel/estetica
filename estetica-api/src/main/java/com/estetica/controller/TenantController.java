package com.estetica.controller;

import com.estetica.dto.TenantDTOs.*;
import com.estetica.model.ClinicaTenant;
import com.estetica.repository.ClinicaTenantRepository;
import com.estetica.service.CupomDescontoService;
import com.estetica.service.PlanoAssinaturaService;
import com.estetica.service.TenantResolverService;
import com.estetica.service.TenantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/onboarding")
@RequiredArgsConstructor
@Tag(name = "Onboarding de Lojistas / Parceiros", description = "Cadastro exclusivo e configuração de lojas whitelabel")
public class TenantController {

    private final TenantService tenantService;
    private final TenantResolverService tenantResolverService;
    private final ClinicaTenantRepository tenantRepository;
    private final PlanoAssinaturaService planoAssinaturaService;
    private final CupomDescontoService cupomDescontoService;

    @GetMapping("/planos")
    @Operation(summary = "Lista os planos e valores vigentes (incluindo promoções ativas)")
    public ResponseEntity<List<PlanoAssinaturaDTO>> listarPlanos() {
        return ResponseEntity.ok(planoAssinaturaService.listarPlanosPublicos());
    }

    @GetMapping("/cupons/validar")
    @Operation(summary = "Valida um cupom de desconto para o plano e ciclo selecionados")
    public ResponseEntity<ValidarCupomResponse> validarCupom(
            @RequestParam String codigo,
            @RequestParam(required = false) String plano,
            @RequestParam(required = false) String ciclo) {
        return ResponseEntity.ok(cupomDescontoService.validarECalcularCupom(codigo, plano, ciclo));
    }

    @PostMapping("/lojista")
    @Operation(summary = "Cadastro exclusivo de novo lojista / clínica parceira com link personalizado e whitelabel")
    public ResponseEntity<CadastroLojistaResponse> cadastrarLojista(@Valid @RequestBody CadastroLojistaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tenantService.cadastrarLojista(request));
    }

    @GetMapping("/meu-tenant")
    @Operation(summary = "Recupera dados públicos e banner da clínica atual")
    public ResponseEntity<TenantPublicDTO> obterMeuTenant() {
        ClinicaTenant tenant = tenantResolverService.getTenantDoUsuarioAutenticado();
        if (tenant == null) {
            tenant = tenantRepository.findAll().stream().findFirst().orElse(null);
        }
        if (tenant == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(tenantService.toDTO(tenant));
    }

    @PutMapping("/banner")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Atualiza textos e chamada do banner da clínica pelo lojista")
    public ResponseEntity<TenantPublicDTO> atualizarBanner(@RequestBody AtualizarBannerRequest request) {
        return ResponseEntity.ok(tenantService.atualizarBanner(request));
    }

    @PutMapping("/identidade-visual")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Atualiza nome, logotipo e cores do sistema pelo administrador")
    public ResponseEntity<TenantPublicDTO> atualizarIdentidadeVisual(@RequestBody AtualizarIdentidadeVisualRequest request) {
        return ResponseEntity.ok(tenantService.atualizarIdentidadeVisual(request));
    }

    @GetMapping("/tenant/{slug}")
    @Operation(summary = "Recupera dados públicos de personalização (logo, cores, nome) pelo subdomínio / slug")
    public ResponseEntity<TenantPublicDTO> buscarPorSlug(@PathVariable String slug) {
        return ResponseEntity.ok(tenantService.buscarPorSlug(slug));
    }

    @GetMapping("/verificar-slug")
    @Operation(summary = "Verifica se um subdomínio/link personalizado está disponível")
    public ResponseEntity<Map<String, Boolean>> verificarSlug(@RequestParam String slug) {
        boolean disponivel = tenantService.verificarDisponibilidadeSlug(slug);
        return ResponseEntity.ok(Map.of("disponivel", disponivel));
    }

    @GetMapping("/status-pagamento/{paymentId}")
    @Operation(summary = "Consulta o status do pagamento no Asaas e libera o acesso caso aprovado")
    public ResponseEntity<StatusPagamentoResponse> consultarStatusPagamento(@PathVariable String paymentId) {
        return ResponseEntity.ok(tenantService.verificarStatusPagamento(paymentId));
    }

    @PostMapping("/webhook-asaas")
    @Operation(summary = "Webhook oficial do Asaas para confirmação instantânea de assinaturas PIX e Cartão")
    public ResponseEntity<Map<String, Object>> webhookAsaas(
            @RequestHeader(value = "asaas-access-token", required = false) String tokenHeader,
            @RequestBody(required = false) AsaasWebhookPayload payload) {
        boolean processado = tenantService.processarWebhookAsaas(tokenHeader, payload);
        return ResponseEntity.ok(Map.of("received", true, "processed", processado));
    }

    @GetMapping("/assinatura")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Consulta o status da assinatura e benefícios ativos")
    public ResponseEntity<AssinaturaStatusResponse> obterStatusAssinatura(@RequestParam(required = false) String slug) {
        return ResponseEntity.ok(tenantService.obterStatusAssinatura(slug));
    }

    @PostMapping("/assinatura/gerar-pix")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Gera assinatura/cobrança PIX no Asaas para o plano e ciclo selecionados")
    public ResponseEntity<AssinaturaStatusResponse> forcarGerarPixRenovacao(
            @RequestParam(required = false) String slug,
            @RequestParam(required = false) String plano,
            @RequestParam(required = false) String ciclo,
            @RequestParam(required = false) String cupom) {
        return ResponseEntity.ok(tenantService.forcarGerarPixRenovacao(slug, plano, ciclo, cupom));
    }

    @PostMapping("/assinatura/gerar-cartao")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Processa assinatura/cobrança por Cartão de Crédito via Checkout Transparente Asaas")
    public ResponseEntity<CheckoutCartaoResponse> gerarCheckoutCartao(
            @RequestBody CheckoutCartaoRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        String remoteIp = extrairIp(httpRequest);
        return ResponseEntity.ok(tenantService.pagarComCartaoTransparente(request, remoteIp));
    }

    @PostMapping("/assinatura/cancelar")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cancela a recorrência da assinatura do estabelecimento autenticado, mantendo acesso até o vencimento já pago")
    public ResponseEntity<CancelarAssinaturaResponse> cancelarAssinatura(
            @RequestBody(required = false) CancelarAssinaturaRequest request) {
        return ResponseEntity.ok(tenantService.cancelarAssinatura(request));
    }

    private String extrairIp(jakarta.servlet.http.HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = req.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return req.getRemoteAddr() != null ? req.getRemoteAddr() : "127.0.0.1";
    }
}

