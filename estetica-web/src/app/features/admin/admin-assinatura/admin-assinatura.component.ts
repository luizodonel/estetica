import { Component, HostListener, OnInit, OnDestroy, inject, signal, computed } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule, ActivatedRoute } from '@angular/router';
import { ApiService } from '../../../core/services/api.service';
import { TenantService } from '../../../core/services/tenant.service';
import { AssinaturaStatusResponse, BeneficioAtivo, CartaoCreditoRequest, PlanoAssinatura, ValidarCupomResponse } from '../../../core/models';
import { CicloFaturacao, PlanoId } from '../../planos/planos.component';

const PLANOS_PADRAO_ADMIN: PlanoAssinatura[] = [
  {
    codigo: 'STARTER',
    nome: 'Studio / Starter',
    subtitulo: 'Ideal para profissionais autônomos e studios compactos',
    destaque: false,
    ctaTexto: 'Escolher Studio / Starter',
    funcionalidades: [
      'Subdomínio exclusivo (.agendoousistemas.com.br)',
      'Suporte via WhatsApp e chamados no painel',
      'Até 2 profissionais ativos na agenda',
      'Link de Agendamento Online 24h instalável (PWA)',
      'Cálculo automático de horários livres',
      'Prontuário e Histórico de Anamnese',
      'Prevenção transacional contra double-booking'
    ],
    precoMensalOriginal: 89.90,
    precoMensalFinal: 89.90,
    descontoMensalValor: 0,
    descontoMensalPercentual: 0,
    precoSemestralOriginal: 485.00,
    precoSemestralFinal: 485.00,
    precoSemestralMensalEq: 80.83,
    poupancaSemestral: 54.40,
    descontoSemestralValor: 0,
    descontoSemestralPercentual: 0,
    precoAnualOriginal: 899.00,
    precoAnualFinal: 899.00,
    precoAnualMensalEq: 74.91,
    poupancaAnual: 179.80,
    descontoAnualValor: 0,
    descontoAnualPercentual: 0,
    promocional: false,
    percentualDesconto: 0,
    mensagemPromocao: null
  },
  {
    codigo: 'PRO',
    nome: 'Clínica Pro',
    subtitulo: 'Foco de vendas • Melhor custo-benefício',
    destaque: true,
    etiquetaDestaque: 'Mais Popular / Melhor Relação Custo-Benefício',
    beneficiosBaseTexto: 'Tudo do Plano Studio +',
    ctaTexto: 'Escolher Clínica Pro',
    funcionalidades: [
      'Subdomínio exclusivo (.agendoousistemas.com.br)',
      'Suporte via WhatsApp e chamados no painel',
      'Até 6 profissionais ativos na agenda',
      'Confirmação e lembretes automáticos via WhatsApp (24h antes)',
      'Personalização completa com logotipo e paleta de cores',
      'Dashboard executivo de faturamento e métricas do dia'
    ],
    precoMensalOriginal: 99.90,
    precoMensalFinal: 99.90,
    descontoMensalValor: 0,
    descontoMensalPercentual: 0,
    precoSemestralOriginal: 539.00,
    precoSemestralFinal: 539.00,
    precoSemestralMensalEq: 89.83,
    poupancaSemestral: 60.40,
    descontoSemestralValor: 0,
    descontoSemestralPercentual: 0,
    precoAnualOriginal: 999.00,
    precoAnualFinal: 999.00,
    precoAnualMensalEq: 83.25,
    poupancaAnual: 199.80,
    descontoAnualValor: 0,
    descontoAnualPercentual: 0,
    promocional: false,
    percentualDesconto: 0,
    mensagemPromocao: null
  },
  {
    codigo: 'VIP',
    nome: 'VIP / Ilimitado',
    subtitulo: 'Para clínicas maiores e operações com equipe ampla',
    destaque: false,
    beneficiosBaseTexto: 'Tudo do Plano Clínica Pro +',
    ctaTexto: 'Escolher VIP / Ilimitado',
    funcionalidades: [
      'Subdomínio exclusivo (.agendoousistemas.com.br)',
      'Suporte prioritário via WhatsApp e chamados',
      'Profissionais ativos ilimitados na agenda',
      'Relatórios gerenciais completos por especialista e período',
      'Histórico financeiro completo e ticket médio por cliente'
    ],
    precoMensalOriginal: 119.90,
    precoMensalFinal: 119.90,
    descontoMensalValor: 0,
    descontoMensalPercentual: 0,
    precoSemestralOriginal: 647.00,
    precoSemestralFinal: 647.00,
    precoSemestralMensalEq: 107.83,
    poupancaSemestral: 72.40,
    descontoSemestralValor: 0,
    descontoSemestralPercentual: 0,
    precoAnualOriginal: 1199.00,
    precoAnualFinal: 1199.00,
    precoAnualMensalEq: 99.91,
    poupancaAnual: 239.80,
    descontoAnualValor: 0,
    descontoAnualPercentual: 0,
    promocional: false,
    percentualDesconto: 0,
    mensagemPromocao: null
  }
];

function round2(n: number): number {
  return Math.round((n + Number.EPSILON) * 100) / 100;
}

function mesesDoCiclo(ciclo?: string | null): number {
  if (ciclo === 'ANUAL') return 12;
  if (ciclo === 'SEMESTRAL') return 6;
  return 1;
}

