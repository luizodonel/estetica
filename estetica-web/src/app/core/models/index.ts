export type Role = 'ROLE_CLIENTE' | 'ROLE_PROFISSIONAL' | 'ROLE_ADMIN';

export type StatusAgendamento = 'PENDENTE' | 'CONFIRMADO' | 'CONCLUIDO' | 'CANCELADO' | 'NO_SHOW';

export type SetorAtuacao =
  | 'CLINICA_ESTETICA'
  | 'SALAO_BELEZA'
  | 'BARBEARIA'
  | 'RESTAURANTE'
  | 'DENTISTA'
  | 'MEDICA'
  | 'TATUAGEM'
  | 'PSICOLOGIA'
  | 'NUTRICAO'
  | 'PILATES_PERSONAL'
  | 'SPA_MASSOTERAPIA'
  | 'ESTETICA_AUTOMOTIVA'
  | 'ESTUDIO_FOTOGRAFICO';

export interface Usuario {
  id: number;
  nome: string;
  email?: string;
  telefoneWhatsApp: string;
  role: Role;
  ativo?: boolean;
  primeiroAcesso?: boolean;
  tenantSlug?: string;
  nomeEmpresa?: string;
  logoUrl?: string;
  setor?: SetorAtuacao;
}

export interface ClienteResumo {
  id: number;
  nome: string;
  email?: string;
  telefoneWhatsApp: string;
  ativo?: boolean;
  totalAgendamentos: number;
  totalConcluidos: number;
  totalCancelados: number;
  ultimoAgendamento?: string;
  totalConsumido: number;
}

export interface ClienteHistoricoDetalhe extends ClienteResumo {
  ticketMedio: number;
  agendamentos: Agendamento[];
}

export interface AuthResponse {
  token: string;
  id: number;
  nome: string;
  email?: string;
  telefoneWhatsApp: string;
  role: Role;
  primeiroAcesso?: boolean;
  tenantSlug?: string;
  nomeEmpresa?: string;
  logoUrl?: string;
  setor?: SetorAtuacao;
}

export interface PrimeiroAcessoRequest {
  telefoneWhatsApp: string;
  novaSenha: string;
}

export interface VerificarPrimeiroAcessoResponse {
  existe: boolean;
  nome: string;
  primeiroAcesso: boolean;
}

export interface Categoria {
  id: number;
  nome: string;
  descricao?: string;
  icone?: string;
  imagemUrl?: string;
  ativo: boolean;
  ordemExibicao: number;
  duracaoMinutosPadrao?: number;
  precoPadrao?: number;
}

export interface Procedimento {
  id: number;
  categoriaId: number;
  categoriaNome: string;
  titulo: string;
  descricao?: string;
  duracaoMinutos: number;
  preco: number;
  imagemUrl?: string;
  ativo: boolean;
}

export interface Profissional {
  id: number;
  usuarioId?: number;
  nome: string;
  login?: string;
  email?: string;
  telefoneWhatsApp?: string;
  especialidade?: string;
  bio?: string;
  fotoUrl?: string;
  corIdentificacao?: string;
  ativo: boolean;
  procedimentosIds: number[];
}

export interface SlotDisponivel {
  horarioInicio: string; // "14:00:00" ou "14:00"
  horarioFim: string;    // "15:00:00"
  profissionalId: number;
  profissionalNome: string;
  profissionalFotoUrl?: string;
  profissionalCor?: string;
}

export interface DisponibilidadeResponse {
  data: string; // "YYYY-MM-DD"
  procedimentoId: number;
  procedimentoTitulo: string;
  duracaoMinutos: number;
  slots: SlotDisponivel[];
}

export interface Agendamento {
  id: number;
  clienteId: number;
  clienteNome: string;
  clienteEmail: string;
  clienteWhatsApp: string;
  profissionalId: number;
  profissionalNome: string;
  profissionalFotoUrl?: string;
  profissionalCor?: string;
  procedimentoId: number;
  procedimentoTitulo: string;
  procedimentoDuracao: number;
  valorCobrado: number;
  dataHoraInicio: string;
  dataHoraFim: string;
  status: StatusAgendamento;
  observacoesCliente?: string;
  notasInternas?: string;
  tokenConfirmacao?: string;
  dataCriacao: string;
}

export interface HistoricoAtendimento {
  id: number;
  clienteId: number;
  clienteNome: string;
  profissionalId?: number;
  profissionalNome?: string;
  agendamentoId?: number;
  dataAtendimento: string;
  notasAnamnese?: string;
  orientacoesPosProcedimento?: string;
  reacoesAdversas?: string;
}

