import { useEffect, useRef, type ReactNode } from 'react';

/**
 * Modal acessivel.
 *
 * - Fecha com Escape e com clique fora.
 * - Prende o foco dentro do dialogo enquanto aberto (Tab e Shift+Tab).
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

  useEffect(() => {
    if (!aberto) return;

    focoAnteriorRef.current = document.activeElement as HTMLElement | null;

    const overflowOriginal = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    // Foca o primeiro campo util; se nao houver, o proprio dialogo.
    const primeiro = dialogoRef.current?.querySelector<HTMLElement>(
      'input:not([type="hidden"]), textarea, select, button',
    );
    (primeiro ?? dialogoRef.current)?.focus();

    function aoTeclar(evento: KeyboardEvent) {
      if (evento.key === 'Escape') {
        evento.stopPropagation();
        aoFechar();
        return;
      }
      if (evento.key !== 'Tab' || !dialogoRef.current) return;

      const focaveis = Array.from(
        dialogoRef.current.querySelectorAll<HTMLElement>(
          'a[href], button:not([disabled]), input:not([type="hidden"]):not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])',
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
  }, [aberto, aoFechar]);

  if (!aberto) return null;

  const idTitulo = 'modal-titulo';
  const idDescricao = descricao ? 'modal-descricao' : undefined;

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
        aria-describedby={idDescricao}
        tabIndex={-1}
      >
        <div className="modal-header">
          <div>
            <h2 id={idTitulo} className="modal-title">
              {titulo}
            </h2>
            {descricao && (
              <p id={idDescricao} className="text-sm muted" style={{ marginTop: 4 }}>
                {descricao}
              </p>
            )}
          </div>
          <button type="button" className="btn btn-ghost btn-sm" onClick={aoFechar} aria-label="Fechar">
            ✕
          </button>
        </div>
        <div className="modal-body">{children}</div>
        {rodape && <div className="modal-footer">{rodape}</div>}
      </div>
    </div>
  );
}

/**
 * Confirmacao de acao destrutiva. Exige um passo explicito antes de excluir
 * ou cancelar qualquer coisa — nada some com um clique so.
 */
export function ConfirmarAcao({
  aberto,
  titulo,
  mensagem,
  rotuloConfirmar = 'Confirmar',
  destrutivo = true,
  processando = false,
  aoConfirmar,
  aoCancelar,
}: {
  aberto: boolean;
  titulo: string;
  mensagem: string;
  rotuloConfirmar?: string;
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
          <button type="button" className="btn btn-secondary" onClick={aoCancelar} disabled={processando}>
            Cancelar
          </button>
          <button
            type="button"
            className={`btn ${destrutivo ? 'btn-danger' : 'btn-primary'}`}
            onClick={aoConfirmar}
            disabled={processando}
          >
            {processando ? 'Processando...' : rotuloConfirmar}
          </button>
        </>
      }
    >
      <p style={{ fontSize: 'var(--text-base)', lineHeight: 1.7 }}>{mensagem}</p>
    </Modal>
  );
}
