import { render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProvedorDeAvisos } from '../components/Toast';
import { violacoesDeAcessibilidade } from '../test/axe';
import { ClienteDetalhePage } from './ClienteDetalhePage';
import { FaturamentoPage } from './FaturamentoPage';

const responder = (corpo: unknown, status = 200) =>
  new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } });

function sessao() {
  localStorage.setItem(
    'terapia.sessao',
    JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
  );
}

describe('FaturamentoPage: competencia e data de pagamento', () => {
  const PAGO = {
    id: 'l1',
    agendamentoId: 'a1',
    clienteId: 'c1',
    nomeCliente: 'Marina Albuquerque',
    tipoTerapia: 'Massagem relaxante',
    pacoteId: null,
    posicaoNoPacote: null,
    valor: 250,
    formaPagamento: 'PIX',
    status: 'PAGO',
    tipo: 'AVULSO',
    data: '2026-01-20',
    pagoEm: '2026-03-02',
  };
  const PENDENTE = { ...PAGO, id: 'l2', nomeCliente: 'Joao Pedro', status: 'PENDENTE', pagoEm: null };
  const PAGO_ANTIGO = { ...PAGO, id: 'l3', nomeCliente: 'Carlos Antigo', pagoEm: null };

  beforeEach(() => {
    sessao();
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => {
        const { pathname } = new URL(url, 'http://localhost');
        if (pathname === '/api/faturamento/resumo')
          return responder({
            mes: '2026-01',
            recebido: 500,
            sessoesPagas: 2,
            aReceber: 250,
            sessoesPendentes: 1,
            pacotesAtivos: 0,
            sessoesRealizadas: 3,
            pacotesEmAndamento: [],
          });
        if (pathname === '/api/lancamentos') return responder([PAGO, PENDENTE, PAGO_ANTIGO]);
        if (pathname === '/api/agendamentos') return responder([]);
        return responder({ message: 'não mapeado' }, 404);
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  function montar() {
    return render(
      <MemoryRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <ProvedorDeAvisos>
          <FaturamentoPage />
        </ProvedorDeAvisos>
      </MemoryRouter>,
    );
  }

  it('explica na tela que os valores seguem o mes da sessao, nao o do pagamento', async () => {
    montar();
    expect(await screen.findByText(/seguem o mês da sessão, não o do pagamento/)).toBeInTheDocument();
  });

  it('mostra quando foi marcado como pago; pago antigo (sem data) nao inventa uma', async () => {
    montar();

    const marina = (await screen.findByText('Marina Albuquerque')).closest('tr')!;
    expect(within(marina).getByText(/Pago em 02\/03\/2026/)).toBeInTheDocument();

    const antigo = (await screen.findByText('Carlos Antigo')).closest('tr')!;
    expect(within(antigo).getByText('Pago')).toBeInTheDocument();
    expect(within(antigo).queryByText(/Pago em/)).not.toBeInTheDocument();

    const joao = (await screen.findByText('Joao Pedro')).closest('tr')!;
    expect(within(joao).queryByText(/Pago em/)).not.toBeInTheDocument();
  });

  it('acessibilidade: tela de faturamento sem violacoes WCAG detectaveis', async () => {
    const { container } = montar();
    await screen.findByText('Marina Albuquerque');
    expect(await violacoesDeAcessibilidade(container)).toEqual([]);
  });
});

describe('ClienteDetalhePage: carregamento', () => {
  let liberar: () => void = () => {};

  beforeEach(() => {
    sessao();
    const travada = new Promise<void>((resolve) => {
      liberar = resolve;
    });
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => {
        const { pathname } = new URL(url, 'http://localhost');
        if (pathname === '/api/clientes/c1') {
          await travada;
          return responder({
            id: 'c1',
            nome: 'Marina Albuquerque',
            dataNascimento: null,
            telefone: null,
            email: null,
            sexo: null,
            profissao: null,
            queixaPrincipal: null,
            condicoesSaude: null,
            medicamentos: null,
            observacoes: null,
            tipoAtendimento: 'AVULSO',
            ativo: true,
            versao: 0,
            createdAt: '2026-01-01T10:00:00',
          });
        }
        if (pathname === '/api/ia/status') return responder({ disponivel: false, motivo: null });
        return responder([]);
      }),
    );
  });

  afterEach(() => {
    liberar();
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  function montar() {
    return render(
      <MemoryRouter initialEntries={['/clientes/c1']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <ProvedorDeAvisos>
          <Routes>
            <Route path="/clientes/:id" element={<ClienteDetalhePage />} />
          </Routes>
        </ProvedorDeAvisos>
      </MemoryRouter>,
    );
  }

  it('mostra o esqueleto da ficha (e o caminho de volta), nao um spinner solto', async () => {
    const { container } = montar();

    expect(await screen.findByRole('link', { name: /Clientes/ })).toBeInTheDocument();
    expect(container.querySelector('.ficha-esqueleto')).not.toBeNull();
    expect(container.querySelector('.state .spinner')).toBeNull();
    // Leitor de tela continua sabendo o que esta acontecendo.
    expect(screen.getByRole('status', { name: '' })).toHaveTextContent(/Carregando ficha do cliente/);
  });

  it('quando os dados chegam, o esqueleto some e a ficha aparece', async () => {
    const { container } = montar();
    await screen.findByRole('link', { name: /Clientes/ });

    liberar();

    expect(await screen.findByRole('heading', { name: 'Marina Albuquerque' })).toBeInTheDocument();
    await waitFor(() => expect(container.querySelector('.ficha-esqueleto')).toBeNull());
  });

  it('acessibilidade: o estado de carregamento nao tem violacoes WCAG detectaveis', async () => {
    const { container } = montar();
    await screen.findByRole('link', { name: /Clientes/ });
    expect(await violacoesDeAcessibilidade(container)).toEqual([]);
  });
});
