import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Conteudo, EsqueletoLista, Vazio } from '../components/Estados';
import { api } from '../lib/api';
import { formatarData, formatarTelefone, iniciais } from '../lib/format';
import type { ClienteResumo } from '../lib/types';
import { useRecurso } from '../lib/useRecurso';
import { EtiquetaSituacao } from './partes/EtiquetaStatus';
import { FormularioCliente } from './partes/FormularioCliente';

type Filtro = 'ativos' | 'todos';

/**
 * Lista de clientes com busca por nome.
 *
 * A busca vai ao servidor com atraso de 300ms apos a digitacao: sem isso,
 * cada tecla viraria uma requisicao.
 */
export function ClientesPage() {
  const navegar = useNavigate();

  const [busca, setBusca] = useState('');
  const [buscaAplicada, setBuscaAplicada] = useState('');
  const [filtro, setFiltro] = useState<Filtro>('ativos');
  const [formularioAberto, setFormularioAberto] = useState(false);

  useEffect(() => {
    const t = setTimeout(() => setBuscaAplicada(busca.trim()), 300);
    return () => clearTimeout(t);
  }, [busca]);

  const buscar = useCallback(
    (sinal: AbortSignal) => {
      const parametros = new URLSearchParams();
      if (buscaAplicada) parametros.set('nome', buscaAplicada);
      if (filtro === 'ativos') parametros.set('ativo', 'true');
      const query = parametros.toString();
      return api.get<ClienteResumo[]>(`/api/clientes${query ? `?${query}` : ''}`, sinal);
    },
    [buscaAplicada, filtro],
  );

  const { dados, carregando, erro, recarregar } = useRecurso(buscar, [buscaAplicada, filtro]);

  const listaVazia = (dados?.length ?? 0) === 0;
  const buscando = buscaAplicada.length > 0;

  return (
    <div className="page">
      <header className="page-header">
        <div>
          <h1 className="page-title">Clientes</h1>
          {dados && !buscando && (
            <p className="page-subtitle">
              {dados.length} {filtro === 'ativos' ? (dados.length === 1 ? 'cliente ativo' : 'clientes ativos') : dados.length === 1 ? 'cliente' : 'clientes'}
            </p>
          )}
        </div>
        <button type="button" className="btn btn-primary" onClick={() => setFormularioAberto(true)}>
          Novo cliente
        </button>
      </header>

      <section className="card">
        <div className="card-header">
          <div className="field" style={{ flex: 1, minWidth: 220 }}>
            <label className="sr-only" htmlFor="busca-cliente">
              Buscar cliente por nome
            </label>
            <input
              id="busca-cliente"
              className="input"
              type="search"
              placeholder="Buscar por nome…"
              autoComplete="off"
              value={busca}
              onChange={(e) => setBusca(e.target.value)}
            />
          </div>
          <div className="choice-group" role="group" aria-label="Filtrar por situação">
            <button
              type="button"
              className="choice"
              aria-pressed={filtro === 'ativos'}
              onClick={() => setFiltro('ativos')}
            >
              Ativos
            </button>
            <button
              type="button"
              className="choice"
              aria-pressed={filtro === 'todos'}
              onClick={() => setFiltro('todos')}
            >
              Todos
            </button>
          </div>
        </div>

        <Conteudo
          carregando={carregando}
          erro={erro}
          dados={dados}
          recarregar={recarregar}
          esqueleto={<EsqueletoLista linhas={4} />}
        >
          {(clientes) =>
            listaVazia ? (
              buscando ? (
                <Vazio
                  titulo="Nenhum cliente encontrado"
                  texto={`Nada corresponde a "${buscaAplicada}". Verifique a grafia ou limpe a busca.`}
                  acao={
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => setBusca('')}>
                      Limpar busca
                    </button>
                  }
                />
              ) : filtro === 'ativos' ? (
                <Vazio
                  titulo="Nenhum cliente ativo"
                  texto="Cadastre um cliente para começar. Se já houver clientes inativos, eles continuam com o histórico guardado em “Todos”."
                  acao={
                    <div className="row" style={{ justifyContent: 'center' }}>
                      <button type="button" className="btn btn-primary btn-sm" onClick={() => setFormularioAberto(true)}>
                        Cadastrar cliente
                      </button>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => setFiltro('todos')}>
                        Ver todos
                      </button>
                    </div>
                  }
                />
              ) : (
                <Vazio
                  titulo="Nenhum cliente ainda"
                  texto="Cadastre seu primeiro cliente para começar a agendar sessões e registrar prontuários."
                  acao={
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => setFormularioAberto(true)}
                    >
                      Cadastrar cliente
                    </button>
                  }
                />
              )
            ) : (
              <>
                <p className="sr-only" role="status">
                  {clientes.length} {clientes.length === 1 ? 'cliente' : 'clientes'}
                </p>
                <div className="list">
                  {clientes.map((cliente) => (
                    <button
                      key={cliente.id}
                      type="button"
                      className="list-item"
                      onClick={() => navegar(`/clientes/${cliente.id}`)}
                    >
                      <span className="avatar" aria-hidden="true">
                        {iniciais(cliente.nome)}
                      </span>
                      <span className="list-item-main">
                        <span className="list-item-title">{cliente.nome}</span>
                        <span className="list-item-meta">
                          {cliente.telefone ? formatarTelefone(cliente.telefone) : 'Sem telefone'}
                          {' · '}
                          {cliente.tipoAtendimento === 'PACOTE' ? 'Pacote' : 'Avulso'}
                        </span>
                      </span>
                      <span className="row" style={{ gap: 'var(--space-3)', flexWrap: 'nowrap' }}>
                        <span
                          className="list-item-meta list-item-desde"
                          style={{ whiteSpace: 'nowrap' }}
                        >
                          Desde {formatarData(cliente.createdAt.slice(0, 10))}
                        </span>
                        <EtiquetaSituacao ativo={cliente.ativo} />
                      </span>
                    </button>
                  ))}
                </div>
              </>
            )
          }
        </Conteudo>
      </section>

      <FormularioCliente
        aberto={formularioAberto}
        cliente={null}
        aoFechar={() => setFormularioAberto(false)}
        aoSalvar={(cliente) => {
          setFormularioAberto(false);
          navegar(`/clientes/${cliente.id}`);
        }}
      />
    </div>
  );
}
