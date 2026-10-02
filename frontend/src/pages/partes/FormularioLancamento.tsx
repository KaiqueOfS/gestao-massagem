import { type FormEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CampoEscolha, CampoSelecao, CampoTexto } from '../../components/Campo';
import { EsqueletoFormulario } from '../../components/Estados';
import { Modal } from '../../components/Modal';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { formatarData, formatarHora, lerValorEmReais } from '../../lib/format';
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
 *
 * Aberto a partir da agenda, a sessao ja vem escolhida. O valor vem sugerido:
 * a parcela do pacote, ou o valor da ultima cobranca do mesmo cliente.
 */
export function FormularioLancamento({
  aberto,
  agendamentoInicial,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  agendamentoInicial?: string;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  if (!aberto) return null;
  return (
    <Formulario
      key={agendamentoInicial ?? 'novo'}
      agendamentoInicial={agendamentoInicial}
      aoFechar={aoFechar}
      aoSalvar={aoSalvar}
    />
  );
}

function Formulario({
  agendamentoInicial,
  aoFechar,
  aoSalvar,
}: {
  agendamentoInicial?: string;
  aoFechar: () => void;
  aoSalvar: () => void;
}) {
  const avisos = useAvisos();

  const [agendamentoId, setAgendamentoId] = useState(agendamentoInicial ?? '');
  const [valor, setValor] = useState('');
  const [valorTocado, setValorTocado] = useState(false);
  const [formaPagamento, setFormaPagamento] = useState<FormaPagamento>('PIX');
  const [tipo, setTipo] = useState<TipoLancamento>('AVULSO');
  const [status, setStatus] = useState<StatusLancamento>('PAGO');
  const [erroSessao, setErroSessao] = useState<string | undefined>();
  const [erroValor, setErroValor] = useState<string | undefined>();
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  // Trava imediata contra envio duplo: o estado so muda no proximo render.
  const travaRef = useRef(false);

  const buscarSessoes = useCallback(
    (sinal: AbortSignal) => api.get<Agendamento[]>('/api/agendamentos?status=CONCLUIDO', sinal),
    [],
  );
  const sessoes = useRecurso(buscarSessoes, []);

  const buscarLancamentos = useCallback((sinal: AbortSignal) => api.get<Lancamento[]>('/api/lancamentos', sinal), []);
  const lancamentos = useRecurso(buscarLancamentos, []);

  const buscarPacotes = useCallback(
    (sinal: AbortSignal) => api.get<Pacote[]>('/api/pacotes?ativo=true', sinal),
    [],
  );
  const pacotes = useRecurso(buscarPacotes, []);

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

  const valorSugerido = useMemo(() => {
    if (!sessaoEscolhida) return null;
    if (pacoteDoCliente && pacoteDoCliente.totalSessoes > 0) {
      return pacoteDoCliente.valorTotal / pacoteDoCliente.totalSessoes;
    }
    const ultima = (lancamentos.dados ?? [])
      .filter((l) => l.clienteId === sessaoEscolhida.clienteId)
      .sort((a, b) => b.data.localeCompare(a.data))[0];
    return ultima ? ultima.valor : null;
  }, [sessaoEscolhida, pacoteDoCliente, lancamentos.dados]);

  // Sessao de cliente com pacote ativo ja abre marcada como pacote: e o caso
  // esperado, e errar isso consumiria a sessao do pacote errado.
  useEffect(() => {
    setTipo(pacoteDoCliente ? 'PACOTE' : 'AVULSO');
  }, [pacoteDoCliente]);

  // Valor sugerido so preenche enquanto a terapeuta nao digitou nada.
  useEffect(() => {
    if (!valorTocado) setValor(valorSugerido != null ? valorSugerido.toFixed(2).replace('.', ',') : '');
  }, [valorSugerido, valorTocado]);

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    let invalido = false;
    if (!agendamentoId) {
      setErroSessao('Escolha a sessão que será cobrada.');
      invalido = true;
    }
    const valorNumerico = lerValorEmReais(valor);
    if (!valor.trim() || !Number.isFinite(valorNumerico) || valorNumerico < 0) {
      setErroValor('Informe o valor em reais, por exemplo 180,00.');
      invalido = true;
    }
    if (invalido) return;
    if (tipo === 'PACOTE' && !pacoteDoCliente) {
      setErro('Este cliente não tem pacote ativo. Crie o pacote ou registre como avulso.');
      return;
    }

    if (travaRef.current) return;

    travaRef.current = true;

    setSalvando(true);
    try {
      await api.post('/api/lancamentos', {
        agendamentoId,
        valor: valorNumerico.toFixed(2),
        formaPagamento,
        tipo,
        status,
      });
      avisos.sucesso(status === 'PAGO' ? 'Pagamento registrado.' : 'Cobrança registrada como pendente.');
      aoSalvar();
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Não foi possível registrar a cobrança. Tente novamente.');
    } finally {
      travaRef.current = false;
      setSalvando(false);
    }
  }

  const carregando = sessoes.carregando || lancamentos.carregando || pacotes.carregando;
  const semSessoes = !carregando && disponiveis.length === 0;

  return (
    <Modal
      aberto
      titulo="Registrar cobrança"
      descricao="Cada sessão concluída tem uma única cobrança."
      aoFechar={aoFechar}
      protegerAlteracoes
      rodape={(fechar) => (
        <>
          <button type="button" className="btn btn-secondary" onClick={fechar} disabled={salvando}>
            Cancelar
          </button>
          <button
            type="submit"
            form="form-lancamento"
            className="btn btn-primary"
            disabled={salvando || semSessoes || carregando}
          >
            {salvando ? (
              <>
                <span className="spinner" aria-hidden="true" />
                Salvando…
              </>
            ) : (
              'Registrar'
            )}
          </button>
        </>
      )}
    >
      {carregando ? (
        <EsqueletoFormulario campos={3} />
      ) : semSessoes ? (
        <p className="state-text">
          Todas as sessões concluídas já foram cobradas. Conclua uma sessão na agenda para registrar uma
          nova cobrança.
        </p>
      ) : (
        <form id="form-lancamento" className="stack" onSubmit={aoEnviar} noValidate>
          <CampoSelecao
            rotulo="Sessão"
            obrigatorio
            erro={erroSessao}
            value={agendamentoId}
            onChange={(e) => {
              setAgendamentoId(e.target.value);
              setErroSessao(undefined);
            }}
          >
            <option value="">Selecione a sessão</option>
            {disponiveis.map((sessao) => (
              <option key={sessao.id} value={sessao.id}>
                {sessao.nomeCliente} — {formatarData(sessao.data)}, {formatarHora(sessao.hora)} ({sessao.tipoTerapia})
              </option>
            ))}
          </CampoSelecao>

          <div className="form-grid">
            <CampoTexto
              rotulo="Valor (R$)"
              obrigatorio
              erro={erroValor}
              dica={
                valorSugerido != null && !valorTocado
                  ? pacoteDoCliente
                    ? 'Valor da sessão no pacote.'
                    : 'Mesmo valor da última cobrança deste cliente.'
                  : undefined
              }
              type="text"
              inputMode="decimal"
              value={valor}
              onChange={(e) => {
                setValor(e.target.value);
                setValorTocado(true);
                setErroValor(undefined);
              }}
              placeholder="180,00"
              required
            />
            <CampoSelecao
              rotulo="Forma de pagamento"
              value={formaPagamento}
              onChange={(e) => setFormaPagamento(e.target.value as FormaPagamento)}
            >
              <option value="PIX">Pix</option>
              <option value="CARTAO">Cartão</option>
              <option value="DINHEIRO">Dinheiro</option>
            </CampoSelecao>
          </div>

          <CampoEscolha<TipoLancamento>
            rotulo="Tipo"
            valor={tipo}
            opcoes={[
              { valor: 'AVULSO', rotulo: 'Sessão avulsa' },
              { valor: 'PACOTE', rotulo: 'Do pacote' },
            ]}
            aoMudar={(valor) => setTipo(valor ?? 'AVULSO')}
            dica={
              tipo === 'PACOTE'
                ? pacoteDoCliente
                  ? `Consome 1 sessão do pacote (${pacoteDoCliente.sessoesRealizadas} de ${pacoteDoCliente.totalSessoes} usadas).`
                  : 'Este cliente não tem pacote ativo.'
                : undefined
            }
            obrigatorio
          />

          <CampoEscolha<StatusLancamento>
            rotulo="Situação"
            valor={status}
            opcoes={[
              { valor: 'PAGO', rotulo: 'Já pago' },
              { valor: 'PENDENTE', rotulo: 'A receber' },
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
