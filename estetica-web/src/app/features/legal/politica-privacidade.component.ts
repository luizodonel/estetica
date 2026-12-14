import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';

@Component({
  selector: 'app-politica-privacidade',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="min-h-screen bg-slate-50 py-10 px-4 sm:px-6 lg:px-8 font-sans text-slate-800">
      <div class="max-w-3xl mx-auto bg-white rounded-3xl p-6 sm:p-10 border border-slate-200 shadow-sm space-y-6">
        <div class="flex items-center justify-between border-b border-slate-100 pb-4">
          <a routerLink="/planos" class="text-xs font-bold text-rose-600 hover:underline">← Voltar para o Agendoou</a>
          <span class="text-[11px] font-semibold text-slate-400">LGPD • Lei nº 13.709/2018</span>
        </div>

        <div>
          <h1 class="text-2xl sm:text-3xl font-extrabold text-slate-900">Política de Privacidade & LGPD</h1>
          <p class="text-xs text-slate-500 mt-1">Versão 2026.1 • Última atualização: Dezembro de 2026</p>
        </div>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">1. Papéis no Tratamento de Dados (Controlador e Operador)</h2>
          <p>
            Em conformidade com a <strong>Lei Geral de Proteção de Dados (Lei nº 13.709/2018 — LGPD)</strong>:
          </p>
          <ul class="list-disc pl-5 space-y-1">
            <li><strong>Dados dos Lojistas (assinantes):</strong> o Agendoou atua como <em>Controlador</em> para fins de cadastro, faturamento, suporte e prevenção a fraudes.</li>
            <li><strong>Dados dos Clientes/Pacientes agendados:</strong> cada Estabelecimento Lojista atua como <em>Controlador</em> e o Agendoou atua exclusivamente como <em>Operador</em> de dados, isolando logicamente as informações de cada empresa (arquitetura multi-tenant).</li>
          </ul>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">2. Dados Coletados e Finalidades</h2>
          <ul class="list-disc pl-5 space-y-1">
            <li><strong>Cadastro de Lojista:</strong> nome da empresa, responsável, CPF/CNPJ, e-mail, WhatsApp, endereço IP e identificador técnico do dispositivo (para prevenção de abuso do período de teste gratuito).</li>
            <li><strong>Agendamento de Clientes:</strong> nome, WhatsApp, e-mail (opcional), procedimento escolhido, data/horário e observações para execução do agendamento e envio de confirmações/lembretes.</li>
            <li><strong>Pagamentos:</strong> processados sob criptografia TLS diretamente pelo gateway <strong>Asaas</strong> (certificado PCI-DSS). O Agendoou <strong>nunca armazena número de cartão de crédito ou CVV</strong> em seu banco de dados.</li>
          </ul>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">3. Dados Pessoais Sensíveis de Saúde (Prontuários e Anamnese)</h2>
          <p>
            Clínicas de estética, saúde e bem-estar podem registrar anotações de anamnese, orientações pós-procedimento e reações adversas
            (Art. 5º, II e Art. 11 da LGPD). O acesso a esses registros é restrito por autenticação JWT, controle de perfil (Admin/Especialista)
            e isolamento estrito por estabelecimento. Cabe ao estabelecimento obter as autorizações e bases legais adequadas junto aos seus pacientes.
          </p>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">4. Segurança da Informação e Retenção</h2>
          <p>
            Adotamos criptografia de senhas com <strong>BCrypt</strong>, tráfego HTTPS/TLS, proteção contra força bruta (rate limiting),
            autenticação via tokens assinados e segregação multi-tenant. Os dados são mantidos enquanto a conta estiver ativa ou pelo prazo
            necessário ao cumprimento de obrigações legais, fiscais e regulatórias.
          </p>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">5. Direitos dos Titulares (Art. 18 da LGPD)</h2>
          <p>
            Você pode solicitar a qualquer momento a confirmação de tratamento, acesso, correção, portabilidade ou eliminação de seus dados
            pessoais (ressalvadas hipóteses legais de guarda obrigatória) através da central de suporte no painel ou pelo canal oficial de contato
            em <a routerLink="/contato" class="text-rose-600 font-bold hover:underline">/contato</a>.
          </p>
        </section>

        <div class="pt-4 border-t border-slate-100 flex flex-wrap items-center justify-between gap-3 text-xs">
          <a routerLink="/termos-de-uso" class="font-bold text-rose-600 hover:underline">
            ← Ler Termos de Uso
          </a>
          <a routerLink="/parceiro/cadastro-lojista" class="font-bold text-slate-700 hover:underline">
            Criar minha conta grátis
          </a>
        </div>
      </div>
    </div>
  `
})
export class PoliticaPrivacidadeComponent {}