export interface DashboardResumo {
  agendamentosHoje: number;
  agendamentosConfirmadosHoje: number;
  agendamentosPendentesHoje: number;
  totalClientesAtivos: number;
  faturamentoEstimadoHoje: number;
  proximosAtendimentos: Agendamento[];
  faturamentoPorEspecialista?: FaturamentoEspecialista[];
  isAdmin?: boolean;
}

export interface FaturamentoEspecialista {
  profissionalId: number;
  profissionalNome: string;
  fotoUrl?: string;
  especialidade: string;
  corIdentificacao?: string;
  totalAtendimentos: number;
  totalFaturado: number;
}

export interface HorarioTrabalho {
  id?: number;
  profissionalId?: number;
  diaSemana: 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';
  horaInicio: string;
  horaFim: string;
  inicioIntervalo?: string;
  fimIntervalo?: string;
  ativo: boolean;
}

export interface BloqueioAgenda {
  id: number;
  profissionalId: number;
  dataInicio: string;
  dataFim: string;
  motivo: string;
}

export interface TenantPublicDTO {
  id: number;
  nomeEmpresa: string;
  setor?: SetorAtuacao;
  slug: string;
  linkPersonalizado: string;
  logoUrl?: string;
  corPrimaria: string;
  corSecundaria: string;
  telefoneWhatsApp?: string;
  horarioFuncionamento?: string;
  bannerTag?: string;
  bannerTitulo?: string;
  bannerSubtitulo?: string;
  bannerBotaoTexto?: string;
  statusPagamento?: string;
  ativo?: boolean;
  dataVencimento?: string;
  diasRestantes?: number;
}

export interface AtualizarBannerRequest {
  bannerTag: string;
  bannerTitulo: string;
  bannerSubtitulo: string;
  bannerBotaoTexto: string;
}

export interface AtualizarIdentidadeVisualRequest {
  nomeEmpresa?: string;
  setor?: SetorAtuacao;
  logoUrl?: string;
  corPrimaria?: string;
  corSecundaria?: string;
  telefoneWhatsApp?: string;
  horarioFuncionamento?: string;
}

export interface CadastroLojistaRequest {
  nomeEmpresa: string;
  setor?: SetorAtuacao;
  slug: string;
  logoUrl?: string;
  corPrimaria: string;
  corSecundaria: string;
  nomeResponsavel: string;
  usuarioLogin?: string;
  email: string;
  telefoneWhatsApp: string;
  cpfCnpj?: string;
  deviceFingerprint?: string;
  senha: string;
  aceiteTermos: boolean;
}

export interface CadastroLojistaResponse {
  paymentId?: string;
  pixCopiaCola?: string;
  pixQrCodeBase64?: string;
  valor?: number;
  statusPagamento?: string;
  linkPersonalizado: string;
  tenant: TenantPublicDTO;
  usuario: Usuario;
  token?: string;
}

export interface StatusPagamentoResponse {
  status: string;
  pago: boolean;
  token?: string;
  linkPersonalizado?: string;
  slug?: string;
  tenant?: TenantPublicDTO;
  usuario?: Usuario;
}

export interface BeneficioAtivo {
  origem: 'CUPOM' | 'PROMOCAO' | string;
  codigo?: string | null;
  descricao?: string | null;
  planoCodigo: string;
  ciclo: string;
  valorOriginal?: number | null;
  valorPromocional?: number | null;
  mesesTotais: number;
  mesesRestantes: number;
  ativadoEm?: string | null;
}

export interface ValidarCupomResponse {
  valido: boolean;
  mensagem: string;
  codigo?: string | null;
  descricao?: string | null;
  tipoDesconto?: 'PERCENTUAL' | 'VALOR_FIXO' | string | null;
  valorDesconto?: number;
  duracaoMeses?: number;
  planoAplicavel?: string | null;
  cicloAplicavel?: string | null;
  valorOriginal?: number;
  valorDescontoAplicado?: number;
  valorFinal?: number;
  limiteUsos?: number | null;
  usosAtuais?: number | null;
  usosRestantes?: number | null;
}

export interface AssinaturaStatusResponse {
  nomeEmpresa: string;
  status: 'ATIVA' | 'TRIAL' | 'VENCENDO' | 'VENCIDA' | 'CANCELADA' | 'ESTORNADO' | 'PENDENTE';
  dataVencimento?: string;
  dataPagamento?: string;
  diasRestantes?: number;
  podeRenovar: boolean;
  vencida: boolean;
  valorMensalidade: number;
  paymentId?: string;
  pixCopiaCola?: string;
  pixQrCodeBase64?: string;
  beneficioAtivo?: BeneficioAtivo | null;
  planoAtual?: string | null;
  recorrenciaAtiva?: boolean;
  cancelamentoSolicitadoEm?: string | null;
}

