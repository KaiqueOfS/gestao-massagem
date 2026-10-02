import { type FormEvent, useEffect, useRef, useState } from 'react';
import { CampoEscolha, CampoTexto, CampoTextoLongo } from '../../components/Campo';
import { Modal } from '../../components/Modal';
import { useAvisos } from '../../components/Toast';
import { ApiError, api } from '../../lib/api';
import { hojeIso } from '../../lib/format';
import type { Cliente, ClienteResumo, Sexo, TipoAtendimento } from '../../lib/types';
import {
  MENSAGEM_NASCIMENTO,
  MENSAGEM_TELEFONE,
  nascimentoValido,
  nomeNormalizado,
  telefoneValido,
} from '../../lib/validacao';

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
 * necessidade. So o nome e obrigatorio — o cadastro rapido na recepcao nao
 * pode travar esperando a anamnese inteira.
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
  const [erroTelefone, setErroTelefone] = useState<string | undefined>();
  const [erroNascimento, setErroNascimento] = useState<string | undefined>();
  // Alerta, nao bloqueio: duas pessoas podem se chamar igual.
  const [homonimo, setHomonimo] = useState<ClienteResumo | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  // Trava imediata contra envio duplo: o estado so muda no proximo render.
  const travaRef = useRef(false);

  useEffect(() => {
    if (!aberto) return;
    setForm(cliente ? paraFormulario(cliente) : VAZIO);
    setErro(null);
    setErroNome(undefined);
    setErroTelefone(undefined);
    setErroNascimento(undefined);
    setHomonimo(null);
  }, [aberto, cliente]);

  function definir<K extends keyof Formulario>(campo: K, valor: Formulario[K]) {
    setForm((atual) => ({ ...atual, [campo]: valor }));
    if (campo === 'telefone') setErroTelefone(undefined);
    if (campo === 'dataNascimento') setErroNascimento(undefined);
    if (campo === 'nome') setHomonimo(null);
  }

  /** Ao sair do campo nome num cadastro novo: ja existe alguem com esse nome? */
  async function procurarHomonimo() {
    const nome = form.nome.trim();
    if (editando || nome.length < 3) return;
    try {
      const encontrados = await api.get<ClienteResumo[]>(`/api/clientes?nome=${encodeURIComponent(nome)}`);
      const igual = encontrados.find((c) => nomeNormalizado(c.nome) === nomeNormalizado(nome));
      setHomonimo(igual ?? null);
    } catch {
      // O alerta e cortesia: se a consulta falhar, o cadastro segue normalmente.
      setHomonimo(null);
    }
  }

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);

    const semNome = !form.nome.trim();
    const telefoneRuim = !telefoneValido(form.telefone);
    const nascimentoRuim = !nascimentoValido(form.dataNascimento, hojeIso());
    setErroNome(semNome ? 'Informe o nome do cliente — é o único campo obrigatório.' : undefined);
    setErroTelefone(telefoneRuim ? MENSAGEM_TELEFONE : undefined);
    setErroNascimento(nascimentoRuim ? MENSAGEM_NASCIMENTO : undefined);
    if (semNome || telefoneRuim || nascimentoRuim) return;
    if (travaRef.current) return;
    travaRef.current = true;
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
        // A versao lida ao abrir a ficha volta no PUT: e o que permite ao
        // servidor recusar uma gravacao feita sobre dado ja desatualizado,
        // em vez de apagar em silencio o que outra tela salvou.
        ? await api.put<Cliente>(`/api/clientes/${cliente.id}`, { ...corpo, versao: cliente.versao })
        : await api.post<Cliente>('/api/clientes', corpo);
      avisos.sucesso(editando ? 'Cadastro atualizado.' : 'Cliente cadastrado.');
      aoSalvar(salvo);
    } catch (e) {
      setErro(e instanceof ApiError ? e.message : 'Não foi possível salvar o cliente. Tente novamente.');
    } finally {
      travaRef.current = false;
      setSalvando(false);
    }
  }

  return (
    <Modal
      aberto={aberto}
      titulo={editando ? 'Editar cadastro' : 'Novo cliente'}
      descricao={editando ? cliente.nome : 'Só o nome é obrigatório; o resto pode ser preenchido depois.'}
      aoFechar={aoFechar}
      protegerAlteracoes
      rodape={(fechar) => (
        <>
          <button type="button" className="btn btn-secondary" onClick={fechar} disabled={salvando}>
            Cancelar
          </button>
          <button type="submit" form="form-cliente" className="btn btn-primary" disabled={salvando}>
            {salvando ? (
              <>
                <span className="spinner" aria-hidden="true" />
                Salvando…
              </>
            ) : editando ? (
              'Salvar alterações'
            ) : (
              'Cadastrar cliente'
            )}
          </button>
        </>
      )}
    >
      <form id="form-cliente" className="stack-lg" onSubmit={aoEnviar} noValidate>
        <fieldset className="form-section">
          <legend className="form-section-title">Identificação</legend>

          <CampoTexto
            rotulo="Nome completo"
            obrigatorio
            value={form.nome}
            onChange={(e) => definir('nome', e.target.value)}
            erro={erroNome}
            dica={
              homonimo
                ? `Já existe um cliente chamado "${homonimo.nome}"${homonimo.ativo ? '' : ' (inativo)'}. Se for outra pessoa, pode continuar.`
                : undefined
            }
            onBlur={() => void procurarHomonimo()}
            maxLength={150}
            autoComplete="off"
            required
          />

          <div className="form-grid">
            <CampoTexto
              rotulo="Telefone / WhatsApp"
              type="tel"
              inputMode="tel"
              value={form.telefone}
              onChange={(e) => definir('telefone', e.target.value)}
              erro={erroTelefone}
              placeholder="(11) 99999-0000"
              maxLength={20}
              autoComplete="off"
            />
            <CampoTexto
              rotulo="Data de nascimento"
              type="date"
              value={form.dataNascimento}
              onChange={(e) => definir('dataNascimento', e.target.value)}
              erro={erroNascimento}
              max={hojeIso()}
            />
          </div>

          <CampoEscolha<TipoAtendimento>
            rotulo="Modalidade"
            valor={form.tipoAtendimento}
            opcoes={[
              { valor: 'AVULSO', rotulo: 'Sessões avulsas' },
              { valor: 'PACOTE', rotulo: 'Pacote de sessões' },
            ]}
            aoMudar={(valor) => definir('tipoAtendimento', valor ?? 'AVULSO')}
            obrigatorio
          />
        </fieldset>

        <fieldset className="form-section">
          <legend className="form-section-title">Saúde</legend>

          <CampoTextoLongo
            rotulo="Queixa principal"
            value={form.queixaPrincipal}
            onChange={(e) => definir('queixaPrincipal', e.target.value)}
            placeholder="Ex.: dores crônicas no trapézio e na cervical"
            rows={3}
          />
          <div className="form-grid">
            <CampoTexto
              rotulo="Condições de saúde"
              value={form.condicoesSaude}
              onChange={(e) => definir('condicoesSaude', e.target.value)}
              placeholder="Ex.: hipertensão leve, controlada"
            />
            <CampoTexto
              rotulo="Medicamentos em uso"
              value={form.medicamentos}
              onChange={(e) => definir('medicamentos', e.target.value)}
            />
          </div>
          <CampoTextoLongo
            rotulo="Observações"
            value={form.observacoes}
            onChange={(e) => definir('observacoes', e.target.value)}
            placeholder="Ex.: contraindicações, preferências, histórico relevante"
            rows={3}
          />
        </fieldset>

        {/* Dados de contato e perfil: uteis, mas raramente no primeiro
            cadastro — recolhidos para o formulario nao parecer burocratico. */}
        <details className="form-mais" open={Boolean(cliente && (cliente.email || cliente.profissao || cliente.sexo))}>
          <summary>Mais dados pessoais (e-mail, profissão, sexo)</summary>
          <div className="stack" style={{ marginTop: 'var(--space-4)' }}>
            <div className="form-grid">
              <CampoTexto
                rotulo="E-mail"
                type="email"
                value={form.email}
                onChange={(e) => definir('email', e.target.value)}
                maxLength={150}
                autoComplete="off"
              />
              <CampoTexto
                rotulo="Profissão"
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
        </details>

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