@Component({
  selector: 'app-admin-assinatura',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule],
  template: `
    <div class="min-h-screen bg-slate-50 py-8 px-4 sm:px-6 lg:px-8 font-sans">
      <div class="max-w-6xl mx-auto space-y-8">

        <!-- Top Navigation / Back -->
        <div class="flex flex-wrap items-center justify-between gap-3">
          <a routerLink="/admin/dashboard" class="inline-flex items-center gap-2 text-xs font-semibold text-slate-600 hover:text-slate-900 transition-colors">
            <span>←</span> Voltar para o Dashboard
          </a>
          <div class="flex items-center gap-2">
            <a
              routerLink="/admin/suporte"
              class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-[11px] font-bold bg-emerald-50 text-emerald-800 border border-emerald-200 hover:bg-emerald-100 transition-colors">
              💬 Suporte / Dúvidas
            </a>
            <span class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-[11px] font-semibold bg-white text-slate-700 border border-slate-200 shadow-sm">
              💎 Gestão de Plano & Assinatura Agendoou
            </span>
          </div>
        </div>

        <!-- ========================================================================= -->
        <!-- CARD DE STATUS ATUAL DA ASSINATURA -->
        <!-- ========================================================================= -->
        <div class="bg-white rounded-2xl p-6 sm:p-8 shadow-sm border border-slate-200">
          <div class="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
            <div>
              <span class="text-[11px] font-bold tracking-wider text-rose-600 uppercase">
                Sua Conta & Licenciamento
              </span>
              <h1 class="text-2xl sm:text-3xl font-extrabold text-slate-900 tracking-tight mt-0.5">
                Planos & Renovação de Assinatura
              </h1>
              <p class="text-xs sm:text-sm text-slate-500 mt-1">
                Estabelecimento: <strong class="text-slate-800">{{ dados()?.nomeEmpresa || tenantService.nomeEmpresa() }}</strong>
              </p>
            </div>

            <button
              type="button"
              (click)="carregarStatus()"
              [disabled]="carregando()"
              class="min-h-[44px] px-4 py-2 rounded-xl text-xs font-bold border border-slate-200 text-slate-700 hover:bg-slate-50 transition-all flex items-center gap-2 disabled:opacity-50">
              <span [class.animate-spin]="carregando()">🔄</span> Atualizar Status
            </button>
          </div>

          @if (dados(); as sub) {
            <div class="grid grid-cols-1 sm:grid-cols-3 gap-4 mt-6">

              <!-- Indicador 1: Status -->
              <div class="p-4 rounded-xl bg-slate-50 border border-slate-200/80">
                <span class="text-[11px] font-semibold text-slate-400 uppercase tracking-wider block">Status Atual</span>
                <div class="mt-2">
                  @if (sub.status === 'ATIVA') {
                    <span class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-emerald-100 text-emerald-800 border border-emerald-200">
                      <span class="w-2 h-2 rounded-full bg-emerald-500"></span> Ativa & Em Dia
                    </span>
                  } @else if (sub.status === 'TRIAL') {
                    <span class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-emerald-100 text-emerald-800 border border-emerald-200">
                      <span class="w-2 h-2 rounded-full bg-emerald-500 animate-pulse"></span> Teste Grátis ({{ sub.diasRestantes ?? 7 }} dias)
                    </span>
                  } @else if (sub.status === 'VENCENDO') {
                    <span class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-amber-100 text-amber-900 border border-amber-200">
                      <span class="w-2 h-2 rounded-full bg-amber-500 animate-pulse"></span> Renovação Disponível
                    </span>
                  } @else if (sub.status === 'CANCELADA') {
                    <span class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-slate-200 text-slate-800 border border-slate-300">
                      <span class="w-2 h-2 rounded-full bg-slate-500"></span> Cancelada (sem novas cobranças)
                    </span>
                  } @else if (sub.status === 'ESTORNADO') {
                    <span class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-rose-100 text-rose-800 border border-rose-200">
                      <span class="w-2 h-2 rounded-full bg-rose-500"></span> Suspensa / Estornada
                    </span>
                  } @else {
                    <span class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-rose-100 text-rose-800 border border-rose-200">
                      <span class="w-2 h-2 rounded-full bg-rose-500"></span> Assinatura Vencida
                    </span>
                  }
                </div>
              </div>

              <!-- Indicador 2: Próximo Vencimento -->
              <div class="p-4 rounded-xl bg-slate-50 border border-slate-200/80">
                <span class="text-[11px] font-semibold text-slate-400 uppercase tracking-wider block">Válido Até</span>
                <div class="mt-1 text-lg font-extrabold text-slate-900">
                  {{ formatarData(sub.dataVencimento) }}
                </div>
                <p class="text-[11px] text-slate-500 mt-0.5">
                  @if (sub.vencida) {
                    <span class="text-rose-600 font-semibold">Vencida há {{ (sub.diasRestantes || 0) * -1 }} dia(s)</span>
                  } @else {
                    Restam <strong>{{ sub.diasRestantes ?? 0 }} dia(s)</strong> (acumulativos ao renovar)
                  }
                </p>
              </div>

              <!-- Indicador 3: Plano Selecionado -->
              <div class="p-4 rounded-xl bg-slate-50 border border-slate-200/80">
                <span class="text-[11px] font-semibold text-slate-400 uppercase tracking-wider block">Plano Selecionado</span>
                <div class="mt-1 text-lg font-extrabold text-slate-900">
                  {{ planoSelecionadoObj().nome }} ({{ labelCicloAtual() }})
                </div>
                <p class="text-[11px] text-emerald-700 font-semibold mt-0.5">
                  R$ {{ formatarMoeda(valorTotalSelecionado()) }} via PIX ou Cartão de Crédito
                  @if (cupomAplicaNoCard(planoSelecionadoObj().codigo) && cupomAplicado(); as c) {
                    <span class="block text-emerald-700 font-bold mt-0.5">
                      🎟️ Cupom {{ c.codigo }} aplicado • Desconto por {{ c.duracaoMeses }} {{ c.duracaoMeses === 1 ? 'mês' : 'meses' }}
                    </span>
                  } @else if (beneficioAplicaNoCard(planoSelecionadoObj().codigo) && sub.beneficioAtivo; as ben) {
                    <span class="block text-emerald-700 font-bold mt-0.5">
                      🔒 Desconto garantido ({{ ben.mesesRestantes }}/{{ ben.mesesTotais }} meses restantes)
                    </span>
                  } @else if (temPromocaoNoCiclo(planoSelecionadoObj())) {
                    <span class="block text-rose-600 font-bold mt-0.5">
                      🔥 Promoção de {{ formatarPct(obterDescontoPctCiclo(planoSelecionadoObj())) }} • Desconto de R$ {{ formatarMoeda(obterDescontoValorCiclo(planoSelecionadoObj())) }}
                      @if (planoSelecionadoObj().descricaoDuracaoPromocao) {
                        <span> • {{ planoSelecionadoObj().descricaoDuracaoPromocao }}</span>
                      }
                    </span>
                  }
                </p>
              </div>

            </div>

            <!-- Banner de Benefício Promocional Travado na Conta -->
            @if (sub.beneficioAtivo; as ben) {
              @if (ben.mesesRestantes > 0) {
                <div class="mt-5 p-4 rounded-2xl bg-emerald-50 border border-emerald-200 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div class="space-y-1">
                    <span class="inline-flex items-center gap-1.5 text-[10px] font-extrabold uppercase tracking-wider text-emerald-800 bg-emerald-100 border border-emerald-200 px-2.5 py-0.5 rounded-full">
                      🔒 Benefício Promocional Garantido ({{ ben.origem === 'CUPOM' ? 'Cupom' : 'Campanha' }})
                    </span>
                    <p class="text-xs sm:text-sm font-extrabold text-emerald-950">
                      {{ ben.descricao || ben.codigo || 'Condição especial ativa na sua assinatura' }}
                    </p>
                    <p class="text-[11px] text-emerald-800">
                      Mesmo se a campanha for encerrada, seu desconto segue garantido para o plano <strong>{{ ben.planoCodigo }}</strong> ({{ ben.ciclo }}). Após o término dos meses restantes, a renovação volta ao valor normal do plano.
                    </p>
                  </div>
                  <div class="px-4 py-2.5 rounded-xl bg-white border border-emerald-200 text-center shrink-0">
                    <span class="text-[10px] font-bold uppercase text-emerald-700 block">Meses Garantidos</span>
                    <strong class="text-lg font-extrabold text-emerald-900">
                      Restam {{ ben.mesesRestantes }} de {{ ben.mesesTotais }}
                    </strong>
                  </div>
                </div>
              }
            }

            <!-- Ação Self-Service de Cancelamento da Assinatura -->
            @if (sub.status === 'ATIVA' || sub.status === 'VENCENDO' || sub.recorrenciaAtiva) {
              <div class="mt-5 pt-4 border-t border-slate-100 flex flex-wrap items-center justify-between gap-3">
                <p class="text-[11px] text-slate-500">
                  Precisa pausar ou encerrar sua renovação automática? Você pode cancelar a qualquer momento sem multa.
                </p>
                <button
                  type="button"
                  (click)="abrirModalCancelamento()"
                  class="px-3.5 py-2 rounded-xl border border-rose-200 bg-rose-50/70 hover:bg-rose-100 text-rose-700 text-xs font-bold transition-all cursor-pointer">
                  Cancelar Assinatura
                </button>
              </div>
            }

            @if (mensagemCancelamento()) {
              <div class="mt-4 p-3.5 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-900 text-xs font-semibold">
                {{ mensagemCancelamento() }}
              </div>
            }
          }
        </div>

        <!-- ========================================================================= -->
        <!-- BANNER GLOBAL DE PROMOÇÃO ATIVA -->
        <!-- ========================================================================= -->
        @if (bannerPromocao(); as promo) {
          <div class="p-4 sm:p-5 rounded-2xl bg-gradient-to-r from-rose-600 via-rose-500 to-amber-500 text-white shadow-lg flex flex-col sm:flex-row items-center justify-between gap-3">
            <div class="flex items-center gap-3 text-center sm:text-left">
              <span class="text-2xl shrink-0">🔥</span>
              <div>
                <p class="text-xs sm:text-sm font-extrabold uppercase tracking-wide">
                  Promoção Ativa para Assinatura: até {{ formatarPct(promo.maiorPct) }} OFF!
                </p>
                @if (promo.mensagem) {
                  <p class="text-xs text-rose-50 font-medium mt-0.5">{{ promo.mensagem }}</p>
                }
              </div>
            </div>
            <span class="px-3.5 py-1.5 rounded-full bg-white/20 text-xs font-extrabold whitespace-nowrap">
              Desconto de até R$ {{ formatarMoeda(promo.maiorDescontoValor) }}
            </span>
          </div>
        }

        <!-- ========================================================================= -->
        <!-- CUPOM DE DESCONTO -->
        <!-- ========================================================================= -->
        <div class="bg-white rounded-2xl p-5 sm:p-6 shadow-sm border border-slate-200 space-y-3">
          <div class="flex flex-col md:flex-row md:items-center justify-between gap-4">
            <div>
              <span class="text-[11px] font-extrabold uppercase tracking-wider text-emerald-700 block">
                🎟️ Possui um Cupom de Desconto?
              </span>
              <h3 class="text-sm sm:text-base font-extrabold text-slate-900">
                Digite seu código promocional para aplicar na renovação ou contratação
              </h3>
              <p class="text-[11px] text-slate-500 mt-0.5">
                Cupons têm valor e quantidade de participantes definidos pelo administrador (não cumulativos com outras promoções).
              </p>
            </div>

            <div class="flex flex-wrap items-center gap-2 w-full md:w-auto">
              <input
                type="text"
                [ngModel]="cupomInput()"
                (ngModelChange)="cupomInput.set(($event || '').toUpperCase().trim())"
                (keyup.enter)="aplicarCupom()"
                placeholder="Ex: BLACK40"
                maxlength="40"
                class="flex-1 md:w-52 px-3.5 py-2.5 rounded-xl border border-slate-300 text-xs font-extrabold uppercase tracking-wider text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-900"
              />
              <button
                type="button"
                (click)="aplicarCupom()"
                [disabled]="validandoCupom() || !cupomInput()"
                class="min-h-[40px] px-4 py-2 rounded-xl bg-slate-950 hover:bg-slate-800 text-white font-bold text-xs shadow-sm transition-all cursor-pointer disabled:opacity-50">
                {{ validandoCupom() ? 'Validando...' : 'Aplicar Cupom' }}
              </button>
              @if (cupomAplicado()?.valido) {
                <button
                  type="button"
                  (click)="removerCupom()"
                  class="min-h-[40px] px-3 py-2 rounded-xl bg-rose-50 hover:bg-rose-100 text-rose-700 border border-rose-200 font-bold text-xs cursor-pointer">
                  Remover
                </button>
              }
            </div>
          </div>

          @if (erroCupom()) {
            <div class="p-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs font-semibold">
              ⚠️ {{ erroCupom() }}
            </div>
          }

          @if (cupomAplicado(); as cup) {
            @if (cup.valido) {
              <div class="p-3.5 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-900 text-xs flex flex-wrap items-center justify-between gap-2">
                <div>
                  <strong class="font-extrabold">✓ Cupom {{ cup.codigo }} ativo!</strong>
                  <span class="ml-1.5">{{ cup.descricao || 'Desconto especial aplicado sobre o valor padrão.' }}</span>
                  <span class="block text-[11px] text-emerald-700 font-semibold mt-0.5">
                    Duração garantida: {{ cup.duracaoMeses }} {{ cup.duracaoMeses === 1 ? 'mês' : 'meses' }}
                    @if (cup.limiteUsos && cup.usosRestantes !== null && cup.usosRestantes !== undefined) {
                      • Restam {{ cup.usosRestantes }} de {{ cup.limiteUsos }} cupons participantes
                    }
                  </span>
                </div>
                <span class="px-3 py-1 rounded-full bg-emerald-600 text-white font-extrabold text-[11px]">
                  Economia de R$ {{ formatarMoeda(cup.valorDescontoAplicado || 0) }} no ciclo atual
                </span>
              </div>
            }
          }

          @if (erroCheckout()) {
            <div class="p-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs font-semibold">
              ⚠️ {{ erroCheckout() }}
            </div>
          }
        </div>

        <!-- ========================================================================= -->
        <!-- 1. SELETOR DE CICLO DE FATURAÇÃO (MENSAL | SEMESTRAL | ANUAL) -->
        <!-- ========================================================================= -->
        <div class="text-center space-y-3">
          <h2 class="text-xl sm:text-2xl font-extrabold text-slate-900">
            Escolha o Plano e a Periodicidade Ideal
          </h2>
          <p class="text-xs sm:text-sm text-slate-500 max-w-xl mx-auto">
            Ao ativar ou renovar antecipadamente, <strong>os seus dias atuais restantes são preservados e somados</strong> integralmente ao novo período contratado.
          </p>

          <div class="pt-2 flex flex-col items-center justify-center">
            <div
              role="tablist"
              aria-label="Seletor de ciclo de faturação"
              class="inline-grid grid-cols-3 p-1.5 rounded-2xl bg-slate-200/80 border border-slate-300/70 shadow-inner w-full max-w-md">

              <button
                type="button"
                (click)="selecionarCiclo('MENSAL')"
                [class.bg-white]="cicloSelecionado() === 'MENSAL'"
                [class.text-slate-900]="cicloSelecionado() === 'MENSAL'"
                [class.shadow-sm]="cicloSelecionado() === 'MENSAL'"
                [class.text-slate-600]="cicloSelecionado() !== 'MENSAL'"
                class="min-h-[44px] px-3 py-2 rounded-xl text-xs sm:text-sm font-bold transition-all flex flex-col items-center justify-center">
                <span>Mensal</span>
                <span class="text-[10px] font-medium text-slate-400 hidden sm:inline">Preço base</span>
              </button>

              <button
                type="button"
                (click)="selecionarCiclo('SEMESTRAL')"
                [class.bg-white]="cicloSelecionado() === 'SEMESTRAL'"
                [class.text-slate-900]="cicloSelecionado() === 'SEMESTRAL'"
                [class.shadow-sm]="cicloSelecionado() === 'SEMESTRAL'"
                [class.text-slate-600]="cicloSelecionado() !== 'SEMESTRAL'"
                class="min-h-[44px] px-3 py-2 rounded-xl text-xs sm:text-sm font-bold transition-all flex flex-col items-center justify-center">
                <span>Semestral</span>
                <span class="text-[10px] font-extrabold text-emerald-600">-10% OFF</span>
              </button>

              <button
                type="button"
                (click)="selecionarCiclo('ANUAL')"
                [class.bg-slate-900]="cicloSelecionado() === 'ANUAL'"
                [class.text-white]="cicloSelecionado() === 'ANUAL'"
                [class.shadow-md]="cicloSelecionado() === 'ANUAL'"
                [class.text-slate-700]="cicloSelecionado() !== 'ANUAL'"
                class="min-h-[44px] px-3 py-2 rounded-xl text-xs sm:text-sm font-bold transition-all flex flex-col items-center justify-center">
                <span>Anual</span>
                <span
                  class="text-[10px] font-extrabold"
                  [class.text-amber-300]="cicloSelecionado() === 'ANUAL'"
                  [class.text-rose-600]="cicloSelecionado() !== 'ANUAL'">
                  2 Meses Grátis
                </span>
              </button>

            </div>
          </div>
        </div>

        <!-- ========================================================================= -->
        <!-- 2. MATRIZ DE PLANOS DINÂMICA -->
        <!-- ========================================================================= -->
        <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6 items-stretch">

          @for (plano of planos(); track plano.codigo) {
            <div
              (click)="selecionarPlano(plano.codigo)"
              [class.border-2]="plano.destaque || planoSelecionado() === plano.codigo || temPromocaoNoCiclo(plano) || cupomAplicaNoCard(plano.codigo)"
              [class.border-emerald-600]="cupomAplicaNoCard(plano.codigo) || beneficioAplicaNoCard(plano.codigo)"
              [class.border-rose-500]="!cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo) && (plano.destaque || temPromocaoNoCiclo(plano))"
              [class.border-slate-900]="!cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo) && !plano.destaque && !temPromocaoNoCiclo(plano) && planoSelecionado() === plano.codigo"
              [class.shadow-lg]="plano.destaque || planoSelecionado() === plano.codigo"
              [class.border]="!cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo) && !plano.destaque && !temPromocaoNoCiclo(plano) && planoSelecionado() !== plano.codigo"
              [class.border-slate-200]="!cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo) && !plano.destaque && !temPromocaoNoCiclo(plano) && planoSelecionado() !== plano.codigo"
              [class.md:col-span-2]="plano.codigo === 'VIP'"
              [class.lg:col-span-1]="plano.codigo === 'VIP'"
              class="bg-white rounded-2xl p-6 flex flex-col justify-between relative transition-all cursor-pointer hover:shadow-md">

              @if (plano.destaque && plano.etiquetaDestaque) {
                <div class="-mt-9 mb-3 flex justify-center">
                  <span class="inline-flex items-center gap-1 px-3.5 py-1 rounded-full bg-gradient-to-r from-rose-600 to-rose-500 text-white text-[10px] font-extrabold uppercase tracking-wider shadow">
                    ★ {{ plano.etiquetaDestaque }}
                  </span>
                </div>
              }

              <div>
                <div class="flex items-start justify-between gap-2 mb-2">
                  <div>
                    <h3 class="text-lg font-extrabold text-slate-900">{{ plano.nome }}</h3>
                    <p class="text-xs text-slate-500">{{ plano.subtitulo }}</p>
                  </div>
                  @if (cupomAplicaNoCard(plano.codigo) && cupomAplicado(); as cup) {
                    <span class="px-2 py-0.5 rounded-md bg-emerald-600 text-white text-[10px] font-extrabold shrink-0">
                      🎟️ {{ cup.codigo }}
                    </span>
                  } @else if (beneficioAplicaNoCard(plano.codigo)) {
                    <span class="px-2 py-0.5 rounded-md bg-emerald-700 text-white text-[10px] font-extrabold shrink-0">
                      🔒 Garantido
                    </span>
                  } @else if (temPromocaoNoCiclo(plano)) {
                    <span class="px-2 py-0.5 rounded-md bg-rose-600 text-white text-[10px] font-extrabold shrink-0 animate-pulse">
                      🔥 Promoção {{ formatarPct(obterDescontoPctCiclo(plano)) }} OFF
                    </span>
                  } @else if (cicloSelecionado() === 'SEMESTRAL') {
                    <span class="px-2 py-0.5 rounded-md bg-emerald-50 text-emerald-700 border border-emerald-200 text-[10px] font-extrabold shrink-0">
                      -10% OFF
                    </span>
                  } @else if (cicloSelecionado() === 'ANUAL') {
                    <span class="px-2 py-0.5 rounded-md bg-rose-50 text-rose-700 border border-rose-200 text-[10px] font-extrabold shrink-0">
                      2 Meses Grátis
                    </span>
                  }
                </div>

                <!-- Valores Calculados por Ciclo -->
                <div class="my-4 p-3.5 rounded-xl border"
                     [class.bg-emerald-50/70]="cupomAplicaNoCard(plano.codigo) || beneficioAplicaNoCard(plano.codigo)"
                     [class.border-emerald-200]="cupomAplicaNoCard(plano.codigo) || beneficioAplicaNoCard(plano.codigo)"
                     [class.bg-rose-50/50]="!cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo) && (plano.destaque || temPromocaoNoCiclo(plano))"
                     [class.border-rose-200]="!cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo) && (plano.destaque || temPromocaoNoCiclo(plano))"
                     [class.bg-slate-50]="!cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo) && !plano.destaque && !temPromocaoNoCiclo(plano)"
                     [class.border-slate-200/70]="!cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo) && !plano.destaque && !temPromocaoNoCiclo(plano)">

                  @if (cupomAplicaNoCard(plano.codigo) || beneficioAplicaNoCard(plano.codigo) || temPromocaoNoCiclo(plano)) {
                    @if (obterOriginalCiclo(plano) > obterTotalPlano(plano)) {
                      <p class="text-[11px] text-slate-500 mb-0.5">
                        De <span class="line-through font-semibold">R$ {{ formatarMoeda(obterOriginalCiclo(plano)) }}</span>
                      </p>
                    }
                  }

                  @if (cicloSelecionado() === 'MENSAL') {
                    <div class="flex items-baseline gap-1">
                      <span class="text-xs font-bold text-slate-500">R$</span>
                      <span class="text-2xl sm:text-3xl font-extrabold text-slate-900">{{ formatarMoeda(obterTotalPlano(plano)) }}</span>
                      <span class="text-xs font-semibold text-slate-500">/mês</span>
                    </div>
                    <p class="text-[11px] text-slate-500 mt-0.5">Faturação mensal via PIX ou Cartão</p>
                  }

                  @if (cicloSelecionado() === 'SEMESTRAL') {
                    <div class="flex items-baseline gap-1">
                      <span class="text-xs font-bold text-slate-500">R$</span>
                      <span class="text-2xl sm:text-3xl font-extrabold text-slate-900">{{ formatarMoeda(obterTotalPlano(plano) / 6) }}</span>
                      <span class="text-xs font-semibold text-slate-500">/mês*</span>
                    </div>
                    <p class="text-[11px] text-slate-700 font-semibold mt-0.5">
                      R$ {{ formatarMoeda(obterTotalPlano(plano)) }}/semestre
                      @if (plano.poupancaSemestral > 0 && !cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo)) {
                        <span class="text-emerald-700 font-bold">(Poupa R$ {{ formatarMoeda(plano.poupancaSemestral) }})</span>
                      }
                    </p>
                  }

                  @if (cicloSelecionado() === 'ANUAL') {
                    <div class="flex items-baseline gap-1">
                      <span class="text-xs font-bold text-slate-500">R$</span>
                      <span class="text-2xl sm:text-3xl font-extrabold text-slate-900">{{ formatarMoeda(obterTotalPlano(plano) / 12) }}</span>
                      <span class="text-xs font-semibold text-slate-500">/mês*</span>
                    </div>
                    <p class="text-[11px] text-slate-700 font-semibold mt-0.5">
                      R$ {{ formatarMoeda(obterTotalPlano(plano)) }}/ano
                      @if (plano.poupancaAnual > 0 && !cupomAplicaNoCard(plano.codigo) && !beneficioAplicaNoCard(plano.codigo)) {
                        <span class="text-rose-600 font-bold">(Poupa R$ {{ formatarMoeda(plano.poupancaAnual) }})</span>
                      }
                    </p>
                  }

                  @if (cupomAplicaNoCard(plano.codigo) && cupomAplicado(); as cup) {
                    <div class="mt-2.5 p-2 rounded-lg bg-emerald-600 text-white text-[11px] font-extrabold shadow-sm space-y-0.5">
                      <span class="block">
                        🎟️ Cupom {{ cup.codigo }} • Desconto de R$ {{ formatarMoeda(obterOriginalCiclo(plano) - obterTotalPlano(plano)) }}
                      </span>
                      <span class="block text-[10px] font-bold text-emerald-100">
                        ✓ Válido por {{ cup.duracaoMeses }} {{ cup.duracaoMeses === 1 ? 'mês' : 'meses' }} (valor garantido ao ativar)
                      </span>
                    </div>
                  } @else if (beneficioAplicaNoCard(plano.codigo) && dados()?.beneficioAtivo; as ben) {
                    <div class="mt-2.5 p-2 rounded-lg bg-emerald-700 text-white text-[11px] font-extrabold shadow-sm space-y-0.5">
                      <span class="block">
                        🔒 Seu Desconto Travado • Restam {{ ben.mesesRestantes }} de {{ ben.mesesTotais }} {{ ben.mesesTotais === 1 ? 'mês' : 'meses' }}
                      </span>
                      <span class="block text-[10px] font-bold text-emerald-100">
                        ✓ Benefício garantido para sua loja mesmo se a campanha encerrar
                      </span>
                    </div>
                  } @else if (temPromocaoNoCiclo(plano)) {
                    <div class="mt-2.5 p-2 rounded-lg bg-rose-600 text-white text-[11px] font-extrabold shadow-sm space-y-0.5">
                      <span class="block">
                        🔥 Promoção de {{ formatarPct(obterDescontoPctCiclo(plano)) }} • Desconto de R$ {{ formatarMoeda(obterDescontoValorCiclo(plano)) }}
                      </span>
                      @if (plano.tipoPromocao === 'RECORRENTE_12_MESES') {
                        <span class="block text-[10px] font-bold text-amber-200">
                          @if (cicloSelecionado() === 'MENSAL') {
                            ✓ Válido em todos os meses durante 12 meses (Economia de R$ {{ formatarMoeda(obterDescontoValorCiclo(plano) * 12) }}/ano)
                          } @else {
                            ✓ Desconto válido por 12 meses
                          }
                        </span>
                      } @else if (plano.tipoPromocao === 'SOMENTE_ANUAL') {
                        <span class="block text-[10px] font-bold text-amber-200">
                          ✓ Exclusivo no Plano Anual (12 meses)
                        </span>
                      } @else {
                        <span class="block text-[10px] font-bold text-amber-200">
                          ✓ Válido somente no 1º mês (depois R$ {{ formatarMoeda(obterOriginalCiclo(plano)) }}/mês)
                        </span>
                      }
                      @if (plano.promocaoVagasRestantes !== null && plano.promocaoVagasRestantes !== undefined && plano.promocaoLimiteUsos) {
                        <span class="block text-[10px] font-extrabold text-white bg-black/20 px-2 py-0.5 rounded w-fit mt-0.5">
                          🎟️ Restam {{ plano.promocaoVagasRestantes }} de {{ plano.promocaoLimiteUsos }} vagas promocionais
                        </span>
                      }
                      @if (plano.mensagemPromocao) {
                        <span class="block text-[10px] font-medium text-rose-100 mt-0.5">
                          {{ plano.mensagemPromocao }}
                        </span>
                      }
                    </div>
                  } @else if (plano.promocional && plano.tipoPromocao === 'SOMENTE_ANUAL' && cicloSelecionado() !== 'ANUAL') {
                    <button
                      type="button"
                      (click)="selecionarCiclo('ANUAL'); $event.stopPropagation()"
                      class="mt-2.5 w-full text-left p-2 rounded-lg bg-rose-100 hover:bg-rose-200 text-rose-800 text-[11px] font-extrabold cursor-pointer">
                      🔥 Promoção de {{ formatarPct(plano.descontoAnualPercentual) }} disponível no Anual →
                    </button>
                  } @else if (plano.promocional && plano.tipoPromocao === 'PRIMEIRO_MES' && cicloSelecionado() !== 'MENSAL') {
                    <button
                      type="button"
                      (click)="selecionarCiclo('MENSAL'); $event.stopPropagation()"
                      class="mt-2.5 w-full text-left p-2 rounded-lg bg-rose-100 hover:bg-rose-200 text-rose-800 text-[11px] font-extrabold cursor-pointer">
                      🔥 Promoção de {{ formatarPct(plano.descontoMensalPercentual) }} disponível no 1º mês →
                    </button>
                  }
                </div>

                <!-- Lista de Benefícios -->
                <div class="space-y-2 mb-5">
                  @if (plano.beneficiosBaseTexto) {
                    <span class="text-[11px] font-bold text-rose-600 uppercase tracking-wider block">
                      {{ plano.beneficiosBaseTexto }}
                    </span>
                  }
                  <ul class="space-y-2 text-xs text-slate-700">
                    @for (item of plano.funcionalidades; track item) {
                      <li class="flex items-start gap-2 leading-snug">
                        <span class="text-emerald-600 font-extrabold">✓</span>
                        <span>{{ item }}</span>
                      </li>
                    }
                  </ul>
                </div>
              </div>

              <div>
                <button
                  type="button"
                  (click)="abrirModalCheckout(plano.codigo); $event.stopPropagation()"
                  [disabled]="carregando()"
                  [class.bg-rose-600]="plano.destaque"
                  [class.hover:bg-rose-700]="plano.destaque"
                  [class.text-white]="plano.destaque || planoSelecionado() === plano.codigo"
                  [class.bg-slate-900]="!plano.destaque && planoSelecionado() === plano.codigo"
                  [class.bg-slate-100]="!plano.destaque && planoSelecionado() !== plano.codigo"
                  [class.text-slate-800]="!plano.destaque && planoSelecionado() !== plano.codigo"
                  [class.hover:bg-slate-200]="!plano.destaque && planoSelecionado() !== plano.codigo"
                  class="w-full min-h-[44px] py-2.5 px-4 rounded-xl font-bold text-sm transition-all flex items-center justify-center gap-1.5 shadow-sm cursor-pointer disabled:opacity-50">
                  <span>Assinar</span>
                </button>
              </div>

            </div>
          }

        </div>

        @if (pagamentoAprovado() && !modalAberto()) {
          <div class="p-8 rounded-2xl bg-emerald-50 border border-emerald-200 text-center space-y-3">
            <div class="w-14 h-14 rounded-full bg-emerald-100 text-emerald-700 flex items-center justify-center text-2xl mx-auto">
              ✓
            </div>
            <h2 class="text-xl font-extrabold text-slate-900">
              Assinatura Ativada com Sucesso!
            </h2>
            <p class="text-sm text-emerald-800 max-w-lg mx-auto">
              Sua assinatura foi atualizada e todos os dias anteriores restantes foram somados.
            </p>
            <p class="text-xs text-slate-600">
              Novo Vencimento: <strong class="text-slate-900">{{ formatarData(novoVencimento() || dados()?.dataVencimento) }}</strong>
            </p>
          </div>
        }

      </div>
    </div>

    <!-- ========================================================================= -->
    <!-- MODAL DE CHECKOUT TRANSPARENTE ASAAS (PIX & CARTÃO DE CRÉDITO) -->
    <!-- ========================================================================= -->
    @if (modalAberto()) {
      <div
        class="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 p-4 backdrop-blur-sm"
        (click)="fecharModal()">
        <div
          class="relative max-h-[92vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl"
          (click)="$event.stopPropagation()">

          <!-- Cabeçalho da Modal -->
          <div class="flex items-start justify-between gap-3 border-b border-slate-100 pb-4">
            <div>
              <span class="inline-flex items-center rounded-full bg-rose-50 px-2.5 py-0.5 text-[11px] font-bold text-rose-700">
                Pagamento Seguro • Agendoou
              </span>
              <h2 class="mt-1.5 text-xl font-extrabold text-slate-900">
                {{ planoSelecionadoObj().nome }} ({{ labelCicloAtual() }})
              </h2>
              <p class="mt-0.5 text-sm font-extrabold text-emerald-600">
                R$ {{ formatarMoeda(valorTotalSelecionado()) }}
                <span class="text-xs font-medium text-slate-500">
                  {{ cicloSelecionado() === 'ANUAL' ? '/ano' : (cicloSelecionado() === 'SEMESTRAL' ? '/semestre' : '/mês') }}
                </span>
              </p>
            </div>
            <button
              type="button"
              (click)="fecharModal()"
              class="rounded-xl p-2 text-slate-400 transition hover:bg-slate-100 hover:text-slate-700 cursor-pointer"
              aria-label="Fechar modal">
              ✕
            </button>
          </div>

          @if (modalErro()) {
            <div class="mt-4 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs font-semibold text-rose-700">
              ⚠️ {{ modalErro() }}
            </div>
          }
          @if (modalInfo()) {
            <div class="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs font-semibold text-emerald-800">
              {{ modalInfo() }}
            </div>
          }

          <!-- Estado: Pagamento Confirmado -->
          @if (pagamentoAprovado()) {
            <div class="py-6 text-center space-y-3">
              <div class="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-emerald-100 text-2xl font-bold text-emerald-700">
                ✓
              </div>
              <h3 class="text-lg font-extrabold text-slate-900">Assinatura ativada com sucesso!</h3>
              <p class="text-sm text-slate-600">
                Seu plano <strong>{{ planoSelecionadoObj().nome }} ({{ labelCicloAtual() }})</strong> já está ativo e os dias restantes anteriores foram preservados.
              </p>
              <p class="text-xs text-slate-500">
                Novo Vencimento: <strong class="text-slate-900">{{ formatarData(novoVencimento() || dados()?.dataVencimento) }}</strong>
              </p>
              <button
                type="button"
                (click)="fecharModal()"
                class="mt-4 w-full min-h-[44px] rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-sm transition cursor-pointer">
                Concluir
              </button>
            </div>
          } @else {
            <!-- Abas: PIX | Cartão de Crédito -->
            <div class="mt-5 grid grid-cols-2 gap-2 rounded-xl bg-slate-100 p-1">
              <button
                type="button"
                (click)="selecionarMetodoModal('PIX')"
                class="rounded-lg py-2.5 text-xs font-bold transition cursor-pointer"
                [ngClass]="metodoModal() === 'PIX' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'">
                PIX
              </button>
              <button
                type="button"
                (click)="selecionarMetodoModal('CARTAO_CREDITO')"
                class="rounded-lg py-2.5 text-xs font-bold transition cursor-pointer"
                [ngClass]="metodoModal() === 'CARTAO_CREDITO' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'">
                Cartão de Crédito
              </button>
            </div>

            <!-- ABA PIX -->
            @if (metodoModal() === 'PIX') {
              @if (modalPixQr() || modalPixCopiaCola()) {
                <div class="mt-5 space-y-4">
                  @if (modalPixQr()) {
                    <div class="flex flex-col items-center rounded-2xl border border-slate-200 bg-slate-50 p-4">
                      <p class="mb-2 text-xs font-bold text-slate-800">Escaneie o QR Code no aplicativo do seu banco</p>
                      <img
                        [src]="'data:image/png;base64,' + modalPixQr()"
                        alt="QR Code PIX"
                        class="h-48 w-48 rounded-xl border border-slate-200 bg-white p-2 shadow-sm object-contain" />
                    </div>
                  }

                  @if (modalPixCopiaCola()) {
                    <div>
                      <label class="block text-xs font-bold text-slate-700 mb-1.5">Código PIX Copia e Cola:</label>
                      <div class="flex gap-2">
                        <input
                          type="text"
                          readonly
                          [value]="modalPixCopiaCola() || ''"
                          class="w-full px-3 py-2.5 rounded-xl border border-slate-300 bg-slate-50 font-mono text-xs text-slate-700 focus:outline-none select-all" />
                        <button
                          type="button"
                          (click)="copiarPix(modalPixCopiaCola() || undefined)"
                          class="shrink-0 px-4 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 text-white font-bold text-xs transition cursor-pointer">
                          {{ copiado() ? 'Copiado ✓' : 'Copiar' }}
                        </button>
                      </div>
                    </div>
                  }

                  <div class="rounded-xl bg-emerald-50 border border-emerald-200 p-3 text-center text-xs text-emerald-800">
                    Assim que o PIX for pago, seu plano será liberado automaticamente em segundos.
                  </div>

                  <button
                    type="button"
                    (click)="verificarPagamentoManual()"
                    [disabled]="processandoModal()"
                    class="w-full min-h-[44px] rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs transition cursor-pointer disabled:opacity-50">
                    {{ processandoModal() ? 'Verificando...' : 'Já paguei! Atualizar meu plano' }}
                  </button>
                </div>
              } @else {
                <div class="mt-5 space-y-4">
                  <div class="rounded-xl border border-slate-200 bg-slate-50 p-4 text-xs text-slate-600">
                    <p class="font-bold text-slate-800">Pagamento instantâneo via PIX</p>
                    <p class="mt-1">
                      Gere o QR Code ou código Copia e Cola abaixo e pague pelo aplicativo do seu banco. A liberação do seu plano é automática.
                    </p>
                  </div>

                  <button
                    type="button"
                    (click)="gerarPixNaModal()"
                    [disabled]="processandoModal()"
                    class="w-full min-h-[44px] rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-sm transition cursor-pointer disabled:opacity-50">
                    {{ processandoModal() ? 'Gerando QR Code PIX...' : 'Gerar QR Code PIX — R$ ' + formatarMoeda(valorTotalSelecionado()) }}
                  </button>
                </div>
              }
            }

            <!-- ABA CARTÃO DE CRÉDITO (CHECKOUT TRANSPARENTE) -->
            @if (metodoModal() === 'CARTAO_CREDITO') {
              <form (ngSubmit)="confirmarCartaoNaModal()" class="mt-5 space-y-3.5">
                @if (cicloSelecionado() !== 'MENSAL') {
                  <div>
                    <label class="mb-1 block text-xs font-bold text-slate-700">Parcelas</label>
                    <select
                      [(ngModel)]="parcelasModal"
                      name="parcelasModal"
                      class="w-full px-3 py-2.5 rounded-xl border border-slate-300 bg-white text-xs font-semibold text-slate-800 focus:outline-none focus:ring-2 focus:ring-slate-900">
                      @for (n of opcoesParcelas(); track n) {
                        <option [ngValue]="n">
                          {{ n }}x de R$ {{ formatarMoeda(valorTotalSelecionado() / n) }} (Total R$ {{ formatarMoeda(valorTotalSelecionado()) }})
                        </option>
                      }
                    </select>
                  </div>
                }

                <div>
                  <label class="mb-1 block text-xs font-bold text-slate-700">Nome impresso no cartão</label>
                  <input
                    type="text"
                    [(ngModel)]="cartaoForm.nomeTitular"
                    name="nomeTitular"
                    required
                    placeholder="Ex.: MARIA S OLIVEIRA"
                    class="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 text-sm uppercase text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-900" />
                </div>

                <div>
                  <label class="mb-1 block text-xs font-bold text-slate-700">Número do cartão</label>
                  <input
                    type="text"
                    [ngModel]="cartaoForm.numeroCartao"
                    (ngModelChange)="formatarNumeroCartao($event)"
                    name="numeroCartao"
                    inputmode="numeric"
                    maxlength="19"
                    required
                    placeholder="0000 0000 0000 0000"
                    class="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 font-mono text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-900" />
                </div>

                <div class="grid grid-cols-2 gap-3">
                  <div>
                    <label class="mb-1 block text-xs font-bold text-slate-700">Validade (MM/AA)</label>
                    <input
                      type="text"
                      [ngModel]="validadeCartao"
                      (ngModelChange)="formatarValidade($event)"
                      name="validadeCartao"
                      inputmode="numeric"
                      maxlength="5"
                      required
                      placeholder="12/30"
                      class="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 font-mono text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-900" />
                  </div>
                  <div>
                    <label class="mb-1 block text-xs font-bold text-slate-700">CVV</label>
                    <input
                      type="password"
                      [(ngModel)]="cartaoForm.cvv"
                      name="cvv"
                      inputmode="numeric"
                      maxlength="4"
                      required
                      placeholder="123"
                      class="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 font-mono text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-900" />
                  </div>
                </div>

                <div class="grid grid-cols-3 gap-3">
                  <div class="col-span-2">
                    <label class="mb-1 block text-xs font-bold text-slate-700">CEP do titular</label>
                    <input
                      type="text"
                      [ngModel]="cartaoForm.cep"
                      (ngModelChange)="formatarCep($event)"
                      name="cep"
                      inputmode="numeric"
                      maxlength="9"
                      required
                      placeholder="00000-000"
                      class="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 font-mono text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-900" />
                  </div>
                  <div>
                    <label class="mb-1 block text-xs font-bold text-slate-700">Número</label>
                    <input
                      type="text"
                      [(ngModel)]="cartaoForm.numeroEndereco"
                      name="numeroEndereco"
                      required
                      placeholder="123"
                      class="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-slate-900" />
                  </div>
                </div>

                <p class="text-[11px] text-slate-500">
                  🔒 Pagamento criptografado diretamente com o gateway. Não armazenamos os dados do seu cartão.
                </p>

                <button
                  type="submit"
                  [disabled]="processandoModal()"
                  class="w-full min-h-[44px] rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-sm transition cursor-pointer disabled:opacity-50">
                  @if (processandoModal()) {
                    Processando pagamento...
                  } @else if (cicloSelecionado() !== 'MENSAL' && parcelasModal > 1) {
                    Assinar em {{ parcelasModal }}x de R$ {{ formatarMoeda(valorTotalSelecionado() / parcelasModal) }}
                  } @else {
                    Confirmar Assinatura — R$ {{ formatarMoeda(valorTotalSelecionado()) }}
                  }
                </button>
              </form>
            }
          }
        </div>
      </div>
    }

    <!-- Modal de Confirmação de Cancelamento Self-Service -->
    @if (modalCancelamentoAberto()) {
      <div class="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm p-4">
        <div class="bg-white rounded-3xl w-full max-w-md shadow-2xl border border-slate-200 p-6 space-y-4">
          <div class="flex items-center justify-between">
            <h3 class="text-base font-extrabold text-slate-900">Cancelar Renovação da Assinatura</h3>
            <button type="button" (click)="fecharModalCancelamento()" class="text-slate-400 hover:text-slate-700 font-bold">✕</button>
          </div>
          <p class="text-xs text-slate-600 leading-relaxed">
            Ao confirmar, cancelaremos imediatamente a cobrança recorrente no gateway Asaas.
            <strong>Você continuará com acesso normal até {{ formatarData(dados()?.dataVencimento) }}</strong> e não haverá novas cobranças.
          </p>
          <div>
            <label class="block text-xs font-bold text-slate-700 mb-1">Motivo do cancelamento (opcional):</label>
            <textarea
              rows="3"
              [(ngModel)]="motivoCancelamento"
              maxlength="280"
              placeholder="Conte-nos como podemos melhorar..."
              class="w-full px-3.5 py-2.5 rounded-xl border border-slate-300 text-xs focus:ring-2 focus:ring-slate-900 focus:outline-none"></textarea>
          </div>
          @if (erroCancelamento()) {
            <div class="p-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs font-semibold">
              {{ erroCancelamento() }}
            </div>
          }
          <div class="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              (click)="fecharModalCancelamento()"
              class="px-4 py-2.5 rounded-xl border border-slate-200 text-slate-600 text-xs font-bold hover:bg-slate-50">
              Manter Plano
            </button>
            <button
              type="button"
              (click)="confirmarCancelamento()"
              [disabled]="cancelandoAssinatura()"
              class="px-4 py-2.5 rounded-xl bg-rose-600 hover:bg-rose-700 text-white text-xs font-extrabold disabled:opacity-50">
              {{ cancelandoAssinatura() ? 'Cancelando...' : 'Confirmar Cancelamento' }}
            </button>
          </div>
        </div>
      </div>
    }
  `
})
export class AdminAssinaturaComponent implements OnInit, OnDestroy {
  private api = inject(ApiService);
  tenantService = inject(TenantService);
  private route = inject(ActivatedRoute);

