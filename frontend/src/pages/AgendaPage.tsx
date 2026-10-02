import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Conteudo, EsqueletoLista, Vazio } from '../components/Estados';
import { IconeAnterior, IconeFeito, IconeProximo } from '../components/Icones';
import { MenuAcoes } from '../components/MenuAcoes';
import { ConfirmarAcao } from '../components/Modal';
import { useAvisos } from '../components/Toast';
import { ApiError, api } from '../lib/api';
import {
  formatarDataExtenso,
  formatarDiaMes,
  formatarDuracao,
  formatarHora,
  horaFinal,
  hojeIso,
  nomeDoMes,
  paraDataLocal,
  paraIso,
  paraMesIso,
  sessaoJaComecou,
} from '../lib/format';
import type { Agendamento, Lancamento, Prontuario } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { EditorProntuario } from './partes/EditorProntuario';
import { EtiquetaPagamento, EtiquetaStatus } from './partes/EtiquetaStatus';
import { FormularioAgendamento } from './partes/FormularioAgendamento';
import { FormularioLancamento } from './partes/FormularioLancamento';

const DIAS_CURTOS = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];

type Confirmacao = { tipo: 'concluir' | 'cancelar' | 'excluir'; sessao: Agendamento };

/**
 * Agenda: calendario do mes ao lado das sessoes do dia selecionado.
 *
 * O mes inteiro vem numa unica requisicao — uma agenda pessoal tem dezenas
 * de sessoes por mes, nao milhares, entao filtrar o dia em memoria evita uma
 * ida ao servidor a cada clique no calendario.
 *
 * A sessao concluida continua util aqui: e dela que saem o registro clinico e
 * a cobranca, os dois passos que sempre vem depois de atender.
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
  const [confirmacao, setConfirmacao] = useState<Confirmacao | null>(null);
  const [processando, setProcessando] = useState<string | null>(null);
  const [registrando, setRegistrando] = useState<Agendamento | null>(null);
  const [cobrando, setCobrando] = useState<Agendamento | null>(null);
  const [versaoProntuarios, setVersaoProntuarios] = useState(0);
  const painelDiaRef = useRef<HTMLElement>(null);

  const inicio = paraIso(new Date(mesVisivel.getFullYear(), mesVisivel.getMonth(), 1));
  const fim = paraIso(new Date(mesVisivel.getFullYear(), mesVisivel.getMonth() + 1, 0));
  const mes = paraMesIso(mesVisivel);

  const buscar = useCallback(
    (sinal: AbortSignal) => api.get<Agendamento[]>(`/api/agendamentos?inicio=${inicio}&fim=${fim}`, sinal),
    [inicio, fim],
  );
  const { dados, carregando, erro, recarregar } = useRecurso(buscar, [inicio, fim]);

  // Cobrancas do mes: dizem quais sessoes concluidas ainda faltam cobrar.
  const buscarLancamentos = useCallback(
    (sinal: AbortSignal) => api.get<Lancamento[]>(`/api/lancamentos?mes=${mes}`, sinal),
    [mes],
  );
  const lancamentos = useRecurso(buscarLancamentos, [mes]);

  const sessoes = useMemo(() => dados ?? [], [dados]);

  const porDia = useMemo(() => {
    const mapa = new Map<string, number>();
    for (const sessao of sessoes) {
      if (sessao.status !== 'CANCELADO') mapa.set(sessao.data, (mapa.get(sessao.data) ?? 0) + 1);
    }
    return mapa;
  }, [sessoes]);

  const sessoesDoDia = useMemo(
    () => sessoes.filter((s) => s.data === diaSelecionado).sort((a, b) => a.hora.localeCompare(b.hora)),
    [sessoes, diaSelecionado],
  );

  const cobrancaPorSessao = useMemo(() => {
    const mapa = new Map<string, Lancamento>();
    for (const l of lancamentos.dados ?? []) mapa.set(l.agendamentoId, l);
    return mapa;
  }, [lancamentos.dados]);

  const registradas = useSessoesComProntuario(sessoesDoDia, versaoProntuarios);

  // Para o formulario: terapias ja usadas e a ultima de cada cliente.
  const { terapiasRecentes, ultimaTerapiaPorCliente } = useMemo(() => {
    const ordenadas = [...sessoes].sort((a, b) => `${b.data}${b.hora}`.localeCompare(`${a.data}${a.hora}`));
    const ultima = new Map<string, string>();
    for (const s of ordenadas) if (!ultima.has(s.clienteId)) ultima.set(s.clienteId, s.tipoTerapia);
    return {
      terapiasRecentes: [...new Set(ordenadas.map((s) => s.tipoTerapia))].slice(0, 8),
      ultimaTerapiaPorCliente: ultima,
    };
  }, [sessoes]);

  const celulas = useMemo(() => montarGradeDoMes(mesVisivel), [mesVisivel]);
  const hoje = hojeIso();

  function mudarMes(delta: number) {
    setMesVisivel((atual) => new Date(atual.getFullYear(), atual.getMonth() + delta, 1));
  }

  function escolherDia(dia: string) {
    setDiaSelecionado(dia);
    // No celular o calendario empilha acima da lista: sem isto, cada toque
    // num dia exigiria rolar para ver as sessoes dele.
    if (window.matchMedia('(max-width: 1024px)').matches) {
      const reduzir = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
      requestAnimationFrame(() =>
        painelDiaRef.current?.scrollIntoView({ behavior: reduzir ? 'auto' : 'smooth', block: 'start' }),
      );
    }
  }

  async function confirmar() {
    if (!confirmacao) return;
    const { tipo, sessao } = confirmacao;
    setProcessando(sessao.id);
    try {
      if (tipo === 'concluir') {
        await api.patch(`/api/agendamentos/${sessao.id}/status`, { status: 'CONCLUIDO' });
        avisos.sucesso(`Sessão de ${primeiroNome(sessao.nomeCliente)} concluída.`, {
          rotulo: 'Registrar prontuário',
          aoEscolher: () => setRegistrando({ ...sessao, status: 'CONCLUIDO' }),
        });
      } else if (tipo === 'cancelar') {
        await api.patch(`/api/agendamentos/${sessao.id}/status`, { status: 'CANCELADO' });
        avisos.sucesso('Sessão cancelada. O horário ficou livre.');
      } else {
        await api.delete(`/api/agendamentos/${sessao.id}`);
        avisos.sucesso('Agendamento excluído.');
      }
      setConfirmacao(null);
      recarregar();
    } catch (e) {
      // Fecha a confirmacao: o motivo (ex.: "a sessao ainda nao comecou") fica no aviso.
      setConfirmacao(null);
      avisos.erro(e instanceof ApiError ? e.message : 'Não foi possível concluir a ação.');
    } finally {
      setProcessando(null);
    }
  }

  const rotuloDia = diaSelecionado === hoje ? 'Hoje' : formatarDataExtenso(diaSelecionado);
  const ativasNoDia = sessoesDoDia.filter((s) => s.status !== 'CANCELADO').length;

  return (
    <div className="page">
      <header className="page-header">
        <div>
          <h1 className="page-title">Agenda</h1>
          {/* So quando o mes visivel contem hoje: em outro mes, a contagem
              diria "nenhuma sessao hoje" sem ter olhado para hoje. */}
          {hoje >= inicio && hoje <= fim && dados && (
            <p className="page-subtitle">
              {porDia.get(hoje)
                ? `${porDia.get(hoje)} ${porDia.get(hoje) === 1 ? 'sessão' : 'sessões'} hoje`
                : 'Nenhuma sessão hoje'}
            </p>
          )}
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
        <section className="card" aria-label="Calendário">
          <div className="calendar-head">
            <h2 className="calendar-month" aria-live="polite">
              {nomeDoMes(mesVisivel.getMonth())} {mesVisivel.getFullYear()}
            </h2>
            <div className="calendar-nav">
              <button
                type="button"
                className="calendar-nav-btn"
                onClick={() => mudarMes(-1)}
                aria-label="Mês anterior"
              >
                <IconeAnterior />
              </button>
              <button
                type="button"
                className="calendar-nav-btn calendar-nav-hoje"
                onClick={() => {
                  const agora = new Date();
                  setMesVisivel(new Date(agora.getFullYear(), agora.getMonth(), 1));
                  escolherDia(hojeIso());
                }}
              >
                Hoje
              </button>
              <button
                type="button"
                className="calendar-nav-btn"
                onClick={() => mudarMes(1)}
                aria-label="Próximo mês"
              >
                <IconeProximo />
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
            {celulas.map((celula, indice) => {
              if (celula === null) {
                return <span key={`vazio-${indice}`} className="day day-outside" aria-hidden="true" />;
              }
              const quantidade = porDia.get(celula) ?? 0;
              return (
                <button
                  key={celula}
                  type="button"
                  className={`day${celula === hoje ? ' day-today' : ''}${celula < hoje ? ' day-past' : ''}`}
                  aria-pressed={celula === diaSelecionado}
                  aria-current={celula === hoje ? 'date' : undefined}
                  aria-label={`${formatarDataExtenso(celula)}${
                    quantidade ? `, ${quantidade} ${quantidade === 1 ? 'sessão' : 'sessões'}` : ''
                  }`}
                  onClick={() => escolherDia(celula)}
                >
                  {paraDataLocal(celula).getDate()}
                  <span className="day-dots" aria-hidden="true">
                    {Array.from({ length: Math.min(quantidade, 3) }).map((_, i) => (
                      <span key={i} className="day-dot" />
                    ))}
                  </span>
                </button>
              );
            })}
          </div>
        </section>

        <section className="card painel-dia" aria-labelledby="titulo-dia" ref={painelDiaRef}>
          <div className="card-header">
            <div>
              <h2 className="card-title" id="titulo-dia">
                {rotuloDia}
              </h2>
              <p className="text-sm muted">
                {diaSelecionado === hoje ? `${formatarDataExtenso(diaSelecionado)} · ` : ''}
                {/* Mesma regra do subtitulo da pagina: sem dados carregados a
                    contagem diria "nenhuma sessao" sem ter olhado para o dia. */}
                {!dados
                  ? '…'
                  : ativasNoDia === 0
                    ? 'Nenhuma sessão'
                    : `${ativasNoDia} ${ativasNoDia === 1 ? 'sessão' : 'sessões'}`}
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
                  texto={diaSelecionado < hoje ? 'Nenhuma sessão registrada nesta data.' : 'Nenhuma sessão marcada para esta data.'}
                  acao={
                    diaSelecionado >= hoje ? (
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
                    ) : undefined
                  }
                />
              ) : (
                <ol className="linha-do-dia">
                  {sessoesDoDia.map((sessao) => (
                    <CartaoSessao
                      key={sessao.id}
                      sessao={sessao}
                      processando={processando === sessao.id}
                      registrada={registradas?.has(sessao.id)}
                      cobranca={lancamentos.dados ? (cobrancaPorSessao.get(sessao.id) ?? null) : undefined}
                      aoEditar={() => {
                        setEmEdicao(sessao);
                        setFormularioAberto(true);
                      }}
                      aoConcluir={() => setConfirmacao({ tipo: 'concluir', sessao })}
                      aoCancelar={() => setConfirmacao({ tipo: 'cancelar', sessao })}
                      aoExcluir={() => setConfirmacao({ tipo: 'excluir', sessao })}
                      aoRegistrar={() => setRegistrando(sessao)}
                      aoCobrar={() => setCobrando(sessao)}
                    />
                  ))}
                </ol>
              )
            }
          </Conteudo>
        </section>
      </div>

      <FormularioAgendamento
        aberto={formularioAberto}
        agendamento={emEdicao}
        dataPadrao={diaSelecionado >= hoje ? diaSelecionado : hoje}
        terapiasRecentes={terapiasRecentes}
        ultimaTerapiaPorCliente={ultimaTerapiaPorCliente}
        aoFechar={() => setFormularioAberto(false)}
        aoSalvar={(salvo) => {
          setFormularioAberto(false);
          if (salvo) {
            const data = paraDataLocal(salvo.data);
            setMesVisivel(new Date(data.getFullYear(), data.getMonth(), 1));
            setDiaSelecionado(salvo.data);
          }
          recarregar();
        }}
      />

      <ConfirmarAcao
        aberto={confirmacao?.tipo === 'concluir'}
        titulo="Concluir esta sessão?"
        mensagem={
          confirmacao
            ? `Concluir a sessão de ${confirmacao.sessao.nomeCliente} (${formatarDataExtenso(confirmacao.sessao.data)}, ${formatarHora(confirmacao.sessao.hora)})? Depois de concluída, ela não volta para "Agendada" nem pode ser excluída: fica no histórico do cliente, com o prontuário e a cobrança a registrar.`
            : ''
        }
        rotuloConfirmar="Concluir sessão"
        destrutivo={false}
        processando={processando !== null}
        aoConfirmar={() => void confirmar()}
        aoCancelar={() => setConfirmacao(null)}
      />

      <ConfirmarAcao
        aberto={confirmacao?.tipo === 'cancelar'}
        titulo="Cancelar sessão"
        mensagem={
          confirmacao
            ? `Cancelar a sessão de ${confirmacao.sessao.nomeCliente} (${formatarDataExtenso(confirmacao.sessao.data)}, ${formatarHora(confirmacao.sessao.hora)})? O horário fica livre e a sessão continua no histórico como cancelada. Não é possível reverter.`
            : ''
        }
        rotuloConfirmar="Cancelar sessão"
        processando={processando !== null}
        aoConfirmar={() => void confirmar()}
        aoCancelar={() => setConfirmacao(null)}
      />

      <ConfirmarAcao
        aberto={confirmacao?.tipo === 'excluir'}
        titulo="Excluir agendamento"
        mensagem={
          confirmacao
            ? `Excluir a sessão de ${confirmacao.sessao.nomeCliente} em ${formatarDataExtenso(confirmacao.sessao.data)}? Ela some da agenda e do histórico. Use "Cancelar sessão" se quiser manter o registro.`
            : ''
        }
        rotuloConfirmar="Excluir"
        processando={processando !== null}
        aoConfirmar={() => void confirmar()}
        aoCancelar={() => setConfirmacao(null)}
      />

      {registrando && (
        <EditorProntuario
          aberto
          sessao={registrando}
          aoFechar={() => setRegistrando(null)}
          aoSalvar={() => {
            setRegistrando(null);
            setVersaoProntuarios((v) => v + 1);
            recarregar();
          }}
        />
      )}

      <FormularioLancamento
        aberto={cobrando !== null}
        agendamentoInicial={cobrando?.id}
        aoFechar={() => setCobrando(null)}
        aoSalvar={() => {
          setCobrando(null);
          lancamentos.recarregar();
        }}
      />
    </div>
  );
}

