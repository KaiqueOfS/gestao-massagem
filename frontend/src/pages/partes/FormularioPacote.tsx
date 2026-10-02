import { type FormEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CampoSelecao, CampoTexto } from '../../components/Campo';
import { Modal } from '../../components/Modal';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { formatarMoeda, lerValorEmReais } from '../../lib/format';
import type { ClienteResumo, Pacote } from '../../lib/types';
import { useRecurso } from '../../lib/useRecurso';

/**
 * Criacao de pacote de sessoes.
 *
 * Clientes que ja tem pacote ativo ficam fora da lista: o backend permite
 * apenas um ativo por cliente, e mostrar a opcao so produziria um erro.
 */
export function FormularioPacote({
  aberto,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const avisos = useAvisos();

  const [clienteId, setClienteId] = useState('');
  const [totalSessoes, setTotalSessoes] = useState('10');
  const [valorTotal, setValorTotal] = useState('');
  const [descricao, setDescricao] = useState('');
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  // Trava imediata contra envio duplo: o estado so muda no proximo render.
  const travaRef = useRef(false);

  const buscarClientes = useCallback(
    (sinal: AbortSignal) => api.get<ClienteResumo[]>('/api/clientes?ativo=true', sinal),
    [],
  );
  const clientes = useRecurso(buscarClientes, [aberto], { habilitado: aberto });

  const buscarPacotes = useCallback(
    (sinal: AbortSignal) => api.get<Pacote[]>('/api/pacotes?ativo=true', sinal),
    [],
  );
  const pacotes = useRecurso(buscarPacotes, [aberto], { habilitado: aberto });

  const disponiveis = useMemo(() => {
    const comPacote = new Set((pacotes.dados ?? []).map((p) => p.clienteId));
    return (clientes.dados ?? []).filter((c) => !comPacote.has(c.id));
  }, [clientes.dados, pacotes.dados]);

  useEffect(() => {
    if (!aberto) return;
    setClienteId('');
    setTotalSessoes('10');
    setValorTotal('');
    setDescricao('');
    setErro(null);
  }, [aberto]);

  const total = Number(totalSessoes);
  const valor = lerValorEmReais(valorTotal);
  const valorPorSessao = total > 0 && Number.isFinite(valor) && valor > 0 ? valor / total : null;

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    if (!clienteId) {
      setErro('Escolha o cliente do pacote.');
      return;
    }
    if (!Number.isInteger(total) || total <= 0) {
      setErro('Informe quantas sessões o pacote tem (número inteiro, a partir de 1).');
      return;
    }
    if (!Number.isFinite(valor) || valor < 0) {
      setErro('Informe o valor total em reais, por exemplo 1800,00.');
      return;
    }

    if (travaRef.current) return;

    travaRef.current = true;

    setSalvando(true);
    try {
      await api.post('/api/pacotes', {
        clienteId,
        totalSessoes: total,
        valorTotal: valor.toFixed(2),
        descricao: descricao.trim() || null,
      });
      avisos.sucesso('Pacote criado.');
      aoSalvar();
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Não foi possível criar o pacote. Tente novamente.');
    } finally {
      travaRef.current = false;
      setSalvando(false);
    }
  }

  const carregando = clientes.carregando || pacotes.carregando;
  const semClientes = !carregando && disponiveis.length === 0;

  return (
    <Modal
      aberto={aberto}
      titulo="Novo pacote"
      descricao="Cada cliente pode ter um pacote ativo por vez."
      aoFechar={aoFechar}
      protegerAlteracoes
      rodape={(fechar) => (
        <>
          <button type="button" className="btn btn-secondary" onClick={fechar} disabled={salvando}>
            Cancelar
          </button>
          <button
            type="submit"
            form="form-pacote"
            className="btn btn-primary"
            disabled={salvando || semClientes}
          >
            {salvando ? 'Salvando…' : 'Criar pacote'}
          </button>
        </>
      )}
    >
      {semClientes ? (
        <p className="state-text">
          Todos os clientes ativos já têm um pacote em andamento. Encerre um pacote antes de criar
          outro para o mesmo cliente.
        </p>
      ) : (
        <form id="form-pacote" className="stack" onSubmit={aoEnviar} noValidate>
          <CampoSelecao
            rotulo="Cliente"
            obrigatorio
            value={clienteId}
            onChange={(e) => setClienteId(e.target.value)}
            disabled={carregando}
          >
            <option value="">{carregando ? 'Carregando…' : 'Selecione o cliente'}</option>
            {disponiveis.map((cliente) => (
              <option key={cliente.id} value={cliente.id}>
                {cliente.nome}
              </option>
            ))}
          </CampoSelecao>

          <div className="form-grid">
            <CampoTexto
              rotulo="Total de sessões"
              obrigatorio
              type="number"
              min={1}
              max={200}
              value={totalSessoes}
              onChange={(e) => setTotalSessoes(e.target.value)}
              required
            />
            <CampoTexto
              rotulo="Valor total (R$)"
              obrigatorio
              type="text"
              inputMode="decimal"
              value={valorTotal}
              onChange={(e) => setValorTotal(e.target.value)}
              placeholder="1800,00"
              dica={valorPorSessao ? `${formatarMoeda(valorPorSessao)} por sessão` : undefined}
              required
            />
          </div>

          <CampoTexto
            rotulo="Descrição"
            value={descricao}
            onChange={(e) => setDescricao(e.target.value)}
            placeholder="Ex.: Liberação miofascial — 10 sessões"
            maxLength={255}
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
