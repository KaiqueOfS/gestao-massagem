import { useCallback, useState } from 'react';
import { CampoTexto, CampoTextoLongo } from './Campo';
import { ApiError, api } from '../lib/api';
import type { StatusIa, SugestaoPlano } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';

/**
 * Sugestao estruturada para o plano terapeutico.
 *
 * O desenho segue a regra do produto — a IA sugere, a terapeuta decide — e a
 * materializa em tres decisoes separadas: frequencia, terapia e metas. Cada
 * bloco tem o proprio "Usar", porque na pratica ela vai concordar com uma
 * parte e discordar de outra; um botao unico de "aceitar tudo" a obrigaria a
 * escolher entre levar o que nao quer ou reescrever o que ja estava bom.
 *
 * Nada e aplicado sozinho. Enquanto a terapeuta nao clicar, o formulario
 * continua exatamente como ela deixou.
 */
export function SugestaoDePlano({
  montarCorpo,
  habilitado,
  motivoDesabilitado,
  aoUsarFrequencia,
  aoUsarTerapia,
  aoUsarMetas,
}: {
  /** Devolve os dados da avaliacao, ou null se faltar o minimo. */
  montarCorpo: () => Record<string, unknown> | null;
  habilitado: boolean;
  motivoDesabilitado?: string;
  aoUsarFrequencia: (frequencia: string) => void;
  aoUsarTerapia: (terapia: string, conduta: string) => void;
  aoUsarMetas: (metas: string[]) => void;
}) {
  const [sugestao, setSugestao] = useState<SugestaoPlano | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [gerando, setGerando] = useState(false);
  const [metasEscolhidas, setMetasEscolhidas] = useState<Set<number>>(new Set());
  const [aplicados, setAplicados] = useState<Set<string>>(new Set());
  // Contexto extra da avaliacao: transitorio, nunca gravado no plano.
  const [contexto, setContexto] = useState({ regioes: '', sintomas: '', frequenciaSintomas: '' });

  const status = useStatusIa();

  if (!status.disponivel) {
    return null;
  }

  async function gerar() {
    const base = montarCorpo();
    if (!base) {
      setErro(motivoDesabilitado ?? 'Preencha a queixa principal antes de pedir uma sugestao.');
      return;
    }
    setErro(null);
    setGerando(true);
    try {
      const corpo = {
        ...base,
        regioesCorporais: contexto.regioes.trim() || null,
        sintomas: contexto.sintomas.trim() || null,
        frequenciaSintomas: contexto.frequenciaSintomas.trim() || null,
      };
      const nova = await api.post<SugestaoPlano>('/api/ia/sugestoes/plano', corpo);
      setSugestao(nova);
      // Metas vêm todas marcadas: desmarcar o que não serve é menos trabalho
      // que marcar uma a uma.
      setMetasEscolhidas(new Set(nova.metas.map((_, i) => i)));
      setAplicados(new Set());
    } catch (e) {
      setErro(
        e instanceof ApiError ? e.message : 'Nao foi possivel gerar a sugestao. Tente novamente.',
      );
      setSugestao(null);
    } finally {
      setGerando(false);
    }
  }

  function marcarAplicado(chave: string) {
    setAplicados((atual) => new Set(atual).add(chave));
  }

  function alternarMeta(indice: number) {
    setMetasEscolhidas((atual) => {
      const proximo = new Set(atual);
      if (proximo.has(indice)) {
        proximo.delete(indice);
      } else {
        proximo.add(indice);
      }
      return proximo;
    });
  }

  if (!sugestao) {
    return (
      <div className="ia-convite">
        <div className="ia-convite-texto">
          <p className="field-label">Sugestao da IA</p>
          <p className="text-sm muted">
            A partir da queixa e do nivel de dor, a IA monta um rascunho de frequencia, terapia e
            metas para voce revisar. O plano pode ser escrito inteiramente a mao.
          </p>
        </div>

        {/* Contexto opcional. Nao faz parte do plano salvo: existe só para
            enriquecer a sugestao, e nada daqui e gravado. */}
        <details className="ia-contexto">
          <summary>Acrescentar contexto da avaliacao (opcional)</summary>
          <div className="ia-contexto-campos">
            <CampoTexto
              rotulo="Regioes do corpo"
              value={contexto.regioes}
              onChange={(e) => setContexto({ ...contexto, regioes: e.target.value })}
              placeholder="Trapezio, cervical, joelho direito"
              maxLength={300}
            />
            <CampoTexto
              rotulo="Frequencia dos sintomas"
              value={contexto.frequenciaSintomas}
              onChange={(e) => setContexto({ ...contexto, frequenciaSintomas: e.target.value })}
              placeholder="Diaria, no fim do dia"
              maxLength={150}
            />
            <CampoTextoLongo
              rotulo="Sintomas e observacoes"
              value={contexto.sintomas}
              onChange={(e) => setContexto({ ...contexto, sintomas: e.target.value })}
              placeholder="Rigidez pela manha, piora ao dirigir, sem irradiacao para o braco"
              rows={2}
              maxLength={1000}
            />
          </div>
        </details>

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
              Gerando sugestao...
            </>
          ) : (
            'Gerar sugestao'
          )}
        </button>
        {erro && (
          <p className="field-error" role="alert" style={{ width: '100%' }}>
            {erro}
          </p>
        )}
      </div>
    );
  }

  const { terapia } = sugestao;
  const metasSelecionadas = sugestao.metas.filter((_, i) => metasEscolhidas.has(i));

  return (
    <div className="ia-box" aria-labelledby="sugestao-plano-titulo">
      <div className="ia-box-header">
        <span className="ia-dot" aria-hidden="true" />
        <span id="sugestao-plano-titulo">Sugestao da IA · revise antes de aplicar</span>
      </div>

      <div className="ia-secoes">
        {sugestao.frequencia && (
          <SecaoSugestao
            titulo="Frequencia"
            aplicado={aplicados.has('frequencia')}
            aoUsar={() => {
              aoUsarFrequencia(sugestao.frequencia!);
              marcarAplicado('frequencia');
            }}
          >
            <p className="ia-destaque">{sugestao.frequencia}</p>
          </SecaoSugestao>
        )}

        <SecaoSugestao
          titulo="Terapia indicada"
          aplicado={aplicados.has('terapia')}
          aoUsar={() => {
            aoUsarTerapia(terapia.modalidade ?? '', montarConduta(terapia));
            marcarAplicado('terapia');
          }}
        >
          {terapia.modalidade && <p className="ia-destaque">{terapia.modalidade}</p>}
          {terapia.objetivo && <Linha rotulo="Objetivo" valor={terapia.objetivo} />}
          {terapia.tecnicas.length > 0 && <Etiquetas rotulo="Tecnicas a considerar" itens={terapia.tecnicas} />}
          {terapia.regioes.length > 0 && <Etiquetas rotulo="Regioes" itens={terapia.regioes} />}
          {terapia.duracaoSugerida && <Linha rotulo="Reavaliacao" valor={terapia.duracaoSugerida} />}
          {terapia.justificativa && <Linha rotulo="Por que esta sugestao" valor={terapia.justificativa} />}
          {terapia.pontosDeAtencao.length > 0 && (
            <Itens rotulo="Pontos para voce avaliar" itens={terapia.pontosDeAtencao} />
          )}
          {terapia.alternativas.length > 0 && (
            <Itens rotulo="Alternativas" itens={terapia.alternativas} />
          )}
        </SecaoSugestao>

        {sugestao.metas.length > 0 && (
          <SecaoSugestao
            titulo="Metas propostas"
            aplicado={aplicados.has('metas')}
            desabilitado={metasSelecionadas.length === 0}
            aoUsar={() => {
              aoUsarMetas(metasSelecionadas);
              marcarAplicado('metas');
            }}
          >
            <p className="text-sm muted">Desmarque as que nao fizerem sentido.</p>
            <ul className="ia-metas">
              {sugestao.metas.map((meta, indice) => (
                <li key={meta}>
                  <label className="ia-meta">
                    <input
                      type="checkbox"
                      checked={metasEscolhidas.has(indice)}
                      onChange={() => alternarMeta(indice)}
                    />
                    <span>
                      {indice === 0 && <span className="badge badge-sage">Principal</span>} {meta}
                    </span>
                  </label>
                </li>
              ))}
            </ul>
          </SecaoSugestao>
        )}
      </div>

      <p className="ia-disclaimer">{sugestao.aviso}</p>

      <div className="ia-box-actions">
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          onClick={() => void gerar()}
          disabled={gerando}
        >
          {gerando ? 'Gerando...' : 'Gerar outra'}
        </button>
        <button type="button" className="btn btn-ghost btn-sm" onClick={() => setSugestao(null)}>
          Descartar sugestao
        </button>
      </div>

      {erro && (
        <p className="field-error" role="alert" style={{ padding: '0 var(--space-4) var(--space-3)' }}>
          {erro}
        </p>
      )}
    </div>
  );
}

