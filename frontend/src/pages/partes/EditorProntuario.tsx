import { useEffect, useState, type FormEvent } from 'react';
import { CampoTextoLongo } from '../../components/Campo';
import { ConfirmarAcao, Modal } from '../../components/Modal';
import { SugestaoIA } from '../../components/SugestaoIA';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { formatarDataExtenso, formatarHora } from '../../lib/format';
import type { Agendamento, Cliente, Prontuario } from '../../lib/types';

interface Formulario {
  queixaPaciente: string;
  terapiaRealizada: string;
  tecnicasUtilizadas: string;
  musculosTrabalhados: string;
  materiaisUtilizados: string;
  feedbackPos: string;
  observacoesProximaSessao: string;
}

const VAZIO: Formulario = {
  queixaPaciente: '',
  terapiaRealizada: '',
  tecnicasUtilizadas: '',
  musculosTrabalhados: '',
  materiaisUtilizados: '',
  feedbackPos: '',
  observacoesProximaSessao: '',
};

/**
 * Ficha clinica de uma sessao.
 *
 * A sugestao da IA aparece ao lado do campo de tecnicas, como bloco
 * separado: ela nunca escreve no campo sozinha. So o clique em "Usar esta
 * sugestao" move o texto para la, e mesmo entao a terapeuta pode editar
 * livremente antes de salvar.
 */
