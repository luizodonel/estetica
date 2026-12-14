package com.estetica.service;

import com.estetica.dto.TenantDTOs.CartaoCreditoRequest;
import com.estetica.exception.RegraNegocioException;
import com.estetica.model.ClinicaTenant;
import com.estetica.model.Lojista;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Integração oficial REST com a API v3 do Asaas (Checkout Transparente de Assinaturas).
 * Suporta PIX (QR Code + Copia e Cola) e Cartão de Crédito recorrente ou parcelado em até 12x.
 * Os dados de cartão trafegam apenas em memória sob TLS e nunca são persistidos.
 */
@Slf4j
@Service
public class AsaasService {

    @Value("${app.asaas.base-url:${ASAAS_BASE_URL:https://api.asaas.com/v3}}")
    private String baseUrl;

    @Value("${app.asaas.api-key:${ASAAS_API_KEY:}}")
    private String apiKey;

    @Value("${app.asaas.webhook-token:${ASAAS_WEBHOOK_TOKEN:}}")
    private String webhookToken;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestClient restClient;

    public AsaasService() {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(15));
        rf.setReadTimeout(Duration.ofSeconds(60));
        this.restClient = RestClient.builder().requestFactory(rf).build();
    }

    public record AsaasCheckoutResult(
            String subscriptionId,      // sub_... quando assinatura recorrente mensal
            String paymentId,           // pay_...
            boolean pagamentoConfirmado, // true quando cartão aprovado instantaneamente
            String pixQrCodeBase64,
            String pixCopiaCola
    ) {}

    public record AsaasPaymentStatus(
            String paymentId,
            String subscriptionId,
            String status,          // "approved" | "pending" | ...
            boolean aprovado,
            BigDecimal valor,
            String externalReference,
            String description
    ) {}

    public boolean isConfigurado() {
        return apiKey != null && !apiKey.isBlank();
    }

    public boolean isWebhookTokenValido(String tokenHeader) {
        if (webhookToken == null || webhookToken.isBlank()) {
            log.error("[ASAAS WEBHOOK] ASAAS_WEBHOOK_TOKEN não configurado no servidor. Rejeitando requisição por segurança.");
            return false;
        }
        if (tokenHeader == null || tokenHeader.isBlank()) {
            return false;
        }
        return java.security.MessageDigest.isEqual(
                webhookToken.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                tokenHeader.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8)
        );
    }

    /**
     * Cancela assinatura recorrente ativa no Asaas (DELETE /v3/subscriptions/{id}).
     * Mantém o acesso do cliente até o fim do período já pago.
     */
    public boolean cancelarAssinatura(String subscriptionId) {
        if (subscriptionId == null || subscriptionId.isBlank() || !isConfigurado()) {
            return false;
        }
        try {
            restClient.delete()
                    .uri(baseUrl + "/subscriptions/" + subscriptionId.trim())
                    .header("access_token", apiKey)
                    .header("User-Agent", "Agendoou/1.0")
                    .retrieve()
                    .toBodilessEntity();
            log.info("[ASAAS] Assinatura recorrente {} cancelada com sucesso no gateway.", subscriptionId);
            return true;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                log.info("[ASAAS] Assinatura {} já não existe no Asaas (404), prosseguindo com cancelamento local.", subscriptionId);
                return true;
            }
            log.error("[ASAAS] Erro ao cancelar assinatura {} ({}): {}", subscriptionId, ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new RegraNegocioException("Não foi possível cancelar a recorrência no gateway: " + extrairErroAsaas(ex.getResponseBodyAsString()));
        }
    }

    /**
     * Busca cliente existente por CPF/CNPJ ou cria sob demanda no Asaas no momento da assinatura.
     * notificationDisabled=true evita envio de e-mails externos com link de fatura hospedada.
     */
    public String obterOuCriarCliente(ClinicaTenant tenant, Lojista lojista, String cpfCnpjFallback) {
        exigirConfiguracao();

        String cpfCnpj = extrairCpfCnpj(lojista, tenant, cpfCnpjFallback);
        String email = extrairEmail(lojista, tenant);
        String nome = extrairNome(lojista, tenant);
        String telefone = extrairTelefone(lojista, tenant);
        String extRef = lojista != null
                ? "AGENDOOU_LOJISTA_" + lojista.getId()
                : (tenant != null ? "AGENDOOU_TENANT_" + tenant.getId() : "AGENDOOU_CLIENTE");

        try {
            if (!cpfCnpj.isBlank()) {
                JsonNode lista = restClient.get()
                        .uri(baseUrl + "/customers?cpfCnpj=" + cpfCnpj)
                        .header("access_token", apiKey)
                        .header("User-Agent", "Agendoou/1.0")
                        .retrieve()
                        .body(JsonNode.class);

                if (lista != null && lista.has("data") && lista.get("data").isArray() && !lista.get("data").isEmpty()) {
                    return lista.get("data").get(0).get("id").asText();
                }
            } else if (!email.isBlank()) {
                JsonNode lista = restClient.get()
                        .uri(baseUrl + "/customers?email=" + email)
                        .header("access_token", apiKey)
                        .header("User-Agent", "Agendoou/1.0")
                        .retrieve()
                        .body(JsonNode.class);

                if (lista != null && lista.has("data") && lista.get("data").isArray() && !lista.get("data").isEmpty()) {
                    return lista.get("data").get(0).get("id").asText();
                }
            }

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("name", nome);
            body.put("email", email);
            if (!cpfCnpj.isBlank()) {
                body.put("cpfCnpj", cpfCnpj);
            }
            if (!telefone.isBlank()) {
                body.put("mobilePhone", telefone);
            }
            body.put("externalReference", extRef);
            body.put("notificationDisabled", true);

            JsonNode criado = restClient.post()
                    .uri(baseUrl + "/customers")
                    .header("access_token", apiKey)
                    .header("User-Agent", "Agendoou/1.0")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            if (criado == null || !criado.has("id")) {
                throw new RegraNegocioException("Não foi possível cadastrar o cliente no gateway de pagamento.");
            }
            return criado.get("id").asText();
        } catch (RestClientResponseException ex) {
            log.error("[ASAAS] Erro ao obter/criar cliente ({}): {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new RegraNegocioException("Erro ao preparar cadastro de pagamento: " + extrairErroAsaas(ex.getResponseBodyAsString()));
        }
    }

    /**
     * Cria assinatura mensal recorrente (POST /v3/subscriptions) ou cobrança semestral/anual (POST /v3/payments)
     * com Checkout Transparente via PIX (QR Code + Copia e Cola) ou Cartão de Crédito (à vista ou parcelado).
     */
    public AsaasCheckoutResult criarCobrancaAssinatura(
            ClinicaTenant tenant,
            Lojista lojista,
            BigDecimal valorTotal,
            String ciclo,
            String metodoPagamento,
            int parcelas,
            String descricao,
            String externalReference,
            CartaoCreditoRequest cartao,
            String remoteIp) {
        exigirConfiguracao();

        boolean ehPix = metodoPagamento == null || metodoPagamento.toUpperCase().startsWith("PIX");
        String billingType = ehPix ? "PIX" : "CREDIT_CARD";
        String cicloNorm = ciclo != null ? ciclo.trim().toUpperCase() : "MENSAL";
        String hoje = LocalDate.now().toString();

        if (!ehPix) {
            validarDadosCartao(cartao);
        }

        String cpfFallback = (!ehPix && cartao != null) ? cartao.cpfCnpjTitular() : null;
        String customerId = obterOuCriarCliente(tenant, lojista, cpfFallback);

        try {
            if ("MENSAL".equals(cicloNorm)) {
                Map<String, Object> subBody = new LinkedHashMap<>();
                subBody.put("customer", customerId);
                subBody.put("billingType", billingType);
                subBody.put("value", valorTotal);
                subBody.put("nextDueDate", hoje);
                subBody.put("cycle", "MONTHLY");
                subBody.put("description", descricao);
                subBody.put("externalReference", externalReference);

                if (!ehPix) {
                    adicionarCamposCartao(subBody, tenant, lojista, cartao, remoteIp);
                }

                JsonNode sub = restClient.post()
                        .uri(baseUrl + "/subscriptions")
                        .header("access_token", apiKey)
                        .header("User-Agent", "Agendoou/1.0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(subBody)
                        .retrieve()
                        .body(JsonNode.class);

                String subId = sub.get("id").asText();

                JsonNode payments = restClient.get()
                        .uri(baseUrl + "/subscriptions/" + subId + "/payments?limit=1")
                        .header("access_token", apiKey)
                        .header("User-Agent", "Agendoou/1.0")
                        .retrieve()
                        .body(JsonNode.class);

                String paymentId = subId;
                boolean confirmado = false;
                if (payments != null && payments.has("data") && !payments.get("data").isEmpty()) {
                    JsonNode firstPay = payments.get("data").get(0);
                    paymentId = firstPay.path("id").asText(subId);
                    confirmado = isStatusConfirmado(firstPay.path("status").asText(""));
                }

                String qrBase64 = null;
                String pixPayload = null;
                if (ehPix && paymentId != null && !paymentId.startsWith("sub_")) {
                    JsonNode qr = buscarPixQrCode(paymentId);
                    if (qr != null) {
                        qrBase64 = qr.path("encodedImage").asText(null);
                        pixPayload = qr.path("payload").asText(null);
                    }
                }

                log.info("[ASAAS] Assinatura mensal criada: sub={}, pay={}, metodo={}, confirmado={}", subId, paymentId, billingType, confirmado);
                return new AsaasCheckoutResult(subId, paymentId, confirmado, qrBase64, pixPayload);
            } else {
                // SEMESTRAL (até 6x) ou ANUAL (até 12x) no cartão, ou PIX à vista
                int maxParcelas = "SEMESTRAL".equals(cicloNorm) ? 6 : 12;
                int parcelasEfetivas = ehPix ? 1 : Math.min(maxParcelas, Math.max(1, parcelas));

                Map<String, Object> payBody = new LinkedHashMap<>();
                payBody.put("customer", customerId);
                payBody.put("billingType", billingType);
                payBody.put("dueDate", hoje);
                payBody.put("description", descricao);
                payBody.put("externalReference", externalReference);

                if (!ehPix && parcelasEfetivas > 1) {
                    payBody.put("installmentCount", parcelasEfetivas);
                    payBody.put("totalValue", valorTotal);
                } else {
                    payBody.put("value", valorTotal);
                }

                if (!ehPix) {
                    adicionarCamposCartao(payBody, tenant, lojista, cartao, remoteIp);
                }

                JsonNode pay = restClient.post()
                        .uri(baseUrl + "/payments")
                        .header("access_token", apiKey)
                        .header("User-Agent", "Agendoou/1.0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(payBody)
                        .retrieve()
                        .body(JsonNode.class);

                String paymentId = pay.get("id").asText();
                boolean confirmado = isStatusConfirmado(pay.path("status").asText(""));

                String qrBase64 = null;
                String pixPayload = null;
                if (ehPix) {
                    JsonNode qr = buscarPixQrCode(paymentId);
                    if (qr != null) {
                        qrBase64 = qr.path("encodedImage").asText(null);
                        pixPayload = qr.path("payload").asText(null);
                    }
                }

                log.info("[ASAAS] Cobrança {} criada: pay={}, metodo={}, parcelas={}, confirmado={}", cicloNorm, paymentId, billingType, parcelasEfetivas, confirmado);
                return new AsaasCheckoutResult(null, paymentId, confirmado, qrBase64, pixPayload);
            }
        } catch (RestClientResponseException ex) {
            log.error("[ASAAS] Erro ao criar cobrança ({}): {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new RegraNegocioException("Não foi possível concluir o pagamento: " + extrairErroAsaas(ex.getResponseBodyAsString()));
        }
    }

    /**
     * Consulta o status real de um pagamento (pay_...) ou da primeira cobrança de uma assinatura (sub_...) no Asaas.
     */
    public AsaasPaymentStatus consultarStatusPagamento(String paymentOrSubId) {
        exigirConfiguracao();
        try {
            JsonNode payNode;
            if (paymentOrSubId.startsWith("sub_")) {
                JsonNode list = restClient.get()
                        .uri(baseUrl + "/subscriptions/" + paymentOrSubId + "/payments?limit=1")
                        .header("access_token", apiKey)
                        .header("User-Agent", "Agendoou/1.0")
                        .retrieve()
                        .body(JsonNode.class);
                if (list == null || !list.has("data") || list.get("data").isEmpty()) {
                    return new AsaasPaymentStatus(paymentOrSubId, paymentOrSubId, "pending", false, null, null, null);
                }
                payNode = list.get("data").get(0);
            } else {
                payNode = restClient.get()
                        .uri(baseUrl + "/payments/" + paymentOrSubId)
                        .header("access_token", apiKey)
                        .header("User-Agent", "Agendoou/1.0")
                        .retrieve()
                        .body(JsonNode.class);
            }

            if (payNode == null) {
                return new AsaasPaymentStatus(paymentOrSubId, null, "pending", false, null, null, null);
            }

            String rawStatus = payNode.path("status").asText("PENDING");
            boolean aprovado = isStatusConfirmado(rawStatus);
            BigDecimal valor = payNode.hasNonNull("value") ? payNode.get("value").decimalValue() : null;
            String payId = payNode.path("id").asText(paymentOrSubId);
            String subId = payNode.path("subscription").asText(null);
            String extRef = payNode.path("externalReference").asText(null);
            String desc = payNode.path("description").asText(null);

            return new AsaasPaymentStatus(
                    payId,
                    subId,
                    aprovado ? "approved" : rawStatus.toLowerCase(),
                    aprovado,
                    valor,
                    extRef,
                    desc
            );
        } catch (RestClientResponseException ex) {
            log.error("[ASAAS] Erro ao consultar pagamento {} ({}): {}", paymentOrSubId, ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new RegraNegocioException("Erro ao consultar status do pagamento: " + extrairErroAsaas(ex.getResponseBodyAsString()));
        }
    }

    private void validarDadosCartao(CartaoCreditoRequest c) {
        if (c == null) {
            throw new RegraNegocioException("Informe os dados do cartão de crédito para finalizar.");
        }
        String num = c.numeroCartao() != null ? c.numeroCartao().replaceAll("\\D", "") : "";
        String mes = c.mesValidade() != null ? c.mesValidade().replaceAll("\\D", "") : "";
        String ano = c.anoValidade() != null ? c.anoValidade().replaceAll("\\D", "") : "";
        String cvv = c.cvv() != null ? c.cvv().replaceAll("\\D", "") : "";
        String cep = c.cep() != null ? c.cep().replaceAll("\\D", "") : "";

        if (c.nomeTitular() == null || c.nomeTitular().trim().length() < 3) {
            throw new RegraNegocioException("Informe o nome completo impresso no cartão.");
        }
        if (num.length() < 13 || num.length() > 19) {
            throw new RegraNegocioException("Número do cartão inválido.");
        }
        if (mes.length() != 2 || Integer.parseInt(mes) < 1 || Integer.parseInt(mes) > 12) {
            throw new RegraNegocioException("Mês de validade inválido (use MM).");
        }
        if (ano.length() != 2 && ano.length() != 4) {
            throw new RegraNegocioException("Ano de validade inválido.");
        }
        if (cvv.length() < 3 || cvv.length() > 4) {
            throw new RegraNegocioException("Código de segurança (CVV) inválido.");
        }
        if (cep.length() != 8) {
            throw new RegraNegocioException("Informe um CEP válido com 8 dígitos do titular do cartão.");
        }
        if (c.numeroEndereco() == null || c.numeroEndereco().isBlank()) {
            throw new RegraNegocioException("Informe o número do endereço do titular do cartão.");
        }
    }

    private void adicionarCamposCartao(
            Map<String, Object> body,
            ClinicaTenant tenant,
            Lojista lojista,
            CartaoCreditoRequest c,
            String remoteIp) {
        String ano = c.anoValidade().replaceAll("\\D", "");
        if (ano.length() == 2) {
            ano = "20" + ano;
        }
        String cpfCnpj = extrairCpfCnpj(lojista, tenant, c.cpfCnpjTitular());
        if (cpfCnpj.isBlank()) {
            throw new RegraNegocioException("Informe o CPF ou CNPJ do titular do cartão para concluir o pagamento.");
        }
        String email = extrairEmail(lojista, tenant);
        String telefone = extrairTelefone(lojista, tenant);

        Map<String, Object> creditCard = new LinkedHashMap<>();
        creditCard.put("holderName", c.nomeTitular().trim());
        creditCard.put("number", c.numeroCartao().replaceAll("\\D", ""));
        creditCard.put("expiryMonth", c.mesValidade().replaceAll("\\D", ""));
        creditCard.put("expiryYear", ano);
        creditCard.put("ccv", c.cvv().replaceAll("\\D", ""));

        Map<String, Object> holderInfo = new LinkedHashMap<>();
        holderInfo.put("name", c.nomeTitular().trim());
        holderInfo.put("email", email);
        holderInfo.put("cpfCnpj", cpfCnpj);
        holderInfo.put("postalCode", c.cep().replaceAll("\\D", ""));
        holderInfo.put("addressNumber", c.numeroEndereco().trim());
        if (!telefone.isBlank()) {
            holderInfo.put("phone", telefone);
            holderInfo.put("mobilePhone", telefone);
        }

        body.put("creditCard", creditCard);
        body.put("creditCardHolderInfo", holderInfo);
        body.put("remoteIp", (remoteIp != null && !remoteIp.isBlank()) ? remoteIp : "127.0.0.1");
    }

    private JsonNode buscarPixQrCode(String paymentId) {
        try {
            return restClient.get()
                    .uri(baseUrl + "/payments/" + paymentId + "/pixQrCode")
                    .header("access_token", apiKey)
                    .header("User-Agent", "Agendoou/1.0")
                    .retrieve()
                    .body(JsonNode.class);
        } catch (Exception ex) {
            log.warn("[ASAAS] Não foi possível obter QR Code PIX para {}: {}", paymentId, ex.getMessage());
            return null;
        }
    }

    private boolean isStatusConfirmado(String status) {
        return "CONFIRMED".equalsIgnoreCase(status) || "RECEIVED".equalsIgnoreCase(status);
    }

    private void exigirConfiguracao() {
        if (!isConfigurado()) {
            throw new RegraNegocioException("Gateway de pagamento Asaas ainda não configurado no servidor (ASAAS_API_KEY ausente).");
        }
    }

    private String extrairCpfCnpj(Lojista lojista, ClinicaTenant tenant, String fallback) {
        if (fallback != null && !fallback.replaceAll("\\D", "").isBlank()) {
            return fallback.replaceAll("\\D", "");
        }
        if (lojista != null && lojista.getCpfCnpj() != null && !lojista.getCpfCnpj().isBlank()) {
            return lojista.getCpfCnpj().replaceAll("\\D", "");
        }
        if (tenant != null && tenant.getCpfCnpj() != null && !tenant.getCpfCnpj().isBlank()) {
            return tenant.getCpfCnpj().replaceAll("\\D", "");
        }
        return "";
    }

    private String extrairEmail(Lojista lojista, ClinicaTenant tenant) {
        if (lojista != null && lojista.getEmail() != null && lojista.getEmail().contains("@")) {
            return lojista.getEmail().trim();
        }
        if (tenant != null && tenant.getAdminUsuario() != null && tenant.getAdminUsuario().getEmail() != null) {
            return tenant.getAdminUsuario().getEmail().trim();
        }
        String slug = lojista != null ? lojista.getSlug() : (tenant != null ? tenant.getSlug() : "cliente");
        return "admin." + slug + "@agendoousistemas.com.br";
    }

    private String extrairNome(Lojista lojista, ClinicaTenant tenant) {
        if (lojista != null && lojista.getNomeResponsavel() != null && !lojista.getNomeResponsavel().isBlank()) {
            return lojista.getNomeResponsavel().trim();
        }
        if (lojista != null && lojista.getNomeEmpresa() != null && !lojista.getNomeEmpresa().isBlank()) {
            return lojista.getNomeEmpresa().trim();
        }
        if (tenant != null && tenant.getNomeEmpresa() != null && !tenant.getNomeEmpresa().isBlank()) {
            return tenant.getNomeEmpresa().trim();
        }
        return "Cliente Agendoou";
    }

    private String extrairTelefone(Lojista lojista, ClinicaTenant tenant) {
        if (lojista != null && lojista.getTelefoneWhatsApp() != null && !lojista.getTelefoneWhatsApp().isBlank()) {
            return lojista.getTelefoneWhatsApp().replaceAll("\\D", "");
        }
        if (tenant != null && tenant.getTelefoneWhatsApp() != null && !tenant.getTelefoneWhatsApp().isBlank()) {
            return tenant.getTelefoneWhatsApp().replaceAll("\\D", "");
        }
        return "";
    }

    private String extrairErroAsaas(String body) {
        if (body == null || body.isBlank()) return "tente novamente em instantes.";
        try {
            JsonNode node = objectMapper.readTree(body);
            if (node.has("errors") && node.get("errors").isArray() && !node.get("errors").isEmpty()) {
                return node.get("errors").get(0).path("description").asText("verifique os dados informados.");
            }
        } catch (Exception ignored) {}
        return body.length() > 220 ? body.substring(0, 220) : body;
    }
}
