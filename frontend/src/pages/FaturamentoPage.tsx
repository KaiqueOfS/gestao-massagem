import { useCallback, useState } from 'react';
import { Conteudo, EsqueletoLista, Vazio } from '../components/Estados';
import { ConfirmarAcao } from '../components/Modal';
import { useAvisos } from '../components/Toast';
import { ApiError, api } from '../lib/api';
import { formatarData, formatarMoeda, nomeDoMes, paraMesIso } from '../lib/format';
import type { Lancamento, Pacote, ResumoFinanceiro } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { FormularioLancamento } from './partes/FormularioLancamento';
import { FormularioPacote } from './partes/FormularioPacote';
import { EtiquetaPagamento, EtiquetaTipo } from './partes/EtiquetaStatus';

/**
 * Faturamento do mes.
 *
 * Os quatro numeros do topo vem prontos do backend: o frontend nunca soma
 * dinheiro. Assim o total exibido e sempre o total do banco, mesmo que a
 * lista abaixo esteja filtrada ou paginada.
 */
export function FaturamentoPage() {
  const avisos = useAvisos();

  const [mesVisivel, setMesVisivel] = useState(() => {
    const hoje = new Date();
    return new Date(hoje.getFullYear(), hoje.getMonth(), 1);
  });
  const [lancamentoAberto, setLancamentoAberto] = useState(false);
  const [pacoteAberto, setPacoteAberto] = useState(false);
  const [paraExcluir, setParaExcluir] = useState<Lancamento | null>(null);
  const [processando, setProcessando] = useState(false);

  const mes = paraMesIso(mesVisivel);

  const buscarResumo = useCallback(
    (sinal: AbortSignal) => api.get<ResumoFinanceiro>(`/api/faturamento/resumo?mes=${mes}`, sinal),
    [mes],
  );
  const resumo = useRecurso(buscarResumo, [mes]);

  const buscarLancamentos = useCallback(
    (sinal: AbortSignal) => api.get<Lancamento[]>(`/api/lancamentos?mes=${mes}`, sinal),
    [mes],
  );
  const lancamentos = useRecurso(buscarLancamentos, [mes]);

  function recarregarTudo() {
    resumo.recarregar();
    lancamentos.recarregar();
  }

  function mudarMes(delta: number) {
    setMesVisivel((atual) => new Date(atual.getFullYear(), atual.getMonth() + delta, 1));
  }

  async function alternarPagamento(lancamento: Lancamento) {
    const novo = lancamento.status === 'PAGO' ? 'PENDENTE' : 'PAGO';
    try {
      await api.patch(`/api/lancamentos/${lancamento.id}/status`, { status: novo });
      avisos.sucesso(novo === 'PAGO' ? 'Lancamento marcado como pago.' : 'Lancamento voltou a pendente.');
      recarregarTudo();
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Nao foi possivel alterar o pagamento.');
    }
  }

  async function confirmarExclusao() {
    if (!paraExcluir) return;
    setProcessando(true);
    try {
      await api.delete(`/api/lancamentos/${paraExcluir.id}`);
      avisos.sucesso(
        paraExcluir.tipo === 'PACOTE'
          ? 'Lancamento excluido. A sessao voltou para o pacote.'
          : 'Lancamento excluido.',
      );
      setParaExcluir(null);
      recarregarTudo();
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Nao foi possivel excluir o lancamento.');
    } finally {
      setProcessando(false);
    }
  }

  return (
    <div className="page">
      <header className="page-header">
        <div>
          <p className="eyebrow">Faturamento</p>
          <h1 className="page-title" style={{ marginTop: 'var(--space-2)' }}>
            <strong style={{ textTransform: 'capitalize' }}>{nomeDoMes(mesVisivel.getMonth())}</strong>{' '}
            {mesVisivel.getFullYear()}
          </h1>
        </div>
        <div className="row" style={{ gap: 'var(--space-2)' }}>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => mudarMes(-1)}>
            ← Mes anterior
          </button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => mudarMes(1)}>
            Proximo mes →
          </button>
        </div>
      </header>

      <Conteudo
        carregando={resumo.carregando}
        erro={resumo.erro}
        dados={resumo.dados}
        recarregar={resumo.recarregar}
        esqueleto={<EsqueletoLista linhas={2} />}
      >
        {(r) => (
          <section className="grid-stats" aria-label="Resumo do mes">
            <div className="stat stat-highlight">
              <span className="eyebrow">Recebido no mes</span>
              <span className="stat-value">{formatarMoeda(r.recebido)}</span>
              <span className="stat-sub">
                {r.sessoesPagas} {r.sessoesPagas === 1 ? 'sessao paga' : 'sessoes pagas'}
              </span>
            </div>
            <div className="stat">
              <span className="eyebrow">A receber</span>
              <span className="stat-value">{formatarMoeda(r.aReceber)}</span>
              <span className="stat-sub">
                {r.sessoesPendentes} {r.sessoesPendentes === 1 ? 'pendente' : 'pendentes'}
              </span>
            </div>
            <div className="stat">
              <span className="eyebrow">Pacotes ativos</span>
              <span className="stat-value">{r.pacotesAtivos}</span>
              <span className="stat-sub">
                {r.pacotesEmAndamento
                  .slice(0, 3)
                  .map((p) => p.nomeCliente.split(' ')[0])
                  .join(' · ') || 'Nenhum em andamento'}
              </span>
            </div>
            <div className="stat">
              <span className="eyebrow">Sessoes realizadas</span>
              <span className="stat-value">{r.sessoesRealizadas}</span>
              <span className="stat-sub">Concluidas no mes</span>
            </div>
          </section>
        )}
      </Conteudo>

      <section className="card">
        <div className="card-header">
          <h2 className="card-title">Lancamentos</h2>
          <div className="row" style={{ gap: 'var(--space-2)' }}>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setPacoteAberto(true)}>
              Novo pacote
            </button>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => setLancamentoAberto(true)}
            >
              Novo lancamento
            </button>
          </div>
        </div>

        <Conteudo
          carregando={lancamentos.carregando}
          erro={lancamentos.erro}
          dados={lancamentos.dados}
          recarregar={lancamentos.recarregar}
          esqueleto={<EsqueletoLista linhas={4} />}
        >
          {(lista) =>
            lista.length === 0 ? (
              <Vazio
                titulo="Nenhum lancamento neste mes"
                texto="Registre a cobranca de uma sessao concluida para acompanhar o que entrou e o que falta receber."
                acao={
                  <button
                    type="button"
                    className="btn btn-primary btn-sm"
                    onClick={() => setLancamentoAberto(true)}
                  >
                    Registrar lancamento
                  </button>
                }
              />
            ) : (
              <div className="table-wrap">
                <table className="table">
                  <caption className="sr-only">
                    Lancamentos de {nomeDoMes(mesVisivel.getMonth())} de {mesVisivel.getFullYear()}
                  </caption>
                  <thead>
                    <tr>
                      <th scope="col">Paciente</th>
                      <th scope="col">Data</th>
                      <th scope="col">Tipo</th>
                      <th scope="col" className="num">
                        Valor
                      </th>
                      <th scope="col">Forma</th>
                      <th scope="col">Status</th>
                      <th scope="col">
                        <span className="sr-only">Acoes</span>
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    {lista.map((lancamento) => (
                      <tr key={lancamento.id}>
                        <td>
                          <div style={{ fontWeight: 500 }}>{lancamento.nomeCliente}</div>
                          <div className="text-sm muted">
                            {lancamento.tipoTerapia}
                            {lancamento.posicaoNoPacote
                              ? ` · Sessao ${lancamento.posicaoNoPacote}`
                              : ' · Sessao avulsa'}
                          </div>
                        </td>
                        <td style={{ whiteSpace: 'nowrap' }}>{formatarData(lancamento.data)}</td>
                        <td>
                          <EtiquetaTipo tipo={lancamento.tipo} />
                        </td>
                        <td className="num" style={{ fontWeight: 500 }}>
                          {formatarMoeda(lancamento.valor)}
                        </td>
                        <td>{rotuloForma(lancamento.formaPagamento)}</td>
                        <td>
                          <EtiquetaPagamento status={lancamento.status} />
                        </td>
                        <td>
                          <div className="row" style={{ gap: 'var(--space-1)', flexWrap: 'nowrap' }}>
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm"
                              onClick={() => void alternarPagamento(lancamento)}
                            >
                              {lancamento.status === 'PAGO' ? 'Marcar pendente' : 'Marcar pago'}
                            </button>
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm"
                              onClick={() => setParaExcluir(lancamento)}
                              aria-label={`Excluir lancamento de ${lancamento.nomeCliente}`}
                            >
                              Excluir
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )
          }
        </Conteudo>
      </section>

      {(resumo.dados?.pacotesEmAndamento.length ?? 0) > 0 && (
        <section className="card">
          <div className="card-header">
            <h2 className="card-title">Pacotes em andamento</h2>
          </div>
          <div className="list">
            {resumo.dados!.pacotesEmAndamento.map((pacote) => (
              <LinhaPacote key={pacote.id} pacote={pacote} />
            ))}
          </div>
        </section>
      )}

      <FormularioLancamento
        aberto={lancamentoAberto}
        aoFechar={() => setLancamentoAberto(false)}
        aoSalvar={() => {
          setLancamentoAberto(false);
          recarregarTudo();
        }}
      />

      <FormularioPacote
        aberto={pacoteAberto}
        aoFechar={() => setPacoteAberto(false)}
        aoSalvar={() => {
          setPacoteAberto(false);
          recarregarTudo();
        }}
      />

      <ConfirmarAcao
        aberto={paraExcluir !== null}
        titulo="Excluir lancamento"
        mensagem={
          paraExcluir?.tipo === 'PACOTE'
            ? `Excluir a cobranca de ${paraExcluir.nomeCliente}? A sessao usada volta para o saldo do pacote.`
            : `Excluir a cobranca de ${paraExcluir?.nomeCliente ?? ''}? Esta acao nao pode ser desfeita.`
        }
        rotuloConfirmar="Excluir"
        processando={processando}
        aoConfirmar={() => void confirmarExclusao()}
        aoCancelar={() => setParaExcluir(null)}
      />
    </div>
  );
}

function LinhaPacote({ pacote }: { pacote: Pacote }) {
  const percentual = Math.round((pacote.sessoesRealizadas / pacote.totalSessoes) * 100);
  return (
    <div className="list-item" style={{ cursor: 'default', alignItems: 'flex-start' }}>
      <div className="list-item-main">
        <div className="row-between">
          <span className="list-item-title">{pacote.nomeCliente}</span>
          <span className="text-sm muted" style={{ whiteSpace: 'nowrap' }}>
            {pacote.sessoesRealizadas} / {pacote.totalSessoes} sessoes
          </span>
        </div>
        <span className="list-item-meta">
          {pacote.descricao ?? 'Pacote'} · {formatarMoeda(pacote.valorTotal)}
        </span>
        <div
          className="progress"
          style={{ marginTop: 'var(--space-3)' }}
          role="progressbar"
          aria-valuenow={pacote.sessoesRealizadas}
          aria-valuemin={0}
          aria-valuemax={pacote.totalSessoes}
          aria-label={`Pacote de ${pacote.nomeCliente}`}
        >
          <div className="progress-fill" style={{ width: `${percentual}%` }} />
        </div>
      </div>
    </div>
  );
}

function rotuloForma(forma: Lancamento['formaPagamento']): string {
  return { PIX: 'Pix', CARTAO: 'Cartao', DINHEIRO: 'Dinheiro' }[forma];
}
