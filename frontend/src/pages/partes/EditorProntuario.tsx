import { type FormEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CampoTexto, CampoTextoLongo } from '../../components/Campo';
import { EsqueletoFormulario, Erro } from '../../components/Estados';
import { ConfirmarAcao, Modal } from '../../components/Modal';
import { SugestaoIA } from '../../components/SugestaoIA';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { formatarDataExtenso, formatarDiaMes, formatarHora } from '../../lib/format';
import type { Agendamento, Prontuario } from '../../lib/types';
import { useRecurso } from '../../lib/useRecurso';

interface Formulario {
  queixaPaciente: string;
  terapiaRealizada: string;
  tecnicasUtilizadas: string;
  musculosTrabalhados: string;
  materiaisUtilizados: string;
  feedbackPos: string;
  observacoesProximaSessao: string;
}

/**
 * Ficha clinica de uma sessao.
 *
 * Abre igual de qualquer lugar (dashboard, agenda, ficha do cliente): recebe
 * so a sessao e busca sozinho os prontuarios do cliente. Com eles descobre se
 * esta sessao ja tem registro e qual foi a anotacao deixada na sessao
 * anterior — o recado que a terapeuta escreveu para si mesma e precisa ler
 * antes de comecar.
 *
 * Os campos seguem a ordem do atendimento: antes, durante, depois.
 *
 * A sugestao da IA aparece como bloco separado junto das tecnicas: ela nunca
 * escreve no campo sozinha.
 */
