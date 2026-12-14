-- Migração V2: Sincroniza nomes e lista de funcionalidades dos planos na tb_plano_assinatura
-- Preserva integralmente preços, promoções e cupons já configurados em produção.

DO $$
BEGIN
    IF to_regclass('public.tb_plano_assinatura') IS NOT NULL THEN
        UPDATE tb_plano_assinatura
        SET funcionalidades_json = '["Subdomínio exclusivo (.agendoousistemas.com.br)","Suporte via WhatsApp e chamados no painel","Até 2 profissionais ativos na agenda","Link de Agendamento Online 24h instalável (PWA)","Cálculo automático de horários livres","Prontuário e Histórico de Anamnese","Prevenção transacional contra double-booking"]',
            atualizado_em = CURRENT_TIMESTAMP
        WHERE UPPER(codigo) = 'STARTER';

        UPDATE tb_plano_assinatura
        SET funcionalidades_json = '["Subdomínio exclusivo (.agendoousistemas.com.br)","Suporte via WhatsApp e chamados no painel","Até 6 profissionais ativos na agenda","Confirmação e lembretes automáticos via WhatsApp (24h antes)","Personalização completa com logotipo e paleta de cores","Dashboard executivo de faturamento e métricas do dia"]',
            atualizado_em = CURRENT_TIMESTAMP
        WHERE UPPER(codigo) = 'PRO';

        UPDATE tb_plano_assinatura
        SET nome = 'VIP / Ilimitado',
            subtitulo = 'Para clínicas de grande porte, redes e operações com equipe ampla',
            cta_texto = 'Começar no VIP / Ilimitado',
            funcionalidades_json = '["Subdomínio exclusivo (.agendoousistemas.com.br)","Suporte prioritário via WhatsApp e chamados","Profissionais ativos ilimitados na agenda","Relatórios gerenciais completos por especialista e período","Histórico financeiro completo e ticket médio por cliente"]',
            atualizado_em = CURRENT_TIMESTAMP
        WHERE UPPER(codigo) = 'VIP';
    END IF;
END $$;
