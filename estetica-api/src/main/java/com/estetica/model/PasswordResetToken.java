package com.estetica.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "tb_password_reset_token", indexes = {
        @Index(name = "idx_pwd_reset_conta", columnList = "tipo_conta, conta_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PasswordResetToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tipo_conta", nullable = false, length = 20)
    private String tipoConta; // "LOJISTA" ou "USUARIO"

    @Column(name = "conta_id", nullable = false)
    private Long contaId;

    @Column(name = "slug_ambiente", length = 80)
    private String slugAmbiente;

    @Column(name = "codigo_hash", nullable = false, length = 255)
    private String codigoHash;

    @Column(name = "expira_em", nullable = false)
    private LocalDateTime expiraEm;

    @Builder.Default
    @Column(nullable = false)
    private Integer tentativas = 0;

    @Builder.Default
    @Column(nullable = false)
    private Boolean usado = false;

    @Builder.Default
    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();
}
