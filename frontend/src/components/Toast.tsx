import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { useInRouterContext, useLocation } from 'react-router-dom';
import { IconeFechar } from './Icones';

/**
 * Avisos curtos de resultado de acao ("Cliente salvo", "Não foi possível
 * excluir"). Fica em aria-live para que leitores de tela anunciem o
 * resultado sem que o foco precise sair do lugar.
 *
 * Um aviso pode trazer uma acao: o proximo passo natural do que acabou de
 * acontecer ("Sessão concluída" → "Registrar prontuário"). Com acao, ele fica
 * mais tempo na tela e nao some enquanto o ponteiro ou o foco estao nele.
 */

type TipoAviso = 'sucesso' | 'erro';

export interface AcaoAviso {
  rotulo: string;
  aoEscolher: () => void;
}

interface Aviso {
  id: number;
  texto: string;
  tipo: TipoAviso;
  acao?: AcaoAviso;
}

interface ContextoAviso {
  sucesso: (texto: string, acao?: AcaoAviso) => void;
  erro: (texto: string) => void;
}

const Contexto = createContext<ContextoAviso | null>(null);

const DURACAO_MS = 4500;
const DURACAO_COM_ACAO_MS = 9000;

export function ProvedorDeAvisos({ children }: { children: ReactNode }) {
  const [avisos, setAvisos] = useState<Aviso[]>([]);

  const remover = useCallback((id: number) => {
    setAvisos((atuais) => atuais.filter((a) => a.id !== id));
  }, []);

  const adicionar = useCallback((texto: string, tipo: TipoAviso, acao?: AcaoAviso) => {
    const id = Date.now() + Math.random();
    setAvisos((atuais) => [...atuais, { id, texto, tipo, acao }]);
  }, []);

  const valor = useMemo<ContextoAviso>(
    () => ({
      sucesso: (texto, acao) => adicionar(texto, 'sucesso', acao),
      erro: (texto) => adicionar(texto, 'erro'),
    }),
    [adicionar],
  );

  const descartarAcoes = useCallback(() => {
    setAvisos((atuais) => atuais.filter((a) => !a.acao));
  }, []);

  return (
    <Contexto.Provider value={valor}>
      {children}
      {useInRouterContext() && <AoTrocarDeTela aoTrocar={descartarAcoes} />}
      <div className="toast-region" role="region" aria-label="Avisos">
        {avisos.map((aviso) => (
          <AvisoItem key={aviso.id} aviso={aviso} aoFechar={() => remover(aviso.id)} />
        ))}
      </div>
    </Contexto.Provider>
  );
}

/**
 * A acao de um aviso pertence a tela em que ele nasceu ("Registrar prontuario"
 * abre o editor da agenda). Trocando de tela, ela deixaria de funcionar — entao
 * o aviso com acao sai junto.
 */
function AoTrocarDeTela({ aoTrocar }: { aoTrocar: () => void }) {
  const { pathname } = useLocation();
  const primeiraVez = useRef(true);
  useEffect(() => {
    if (primeiraVez.current) {
      primeiraVez.current = false;
      return;
    }
    aoTrocar();
  }, [pathname, aoTrocar]);
  return null;
}

function AvisoItem({ aviso, aoFechar }: { aviso: Aviso; aoFechar: () => void }) {
  const [pausado, setPausado] = useState(false);
  const aoFecharRef = useRef(aoFechar);
  aoFecharRef.current = aoFechar;

  useEffect(() => {
    if (pausado) return;
    const t = setTimeout(() => aoFecharRef.current(), aviso.acao ? DURACAO_COM_ACAO_MS : DURACAO_MS);
    return () => clearTimeout(t);
  }, [pausado, aviso.acao]);

  return (
    <div
      className={`toast${aviso.tipo === 'erro' ? ' toast-danger' : ''}`}
      role={aviso.tipo === 'erro' ? 'alert' : 'status'}
      aria-live={aviso.tipo === 'erro' ? 'assertive' : 'polite'}
      onMouseEnter={() => setPausado(true)}
      onMouseLeave={() => setPausado(false)}
      onFocus={() => setPausado(true)}
      onBlur={() => setPausado(false)}
    >
      <span style={{ flex: 1 }}>{aviso.texto}</span>
      {aviso.acao && (
        <button
          type="button"
          className="toast-acao"
          onClick={() => {
            aviso.acao?.aoEscolher();
            aoFechar();
          }}
        >
          {aviso.acao.rotulo}
        </button>
      )}
      <button type="button" className="toast-close" onClick={aoFechar} aria-label="Fechar aviso">
        <IconeFechar />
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
