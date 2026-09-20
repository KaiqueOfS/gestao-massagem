import { useEffect, useId, useRef, useState, type KeyboardEvent as TecladoReact } from 'react';
import { IconeMais } from './Icones';

export interface AcaoMenu {
  rotulo: string;
  aoEscolher: () => void;
  destrutiva?: boolean;
}

/**
 * Menu de acoes secundarias.
 *
 * Existe para que so a acao de uso diario fique visivel — o resto (cancelar,
 * excluir, inativar) mora aqui. Sem isso, varios botoes de mesmo peso
 * competem pela atencao e nenhum se destaca.
 *
 * Teclado de menu de verdade: ao abrir, o foco vai para o primeiro item;
 * setas e Home/End navegam; Escape fecha e devolve o foco ao botao; Tab fecha.
 */
export function MenuAcoes({ acoes, rotulo = 'Mais ações' }: { acoes: AcaoMenu[]; rotulo?: string }) {
  const [aberto, setAberto] = useState(false);
  const [posicao, setPosicao] = useState<{ top: number; right: number } | null>(null);
  const containerRef = useRef<HTMLDivElement>(null);
  const botaoRef = useRef<HTMLButtonElement>(null);
  const itensRef = useRef<(HTMLButtonElement | null)[]>([]);
  const id = useId();

  useEffect(() => {
    if (!aberto) return;
    itensRef.current[0]?.focus();

    function aoClicarFora(evento: MouseEvent) {
      if (!containerRef.current?.contains(evento.target as Node)) {
        setAberto(false);
      }
    }
    // Posicao fixa calculada do botao: dentro de uma tabela com rolagem, um
    // menu absoluto seria cortado pela borda do container.
    function fecharAoRolar() {
      setAberto(false);
    }
    document.addEventListener('mousedown', aoClicarFora);
    window.addEventListener('resize', fecharAoRolar);
    window.addEventListener('scroll', fecharAoRolar, true);
    return () => {
      document.removeEventListener('mousedown', aoClicarFora);
      window.removeEventListener('resize', fecharAoRolar);
      window.removeEventListener('scroll', fecharAoRolar, true);
    };
  }, [aberto]);

  function abrir() {
    const r = botaoRef.current?.getBoundingClientRect();
    if (r) {
      const alturaEstimada = acoes.length * 44 + 12;
      const cabeAbaixo = r.bottom + alturaEstimada < window.innerHeight;
      setPosicao({
        top: cabeAbaixo ? r.bottom + 4 : Math.max(8, r.top - alturaEstimada - 4),
        right: window.innerWidth - r.right,
      });
    }
    setAberto(true);
  }

  function fechar(devolverFoco: boolean) {
    setAberto(false);
    if (devolverFoco) botaoRef.current?.focus();
  }

  function aoTeclarNoMenu(evento: TecladoReact<HTMLDivElement>) {
    const itens = itensRef.current.filter((el): el is HTMLButtonElement => el !== null);
    const atual = itens.indexOf(document.activeElement as HTMLButtonElement);

    switch (evento.key) {
      case 'ArrowDown':
        evento.preventDefault();
        itens[(atual + 1) % itens.length]?.focus();
        break;
      case 'ArrowUp':
        evento.preventDefault();
        itens[(atual - 1 + itens.length) % itens.length]?.focus();
        break;
      case 'Home':
        evento.preventDefault();
        itens[0]?.focus();
        break;
      case 'End':
        evento.preventDefault();
        itens[itens.length - 1]?.focus();
        break;
      case 'Escape':
        // Nao deixa o Escape chegar a um modal por baixo.
        evento.stopPropagation();
        evento.nativeEvent.stopImmediatePropagation();
        fechar(true);
        break;
      case 'Tab':
        fechar(false);
        break;
    }
  }

  return (
    <div className="menu-acoes" ref={containerRef}>
      <button
        ref={botaoRef}
        type="button"
        className="btn btn-ghost btn-sm btn-icone"
        aria-label={rotulo}
        aria-haspopup="menu"
        aria-expanded={aberto}
        aria-controls={aberto ? id : undefined}
        onClick={() => (aberto ? setAberto(false) : abrir())}
        onKeyDown={(e) => {
          if (e.key === 'ArrowDown' && !aberto) {
            e.preventDefault();
            abrir();
          }
        }}
      >
        <IconeMais />
      </button>

      {aberto && (
        <div
          className="menu-lista"
          id={id}
          role="menu"
          aria-label={rotulo}
          onKeyDown={aoTeclarNoMenu}
          style={posicao ? { position: 'fixed', top: posicao.top, right: posicao.right } : undefined}
        >
          {acoes.map((acao, indice) => (
            <button
              key={acao.rotulo}
              ref={(el) => {
                itensRef.current[indice] = el;
              }}
              type="button"
              role="menuitem"
              tabIndex={-1}
              className={`menu-item${acao.destrutiva ? ' menu-item-danger' : ''}`}
              onClick={() => {
                fechar(true);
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
