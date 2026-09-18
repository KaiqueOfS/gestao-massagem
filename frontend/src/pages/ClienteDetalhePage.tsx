import { useCallback, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Carregando, Erro } from '../components/Estados';
import { ConfirmarAcao } from '../components/Modal';
import { useAvisos } from '../components/Toast';
import { ApiError, api } from '../lib/api';
import { formatarTelefone, idade, iniciais } from '../lib/format';
import type { Cliente, ResultadoExclusao } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { AbaHistorico } from './partes/AbaHistorico';
import { AbaPlano } from './partes/AbaPlano';
import { AbaProntuario } from './partes/AbaProntuario';
import { EtiquetaSituacao } from './partes/EtiquetaStatus';
import { FormularioCliente } from './partes/FormularioCliente';

type Aba = 'prontuario' | 'plano' | 'historico';

const ABAS: { id: Aba; rotulo: string }[] = [
  { id: 'prontuario', rotulo: 'Prontuario' },
  { id: 'plano', rotulo: 'Plano terapeutico' },
  { id: 'historico', rotulo: 'Historico' },
];

/**
 * Ficha do cliente: identificacao no topo, conteudo clinico nas abas.
 *
 * As abas sao as da proposta. Cada uma carrega o proprio conteudo apenas
 * quando aberta — abrir a ficha nao dispara tres requisicoes de uma vez.
 */
export function ClienteDetalhePage() {
  const { id = '' } = useParams();
  const navegar = useNavigate();
  const avisos = useAvisos();

  const [aba, setAba] = useState<Aba>('prontuario');
  const [editando, setEditando] = useState(false);
  const [confirmandoExclusao, setConfirmandoExclusao] = useState(false);
  const [processando, setProcessando] = useState(false);

  const buscar = useCallback(
    (sinal: AbortSignal) => api.get<Cliente>(`/api/clientes/${id}`, sinal),
    [id],
  );
  const { dados: cliente, carregando, erro, recarregar, definir } = useRecurso(buscar, [id]);

  async function alternarSituacao() {
    if (!cliente) return;
    try {
      const atualizado = await api.patch<Cliente>(`/api/clientes/${cliente.id}/situacao`, {
        ativo: !cliente.ativo,
      });
      definir(atualizado);
      avisos.sucesso(atualizado.ativo ? 'Cliente reativado.' : 'Cliente inativado.');
    } catch (e) {
      avisos.erro(e instanceof ApiError ? e.message : 'Nao foi possivel alterar a situacao.');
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
      avisos.erro(e instanceof ApiError ? e.message : 'Nao foi possivel excluir o cliente.');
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
        <Carregando rotulo="Carregando ficha do cliente" />
      </div>
    );
  }

  const anos = idade(cliente.dataNascimento);

  return (
    <div className="page">
      <nav aria-label="Trilha">
        <Link to="/clientes" className="text-sm">
          ← Clientes
        </Link>
      </nav>

      <header className="card card-pad">
        <div className="row-between">
          <div className="row" style={{ flexWrap: 'nowrap', minWidth: 0 }}>
            <span className="avatar avatar-lg" aria-hidden="true">
              {iniciais(cliente.nome)}
            </span>
            <div style={{ minWidth: 0 }}>
              <div className="row" style={{ gap: 'var(--space-3)' }}>
                <h1 className="card-title" style={{ fontSize: 'var(--text-xl)' }}>
                  {cliente.nome}
                </h1>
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
            </div>
          </div>

          <div className="row" style={{ gap: 'var(--space-2)' }}>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setEditando(true)}>
              Editar
            </button>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => void alternarSituacao()}
            >
              {cliente.ativo ? 'Inativar' : 'Reativar'}
            </button>
            <button
              type="button"
              className="btn btn-danger btn-sm"
              onClick={() => setConfirmandoExclusao(true)}
            >
              Excluir
            </button>
          </div>
        </div>

        {(cliente.queixaPrincipal || cliente.condicoesSaude || cliente.medicamentos) && (
          <dl className="form-grid" style={{ marginTop: 'var(--space-6)' }}>
            {cliente.queixaPrincipal && (
              <Detalhe rotulo="Queixa principal" valor={cliente.queixaPrincipal} />
            )}
            {cliente.condicoesSaude && (
              <Detalhe rotulo="Condicoes de saude" valor={cliente.condicoesSaude} />
            )}
            {cliente.medicamentos && <Detalhe rotulo="Medicamentos" valor={cliente.medicamentos} />}
            {cliente.observacoes && <Detalhe rotulo="Observacoes" valor={cliente.observacoes} />}
          </dl>
        )}
      </header>

      <div className="tabs" role="tablist" aria-label="Secoes do cliente">
        {ABAS.map(({ id: idAba, rotulo }) => (
          <button
            key={idAba}
            type="button"
            role="tab"
            id={`aba-${idAba}`}
            aria-selected={aba === idAba}
            aria-controls={`painel-${idAba}`}
            className="tab"
            onClick={() => setAba(idAba)}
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

      <ConfirmarAcao
        aberto={confirmandoExclusao}
        titulo="Excluir cliente"
        mensagem={
          `Excluir ${cliente.nome}? Se houver sessoes registradas, o cadastro sera inativado em vez ` +
          'de excluido, para preservar prontuarios e lancamentos.'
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
      <dd className="text-sm" style={{ marginTop: 'var(--space-2)', lineHeight: 1.7 }}>
        {valor}
      </dd>
    </div>
  );
}
