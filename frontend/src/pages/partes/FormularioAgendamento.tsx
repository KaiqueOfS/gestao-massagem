import { type FormEvent, useCallback, useRef, useState } from 'react';
import { CampoSelecao, CampoTexto } from '../../components/Campo';
import { EsqueletoFormulario } from '../../components/Estados';
import { Modal } from '../../components/Modal';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { formatarDuracao, hojeIso, horaFinal } from '../../lib/format';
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

type Erros = Partial<Record<'clienteId' | 'data' | 'hora' | 'tipoTerapia', string>>;

/**
 * Criar ou editar um agendamento.
 *
 * A lista de clientes so traz os ativos: agendar para um cadastro inativo e
 * recusado pelo backend, entao nem oferecemos a opcao.
 *
 * Ao escolher o cliente, a terapia da ultima sessao dele entra sozinha no
 * campo vazio — na pratica, a maioria das sessoes repete a anterior.
 */
export function FormularioAgendamento({
  aberto,
  agendamento,
  dataPadrao,
  clienteInicial,
  terapiasRecentes = [],
  ultimaTerapiaPorCliente,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  agendamento: Agendamento | null;
  dataPadrao: string;
  /** Aberto a partir da ficha: o cliente ja vem escolhido. */
  clienteInicial?: string;
  terapiasRecentes?: string[];
  ultimaTerapiaPorCliente?: Map<string, string>;
  aoFechar: () => void;
  aoSalvar: (salvo?: Agendamento) => void;
}) {
  if (!aberto) return null;
  return (
    <Conteudo
      // Remonta a cada abertura: o formulario nasce do agendamento certo, sem
      // restos da ultima vez que foi aberto.
      key={agendamento?.id ?? `novo-${dataPadrao}`}
      agendamento={agendamento}
      dataPadrao={dataPadrao}
      clienteInicial={clienteInicial}
      terapiasRecentes={terapiasRecentes}
      ultimaTerapiaPorCliente={ultimaTerapiaPorCliente}
      aoFechar={aoFechar}
      aoSalvar={aoSalvar}
    />
  );
}

