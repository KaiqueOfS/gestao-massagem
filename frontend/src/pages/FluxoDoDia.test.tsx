import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProvedorDeAvisos } from '../components/Toast';
import { hojeIso } from '../lib/format';
import { AgendaPage } from './AgendaPage';
import { DashboardPage } from './DashboardPage';

/**
 * O ciclo diario da terapeuta: atender, concluir, registrar e cobrar. Estes
 * casos protegem as pontes entre as telas — e as travas contra o clique
 * irreversivel por engano.
 */

const HOJE = hojeIso();

const AGENDADA = {
  id: 'a1',
  clienteId: 'c1',
  nomeCliente: 'Claudia Mendes',
  data: HOJE,
  hora: '09:00:00',
  duracao: 60,
  tipoTerapia: 'Liberação miofascial',
  status: 'AGENDADO',
};

const CONCLUIDA = {
  ...AGENDADA,
  id: 'a2',
  clienteId: 'c2',
  nomeCliente: 'Sara Oliveira',
  hora: '14:00:00',
  status: 'CONCLUIDO',
};

describe('fluxo do dia', () => {
  let chamadas: { metodo: string; caminho: string }[] = [];

  beforeEach(() => {
    chamadas = [];
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
    );
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        const { pathname } = new URL(url, 'http://localhost');
        chamadas.push({ metodo: init?.method ?? 'GET', caminho: pathname });
        const responder = (corpo: unknown, status = 200) =>
          new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } });

        if (pathname === '/api/agendamentos') return responder([AGENDADA, CONCLUIDA]);
        if (pathname === '/api/lancamentos') return responder([]);
        if (pathname.endsWith('/prontuarios')) return responder([]);
        if (pathname === '/api/ia/status') return responder({ disponivel: false, motivo: null });
        if (pathname === '/api/dashboard')
          return responder({
            hoje: HOJE,
            sessoesDeHoje: [AGENDADA, CONCLUIDA],
            proximosAtendimentos: [],
            clientesAtivos: 2,
            sessoesConcluidasNaSemana: 1,
            sessoesAgendadasNaSemana: 1,
            prontuariosPendentes: 1,
            sessoesSemProntuario: [CONCLUIDA],
          });
        if (pathname === '/api/faturamento/resumo')
          return responder({ recebido: 0, aReceber: 180, sessoesPagas: 0, sessoesPendentes: 1 });
        if (init?.method === 'PATCH') return responder({ ...AGENDADA, status: 'CANCELADO' });
        return responder({ message: 'não mapeado' }, 404);
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  function montar(pagina: JSX.Element) {
    render(
      <MemoryRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <ProvedorDeAvisos>{pagina}</ProvedorDeAvisos>
      </MemoryRouter>,
    );
  }

  it('cancelar sessao pede confirmacao antes de enviar qualquer coisa', async () => {
    montar(<AgendaPage />);
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /mais ações da sessão de claudia/i }));
    await usuario.click(screen.getByRole('menuitem', { name: 'Cancelar sessão' }));

    const dialogo = await screen.findByRole('dialog', { name: 'Cancelar sessão' });
    expect(chamadas.some((c) => c.metodo === 'PATCH')).toBe(false);

    await usuario.click(within(dialogo).getByRole('button', { name: 'Cancelar sessão' }));
    await waitFor(() => expect(chamadas.filter((c) => c.metodo === 'PATCH')).toHaveLength(1));
  });

  it('voltar da confirmacao nao cancela nada', async () => {
    montar(<AgendaPage />);
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /mais ações da sessão de claudia/i }));
    await usuario.click(screen.getByRole('menuitem', { name: 'Cancelar sessão' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Voltar' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(chamadas.some((c) => c.metodo === 'PATCH')).toBe(false);
  });

  it('sessao concluida oferece os proximos passos: registrar e cobrar', async () => {
    montar(<AgendaPage />);

    expect(await screen.findByRole('button', { name: 'Registrar prontuário' })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Cobrar' })).toBeInTheDocument();
  });

  it('pendencia de prontuario no dashboard abre o registro direto', async () => {
    montar(<DashboardPage />);
    const usuario = userEvent.setup();

    const pendencias = await screen.findByRole('region', { name: 'Pendências' });
    await usuario.click(within(pendencias).getByRole('button', { name: /sara oliveira/i }));

    expect(await screen.findByRole('dialog', { name: 'Registrar prontuário' })).toBeInTheDocument();
    // A terapia marcada na agenda ja vem preenchida no registro novo.
    expect(await screen.findByDisplayValue('Liberação miofascial')).toBeInTheDocument();
  });
});