  carregando = signal(false);
  copiado = signal(false);
  dados = signal<AssinaturaStatusResponse | null>(null);
  pagamentoAprovado = signal(false);
  novoVencimento = signal<string | null>(null);

  cicloSelecionado = signal<CicloFaturacao>('MENSAL');
  planoSelecionado = signal<PlanoId | string>('PRO');
  planos = signal<PlanoAssinatura[]>(PLANOS_PADRAO_ADMIN);

  // Estado da Modal de Checkout Transparente (Asaas)
  modalAberto = signal(false);
  metodoModal = signal<'PIX' | 'CARTAO_CREDITO'>('PIX');
  processandoModal = signal(false);
  modalErro = signal<string | null>(null);
  modalInfo = signal<string | null>(null);
  modalPaymentId = signal<string | null>(null);
  modalPixQr = signal<string | null>(null);
  modalPixCopiaCola = signal<string | null>(null);

  parcelasModal = 1;
  validadeCartao = '';
  cartaoForm: CartaoCreditoRequest = {
    nomeTitular: '',
    numeroCartao: '',
    mesValidade: '',
    anoValidade: '',
    cvv: '',
    cep: '',
    numeroEndereco: ''
  };

  opcoesParcelas = computed(() => {
    const c = this.cicloSelecionado();
    if (c === 'ANUAL') return [1, 2, 3, 4, 5, 6, 10, 12];
    if (c === 'SEMESTRAL') return [1, 2, 3, 4, 5, 6];
    return [1];
  });

