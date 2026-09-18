import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { CampoTexto, CampoTextoLongo } from '../../components/Campo';
import { Conteudo, EsqueletoLista, Vazio } from '../../components/Estados';
import { Modal } from '../../components/Modal';
import { SugestaoDePlano } from '../../components/SugestaoDePlano';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { formatarData } from '../../lib/format';
import type { Cliente, OrigemPlano, Plano } from '../../lib/types';
import { useRecurso } from '../../lib/useRecurso';

const FREQUENCIAS = ['1x por semana', '2x por semana', 'Quinzenal', 'Mensal', 'Sob demanda'];

interface Formulario {
  queixaPrincipal: string;
  nivelDor: number;
  frequenciaRecomendada: string;
  terapiaIndicada: string;
  metas: string;
  planoTexto: string;
}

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

  const planos = dados ?? [];
  const vigente = planos[0] ?? null;
  const anteriores = planos.slice(1);

  return (
    <section className="stack">
      <div className="card">
        <div className="card-header">
          <div>
            <h2 className="card-title">Plano vigente</h2>
            {vigente && (
              <p className="text-sm muted">
                Registrado em {formatarData(vigente.createdAt.slice(0, 10))}
                {vigente.origem === 'SUGESTAO_IA_REVISADA' && ' · a partir de sugestao da IA revisada'}
              </p>
            )}
          </div>
          <div className="row" style={{ gap: 'var(--space-2)' }}>
            {vigente && (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  setPlanoBase(vigente);
                  setEditorAberto(true);
                }}
              >
                Editar
              </button>
            )}
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => {
                setPlanoBase(null);
                setEditorAberto(true);
              }}
            >
              {vigente ? 'Nova revisao' : 'Criar plano'}
            </button>
          </div>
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
                titulo="Sem plano terapeutico"
                texto="Registre a queixa, o nivel de dor e a conduta prevista para acompanhar a evolucao do tratamento."
              />
            ) : (
              <div className="card-pad stack">
                <div className="form-grid">
                  <Item rotulo="Queixa principal" valor={vigente.queixaPrincipal} />
                  <Item rotulo="Nivel de dor" valor={`${vigente.nivelDor} / 10`} />
                  <Item rotulo="Terapia indicada" valor={vigente.terapiaIndicada} />
                  <Item rotulo="Frequencia" valor={vigente.frequenciaRecomendada} />
                </div>
                {vigente.planoTexto && (
                  <div>
                    <p className="field-label">Conduta</p>
                    <p
                      className="text-sm"
                      style={{ marginTop: 'var(--space-2)', lineHeight: 1.8, whiteSpace: 'pre-wrap' }}
                    >
                      {vigente.planoTexto}
                    </p>
                  </div>
                )}
                {vigente.metas && <Item rotulo="Metas do tratamento" valor={vigente.metas} />}
              </div>
            )
          }
        </Conteudo>
      </div>

      {anteriores.length > 0 && (
        <div className="card">
          <div className="card-header">
            <h2 className="card-title">Revisoes anteriores</h2>
          </div>
          <div className="list">
            {anteriores.map((plano) => (
              <div key={plano.id} className="list-item" style={{ cursor: 'default' }}>
                <span className="list-item-main">
                  <span className="list-item-title">{formatarData(plano.createdAt.slice(0, 10))}</span>
                  <span className="list-item-meta">
                    Dor {plano.nivelDor}/10 · {plano.terapiaIndicada ?? 'Terapia nao informada'}
                  </span>
                </span>
                {plano.origem === 'SUGESTAO_IA_REVISADA' && (
                  <span className="badge badge-sage">Com apoio da IA</span>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      <EditorPlano
        aberto={editorAberto}
        cliente={cliente}
        plano={planoBase}
        aoFechar={() => setEditorAberto(false)}
        aoSalvar={() => {
          setEditorAberto(false);
          recarregar();
        }}
      />
    </section>
  );
}

function Item({ rotulo, valor }: { rotulo: string; valor: string | null }) {
  return (
    <div>
      <p className="field-label">{rotulo}</p>
      <p className="text-sm" style={{ marginTop: 'var(--space-2)', lineHeight: 1.7 }}>
        {valor ?? '—'}
      </p>
    </div>
  );
}

function EditorPlano({
  aberto,
  cliente,
  plano,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  cliente: Cliente;
  /** Preenchido: edita este registro. Nulo: cria uma nova revisao. */
  plano: Plano | null;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const avisos = useAvisos();
  const editando = plano !== null;

  const [form, setForm] = useState<Formulario>(() => inicial(plano, cliente));
  const [origem, setOrigem] = useState<OrigemPlano>('MANUAL');
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);

  useEffect(() => {
    if (!aberto) return;
    setForm(inicial(plano, cliente));
    setOrigem(plano?.origem ?? 'MANUAL');
    setErro(null);
  }, [aberto, plano, cliente]);

  function definir<K extends keyof Formulario>(campo: K, valor: Formulario[K]) {
    setForm((atual) => ({ ...atual, [campo]: valor }));
  }

  /**
   * Marca que o plano aproveitou uma sugestao revisada. Nao muda quem decide:
   * quem salva continua sendo a terapeuta — isto so torna a origem
   * verificavel depois, no historico de revisoes.
   */
  function marcarOrigemIa() {
    setOrigem('SUGESTAO_IA_REVISADA');
  }

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    if (!form.queixaPrincipal.trim()) {
      setErro('Informe a queixa principal.');
      return;
    }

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
      setErro(e instanceof ApiError ? e.message : 'Nao foi possivel salvar o plano.');
    } finally {
      setSalvando(false);
    }
  }

  return (
    <Modal
      aberto={aberto}
      titulo={editando ? 'Editar plano terapeutico' : 'Novo plano terapeutico'}
      descricao={cliente.nome}
      aoFechar={aoFechar}
      rodape={
        <>
          <button type="button" className="btn btn-secondary" onClick={aoFechar} disabled={salvando}>
            Cancelar
          </button>
          <button type="submit" form="form-plano" className="btn btn-primary" disabled={salvando}>
            {salvando ? 'Salvando...' : 'Salvar plano'}
          </button>
        </>
      }
    >
      <form id="form-plano" className="stack" onSubmit={aoEnviar} noValidate>
        <CampoTextoLongo
          rotulo="Queixa principal"
          obrigatorio
          value={form.queixaPrincipal}
          onChange={(e) => definir('queixaPrincipal', e.target.value)}
          rows={3}
          maxLength={5000}
          required
        />

        <div className="form-grid">
          <CampoTexto
            rotulo={`Nivel de dor: ${form.nivelDor} / 10`}
            type="range"
            min={0}
            max={10}
            step={1}
            value={form.nivelDor}
            onChange={(e) => definir('nivelDor', Number(e.target.value))}
          />
          {/* Campo livre com sugestoes rapidas: o select fixo recusaria a
              frequencia proposta pela IA ("1 a 2 sessoes por semana") e
              obrigaria a terapeuta a escolher a opcao mais proxima. */}
          <CampoTexto
            rotulo="Frequencia recomendada"
            value={form.frequenciaRecomendada}
            onChange={(e) => definir('frequenciaRecomendada', e.target.value)}
            list="frequencias-comuns"
            maxLength={100}
            placeholder="1x por semana"
          />
          <datalist id="frequencias-comuns">
            {FREQUENCIAS.map((f) => (
              <option key={f} value={f} />
            ))}
          </datalist>
        </div>

        <CampoTexto
          rotulo="Terapia indicada"
          value={form.terapiaIndicada}
          onChange={(e) => definir('terapiaIndicada', e.target.value)}
          maxLength={150}
          placeholder="Liberacao Miofascial"
        />

        <SugestaoDePlano
          habilitado={form.queixaPrincipal.trim().length > 0}
          motivoDesabilitado="Informe a queixa principal para receber uma sugestao."
          montarCorpo={() => {
            const queixaPrincipal = form.queixaPrincipal.trim();
            if (!queixaPrincipal) return null;
            return {
              queixaPrincipal,
              nivelDor: form.nivelDor,
              terapiaIndicada: ouNulo(form.terapiaIndicada),
            };
          }}
          aoUsarFrequencia={(frequencia) => {
            definir('frequenciaRecomendada', frequencia);
            marcarOrigemIa();
          }}
          aoUsarTerapia={(terapia, conduta) => {
            if (terapia) definir('terapiaIndicada', terapia);
            // Acrescenta em vez de sobrescrever: o que a terapeuta ja escreveu
            // nao pode desaparecer por causa de um clique.
            definir('planoTexto', juntar(form.planoTexto, conduta));
            marcarOrigemIa();
          }}
          aoUsarMetas={(metas) => {
            definir('metas', juntar(form.metas, metas.join('\n')));
            marcarOrigemIa();
          }}
        />

        <CampoTextoLongo
          rotulo="Conduta / plano"
          value={form.planoTexto}
          onChange={(e) => {
            definir('planoTexto', e.target.value);
          }}
          rows={5}
          maxLength={8000}
          placeholder="Iniciar com 4 sessoes de liberacao miofascial focadas em trapezio e cervical..."
        />

        <CampoTextoLongo
          rotulo="Metas do tratamento"
          value={form.metas}
          onChange={(e) => definir('metas', e.target.value)}
          rows={2}
          maxLength={2000}
          placeholder="Reducao das dores cervicais · Melhora da qualidade de vida"
        />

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
