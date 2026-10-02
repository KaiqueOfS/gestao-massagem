/*
 * Cliente HTTP da API.
 *
 * Responsabilidades:
 * - Anexar o access token em cada requisicao.
 * - Renovar o token automaticamente quando ele expira (uma unica renovacao
 *   em voo por vez: varias telas carregando juntas nao disparam N refreshes,
 *   o que invalidaria os tokens umas das outras por causa da rotacao).
 * - Traduzir o ErrorResponse do backend em um Error com mensagem que pode
 *   ser mostrada a terapeuta.
 */

const BASE_URL = (import.meta.env.VITE_API_URL ?? 'http://localhost:8082').replace(/\/$/, '');

const CHAVE_SESSAO = 'terapia.sessao';

export interface SessaoArmazenada {
  accessToken: string;
  refreshToken: string;
  nome: string;
  email: string;
}

/** Erro da API com o codigo de status e o codigo de negocio do backend. */
export class ApiError extends Error {
  readonly status: number;
  readonly codigo: string;
  readonly detalhes: string[];
  /** Identificador da requisicao (X-Request-Id): leva o suporte direto a linha do log. */
  readonly requestId: string | null;

  constructor(
    status: number,
    codigo: string,
    mensagem: string,
    detalhes: string[] = [],
    requestId: string | null = null,
  ) {
    super(mensagem);
    this.name = 'ApiError';
    this.status = status;
    this.codigo = codigo;
    this.detalhes = detalhes;
    this.requestId = requestId;
  }

  /** A IA fora do ar nao e falha da aplicacao: a tela trata em separado. */
  get isIaIndisponivel(): boolean {
    return this.codigo === 'IA_INDISPONIVEL';
  }
}

// ---------------------------------------------------------------------------
// Sessao
// ---------------------------------------------------------------------------

/*
 * Os tokens ficam em localStorage. E um sistema de uso pessoal, sem backend
 * de sessao por cookie; o access token dura 15 minutos e o refresh e
 * revogavel no servidor. O compromisso esta documentado no README.
 */
export function lerSessao(): SessaoArmazenada | null {
  try {
    const bruto = localStorage.getItem(CHAVE_SESSAO);
    return bruto ? (JSON.parse(bruto) as SessaoArmazenada) : null;
  } catch {
    return null;
  }
}

export function gravarSessao(sessao: SessaoArmazenada): void {
  try {
    localStorage.setItem(CHAVE_SESSAO, JSON.stringify(sessao));
  } catch {
    /* Navegador com armazenamento bloqueado: a sessao vale so para esta aba. */
  }
}

export function limparSessao(): void {
  try {
    localStorage.removeItem(CHAVE_SESSAO);
  } catch {
    /* ignora */
  }
}

/** Chamado quando a sessao expira de vez; o AuthContext registra o handler. */
let aoExpirarSessao: () => void = () => {};

export function registrarAoExpirarSessao(handler: () => void): void {
  aoExpirarSessao = handler;
}

// ---------------------------------------------------------------------------
// Requisicao
// ---------------------------------------------------------------------------

interface Opcoes {
  metodo?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  corpo?: unknown;
  sinal?: AbortSignal;
  /** Rotas publicas (login/refresh) nao anexam token nem tentam renovar. */
  publica?: boolean;
}

let renovacaoEmVoo: Promise<string | null> | null = null;

async function renovarToken(): Promise<string | null> {
  const sessao = lerSessao();
  if (!sessao?.refreshToken) {
    return null;
  }

  // Uma unica renovacao por vez: o backend rotaciona o refresh token, entao
  // duas chamadas concorrentes invalidariam uma a outra.
  if (!renovacaoEmVoo) {
    renovacaoEmVoo = (async () => {
      try {
        const resposta = await fetch(`${BASE_URL}/api/auth/refresh`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken: sessao.refreshToken }),
        });
        if (!resposta.ok) {
          return null;
        }
        const dados = (await resposta.json()) as { accessToken: string; refreshToken: string };
        gravarSessao({ ...sessao, ...dados });
        return dados.accessToken;
      } catch {
        return null;
      } finally {
        // Limpar aqui e suficiente para coalescer: quem chegou durante a
        // renovacao ja segura uma referencia a esta mesma promessa. Manter o
        // valor depois de resolvido faria uma requisicao futura reaproveitar
        // um token antigo em vez de renovar de novo.
        renovacaoEmVoo = null;
      }
    })();
  }

  return renovacaoEmVoo;
}

