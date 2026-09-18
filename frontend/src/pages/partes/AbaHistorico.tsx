import { useCallback, useMemo } from 'react';
import { Conteudo, EsqueletoLista, Vazio } from '../../components/Estados';
import { api } from '../../lib/api';
import { formatarDuracao, formatarHora, partesData } from '../../lib/format';
import type { Agendamento, Cliente, Prontuario } from '../../lib/types';
import { useRecurso } from '../../lib/useRecurso';
import { EtiquetaStatus } from './EtiquetaStatus';

/**
 * Aba Historico: linha do tempo de todos os atendimentos do cliente,
 * incluindo cancelados, da sessao mais recente para a mais antiga.
 *
 * Quando a sessao tem prontuario, o resumo clinico aparece junto — e o que
 * a terapeuta procura ao revisar a evolucao antes de um atendimento.
 */
export function AbaHistorico({ cliente }: { cliente: Cliente }) {
  const buscarSessoes = useCallback(
    (sinal: AbortSignal) => api.get<Agendamento[]>(`/api/agendamentos?clienteId=${cliente.id}`, sinal),
    [cliente.id],
  );
  const sessoes = useRecurso(buscarSessoes, [cliente.id]);

  const buscarProntuarios = useCallback(
    (sinal: AbortSignal) => api.get<Prontuario[]>(`/api/clientes/${cliente.id}/prontuarios`, sinal),
    [cliente.id],
  );
  const prontuarios = useRecurso(buscarProntuarios, [cliente.id]);

  const porAgendamento = useMemo(() => {
    const mapa = new Map<string, Prontuario>();
    for (const p of prontuarios.dados ?? []) {
      mapa.set(p.agendamentoId, p);
    }
    return mapa;
  }, [prontuarios.dados]);

  const ordenadas = useMemo(
    () =>
      [...(sessoes.dados ?? [])].sort((a, b) =>
        b.data === a.data ? b.hora.localeCompare(a.hora) : b.data.localeCompare(a.data),
      ),
    [sessoes.dados],
  );

  const concluidas = ordenadas.filter((s) => s.status === 'CONCLUIDO').length;

  return (
    <section className="card">
      <div className="card-header">
        <div>
          <h2 className="card-title">Historico de sessoes</h2>
          <p className="text-sm muted">
            {concluidas} {concluidas === 1 ? 'sessao realizada' : 'sessoes realizadas'}
          </p>
        </div>
      </div>

      <Conteudo
        carregando={sessoes.carregando || prontuarios.carregando}
        erro={sessoes.erro ?? prontuarios.erro}
        dados={sessoes.dados}
        recarregar={() => {
          sessoes.recarregar();
          prontuarios.recarregar();
        }}
        esqueleto={<EsqueletoLista linhas={4} />}
      >
        {() =>
          ordenadas.length === 0 ? (
            <Vazio
              titulo="Nenhum atendimento ainda"
              texto="As sessoes marcadas na agenda aparecem aqui, com o registro clinico de cada uma."
            />
          ) : (
            <div className="list">
              {ordenadas.map((sessao) => {
                const prontuario = porAgendamento.get(sessao.id);
                const { dia, mes } = partesData(sessao.data);
                const etiquetas = [
                  prontuario?.musculosTrabalhados,
                  prontuario?.materiaisUtilizados,
                ]
                  .filter((valor): valor is string => Boolean(valor))
                  .flatMap((valor) => valor.split('·').map((parte) => parte.trim()))
                  .filter(Boolean)
                  .slice(0, 4);

                return (
                  <article
                    key={sessao.id}
                    className={`history-item${sessao.status === 'CANCELADO' ? ' session-cancelada' : ''}`}
                  >
                    <div className="history-date" aria-hidden="true">
                      <span className="history-day">{dia}</span>
                      <span className="history-month">{mes}</span>
                    </div>
                    <div className="history-main">
                      <div className="row-between" style={{ gap: 'var(--space-3)' }}>
                        <p style={{ fontWeight: 500 }}>
                          {prontuario?.terapiaRealizada ?? sessao.tipoTerapia}
                        </p>
                        <EtiquetaStatus status={sessao.status} />
                      </div>
                      <p className="text-sm muted">
                        {formatarHora(sessao.hora)} · {formatarDuracao(prontuario?.duracao ?? sessao.duracao)}
                      </p>
                      {prontuario?.queixaPaciente && (
                        <p className="text-sm muted" style={{ marginTop: 'var(--space-2)', lineHeight: 1.6 }}>
                          {prontuario.queixaPaciente}
                        </p>
                      )}
                      {prontuario?.feedbackPos && (
                        <p className="text-sm" style={{ marginTop: 'var(--space-2)', lineHeight: 1.6 }}>
                          {prontuario.feedbackPos}
                        </p>
                      )}
                      {etiquetas.length > 0 && (
                        <div className="tag-row">
                          {etiquetas.map((etiqueta, i) => (
                            <span key={`${etiqueta}-${i}`} className="badge badge-neutral">
                              {etiqueta}
                            </span>
                          ))}
                        </div>
                      )}
                      {sessao.status === 'CONCLUIDO' && !prontuario && (
                        <p className="text-sm muted" style={{ marginTop: 'var(--space-2)' }}>
                          Sem prontuario registrado.
                        </p>
                      )}
                    </div>
                  </article>
                );
              })}
            </div>
          )
        }
      </Conteudo>
    </section>
  );
}