function CartaoSessao({
  sessao,
  processando,
  registrada,
  cobranca,
  aoEditar,
  aoConcluir,
  aoCancelar,
  aoExcluir,
  aoRegistrar,
  aoCobrar,
}: {
  sessao: Agendamento;
  processando: boolean;
  /** undefined enquanto carrega: sem rotulo errado piscando na tela. */
  registrada: boolean | undefined;
  cobranca: Lancamento | null | undefined;
  aoEditar: () => void;
  aoConcluir: () => void;
  aoCancelar: () => void;
  aoExcluir: () => void;
  aoRegistrar: () => void;
  aoCobrar: () => void;
}) {
  return (
    <li
      className={`session session-cartao${sessao.status === 'CANCELADO' ? ' session-cancelada' : ''}`}
    >
      <div className="session-linha">
        <span className="session-time">
          {formatarHora(sessao.hora)}
          <span className="session-fim">{horaFinal(sessao.hora, sessao.duracao)}</span>
        </span>
        <span className="session-main">
          {/* O nome e o caminho natural para a ficha: nao gasta um botao
              da barra de acoes com "abrir cliente". */}
          <Link to={`/clientes/${sessao.clienteId}`} className="link-nome">
            {sessao.nomeCliente}
          </Link>
          <span className="session-type">
            {sessao.tipoTerapia} · {formatarDuracao(sessao.duracao)}
          </span>
        </span>
        <EtiquetaStatus status={sessao.status} />
      </div>

      {sessao.status === 'AGENDADO' && (
        <div className="session-acoes">
          <button type="button" className="btn btn-secondary btn-sm" onClick={aoEditar} disabled={processando}>
            Editar
          </button>
          {sessaoJaComecou(sessao.data, sessao.hora) ? (
            <button type="button" className="btn btn-secondary btn-sm" onClick={aoConcluir} disabled={processando}>
              {processando ? <span className="spinner" aria-hidden="true" /> : <IconeFeito />}
              Concluir
            </button>
          ) : (
            // Concluir e declarar que a sessao aconteceu: antes do inicio nao e verdade.
            <span className="session-aguarda text-sm muted">
              Concluir a partir de {sessao.data === hojeIso() ? '' : `${formatarDiaMes(sessao.data)}, `}
              {formatarHora(sessao.hora)}
            </span>
          )}
          {/* Cancelar e excluir sao raras e irreversiveis: ficam no menu,
              fora do caminho do clique do dia a dia — e pedem confirmacao. */}
          <MenuAcoes
            rotulo={`Mais ações da sessão de ${sessao.nomeCliente}`}
            acoes={[
              { rotulo: 'Cancelar sessão', aoEscolher: aoCancelar },
              { rotulo: 'Excluir agendamento', aoEscolher: aoExcluir, destrutiva: true },
            ]}
          />
        </div>
      )}

      {sessao.status === 'CONCLUIDO' && (
        <div className="session-acoes">
          {registrada !== undefined && (
            <button
              type="button"
              className={`btn btn-sm ${registrada ? 'btn-ghost' : 'btn-secondary'}`}
              onClick={aoRegistrar}
            >
              {registrada ? 'Ver prontuário' : 'Registrar prontuário'}
            </button>
          )}
          {cobranca === null && (
            <button type="button" className="btn btn-secondary btn-sm" onClick={aoCobrar}>
              Cobrar
            </button>
          )}
          {cobranca && <EtiquetaPagamento status={cobranca.status} />}
        </div>
      )}
    </li>
  );
}

