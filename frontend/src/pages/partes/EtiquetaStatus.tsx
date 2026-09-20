import type { StatusAgendamento, StatusLancamento, TipoLancamento } from '../../lib/types';

/**
 * Etiquetas de estado.
 *
 * Centralizadas para que "Concluído" tenha o mesmo rótulo e a mesma cor na
 * agenda, no dashboard, no histórico e no faturamento. Cor sozinha nunca
 * carrega o significado: o texto sempre diz o estado.
 *
 * Cada cor tem um papel so: sage = feito (concluido, pago, ativo); alerta =
 * pede acao (pendente); azul = ainda vai acontecer; vermelho = cancelado;
 * neutro = classificacao sem estado (avulso, pacote, inativo).
 */

const AGENDAMENTO: Record<StatusAgendamento, { rotulo: string; classe: string }> = {
  AGENDADO: { rotulo: 'Agendado', classe: 'badge-info' },
  CONCLUIDO: { rotulo: 'Concluído', classe: 'badge-sage' },
  CANCELADO: { rotulo: 'Cancelado', classe: 'badge-danger' },
};

export function EtiquetaStatus({ status }: { status: StatusAgendamento }) {
  const { rotulo, classe } = AGENDAMENTO[status];
  return <span className={`badge ${classe}`}>{rotulo}</span>;
}

const LANCAMENTO: Record<StatusLancamento, { rotulo: string; classe: string }> = {
  PAGO: { rotulo: 'Pago', classe: 'badge-sage' },
  PENDENTE: { rotulo: 'A receber', classe: 'badge-warning' },
};

export function EtiquetaPagamento({ status }: { status: StatusLancamento }) {
  const { rotulo, classe } = LANCAMENTO[status];
  return <span className={`badge ${classe}`}>{rotulo}</span>;
}

export function EtiquetaTipo({ tipo }: { tipo: TipoLancamento }) {
  return <span className="badge badge-neutral">{tipo === 'PACOTE' ? 'Pacote' : 'Avulso'}</span>;
}

export function EtiquetaSituacao({ ativo }: { ativo: boolean }) {
  return (
    <span className={`badge ${ativo ? 'badge-sage' : 'badge-neutral'}`}>{ativo ? 'Ativo' : 'Inativo'}</span>
  );
}
