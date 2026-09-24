import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { api, gravarSessao, lerSessao, limparSessao, registrarAoExpirarSessao } from '../lib/api';
import type { Sessao } from '../lib/types';

interface ContextoAuth {
  usuario: { nome: string; email: string } | null;
  autenticado: boolean;
  entrar: (email: string, senha: string) => Promise<void>;
  sair: () => Promise<void>;
}

const Contexto = createContext<ContextoAuth | null>(null);

export function ProvedorDeAutenticacao({ children }: { children: ReactNode }) {
  const [usuario, setUsuario] = useState(() => {
    const sessao = lerSessao();
    return sessao ? { nome: sessao.nome, email: sessao.email } : null;
  });

  // Quando o refresh token tambem expira, o cliente HTTP avisa aqui e a
  // aplicacao volta ao login sem travar numa tela de erro.
  useEffect(() => {
    registrarAoExpirarSessao(() => setUsuario(null));
  }, []);

  const entrar = useCallback(async (email: string, senha: string) => {
    const sessao = await api.postPublico<Sessao>('/api/auth/login', { email, senha });
    gravarSessao(sessao);
    setUsuario({ nome: sessao.nome, email: sessao.email });
  }, []);

  const sair = useCallback(async () => {
    const sessao = lerSessao();
    try {
      if (sessao) {
        // Revoga no servidor: apagar so o token local deixaria a sessao viva.
        // A rota exige o access token — o backend revoga pela identidade
        // autenticada, nao por um valor do corpo. Chamada autenticada tambem
        // cobre o token vencido: o cliente HTTP renova e repete uma vez.
        await api.post('/api/auth/logout');
      }
    } catch {
      // Servidor fora do ar nao pode impedir a terapeuta de sair do sistema.
    } finally {
      limparSessao();
      setUsuario(null);
    }
  }, []);

  const valor = useMemo<ContextoAuth>(
    () => ({ usuario, autenticado: usuario !== null, entrar, sair }),
    [usuario, entrar, sair],
  );

  return <Contexto.Provider value={valor}>{children}</Contexto.Provider>;
}

export function useAuth(): ContextoAuth {
  const contexto = useContext(Contexto);
  if (!contexto) {
    throw new Error('useAuth precisa estar dentro de ProvedorDeAutenticacao.');
  }
  return contexto;
}
