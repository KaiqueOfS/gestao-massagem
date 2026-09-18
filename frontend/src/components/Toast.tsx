import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';

/**
 * Avisos curtos de resultado de acao ("Cliente salvo", "Nao foi possivel
 * excluir"). Fica em aria-live para que leitores de tela anunciem o
 * resultado sem que o foco precise sair do lugar.
 */

type TipoAviso = 'sucesso' | 'erro';

interface Aviso {
  id: number;
  texto: string;
  tipo: TipoAviso;
}

interface ContextoAviso {
  sucesso: (texto: string) => void;
  erro: (texto: string) => void;
}

const Contexto = createContext<ContextoAviso | null>(null);

const DURACAO_MS = 4500;

export function ProvedorDeAvisos({ children }: { children: ReactNode }) {
  const [avisos, setAvisos] = useState<Aviso[]>([]);

  const remover = useCallback((id: number) => {
    setAvisos((atuais) => atuais.filter((a) => a.id !== id));
  }, []);

  const adicionar = useCallback((texto: string, tipo: TipoAviso) => {
    const id = Date.now() + Math.random();
    setAvisos((atuais) => [...atuais, { id, texto, tipo }]);
  }, []);

  const valor = useMemo<ContextoAviso>(
    () => ({
      sucesso: (texto) => adicionar(texto, 'sucesso'),
      erro: (texto) => adicionar(texto, 'erro'),
    }),
    [adicionar],
  );

  return (
    <Contexto.Provider value={valor}>
      {children}
      <div className="toast-region" role="region" aria-label="Avisos">
        {avisos.map((aviso) => (
          <AvisoItem key={aviso.id} aviso={aviso} aoFechar={() => remover(aviso.id)} />
        ))}
      </div>
    </Contexto.Provider>
  );
}

function AvisoItem({ aviso, aoFechar }: { aviso: Aviso; aoFechar: () => void }) {
  useEffect(() => {
    const t = setTimeout(aoFechar, DURACAO_MS);
    return () => clearTimeout(t);
  }, [aoFechar]);

  return (
    <div
      className={`toast${aviso.tipo === 'erro' ? ' toast-danger' : ''}`}
      role={aviso.tipo === 'erro' ? 'alert' : 'status'}
      aria-live={aviso.tipo === 'erro' ? 'assertive' : 'polite'}
    >
      <span style={{ flex: 1 }}>{aviso.texto}</span>
      <button type="button" className="toast-close" onClick={aoFechar} aria-label="Fechar aviso">
        ✕
      </button>
    </div>
  );
}

export function useAvisos(): ContextoAviso {
  const contexto = useContext(Contexto);
  if (!contexto) {
    throw new Error('useAvisos precisa estar dentro de ProvedorDeAvisos.');
  }
  return contexto;
}