  // Cupom de desconto
  cupomInput = signal('');
  validandoCupom = signal(false);
  cupomAplicado = signal<ValidarCupomResponse | null>(null);
  erroCupom = signal<string | null>(null);
  erroCheckout = signal<string | null>(null);

  // Cancelamento self-service
  modalCancelamentoAberto = signal(false);
  cancelandoAssinatura = signal(false);
  motivoCancelamento = '';
  erroCancelamento = signal<string | null>(null);
  mensagemCancelamento = signal<string | null>(null);

  abrirModalCancelamento(): void {
    this.erroCancelamento.set(null);
    this.motivoCancelamento = '';
    this.modalCancelamentoAberto.set(true);
  }

  fecharModalCancelamento(): void {
    this.modalCancelamentoAberto.set(false);
  }

  confirmarCancelamento(): void {
    this.cancelandoAssinatura.set(true);
    this.erroCancelamento.set(null);
    this.api.cancelarAssinatura(this.motivoCancelamento).subscribe({
      next: (res) => {
        this.cancelandoAssinatura.set(false);
        this.modalCancelamentoAberto.set(false);
        this.mensagemCancelamento.set(res.mensagem || 'Assinatura cancelada com sucesso.');
        this.carregarStatus();
      },
      error: (err) => {
        this.cancelandoAssinatura.set(false);
        this.erroCancelamento.set(err?.error?.detail || err?.error?.message || 'Não foi possível cancelar a assinatura no momento.');
      }
    });
  }