/** Bloco da sugestao com a propria acao de usar. */
function SecaoSugestao({
  titulo,
  aplicado,
  desabilitado = false,
  aoUsar,
  children,
}: {
  titulo: string;
  aplicado: boolean;
  desabilitado?: boolean;
  aoUsar: () => void;
  children: React.ReactNode;
}) {
  return (
    <section className="ia-secao">
      <div className="ia-secao-topo">
        <h4 className="ia-secao-titulo">{titulo}</h4>
        <button
          type="button"
          className={`btn btn-sm ${aplicado ? 'btn-ghost' : 'btn-primary'}`}
          onClick={aoUsar}
          disabled={desabilitado}
        >
          {aplicado ? 'Aplicado · usar de novo' : 'Usar'}
        </button>
      </div>
      <div className="ia-secao-corpo">{children}</div>
    </section>
  );
}

function Linha({ rotulo, valor }: { rotulo: string; valor: string }) {
  return (
    <p className="ia-linha">
      <span className="ia-linha-rotulo">{rotulo}:</span> {valor}
    </p>
  );
}

function Etiquetas({ rotulo, itens }: { rotulo: string; itens: string[] }) {
  return (
    <div className="ia-linha">
      <span className="ia-linha-rotulo">{rotulo}:</span>
      <span className="tag-row" style={{ marginTop: 'var(--space-2)' }}>
        {itens.map((item) => (
          <span key={item} className="badge badge-neutral">
            {item}
          </span>
        ))}
      </span>
    </div>
  );
}

