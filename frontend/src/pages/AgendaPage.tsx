import { useCallback, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Conteudo, EsqueletoLista, Vazio } from '../components/Estados';
import { MenuAcoes } from '../components/MenuAcoes';
import { ConfirmarAcao } from '../components/Modal';
import { useAvisos } from '../components/Toast';
import { ApiError, api } from '../lib/api';
import {
  formatarDataExtenso,
  formatarDuracao,
  formatarHora,
  horaFinal,
  hojeIso,
  nomeDoMes,
  paraDataLocal,
  paraIso,
} from '../lib/format';
import type { Agendamento } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { EtiquetaStatus } from './partes/EtiquetaStatus';
import { FormularioAgendamento } from './partes/FormularioAgendamento';

const DIAS_CURTOS = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sab'];

/**
 * Agenda: calendario do mes ao lado das sessoes do dia selecionado.
 *
 * O mes inteiro vem numa unica requisicao — uma agenda pessoal tem dezenas
 * de sessoes por mes, nao milhares, entao filtrar o dia em memoria evita uma
 * ida ao servidor a cada clique no calendario.
 */
export function AgendaPage() {
  const avisos = useAvisos();

  const [mesVisivel, setMesVisivel] = useState(() => {
    const hoje = new Date();
    return new Date(hoje.getFullYear(), hoje.getMonth(), 1);
  });
  const [diaSelecionado, setDiaSelecionado] = useState<string>(hojeIso());
  const [formularioAberto, setFormularioAberto] = useState(false);
  const [emEdicao, setEmEdicao] = useState<Agendamento | null>(null);
  const [paraExcluir, setParaExcluir] = useState<Agendamento | null>(null);
  const [processando, setProcessando] = useState(false);

  const inicio = paraIso(new Date(mesVisivel.getFullYear(), mesVisivel.getMonth(), 1));
  const fim = paraIso(new Date(mesVisivel.getFullYear(), mesVisivel.getMonth() + 1, 0));

  const buscar = useCallback(
    (sinal: AbortSignal) =>
      api.get<Agendamento[]>(`/api/agendamentos?inicio=${inicio}&fim=${fim}`, sinal),
    [inicio, fim],
  );
  const { dados, carregando, erro, recarregar } = useRecurso(buscar, [inicio, fim]);

  const sessoes = useMemo(() => dados ?? [], [dados]);

  /** Dias que tem ao menos uma sessao nao cancelada, para o ponto no calendario. */
  const diasComSessao = useMemo(() => {
    const conjunto = new Set<string>();
    for (const sessao of sessoes) {
      if (sessao.status !== 'CANCELADO') conjunto.add(sessao.data);
    }
    return conjunto;
  }, [sessoes]);

  const sessoesDoDia = useMemo(
    () => sessoes.filter((s) => s.data === diaSelecionado),
    [sessoes, diaSelecionado],
  );

  const celulas = useMemo(() => montarGradeDoMes(mesVisivel), [mesVisivel]);

  function mudarMes(delta: number) {
    setMesVisivel((atual) => new Date(atual.getFullYear(), atual.getMonth() + delta, 1));
  }

  async function alterarStatus(sessao: Agendamento, status: 'CONCLUIDO' | 'CANCELADO') {
    try {
      await api.patch(`/api/agendamentos/${sessao.id}/status`, { status });
      avisos.sucesso(status === 'CONCLUIDO' ? 'Sessao concluida.' : 'Sessao cancelada.');
      recarregar();
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Nao foi possivel alterar a sessao.');
    }
  }

  async function confirmarExclusao() {
    if (!paraExcluir) return;
    setProcessando(true);
    try {
      await api.delete(`/api/agendamentos/${paraExcluir.id}`);
      avisos.sucesso('Agendamento excluido.');
      setParaExcluir(null);
      recarregar();
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Nao foi possivel excluir.');
    } finally {
      setProcessando(false);
    }
  }

  return (
    <div className="page">
      <header className="page-header">
        <div>
          <p className="eyebrow">Agenda</p>
          <h1 className="page-title" style={{ marginTop: 'var(--space-2)' }}>
            Seus <strong>atendimentos</strong>
          </h1>
        </div>
        <button
          type="button"
          className="btn btn-primary"
          onClick={() => {
            setEmEdicao(null);
            setFormularioAberto(true);
          }}
        >
          Novo agendamento
        </button>
      </header>

      <div className="grid-split">
        <section className="card" aria-label="Calendario">
          <div className="calendar-head">
            <div>
              <p className="calendar-month">
                {nomeDoMes(mesVisivel.getMonth())} {mesVisivel.getFullYear()}
              </p>
            </div>
            <div className="calendar-nav">
              <button
                type="button"
                className="calendar-nav-btn"
                onClick={() => mudarMes(-1)}
                aria-label="Mes anterior"
              >
                ←
              </button>
              <button
                type="button"
                className="calendar-nav-btn"
                onClick={() => {
                  const hoje = new Date();
                  setMesVisivel(new Date(hoje.getFullYear(), hoje.getMonth(), 1));
                  setDiaSelecionado(hojeIso());
                }}
                aria-label="Ir para hoje"
                style={{ width: 'auto', padding: '0 var(--space-3)', fontSize: 'var(--text-sm)' }}
              >
                Hoje
              </button>
              <button
                type="button"
                className="calendar-nav-btn"
                onClick={() => mudarMes(1)}
                aria-label="Proximo mes"
              >
                →
              </button>
            </div>
          </div>

          <div className="weekdays" aria-hidden="true">
            {DIAS_CURTOS.map((dia) => (
              <span key={dia} className="weekday">
                {dia}
              </span>
            ))}
          </div>

          <div className="days">
            {celulas.map((celula, indice) =>
              celula === null ? (
                <span key={`vazio-${indice}`} className="day day-outside" aria-hidden="true" />
              ) : (
                <button
                  key={celula}
                  type="button"
                  className={`day${celula === hojeIso() ? ' day-today' : ''}`}
                  aria-pressed={celula === diaSelecionado}
                  aria-label={formatarDataExtenso(celula)}
                  onClick={() => setDiaSelecionado(celula)}
                >
                  {paraDataLocal(celula).getDate()}
                  <span className="day-dots" aria-hidden="true">
                    {diasComSessao.has(celula) && <span className="day-dot" />}
                  </span>
                </button>
              ),
            )}
          </div>
        </section>

        <section className="card" aria-label="Sessoes do dia">
          <div className="card-header">
            <div>
              <h2 className="card-title">{formatarDataExtenso(diaSelecionado)}</h2>
              <p className="text-sm muted">
                {sessoesDoDia.length === 0
                  ? 'Nenhuma sessao'
                  : `${sessoesDoDia.length} ${sessoesDoDia.length === 1 ? 'sessao' : 'sessoes'}`}
              </p>
            </div>
          </div>

          <Conteudo
            carregando={carregando}
            erro={erro}
            dados={dados}
            recarregar={recarregar}
            esqueleto={<EsqueletoLista linhas={3} />}
          >
            {() =>
              sessoesDoDia.length === 0 ? (
                <Vazio
                  titulo="Dia livre"
                  texto="Nenhuma sessao marcada para esta data."
                  acao={
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => {
                        setEmEdicao(null);
                        setFormularioAberto(true);
                      }}
                    >
                      Agendar nesta data
                    </button>
                  }
                />
              ) : (
                <div className="stack" style={{ padding: 'var(--space-5)' }}>
                  {sessoesDoDia.map((sessao) => (
                    <CartaoSessao
                      key={sessao.id}
                      sessao={sessao}
                      aoEditar={() => {
                        setEmEdicao(sessao);
                        setFormularioAberto(true);
                      }}
                      aoConcluir={() => void alterarStatus(sessao, 'CONCLUIDO')}
                      aoCancelar={() => void alterarStatus(sessao, 'CANCELADO')}
                      aoExcluir={() => setParaExcluir(sessao)}
                    />
                  ))}
                </div>
              )
            }
          </Conteudo>
        </section>
      </div>

      <FormularioAgendamento
        aberto={formularioAberto}
        agendamento={emEdicao}
        dataPadrao={diaSelecionado}
        aoFechar={() => setFormularioAberto(false)}
        aoSalvar={() => {
          setFormularioAberto(false);
          recarregar();
        }}
      />

      <ConfirmarAcao
        aberto={paraExcluir !== null}
        titulo="Excluir agendamento"
        mensagem={`Excluir a sessao de ${paraExcluir?.nomeCliente ?? ''} em ${
          paraExcluir ? formatarDataExtenso(paraExcluir.data) : ''
        }? Esta acao nao pode ser desfeita.`}
        rotuloConfirmar="Excluir"
        processando={processando}
        aoConfirmar={() => void confirmarExclusao()}
        aoCancelar={() => setParaExcluir(null)}
      />
    </div>
  );
}