  private usuarioAlterouSelecao = false;

  bannerPromocao = computed(() => {
    let maiorPct = 0;
    let maiorDescontoValor = 0;
    let mensagem: string | null = null;
    for (const p of this.planos()) {
      if (this.temPromocaoNoCiclo(p)) {
        const pct = this.obterDescontoPctCiclo(p);
        const val = this.obterDescontoValorCiclo(p);
        if (pct > maiorPct) maiorPct = pct;
        if (val > maiorDescontoValor) maiorDescontoValor = val;
        if (!mensagem && p.mensagemPromocao) mensagem = p.mensagemPromocao;
      }
    }
    return maiorPct > 0 ? { maiorPct, maiorDescontoValor, mensagem } : null;
  });

  planoSelecionadoObj = computed(() => {
    const lista = this.planos();
    return lista.find(p => p.codigo === this.planoSelecionado()) || lista[1] || lista[0];
  });

  valorTotalSelecionado = computed(() => {
    return this.obterTotalPlano(this.planoSelecionadoObj());
  });

  labelCicloAtual = computed(() => {
    const c = this.cicloSelecionado();
    return c === 'SEMESTRAL' ? 'Semestral' : (c === 'ANUAL' ? 'Anual' : 'Mensal');
  });

  private intervalPolling: any = null;

