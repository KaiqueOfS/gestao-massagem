import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProvedorDeAvisos } from '../../components/Toast';
import { violacoesDeAcessibilidade } from '../../test/axe';
import { FormularioCliente } from './FormularioCliente';

describe('FormularioCliente: validacao e homonimos', () => {
  let chamadas: { metodo: string; caminho: string; corpo?: string }[] = [];
  let existentes: { id: string; nome: string; ativo: boolean }[] = [];

  const responder = (corpo: unknown, status = 200) =>
    new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } });

  beforeEach(() => {
    chamadas = [];
    existentes = [];
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
    );
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        const { pathname } = new URL(url, 'http://localhost');
        chamadas.push({ metodo: init?.method ?? 'GET', caminho: pathname + new URL(url, 'http://localhost').search, corpo: init?.body as string });
        if (init?.method === 'POST') return responder({ id: 'novo', nome: 'Ana', versao: 0 }, 201);
        if (pathname === '/api/clientes') return responder(existentes);
        return responder({ message: 'não mapeado' }, 404);
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  function montar(aoSalvar = vi.fn()) {
    const r = render(
      <ProvedorDeAvisos>
        <FormularioCliente aberto cliente={null} aoFechar={() => {}} aoSalvar={aoSalvar} />
      </ProvedorDeAvisos>,
    );
    return { ...r, aoSalvar };
  }

  const posts = () => chamadas.filter((c) => c.metodo === 'POST');

  it('telefone invalido mostra o erro no campo e nao envia', async () => {
    const usuario = userEvent.setup();
    montar();

    await usuario.type(screen.getByLabelText(/Nome completo/), 'Ana Souza');
    await usuario.type(screen.getByLabelText(/Telefone/), 'abc');
    await usuario.click(screen.getByRole('button', { name: 'Cadastrar cliente' }));

    expect(await screen.findByText(/Telefone inválido/)).toBeInTheDocument();
    expect(screen.getByLabelText(/Telefone/)).toHaveAttribute('aria-invalid', 'true');
    expect(posts()).toHaveLength(0);
  });

  it('corrigir o telefone limpa o erro e permite enviar', async () => {
    const usuario = userEvent.setup();
    const { aoSalvar } = montar();

    await usuario.type(screen.getByLabelText(/Nome completo/), 'Ana Souza');
    await usuario.type(screen.getByLabelText(/Telefone/), 'abc');
    await usuario.click(screen.getByRole('button', { name: 'Cadastrar cliente' }));
    await screen.findByText(/Telefone inválido/);

    await usuario.clear(screen.getByLabelText(/Telefone/));
    await usuario.type(screen.getByLabelText(/Telefone/), '(11) 98888-1234');
    expect(screen.queryByText(/Telefone inválido/)).not.toBeInTheDocument();
    await usuario.click(screen.getByRole('button', { name: 'Cadastrar cliente' }));

    await waitFor(() => expect(aoSalvar).toHaveBeenCalled());
    expect(JSON.parse(posts()[0].corpo!).telefone).toBe('(11) 98888-1234');
  });

  it('telefone vazio continua sendo permitido', async () => {
    const usuario = userEvent.setup();
    const { aoSalvar } = montar();

    await usuario.type(screen.getByLabelText(/Nome completo/), 'Ana Souza');
    await usuario.click(screen.getByRole('button', { name: 'Cadastrar cliente' }));

    await waitFor(() => expect(aoSalvar).toHaveBeenCalled());
    expect(JSON.parse(posts()[0].corpo!).telefone).toBeNull();
  });

  it('o campo de nascimento nao aceita data futura (max = hoje)', () => {
    montar();
    const campo = screen.getByLabelText(/Data de nascimento/) as HTMLInputElement;
    expect(campo.max).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it('nascimento no futuro digitado a mao e recusado com mensagem', async () => {
    const usuario = userEvent.setup();
    montar();

    await usuario.type(screen.getByLabelText(/Nome completo/), 'Ana Souza');
    // userEvent nao respeita "max"; por isso este e o caso que a validacao precisa pegar.
    const campo = screen.getByLabelText(/Data de nascimento/);
    await usuario.type(campo, '2999-01-01');
    await usuario.click(screen.getByRole('button', { name: 'Cadastrar cliente' }));

    expect(await screen.findByText(/precisa ser anterior a hoje/)).toBeInTheDocument();
    expect(posts()).toHaveLength(0);
  });

  it('homonimo: avisa ao sair do campo, nao bloqueia o cadastro', async () => {
    existentes = [{ id: 'x', nome: 'ANA  Souza', ativo: true }];
    const usuario = userEvent.setup();
    const { aoSalvar } = montar();

    await usuario.type(screen.getByLabelText(/Nome completo/), 'Ana Souza');
    await usuario.tab();

    expect(await screen.findByText(/Já existe um cliente chamado "ANA Souza"/)).toBeInTheDocument();

    await usuario.click(screen.getByRole('button', { name: 'Cadastrar cliente' }));
    await waitFor(() => expect(aoSalvar).toHaveBeenCalled());
  });

  it('sem homonimo, nenhum alerta aparece', async () => {
    existentes = [{ id: 'x', nome: 'Beatriz Lima', ativo: true }];
    const usuario = userEvent.setup();
    montar();

    await usuario.type(screen.getByLabelText(/Nome completo/), 'Ana Souza');
    await usuario.tab();
    await waitFor(() => expect(chamadas.some((c) => c.caminho.startsWith('/api/clientes?nome='))).toBe(true));

    expect(screen.queryByText(/Já existe um cliente/)).not.toBeInTheDocument();
  });

  it('falha na consulta de homonimo nao atrapalha o cadastro', async () => {
    vi.stubGlobal('fetch', vi.fn(async (_url: string, init?: RequestInit) => {
      if (init?.method === 'POST') return responder({ id: 'novo', nome: 'Ana', versao: 0 }, 201);
      return responder({ message: 'fora do ar' }, 503);
    }));
    const usuario = userEvent.setup();
    const { aoSalvar } = montar();

    await usuario.type(screen.getByLabelText(/Nome completo/), 'Ana Souza');
    await usuario.tab();
    await usuario.click(screen.getByRole('button', { name: 'Cadastrar cliente' }));

    await waitFor(() => expect(aoSalvar).toHaveBeenCalled());
  });

  it('acessibilidade: formulario com erro de validacao sem violacoes WCAG detectaveis', async () => {
    const usuario = userEvent.setup();
    const { baseElement } = montar();

    await usuario.type(screen.getByLabelText(/Nome completo/), 'Ana Souza');
    await usuario.type(screen.getByLabelText(/Telefone/), 'abc');
    await usuario.click(screen.getByRole('button', { name: 'Cadastrar cliente' }));
    await screen.findByText(/Telefone inválido/);

    expect(await violacoesDeAcessibilidade(baseElement)).toEqual([]);
  });
});
