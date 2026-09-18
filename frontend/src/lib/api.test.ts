import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError, api, gravarSessao, lerSessao, registrarAoExpirarSessao } from './api';

/**
 * Comportamentos do cliente HTTP que quebram a aplicacao em silencio quando
 * regridem: renovacao de token, mensagem de erro legivel e fim de sessao.
 */
describe('cliente da API', () => {
  let chamadas: { url: string; init?: RequestInit }[] = [];

  function responder(sequencia: (() => Response)[]) {
    let indice = 0;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        chamadas.push({ url, init });
        const gerar = sequencia[Math.min(indice, sequencia.length - 1)];
        indice++;
        return gerar();
      }),
    );
  }

  function json(corpo: unknown, status = 200) {
    return new Response(JSON.stringify(corpo), {
      status,
      headers: { 'Content-Type': 'application/json' },
    });
  }

  beforeEach(() => {
    chamadas = [];
    localStorage.clear();
    registrarAoExpirarSessao(() => {});
    gravarSessao({
      accessToken: 'token-antigo',
      refreshToken: 'refresh-1',
      nome: 'Terapeuta',
      email: 'e@e.com',
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  it('envia o access token no cabecalho Authorization', async () => {
    responder([() => json([{ id: '1' }])]);

    await api.get('/api/clientes');

    expect(chamadas[0].init?.headers).toMatchObject({ Authorization: 'Bearer token-antigo' });
  });

  it('renova o token ao receber 401 e repete a requisicao', async () => {
    responder([
      () => json({ status: 401, error: 'NAO_AUTENTICADO', message: 'expirado' }, 401),
      () => json({ accessToken: 'token-novo', refreshToken: 'refresh-2' }),
      () => json([{ id: '1' }]),
    ]);

    const resultado = await api.get<{ id: string }[]>('/api/clientes');

    expect(resultado).toEqual([{ id: '1' }]);
    expect(chamadas[1].url).toContain('/api/auth/refresh');
    // A repeticao usa o token novo, nao o que acabou de expirar.
    expect(chamadas[2].init?.headers).toMatchObject({ Authorization: 'Bearer token-novo' });
    // E a sessao guardada ja tem o novo par rotacionado.
    expect(lerSessao()).toMatchObject({ accessToken: 'token-novo', refreshToken: 'refresh-2' });
  });

  it('encerra a sessao quando a renovacao tambem falha', async () => {
    const aoExpirar = vi.fn();
    registrarAoExpirarSessao(aoExpirar);

    responder([
      () => json({ message: 'expirado' }, 401),
      () => json({ message: 'refresh invalido' }, 401),
    ]);

    await expect(api.get('/api/clientes')).rejects.toThrow(/sessao expirou/i);
    expect(aoExpirar).toHaveBeenCalled();
    expect(lerSessao()).toBeNull();
  });

  it('usa os detalhes de validacao como mensagem quando existirem', async () => {
    responder([
      () =>
        json(
          {
            status: 400,
            error: 'DADOS_INVALIDOS',
            message: 'Um ou mais campos sao invalidos.',
            details: ['Nome e obrigatorio.'],
          },
          400,
        ),
    ]);

    // A lista de campos e mais util que a mensagem generica.
    await expect(api.post('/api/clientes', {})).rejects.toThrow('Nome e obrigatorio.');
  });

  it('marca erro da IA para que a tela trate como aviso local', async () => {
    responder([
      () => json({ status: 503, error: 'IA_INDISPONIVEL', message: 'IA fora do ar.' }, 503),
    ]);

    await expect(api.post('/api/ia/sugestoes/tecnicas', {})).rejects.toMatchObject({
      codigo: 'IA_INDISPONIVEL',
    });
  });

  it('transforma falha de rede em mensagem acionavel', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => {
        throw new TypeError('Failed to fetch');
      }),
    );

    const erro = await api.get('/api/clientes').catch((e: unknown) => e);
    expect(erro).toBeInstanceOf(ApiError);
    expect((erro as ApiError).codigo).toBe('SEM_CONEXAO');
  });

  it('trata 204 sem corpo como resposta vazia', async () => {
    responder([() => new Response(null, { status: 204 })]);

    await expect(api.delete('/api/agendamentos/1')).resolves.toBeUndefined();
  });
});
