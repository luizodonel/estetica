import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';

@Component({
  selector: 'app-termos-uso',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="min-h-screen bg-slate-50 py-10 px-4 sm:px-6 lg:px-8 font-sans text-slate-800">
      <div class="max-w-3xl mx-auto bg-white rounded-3xl p-6 sm:p-10 border border-slate-200 shadow-sm space-y-6">
        <div class="flex items-center justify-between border-b border-slate-100 pb-4">
          <a routerLink="/planos" class="text-xs font-bold text-rose-600 hover:underline">← Voltar para o Agendoou</a>
          <span class="text-[11px] font-semibold text-slate-400">Versão 2026.1</span>
        </div>

        <div>
          <h1 class="text-2xl sm:text-3xl font-extrabold text-slate-900">Termos de Uso — Agendoou</h1>
          <p class="text-xs text-slate-500 mt-1">Última atualização: Dezembro de 2026</p>
        </div>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">1. Objeto da Plataforma</h2>
          <p>
            O <strong>Agendoou</strong> é uma plataforma SaaS (<em>Software as a Service</em>) multi-tenant de agendamento online,
            gestão operacional, catálogo de serviços e registro de histórico/prontuário de atendimentos, disponibilizada via web
            em subdomínio dedicado ao estabelecimento contratante ("Lojista").
          </p>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">2. Período de Teste Grátis (Trial)</h2>
          <p>
            Novos estabelecimentos têm direito a <strong>7 (sete) dias corridos de teste gratuito</strong>, sem exigência de cartão de crédito.
            O benefício é limitado a 1 (um) teste gratuito por CPF/CNPJ, e-mail, WhatsApp e empresa. Após o término do período de teste,
            o acesso ao painel administrativo e o recebimento de novos agendamentos online ficam suspensos até a contratação de um plano pago.
          </p>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">3. Planos, Limites e Pagamentos</h2>
          <p>
            Os planos vigentes (Studio/Starter, Clínica Pro e VIP/Ilimitado) variam conforme o limite de profissionais ativos na agenda
            e recursos disponibilizados, nos ciclos Mensal, Semestral ou Anual. Os pagamentos são processados exclusivamente pela
            instituição de pagamento parceira <strong>Asaas</strong> (via PIX ou Cartão de Crédito).
          </p>
          <p>
            Em caso de estorno, chargeback ou inadimplência confirmada pelo gateway, o acesso poderá ser suspenso imediatamente até a regularização.
          </p>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">4. Cancelamento Self-Service e Direito de Arrependimento</h2>
          <p>
            O Lojista pode cancelar a renovação automática da sua assinatura a qualquer momento diretamente na aba
            <strong>Assinatura</strong> do painel administrativo, sem multa ou fidelidade. Após o cancelamento, não haverá novas cobranças
            e o acesso permanecerá ativo até o encerramento do ciclo já pago.
          </p>
          <p>
            Conforme o Art. 49 do Código de Defesa do Consumidor (CDC), o contratante pode solicitar o reembolso integral em até
            7 (sete) dias corridos após a primeira contratação paga, através do canal oficial de suporte no painel ou WhatsApp.
          </p>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">5. Responsabilidades do Lojista e Prontuários</h2>
          <p>
            O Lojista é o único responsável pela veracidade das informações publicadas em seu catálogo, pelos serviços prestados aos seus
            clientes finais, pelo sigilo das senhas da sua equipe e pela conformidade legal (incluindo LGPD e conselhos de classe,
            quando aplicável) no preenchimento de fichas de anamnese e prontuários.
          </p>
        </section>

        <section class="space-y-2 text-sm leading-relaxed text-slate-600">
          <h2 class="text-base font-bold text-slate-900">6. Disponibilidade, Suporte e Foro</h2>
          <p>
            O Agendoou emprega boas práticas de segurança, backups periódicos e monitoramento contínuo. O suporte técnico é prestado
            via chamados no painel administrativo e WhatsApp oficial. Fica eleito o foro da comarca do domicílio do consumidor ou,
            nas relações estritamente empresariais, o foro da sede da contratada, conforme a legislação brasileira vigente.
          </p>
        </section>

        <div class="pt-4 border-t border-slate-100 flex flex-wrap items-center justify-between gap-3 text-xs">
          <a routerLink="/politica-de-privacidade" class="font-bold text-rose-600 hover:underline">
            Ler Política de Privacidade & LGPD →
          </a>
          <a routerLink="/parceiro/cadastro-lojista" class="font-bold text-slate-700 hover:underline">
            Criar minha conta grátis
          </a>
        </div>
      </div>
    </div>
  `
})
export class TermosUsoComponent {}
