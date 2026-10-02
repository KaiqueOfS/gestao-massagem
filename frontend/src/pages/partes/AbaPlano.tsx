import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { CampoTexto, CampoTextoLongo } from '../../components/Campo';
import { Conteudo, EsqueletoLista, Vazio } from '../../components/Estados';
import { Modal } from '../../components/Modal';
import { SugestaoDePlano, type Desfazer } from '../../components/SugestaoDePlano';
import { useStatusIa } from '../../components/SugestaoIA';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { formatarData } from '../../lib/format';
import type { Cliente, OrigemPlano, Plano } from '../../lib/types';
import { useRecurso } from '../../lib/useRecurso';

const FREQUENCIAS = ['1x por semana', '2x por semana', 'Quinzenal', 'Mensal', 'Sob demanda'];

/** Limites do backend (SalvarPlanoRequest): aplicar a IA nunca pode estourá-los. */
const LIMITE = { frequenciaRecomendada: 100, terapiaIndicada: 150, metas: 2000, planoTexto: 8000 };

interface Formulario {
  queixaPrincipal: string;
  nivelDor: number;
  frequenciaRecomendada: string;
  terapiaIndicada: string;
  metas: string;
  planoTexto: string;
}

type CampoTextual = Exclude<keyof Formulario, 'nivelDor'>;

const AVISO_CAMPO_IA = 'Inclui texto sugerido pela IA — revise antes de salvar.';

/**
 * Aba Plano terapeutico.
 *
 * Cada revisao do plano e um registro novo: o plano vigente e o mais
 * recente, e as versoes anteriores ficam visiveis como historico de conduta.
 */
export function AbaPlano({ cliente }: { cliente: Cliente }) {
  const [editorAberto, setEditorAberto] = useState(false);
  const [planoBase, setPlanoBase] = useState<Plano | null>(null);

  const buscar = useCallback(
    (sinal: AbortSignal) => api.get<Plano[]>(`/api/clientes/${cliente.id}/planos`, sinal),
    [cliente.id],
  );
  const { dados, carregando, erro, recarregar } = useRecurso(buscar, [cliente.id]);
  // Com a IA desligada o assistente nem aparece no editor; prometer a
  // sugestao aqui mandaria a terapeuta procurar um botao que nao existe.
  const ia = useStatusIa();

  const planos = dados ?? [];
  const vigente = planos[0] ?? null;
  const anteriores = planos.slice(1);

  function abrirEditor(base: Plano | null) {
    setPlanoBase(base);
    setEditorAberto(true);
  }

  return (
    <section className="stack">
      <div className="card">
        <div className="card-header">
          <div>
            <h2 className="card-title">Plano vigente</h2>
            {vigente && (
              <div className="row" style={{ gap: 'var(--space-2)', marginTop: 'var(--space-1)' }}>
                <span className="text-sm muted">Registrado em {formatarData(vigente.createdAt.slice(0, 10))}</span>
                {vigente.origem === 'SUGESTAO_IA_REVISADA' && <EtiquetaApoioIa />}
              </div>
            )}
          </div>
          {vigente && (
            <div className="row" style={{ gap: 'var(--space-2)' }}>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => abrirEditor(vigente)}>
                Corrigir
              </button>
              <button type="button" className="btn btn-primary btn-sm" onClick={() => abrirEditor(null)}>
                Nova revisão
              </button>
            </div>
          )}
        </div>

        <Conteudo
          carregando={carregando}
          erro={erro}
          dados={dados}
          recarregar={recarregar}
          esqueleto={<EsqueletoLista linhas={2} />}
        >
          {() =>
            !vigente ? (
              <Vazio
                titulo="Sem plano terapêutico"
                texto={
                  'Registre a queixa, o nível de dor e a conduta prevista para acompanhar a evolução do tratamento.' +
                  (ia.disponivel ? ' A IA pode sugerir um rascunho, se você quiser.' : '')
                }
                acao={
                  <button type="button" className="btn btn-primary btn-sm" onClick={() => abrirEditor(null)}>
                    Criar plano
                  </button>
                }
              />
            ) : (
              <div className="card-pad stack">
                <dl className="plano-resumo">
                  <Item rotulo="Queixa principal" valor={vigente.queixaPrincipal} largo />
                  <Item rotulo="Nível de dor" valor={`${vigente.nivelDor} de 10`} />
                  <Item rotulo="Frequência" valor={vigente.frequenciaRecomendada} />
                  <Item rotulo="Terapia indicada" valor={vigente.terapiaIndicada} largo />
                  {vigente.planoTexto && <Item rotulo="Conduta" valor={vigente.planoTexto} largo />}
                  {vigente.metas && <ItemLista rotulo="Metas do tratamento" valor={vigente.metas} />}
                </dl>
              </div>
            )
          }
        </Conteudo>
      </div>

      {anteriores.length > 0 && (
        <div className="card">
          <div className="card-header">
            <h2 className="card-title">Revisões anteriores</h2>
          </div>
          <div className="list">
            {anteriores.map((plano) => (
              <div key={plano.id} className="list-item" style={{ cursor: 'default' }}>
                <span className="list-item-main">
                  <span className="list-item-title">{formatarData(plano.createdAt.slice(0, 10))}</span>
                  <span className="list-item-meta">
                    Dor {plano.nivelDor}/10 · {plano.terapiaIndicada ?? 'Terapia não informada'}
                  </span>
                </span>
                {plano.origem === 'SUGESTAO_IA_REVISADA' && <EtiquetaApoioIa />}
              </div>
            ))}
          </div>
        </div>
      )}

      {editorAberto && (
        <EditorPlano
          cliente={cliente}
          plano={planoBase}
          aoFechar={() => setEditorAberto(false)}
          aoSalvar={() => {
            setEditorAberto(false);
            recarregar();
          }}
        />
      )}
    </section>
  );
}