  ngOnInit(): void {
    this.carregarPlanos();

    const paymentIdRetorno = this.route.snapshot.queryParamMap.get('payment_id') || this.route.snapshot.queryParamMap.get('collection_id');
    if (paymentIdRetorno) {
      this.api.consultarStatusPagamento(paymentIdRetorno).subscribe({
        next: (res) => {
          if (res.pago || res.status === 'approved') {
            this.pagamentoAprovado.set(true);
            if (res.tenant?.dataVencimento) {
              this.novoVencimento.set(res.tenant.dataVencimento);
            }
          }
          this.carregarStatus();
        },
        error: () => this.carregarStatus()
      });
    } else {
      this.carregarStatus();
    }
  }

  ngOnDestroy(): void {
    this.pararPolling();
  }

  carregarPlanos(): void {
    this.api.getPlanosPublicos().subscribe({
      next: (lista) => {
        if (Array.isArray(lista) && lista.length > 0) {
          this.planos.set(lista);
        }
      },
      error: () => {}
    });
  }

  selecionarCiclo(ciclo: CicloFaturacao): void {
    this.usuarioAlterouSelecao = true;
    this.cicloSelecionado.set(ciclo);
    if (this.cupomAplicado()?.codigo) {
      this.validarCupomNoServidor(this.cupomAplicado()!.codigo!, this.planoSelecionado(), ciclo);
    }
  }

