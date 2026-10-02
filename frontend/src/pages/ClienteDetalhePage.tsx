import { useCallback, useRef, useState, type KeyboardEvent } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { Erro, EsqueletoFicha } from '../components/Estados';
import { IconeVoltar } from '../components/Icones';
import { MenuAcoes } from '../components/MenuAcoes';
import { ConfirmarAcao } from '../components/Modal';
import { useAvisos } from '../components/Toast';
import { ApiError, api } from '../lib/api';
import { dataRelativa, formatarHora, formatarTelefone, hojeIso, idade, iniciais } from '../lib/format';
import type { Agendamento, Cliente, ResultadoExclusao } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { AbaHistorico } from './partes/AbaHistorico';
import { AbaPlano } from './partes/AbaPlano';
import { AbaProntuario } from './partes/AbaProntuario';
import { EtiquetaSituacao } from './partes/EtiquetaStatus';
import { FormularioAgendamento } from './partes/FormularioAgendamento';
import { FormularioCliente } from './partes/FormularioCliente';

type Aba = 'prontuario' | 'plano' | 'historico';

const ABAS: { id: Aba; rotulo: string }[] = [
  { id: 'prontuario', rotulo: 'Prontuário' },
  { id: 'plano', rotulo: 'Plano terapêutico' },
  { id: 'historico', rotulo: 'Histórico' },
];

/**
 * Ficha do cliente: quem e, como esta e o que vem — no topo; o conteudo
 * clinico nas abas.
 *
 * A aba fica na URL (?aba=plano): voltar do navegador, recarregar ou abrir
 * um link cai na mesma aba em que a terapeuta estava.
 */
