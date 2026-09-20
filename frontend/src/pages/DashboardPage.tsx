import { useCallback, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Conteudo, EsqueletoLista, Vazio } from '../components/Estados';
import { api } from '../lib/api';
import {
  capitalizar,
  dataRelativa,
  dataRelativaCurta,
  diaDaSemana,
  formatarDiaMes,
  formatarDuracao,
  formatarHora,
  formatarMoeda,
  horaFinal,
  paraMesIso,
} from '../lib/format';
import type { Agendamento, Dashboard, ResumoFinanceiro } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { EditorProntuario } from './partes/EditorProntuario';
import { EtiquetaStatus } from './partes/EtiquetaStatus';

/**
 * Dashboard: a central de trabalho do dia, nao uma vitrine de metricas.
 *
 * Responde, nesta ordem: o que acontece hoje, o que ficou pendente (registro
 * clinico e dinheiro a receber) e o que vem depois. Cada pendencia leva
 * direto a acao — o prontuario abre aqui mesmo, sem atravessar tres telas.
 */
export function DashboardPage() {
  const buscar = useCallback((sinal: AbortSignal) => api.get<Dashboard>('/api/dashboard', sinal), []);
  const { dados, carregando, erro, recarregar } = useRecurso(buscar, []);

  const mes = paraMesIso(new Date());
  const buscarResumo = useCallback(
    (sinal: AbortSignal) => api.get<ResumoFinanceiro>(`/api/faturamento/resumo?mes=${mes}`, sinal),
    [mes],
  );
  const resumo = useRecurso(buscarResumo, [mes]);

  const [registrando, setRegistrando] = useState<Agendamento | null>(null);

  return (
    <div className="page">
      <header className="page-header">
        <div>
          <h1 className="page-title">
            {dados ? (
              <>
                <em>{capitalizar(diaDaSemana(dados.hoje))}</em>, {formatarDiaMes(dados.hoje)}
              </>
            ) : (
              'Hoje'
            )}
          </h1>
          {dados && <p className="page-subtitle">{resumoDoDia(dados)}</p>}
        </div>
      </header>

      <Conteudo
        carregando={carregando}
        erro={erro}
        dados={dados}
        recarregar={recarregar}
        esqueleto={<EsqueletoLista linhas={4} />}
      >
        {(d) => (
          <div className="painel-do-dia">
              <section className="card painel-hoje" aria-labelledby="titulo-hoje">
                <div className="card-header">
                  <h2 className="card-title" id="titulo-hoje">
                    Sessões de hoje
                  </h2>
                  <Link to="/agenda" className="btn btn-secondary btn-sm">
                    Abrir agenda
                  </Link>
                </div>
                {d.sessoesDeHoje.length === 0 ? (
                  <Vazio
                    titulo="Nenhuma sessão hoje"
                    texto="Seu dia está livre. O que você marcar na agenda aparece aqui."
                  />
                ) : (
                  <ol className="linha-do-dia">
                    {d.sessoesDeHoje.map((sessao) => (
                      <LinhaSessao key={sessao.id} sessao={sessao} />
                    ))}
                  </ol>
                )}
              </section>

              <section className="card painel-proximos" aria-labelledby="titulo-proximos">
                <div className="card-header">
                  <h2 className="card-title" id="titulo-proximos">
                    Próximos atendimentos
                  </h2>
                </div>
                {d.proximosAtendimentos.length === 0 ? (
                  <Vazio
                    titulo="Nada agendado adiante"
                    texto="Quando você marcar novas sessões, as próximas aparecem aqui."
                  />
                ) : (
                  <div className="list">
                    {d.proximosAtendimentos.map((sessao) => (
                      <ItemProximo key={sessao.id} sessao={sessao} hoje={d.hoje} />
                    ))}
                  </div>
                )}
              </section>

            <section className="card pendencias painel-pendencias" aria-labelledby="titulo-pendencias">
              <div className="card-header">
                <h2 className="card-title" id="titulo-pendencias">
                  Pendências
                </h2>
              </div>

              <div className="pendencias-grupo">
                <h3 className="pendencias-titulo">
                  Prontuários a registrar
                  {d.prontuariosPendentes > 0 && <span className="contador">{d.prontuariosPendentes}</span>}
                </h3>
                {d.sessoesSemProntuario.length === 0 ? (
                  <p className="text-sm muted">Todas as sessões concluídas estão registradas.</p>
                ) : (
                  <ul className="pendencias-lista">
                    {d.sessoesSemProntuario.map((sessao) => (
                      <li key={sessao.id}>
                        <button type="button" className="pendencia" onClick={() => setRegistrando(sessao)}>
                          <span className="pendencia-texto">
                            <span className="pendencia-nome">{sessao.nomeCliente}</span>
                            <span className="pendencia-meta">
                              {dataRelativa(sessao.data, d.hoje)} · {formatarHora(sessao.hora)}
                            </span>
                          </span>
                          <span className="pendencia-acao">Registrar</span>
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
                {d.prontuariosPendentes > d.sessoesSemProntuario.length && (
                  <p className="text-sm muted">
                    e mais {d.prontuariosPendentes - d.sessoesSemProntuario.length} na ficha de cada cliente.
                  </p>
                )}
              </div>

              <div className="pendencias-grupo">
                <h3 className="pendencias-titulo">Financeiro do mês</h3>
                {resumo.dados ? (
                  <dl className="financeiro-curto">
                    <div>
                      <dt>A receber</dt>
                      <dd className={resumo.dados.aReceber > 0 ? 'valor-atencao' : undefined}>
                        {formatarMoeda(resumo.dados.aReceber)}
                      </dd>
                    </div>
                    <div>
                      <dt>Recebido</dt>
                      <dd>{formatarMoeda(resumo.dados.recebido)}</dd>
                    </div>
                  </dl>
                ) : resumo.erro ? (
                  <p className="text-sm muted">Não foi possível carregar o resumo financeiro.</p>
                ) : (
                  <div className="skeleton" style={{ height: 40 }} aria-hidden="true" />
                )}
                <Link to="/faturamento" className="link-seta">
                  Ver faturamento
                </Link>
              </div>

              <p className="pendencias-rodape text-sm muted">
                Esta semana: {d.sessoesConcluidasNaSemana}{' '}
                {d.sessoesConcluidasNaSemana === 1 ? 'concluída' : 'concluídas'} ·{' '}
                {d.sessoesAgendadasNaSemana} {d.sessoesAgendadasNaSemana === 1 ? 'agendada' : 'agendadas'} ·{' '}
                <Link to="/clientes">
                  {d.clientesAtivos} {d.clientesAtivos === 1 ? 'cliente ativo' : 'clientes ativos'}
                </Link>
              </p>
            </section>
          </div>
        )}
      </Conteudo>

      {registrando && (
        <EditorProntuario
          aberto
          sessao={registrando}
          aoFechar={() => setRegistrando(null)}
          aoSalvar={() => {
            setRegistrando(null);
            recarregar();
          }}
        />
      )}
    </div>
  );
}

/** Uma frase no lugar de quatro cartoes: o dia em uma leitura. */
function resumoDoDia(d: Dashboard): string {
  const total = d.sessoesDeHoje.filter((s) => s.status !== 'CANCELADO').length;
  const aAtender = d.sessoesDeHoje.filter((s) => s.status === 'AGENDADO').length;
  if (total === 0) return 'Nenhuma sessão marcada para hoje.';
  const sessoes = `${total} ${total === 1 ? 'sessão' : 'sessões'} hoje`;
  if (aAtender === 0) return `${sessoes} · todas atendidas`;
  return `${sessoes} · ${aAtender} ainda por atender`;
}

function LinhaSessao({ sessao }: { sessao: Agendamento }) {
  const navegar = useNavigate();
  return (
    <li>
      <button
        type="button"
        className={`session${sessao.status === 'CANCELADO' ? ' session-cancelada' : ''}`}
        onClick={() => navegar(`/clientes/${sessao.clienteId}`)}
      >
        <span className="session-time">
          {formatarHora(sessao.hora)}
          <span className="session-fim">{horaFinal(sessao.hora, sessao.duracao)}</span>
        </span>
        <span className="session-main">
          <span className="session-name">{sessao.nomeCliente}</span>
          <span className="session-type">
            {sessao.tipoTerapia} · {formatarDuracao(sessao.duracao)}
          </span>
        </span>
        <EtiquetaStatus status={sessao.status} />
      </button>
    </li>
  );
}

function ItemProximo({ sessao, hoje }: { sessao: Agendamento; hoje: string }) {
  const navegar = useNavigate();
  return (
    <button type="button" className="list-item" onClick={() => navegar(`/clientes/${sessao.clienteId}`)}>
      <span className="list-item-quando">
        <span className="list-item-quando-dia">{dataRelativaCurta(sessao.data, hoje)}</span>
        <span className="list-item-quando-hora">{formatarHora(sessao.hora)}</span>
      </span>
      <span className="list-item-main">
        <span className="list-item-title">{sessao.nomeCliente}</span>
        <span className="list-item-meta">{sessao.tipoTerapia}</span>
      </span>
    </button>
  );
}