function Itens({ rotulo, itens }: { rotulo: string; itens: string[] }) {
  return (
    <div className="ia-linha">
      <span className="ia-linha-rotulo">{rotulo}:</span>
      <ul className="ia-itens">
        {itens.map((item) => (
          <li key={item}>{item}</li>
        ))}
      </ul>
    </div>
  );
}

/**
 * Transforma a sugestao de terapia no texto de conduta do plano. O que vai
 * para o campo e a sugestao inteira em prosa — a terapeuta edita a partir
 * dali em vez de reescrever do zero.
 */
function montarConduta(t: SugestaoPlano['terapia']): string {
  const partes: string[] = [];
  if (t.objetivo) partes.push(`Objetivo: ${t.objetivo}`);
  if (t.tecnicas.length > 0) partes.push(`Tecnicas a considerar: ${t.tecnicas.join(' · ')}`);
  if (t.regioes.length > 0) partes.push(`Regioes: ${t.regioes.join(' · ')}`);
  if (t.duracaoSugerida) partes.push(`Reavaliacao: ${t.duracaoSugerida}`);
  if (t.pontosDeAtencao.length > 0) {
    partes.push(`Pontos de atencao: ${t.pontosDeAtencao.join(' · ')}`);
  }
  return partes.join('\n');
}

/**
 * Disponibilidade da IA. Enquanto a consulta nao responde, tratamos como
 * indisponivel: e melhor o bloco aparecer um instante depois do que aparecer
 * e falhar ao ser usado.
 */
function useStatusIa(): StatusIa {
  const buscar = useCallback((sinal: AbortSignal) => api.get<StatusIa>('/api/ia/status', sinal), []);
  const { dados, erro } = useRecurso(buscar, []);

  if (erro || !dados) {
    return { disponivel: false, motivo: null };
  }
  return dados;
}
