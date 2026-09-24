import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';

/**
 * Fluxo de navegacao e autenticacao: rota protegida sem sessao volta ao
 * login, credencial errada mostra o erro do servidor, e login valido leva ao
 * dashboard.
 */
describe('navegacao e autenticacao', () => {
  const rotas = new Map<string, () => Response>();

  function json(corpo: unknown, status = 200) {
    return new Response(JSON.stringify(corpo), {
      status,
      headers: { 'Content-Type': 'application/json' },
    });
  }

  beforeEach(() => {
    rotas.clear();
    localStorage.clear();

    rotas.set('/api/dashboard', () =>
      json({
        hoje: '2026-08-15',
        sessoesDeHoje: [],
        proximosAtendimentos: [],
        clientesAtivos: 0,
        sessoesConcluidasNaSemana: 0,
        sessoesAgendadasNaSemana: 0,
        prontuariosPendentes: 0,
        sessoesSemProntuario: [],
      }),
    );

    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => {
        const caminho = new URL(url, 'http://localhost').pathname;
        const gerar = rotas.get(caminho);
        return gerar ? gerar() : json({ message: 'nao mapeado' }, 404);
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  it('rota protegida sem sessao redireciona para o login', async () => {
    render(
      <MemoryRouter initialEntries={['/faturamento']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );

    expect(await screen.findByRole('heading', { name: /entrar na sua conta/i })).toBeInTheDocument();
  });

  it('credencial invalida mostra a mensagem do servidor sem revelar se o email existe', async () => {
    rotas.set('/api/auth/login', () =>
      json({ status: 401, error: 'CREDENCIAIS_INVALIDAS', message: 'E-mail ou senha inválidos.' }, 401),
    );

    render(
      <MemoryRouter initialEntries={['/login']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );

    const usuario = userEvent.setup();
    await usuario.type(screen.getByLabelText(/e-mail/i), 'terapeuta@teste.com');
    await usuario.type(screen.getByLabelText(/senha/i), 'errada');
    await usuario.click(screen.getByRole('button', { name: /entrar/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou senha inválidos.');
    // Continua na tela de login.
    expect(screen.getByRole('heading', { name: /entrar na sua conta/i })).toBeInTheDocument();
  });

  it('bloqueio por tentativas mostra a mensagem de espera', async () => {
    rotas.set('/api/auth/login', () =>
      json(
        {
          status: 429,
          error: 'MUITAS_TENTATIVAS',
          message: 'Muitas tentativas de login. Tente novamente em 15 minuto(s).',
        },
        429,
      ),
    );

    render(
      <MemoryRouter initialEntries={['/login']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );

    const usuario = userEvent.setup();
    await usuario.type(screen.getByLabelText(/e-mail/i), 'terapeuta@teste.com');
    await usuario.type(screen.getByLabelText(/senha/i), 'errada');
    await usuario.click(screen.getByRole('button', { name: /entrar/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/muitas tentativas/i);
  });

  it('login valido leva ao dashboard com a navegacao principal', async () => {
    rotas.set('/api/auth/login', () =>
      json({
        accessToken: 'token',
        refreshToken: 'refresh',
        nome: 'Ana Terapeuta',
        email: 'terapeuta@teste.com',
      }),
    );

    render(
      <MemoryRouter initialEntries={['/login']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );

    const usuario = userEvent.setup();
    await usuario.type(screen.getByLabelText(/e-mail/i), 'terapeuta@teste.com');
    await usuario.type(screen.getByLabelText(/senha/i), 'senhaSegura123');
    await usuario.click(screen.getByRole('button', { name: /entrar/i }));

    await waitFor(() => {
      expect(screen.getByRole('navigation', { name: /navegação principal/i })).toBeInTheDocument();
    });
    expect(screen.getByRole('link', { name: 'Agenda' })).toBeInTheDocument();
    expect(screen.getByText('Ana Terapeuta')).toBeInTheDocument();
  });

  it('dashboard vazio mostra estado vazio, nao tela parada', async () => {
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({
        accessToken: 'token',
        refreshToken: 'refresh',
        nome: 'Ana',
        email: 'e@e.com',
      }),
    );

    render(
      <MemoryRouter initialEntries={['/']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );

    expect(await screen.findByText(/nenhuma sessão hoje/i)).toBeInTheDocument();
    expect(screen.getByText(/nada agendado adiante/i)).toBeInTheDocument();
  });

  /**
   * Sessao encerrada no servidor (logout em outra aba, ou token invalidado).
   * A aplicacao nao pode ficar presa numa tela de erro: precisa limpar a
   * sessao local e voltar ao login.
   */
  it('sessao invalidada no servidor devolve a terapeuta ao login', async () => {
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({
        accessToken: 'token-morto',
        refreshToken: 'refresh-morto',
        nome: 'Ana',
        email: 'e@e.com',
      }),
    );
    // Tanto a requisicao quanto a renovacao falham: a sessao acabou de vez.
    rotas.set('/api/dashboard', () => json({ message: 'nao autenticado' }, 401));
    rotas.set('/api/auth/refresh', () => json({ message: 'refresh revogado' }, 401));

    render(
      <MemoryRouter initialEntries={['/']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );

    expect(await screen.findByRole('heading', { name: /entrar na sua conta/i })).toBeInTheDocument();
    expect(localStorage.getItem('terapia.sessao')).toBeNull();
  });

  it('erro de carregamento oferece nova tentativa', async () => {
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({
        accessToken: 'token',
        refreshToken: 'refresh',
        nome: 'Ana',
        email: 'e@e.com',
      }),
    );
    rotas.set('/api/dashboard', () =>
      json({ status: 500, error: 'ERRO_INTERNO', message: 'Ocorreu um erro inesperado.' }, 500),
    );

    render(
      <MemoryRouter initialEntries={['/']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );

    expect(await screen.findByText(/não foi possível carregar/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /tentar novamente/i })).toBeInTheDocument();
  });

  function entrarNoDashboard() {
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 'token', refreshToken: 'refresh', nome: 'Ana', email: 'e@e.com' }),
    );
    render(
      <MemoryRouter initialEntries={['/']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );
  }

  it('menu lateral recolhe e expande pelo botao, e lembra a escolha', async () => {
    entrarNoDashboard();
    const usuario = userEvent.setup();

    const botao = await screen.findByRole('button', { name: 'Recolher menu lateral' });
    expect(botao).toHaveAttribute('aria-expanded', 'true');
    expect(botao).toHaveAttribute('aria-controls', 'navegacao-principal');

    await usuario.click(botao);

    expect(botao).toHaveAccessibleName('Expandir menu lateral');
    expect(botao).toHaveAttribute('aria-expanded', 'false');
    expect(localStorage.getItem('terapia.sidebar-recolhida')).toBe('1');
    // Recolhido, o texto so fica invisivel: o link continua com nome.
    expect(screen.getByRole('link', { name: 'Agenda' })).toHaveAttribute('title', 'Agenda');

    await usuario.click(botao);

    expect(botao).toHaveAttribute('aria-expanded', 'true');
    expect(localStorage.getItem('terapia.sidebar-recolhida')).toBeNull();
    expect(screen.getByRole('link', { name: 'Agenda' })).not.toHaveAttribute('title');
  });

  it('menu lateral alterna pelo teclado, com Enter e com Espaco', async () => {
    entrarNoDashboard();
    const usuario = userEvent.setup();
    const botao = await screen.findByRole('button', { name: 'Recolher menu lateral' });

    botao.focus();
    await usuario.keyboard('{Enter}');
    expect(botao).toHaveAttribute('aria-expanded', 'false');

    await usuario.keyboard(' ');
    expect(botao).toHaveAttribute('aria-expanded', 'true');
  });

  it('menu recolhido salvo abre recolhido e a navegacao continua funcionando', async () => {
    localStorage.setItem('terapia.sidebar-recolhida', '1');
    entrarNoDashboard();
    const usuario = userEvent.setup();

    const botao = await screen.findByRole('button', { name: 'Expandir menu lateral' });
    expect(botao).toHaveAttribute('aria-expanded', 'false');

    await usuario.click(screen.getByRole('link', { name: 'Clientes' }));

    await waitFor(() => {
      expect(screen.getByRole('link', { name: 'Clientes' })).toHaveAttribute('aria-current', 'page');
    });
    // Trocar de pagina nao reabre o menu.
    expect(screen.getByRole('button', { name: 'Expandir menu lateral' })).toBeInTheDocument();
  });
});

/**
 * Contrato do logout com o backend: POST /api/auth/logout exige o access
 * token (SecurityConfig). A auditoria encontrou o frontend chamando a rota
 * como publica, sem Authorization — o servidor respondia 401, o erro era
 * engolido e a sessao seguia renovavel por ate 7 dias depois de "Sair".
 */
describe('logout', () => {
  interface Chamada {
    caminho: string;
    metodo: string;
    autorizacao: string | undefined;
  }

  const DASHBOARD_VAZIO = {
    hoje: '2026-08-15',
    sessoesDeHoje: [],
    proximosAtendimentos: [],
    clientesAtivos: 0,
    sessoesConcluidasNaSemana: 0,
    sessoesAgendadasNaSemana: 0,
    prontuariosPendentes: 0,
    sessoesSemProntuario: [],
  };

  let chamadas: Chamada[];

  function json(corpo: unknown, status = 200) {
    return new Response(JSON.stringify(corpo), {
      status,
      headers: { 'Content-Type': 'application/json' },
    });
  }

  function simularServidor(logout: (chamada: Chamada) => Response | Promise<Response>) {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        const headers = (init?.headers ?? {}) as Record<string, string>;
        const chamada: Chamada = {
          caminho: new URL(url, 'http://localhost').pathname,
          metodo: init?.method ?? 'GET',
          autorizacao: headers.Authorization,
        };
        chamadas.push(chamada);
        if (chamada.caminho === '/api/dashboard') return json(DASHBOARD_VAZIO);
        if (chamada.caminho === '/api/auth/logout') return logout(chamada);
        if (chamada.caminho === '/api/auth/refresh') {
          return json({ accessToken: 'token-renovado', refreshToken: 'refresh-renovado' });
        }
        return json({ message: 'nao mapeado' }, 404);
      }),
    );
  }

  async function sairDoDashboard() {
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 'token', refreshToken: 'refresh', nome: 'Ana', email: 'e@e.com' }),
    );
    render(
      <MemoryRouter initialEntries={['/']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <App />
      </MemoryRouter>,
    );
    const usuario = userEvent.setup();
    await usuario.click(await screen.findByRole('button', { name: /sair/i }));
    expect(await screen.findByRole('heading', { name: /entrar na sua conta/i })).toBeInTheDocument();
  }

  const logouts = () => chamadas.filter((c) => c.caminho === '/api/auth/logout');

  beforeEach(() => {
    chamadas = [];
    localStorage.clear();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  it('revoga a sessao no servidor enviando o access token', async () => {
    simularServidor(() => new Response(null, { status: 204 }));

    await sairDoDashboard();

    expect(logouts()).toEqual([
      { caminho: '/api/auth/logout', metodo: 'POST', autorizacao: 'Bearer token' },
    ]);
    expect(localStorage.getItem('terapia.sessao')).toBeNull();
  });

  it('com o access token vencido, renova e entao revoga com o token novo', async () => {
    simularServidor((chamada) =>
      chamada.autorizacao === 'Bearer token-renovado'
        ? new Response(null, { status: 204 })
        : json({ error: 'NAO_AUTENTICADO' }, 401),
    );

    await sairDoDashboard();

    expect(logouts().map((c) => c.autorizacao)).toEqual(['Bearer token', 'Bearer token-renovado']);
    expect(localStorage.getItem('terapia.sessao')).toBeNull();
  });

  it('servidor fora do ar nao impede de sair: a sessao local e encerrada', async () => {
    simularServidor(() => {
      throw new TypeError('Failed to fetch');
    });

    await sairDoDashboard();

    expect(logouts()).toHaveLength(1);
    expect(localStorage.getItem('terapia.sessao')).toBeNull();
  });
});
