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
  const [emEdicao, setEmEdicao] = useState<{ sessao: Agendamento; prontuario: Prontuario | null } | null>(
    null,
  );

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

  function recarregarTudo() {
    sessoes.recarregar();
    prontuarios.recarregar();
  }

  return (
    <section className="card">
      <div className="card-header">
        <div>
          <h2 className="card-title">Sessoes concluidas</h2>
          <p className="text-sm muted">Registre a ficha clinica de cada atendimento.</p>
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
              titulo="Nenhuma sessao concluida"
              texto="O prontuario e registrado depois que a sessao acontece. Conclua uma sessao na agenda para registrar a ficha clinica."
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
                    onClick={() => setEmEdicao({ sessao, prontuario })}
                  >
                    <span className="list-item-main">
                      <span className="list-item-title">{formatarDataExtenso(sessao.data)}</span>
                      <span className="list-item-meta">
                        {formatarHora(sessao.hora)} · {sessao.tipoTerapia}
                        {prontuario?.tecnicasUtilizadas ? ` · ${prontuario.tecnicasUtilizadas}` : ''}
                      </span>
                    </span>
                    <span className={`badge ${prontuario ? 'badge-sage' : 'badge-warning'}`}>
                      {prontuario ? 'Registrado' : 'Pendente'}
                    </span>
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
          sessao={emEdicao.sessao}
          prontuario={emEdicao.prontuario}
          cliente={cliente}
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