function Conteudo({
  agendamento,
  dataPadrao,
  clienteInicial,
  terapiasRecentes,
  ultimaTerapiaPorCliente,
  aoFechar,
  aoSalvar,
}: {
  agendamento: Agendamento | null;
  dataPadrao: string;
  clienteInicial?: string;
  terapiasRecentes: string[];
  ultimaTerapiaPorCliente?: Map<string, string>;
  aoFechar: () => void;
  aoSalvar: (salvo?: Agendamento) => void;
}) {
  const avisos = useAvisos();
  const editando = agendamento !== null;

  const buscarClientes = useCallback(
    (sinal: AbortSignal) => api.get<ClienteResumo[]>('/api/clientes?ativo=true', sinal),
    [],
  );
  const { dados: clientes, carregando: carregandoClientes } = useRecurso(buscarClientes, []);

  const [form, setForm] = useState<Formulario>(() => ({
    ...estadoInicial(agendamento, dataPadrao),
    ...(clienteInicial && !agendamento ? { clienteId: clienteInicial } : {}),
  }));
  const [erros, setErros] = useState<Erros>({});
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  // Trava imediata contra envio duplo: o estado so muda no proximo render.
  const travaRef = useRef(false);

  function definir<K extends keyof Formulario>(campo: K, valor: Formulario[K]) {
    setForm((atual) => ({ ...atual, [campo]: valor }));
    if (campo in erros) setErros((atual) => ({ ...atual, [campo]: undefined }));
  }

  function escolherCliente(clienteId: string) {
    setForm((atual) => ({
      ...atual,
      clienteId,
      tipoTerapia: atual.tipoTerapia.trim() ? atual.tipoTerapia : (ultimaTerapiaPorCliente?.get(clienteId) ?? ''),
    }));
    setErros((atual) => ({ ...atual, clienteId: undefined, tipoTerapia: undefined }));
  }

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    const novos: Erros = {};
    if (!form.clienteId) novos.clienteId = 'Escolha o cliente da sessão.';
    if (!form.data) novos.data = 'Informe a data.';
    if (!form.hora) novos.hora = 'Informe o horário de início.';
    if (!form.tipoTerapia.trim()) novos.tipoTerapia = 'Informe a terapia — por exemplo, Liberação miofascial.';
    setErros(novos);
    if (Object.keys(novos).length > 0) return;

    if (travaRef.current) return;

    travaRef.current = true;

    setSalvando(true);
    try {
      const corpo = {
        clienteId: form.clienteId,
        data: form.data,
        hora: `${form.hora}:00`,
        duracao: form.duracao,
        tipoTerapia: form.tipoTerapia.trim(),
      };

      const salvo = editando
        ? await api.put<Agendamento>(`/api/agendamentos/${agendamento.id}`, corpo)
        : await api.post<Agendamento>('/api/agendamentos', corpo);
      const retroativa = form.data < hojeIso();
      avisos.sucesso(
        editando
          ? 'Agendamento atualizado.'
          : retroativa
            ? 'Sessão registrada. Conclua-a para lançar o prontuário.'
            : 'Sessão agendada.',
      );
      aoSalvar(salvo);
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Não foi possível salvar o agendamento. Tente novamente.');
    } finally {
      travaRef.current = false;
      setSalvando(false);
    }
  }

  const semClientes = !carregandoClientes && (clientes?.length ?? 0) === 0;
  const atalhos = terapiasRecentes.filter((t) => t !== form.tipoTerapia).slice(0, 4);

  return (
    <Modal
      aberto
      titulo={editando ? 'Editar agendamento' : 'Novo agendamento'}
      descricao={
        form.hora && form.duracao
          ? `Das ${form.hora} às ${horaFinal(form.hora, form.duracao)}`
          : 'Um horário aceita uma sessão por vez.'
      }
      aoFechar={aoFechar}
      protegerAlteracoes
      rodape={(fechar) => (
        <>
          <button type="button" className="btn btn-secondary" onClick={fechar} disabled={salvando}>
            Cancelar
          </button>
          <button
            type="submit"
            form="form-agendamento"
            className="btn btn-primary"
            disabled={salvando || semClientes || carregandoClientes}
          >
            {salvando ? (
              <>
                <span className="spinner" aria-hidden="true" />
                Salvando…
              </>
            ) : editando ? (
              'Salvar alterações'
            ) : (
              'Agendar'
            )}
          </button>
        </>
      )}
    >
      {carregandoClientes ? (
        <EsqueletoFormulario campos={3} />
      ) : semClientes ? (
        <p className="state-text">
          Você ainda não tem clientes ativos. Cadastre um cliente antes de marcar uma sessão.
        </p>
      ) : (
        <form id="form-agendamento" className="stack" onSubmit={aoEnviar} noValidate>
          <CampoSelecao
            rotulo="Cliente"
            obrigatorio
            erro={erros.clienteId}
            value={form.clienteId}
            onChange={(e) => escolherCliente(e.target.value)}
          >
            <option value="">Selecione o cliente</option>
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
              erro={erros.data}
              dica={
                form.data && form.data < hojeIso()
                  ? 'Data no passado: a sessão será registrada como retroativa. Depois de salvar, conclua-a para lançar o prontuário.'
                  : undefined
              }
              value={form.data}
              onChange={(e) => definir('data', e.target.value)}
              required
            />
            <CampoTexto
              rotulo="Início"
              type="time"
              obrigatorio
              erro={erros.hora}
              value={form.hora}
              onChange={(e) => definir('hora', e.target.value)}
              step={300}
              required
            />
          </div>

          <CampoSelecao
            rotulo="Duração"
            obrigatorio
            value={String(form.duracao)}
            onChange={(e) => definir('duracao', Number(e.target.value))}
          >
            {DURACOES.map((minutos) => (
              <option key={minutos} value={minutos}>
                {formatarDuracao(minutos)}
              </option>
            ))}
          </CampoSelecao>

          <div className="field">
            <CampoTexto
              rotulo="Terapia"
              obrigatorio
              erro={erros.tipoTerapia}
              value={form.tipoTerapia}
              onChange={(e) => definir('tipoTerapia', e.target.value)}
              placeholder="Ex.: Liberação miofascial"
              maxLength={100}
              required
            />
            {atalhos.length > 0 && (
              <div className="atalhos" role="group" aria-label="Terapias usadas recentemente">
                {atalhos.map((t) => (
                  <button key={t} type="button" className="atalho" onClick={() => definir('tipoTerapia', t)}>
                    {t}
                  </button>
                ))}
              </div>
            )}
          </div>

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