export function EditorProntuario({
  aberto,
  sessao,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  sessao: Agendamento;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const buscar = useCallback(
    (sinal: AbortSignal) => api.get<Prontuario[]>(`/api/clientes/${sessao.clienteId}/prontuarios`, sinal),
    [sessao.clienteId],
  );
  const { dados, carregando, erro, recarregar } = useRecurso(buscar, [sessao.clienteId, aberto], {
    habilitado: aberto,
  });

  const { atual, anterior } = useMemo(() => localizar(dados ?? [], sessao), [dados, sessao]);
  const titulo = atual ? 'Prontuário da sessão' : 'Registrar prontuário';
  const descricao = `${sessao.nomeCliente} · ${formatarDataExtenso(sessao.data)}, ${formatarHora(sessao.hora)}`;

  if (erro || carregando || !dados) {
    return (
      <Modal aberto={aberto} titulo={titulo} descricao={descricao} aoFechar={aoFechar}>
        {erro ? <Erro erro={erro} aoTentarNovamente={recarregar} /> : <EsqueletoFormulario campos={4} />}
      </Modal>
    );
  }

  return (
    <Ficha
      // Remonta ao trocar de sessao: o formulario nasce do registro certo.
      key={`${sessao.id}-${atual?.id ?? 'novo'}`}
      aberto={aberto}
      titulo={titulo}
      descricao={descricao}
      sessao={sessao}
      prontuario={atual}
      anterior={anterior}
      aoFechar={aoFechar}
      aoSalvar={aoSalvar}
    />
  );
}

function Ficha({
  aberto,
  titulo,
  descricao,
  sessao,
  prontuario,
  anterior,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  titulo: string;
  descricao: string;
  sessao: Agendamento;
  prontuario: Prontuario | null;
  anterior: Prontuario | null;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const avisos = useAvisos();
  const editando = prontuario !== null;

  const [form, setForm] = useState<Formulario>(() => paraFormulario(prontuario, sessao));
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  // Trava imediata contra envio duplo: o estado so muda no proximo render.
  const travaRef = useRef(false);
  const [confirmandoExclusao, setConfirmandoExclusao] = useState(false);
  // O modal fecha enquanto a exclusao e confirmada; lembrar que ja houve digitacao
  // evita perder a protecao quando a pessoa volta atras.
  const [mexeu, setMexeu] = useState(false);

  useEffect(() => {
    if (aberto) setErro(null);
  }, [aberto]);

  function definir<K extends keyof Formulario>(campo: K, valor: Formulario[K]) {
    setForm((atual) => ({ ...atual, [campo]: valor }));
  }

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    const dados = {
      queixaPaciente: ouNulo(form.queixaPaciente),
      terapiaRealizada: ouNulo(form.terapiaRealizada),
      tecnicasUtilizadas: ouNulo(form.tecnicasUtilizadas),
      musculosTrabalhados: ouNulo(form.musculosTrabalhados),
      materiaisUtilizados: ouNulo(form.materiaisUtilizados),
      feedbackPos: ouNulo(form.feedbackPos),
      observacoesProximaSessao: ouNulo(form.observacoesProximaSessao),
      duracao: null,
    };

    if (Object.values(dados).every((v) => v === null)) {
      setErro('Preencha ao menos um campo para registrar a sessão.');
      return;
    }

    if (travaRef.current) return;

    travaRef.current = true;

    setSalvando(true);
    try {
      if (editando) {
        await api.put(`/api/prontuarios/${prontuario.id}`, dados);
        avisos.sucesso('Prontuário atualizado.');
      } else {
        await api.post('/api/prontuarios', { agendamentoId: sessao.id, dados });
        avisos.sucesso('Prontuário registrado.');
      }
      aoSalvar();
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Não foi possível salvar o prontuário. Tente novamente.');
    } finally {
      travaRef.current = false;
      setSalvando(false);
    }
  }

  async function excluir() {
    if (!prontuario) return;
    if (travaRef.current) return;
    travaRef.current = true;
    setSalvando(true);
    try {
      await api.delete(`/api/prontuarios/${prontuario.id}`);
      avisos.sucesso('Prontuário excluído.');
      setConfirmandoExclusao(false);
      aoSalvar();
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Não foi possível excluir o prontuário.');
    } finally {
      travaRef.current = false;
      setSalvando(false);
    }
  }

  return (
    <>
      <Modal
        aberto={aberto && !confirmandoExclusao}
        titulo={titulo}
        descricao={descricao}
        aoFechar={aoFechar}
        protegerAlteracoes
        aoAlterar={() => setMexeu(true)}
        jaAlterado={mexeu}
        rodape={(fechar) => (
          <>
            {editando && (
              <button
                type="button"
                className="btn btn-danger modal-footer-esquerda"
                onClick={() => setConfirmandoExclusao(true)}
                disabled={salvando}
              >
                Excluir
              </button>
            )}
            <button type="button" className="btn btn-secondary" onClick={fechar} disabled={salvando}>
              Cancelar
            </button>
            <button type="submit" form="form-prontuario" className="btn btn-primary" disabled={salvando}>
              {salvando ? (
                <>
                  <span className="spinner" aria-hidden="true" />
                  Salvando…
                </>
              ) : (
                'Salvar prontuário'
              )}
            </button>
          </>
        )}
      >
        <form id="form-prontuario" className="stack-lg" onSubmit={aoEnviar} noValidate>
          {anterior?.observacoesProximaSessao && (
            <aside className="nota-anterior" aria-label="Anotação da sessão anterior">
              <p className="nota-anterior-rotulo">
                Anotado na sessão anterior · {formatarDiaMes(anterior.dataSessao)}
              </p>
              <p className="nota-anterior-texto">{anterior.observacoesProximaSessao}</p>
            </aside>
          )}

          <fieldset className="form-section">
            <legend className="form-section-title">Antes da sessão</legend>
            <CampoTextoLongo
              rotulo="Queixas do paciente"
              value={form.queixaPaciente}
              onChange={(e) => definir('queixaPaciente', e.target.value)}
              placeholder="Ex.: dor no trapézio e no joelho direito, pior após jornada longa."
              rows={3}
              maxLength={5000}
            />
          </fieldset>

          <fieldset className="form-section">
            <legend className="form-section-title">Na sessão</legend>
            <CampoTexto
              rotulo="Terapia realizada"
              value={form.terapiaRealizada}
              onChange={(e) => definir('terapiaRealizada', e.target.value)}
              maxLength={2000}
            />

            <SugestaoIA
              titulo="Técnicas e regiões"
              caminho="/api/ia/sugestoes/tecnicas"
              habilitado={form.queixaPaciente.trim().length > 0}
              motivoDesabilitado="Descreva a queixa do paciente para pedir uma sugestão."
              montarCorpo={() => {
                const queixa = form.queixaPaciente.trim();
                if (!queixa) return null;
                return { queixa, terapiaIndicada: form.terapiaRealizada.trim() || sessao.tipoTerapia };
              }}
              aoUsar={(texto) =>
                // Nunca sobrescreve em silencio: a sugestao entra depois do
                // que a terapeuta ja escreveu.
                definir(
                  'tecnicasUtilizadas',
                  form.tecnicasUtilizadas.trim() ? `${form.tecnicasUtilizadas.trim()}\n${texto}` : texto,
                )
              }
            />

            <CampoTextoLongo
              rotulo="Técnicas utilizadas"
              value={form.tecnicasUtilizadas}
              onChange={(e) => definir('tecnicasUtilizadas', e.target.value)}
              rows={3}
              maxLength={5000}
            />

            <div className="form-grid">
              <CampoTextoLongo
                rotulo="Músculos trabalhados"
                value={form.musculosTrabalhados}
                onChange={(e) => definir('musculosTrabalhados', e.target.value)}
                rows={2}
                maxLength={2000}
                placeholder="Ex.: trapézio · levantador da escápula"
              />
              <CampoTextoLongo
                rotulo="Materiais utilizados"
                value={form.materiaisUtilizados}
                onChange={(e) => definir('materiaisUtilizados', e.target.value)}
                rows={2}
                maxLength={2000}
                placeholder="Ex.: agulhas (10 un.) · tape"
              />
            </div>
          </fieldset>

          <fieldset className="form-section">
            <legend className="form-section-title">Depois</legend>
            <CampoTextoLongo
              rotulo="Como o paciente saiu"
              value={form.feedbackPos}
              onChange={(e) => definir('feedbackPos', e.target.value)}
              rows={2}
              maxLength={5000}
              placeholder="Ex.: alívio imediato, sensação de leveza na cervical."
            />
            <CampoTextoLongo
              rotulo="Para a próxima sessão"
              dica="Aparece no topo do próximo prontuário deste cliente."
              value={form.observacoesProximaSessao}
              onChange={(e) => definir('observacoesProximaSessao', e.target.value)}
              rows={2}
              maxLength={5000}
              placeholder="Ex.: focar no joelho direito; avaliar pedras quentes na lombar."
            />
          </fieldset>

          {erro && (
            <p className="field-error" role="alert">
              {erro}
            </p>
          )}
        </form>
      </Modal>

      <ConfirmarAcao
        aberto={confirmandoExclusao}
        titulo="Excluir prontuário"
        mensagem="O registro clínico desta sessão será removido permanentemente. Esta ação não pode ser desfeita."
        rotuloConfirmar="Excluir prontuário"
        processando={salvando}
        aoConfirmar={() => void excluir()}
        aoCancelar={() => setConfirmandoExclusao(false)}
      />
    </>
  );
}

/** O registro desta sessao e o ultimo registro anterior a ela. */
function localizar(prontuarios: Prontuario[], sessao: Agendamento) {
  const atual = prontuarios.find((p) => p.agendamentoId === sessao.id) ?? null;
  const chave = (data: string, hora: string) => `${data}T${hora}`;
  const referencia = chave(sessao.data, sessao.hora);
  const anterior =
    prontuarios
      .filter((p) => p.agendamentoId !== sessao.id && chave(p.dataSessao, p.horaSessao) < referencia)
      .sort((a, b) => chave(b.dataSessao, b.horaSessao).localeCompare(chave(a.dataSessao, a.horaSessao)))[0] ??
    null;
  return { atual, anterior };
}

function ouNulo(valor: string): string | null {
  const limpo = valor.trim();
  return limpo === '' ? null : limpo;
}

function paraFormulario(p: Prontuario | null, sessao: Agendamento): Formulario {
  if (!p) {
    // Registro novo ja traz a terapia marcada na agenda: na maioria das
    // vezes e exatamente o que foi feito, e editar e mais rapido que digitar.
    return {
      queixaPaciente: '',
      terapiaRealizada: sessao.tipoTerapia,
      tecnicasUtilizadas: '',
      musculosTrabalhados: '',
      materiaisUtilizados: '',
      feedbackPos: '',
      observacoesProximaSessao: '',
    };
  }
  return {
    queixaPaciente: p.queixaPaciente ?? '',
    terapiaRealizada: p.terapiaRealizada ?? '',
    tecnicasUtilizadas: p.tecnicasUtilizadas ?? '',
    musculosTrabalhados: p.musculosTrabalhados ?? '',
    materiaisUtilizados: p.materiaisUtilizados ?? '',
    feedbackPos: p.feedbackPos ?? '',
    observacoesProximaSessao: p.observacoesProximaSessao ?? '',
  };
}