/** Origem verificavel: o plano partiu de uma sugestao que a terapeuta revisou. */
function EtiquetaApoioIa() {
  return (
    <span className="badge badge-ia" title="Partiu de uma sugestão da IA revisada por você">
      <span className="ia-dot" aria-hidden="true" />
      Com apoio da IA
    </span>
  );
}

function Item({ rotulo, valor, largo = false }: { rotulo: string; valor: string | null; largo?: boolean }) {
  return (
    <div className={largo ? 'plano-item plano-item-largo' : 'plano-item'}>
      <dt className="field-label">{rotulo}</dt>
      <dd className="plano-valor">{valor ?? '—'}</dd>
    </div>
  );
}

/** Metas sao gravadas uma por linha: lidas como lista, nao como paragrafo. */
function ItemLista({ rotulo, valor }: { rotulo: string; valor: string }) {
  const itens = valor
    .split('\n')
    .map((linha) => linha.trim())
    .filter(Boolean);
  return (
    <div className="plano-item plano-item-largo">
      <dt className="field-label">{rotulo}</dt>
      <dd className="plano-valor">
        {itens.length > 1 ? (
          <ul className="plano-lista">
            {itens.map((item, i) => (
              <li key={`${i}-${item}`}>{item}</li>
            ))}
          </ul>
        ) : (
          valor
        )}
      </dd>
    </div>
  );
}