  selecionarPlano(plano: string): void {
    this.usuarioAlterouSelecao = true;
    this.planoSelecionado.set(plano);
    if (this.cupomAplicado()?.codigo) {
      this.validarCupomNoServidor(this.cupomAplicado()!.codigo!, plano, this.cicloSelecionado());
    }
  }

  aplicarCupom(): void {
    const code = this.cupomInput().trim().toUpperCase();
    if (!code) {
      this.erroCupom.set('Digite o código do cupom.');
      return;
    }
    this.validarCupomNoServidor(code, this.planoSelecionado(), this.cicloSelecionado());
  }

  removerCupom(): void {
    this.cupomAplicado.set(null);
    this.erroCupom.set(null);
    this.erroCheckout.set(null);
    this.cupomInput.set('');
  }

  private validarCupomNoServidor(codigo: string, plano: string, ciclo: CicloFaturacao): void {
    this.validandoCupom.set(true);
    this.erroCupom.set(null);
    this.erroCheckout.set(null);

    this.api.validarCupom(codigo, plano, ciclo).subscribe({
      next: (res) => {
        this.validandoCupom.set(false);
        if (res.valido) {
          this.cupomAplicado.set(res);
          this.cupomInput.set(res.codigo || codigo);
        } else {
          this.cupomAplicado.set(null);
          this.erroCupom.set(res.mensagem || 'Cupom inválido ou expirado.');
        }
      },
      error: (err) => {
        this.validandoCupom.set(false);
        this.cupomAplicado.set(null);
        this.erroCupom.set(err?.error?.message || err?.error?.error || 'Não foi possível validar o cupom.');
      }
    });
  }

  cupomAplicaNoCard(planoCodigo: string): boolean {
    const c = this.cupomAplicado();
    if (!c || !c.valido) return false;
    const pAp = (c.planoAplicavel || 'TODOS').toUpperCase();
    const cAp = (c.cicloAplicavel || 'TODOS').toUpperCase();
    return (pAp === 'TODOS' || pAp === planoCodigo.toUpperCase())
      && (cAp === 'TODOS' || cAp === this.cicloSelecionado());
  }

  beneficioAplicaNoCard(planoCodigo: string): boolean {
    if (this.cupomAplicaNoCard(planoCodigo)) return false;
    const ben = this.dados()?.beneficioAtivo;
    if (!ben || !ben.mesesRestantes || ben.mesesRestantes <= 0) return false;
    return !ben.planoCodigo || ben.planoCodigo.toUpperCase() === planoCodigo.toUpperCase();
  }

  private calcularValorBeneficioNoCard(ben: BeneficioAtivo, plano: PlanoAssinatura): number | null {
    const cicloAtual = this.cicloSelecionado();
    const mesesAlvo = mesesDoCiclo(cicloAtual);
    if (ben.ciclo && ben.ciclo.toUpperCase() === cicloAtual && ben.mesesRestantes >= mesesAlvo && ben.valorPromocional && ben.valorPromocional > 0) {
      return Number(ben.valorPromocional);
    }
    const origAlvo = this.obterOriginalCiclo(plano);
    if (!ben.valorOriginal || !ben.valorPromocional) return null;
    const mesesBase = Math.max(1, mesesDoCiclo(ben.ciclo));
    const descPorMes = Math.max(0, Number(ben.valorOriginal) - Number(ben.valorPromocional)) / mesesBase;
    const mesesCobertos = Math.min(ben.mesesRestantes, mesesAlvo);
    return Math.max(1, round2(origAlvo - descPorMes * mesesCobertos));
  }

  private calcularValorCupomNoCard(cup: ValidarCupomResponse, plano: PlanoAssinatura): number {
    if (cup.planoAplicavel && cup.planoAplicavel !== 'TODOS' && cup.valorFinal) {
      return Number(cup.valorFinal);
    }
    if (plano.codigo.toUpperCase() === this.planoSelecionado().toUpperCase() && cup.valorFinal) {
      return Number(cup.valorFinal);
    }
    const orig = this.obterOriginalCiclo(plano);
    const mesesCiclo = mesesDoCiclo(this.cicloSelecionado());
    const duracao = Math.max(1, Number(cup.duracaoMeses || 1));
    const cobertos = Math.min(mesesCiclo, duracao);
    const valDesc = Number(cup.valorDesconto || 0);
    const desconto = cup.tipoDesconto === 'VALOR_FIXO'
      ? round2(valDesc * cobertos)
      : round2(orig * (valDesc / 100) * (cobertos / mesesCiclo));
    return Math.max(1, round2(orig - desconto));
  }

  obterTotalPlano(plano: PlanoAssinatura): number {
    const cup = this.cupomAplicado();
    if (cup && cup.valido && this.cupomAplicaNoCard(plano.codigo)) {
      return this.calcularValorCupomNoCard(cup, plano);
    }
    const ben = this.dados()?.beneficioAtivo;
    if (ben && this.beneficioAplicaNoCard(plano.codigo)) {
      const vBen = this.calcularValorBeneficioNoCard(ben, plano);
      if (vBen !== null) return vBen;
    }
    const c = this.cicloSelecionado();
    if (c === 'SEMESTRAL') return Number(plano.precoSemestralFinal || 0);
    if (c === 'ANUAL') return Number(plano.precoAnualFinal || 0);
    return Number(plano.precoMensalFinal || 0);
  }

  temPromocaoNoCiclo(plano: PlanoAssinatura): boolean {
    return plano.promocional && this.obterDescontoValorCiclo(plano) > 0;
  }

  obterOriginalCiclo(plano: PlanoAssinatura): number {
    const c = this.cicloSelecionado();
    if (c === 'SEMESTRAL') return Number(plano.precoSemestralOriginal || 0);
    if (c === 'ANUAL') return Number(plano.precoAnualOriginal || 0);
    return Number(plano.precoMensalOriginal || 0);
  }

  obterDescontoValorCiclo(plano: PlanoAssinatura): number {
    const c = this.cicloSelecionado();
    if (c === 'SEMESTRAL') return Number(plano.descontoSemestralValor || 0);
    if (c === 'ANUAL') return Number(plano.descontoAnualValor || 0);
    return Number(plano.descontoMensalValor || 0);
  }

  obterDescontoPctCiclo(plano: PlanoAssinatura): number {
    const c = this.cicloSelecionado();
    if (c === 'SEMESTRAL') return Number(plano.descontoSemestralPercentual || 0);
    if (c === 'ANUAL') return Number(plano.descontoAnualPercentual || 0);
    return Number(plano.descontoMensalPercentual || 0);
  }

