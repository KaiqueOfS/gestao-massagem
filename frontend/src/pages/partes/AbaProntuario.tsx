import { useCallback, useMemo, useState } from 'react';
import { Conteudo, EsqueletoLista, Vazio } from '../../components/Estados';
import { api } from '../../lib/api';
import { formatarDataExtenso, formatarHora } from '../../lib/format';
import type { Agendamento, Cliente, Prontuario } from '../../lib/types';
import { useRecurso } from '../../lib/useRecurso';
import { EditorProntuario } from './EditorProntuario';

/**
 * Aba Prontuario: as sessoes concluidas do cliente e o estado do registro
 * clinico de cada uma.
 *
 * Sessoes ainda agendadas nao aparecem: prontuario e registro do que
 * aconteceu, e o backend so aceita criar depois de concluir a sessao.
 */
export function AbaProntuario({ cliente }: { cliente: Cliente }) {
  const [emEdicao, setEmEdicao] = useState<Agendamento | null>(null);

  const buscarSessoes = useCallback(
    (sinal: AbortSignal) =>
      api.get<Agendamento[]>(`/api/agendamentos?clienteId=${cliente.id}&status=CONCLUIDO`, sinal),
    [cliente.id],
  );
  const sessoes = useRecurso(buscarSessoes, [cliente.id]);

  const buscarProntuarios = useCallback(
    (sinal: AbortSignal) => api.get<Prontuario[]>(`/api/clientes/${cliente.id}/prontuarios`, sinal),
    [cliente.id],
  );
  const prontuarios = useRecurso(buscarProntuarios, [cliente.id]);

  /** Indice por agendamento: evita varrer a lista para cada sessao. */
  const porAgendamento = useMemo(() => {
    const mapa = new Map<string, Prontuario>();
    for (const p of prontuarios.dados ?? []) {
      mapa.set(p.agendamentoId, p);
    }
    return mapa;
  }, [prontuarios.dados]);

  // Mais recente primeiro: e a sessao que a terapeuta acabou de atender.
  const sessoesOrdenadas = useMemo(
    () =>
      [...(sessoes.dados ?? [])].sort((a, b) =>
        b.data === a.data ? b.hora.localeCompare(a.hora) : b.data.localeCompare(a.data),
      ),
    [sessoes.dados],
  );

  const pendentes = sessoesOrdenadas.filter((s) => !porAgendamento.has(s.id)).length;

  function recarregarTudo() {
    sessoes.recarregar();
    prontuarios.recarregar();
  }

  return (
    <section className="card">
      <div className="card-header">
        <div>
          <h2 className="card-title">Registros das sessões</h2>
          <p className="text-sm muted">
            {pendentes === 0
              ? 'Todas as sessões concluídas estão registradas.'
              : `${pendentes} ${pendentes === 1 ? 'sessão aguardando registro' : 'sessões aguardando registro'}`}
          </p>
        </div>
      </div>

      <Conteudo
        carregando={sessoes.carregando || prontuarios.carregando}
        erro={sessoes.erro ?? prontuarios.erro}
        dados={sessoes.dados}
        recarregar={recarregarTudo}
        esqueleto={<EsqueletoLista linhas={3} />}
      >
        {() =>
          sessoesOrdenadas.length === 0 ? (
            <Vazio
              titulo="Nenhuma sessão concluída"
              texto="O prontuário é registrado depois do atendimento. Conclua a sessão na agenda e o registro aparece aqui."
            />
          ) : (
            <div className="list">
              {sessoesOrdenadas.map((sessao) => {
                const prontuario = porAgendamento.get(sessao.id) ?? null;
                return (
                  <button
                    key={sessao.id}
                    type="button"
                    className="list-item"
                    onClick={() => setEmEdicao(sessao)}
                  >
                    <span className="list-item-main">
                      <span className="list-item-title">{formatarDataExtenso(sessao.data)}</span>
                      <span className="list-item-meta">
                        {formatarHora(sessao.hora)} · {prontuario?.terapiaRealizada ?? sessao.tipoTerapia}
                      </span>
                    </span>
                    {prontuario ? (
                      <span className="badge badge-sage">Registrado</span>
                    ) : (
                      <span className="badge badge-warning">Registrar</span>
                    )}
                  </button>
                );
              })}
            </div>
          )
        }
      </Conteudo>

      {emEdicao && (
        <EditorProntuario
          aberto
          sessao={emEdicao}
          aoFechar={() => setEmEdicao(null)}
          aoSalvar={() => {
            setEmEdicao(null);
            recarregarTudo();
          }}
        />
      )}
    </section>
  );
}
