-- Migração V1: Campos de prontidão comercial (LGPD/Termos, Cancelamento de Assinatura e Recuperação de Senha OTP)
-- Idempotente para compatibilidade com bancos de produção existentes via Flyway baseline-on-migrate=true.

ALTER TABLE IF EXISTS tb_lojista ADD COLUMN IF NOT EXISTS termos_aceitos_em TIMESTAMP;
ALTER TABLE IF EXISTS tb_lojista ADD COLUMN IF NOT EXISTS versao_termos VARCHAR(20);
ALTER TABLE IF EXISTS tb_lojista ADD COLUMN IF NOT EXISTS cancelamento_solicitado_em TIMESTAMP;
ALTER TABLE IF EXISTS tb_lojista ADD COLUMN IF NOT EXISTS motivo_cancelamento VARCHAR(300);

ALTER TABLE IF EXISTS tb_clinica_tenant ADD COLUMN IF NOT EXISTS termos_aceitos_em TIMESTAMP;
ALTER TABLE IF EXISTS tb_clinica_tenant ADD COLUMN IF NOT EXISTS versao_termos VARCHAR(20);
ALTER TABLE IF EXISTS tb_clinica_tenant ADD COLUMN IF NOT EXISTS cancelamento_solicitado_em TIMESTAMP;
ALTER TABLE IF EXISTS tb_clinica_tenant ADD COLUMN IF NOT EXISTS motivo_cancelamento VARCHAR(300);

CREATE TABLE IF NOT EXISTS tb_password_reset_token (
    id BIGSERIAL PRIMARY KEY,
    tipo_conta VARCHAR(20) NOT NULL,
    conta_id BIGINT NOT NULL,
    slug_ambiente VARCHAR(80),
    codigo_hash VARCHAR(255) NOT NULL,
    expira_em TIMESTAMP NOT NULL,
    tentativas INTEGER NOT NULL DEFAULT 0,
    usado BOOLEAN NOT NULL DEFAULT FALSE,
    criado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_pwd_reset_conta ON tb_password_reset_token (tipo_conta, conta_id);
