import { useCallback, useState } from 'react';
import { ApiError, api } from '../lib/api';
import type { StatusIa, SugestaoIa } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';

/**
 * Bloco de sugestao da IA.
 *
 * A regra do produto — "a IA sugere, a terapeuta decide" — esta materializada
 * aqui, nao so escrita:
 *
 * - Nada e preenchido automaticamente. A sugestao aparece num bloco separado
 *   e so entra no campo quando a terapeuta clica em "Usar esta sugestao".
 * - O bloco diz, no proprio texto, que e sugestao e que precisa de revisao.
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

  const status = useStatusIa();

  if (!status.disponivel) {
    return null;
  }

  async function gerar() {
    const corpo = montarCorpo();
    if (!corpo) {
      setErro(motivoDesabilitado ?? 'Preencha a queixa antes de pedir uma sugestao.');
      return;
    }
    setErro(null);
    setGerando(true);
    try {
      setSugestao(await api.post<SugestaoIa>(caminho, corpo));
    } catch (e) {
      // Falha da IA nao pode parecer falha do sistema: e um aviso local.
      setErro(
        e instanceof ApiError ? e.message : 'Nao foi possivel gerar a sugestao. Tente novamente.',
      );
      setSugestao(null);
    } finally {
      setGerando(false);
    }
  }

  return (
    <div className="stack-sm">
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <span className="field-label">{titulo}</span>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          onClick={() => void gerar()}
          disabled={gerando || !habilitado}
          title={!habilitado ? motivoDesabilitado : undefined}
        >
          {gerando ? (
            <>
              <span className="spinner" aria-hidden="true" />
              Consultando...
            </>
          ) : (
            'Pedir sugestao da IA'
          )}
        </button>
      </div>

      {erro && (
        <p className="field-error" role="alert">
          {erro}
        </p>
      )}

      {sugestao && (
        <div className="ia-box">
          <div className="ia-box-header">
            <span className="ia-dot" aria-hidden="true" />
            Sugestao da IA · revise antes de salvar
          </div>
          <div className="ia-box-content">{sugestao.sugestao}</div>
          <p className="ia-disclaimer">{sugestao.aviso}</p>
          <div className="ia-box-actions">
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => {
                aoUsar(sugestao.sugestao);
                setSugestao(null);
              }}
            >
              Usar esta sugestao
            </button>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setSugestao(null)}>
              Descartar
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

/**
 * Disponibilidade da IA. Enquanto a consulta nao responde, tratamos como
 * indisponivel: e melhor o botao aparecer um instante depois do que aparecer
 * e falhar ao ser clicado.
 */
function useStatusIa(): StatusIa {
  const buscar = useCallback((sinal: AbortSignal) => api.get<StatusIa>('/api/ia/status', sinal), []);
  const { dados, erro } = useRecurso(buscar, []);

  if (erro || !dados) {
    return { disponivel: false, motivo: null };
  }
  return dados;
}