/**
 * Quais sessoes concluidas do dia ja tem prontuario. Busca os registros por
 * cliente (poucos por dia) — o endpoint por sessao responderia 404 para cada
 * pendente, e pendente e justamente o caso comum aqui.
 */
function useSessoesComProntuario(sessoesDoDia: Agendamento[], versao: number): Set<string> | undefined {
  const concluidas = sessoesDoDia.filter((s) => s.status === 'CONCLUIDO');
  const clientes = [...new Set(concluidas.map((s) => s.clienteId))].sort().join(',');
  const chave = `${clientes}#${versao}`;
  const [resultado, setResultado] = useState<{ chave: string; ids: Set<string> } | null>(null);

  useEffect(() => {
    if (!clientes) return;
    const controller = new AbortController();
    Promise.all(
      clientes
        .split(',')
        .map((id) => api.get<Prontuario[]>(`/api/clientes/${id}/prontuarios`, controller.signal)),
    )
      .then((listas) => setResultado({ chave, ids: new Set(listas.flat().map((p) => p.agendamentoId)) }))
      .catch(() => {
        /* Sem o estado, o botao simplesmente nao aparece; o resto da agenda segue. */
      });
    return () => controller.abort();
  }, [clientes, chave]);

  if (!clientes) return new Set();
  return resultado?.chave === chave ? resultado.ids : undefined;
}

function primeiroNome(nome: string): string {
  return nome.split(' ')[0];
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