/**
 * Erro do servidor (5xx) leva o codigo da requisicao na propria mensagem: e o
 * que a terapeuta consegue repassar ("deu erro, o codigo era a1b2c3") para a
 * causa ser achada no log. Erros de uso (4xx) nao precisam: a mensagem ja diz o que fazer.
 */
function comCodigo(mensagem: string, status: number, requestId: string | null): string {
  return status >= 500 && requestId ? `${mensagem} (código ${requestId})` : mensagem;
}

async function extrairErro(resposta: Response): Promise<ApiError> {
  const requestId = resposta.headers.get('X-Request-Id');
  try {
    const corpo = await resposta.json();
    const detalhes: string[] = Array.isArray(corpo?.details) ? corpo.details : [];
    // Erro de validacao traz a lista de campos; ela e mais util que a
    // mensagem generica "um ou mais campos sao invalidos".
    const mensagem = detalhes.length > 0 ? detalhes.join(' ') : (corpo?.message ?? 'Erro inesperado.');
    return new ApiError(
      resposta.status,
      corpo?.error ?? 'ERRO',
      comCodigo(mensagem, resposta.status, corpo?.requestId ?? requestId),
      detalhes,
      corpo?.requestId ?? requestId,
    );
  } catch {
    return new ApiError(
      resposta.status,
      'ERRO',
      comCodigo(
        resposta.status >= 500
          ? 'O servidor não respondeu como esperado. Tente novamente em instantes.'
          : 'Não foi possível completar a operação.',
        resposta.status,
        requestId,
      ),
      [],
      requestId,
    );
  }
}

async function enviar<T>(caminho: string, opcoes: Opcoes = {}, jaRenovou = false): Promise<T> {
  const { metodo = 'GET', corpo, sinal, publica = false } = opcoes;
  const sessao = lerSessao();

  const headers: Record<string, string> = {};
  if (corpo !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (!publica && sessao?.accessToken) {
    headers.Authorization = `Bearer ${sessao.accessToken}`;
  }

  let resposta: Response;
  try {
    resposta = await fetch(`${BASE_URL}${caminho}`, {
      method: metodo,
      headers,
      body: corpo !== undefined ? JSON.stringify(corpo) : undefined,
      signal: sinal,
    });
  } catch (erro) {
    if (erro instanceof DOMException && erro.name === 'AbortError') {
      throw erro;
    }
    throw new ApiError(
      0,
      'SEM_CONEXAO',
      'Não foi possível falar com o servidor. Verifique sua conexão e tente novamente.',
    );
  }

  // 401 em rota protegida: tenta renovar uma vez e repete a requisicao.
  if (resposta.status === 401 && !publica && !jaRenovou) {
    const novoToken = await renovarToken();
    if (novoToken) {
      return enviar<T>(caminho, opcoes, true);
    }
    limparSessao();
    aoExpirarSessao();
    throw new ApiError(401, 'SESSAO_EXPIRADA', 'Sua sessão expirou. Entre novamente.');
  }

  if (!resposta.ok) {
    throw await extrairErro(resposta);
  }

  if (resposta.status === 204 || resposta.headers.get('content-length') === '0') {
    return undefined as T;
  }

  const texto = await resposta.text();
  return (texto ? JSON.parse(texto) : undefined) as T;
}

export const api = {
  get: <T>(caminho: string, sinal?: AbortSignal) => enviar<T>(caminho, { sinal }),
  // Os metodos de escrita tambem aceitam sinal: sem isso a sugestao da IA nao
  // tinha como ser cancelada, e a terapeuta ficava presa no spinner ate o
  // servidor desistir.
  post: <T>(caminho: string, corpo?: unknown, sinal?: AbortSignal) =>
    enviar<T>(caminho, { metodo: 'POST', corpo, sinal }),
  put: <T>(caminho: string, corpo?: unknown, sinal?: AbortSignal) =>
    enviar<T>(caminho, { metodo: 'PUT', corpo, sinal }),
  patch: <T>(caminho: string, corpo?: unknown, sinal?: AbortSignal) =>
    enviar<T>(caminho, { metodo: 'PATCH', corpo, sinal }),
  delete: <T>(caminho: string) => enviar<T>(caminho, { metodo: 'DELETE' }),
  postPublico: <T>(caminho: string, corpo?: unknown) =>
    enviar<T>(caminho, { metodo: 'POST', corpo, publica: true }),
};
