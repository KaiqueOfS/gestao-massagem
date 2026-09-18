import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { CampoEscolha, CampoSelecao, CampoTexto } from '../../components/Campo';
import { Modal } from '../../components/Modal';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { formatarData, formatarHora } from '../../lib/format';
import type {
  Agendamento,
  FormaPagamento,
  Lancamento,
  Pacote,
  StatusLancamento,
  TipoLancamento,
} from '../../lib/types';
import { useRecurso } from '../../lib/useRecurso';

/**
 * Registro de cobranca de uma sessao.
 *
 * A sessao e escolhida numa lista de concluidas que ainda nao tem
 * lancamento: o backend recusaria a segunda cobranca da mesma sessao, e
 * oferecer a opcao na tela so levaria a um erro evitavel.
 */
export function FormularioLancamento({
  aberto,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const avisos = useAvisos();

  const [agendamentoId, setAgendamentoId] = useState('');
  const [valor, setValor] = useState('');
  const [formaPagamento, setFormaPagamento] = useState<FormaPagamento>('PIX');
  const [tipo, setTipo] = useState<TipoLancamento>('AVULSO');
  const [status, setStatus] = useState<StatusLancamento>('PAGO');
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);

  const buscarSessoes = useCallback(
    (sinal: AbortSignal) => api.get<Agendamento[]>('/api/agendamentos?status=CONCLUIDO', sinal),
    [],
  );
  const sessoes = useRecurso(buscarSessoes, [aberto], { habilitado: aberto });

  const buscarLancamentos = useCallback(
    (sinal: AbortSignal) => api.get<Lancamento[]>('/api/lancamentos', sinal),
    [],
  );
  const lancamentos = useRecurso(buscarLancamentos, [aberto], { habilitado: aberto });

  const buscarPacotes = useCallback(
    (sinal: AbortSignal) => api.get<Pacote[]>('/api/pacotes?ativo=true', sinal),
    [],
  );
  const pacotes = useRecurso(buscarPacotes, [aberto], { habilitado: aberto });

  const disponiveis = useMemo(() => {
    const jaCobradas = new Set((lancamentos.dados ?? []).map((l) => l.agendamentoId));
    return (sessoes.dados ?? [])
      .filter((s) => !jaCobradas.has(s.id))
      .sort((a, b) => (b.data === a.data ? b.hora.localeCompare(a.hora) : b.data.localeCompare(a.data)));
  }, [sessoes.dados, lancamentos.dados]);

  const sessaoEscolhida = disponiveis.find((s) => s.id === agendamentoId) ?? null;

  const pacoteDoCliente = useMemo(
    () =>
      sessaoEscolhida
        ? ((pacotes.dados ?? []).find((p) => p.clienteId === sessaoEscolhida.clienteId) ?? null)
        : null,
    [pacotes.dados, sessaoEscolhida],
  );

  useEffect(() => {
    if (!aberto) return;
    setAgendamentoId('');
    setValor('');
    setFormaPagamento('PIX');
    setTipo('AVULSO');
    setStatus('PAGO');
    setErro(null);
  }, [aberto]);

  // Sessao de cliente com pacote ativo ja abre marcada como pacote: e o caso
  // esperado, e errar isso consumiria a sessao do pacote errado.
  useEffect(() => {
    setTipo(pacoteDoCliente ? 'PACOTE' : 'AVULSO');
  }, [pacoteDoCliente]);

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    if (!agendamentoId) {
      setErro('Escolha a sessao que sera cobrada.');
      return;
    }
    const valorNumerico = Number(valor.replace(',', '.'));
    if (!Number.isFinite(valorNumerico) || valorNumerico < 0) {
      setErro('Informe um valor valido.');
      return;
    }
    if (tipo === 'PACOTE' && !pacoteDoCliente) {
      setErro('Este cliente nao tem pacote ativo. Crie o pacote ou registre como avulso.');
      return;
    }

    setSalvando(true);
    try {
      await api.post('/api/lancamentos', {
        agendamentoId,
        valor: valorNumerico.toFixed(2),
        formaPagamento,
        tipo,
        status,
      });
      avisos.sucesso('Lancamento registrado.');
      aoSalvar();
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Nao foi possivel registrar o lancamento.');
    } finally {
      setSalvando(false);
    }
  }

  const carregando = sessoes.carregando || lancamentos.carregando || pacotes.carregando;
  const semSessoes = !carregando && disponiveis.length === 0;

  return (
    <Modal
      aberto={aberto}
      titulo="Novo lancamento"
      descricao="Cada sessao concluida gera um unico lancamento."
      aoFechar={aoFechar}
      rodape={
        <>
          <button type="button" className="btn btn-secondary" onClick={aoFechar} disabled={salvando}>
            Cancelar
          </button>
          <button
            type="submit"
            form="form-lancamento"
            className="btn btn-primary"
            disabled={salvando || semSessoes}
          >
            {salvando ? 'Salvando...' : 'Registrar'}
          </button>
        </>
      }
    >
      {semSessoes ? (
        <p className="state-text">
          Todas as sessoes concluidas ja tem lancamento. Conclua uma sessao na agenda para registrar
          uma nova cobranca.
        </p>
      ) : (
        <form id="form-lancamento" className="stack" onSubmit={aoEnviar} noValidate>
          <CampoSelecao
            rotulo="Sessao"
            obrigatorio
            value={agendamentoId}
            onChange={(e) => setAgendamentoId(e.target.value)}
            disabled={carregando}
          >
            <option value="">{carregando ? 'Carregando sessoes...' : 'Selecione a sessao'}</option>
            {disponiveis.map((sessao) => (
              <option key={sessao.id} value={sessao.id}>
                {sessao.nomeCliente} — {formatarData(sessao.data)} {formatarHora(sessao.hora)} (
                {sessao.tipoTerapia})
              </option>
            ))}
          </CampoSelecao>

          <div className="form-grid">
            <CampoTexto
              rotulo="Valor (R$)"
              obrigatorio
              type="text"
              inputMode="decimal"
              value={valor}
              onChange={(e) => setValor(e.target.value)}
              placeholder="200,00"
              required
            />
            <CampoSelecao
              rotulo="Forma de pagamento"
              value={formaPagamento}
              onChange={(e) => setFormaPagamento(e.target.value as FormaPagamento)}
            >
              <option value="PIX">Pix</option>
              <option value="CARTAO">Cartao</option>
              <option value="DINHEIRO">Dinheiro</option>
            </CampoSelecao>
          </div>

          <CampoEscolha<TipoLancamento>
            rotulo="Tipo"
            valor={tipo}
            opcoes={[
              { valor: 'AVULSO', rotulo: 'Avulso' },
              { valor: 'PACOTE', rotulo: 'Pacote' },
            ]}
            aoMudar={(valor) => setTipo(valor ?? 'AVULSO')}
            obrigatorio
          />

          {tipo === 'PACOTE' && (
            <p className="field-hint">
              {pacoteDoCliente
                ? `Consome 1 sessao do pacote (${pacoteDoCliente.sessoesRealizadas}/${pacoteDoCliente.totalSessoes} usadas).`
                : 'Este cliente nao tem pacote ativo.'}
            </p>
          )}

          <CampoEscolha<StatusLancamento>
            rotulo="Situacao"
            valor={status}
            opcoes={[
              { valor: 'PAGO', rotulo: 'Pago' },
              { valor: 'PENDENTE', rotulo: 'Pendente' },
            ]}
            aoMudar={(valor) => setStatus(valor ?? 'PAGO')}
            obrigatorio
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