function EditorPlano({
  cliente,
  plano,
  aoFechar,
  aoSalvar,
}: {
  cliente: Cliente;
  /** Preenchido: corrige este registro. Nulo: cria uma nova revisao. */
  plano: Plano | null;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const avisos = useAvisos();
  const editando = plano !== null;

  const [form, setForm] = useState<Formulario>(() => inicial(plano, cliente));
  const [camposComIa, setCamposComIa] = useState<Set<CampoTextual>>(new Set());
  const [erroQueixa, setErroQueixa] = useState<string | undefined>();
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  // Trava imediata contra envio duplo: o estado so muda no proximo render.
  const travaRef = useRef(false);

  // O formulario mais recente, lido pelas funcoes de desfazer: elas sao
  // criadas no clique em "Usar" e rodam depois, quando o estado ja mudou.
  const formRef = useRef(form);
  useEffect(() => {
    formRef.current = form;
  }, [form]);

  function definir<K extends keyof Formulario>(campo: K, valor: Formulario[K]) {
    setForm((atual) => ({ ...atual, [campo]: valor }));
  }

  /**
   * Aplica um trecho sugerido em alguns campos e devolve como desfazer. O
   * desfazer so age se cada campo ainda tem exatamente o texto que a
   * aplicacao produziu: se a terapeuta editou depois, desfazer apagaria o
   * trabalho dela — entao recusa, e a interface explica.
   */
  function aplicarSugestao(novos: Partial<Record<CampoTextual, string>>): Desfazer {
    const anteriores = { ...formRef.current };
    const aplicados = Object.fromEntries(
      Object.entries(novos).map(([campo, valor]) => [
        campo,
        (valor as string).slice(0, LIMITE[campo as keyof typeof LIMITE] ?? 5000),
      ]),
    ) as Partial<Record<CampoTextual, string>>;

    setForm((atual) => ({ ...atual, ...aplicados }));
    setCamposComIa((atual) => new Set([...atual, ...(Object.keys(aplicados) as CampoTextual[])]));

    return () => {
      const agora = formRef.current;
      const intacto = (Object.keys(aplicados) as CampoTextual[]).every((c) => agora[c] === aplicados[c]);
      if (!intacto) return false;
      setForm((atual) => {
        const restaurado = { ...atual };
        for (const c of Object.keys(aplicados) as CampoTextual[]) restaurado[c] = anteriores[c];
        return restaurado;
      });
      setCamposComIa((atual) => {
        const proximo = new Set(atual);
        for (const c of Object.keys(aplicados) as CampoTextual[]) proximo.delete(c);
        return proximo;
      });
      return true;
    };
  }

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    if (!form.queixaPrincipal.trim()) {
      setErroQueixa('Informe a queixa principal — ela é o ponto de partida do plano.');
      return;
    }
    setErroQueixa(undefined);

    if (travaRef.current) return;

    travaRef.current = true;

    setSalvando(true);
    const corpo = {
      queixaPrincipal: form.queixaPrincipal.trim(),
      nivelDor: form.nivelDor,
      frequenciaRecomendada: ouNulo(form.frequenciaRecomendada),
      terapiaIndicada: ouNulo(form.terapiaIndicada),
      metas: ouNulo(form.metas),
      planoTexto: ouNulo(form.planoTexto),
      origem,
    };

    try {
      if (editando) {
        await api.put(`/api/planos/${plano.id}`, corpo);
        avisos.sucesso('Plano atualizado.');
      } else {
        await api.post(`/api/clientes/${cliente.id}/planos`, corpo);
        avisos.sucesso('Plano registrado.');
      }
      aoSalvar();
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Não foi possível salvar o plano. Tente novamente.');
    } finally {
      travaRef.current = false;
      setSalvando(false);
    }
  }

  // Origem verificavel no historico: basta um campo vindo da IA (ou o plano
  // corrigido ja ter partido dela). Desfazer tudo volta a ser manual.
  const origem: OrigemPlano =
    plano?.origem === 'SUGESTAO_IA_REVISADA' || camposComIa.size > 0 ? 'SUGESTAO_IA_REVISADA' : 'MANUAL';

  const dicaIa = (campo: CampoTextual) => (camposComIa.has(campo) ? AVISO_CAMPO_IA : undefined);

  return (
    <Modal
      aberto
      titulo={editando ? 'Corrigir plano terapêutico' : 'Novo plano terapêutico'}
      descricao={
        editando
          ? `${cliente.nome} · altera o plano vigente, sem criar revisão`
          : `${cliente.nome} · o plano atual vira histórico`
      }
      aoFechar={aoFechar}
      protegerAlteracoes
      rodape={(fechar) => (
        <>
          <button type="button" className="btn btn-secondary" onClick={fechar} disabled={salvando}>
            Cancelar
          </button>
          <button type="submit" form="form-plano" className="btn btn-primary" disabled={salvando}>
            {salvando ? (
              <>
                <span className="spinner" aria-hidden="true" />
                Salvando…
              </>
            ) : (
              'Salvar plano'
            )}
          </button>
        </>
      )}
    >
      <form id="form-plano" className="stack-lg" onSubmit={aoEnviar} noValidate>
        <fieldset className="form-section">
          <legend className="form-section-title">Avaliação</legend>
          <CampoTextoLongo
            rotulo="Queixa principal"
            obrigatorio
            erro={erroQueixa}
            value={form.queixaPrincipal}
            onChange={(e) => definir('queixaPrincipal', e.target.value)}
            rows={3}
            maxLength={5000}
            required
          />

          <div className="field">
            <label className="field-label" htmlFor="nivel-dor">
              Nível de dor
            </label>
            <div className="escala-dor">
              <input
                id="nivel-dor"
                type="range"
                min={0}
                max={10}
                step={1}
                value={form.nivelDor}
                onChange={(e) => definir('nivelDor', Number(e.target.value))}
                aria-valuetext={`${form.nivelDor} de 10`}
              />
              <output htmlFor="nivel-dor" className="escala-dor-valor">
                {form.nivelDor}
                <span className="muted"> / 10</span>
              </output>
            </div>
          </div>
        </fieldset>

        {/* A IA fica entre a avaliacao e a conduta: le o que ja foi informado
            acima e oferece rascunho para os campos abaixo. */}
        <SugestaoDePlano
          habilitado={form.queixaPrincipal.trim().length > 0}
          motivoDesabilitado="Informe a queixa principal para gerar uma sugestão."
          montarCorpo={() => {
            const queixaPrincipal = form.queixaPrincipal.trim();
            if (!queixaPrincipal) return null;
            return {
              queixaPrincipal,
              nivelDor: form.nivelDor,
              terapiaIndicada: ouNulo(form.terapiaIndicada),
            };
          }}
          aoUsarFrequencia={(frequencia) => aplicarSugestao({ frequenciaRecomendada: frequencia })}
          aoUsarTerapia={(terapia, conduta) =>
            // Acrescenta a conduta em vez de sobrescrever: o que a terapeuta ja
            // escreveu nao pode desaparecer por causa de um clique.
            aplicarSugestao({
              ...(terapia ? { terapiaIndicada: terapia } : {}),
              planoTexto: juntar(formRef.current.planoTexto, conduta),
            })
          }
          aoUsarMetas={(metas) => aplicarSugestao({ metas: juntar(formRef.current.metas, metas.join('\n')) })}
        />

        <fieldset className="form-section">
          <legend className="form-section-title">Conduta</legend>

          <div className="field">
            <CampoTexto
              rotulo="Frequência recomendada"
              value={form.frequenciaRecomendada}
              onChange={(e) => definir('frequenciaRecomendada', e.target.value)}
              maxLength={LIMITE.frequenciaRecomendada}
              placeholder="Ex.: 1 a 2 sessões por semana"
              dica={dicaIa('frequenciaRecomendada')}
            />
            {/* Atalhos visiveis em vez de datalist: a lista escondida do
                navegador nao aparece no celular e ninguem sabe que existe. */}
            <div className="atalhos" role="group" aria-label="Frequências comuns">
              {FREQUENCIAS.map((f) => (
                <button
                  key={f}
                  type="button"
                  className="atalho"
                  aria-pressed={form.frequenciaRecomendada === f}
                  onClick={() => definir('frequenciaRecomendada', f)}
                >
                  {f}
                </button>
              ))}
            </div>
          </div>

          <CampoTexto
            rotulo="Terapia indicada"
            value={form.terapiaIndicada}
            onChange={(e) => definir('terapiaIndicada', e.target.value)}
            maxLength={LIMITE.terapiaIndicada}
            placeholder="Ex.: Liberação miofascial"
            dica={dicaIa('terapiaIndicada')}
          />

          <CampoTextoLongo
            rotulo="Conduta / plano"
            value={form.planoTexto}
            onChange={(e) => definir('planoTexto', e.target.value)}
            rows={5}
            maxLength={LIMITE.planoTexto}
            placeholder="Ex.: iniciar com 4 sessões de liberação miofascial focadas em trapézio e cervical…"
            dica={dicaIa('planoTexto')}
          />

          <CampoTextoLongo
            rotulo="Metas do tratamento"
            value={form.metas}
            onChange={(e) => definir('metas', e.target.value)}
            rows={3}
            maxLength={LIMITE.metas}
            placeholder={'Uma por linha. Ex.:\nReduzir a dor cervical\nVoltar a dirigir sem desconforto'}
            dica={dicaIa('metas') ?? 'Uma meta por linha; a primeira é a principal.'}
          />
        </fieldset>

        {erro && (
          <p className="field-error" role="alert">
            {erro}
          </p>
        )}
      </form>
    </Modal>
  );
}

