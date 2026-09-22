import { useId, useRef, useState, type ReactNode } from 'react';
import { CampoTexto, CampoTextoLongo } from './Campo';
import { IconeFeito } from './Icones';
import { EsqueletoSugestao, useStatusIa } from './SugestaoIA';
import { ApiError, api } from '../lib/api';
import type { SugestaoPlano } from '../lib/types';

/**
 * Devolvido por quem aplica um trecho da sugestao: desfaz exatamente aquela
 * aplicacao. Retorna false quando o campo ja foi editado depois — nesse caso
 * desfazer apagaria trabalho da terapeuta, entao nao desfaz.
 */
export type Desfazer = () => boolean;

/**
 * Sugestao estruturada para o plano terapeutico.
 *
 * Fluxo de planejamento, nao de conversa: dados da avaliacao → gerar →
 * revisar → usar (por parte) → editar no formulario → salvar.
 *
 * A regra do produto — a IA sugere, a terapeuta decide — vira tres decisoes
 * separadas: frequencia, terapia e metas. Cada bloco tem o proprio "Usar" e,
 * depois de usado, o proprio "Desfazer". Nada e aplicado sozinho: enquanto a
 * terapeuta nao clicar, o formulario continua exatamente como ela deixou.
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
  aoUsarFrequencia: (frequencia: string) => Desfazer;
  aoUsarTerapia: (terapia: string, conduta: string) => Desfazer;
  aoUsarMetas: (metas: string[]) => Desfazer;
}) {
  const [sugestao, setSugestao] = useState<SugestaoPlano | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [gerando, setGerando] = useState(false);
  const [metasEscolhidas, setMetasEscolhidas] = useState<Set<number>>(new Set());
  const [aplicados, setAplicados] = useState<Map<string, Desfazer>>(new Map());
  const [avisoDesfazer, setAvisoDesfazer] = useState<string | null>(null);
  // Contexto extra da avaliacao: transitorio, nunca gravado no plano.
  const [contexto, setContexto] = useState({ regioes: '', sintomas: '', frequenciaSintomas: '' });
  const idMotivo = useId();
  // Mesma trava do bloco do prontuario: a sugestao de plano e a chamada mais
  // longa das duas (teto de tokens maior), entao e justamente aqui que a
  // terapeuta mais precisa poder desistir sem esperar o servidor.
  const abortRef = useRef<AbortController | null>(null);

  const status = useStatusIa();

  if (!status.disponivel) {
    return null;
  }

  async function gerar() {
    const base = montarCorpo();
    if (!base) {
      setErro(motivoDesabilitado ?? 'Preencha a queixa principal antes de pedir uma sugestão.');
      return;
    }
    setErro(null);
    setAvisoDesfazer(null);
    setGerando(true);
    const controle = new AbortController();
    abortRef.current = controle;
    try {
      const corpo = {
        ...base,
        regioesCorporais: contexto.regioes.trim() || null,
        sintomas: contexto.sintomas.trim() || null,
        frequenciaSintomas: contexto.frequenciaSintomas.trim() || null,
      };
      const nova = await api.post<SugestaoPlano>('/api/ia/sugestoes/plano', corpo, controle.signal);
      setSugestao(nova);
      // Metas vêm todas marcadas: desmarcar o que não serve é menos trabalho
      // que marcar uma a uma.
      setMetasEscolhidas(new Set(nova.metas.map((_, i) => i)));
      setAplicados(new Map());
    } catch (e) {
      // Cancelamento e escolha da terapeuta, nao falha: sai em silencio.
      if (controle.signal.aborted) {
        return;
      }
      setErro(e instanceof ApiError ? e.message : 'Não foi possível gerar a sugestão. Tente novamente.');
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

  function aplicar(chave: string, desfazer: Desfazer) {
    setAvisoDesfazer(null);
    setAplicados((atual) => new Map(atual).set(chave, desfazer));
  }

  function desfazer(chave: string) {
    const acao = aplicados.get(chave);
    if (!acao) return;
    if (acao()) {
      setAvisoDesfazer(null);
      setAplicados((atual) => {
        const proximo = new Map(atual);
        proximo.delete(chave);
        return proximo;
      });
    } else {
      setAvisoDesfazer(
        'O campo foi editado depois de usar a sugestão. Para não apagar o que você escreveu, ajuste o texto diretamente no formulário.',
      );
    }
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

  const botaoGerar = (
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
          'Gerar sugestão'
        )}
      </button>
      {gerando && (
        // Nome proprio: o dialogo do plano tem outro "Cancelar", que descarta
        // o formulario inteiro. Leitor de tela nao pode confundir os dois.
        <button type="button" className="btn btn-ghost btn-sm" onClick={cancelar} aria-label="Cancelar sugestão da IA">
          Cancelar
        </button>
      )}
    </div>
  );

  if (!sugestao) {
    return (
      <div className="ia-convite">
        <div className="ia-convite-texto">
          <p className="ia-rotulo">
            <span className="ia-dot" aria-hidden="true" />
            Assistente de planejamento
          </p>
          <p className="text-sm muted">
            A IA monta um rascunho de frequência, terapia e metas a partir da queixa e do nível de dor.
            Você revisa e usa só o que fizer sentido — o plano pode ser escrito inteiramente à mão.
          </p>
        </div>

        {/* Contexto opcional. Nao faz parte do plano salvo: existe só para
            enriquecer a sugestao, e nada daqui e gravado. */}
        <details className="ia-contexto">
          <summary>Acrescentar dados da avaliação (opcional, não é salvo)</summary>
          <div className="ia-contexto-campos">
            <CampoTexto
              rotulo="Regiões do corpo"
              value={contexto.regioes}
              onChange={(e) => setContexto({ ...contexto, regioes: e.target.value })}
              placeholder="Ex.: trapézio, cervical, joelho direito"
              maxLength={300}
            />
            <CampoTexto
              rotulo="Frequência dos sintomas"
              value={contexto.frequenciaSintomas}
              onChange={(e) => setContexto({ ...contexto, frequenciaSintomas: e.target.value })}
              placeholder="Ex.: diária, no fim do dia"
              maxLength={150}
            />
            <CampoTextoLongo
              rotulo="Sintomas e observações"
              value={contexto.sintomas}
              onChange={(e) => setContexto({ ...contexto, sintomas: e.target.value })}
              placeholder="Ex.: rigidez pela manhã, piora ao dirigir, sem irradiação para o braço"
              rows={2}
              maxLength={1000}
            />
          </div>
        </details>

        <div className="ia-convite-acao">
          {botaoGerar}
          {!habilitado && motivoDesabilitado && (
            <p className="field-hint" id={idMotivo}>
              {motivoDesabilitado}
            </p>
          )}
        </div>

        {gerando && <EsqueletoSugestao linhas={4} />}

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
  const temTerapia = Boolean(
    terapia.modalidade ||
      terapia.objetivo ||
      terapia.tecnicas.length ||
      terapia.regioes.length ||
      terapia.justificativa,
  );

  return (
    <section className="ia-box" aria-labelledby="sugestao-plano-titulo">
      <div className="ia-box-header">
        <span className="ia-dot" aria-hidden="true" />
        <span id="sugestao-plano-titulo">Sugestão gerada por IA — revise antes de aplicar</span>
      </div>

      <div className="ia-secoes">
        {sugestao.frequencia && (
          <SecaoSugestao
            titulo="Frequência"
            aplicado={aplicados.has('frequencia')}
            aoUsar={() => aplicar('frequencia', aoUsarFrequencia(sugestao.frequencia!))}
            aoDesfazer={() => desfazer('frequencia')}
            destino="Frequência recomendada"
          >
            <p className="ia-destaque">{sugestao.frequencia}</p>
          </SecaoSugestao>
        )}

        {temTerapia && (
          <SecaoSugestao
            titulo="Terapia indicada"
            aplicado={aplicados.has('terapia')}
            aoUsar={() => aplicar('terapia', aoUsarTerapia(terapia.modalidade ?? '', montarConduta(terapia)))}
            aoDesfazer={() => desfazer('terapia')}
            destino="Terapia indicada e Conduta"
          >
            {terapia.modalidade && <p className="ia-destaque">{terapia.modalidade}</p>}
            {terapia.objetivo && <Linha rotulo="Objetivo" valor={terapia.objetivo} />}
            {terapia.tecnicas.length > 0 && <Etiquetas rotulo="Técnicas a considerar" itens={terapia.tecnicas} />}
            {terapia.regioes.length > 0 && <Etiquetas rotulo="Regiões" itens={terapia.regioes} />}
            {terapia.duracaoSugerida && <Linha rotulo="Reavaliação" valor={terapia.duracaoSugerida} />}
            {terapia.justificativa && <Linha rotulo="Por que esta sugestão" valor={terapia.justificativa} />}
            {terapia.pontosDeAtencao.length > 0 && (
              <Itens rotulo="Para você avaliar" itens={terapia.pontosDeAtencao} />
            )}
            {terapia.alternativas.length > 0 && <Itens rotulo="Alternativas" itens={terapia.alternativas} />}
          </SecaoSugestao>
        )}

        {sugestao.metas.length > 0 && (
          <SecaoSugestao
            titulo="Objetivos do tratamento"
            aplicado={aplicados.has('metas')}
            desabilitado={metasSelecionadas.length === 0}
            aoUsar={() => aplicar('metas', aoUsarMetas(metasSelecionadas))}
            aoDesfazer={() => desfazer('metas')}
            destino="Metas do tratamento"
          >
            <p className="text-sm muted">Desmarque o que não fizer sentido para este cliente.</p>
            <ul className="ia-metas">
              {sugestao.metas.map((meta, indice) => (
                <li key={`${indice}-${meta}`}>
                  <label className="ia-meta">
                    <input
                      type="checkbox"
                      checked={metasEscolhidas.has(indice)}
                      onChange={() => alternarMeta(indice)}
                      disabled={aplicados.has('metas')}
                    />
                    <span>
                      {indice === 0 && <span className="badge badge-neutral">Principal</span>} {meta}
                    </span>
                  </label>
                </li>
              ))}
            </ul>
          </SecaoSugestao>
        )}
      </div>

      <p className="ia-disclaimer">{sugestao.aviso}</p>

      {avisoDesfazer && (
        <p className="field-hint ia-aviso" role="status">
          {avisoDesfazer}
        </p>
      )}

      <div className="ia-box-actions">
        {botaoGerar}
        <button
          type="button"
          className="btn btn-ghost btn-sm"
          onClick={() => {
            setSugestao(null);
            setAplicados(new Map());
            setAvisoDesfazer(null);
          }}
        >
          Fechar sugestão
        </button>
      </div>

      {gerando && <EsqueletoSugestao linhas={4} />}

      {erro && (
        <p className="field-error" role="alert" style={{ padding: '0 var(--space-4) var(--space-3)' }}>
          {erro}
        </p>
      )}
    </section>
  );
}

