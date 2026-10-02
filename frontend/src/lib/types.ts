/** Contratos da API. Espelham os DTOs do backend (com.terapia.api). */

export type Sexo = 'FEMININO' | 'MASCULINO' | 'OUTRO';
export type TipoAtendimento = 'AVULSO' | 'PACOTE';
export type StatusAgendamento = 'AGENDADO' | 'CONCLUIDO' | 'CANCELADO';
export type FormaPagamento = 'PIX' | 'CARTAO' | 'DINHEIRO';
export type StatusLancamento = 'PAGO' | 'PENDENTE';
export type TipoLancamento = 'AVULSO' | 'PACOTE';
export type OrigemPlano = 'MANUAL' | 'SUGESTAO_IA_REVISADA';

export interface Sessao {
  accessToken: string;
  refreshToken: string;
  nome: string;
  email: string;
}

/**
 * Cliente na listagem. Sem os campos clinicos de proposito: a API so os
 * envia no GET de um cliente especifico.
 */
export interface ClienteResumo {
  id: string;
  nome: string;
  telefone: string | null;
  tipoAtendimento: TipoAtendimento;
  ativo: boolean;
  createdAt: string;
}

export interface Cliente {
  id: string;
  nome: string;
  dataNascimento: string | null;
  telefone: string | null;
  email: string | null;
  sexo: Sexo | null;
  profissao: string | null;
  queixaPrincipal: string | null;
  condicoesSaude: string | null;
  medicamentos: string | null;
  observacoes: string | null;
  tipoAtendimento: TipoAtendimento;
  ativo: boolean;
  createdAt: string;
  /** Versao do registro. Precisa voltar no PUT para o servidor detectar edicao concorrente. */
  versao: number;
}

export interface Agendamento {
  id: string;
  clienteId: string;
  nomeCliente: string;
  data: string;
  hora: string;
  duracao: number;
  tipoTerapia: string;
  status: StatusAgendamento;
  concluidoEm: string | null;
  canceladoEm: string | null;
  createdAt: string;
}

export interface Prontuario {
  id: string;
  agendamentoId: string;
  clienteId: string;
  nomeCliente: string;
  dataSessao: string;
  horaSessao: string;
  tipoTerapia: string;
  queixaPaciente: string | null;
  terapiaRealizada: string | null;
  tecnicasUtilizadas: string | null;
  musculosTrabalhados: string | null;
  materiaisUtilizados: string | null;
  feedbackPre: string | null;
  feedbackPos: string | null;
  relatoTerapeuta: string | null;
  observacoesProximaSessao: string | null;
  duracao: number | null;
  createdAt: string;
}

export interface Plano {
  id: string;
  clienteId: string;
  nomeCliente: string;
  queixaPrincipal: string;
  nivelDor: number;
  frequenciaRecomendada: string | null;
  terapiaIndicada: string | null;
  metas: string | null;
  planoTexto: string | null;
  origem: OrigemPlano;
  createdAt: string;
}

export interface Pacote {
  id: string;
  clienteId: string;
  nomeCliente: string;
  totalSessoes: number;
  sessoesRealizadas: number;
  sessoesRestantes: number;
  valorTotal: number;
  descricao: string | null;
  ativo: boolean;
  createdAt: string;
}

export interface Lancamento {
  id: string;
  agendamentoId: string;
  clienteId: string;
  nomeCliente: string;
  tipoTerapia: string;
  pacoteId: string | null;
  posicaoNoPacote: string | null;
  valor: number;
  formaPagamento: FormaPagamento;
  status: StatusLancamento;
  tipo: TipoLancamento;
  data: string;
  /** Quando foi marcado como pago (informativo); nulo se pendente ou pago antes deste registro existir. */
  pagoEm: string | null;
}

export interface ResumoFinanceiro {
  mes: string;
  recebido: number;
  sessoesPagas: number;
  aReceber: number;
  sessoesPendentes: number;
  pacotesAtivos: number;
  sessoesRealizadas: number;
  pacotesEmAndamento: Pacote[];
}

export interface Dashboard {
  hoje: string;
  sessoesDeHoje: Agendamento[];
  proximosAtendimentos: Agendamento[];
  clientesAtivos: number;
  sessoesConcluidasNaSemana: number;
  sessoesAgendadasNaSemana: number;
  prontuariosPendentes: number;
  /** As mais antigas das sessoes concluidas sem prontuario (ate 5). */
  sessoesSemProntuario: Agendamento[];
}

export interface StatusIa {
  disponivel: boolean;
  motivo: string | null;
}

export interface TerapiaSugerida {
  modalidade: string | null;
  objetivo: string | null;
  tecnicas: string[];
  regioes: string[];
  duracaoSugerida: string | null;
  justificativa: string | null;
  pontosDeAtencao: string[];
  alternativas: string[];
}

/**
 * Sugestao de plano, estruturada em tres areas para que a terapeuta possa
 * aproveitar uma parte e descartar outra.
 */
export interface SugestaoPlano {
  frequencia: string | null;
  terapia: TerapiaSugerida;
  metas: string[];
  modelo: string;
  geradoEm: string;
  aviso: string;
}

export interface SugestaoIa {
  sugestao: string;
  modelo: string;
  geradoEm: string;
  aviso: string;
}

export interface ResultadoExclusao {
  resultado: 'EXCLUIDO' | 'INATIVADO';
  mensagem: string;
}
