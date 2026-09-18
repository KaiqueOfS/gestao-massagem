import { useCallback } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Conteudo, EsqueletoLista, Vazio } from '../components/Estados';
import { api } from '../lib/api';
import { diaDaSemana, formatarDiaMes, formatarDuracao, formatarHora, iniciais } from '../lib/format';
import type { Agendamento, Dashboard } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { EtiquetaStatus } from './partes/EtiquetaStatus';

/**
 * Dashboard.
 *
 * Responde a tres perguntas e para por ai: o que acontece hoje, o que vem
 * depois e o que ficou pendente. Cada numero aqui leva a uma acao — nao ha
 * indicador so para preencher espaco.
 */
export function DashboardPage() {
  const buscar = useCallback((sinal: AbortSignal) => api.get<Dashboard>('/api/dashboard', sinal), []);
  const { dados, carregando, erro, recarregar } = useRecurso(buscar, []);

  return (
    <div className="page">
      <header className="page-header">
        <div>
          <p className="eyebrow">{dados ? diaDaSemana(dados.hoje) : 'Hoje'}</p>
          <h1 className="page-title" style={{ marginTop: 'var(--space-2)' }}>
            {dados ? <strong>{formatarDiaMes(dados.hoje)}</strong> : 'Dashboard'}
          </h1>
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
          <>
            <section className="grid-stats" aria-label="Resumo">
              <div className="stat stat-highlight">
                <span className="eyebrow">Sessoes hoje</span>
                <span className="stat-value">{d.sessoesDeHoje.length}</span>
                <span className="stat-sub">
                  {d.sessoesDeHoje.filter((s) => s.status === 'AGENDADO').length} ainda por atender
                </span>
              </div>

              <div className="stat">
                <span className="eyebrow">Clientes ativos</span>
                <span className="stat-value">{d.clientesAtivos}</span>
                <span className="stat-sub">
                  <Link to="/clientes">Ver lista</Link>
                </span>
              </div>

              <div className="stat">
                <span className="eyebrow">Esta semana</span>
                <span className="stat-value">{d.sessoesConcluidasNaSemana}</span>
                <span className="stat-sub">
                  concluidas · {d.sessoesAgendadasNaSemana} agendadas
                </span>
              </div>

              <div className="stat">
                <span className="eyebrow">Prontuarios pendentes</span>
                <span className="stat-value">{d.prontuariosPendentes}</span>
                <span className="stat-sub">
                  {d.prontuariosPendentes === 0
                    ? 'Nenhum registro em aberto'
                    : 'Sessoes concluidas sem registro'}
                </span>
              </div>
            </section>

            <section className="card">
              <div className="card-header">
                <h2 className="card-title">Sessoes de hoje</h2>
                <Link to="/agenda" className="btn btn-secondary btn-sm">
                  Abrir agenda
                </Link>
              </div>
              {d.sessoesDeHoje.length === 0 ? (
                <Vazio
                  titulo="Nenhuma sessao hoje"
                  texto="Seu dia esta livre. Novos agendamentos aparecem aqui automaticamente."
                />
              ) : (
                <div className="stack" style={{ padding: 'var(--space-5)' }}>
                  {d.sessoesDeHoje.map((sessao) => (
                    <LinhaSessao key={sessao.id} sessao={sessao} />
                  ))}
                </div>
              )}
            </section>

            <section className="card">
              <div className="card-header">
                <h2 className="card-title">Proximos atendimentos</h2>
              </div>
              {d.proximosAtendimentos.length === 0 ? (
                <Vazio
                  titulo="Nada agendado adiante"
                  texto="Quando voce marcar novas sessoes, as proximas aparecem aqui."
                />
              ) : (
                <div className="list">
                  {d.proximosAtendimentos.map((sessao) => (
                    <ItemProximo key={sessao.id} sessao={sessao} />
                  ))}
                </div>
              )}
            </section>
          </>
        )}
      </Conteudo>
    </div>
  );
}

function LinhaSessao({ sessao }: { sessao: Agendamento }) {
  const navegar = useNavigate();
  return (
    <button
      type="button"
      className={`session${sessao.status === 'CANCELADO' ? ' session-cancelada' : ''}`}
      onClick={() => navegar(`/clientes/${sessao.clienteId}`)}
    >
      <span className="session-time">{formatarHora(sessao.hora)}</span>
      <span className="session-main">
        <span className="session-name">{sessao.nomeCliente}</span>
        <span className="session-type">
          {sessao.tipoTerapia} · {formatarDuracao(sessao.duracao)}
        </span>
      </span>
      <EtiquetaStatus status={sessao.status} />
    </button>
  );
}

function ItemProximo({ sessao }: { sessao: Agendamento }) {
  const navegar = useNavigate();
  return (
    <button type="button" className="list-item" onClick={() => navegar(`/clientes/${sessao.clienteId}`)}>
      <span className="avatar" aria-hidden="true">
        {iniciais(sessao.nomeCliente)}
      </span>
      <span className="list-item-main">
        <span className="list-item-title">{sessao.nomeCliente}</span>
        <span className="list-item-meta">
          {formatarDiaMes(sessao.data)} · {formatarHora(sessao.hora)} · {sessao.tipoTerapia}
        </span>
      </span>
    </button>
  );
}