function ouNulo(valor: string): string | null {
  const limpo = valor.trim();
  return limpo === '' ? null : limpo;
}

function inicial(plano: Plano | null, cliente: Cliente): Formulario {
  if (plano) {
    return {
      queixaPrincipal: plano.queixaPrincipal,
      nivelDor: plano.nivelDor,
      frequenciaRecomendada: plano.frequenciaRecomendada ?? '',
      terapiaIndicada: plano.terapiaIndicada ?? '',
      metas: plano.metas ?? '',
      planoTexto: plano.planoTexto ?? '',
    };
  }
  // Plano novo ja comeca com a queixa do cadastro: e o ponto de partida
  // natural, e evita redigitar o que ja foi informado.
  return {
    queixaPrincipal: cliente.queixaPrincipal ?? '',
    nivelDor: 5,
    frequenciaRecomendada: '',
    terapiaIndicada: '',
    metas: '',
    planoTexto: '',
  };
}

/**
 * Acrescenta um trecho ao que ja esta no campo, sem apagar nada. Aplicar uma
 * sugestao nunca pode custar a terapeuta o texto que ela ja tinha escrito.
 */
function juntar(atual: string, novo: string): string {
  const existente = atual.trim();
  const acrescimo = novo.trim();
  if (!acrescimo) return atual;
  if (!existente) return acrescimo;
  return `${existente}\n${acrescimo}`;
}
