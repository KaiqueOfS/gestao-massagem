import { useId, type ReactNode, type InputHTMLAttributes, type TextareaHTMLAttributes, type SelectHTMLAttributes } from 'react';

/**
 * Campos de formulario.
 *
 * Cada campo amarra rotulo, erro e dica ao controle por id — nao por
 * proximidade visual. Isso faz o leitor de tela anunciar o erro junto com o
 * campo e o clique no rotulo focar o controle certo.
 */

interface BaseProps {
  rotulo: string;
  erro?: string;
  dica?: string;
  obrigatorio?: boolean;
}

function Envoltorio({
  rotulo,
  erro,
  dica,
  obrigatorio,
  id,
  children,
}: BaseProps & { id: string; children: ReactNode }) {
  return (
    <div className="field">
      <label className="field-label" htmlFor={id}>
        {rotulo}
        {obrigatorio && (
          <span className="required" aria-hidden="true">
            *
          </span>
        )}
      </label>
      {children}
      {dica && !erro && (
        <span className="field-hint" id={`${id}-dica`}>
          {dica}
        </span>
      )}
      {erro && (
        <span className="field-error" id={`${id}-erro`} role="alert">
          {erro}
        </span>
      )}
    </div>
  );
}

function descricao(id: string, erro?: string, dica?: string): string | undefined {
  if (erro) return `${id}-erro`;
  if (dica) return `${id}-dica`;
  return undefined;
}

export function CampoTexto({
  rotulo,
  erro,
  dica,
  obrigatorio,
  ...props
}: BaseProps & InputHTMLAttributes<HTMLInputElement>) {
  const id = useId();
  return (
    <Envoltorio rotulo={rotulo} erro={erro} dica={dica} obrigatorio={obrigatorio} id={id}>
      <input
        id={id}
        className="input"
        aria-invalid={erro ? true : undefined}
        aria-describedby={descricao(id, erro, dica)}
        aria-required={obrigatorio || undefined}
        {...props}
      />
    </Envoltorio>
  );
}

export function CampoTextoLongo({
  rotulo,
  erro,
  dica,
  obrigatorio,
  ...props
}: BaseProps & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const id = useId();
  return (
    <Envoltorio rotulo={rotulo} erro={erro} dica={dica} obrigatorio={obrigatorio} id={id}>
      <textarea
        id={id}
        className="textarea"
        aria-invalid={erro ? true : undefined}
        aria-describedby={descricao(id, erro, dica)}
        aria-required={obrigatorio || undefined}
        {...props}
      />
    </Envoltorio>
  );
}

export function CampoSelecao({
  rotulo,
  erro,
  dica,
  obrigatorio,
  children,
  ...props
}: BaseProps & SelectHTMLAttributes<HTMLSelectElement>) {
  const id = useId();
  return (
    <Envoltorio rotulo={rotulo} erro={erro} dica={dica} obrigatorio={obrigatorio} id={id}>
      <select
        id={id}
        className="select"
        aria-invalid={erro ? true : undefined}
        aria-describedby={descricao(id, erro, dica)}
        aria-required={obrigatorio || undefined}
        {...props}
      >
        {children}
      </select>
    </Envoltorio>
  );
}

/**
 * Escolha unica entre poucas opcoes (sexo, modalidade, forma de pagamento).
 * Botoes em vez de <select> porque, com tres ou quatro opcoes, ver todas de
 * uma vez e mais rapido que abrir uma lista — e funciona melhor no toque.
 */
export function CampoEscolha<T extends string>({
  rotulo,
  valor,
  opcoes,
  aoMudar,
  erro,
  dica,
  obrigatorio,
  permiteLimpar = false,
}: {
  rotulo: string;
  valor: T | null;
  opcoes: { valor: T; rotulo: string }[];
  aoMudar: (valor: T | null) => void;
  erro?: string;
  dica?: string;
  obrigatorio?: boolean;
  permiteLimpar?: boolean;
}) {
  // useId, e nao o rotulo: "Forma de pagamento-grupo" teria espacos e seria
  // lido pelo aria-labelledby como tres ids diferentes.
  const id = useId();
  return (
    <div className="field">
      <span className="field-label" id={`${id}-grupo`}>
        {rotulo}
        {obrigatorio && (
          <span className="required" aria-hidden="true">
            *
          </span>
        )}
      </span>
      <div
        className="choice-group"
        role="group"
        aria-labelledby={`${id}-grupo`}
        aria-describedby={erro ? `${id}-erro` : dica ? `${id}-dica` : undefined}
      >
        {opcoes.map((opcao) => (
          <button
            key={opcao.valor}
            type="button"
            className="choice"
            aria-pressed={valor === opcao.valor}
            onClick={() => aoMudar(permiteLimpar && valor === opcao.valor ? null : opcao.valor)}
          >
            {opcao.rotulo}
          </button>
        ))}
      </div>
      {dica && !erro && (
        <span className="field-hint" id={`${id}-dica`}>
          {dica}
        </span>
      )}
      {erro && (
        <span className="field-error" id={`${id}-erro`} role="alert">
          {erro}
        </span>
      )}
    </div>
  );
}
