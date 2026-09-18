import { useEffect, useId, useRef, useState } from 'react';

export interface AcaoMenu {
  rotulo: string;
  aoEscolher: () => void;
  destrutiva?: boolean;
}

/**
 * Menu de acoes secundarias.
 *
 * Existe para que so as duas acoes de uso diario fiquem visiveis no cartao —
 * o resto (cancelar, excluir) mora aqui. Sem isso, cinco botoes de mesmo peso
 * competem pela atencao e nenhum se destaca.
 *
 * Fecha com Escape, com clique fora e ao escolher uma acao; navegavel por
 * teclado como um menu de verdade.
 */
export function MenuAcoes({ acoes, rotulo = 'Mais acoes' }: { acoes: AcaoMenu[]; rotulo?: string }) {
  const [aberto, setAberto] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  const id = useId();

  useEffect(() => {
    if (!aberto) return;

    function aoClicarFora(evento: MouseEvent) {
      if (!containerRef.current?.contains(evento.target as Node)) {
        setAberto(false);
      }
    }
    function aoTeclar(evento: KeyboardEvent) {
      if (evento.key === 'Escape') setAberto(false);
    }

    document.addEventListener('mousedown', aoClicarFora);
    document.addEventListener('keydown', aoTeclar);
    return () => {
      document.removeEventListener('mousedown', aoClicarFora);
      document.removeEventListener('keydown', aoTeclar);
    };
  }, [aberto]);

  return (
    <div className="menu-acoes" ref={containerRef}>
      <button
        type="button"
        className="btn btn-ghost btn-sm"
        aria-label={rotulo}
        aria-haspopup="menu"
        aria-expanded={aberto}
        aria-controls={aberto ? id : undefined}
        onClick={() => setAberto((a) => !a)}
      >
        <svg width="16" height="16" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
          <circle cx="3" cy="8" r="1.4" />
          <circle cx="8" cy="8" r="1.4" />
          <circle cx="13" cy="8" r="1.4" />
        </svg>
      </button>

      {aberto && (
        <div className="menu-lista" id={id} role="menu">
          {acoes.map((acao) => (
            <button
              key={acao.rotulo}
              type="button"
              role="menuitem"
              className={`menu-item${acao.destrutiva ? ' menu-item-danger' : ''}`}
              onClick={() => {
                setAberto(false);
                acao.aoEscolher();
              }}
            >
              {acao.rotulo}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
