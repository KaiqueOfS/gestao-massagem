import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiError } from './api';

export interface Recurso<T> {
  dados: T | undefined;
  carregando: boolean;
  erro: ApiError | null;
  recarregar: () => void;
  /** Atualiza o cache local sem ir ao servidor (apos salvar, por exemplo). */
  definir: (dados: T) => void;
}

/**
 * Carrega um recurso da API e expoe os tres estados que toda tela precisa
 * tratar: carregando, erro e dados.
 *
 * Nao usamos uma biblioteca de data fetching: o app tem poucas telas e um
 * unico usuario, e este hook de ~50 linhas cobre o que seria usado dela.
 *
 * `deps` controla o recarregamento, como em useEffect. A requisicao anterior
 * e abortada quando as dependencias mudam, para que uma resposta atrasada
 * nao sobrescreva uma mais recente.
 */
export function useRecurso<T>(
  buscar: (sinal: AbortSignal) => Promise<T>,
  deps: unknown[],
  opcoes: { habilitado?: boolean } = {},
): Recurso<T> {
  const { habilitado = true } = opcoes;

  const [dados, setDados] = useState<T | undefined>(undefined);
  const [carregando, setCarregando] = useState(habilitado);
  const [erro, setErro] = useState<ApiError | null>(null);
  const [gatilho, setGatilho] = useState(0);

  // A funcao de busca costuma ser recriada a cada render; guardar em ref
  // evita que isso vire um laco de efeito.
  const buscarRef = useRef(buscar);
  buscarRef.current = buscar;

  useEffect(() => {
    if (!habilitado) {
      setCarregando(false);
      return;
    }

    const controller = new AbortController();
    let ativo = true;

    setCarregando(true);
    setErro(null);

    buscarRef
      .current(controller.signal)
      .then((resultado) => {
        if (ativo) {
          setDados(resultado);
        }
      })
      .catch((e: unknown) => {
        if (!ativo || (e instanceof DOMException && e.name === 'AbortError')) {
          return;
        }
        setErro(e instanceof ApiError ? e : new ApiError(0, 'ERRO', 'Erro inesperado.'));
      })
      .finally(() => {
        if (ativo) {
          setCarregando(false);
        }
      });

    return () => {
      ativo = false;
      controller.abort();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, gatilho, habilitado]);

  const recarregar = useCallback(() => setGatilho((n) => n + 1), []);

  return { dados, carregando, erro, recarregar, definir: setDados };
}
