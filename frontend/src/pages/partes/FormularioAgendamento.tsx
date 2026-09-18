import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { CampoSelecao, CampoTexto } from '../../components/Campo';
import { Modal } from '../../components/Modal';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import type { Agendamento, ClienteResumo } from '../../lib/types';
import { useRecurso } from '../../lib/useRecurso';

const DURACOES = [30, 45, 60, 90, 120];

interface Formulario {
  clienteId: string;
  data: string;
  hora: string;
  duracao: number;
  tipoTerapia: string;
}

/**
 * Criar ou editar um agendamento.
 *
 * A lista de clientes so traz os ativos: agendar para um cadastro inativo e
 * recusado pelo backend, entao nem oferecemos a opcao.
 */
export function FormularioAgendamento({
  aberto,
  agendamento,
  dataPadrao,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  agendamento: Agendamento | null;
  dataPadrao: string;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const avisos = useAvisos();
  const editando = agendamento !== null;

  const buscarClientes = useCallback(
    (sinal: AbortSignal) => api.get<ClienteResumo[]>('/api/clientes?ativo=true', sinal),
    [],
  );
  const { dados: clientes, carregando: carregandoClientes } = useRecurso(buscarClientes, [aberto], {
    habilitado: aberto,
  });

  const [form, setForm] = useState<Formulario>(() => estadoInicial(agendamento, dataPadrao));
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);

  // Reinicia o formulario a cada abertura: reaproveitar estado antigo faria
  // a tela abrir com os dados do agendamento anterior.
  useEffect(() => {
    if (aberto) {
      setForm(estadoInicial(agendamento, dataPadrao));
      setErro(null);
    }
  }, [aberto, agendamento, dataPadrao]);

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    if (!form.clienteId) {
      setErro('Escolha o cliente da sessao.');
      return;
    }
    if (!form.tipoTerapia.trim()) {
      setErro('Informe a terapia da sessao.');
      return;
    }

    setSalvando(true);
    try {
      const corpo = {
        clienteId: form.clienteId,
        data: form.data,
        hora: `${form.hora}:00`,
        duracao: form.duracao,
        tipoTerapia: form.tipoTerapia.trim(),
      };

      if (editando) {
        await api.put(`/api/agendamentos/${agendamento.id}`, corpo);
        avisos.sucesso('Agendamento atualizado.');
      } else {
        await api.post('/api/agendamentos', corpo);
        avisos.sucesso('Agendamento criado.');
      }
      aoSalvar();
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Nao foi possivel salvar o agendamento.');
    } finally {
      setSalvando(false);
    }
  }

  const semClientes = !carregandoClientes && (clientes?.length ?? 0) === 0;

  return (
    <Modal
      aberto={aberto}
      titulo={editando ? 'Editar agendamento' : 'Novo agendamento'}
      descricao={editando ? undefined : 'Um horario so aceita uma sessao por vez.'}
      aoFechar={aoFechar}
      rodape={
        <>
          <button type="button" className="btn btn-secondary" onClick={aoFechar} disabled={salvando}>
            Cancelar
          </button>
          <button
            type="submit"
            form="form-agendamento"
            className="btn btn-primary"
            disabled={salvando || semClientes}
          >
            {salvando ? 'Salvando...' : 'Salvar'}
          </button>
        </>
      }
    >
      {semClientes ? (
        <p className="state-text">
          Voce ainda nao tem clientes ativos. Cadastre um cliente antes de marcar uma sessao.
        </p>
      ) : (
        <form id="form-agendamento" className="stack" onSubmit={aoEnviar} noValidate>
          <CampoSelecao
            rotulo="Cliente"
            obrigatorio
            value={form.clienteId}
            onChange={(e) => setForm({ ...form, clienteId: e.target.value })}
            disabled={carregandoClientes}
          >
            <option value="">
              {carregandoClientes ? 'Carregando clientes...' : 'Selecione o cliente'}
            </option>
            {(clientes ?? []).map((cliente) => (
              <option key={cliente.id} value={cliente.id}>
                {cliente.nome}
              </option>
            ))}
          </CampoSelecao>

          <div className="form-grid">
            <CampoTexto
              rotulo="Data"
              type="date"
              obrigatorio
              value={form.data}
              onChange={(e) => setForm({ ...form, data: e.target.value })}
              required
            />
            <CampoTexto
              rotulo="Hora"
              type="time"
              obrigatorio
              value={form.hora}
              onChange={(e) => setForm({ ...form, hora: e.target.value })}
              required
            />
          </div>

          <CampoSelecao
            rotulo="Duracao"
            obrigatorio
            value={String(form.duracao)}
            onChange={(e) => setForm({ ...form, duracao: Number(e.target.value) })}
          >
            {DURACOES.map((minutos) => (
              <option key={minutos} value={minutos}>
                {minutos >= 60
                  ? `${Math.floor(minutos / 60)}h${minutos % 60 ? String(minutos % 60) : ''}`
                  : `${minutos} minutos`}
              </option>
            ))}
          </CampoSelecao>

          <CampoTexto
            rotulo="Terapia"
            obrigatorio
            value={form.tipoTerapia}
            onChange={(e) => setForm({ ...form, tipoTerapia: e.target.value })}
            placeholder="Liberacao Miofascial"
            maxLength={100}
            required
          />

          {erro && (
            <p className="field-error" role="alert">
              {erro}
            </p>
          )}
        </form>
      )}
    </Modal>
  );
}

function estadoInicial(agendamento: Agendamento | null, dataPadrao: string): Formulario {
  if (agendamento) {
    return {
      clienteId: agendamento.clienteId,
      data: agendamento.data,
      hora: agendamento.hora.slice(0, 5),
      duracao: agendamento.duracao,
      tipoTerapia: agendamento.tipoTerapia,
    };
  }
  return { clienteId: '', data: dataPadrao, hora: '09:00', duracao: 60, tipoTerapia: '' };
}