export interface CancelarAssinaturaResponse {
  cancelada: boolean;
  status: string;
  acessoAte?: string | null;
  mensagem: string;
}

export interface CartaoCreditoRequest {
  nomeTitular: string;
  numeroCartao: string;
  mesValidade: string;
  anoValidade: string;
  cvv: string;
  cep: string;
  numeroEndereco: string;
  cpfCnpjTitular?: string;
}

export interface CheckoutCartaoRequest {
  slug?: string;
  plano: string;
  ciclo: string;
  cupom?: string;
  parcelas: number;
  cartao: CartaoCreditoRequest;
}

export interface CheckoutCartaoResponse {
  paymentId: string;
  subscriptionId?: string | null;
  status: string;
  pago: boolean;
  valor: number;
  parcelas: number;
  valorParcela: number;
  dataVencimento?: string | null;
  mensagem: string;
}

export interface RelatorioEspecialistaItem {
  agendamentoId: number;
  dataHoraInicio: string;
  dataHoraFim: string;
  clienteNome: string;
  clienteWhatsApp: string;
  procedimentoTitulo: string;
  categoriaNome: string;
  duracaoMinutos: number;
  valorCobrado: number;
  status: string;
  notasInternas?: string;
}

export interface RelatorioEspecialista {
  profissionalId: number;
  profissionalNome: string;
  especialidade: string;
  fotoUrl?: string;
  corIdentificacao?: string;
  totalAtendimentos: number;
  totalFaturado: number;
  ticketMedio: number;
  atendimentos: RelatorioEspecialistaItem[];
}

export interface RelatorioGeralResponse {
  nomeEmpresa: string;
  logoUrl?: string;
  dataInicio: string;
  dataFim: string;
  totalAtendimentosGeral: number;
  totalFaturadoGeral: number;
  ticketMedioGeral: number;
  especialistas: RelatorioEspecialista[];
}

export interface PlanoAssinatura {
  codigo: 'STARTER' | 'PRO' | 'VIP' | string;
  nome: string;
  subtitulo: string;
  destaque: boolean;
  etiquetaDestaque?: string | null;
  beneficiosBaseTexto?: string | null;
  ctaTexto?: string | null;
  funcionalidades: string[];
  ordemExibicao?: number;
  precoMensalOriginal: number;
  precoMensalFinal: number;
  descontoMensalValor: number;
  descontoMensalPercentual: number;
  precoSemestralOriginal: number;
  precoSemestralFinal: number;
  precoSemestralMensalEq: number;
  poupancaSemestral: number;
  descontoSemestralValor: number;
  descontoSemestralPercentual: number;
  precoAnualOriginal: number;
  precoAnualFinal: number;
  precoAnualMensalEq: number;
  poupancaAnual: number;
  descontoAnualValor: number;
  descontoAnualPercentual: number;
  promocional: boolean;
  tipoPromocao?: 'PRIMEIRO_MES' | 'RECORRENTE_12_MESES' | 'SOMENTE_ANUAL' | string;
  descricaoDuracaoPromocao?: string | null;
  percentualDesconto: number;
  mensagemPromocao?: string | null;
  promocaoLimiteUsos?: number | null;
  promocaoUsosAtuais?: number;
  promocaoVagasRestantes?: number | null;
}

export interface SuporteMensagem {
  id: number;
  chamadoId: number;
  remetente: 'CLIENTE' | 'SUPORTE' | string;
  autorNome?: string | null;
  mensagem: string;
  criadoEm: string;
}

export interface SuporteChamado {
  id: number;
  protocolo: string;
  clienteCadastrado?: boolean;
  nome: string;
  whatsapp: string;
  email?: string | null;
  nomeEmpresa?: string | null;
  assunto: string;
  categoria: string;
  status: 'ABERTO' | 'RESPONDIDO' | 'ENCERRADO' | string;
  origem: string;
  criadoEm: string;
  atualizadoEm: string;
  respondidoEm?: string | null;
  mensagens: SuporteMensagem[];
}

export interface CriarChamadoSuporteRequest {
  nome: string;
  whatsapp: string;
  email?: string;
  nomeEmpresa?: string;
  assunto: string;
  categoria: string;
  mensagem: string;
  origem?: string;
}