/** Bloco da sugestao com a propria acao de usar e de desfazer. */
function SecaoSugestao({
  titulo,
  aplicado,
  desabilitado = false,
  destino,
  aoUsar,
  aoDesfazer,
  children,
}: {
  titulo: string;
  aplicado: boolean;
  desabilitado?: boolean;
  /** Campo do formulario que recebe o trecho: dito no botao, sem surpresa. */
  destino: string;
  aoUsar: () => void;
  aoDesfazer: () => void;
  children: ReactNode;
}) {
  return (
    <section className={`ia-secao${aplicado ? ' ia-secao-aplicada' : ''}`}>
      <div className="ia-secao-topo">
        <h3 className="ia-secao-titulo">{titulo}</h3>
        {aplicado ? (
          <div className="ia-secao-estado">
            <span className="ia-aplicado">
              <IconeFeito />
              Usado no formulário
            </span>
            <button type="button" className="btn btn-ghost btn-sm" onClick={aoDesfazer}>
              Desfazer
            </button>
          </div>
        ) : (
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={aoUsar}
            disabled={desabilitado}
            aria-label={`Usar ${titulo.toLowerCase()} em ${destino}`}
          >
            Usar
          </button>
        )}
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
      <span className="tag-row">
        {itens.map((item, i) => (
          <span key={`${i}-${item}`} className="badge badge-neutral">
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
        {itens.map((item, i) => (
          <li key={`${i}-${item}`}>{item}</li>
        ))}
      </ul>
    </div>
  );
}

/**
 * Transforma a sugestao de terapia no texto de conduta do plano. O que vai
 * para o campo e o que orienta o atendimento; a justificativa e as
 * alternativas ficam so na sugestao, para a terapeuta pesar antes de decidir.
 */
export function montarConduta(t: SugestaoPlano['terapia']): string {
  const partes: string[] = [];
  if (t.objetivo) partes.push(`Objetivo: ${t.objetivo}`);
  if (t.tecnicas.length > 0) partes.push(`Técnicas a considerar: ${t.tecnicas.join(' · ')}`);
  if (t.regioes.length > 0) partes.push(`Regiões: ${t.regioes.join(' · ')}`);
  if (t.duracaoSugerida) partes.push(`Reavaliação: ${t.duracaoSugerida}`);
  if (t.pontosDeAtencao.length > 0) {
    partes.push(`Pontos de atenção: ${t.pontosDeAtencao.join(' · ')}`);
  }
  return partes.join('\n');
}