export function ClienteDetalhePage() {
  const { id = '' } = useParams();
  const navegar = useNavigate();
  const avisos = useAvisos();
  const [parametros, setParametros] = useSearchParams();

  const abaNaUrl = parametros.get('aba');
  const aba: Aba = ABAS.some((a) => a.id === abaNaUrl) ? (abaNaUrl as Aba) : 'prontuario';
  const abasRef = useRef<(HTMLButtonElement | null)[]>([]);

  const [editando, setEditando] = useState(false);
  const [agendando, setAgendando] = useState(false);
  const [confirmandoExclusao, setConfirmandoExclusao] = useState(false);
  const [processando, setProcessando] = useState(false);

  const buscar = useCallback((sinal: AbortSignal) => api.get<Cliente>(`/api/clientes/${id}`, sinal), [id]);
  const { dados: cliente, carregando, erro, recarregar, definir } = useRecurso(buscar, [id]);

  const buscarProxima = useCallback(
    (sinal: AbortSignal) => api.get<Agendamento[]>(`/api/agendamentos?clienteId=${id}&status=AGENDADO`, sinal),
    [id],
  );
  const agendadas = useRecurso(buscarProxima, [id]);
  const proxima = [...(agendadas.dados ?? [])].sort((a, b) =>
    `${a.data}${a.hora}`.localeCompare(`${b.data}${b.hora}`),
  )[0];

  function irParaAba(nova: Aba, focar = false) {
    const proximos = new URLSearchParams(parametros);
    if (nova === 'prontuario') proximos.delete('aba');
    else proximos.set('aba', nova);
    setParametros(proximos, { replace: true });
    if (focar) abasRef.current[ABAS.findIndex((a) => a.id === nova)]?.focus();
  }

  /** Teclado padrao de abas: setas trocam, Home/End vao aos extremos. */
  function aoTeclarNasAbas(evento: KeyboardEvent<HTMLDivElement>) {
    const atual = ABAS.findIndex((a) => a.id === aba);
    const destino =
      evento.key === 'ArrowRight'
        ? (atual + 1) % ABAS.length
        : evento.key === 'ArrowLeft'
          ? (atual - 1 + ABAS.length) % ABAS.length
          : evento.key === 'Home'
            ? 0
            : evento.key === 'End'
              ? ABAS.length - 1
              : null;
    if (destino === null) return;
    evento.preventDefault();
    irParaAba(ABAS[destino].id, true);
  }

  async function alternarSituacao() {
    if (!cliente) return;
    try {
      const atualizado = await api.patch<Cliente>(`/api/clientes/${cliente.id}/situacao`, {
        ativo: !cliente.ativo,
      });
      definir(atualizado);
      avisos.sucesso(
        atualizado.ativo ? 'Cliente reativado.' : 'Cliente inativado. O histórico continua disponível.',
      );
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Não foi possível alterar a situação.');
    }
  }

  async function confirmarExclusao() {
    if (!cliente) return;
    setProcessando(true);
    try {
      // O backend exclui de fato so quem nao tem historico; com historico,
      // inativa. A resposta diz o que aconteceu.
      const resultado = await api.delete<ResultadoExclusao>(`/api/clientes/${cliente.id}`);
      avisos.sucesso(resultado.mensagem);
      setConfirmandoExclusao(false);
      if (resultado.resultado === 'EXCLUIDO') {
        navegar('/clientes');
      } else {
        recarregar();
      }
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Não foi possível excluir o cliente.');
    } finally {
      setProcessando(false);
    }
  }

  if (erro) {
    return (
      <div className="page">
        <Erro erro={erro} aoTentarNovamente={recarregar} />
        <Link to="/clientes" className="btn btn-secondary" style={{ alignSelf: 'center' }}>
          Voltar para clientes
        </Link>
      </div>
    );
  }

  if (carregando || !cliente) {
    return (
      <div className="page">
        <nav aria-label="Trilha">
          <Link to="/clientes" className="trilha">
            <IconeVoltar />
            Clientes
          </Link>
        </nav>
        <EsqueletoFicha />
      </div>
    );
  }

  const anos = idade(cliente.dataNascimento);
  const temSaude = Boolean(
    cliente.queixaPrincipal || cliente.condicoesSaude || cliente.medicamentos || cliente.observacoes,
  );

  return (
    <div className="page">
      <nav aria-label="Trilha">
        <Link to="/clientes" className="trilha">
          <IconeVoltar />
          Clientes
        </Link>
      </nav>

      <header className="card card-pad ficha">
        <div className="ficha-topo">
          <div className="ficha-identidade">
            <span className="avatar avatar-lg" aria-hidden="true">
              {iniciais(cliente.nome)}
            </span>
            <div style={{ minWidth: 0 }}>
              <div className="row" style={{ gap: 'var(--space-3)' }}>
                <h1 className="ficha-nome">{cliente.nome}</h1>
                <EtiquetaSituacao ativo={cliente.ativo} />
              </div>
              <p className="text-sm muted" style={{ marginTop: 'var(--space-1)' }}>
                {[
                  anos !== null ? `${anos} anos` : null,
                  cliente.telefone ? formatarTelefone(cliente.telefone) : null,
                  cliente.tipoAtendimento === 'PACOTE' ? 'Pacote' : 'Avulso',
                ]
                  .filter(Boolean)
                  .join(' · ')}
              </p>
              <p className="ficha-proxima">
                {proxima
                  ? `Próxima sessão: ${dataRelativa(proxima.data)}, ${formatarHora(proxima.hora)} · ${proxima.tipoTerapia}`
                  : agendadas.dados
                    ? 'Nenhuma sessão marcada'
                    : null}
              </p>
            </div>
          </div>

          <div className="ficha-acoes">
            {cliente.ativo && (
              <button type="button" className="btn btn-primary btn-sm" onClick={() => setAgendando(true)}>
                Agendar sessão
              </button>
            )}
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setEditando(true)}>
              Editar
            </button>
            <MenuAcoes
              rotulo="Mais ações do cliente"
              acoes={[
                {
                  rotulo: cliente.ativo ? 'Inativar cliente' : 'Reativar cliente',
                  aoEscolher: () => void alternarSituacao(),
                },
                { rotulo: 'Excluir cliente', aoEscolher: () => setConfirmandoExclusao(true), destrutiva: true },
              ]}
            />
          </div>
        </div>

        {temSaude && (
          <dl className="ficha-saude">
            {cliente.queixaPrincipal && <Detalhe rotulo="Queixa principal" valor={cliente.queixaPrincipal} />}
            {cliente.condicoesSaude && <Detalhe rotulo="Condições de saúde" valor={cliente.condicoesSaude} />}
            {cliente.medicamentos && <Detalhe rotulo="Medicamentos" valor={cliente.medicamentos} />}
            {cliente.observacoes && <Detalhe rotulo="Observações" valor={cliente.observacoes} />}
          </dl>
        )}
      </header>

      <div className="tabs" role="tablist" aria-label="Seções do cliente" onKeyDown={aoTeclarNasAbas}>
        {ABAS.map(({ id: idAba, rotulo }, indice) => (
          <button
            key={idAba}
            ref={(el) => {
              abasRef.current[indice] = el;
            }}
            type="button"
            role="tab"
            id={`aba-${idAba}`}
            aria-selected={aba === idAba}
            aria-controls={`painel-${idAba}`}
            tabIndex={aba === idAba ? 0 : -1}
            className="tab"
            onClick={() => irParaAba(idAba)}
          >
            {rotulo}
          </button>
        ))}
      </div>

      <div role="tabpanel" id={`painel-${aba}`} aria-labelledby={`aba-${aba}`}>
        {aba === 'prontuario' && <AbaProntuario cliente={cliente} />}
        {aba === 'plano' && <AbaPlano cliente={cliente} />}
        {aba === 'historico' && <AbaHistorico cliente={cliente} />}
      </div>

      <FormularioCliente
        aberto={editando}
        cliente={cliente}
        aoFechar={() => setEditando(false)}
        aoSalvar={(atualizado) => {
          definir(atualizado);
          setEditando(false);
        }}
      />

      <FormularioAgendamento
        aberto={agendando}
        agendamento={null}
        clienteInicial={cliente.id}
        dataPadrao={hojeIso()}
        aoFechar={() => setAgendando(false)}
        aoSalvar={() => {
          setAgendando(false);
          agendadas.recarregar();
        }}
      />

      <ConfirmarAcao
        aberto={confirmandoExclusao}
        titulo="Excluir cliente"
        mensagem={
          `Excluir ${cliente.nome}? Se houver histórico (sessões, planos ou pacotes), o cadastro ` +
          'será inativado em vez de excluído, para preservar esse registro.'
        }
        rotuloConfirmar="Excluir"
        processando={processando}
        aoConfirmar={() => void confirmarExclusao()}
        aoCancelar={() => setConfirmandoExclusao(false)}
      />
    </div>
  );
}

function Detalhe({ rotulo, valor }: { rotulo: string; valor: string }) {
  return (
    <div>
      <dt className="field-label">{rotulo}</dt>
      <dd className="ficha-valor">{valor}</dd>
    </div>
  );
}
