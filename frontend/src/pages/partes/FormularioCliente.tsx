import { useEffect, useState, type FormEvent } from 'react';
import { CampoEscolha, CampoTexto, CampoTextoLongo } from '../../components/Campo';
import { Modal } from '../../components/Modal';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import type { Cliente, Sexo, TipoAtendimento } from '../../lib/types';

interface Formulario {
  nome: string;
  dataNascimento: string;
  telefone: string;
  email: string;
  sexo: Sexo | null;
  profissao: string;
  queixaPrincipal: string;
  condicoesSaude: string;
  medicamentos: string;
  observacoes: string;
  tipoAtendimento: TipoAtendimento;
}

const VAZIO: Formulario = {
  nome: '',
  dataNascimento: '',
  telefone: '',
  email: '',
  sexo: null,
  profissao: '',
  queixaPrincipal: '',
  condicoesSaude: '',
  medicamentos: '',
  observacoes: '',
  tipoAtendimento: 'AVULSO',
};

/**
 * Cadastro e edicao de cliente.
 *
 * Os campos sao os da proposta, nada alem: dados pessoais, saude e
 * modalidade. Campo a mais em ficha clinica e dado sensivel guardado sem
 * necessidade.
 */
export function FormularioCliente({
  aberto,
  cliente,
  aoFechar,
  aoSalvar,
}: {
  aberto: boolean;
  cliente: Cliente | null;
  aoFechar: () => void;
  aoSalvar: (cliente: Cliente) => void;
}) {
  const avisos = useAvisos();
  const editando = cliente !== null;

  const [form, setForm] = useState<Formulario>(VAZIO);
  const [erroNome, setErroNome] = useState<string | undefined>();
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);

  useEffect(() => {
    if (!aberto) return;
    setForm(cliente ? paraFormulario(cliente) : VAZIO);
    setErro(null);
    setErroNome(undefined);
  }, [aberto, cliente]);

  function definir<K extends keyof Formulario>(campo: K, valor: Formulario[K]) {
    setForm((atual) => ({ ...atual, [campo]: valor }));
  }

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    if (!form.nome.trim()) {
      setErroNome('Informe o nome do cliente.');
      return;
    }
    setErroNome(undefined);
    setSalvando(true);

    // Campo em branco vira null: o banco guarda ausencia de dado como null,
    // nao como string vazia.
    const corpo = {
      nome: form.nome.trim(),
      dataNascimento: form.dataNascimento || null,
      telefone: ouNulo(form.telefone),
      email: ouNulo(form.email),
      sexo: form.sexo,
      profissao: ouNulo(form.profissao),
      queixaPrincipal: ouNulo(form.queixaPrincipal),
      condicoesSaude: ouNulo(form.condicoesSaude),
      medicamentos: ouNulo(form.medicamentos),
      observacoes: ouNulo(form.observacoes),
      tipoAtendimento: form.tipoAtendimento,
    };

    try {
      const salvo = editando
        ? await api.put<Cliente>(`/api/clientes/${cliente.id}`, corpo)
        : await api.post<Cliente>('/api/clientes', corpo);
      avisos.sucesso(editando ? 'Cliente atualizado.' : 'Cliente cadastrado.');
      aoSalvar(salvo);
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Nao foi possivel salvar o cliente.');
    } finally {
      setSalvando(false);
    }
  }

  return (
    <Modal
      aberto={aberto}
      titulo={editando ? 'Editar cliente' : 'Novo cliente'}
      descricao={editando ? undefined : 'Somente o nome e obrigatorio; o resto pode vir depois.'}
      aoFechar={aoFechar}
      rodape={
        <>
          <button type="button" className="btn btn-secondary" onClick={aoFechar} disabled={salvando}>
            Cancelar
          </button>
          <button type="submit" form="form-cliente" className="btn btn-primary" disabled={salvando}>
            {salvando ? 'Salvando...' : 'Salvar cliente'}
          </button>
        </>
      }
    >
      <form id="form-cliente" className="stack" onSubmit={aoEnviar} noValidate>
        <div className="form-section">
          <p className="form-section-title">Dados pessoais</p>

          <CampoTexto
            rotulo="Nome completo"
            obrigatorio
            value={form.nome}
            onChange={(e) => definir('nome', e.target.value)}
            erro={erroNome}
            maxLength={150}
            autoComplete="name"
            required
          />

          <div className="form-grid">
            <CampoTexto
              rotulo="Data de nascimento"
              type="date"
              value={form.dataNascimento}
              onChange={(e) => definir('dataNascimento', e.target.value)}
            />
            <CampoTexto
              rotulo="Telefone / WhatsApp"
              type="tel"
              value={form.telefone}
              onChange={(e) => definir('telefone', e.target.value)}
              placeholder="(11) 99999-0000"
              maxLength={20}
              autoComplete="tel"
            />
          </div>

          <div className="form-grid">
            <CampoTexto
              rotulo="E-mail"
              type="email"
              value={form.email}
              onChange={(e) => definir('email', e.target.value)}
              maxLength={150}
              autoComplete="email"
            />
            <CampoTexto
              rotulo="Profissao"
              value={form.profissao}
              onChange={(e) => definir('profissao', e.target.value)}
              maxLength={100}
            />
          </div>

          <CampoEscolha<Sexo>
            rotulo="Sexo"
            valor={form.sexo}
            opcoes={[
              { valor: 'FEMININO', rotulo: 'Feminino' },
              { valor: 'MASCULINO', rotulo: 'Masculino' },
              { valor: 'OUTRO', rotulo: 'Outro' },
            ]}
            aoMudar={(valor) => definir('sexo', valor)}
            permiteLimpar
          />
        </div>

        <div className="form-section">
          <p className="form-section-title">Saude e historico</p>

          <CampoTextoLongo
            rotulo="Queixa principal"
            value={form.queixaPrincipal}
            onChange={(e) => definir('queixaPrincipal', e.target.value)}
            placeholder="Dores cronicas no trapezio e cervical..."
            rows={3}
          />
          <CampoTexto
            rotulo="Condicoes de saude"
            value={form.condicoesSaude}
            onChange={(e) => definir('condicoesSaude', e.target.value)}
            placeholder="Hipertensao leve (controlada)"
          />
          <CampoTexto
            rotulo="Medicamentos em uso"
            value={form.medicamentos}
            onChange={(e) => definir('medicamentos', e.target.value)}
          />
          <CampoTextoLongo
            rotulo="Observacoes gerais"
            value={form.observacoes}
            onChange={(e) => definir('observacoes', e.target.value)}
            placeholder="Contraindicacoes, preferencias ou historico relevante..."
            rows={3}
          />
        </div>

        <div className="form-section">
          <p className="form-section-title">Tipo de atendimento</p>
          <CampoEscolha<TipoAtendimento>
            rotulo="Modalidade"
            valor={form.tipoAtendimento}
            opcoes={[
              { valor: 'AVULSO', rotulo: 'Avulso' },
              { valor: 'PACOTE', rotulo: 'Pacote' },
            ]}
            aoMudar={(valor) => definir('tipoAtendimento', valor ?? 'AVULSO')}
            obrigatorio
          />
        </div>

        {erro && (
          <p className="field-error" role="alert">
            {erro}
          </p>
        )}
      </form>
    </Modal>
  );
}

function ouNulo(valor: string): string | null {
  const limpo = valor.trim();
  return limpo === '' ? null : limpo;
}

function paraFormulario(cliente: Cliente): Formulario {
  return {
    nome: cliente.nome,
    dataNascimento: cliente.dataNascimento ?? '',
    telefone: cliente.telefone ?? '',
    email: cliente.email ?? '',
    sexo: cliente.sexo,
    profissao: cliente.profissao ?? '',
    queixaPrincipal: cliente.queixaPrincipal ?? '',
    condicoesSaude: cliente.condicoesSaude ?? '',
    medicamentos: cliente.medicamentos ?? '',
    observacoes: cliente.observacoes ?? '',
    tipoAtendimento: cliente.tipoAtendimento,
  };
}
