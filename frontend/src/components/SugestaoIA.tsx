import { useCallback, useId, useRef, useState } from 'react';
import { ApiError, api } from '../lib/api';
import type { StatusIa, SugestaoIa } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';

/**
 * Bloco de sugestao da IA (texto livre — usado no prontuario).
 *
 * A regra do produto — "a IA sugere, a terapeuta decide" — esta materializada
 * aqui, nao so escrita:
 *
 * - Nada e preenchido automaticamente. A sugestao aparece num bloco separado
 *   e so entra no campo quando a terapeuta clica em "Usar no campo".
 * - O bloco diz, no proprio cabecalho, que e sugestao gerada por IA.
 * - Sem chave de IA configurada, ou com a IA fora do ar, o componente some
 *   ou mostra um aviso — e o formulario continua funcionando normalmente.
 */
export function SugestaoIA({
  titulo,
  caminho,
  montarCorpo,
  habilitado,
  motivoDesabilitado,
  aoUsar,
}: {
  titulo: string;
  /** Endpoint de sugestao: /api/ia/sugestoes/tecnicas ou .../plano. */
  caminho: string;
  /** Monta o corpo da requisicao; devolve null quando faltam dados. */
  montarCorpo: () => Record<string, unknown> | null;
  habilitado: boolean;
  motivoDesabilitado?: string;
  aoUsar: (texto: string) => void;
}) {
  const [sugestao, setSugestao] = useState<SugestaoIa | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [gerando, setGerando] = useState(false);
  const idMotivo = useId();
  // Permite desistir da sugestao sem esperar o servidor: a chamada a IA pode
  // levar dezenas de segundos quando o provedor esta lento.
  const abortRef = useRef<AbortController | null>(null);

  const status = useStatusIa();

  if (!status.disponivel) {
    return null;
  }

  async function gerar() {
    const corpo = montarCorpo();
    if (!corpo) {
      setErro(motivoDesabilitado ?? 'Preencha a queixa antes de pedir uma sugestão.');
      return;
    }
    setErro(null);
    setGerando(true);
    const controle = new AbortController();
    abortRef.current = controle;
    try {
      setSugestao(await api.post<SugestaoIa>(caminho, corpo, controle.signal));
    } catch (e) {
      // Cancelamento e escolha da terapeuta, nao falha: sai em silencio.
      if (controle.signal.aborted) {
        return;
      }
      // Falha da IA nao pode parecer falha do sistema: e um aviso local.
      setErro(e instanceof ApiError ? e.message : 'Não foi possível gerar a sugestão. Tente novamente.');
      setSugestao(null);
    } finally {
      if (abortRef.current === controle) {
        abortRef.current = null;
        setGerando(false);
      }
    }
  }

  function cancelar() {
    abortRef.current?.abort();
    abortRef.current = null;
    setGerando(false);
  }

  return (
    <div className="ia-bloco">
      <div className="ia-bloco-topo">
        <div>
          <p className="ia-rotulo">
            <span className="ia-dot" aria-hidden="true" />
            Assistente de IA · {titulo}
          </p>
          {!habilitado && motivoDesabilitado && (
            <p className="field-hint" id={idMotivo}>
              {motivoDesabilitado}
            </p>
          )}
        </div>
        <div className="ia-bloco-acoes">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void gerar()}
            disabled={gerando || !habilitado}
            aria-describedby={!habilitado && motivoDesabilitado ? idMotivo : undefined}
          >
            {gerando ? (
              <>
                <span className="spinner" aria-hidden="true" />
                Gerando…
              </>
            ) : sugestao ? (
              'Gerar outra'
            ) : (
              'Pedir sugestão'
            )}
          </button>
          {gerando && (
            <button type="button" className="btn btn-ghost btn-sm" onClick={cancelar} aria-label="Cancelar sugestão da IA">
              Cancelar
            </button>
          )}
        </div>
      </div>

      {erro && (
        <p className="field-error" role="alert">
          {erro}
        </p>
      )}

      {gerando && !sugestao && <EsqueletoSugestao />}

      {sugestao && (
        <div className="ia-box" role="region" aria-label="Sugestão gerada por IA">
          <div className="ia-box-header">Sugestão gerada por IA — revise antes de aplicar</div>
          <div className="ia-box-content">{sugestao.sugestao}</div>
          <p className="ia-disclaimer">{sugestao.aviso}</p>
          <div className="ia-box-actions">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => {
                aoUsar(sugestao.sugestao);
                setSugestao(null);
              }}
            >
              Usar no campo
            </button>
            <button type="button" className="btn btn-ghost btn-sm" onClick={() => setSugestao(null)}>
              Descartar
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

/** Forma da resposta enquanto a IA pensa: a tela nao congela sem aviso. */
export function EsqueletoSugestao({ linhas = 3 }: { linhas?: number }) {
  return (
    <div className="ia-box ia-box-carregando">
      <div className="ia-box-header">Gerando sugestão…</div>
      <div className="ia-box-content stack-sm" aria-hidden="true">
        {Array.from({ length: linhas }).map((_, i) => (
          <div key={i} className="skeleton" style={{ width: `${90 - i * 18}%` }} />
        ))}
      </div>
      <span className="sr-only" role="status">
        A IA está gerando a sugestão.
      </span>
    </div>
  );
}

/**
 * Disponibilidade da IA. Enquanto a consulta nao responde, tratamos como
 * indisponivel: e melhor o botao aparecer um instante depois do que aparecer
 * e falhar ao ser clicado.
 */
export function useStatusIa(): StatusIa {
  const buscar = useCallback((sinal: AbortSignal) => api.get<StatusIa>('/api/ia/status', sinal), []);
  const { dados, erro } = useRecurso(buscar, []);

  if (erro || !dados) {
    return { disponivel: false, motivo: null };
  }
  return dados;
}