  formatarMoeda(valor: number): string {
    return Number(valor || 0).toLocaleString('pt-BR', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    });
  }

  formatarPct(pct: number): string {
    const n = Math.round((Number(pct || 0) + Number.EPSILON) * 10) / 10;
    return `${Number.isInteger(n) ? n : n.toFixed(1).replace('.', ',')}%`;
  }

  carregarStatus(): void {
    this.carregando.set(true);
    const slug = this.route.snapshot.queryParamMap.get('slug') || this.tenantService.tenant()?.slug || undefined;

    this.api.obterStatusAssinatura(slug).subscribe({
      next: (res) => {
        this.dados.set(res);
        this.carregando.set(false);
        if (!this.usuarioAlterouSelecao && res.beneficioAtivo && res.beneficioAtivo.mesesRestantes > 0) {
          if (res.beneficioAtivo.planoCodigo) {
            this.planoSelecionado.set(res.beneficioAtivo.planoCodigo);
          }
          if (res.beneficioAtivo.ciclo === 'MENSAL' || res.beneficioAtivo.ciclo === 'SEMESTRAL' || res.beneficioAtivo.ciclo === 'ANUAL') {
            this.cicloSelecionado.set(res.beneficioAtivo.ciclo as CicloFaturacao);
          }
        }
      },
      error: (err) => {
        console.error('Erro ao carregar status da assinatura:', err);
        this.carregando.set(false);
      }
    });
  }

  @HostListener('document:keydown.escape')
  onEsc(): void {
    if (this.modalAberto() && !this.processandoModal()) {
      this.fecharModal();
    }
  }

  abrirModalCheckout(planoId: string): void {
    this.usuarioAlterouSelecao = true;
    this.planoSelecionado.set(planoId);
    this.erroCheckout.set(null);
    this.modalErro.set(null);
    this.modalInfo.set(null);
    this.modalPixQr.set(null);
    this.modalPixCopiaCola.set(null);
    this.modalPaymentId.set(null);
    this.pagamentoAprovado.set(false);
    this.metodoModal.set('PIX');
    this.parcelasModal = this.cicloSelecionado() === 'ANUAL' ? 12 : (this.cicloSelecionado() === 'SEMESTRAL' ? 6 : 1);
    this.resetarCartaoForm();
    this.pararPolling();
    this.modalAberto.set(true);
  }

  fecharModal(): void {
    if (this.processandoModal()) return;
    this.pararPolling();
    this.modalAberto.set(false);
    this.modalErro.set(null);
    this.modalInfo.set(null);
  }

  selecionarMetodoModal(metodo: 'PIX' | 'CARTAO_CREDITO'): void {
    if (this.processandoModal()) return;
    this.metodoModal.set(metodo);
    this.modalErro.set(null);
    this.modalInfo.set(null);
    if (metodo === 'CARTAO_CREDITO') {
      this.pararPolling();
    }
  }

  gerarPixNaModal(): void {
    const planoId = this.planoSelecionado();
    this.processandoModal.set(true);
    this.modalErro.set(null);
    this.modalInfo.set(null);
    const slug = this.route.snapshot.queryParamMap.get('slug') || this.tenantService.tenant()?.slug || undefined;
    const codigoCupom = this.cupomAplicaNoCard(planoId) ? (this.cupomAplicado()?.codigo || undefined) : undefined;

    this.api.forcarGerarPixRenovacao(slug, planoId, this.cicloSelecionado(), codigoCupom).subscribe({
      next: (res) => {
        this.dados.set(res);
        this.processandoModal.set(false);
        this.modalPaymentId.set(res.paymentId || null);
        this.modalPixQr.set(res.pixQrCodeBase64 || null);
        this.modalPixCopiaCola.set(res.pixCopiaCola || null);
        if (res.paymentId) {
          this.iniciarPolling(res.paymentId);
        }
      },
      error: (err) => {
        console.error('Erro ao gerar Pix Asaas:', err);
        this.processandoModal.set(false);
        this.modalErro.set(err?.error?.message || err?.error?.detail || err?.error?.error || 'Não foi possível gerar o PIX para este plano.');
      }
    });
  }

  confirmarCartaoNaModal(): void {
    this.modalErro.set(null);
    this.modalInfo.set(null);

    const partesValidade = this.validadeCartao.split('/');
    if (partesValidade.length !== 2 || partesValidade[0].length !== 2 || partesValidade[1].length !== 2) {
      this.modalErro.set('Informe a validade do cartão no formato MM/AA.');
      return;
    }

    const planoId = this.planoSelecionado();
    const slug = this.route.snapshot.queryParamMap.get('slug') || this.tenantService.tenant()?.slug || undefined;
    const codigoCupom = this.cupomAplicaNoCard(planoId) ? (this.cupomAplicado()?.codigo || undefined) : undefined;
    const parcelas = this.cicloSelecionado() === 'MENSAL' ? 1 : this.parcelasModal;

    this.processandoModal.set(true);
    this.api.gerarCheckoutCartaoAssinatura({
      slug,
      plano: planoId,
      ciclo: this.cicloSelecionado(),
      cupom: codigoCupom,
      parcelas,
      cartao: {
        nomeTitular: this.cartaoForm.nomeTitular.trim(),
        numeroCartao: this.cartaoForm.numeroCartao.replace(/\D/g, ''),
        mesValidade: partesValidade[0],
        anoValidade: '20' + partesValidade[1],
        cvv: this.cartaoForm.cvv.replace(/\D/g, ''),
        cep: this.cartaoForm.cep.replace(/\D/g, ''),
        numeroEndereco: this.cartaoForm.numeroEndereco.trim()
      }
    }).subscribe({
      next: (res) => {
        this.processandoModal.set(false);
        this.modalPaymentId.set(res.paymentId || null);
        if (res.pago) {
          this.pagamentoAprovado.set(true);
          if (res.dataVencimento) {
            this.novoVencimento.set(res.dataVencimento);
          }
          this.carregarStatus();
        } else {
          this.modalInfo.set(res.mensagem || 'Pagamento em análise. Assim que aprovado, seu plano será liberado automaticamente.');
          if (res.paymentId) {
            this.iniciarPolling(res.paymentId);
          }
        }
      },
      error: (err) => {
        console.error('Erro no pagamento com cartão Asaas:', err);
        this.processandoModal.set(false);
        this.modalErro.set(err?.error?.message || err?.error?.detail || err?.error?.error || 'Não foi possível aprovar o cartão. Verifique os dados e tente novamente.');
      }
    });
  }

  verificarPagamentoManual(): void {
    const payId = this.modalPaymentId() || this.dados()?.paymentId;
    if (!payId) {
      this.carregarStatus();
      return;
    }
    this.processandoModal.set(true);
    this.modalInfo.set(null);
    this.api.consultarStatusPagamento(payId).subscribe({
      next: (res) => {
        this.processandoModal.set(false);
        if (res.pago || res.status === 'approved') {
          this.pagamentoAprovado.set(true);
          this.pararPolling();
          if (res.tenant?.dataVencimento) {
            this.novoVencimento.set(res.tenant.dataVencimento);
          }
          this.carregarStatus();
        } else {
          this.modalInfo.set('Pagamento ainda em processamento. Assim que confirmado, seu plano será liberado automaticamente.');
        }
      },
      error: () => {
        this.processandoModal.set(false);
      }
    });
  }

  formatarNumeroCartao(valor: string): void {
    const digits = (valor || '').replace(/\D/g, '').slice(0, 16);
    this.cartaoForm.numeroCartao = digits.replace(/(\d{4})(?=\d)/g, '$1 ');
  }

  formatarValidade(valor: string): void {
    const digits = (valor || '').replace(/\D/g, '').slice(0, 4);
    this.validadeCartao = digits.length > 2 ? `${digits.slice(0, 2)}/${digits.slice(2)}` : digits;
  }

  formatarCep(valor: string): void {
    const digits = (valor || '').replace(/\D/g, '').slice(0, 8);
    this.cartaoForm.cep = digits.length > 5 ? `${digits.slice(0, 5)}-${digits.slice(5)}` : digits;
  }

  private resetarCartaoForm(): void {
    this.validadeCartao = '';
    this.cartaoForm = {
      nomeTitular: '',
      numeroCartao: '',
      mesValidade: '',
      anoValidade: '',
      cvv: '',
      cep: '',
      numeroEndereco: ''
    };
  }

  copiarPix(codigo?: string): void {
    if (!codigo) return;
    navigator.clipboard.writeText(codigo).then(() => {
      this.copiado.set(true);
      setTimeout(() => this.copiado.set(false), 3000);
    });
  }

  formatarData(dataStr?: string | null): string {
    if (!dataStr) return '—';
    try {
      const d = new Date(dataStr);
      if (isNaN(d.getTime())) return dataStr;
      return d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric' });
    } catch {
      return dataStr;
    }
  }

  private iniciarPolling(paymentId: string): void {
    this.pararPolling();
    this.intervalPolling = setInterval(() => {
      this.api.consultarStatusPagamento(paymentId).subscribe({
        next: (res) => {
          if (res.pago || res.status === 'approved') {
            this.pagamentoAprovado.set(true);
            this.pararPolling();
            if (res.tenant?.dataVencimento) {
              this.novoVencimento.set(res.tenant.dataVencimento);
            }
            setTimeout(() => this.carregarStatus(), 1500);
          }
        },
        error: (err) => console.warn('Polling status pagamento:', err)
      });
    }, 3000);
  }

  private pararPolling(): void {
    if (this.intervalPolling) {
      clearInterval(this.intervalPolling);
      this.intervalPolling = null;
    }
  }
}
