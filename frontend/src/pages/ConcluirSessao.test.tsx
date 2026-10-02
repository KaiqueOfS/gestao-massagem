import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProvedorDeAvisos } from '../components/Toast';
import { violacoesDeAcessibilidade } from '../test/axe';
import { AgendaPage } from './AgendaPage';

/**
 * Agenda -> Concluir -> Prontuario.
 *
 * Concluir e irreversivel (a sessao nao volta para "Agendada" nem pode ser
 * excluida) e e a declaracao de que ela aconteceu. Por isso: so depois do
 * horario de inicio, e sempre com confirmacao que explica a consequencia.
 *
 * O relogio e fixo (10:00 de 10/03/2026), para o resultado nao depender da hora
 * em que a suite roda.
 */

const HOJE = '2026-03-10';

const JA_COMECOU = {
  id: 'a1',
  clienteId: 'c1',
  nomeCliente: 'Marina Albuquerque',
  data: HOJE,
  hora: '09:00:00',
  duracao: 60,
  tipoTerapia: 'Massagem relaxante',
  status: 'AGENDADO',
};

const FUTURA = {
  ...JA_COMECOU,
  id: 'a2',
  clienteId: 'c2',
  nomeCliente: 'Joao Pedro',
  hora: '15:00:00',
};

describe('concluir sessao', () => {
  let chamadas: { metodo: string; caminho: string; corpo?: string }[] = [];
  let respostaDoPatch: () => Response;

  const responder = (corpo: unknown, status = 200) =>
    new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } });

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 2, 10, 10, 0, 0));

    chamadas = [];
    respostaDoPatch = () => responder({ ...JA_COMECOU, status: 'CONCLUIDO' });
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
    );
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        const { pathname } = new URL(url, 'http://localhost');
        chamadas.push({ metodo: init?.method ?? 'GET', caminho: pathname, corpo: init?.body as string | undefined });

        if (init?.method === 'PATCH') return respostaDoPatch();
        if (pathname === '/api/agendamentos') return responder([JA_COMECOU, FUTURA]);
        if (pathname === '/api/lancamentos') return responder([]);
        if (pathname.endsWith('/prontuarios')) return responder([]);
        if (pathname === '/api/ia/status') return responder({ disponivel: false, motivo: null });
        return responder({ message: 'não mapeado' }, 404);
      }),
    );
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  function montar() {
    return render(
      <MemoryRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <ProvedorDeAvisos>
          <AgendaPage />
        </ProvedorDeAvisos>
      </MemoryRouter>,
    );
  }

  const patches = () => chamadas.filter((c) => c.metodo === 'PATCH');

  it('sessao que ja comecou oferece Concluir; a que nao comecou, nao', async () => {
    montar();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('li')!;
    const joao = (await screen.findByText('Joao Pedro')).closest('li')!;

    expect(within(marina).getByRole('button', { name: 'Concluir' })).toBeInTheDocument();
    expect(within(joao).queryByRole('button', { name: 'Concluir' })).not.toBeInTheDocument();
    // Em vez de um botao que sera recusado, a tela diz quando ele passa a existir.
    expect(within(joao).getByText(/Concluir a partir de 15:00/)).toBeInTheDocument();
  });

  it('Concluir pede confirmacao e explica a consequencia, sem enviar nada antes', async () => {
    montar();
    const usuario = userEvent.setup();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('li')!;
    await usuario.click(within(marina).getByRole('button', { name: 'Concluir' }));

    const dialogo = await screen.findByRole('dialog', { name: 'Concluir esta sessão?' });
    expect(dialogo).toHaveTextContent(/não volta para "Agendada"/);
    expect(dialogo).toHaveTextContent(/nem pode ser excluída/);
    expect(patches()).toHaveLength(0);
  });

  it('Voltar e Escape na confirmacao nao concluem nada', async () => {
    montar();
    const usuario = userEvent.setup();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('li')!;
    await usuario.click(within(marina).getByRole('button', { name: 'Concluir' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Voltar' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await usuario.click(within(marina).getByRole('button', { name: 'Concluir' }));
    await screen.findByRole('dialog');
    await usuario.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    expect(patches()).toHaveLength(0);
  });

  it('o foco da confirmacao abre em Voltar: Enter por reflexo nao conclui', async () => {
    montar();
    const usuario = userEvent.setup();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('li')!;
    await usuario.click(within(marina).getByRole('button', { name: 'Concluir' }));

    const dialogo = await screen.findByRole('dialog');
    await waitFor(() => expect(within(dialogo).getByRole('button', { name: 'Voltar' })).toHaveFocus());
  });

  it('confirmar conclui, avisa e oferece registrar o prontuario, que abre o editor', async () => {
    montar();
    const usuario = userEvent.setup();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('li')!;
    await usuario.click(within(marina).getByRole('button', { name: 'Concluir' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Concluir sessão' }));

    await waitFor(() => expect(patches()).toHaveLength(1));
    expect(patches()[0].caminho).toBe('/api/agendamentos/a1/status');
    expect(JSON.parse(patches()[0].corpo!)).toEqual({ status: 'CONCLUIDO' });

    expect(await screen.findByText(/Sessão de Marina concluída/)).toBeInTheDocument();
    await usuario.click(await screen.findByRole('button', { name: 'Registrar prontuário' }));

    expect(await screen.findByRole('dialog', { name: 'Registrar prontuário' })).toBeInTheDocument();
  });

  it('se o servidor recusar, a confirmacao fecha e o motivo aparece na tela', async () => {
    respostaDoPatch = () =>
      responder(
        { error: 'OPERACAO_INVALIDA', message: 'Esta sessão ainda não começou (10/03/2026 às 15:00).', status: 422 },
        422,
      );
    montar();
    const usuario = userEvent.setup();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('li')!;
    await usuario.click(within(marina).getByRole('button', { name: 'Concluir' }));
    await usuario.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Concluir sessão' }));

    expect(await screen.findByText(/ainda não começou/)).toBeInTheDocument();
    expect(screen.queryByRole('dialog', { name: 'Concluir esta sessão?' })).not.toBeInTheDocument();
  });

  it('clique duplo em "Concluir sessão" envia uma unica requisicao', async () => {
    montar();
    const usuario = userEvent.setup();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('li')!;
    await usuario.click(within(marina).getByRole('button', { name: 'Concluir' }));
    const confirmar = within(await screen.findByRole('dialog')).getByRole('button', { name: 'Concluir sessão' });
    await usuario.dblClick(confirmar);

    await waitFor(() => expect(patches().length).toBeGreaterThanOrEqual(1));
    expect(patches()).toHaveLength(1);
  });

  it('acessibilidade: agenda e confirmacao sem violacoes WCAG detectaveis', async () => {
    const { container } = montar();
    const usuario = userEvent.setup();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('li')!;
    expect(await violacoesDeAcessibilidade(container)).toEqual([]);

    await usuario.click(within(marina).getByRole('button', { name: 'Concluir' }));
    await screen.findByRole('dialog');
    expect(await violacoesDeAcessibilidade(document.body)).toEqual([]);
  });
});
