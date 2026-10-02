import { useCallback, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Conteudo, EsqueletoLista, Vazio } from '../components/Estados';
import { MenuAcoes } from '../components/MenuAcoes';
import { ConfirmarAcao } from '../components/Modal';
import { NavegadorDeMes } from '../components/NavegadorDeMes';
import { useAvisos } from '../components/Toast';
import { ApiError, api } from '../lib/api';
import { formatarData, formatarMoeda, nomeDoMes, paraIso, paraMesIso } from '../lib/format';
import type { Agendamento, Lancamento, Pacote, ResumoFinanceiro } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { FormularioLancamento } from './partes/FormularioLancamento';
import { FormularioPacote } from './partes/FormularioPacote';
import { EtiquetaPagamento } from './partes/EtiquetaStatus';

type Filtro = 'todos' | 'PENDENTE' | 'PAGO';

/**
 * Faturamento do mes.
 *
 * Responde primeiro o que a terapeuta pergunta: quanto entrou, quanto falta
 * receber e o que ainda precisa ser cobrado. Os totais vem prontos do
 * backend — o frontend nunca soma dinheiro, entao o numero exibido e sempre
 * o do banco, mesmo com a lista filtrada.
 */
export function FaturamentoPage() {
  const avisos = useAvisos();

  const [mesVisivel, setMesVisivel] = useState(() => {
    const hoje = new Date();
    return new Date(hoje.getFullYear(), hoje.getMonth(), 1);
  });
  const [filtro, setFiltro] = useState<Filtro>('todos');
  const [lancamentoAberto, setLancamentoAberto] = useState(false);
  const [pacoteAberto, setPacoteAberto] = useState(false);
  const [paraExcluir, setParaExcluir] = useState<Lancamento | null>(null);
  const [processando, setProcessando] = useState<string | null>(null);

  const mes = paraMesIso(mesVisivel);
  const inicio = paraIso(new Date(mesVisivel.getFullYear(), mesVisivel.getMonth(), 1));
  const fim = paraIso(new Date(mesVisivel.getFullYear(), mesVisivel.getMonth() + 1, 0));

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

  // Sessoes concluidas do mes: o que sobra sem lancamento e cobranca esquecida.
  const buscarConcluidas = useCallback(
    (sinal: AbortSignal) =>
      api.get<Agendamento[]>(`/api/agendamentos?inicio=${inicio}&fim=${fim}&status=CONCLUIDO`, sinal),
    [inicio, fim],
  );
  const concluidas = useRecurso(buscarConcluidas, [inicio, fim]);

  const semCobranca = useMemo(() => {
    if (!concluidas.dados || !lancamentos.dados) return 0;
    const cobradas = new Set(lancamentos.dados.map((l) => l.agendamentoId));
    return concluidas.dados.filter((s) => !cobradas.has(s.id)).length;
  }, [concluidas.dados, lancamentos.dados]);

  function recarregarTudo() {
    resumo.recarregar();
    lancamentos.recarregar();
    concluidas.recarregar();
  }

  async function alternarPagamento(lancamento: Lancamento) {
    const novo = lancamento.status === 'PAGO' ? 'PENDENTE' : 'PAGO';
    setProcessando(lancamento.id);
    try {
      await api.patch(`/api/lancamentos/${lancamento.id}/status`, { status: novo });
      avisos.sucesso(
        novo === 'PAGO'
          ? `Pagamento de ${lancamento.nomeCliente} registrado.`
          : `Cobrança de ${lancamento.nomeCliente} voltou para "a receber".`,
      );
      recarregarTudo();
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Não foi possível alterar o pagamento.');
    } finally {
      setProcessando(null);
    }
  }

  async function confirmarExclusao() {
    if (!paraExcluir) return;
    setProcessando(paraExcluir.id);
    try {
      await api.delete(`/api/lancamentos/${paraExcluir.id}`);
      avisos.sucesso(
        paraExcluir.tipo === 'PACOTE'
          ? 'Cobrança excluída. A sessão voltou para o saldo do pacote.'
          : 'Cobrança excluída.',
      );
      setParaExcluir(null);
      recarregarTudo();
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Não foi possível excluir a cobrança.');
    } finally {
      setProcessando(null);
    }
  }

  const lista = lancamentos.dados ?? [];
  const filtrada = filtro === 'todos' ? lista : lista.filter((l) => l.status === filtro);
  const nomeMes = `${nomeDoMes(mesVisivel.getMonth())} de ${mesVisivel.getFullYear()}`;

  return (
    <div className="page">
      <header className="page-header">
        <div>
          <h1 className="page-title">Faturamento</h1>
        </div>
        <NavegadorDeMes mes={mesVisivel} aoMudar={setMesVisivel} />
      </header>

      <Conteudo
        carregando={resumo.carregando}
        erro={resumo.erro}
        dados={resumo.dados}
        recarregar={resumo.recarregar}
        esqueleto={<div className="skeleton" style={{ height: 132, borderRadius: 'var(--radius-lg)' }} aria-hidden="true" />}
      >
        {(r) => (
          <section className="card resumo-mes" aria-label={`Resumo de ${nomeMes}`}>
            <div className="resumo-cifras">
              <button
                type="button"
                className={`resumo-cifra${r.aReceber > 0 ? ' resumo-cifra-atencao' : ''}`}
                onClick={() => setFiltro((f) => (f === 'PENDENTE' ? 'todos' : 'PENDENTE'))}
                aria-pressed={filtro === 'PENDENTE'}
              >
                <span className="resumo-rotulo">A receber</span>
                <span className="resumo-valor">{formatarMoeda(r.aReceber)}</span>
                <span className="resumo-sub">
                  {r.sessoesPendentes === 0
                    ? 'Nada pendente'
                    : `${r.sessoesPendentes} ${r.sessoesPendentes === 1 ? 'cobrança pendente' : 'cobranças pendentes'}`}
                </span>
              </button>
              <button
                type="button"
                className="resumo-cifra"
                onClick={() => setFiltro((f) => (f === 'PAGO' ? 'todos' : 'PAGO'))}
                aria-pressed={filtro === 'PAGO'}
              >
                <span className="resumo-rotulo">Recebido</span>
                <span className="resumo-valor">{formatarMoeda(r.recebido)}</span>
                <span className="resumo-sub">
                  {r.sessoesPagas} {r.sessoesPagas === 1 ? 'sessão paga' : 'sessões pagas'}
                </span>
              </button>
            </div>
            <p className="resumo-rodape">
              {r.sessoesRealizadas} {r.sessoesRealizadas === 1 ? 'sessão realizada' : 'sessões realizadas'} no mês ·{' '}
              {r.pacotesAtivos} {r.pacotesAtivos === 1 ? 'pacote ativo' : 'pacotes ativos'}
            </p>
            {/* Regra do produto (README, "competencia"): o valor pertence ao mes em que a sessao
                aconteceu, mesmo que o pagamento so chegue depois. Dito na tela para ninguem estranhar. */}
            <p className="resumo-nota text-sm muted">
              Os valores seguem o mês da sessão, não o do pagamento.
            </p>
            {semCobranca > 0 && (
              <div className="resumo-acao">
                <p>
                  <strong>
                    {semCobranca} {semCobranca === 1 ? 'sessão concluída' : 'sessões concluídas'}
                  </strong>{' '}
                  ainda sem cobrança neste mês.
                </p>
                <button type="button" className="btn btn-secondary btn-sm" onClick={() => setLancamentoAberto(true)}>
                  Registrar cobrança
                </button>
              </div>
            )}
          </section>
        )}
      </Conteudo>

      <section className="card" aria-labelledby="titulo-lancamentos">
        <div className="card-header">
          <h2 className="card-title" id="titulo-lancamentos">
            Cobranças
          </h2>
          <div className="row" style={{ gap: 'var(--space-2)' }}>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setPacoteAberto(true)}>
              Novo pacote
            </button>
            <button type="button" className="btn btn-primary btn-sm" onClick={() => setLancamentoAberto(true)}>
              Registrar cobrança
            </button>
          </div>
        </div>

        {lista.length > 0 && (
          <div className="filtros" role="group" aria-label="Filtrar cobranças">
            {(
              [
                ['todos', 'Todas'],
                ['PENDENTE', 'A receber'],
                ['PAGO', 'Pagas'],
              ] as [Filtro, string][]
            ).map(([valor, rotulo]) => (
              <button
                key={valor}
                type="button"
                className="choice"
                aria-pressed={filtro === valor}
                onClick={() => setFiltro(valor)}
              >
                {rotulo}
                <span className="filtro-contagem">
                  {valor === 'todos' ? lista.length : lista.filter((l) => l.status === valor).length}
                </span>
              </button>
            ))}
          </div>
        )}

        <Conteudo
          carregando={lancamentos.carregando}
          erro={lancamentos.erro}
          dados={lancamentos.dados}
          recarregar={lancamentos.recarregar}
          esqueleto={<EsqueletoLista linhas={4} />}
        >
          {() =>
            lista.length === 0 ? (
              <Vazio
                titulo="Nenhuma cobrança neste mês"
                texto="Registre a cobrança de cada sessão concluída para acompanhar o que entrou e o que falta receber."
                acao={
                  <button type="button" className="btn btn-primary btn-sm" onClick={() => setLancamentoAberto(true)}>
                    Registrar cobrança
                  </button>
                }
              />
            ) : filtrada.length === 0 ? (
              <Vazio
                titulo={filtro === 'PENDENTE' ? 'Nada a receber' : 'Nenhum pagamento ainda'}
                texto={
                  filtro === 'PENDENTE'
                    ? 'Todas as cobranças deste mês estão pagas.'
                    : 'Nenhuma cobrança deste mês foi marcada como paga.'
                }
                acao={
                  <button type="button" className="btn btn-secondary btn-sm" onClick={() => setFiltro('todos')}>
                    Ver todas
                  </button>
                }
              />
            ) : (
              <div className="table-wrap">
                <table className="table table-responsiva">
                  <caption className="sr-only">Cobranças de {nomeMes}</caption>
                  <thead>
                    <tr>
                      <th scope="col">Cliente</th>
                      <th scope="col">Data</th>
                      <th scope="col" className="num">
                        Valor
                      </th>
                      <th scope="col">Forma</th>
                      <th scope="col">Situação</th>
                      <th scope="col">
                        <span className="sr-only">Ações</span>
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtrada.map((lancamento) => (
                      <tr key={lancamento.id}>
                        <td className="celula-principal">
                          <Link to={`/clientes/${lancamento.clienteId}`} className="link-nome">
                            {lancamento.nomeCliente}
                          </Link>
                          <div className="text-sm muted">
                            {lancamento.tipoTerapia} ·{' '}
                            {lancamento.tipo === 'PACOTE'
                              ? `pacote, sessão ${lancamento.posicaoNoPacote ?? ''}`.trim()
                              : 'avulsa'}
                          </div>
                        </td>
                        <td data-rotulo="Data" style={{ whiteSpace: 'nowrap' }}>
                          {formatarData(lancamento.data)}
                        </td>
                        <td data-rotulo="Valor" className="num celula-valor">
                          {formatarMoeda(lancamento.valor)}
                        </td>
                        <td data-rotulo="Forma">{rotuloForma(lancamento.formaPagamento)}</td>
                        <td data-rotulo="Situação">
                          <EtiquetaPagamento status={lancamento.status} />
                          {lancamento.status === 'PAGO' && lancamento.pagoEm && (
                            <div className="text-sm muted">Pago em {formatarData(lancamento.pagoEm)}</div>
                          )}
                        </td>
                        <td className="celula-acoes">
                          <div className="row" style={{ gap: 'var(--space-1)', flexWrap: 'nowrap' }}>
                            {lancamento.status === 'PENDENTE' && (
                              <button
                                type="button"
                                className="btn btn-secondary btn-sm"
                                onClick={() => void alternarPagamento(lancamento)}
                                disabled={processando === lancamento.id}
                              >
                                Marcar como pago
                              </button>
                            )}
                            <MenuAcoes
                              rotulo={`Mais ações da cobrança de ${lancamento.nomeCliente}`}
                              acoes={[
                                ...(lancamento.status === 'PAGO'
                                  ? [{ rotulo: 'Voltar para “a receber”', aoEscolher: () => void alternarPagamento(lancamento) }]
                                  : []),
                                { rotulo: 'Excluir cobrança', aoEscolher: () => setParaExcluir(lancamento), destrutiva: true },
                              ]}
                            />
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
        <section className="card" aria-labelledby="titulo-pacotes">
          <div className="card-header">
            <h2 className="card-title" id="titulo-pacotes">
              Pacotes em andamento
            </h2>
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
        titulo="Excluir cobrança"
        mensagem={
          paraExcluir?.tipo === 'PACOTE'
            ? `Excluir a cobrança de ${paraExcluir.nomeCliente}? A sessão usada volta para o saldo do pacote.`
            : `Excluir a cobrança de ${paraExcluir?.nomeCliente ?? ''}? Esta ação não pode ser desfeita.`
        }
        rotuloConfirmar="Excluir"
        processando={processando !== null}
        aoConfirmar={() => void confirmarExclusao()}
        aoCancelar={() => setParaExcluir(null)}
      />
    </div>
  );
}

function LinhaPacote({ pacote }: { pacote: Pacote }) {
  const fracao = pacote.totalSessoes > 0 ? pacote.sessoesRealizadas / pacote.totalSessoes : 0;
  const restantes = pacote.totalSessoes - pacote.sessoesRealizadas;
  return (
    <div className="list-item" style={{ cursor: 'default', alignItems: 'flex-start' }}>
      <div className="list-item-main">
        <div className="row-between">
          <Link to={`/clientes/${pacote.clienteId}`} className="link-nome">
            {pacote.nomeCliente}
          </Link>
          <span className="text-sm muted" style={{ whiteSpace: 'nowrap' }}>
            {restantes === 1 ? 'resta 1 sessão' : `restam ${restantes} sessões`}
          </span>
        </div>
        <span className="list-item-meta">
          {pacote.descricao ?? 'Pacote'} · {pacote.sessoesRealizadas} de {pacote.totalSessoes} usadas ·{' '}
          {formatarMoeda(pacote.valorTotal)}
        </span>
        <div
          className="progress"
          style={{ marginTop: 'var(--space-3)' }}
          role="progressbar"
          aria-valuenow={pacote.sessoesRealizadas}
          aria-valuemin={0}
          aria-valuemax={pacote.totalSessoes}
          aria-label={`Pacote de ${pacote.nomeCliente}: ${pacote.sessoesRealizadas} de ${pacote.totalSessoes} sessões usadas`}
        >
          <div className="progress-fill" style={{ transform: `scaleX(${fracao})` }} />
        </div>
      </div>
    </div>
  );
}

function rotuloForma(forma: Lancamento['formaPagamento']): string {
  return { PIX: 'Pix', CARTAO: 'Cartão', DINHEIRO: 'Dinheiro' }[forma];
}