function CartaoSessao({
  sessao,
  aoEditar,
  aoConcluir,
  aoCancelar,
  aoExcluir,
}: {
  sessao: Agendamento;
  aoEditar: () => void;
  aoConcluir: () => void;
  aoCancelar: () => void;
  aoExcluir: () => void;
}) {
  const agendada = sessao.status === 'AGENDADO';

  return (
    <article
      className={`session${sessao.status === 'CANCELADO' ? ' session-cancelada' : ''}`}
      style={{ flexDirection: 'column', alignItems: 'stretch', gap: 'var(--space-3)' }}
    >
      <div className="row" style={{ flexWrap: 'nowrap' }}>
        <span className="session-time">{formatarHora(sessao.hora)}</span>
        <span className="session-main">
          {/* O nome e o caminho natural para a ficha: nao gasta um botao
              da barra de acoes com "abrir cliente". */}
          <Link to={`/clientes/${sessao.clienteId}`} className="link-nome">
            {sessao.nomeCliente}
          </Link>
          <span className="session-type">
            {sessao.tipoTerapia} · ate {horaFinal(sessao.hora, sessao.duracao)} (
            {formatarDuracao(sessao.duracao)})
          </span>
        </span>
        <EtiquetaStatus status={sessao.status} />
      </div>

      {agendada && (
        <div className="row" style={{ gap: 'var(--space-2)', justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-secondary btn-sm" onClick={aoEditar}>
            Editar
          </button>
          <button type="button" className="btn btn-primary btn-sm" onClick={aoConcluir}>
            Concluir
          </button>
          {/* Cancelar e excluir sao raras e irreversiveis: ficam no menu,
              fora do caminho do clique do dia a dia. */}
          <MenuAcoes
            rotulo="Mais acoes da sessao"
            acoes={[
              { rotulo: 'Cancelar sessao', aoEscolher: aoCancelar },
              { rotulo: 'Excluir agendamento', aoEscolher: aoExcluir, destrutiva: true },
            ]}
          />
        </div>
      )}
    </article>
  );
}

/**
 * Grade do mes: null nas posicoes antes do dia 1, para que a primeira
 * semana comece na coluna do dia da semana correto.
 */
function montarGradeDoMes(mes: Date): (string | null)[] {
  const primeiro = new Date(mes.getFullYear(), mes.getMonth(), 1);
  const diasNoMes = new Date(mes.getFullYear(), mes.getMonth() + 1, 0).getDate();
  const celulas: (string | null)[] = Array.from({ length: primeiro.getDay() }, () => null);

  for (let dia = 1; dia <= diasNoMes; dia++) {
    celulas.push(paraIso(new Date(mes.getFullYear(), mes.getMonth(), dia)));
  }
  return celulas;
}
