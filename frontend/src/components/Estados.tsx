import type { ReactNode } from 'react';
import { ApiError } from '../lib/api';

/**
 * Estados de interface compartilhados.
 *
 * Toda lista e todo painel da aplicacao passa por aqui: assim carregando,
 * erro e vazio tem sempre a mesma aparencia e o mesmo tom de voz, e nenhuma
 * tela fica parada sem explicacao.
 */

export function Carregando({ rotulo = 'Carregando' }: { rotulo?: string }) {
  return (
    <div className="state" role="status" aria-live="polite">
      <div className="spinner" aria-hidden="true" />
      <p className="state-text">{rotulo}…</p>
    </div>
  );
}

/** Esqueleto com a forma de uma lista, para o carregamento inicial. */
// O aviso para leitor de tela fica FORA do bloco aria-hidden: dentro dele,
// nunca seria anunciado.
export function EsqueletoLista({ linhas = 3 }: { linhas?: number }) {
  return (
    <>
      <div className="list" aria-hidden="true">
        {Array.from({ length: linhas }).map((_, i) => (
          <div key={i} className="list-item">
            <div className="skeleton skeleton-avatar" />
            <div className="list-item-main stack-sm">
              <div className="skeleton" style={{ width: '40%' }} />
              <div className="skeleton" style={{ width: '25%', height: 11 }} />
            </div>
          </div>
        ))}
      </div>
      <span className="sr-only" role="status">
        Carregando…
      </span>
    </>
  );
}

/** Esqueleto de formulario: rotulo + campo, enquanto o registro carrega. */
export function EsqueletoFormulario({ campos = 3 }: { campos?: number }) {
  return (
    <>
      <div className="stack" aria-hidden="true">
        {Array.from({ length: campos }).map((_, i) => (
          <div key={i} className="stack-sm">
            <div className="skeleton" style={{ width: 120, height: 10 }} />
            <div className="skeleton" style={{ height: i === 0 ? 80 : 44 }} />
          </div>
        ))}
      </div>
      <span className="sr-only" role="status">
        Carregando…
      </span>
    </>
  );
}

export function Vazio({
  titulo,
  texto,
  acao,
}: {
  titulo: string;
  texto?: string;
  acao?: ReactNode;
}) {
  return (
    <div className="state">
      <p className="state-title">{titulo}</p>
      {texto && <p className="state-text">{texto}</p>}
      {acao}
    </div>
  );
}

export function Erro({ erro, aoTentarNovamente }: { erro: ApiError; aoTentarNovamente?: () => void }) {
  return (
    <div className="state state-danger" role="alert">
      <p className="state-title">Não foi possível carregar</p>
      <p className="state-text">{erro.message}</p>
      {aoTentarNovamente && (
        <button type="button" className="btn btn-secondary btn-sm" onClick={aoTentarNovamente}>
          Tentar novamente
        </button>
      )}
    </div>
  );
}

/**
 * Renderiza o estado certo para um recurso carregado com useRecurso: erro,
 * carregando, ou o conteudo. Evita repetir a mesma cadeia de ifs em cada tela.
 *
 * O estado vazio fica com quem chama, de proposito: cada tela tem um texto e
 * uma acao diferentes para "nao ha nada aqui" — lista sem clientes, busca sem
 * resultado, dia sem sessao — e generalizar isso so produziria mensagem
 * generica.
 */
export function Conteudo<T>({
  carregando,
  erro,
  dados,
  recarregar,
  esqueleto,
  children,
}: {
  carregando: boolean;
  erro: ApiError | null;
  dados: T | undefined;
  recarregar?: () => void;
  esqueleto?: ReactNode;
  children: (dados: T) => ReactNode;
}) {
  if (erro) {
    return <Erro erro={erro} aoTentarNovamente={recarregar} />;
  }
  if (carregando && dados === undefined) {
    return <>{esqueleto ?? <Carregando />}</>;
  }
  if (dados === undefined) {
    return null;
  }
  return <>{children(dados)}</>;
}
