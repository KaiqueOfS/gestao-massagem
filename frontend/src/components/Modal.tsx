import { useEffect, useId, useRef, type ReactNode } from 'react';
import { IconeFechar } from './Icones';

/**
 * Modal acessivel.
 *
 * - Fecha com Escape e com clique fora.
 * - Prende o foco dentro do dialogo enquanto aberto (Tab e Shift+Tab).
 * - Foco inicial no primeiro campo do conteudo — nunca no botao de fechar,
 *   que obrigaria quem usa teclado a pular por ele toda vez. Sem campo, vai
 *   para o elemento marcado com data-foco-inicial (a acao segura).
 * - Devolve o foco ao elemento que abriu, ao fechar.
 * - Trava a rolagem do fundo.
 */
export function Modal({
  aberto,
  titulo,
  descricao,
  aoFechar,
  children,
  rodape,
  tamanho = 'md',
}: {
  aberto: boolean;
  titulo: string;
  descricao?: string;
  aoFechar: () => void;
  children: ReactNode;
  rodape?: ReactNode;
  tamanho?: 'sm' | 'md';
}) {
  const dialogoRef = useRef<HTMLDivElement>(null);
  const focoAnteriorRef = useRef<HTMLElement | null>(null);
  const idTitulo = useId();
  const idDescricao = useId();

  // Quem chama costuma passar uma funcao nova a cada render. Guardar em ref
  // impede que o efeito abaixo rode de novo — o que devolveria o foco ao
  // primeiro campo no meio da digitacao.
  const aoFecharRef = useRef(aoFechar);
  aoFecharRef.current = aoFechar;

  useEffect(() => {
    if (!aberto) return;

    focoAnteriorRef.current = document.activeElement as HTMLElement | null;

    const overflowOriginal = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const dialogo = dialogoRef.current;
    const alvo =
      dialogo?.querySelector<HTMLElement>(
        '.modal-body input:not([type="hidden"]):not([disabled]), .modal-body textarea:not([disabled]), .modal-body select:not([disabled])',
      ) ?? dialogo?.querySelector<HTMLElement>('[data-foco-inicial]');
    (alvo ?? dialogo)?.focus();

    function aoTeclar(evento: KeyboardEvent) {
      if (evento.key === 'Escape') {
        evento.stopPropagation();
        aoFecharRef.current();
        return;
      }
      if (evento.key !== 'Tab' || !dialogoRef.current) return;

      const focaveis = Array.from(
        dialogoRef.current.querySelectorAll<HTMLElement>(
          'a[href], button:not([disabled]), input:not([type="hidden"]):not([disabled]), select:not([disabled]), textarea:not([disabled]), summary, [tabindex]:not([tabindex="-1"])',
        ),
      ).filter((el) => el.offsetParent !== null);

      if (focaveis.length === 0) return;

      const primeiroEl = focaveis[0];
      const ultimoEl = focaveis[focaveis.length - 1];

      if (evento.shiftKey && document.activeElement === primeiroEl) {
        evento.preventDefault();
        ultimoEl.focus();
      } else if (!evento.shiftKey && document.activeElement === ultimoEl) {
        evento.preventDefault();
        primeiroEl.focus();
      }
    }

    document.addEventListener('keydown', aoTeclar);
    return () => {
      document.removeEventListener('keydown', aoTeclar);
      document.body.style.overflow = overflowOriginal;
      focoAnteriorRef.current?.focus();
    };
  }, [aberto]);

  if (!aberto) return null;

  return (
    <div
      className="modal-backdrop"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) aoFechar();
      }}
    >
      <div
        ref={dialogoRef}
        className={`modal${tamanho === 'sm' ? ' modal-sm' : ''}`}
        role="dialog"
        aria-modal="true"
        aria-labelledby={idTitulo}
        aria-describedby={descricao ? idDescricao : undefined}
        tabIndex={-1}
      >
        <div className="modal-header">
          <div>
            <h2 id={idTitulo} className="modal-title">
              {titulo}
            </h2>
            {descricao && (
              <p id={idDescricao} className="modal-descricao">
                {descricao}
              </p>
            )}
          </div>
          <button type="button" className="btn btn-ghost btn-sm btn-icone" onClick={aoFechar} aria-label="Fechar">
            <IconeFechar />
          </button>
        </div>
        <div className="modal-body">{children}</div>
        {rodape && <div className="modal-footer">{rodape}</div>}
      </div>
    </div>
  );
}

/**
 * Confirmacao de acao destrutiva ou irreversivel. Nada some com um clique so.
 * O foco abre em "Voltar": Enter por reflexo nunca confirma a exclusao.
 */
export function ConfirmarAcao({
  aberto,
  titulo,
  mensagem,
  rotuloConfirmar = 'Confirmar',
  rotuloCancelar = 'Voltar',
  destrutivo = true,
  processando = false,
  aoConfirmar,
  aoCancelar,
}: {
  aberto: boolean;
  titulo: string;
  mensagem: string;
  rotuloConfirmar?: string;
  rotuloCancelar?: string;
  destrutivo?: boolean;
  processando?: boolean;
  aoConfirmar: () => void;
  aoCancelar: () => void;
}) {
  return (
    <Modal
      aberto={aberto}
      titulo={titulo}
      aoFechar={aoCancelar}
      tamanho="sm"
      rodape={
        <>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={aoCancelar}
            disabled={processando}
            data-foco-inicial
          >
            {rotuloCancelar}
          </button>
          <button
            type="button"
            className={`btn ${destrutivo ? 'btn-danger' : 'btn-primary'}`}
            onClick={aoConfirmar}
            disabled={processando}
          >
            {processando ? (
              <>
                <span className="spinner" aria-hidden="true" />
                Aguarde…
              </>
            ) : (
              rotuloConfirmar
            )}
          </button>
        </>
      }
    >
      <p className="modal-mensagem">{mensagem}</p>
    </Modal>
  );
}
