package com.estetica.dto;

import com.estetica.dto.AuthDTOs.UsuarioDTO;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class TenantDTOs {

    public record CadastroLojistaRequest(
        @NotBlank(message = "O nome da empresa é obrigatório")
        @Size(min = 3, max = 120, message = "O nome da empresa deve ter entre 3 e 120 caracteres")
        String nomeEmpresa,

        String setor, // Ex: CLINICA_ESTETICA, BARBEARIA, RESTAURANTE, DENTISTA, etc.

        @NotBlank(message = "O link/subdomínio exclusivo é obrigatório")
        @Pattern(regexp = "^[a-z0-9-]+$", message = "O subdomínio deve conter apenas letras minúsculas, números e hífens")
        String slug,

        String logoUrl,

        String corPrimaria,

        String corSecundaria,

        @NotBlank(message = "O nome do responsável é obrigatório")
        String nomeResponsavel,

        String usuarioLogin, // Campo livre para login de administrador (ex: admin, luiz, clinicabem)

        @NotBlank(message = "O e-mail é obrigatório")
        @Email(message = "E-mail inválido")
        String email,

        @NotBlank(message = "O WhatsApp é obrigatório")
        String telefoneWhatsApp,

        String cpfCnpj,

        String deviceFingerprint,

        @NotBlank(message = "A senha é obrigatória")
        @Size(min = 6, message = "A senha deve ter no mínimo 6 caracteres")
        String senha,

        Boolean aceiteTermos
    ) {}

    public record TenantPublicDTO(
        Long id,
        String nomeEmpresa,
        String setor,
        String slug,
        String linkPersonalizado,
        String logoUrl,
        String corPrimaria,
        String corSecundaria,
        String telefoneWhatsApp,
        String horarioFuncionamento,
        String bannerTag,
        String bannerTitulo,
        String bannerSubtitulo,
        String bannerBotaoTexto,
        String statusPagamento,
        Boolean ativo,
        LocalDateTime dataVencimento,
        Long diasRestantes
    ) {}

    public record AtualizarBannerRequest(
        String bannerTag,
        String bannerTitulo,
        String bannerSubtitulo,
        String bannerBotaoTexto
    ) {}

    public record AtualizarIdentidadeVisualRequest(
        String nomeEmpresa,
        String setor,
        String logoUrl,
        String corPrimaria,
        String corSecundaria,
        String telefoneWhatsApp,
        String horarioFuncionamento,
        Boolean confirmarResetDados
    ) {}

    public record CadastroLojistaResponse(
        String paymentId,
        String pixCopiaCola,
        String pixQrCodeBase64,
        BigDecimal valor,
        String statusPagamento,
        String linkPersonalizado,
        TenantPublicDTO tenant,
        UsuarioDTO usuario,
        String token
    ) {}

    public record StatusPagamentoResponse(
        String status,
        boolean pago,
        String token,
        String linkPersonalizado,
        String slug,
        TenantPublicDTO tenant,
        UsuarioDTO usuario
    ) {}

    public record BeneficioAtivoDTO(
        String origem,
        String codigo,
        String descricao,
        String planoCodigo,
        String ciclo,
        BigDecimal valorOriginal,
        BigDecimal valorPromocional,
        Integer mesesTotais,
        Integer mesesRestantes,
        LocalDateTime ativadoEm
    ) {}

    public record ValidarCupomResponse(
        boolean valido,
        String mensagem,
        String codigo,
        String descricao,
        String tipoDesconto,
        BigDecimal valorDesconto,
        Integer duracaoMeses,
        String planoAplicavel,
        String cicloAplicavel,
        BigDecimal valorOriginal,
        BigDecimal valorDescontoAplicado,
        BigDecimal valorFinal,
        Integer limiteUsos,
        Integer usosAtuais,
        Integer usosRestantes
    ) {}

    public record AssinaturaStatusResponse(
        String nomeEmpresa,
        String status, // "ATIVA", "TRIAL", "VENCENDO", "VENCIDA", "CANCELADA", "ESTORNADO", "PENDENTE"
        LocalDateTime dataVencimento,
        LocalDateTime dataPagamento,
        Long diasRestantes,
        boolean podeRenovar,
        boolean vencida,
        BigDecimal valorMensalidade,
        String paymentId,
        String pixCopiaCola,
        String pixQrCodeBase64,
        BeneficioAtivoDTO beneficioAtivo,
        String planoAtual,
        boolean recorrenciaAtiva,
        LocalDateTime cancelamentoSolicitadoEm
    ) {}

    public record CancelarAssinaturaRequest(
        String motivo
    ) {}

    public record CancelarAssinaturaResponse(
        boolean cancelada,
        String status,
        LocalDateTime acessoAte,
        String mensagem
    ) {}

    public record PlanoAssinaturaDTO(
        String codigo,
        String nome,
        String subtitulo,
        boolean destaque,
        String etiquetaDestaque,
        String beneficiosBaseTexto,
        String ctaTexto,
        java.util.List<String> funcionalidades,
        Integer ordemExibicao,
        BigDecimal precoMensalOriginal,
        BigDecimal precoMensalFinal,
        BigDecimal descontoMensalValor,
        BigDecimal descontoMensalPercentual,
        BigDecimal precoSemestralOriginal,
        BigDecimal precoSemestralFinal,
        BigDecimal precoSemestralMensalEq,
        BigDecimal poupancaSemestral,
        BigDecimal descontoSemestralValor,
        BigDecimal descontoSemestralPercentual,
        BigDecimal precoAnualOriginal,
        BigDecimal precoAnualFinal,
        BigDecimal precoAnualMensalEq,
        BigDecimal poupancaAnual,
        BigDecimal descontoAnualValor,
        BigDecimal descontoAnualPercentual,
        boolean promocional,
        String tipoPromocao,
        String descricaoDuracaoPromocao,
        BigDecimal percentualDesconto,
        String mensagemPromocao,
        Integer promocaoLimiteUsos,
        Integer promocaoUsosAtuais,
        Integer promocaoVagasRestantes
    ) {}

    public record CartaoCreditoRequest(
        String nomeTitular,
        String numeroCartao,
        String mesValidade,
        String anoValidade,
        String cvv,
        String cep,
        String numeroEndereco,
        String cpfCnpjTitular
    ) {}

    public record CheckoutCartaoRequest(
        String slug,
        String plano,
        String ciclo,
        String cupom,
        Integer parcelas,
        CartaoCreditoRequest cartao
    ) {}

    public record CheckoutCartaoResponse(
        String paymentId,
        String subscriptionId,
        String status,
        boolean pago,
        BigDecimal valor,
        int parcelas,
        BigDecimal valorParcela,
        LocalDateTime dataVencimento,
        String mensagem
    ) {}

    public record AsaasWebhookPayload(
        String id,
        String event,
        AsaasWebhookPayment payment
    ) {}

    public record AsaasWebhookPayment(
        String id,
        String subscription,
        String customer,
        BigDecimal value,
        String billingType,
        String status,
        String externalReference,
        String description
    ) {}
}