export function EditorProntuario({
  aberto,
  sessao,
  prontuario,
  cliente,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  sessao: Agendamento;
  prontuario: Prontuario | null;
  cliente: Cliente;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const avisos = useAvisos();
  const editando = prontuario !== null;

  const [form, setForm] = useState<Formulario>(VAZIO);
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  const [confirmandoExclusao, setConfirmandoExclusao] = useState(false);

  useEffect(() => {
    if (!aberto) return;
    setForm(prontuario ? paraFormulario(prontuario) : { ...VAZIO, queixaPaciente: '' });
    setErro(null);
  }, [aberto, prontuario]);

  function definir<K extends keyof Formulario>(campo: K, valor: Formulario[K]) {
    setForm((atual) => ({ ...atual, [campo]: valor }));
  }

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);
    setSalvando(true);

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

    try {
      if (editando) {
        await api.put(`/api/prontuarios/${prontuario.id}`, dados);
        avisos.sucesso('Prontuario atualizado.');
      } else {
        await api.post('/api/prontuarios', { agendamentoId: sessao.id, dados });
        avisos.sucesso('Prontuario registrado.');
      }
      aoSalvar();
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Nao foi possivel salvar o prontuario.');
    } finally {
      setSalvando(false);
    }
  }

  async function excluir() {
    if (!prontuario) return;
    setSalvando(true);
    try {
      await api.delete(`/api/prontuarios/${prontuario.id}`);
      avisos.sucesso('Prontuario excluido.');
      setConfirmandoExclusao(false);
      aoSalvar();
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Nao foi possivel excluir o prontuario.');
    } finally {
      setSalvando(false);
    }
  }

  return (
    <>
      <Modal
        aberto={aberto && !confirmandoExclusao}
        titulo={editando ? 'Prontuario da sessao' : 'Registrar prontuario'}
        descricao={`${formatarDataExtenso(sessao.data)} · ${formatarHora(sessao.hora)} · ${sessao.tipoTerapia}`}
        aoFechar={aoFechar}
        rodape={
          <>
            {editando && (
              <button
                type="button"
                className="btn btn-danger"
                onClick={() => setConfirmandoExclusao(true)}
                disabled={salvando}
                style={{ marginRight: 'auto' }}
              >
                Excluir
              </button>
            )}
            <button type="button" className="btn btn-secondary" onClick={aoFechar} disabled={salvando}>
              Cancelar
            </button>
            <button type="submit" form="form-prontuario" className="btn btn-primary" disabled={salvando}>
              {salvando ? 'Salvando...' : 'Salvar prontuario'}
            </button>
          </>
        }
      >
        <form id="form-prontuario" className="stack" onSubmit={aoEnviar} noValidate>
          <CampoTextoLongo
            rotulo="Queixas do paciente"
            value={form.queixaPaciente}
            onChange={(e) => definir('queixaPaciente', e.target.value)}
            placeholder="Dores no trapezio e joelho direito. Tensao cervical apos jornada longa."
            rows={3}
            maxLength={5000}
          />

          <SugestaoIA
            titulo="Tecnicas e regioes"
            caminho="/api/ia/sugestoes/tecnicas"
            habilitado={form.queixaPaciente.trim().length > 0}
            motivoDesabilitado="Descreva a queixa do paciente para receber uma sugestao."
            montarCorpo={() => {
              const queixa = form.queixaPaciente.trim();
              if (!queixa) return null;
              return { queixa, terapiaIndicada: sessao.tipoTerapia };
            }}
            aoUsar={(texto) =>
              // Nunca sobrescreve em silencio: se ja havia texto, a sugestao
              // entra depois do que a terapeuta escreveu.
              definir(
                'tecnicasUtilizadas',
                form.tecnicasUtilizadas.trim()
                  ? `${form.tecnicasUtilizadas.trim()}\n${texto}`
                  : texto,
              )
            }
          />

          <CampoTextoLongo
            rotulo="Tecnicas utilizadas"
            value={form.tecnicasUtilizadas}
            onChange={(e) => definir('tecnicasUtilizadas', e.target.value)}
            rows={3}
            maxLength={5000}
          />

          <div className="form-grid">
            <CampoTextoLongo
              rotulo="Terapia realizada"
              value={form.terapiaRealizada}
              onChange={(e) => definir('terapiaRealizada', e.target.value)}
              rows={2}
              maxLength={2000}
              placeholder={cliente.queixaPrincipal ? undefined : 'Liberacao Miofascial + Dry Needling'}
            />
            <CampoTextoLongo
              rotulo="Musculos trabalhados"
              value={form.musculosTrabalhados}
              onChange={(e) => definir('musculosTrabalhados', e.target.value)}
              rows={2}
              maxLength={2000}
              placeholder="Trapezio · Levantador da escapula"
            />
          </div>

          <CampoTextoLongo
            rotulo="Materiais utilizados"
            value={form.materiaisUtilizados}
            onChange={(e) => definir('materiaisUtilizados', e.target.value)}
            rows={2}
            maxLength={2000}
            placeholder="Agulhas (10 un.) · Tape"
          />

          <CampoTextoLongo
            rotulo="Feedback pos-sessao"
            value={form.feedbackPos}
            onChange={(e) => definir('feedbackPos', e.target.value)}
            rows={2}
            maxLength={5000}
            placeholder="Alivio imediato. Paciente relatou sensacao de leveza na cervical."
          />

          <CampoTextoLongo
            rotulo="Observacoes para a proxima sessao"
            value={form.observacoesProximaSessao}
            onChange={(e) => definir('observacoesProximaSessao', e.target.value)}
            rows={2}
            maxLength={5000}
            placeholder="Focar no joelho direito. Avaliar uso de pedras quentes na lombar."
          />

          {erro && (
            <p className="field-error" role="alert">
              {erro}
            </p>
          )}
        </form>
      </Modal>

      <ConfirmarAcao
        aberto={confirmandoExclusao}
        titulo="Excluir prontuario"
        mensagem="O registro clinico desta sessao sera removido permanentemente. Esta acao nao pode ser desfeita."
        rotuloConfirmar="Excluir prontuario"
        processando={salvando}
        aoConfirmar={() => void excluir()}
        aoCancelar={() => setConfirmandoExclusao(false)}
      />
    </>
  );
}

function ouNulo(valor: string): string | null {
  const limpo = valor.trim();
  return limpo === '' ? null : limpo;
}

function paraFormulario(p: Prontuario): Formulario {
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
