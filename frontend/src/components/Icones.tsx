/*
 * Icones de interface: mesmo traco (1.4) e mesmo quadro (16x16) dos icones
 * da navegacao. Substituem glifos de texto (✕, ←, →), que mudam de desenho
 * conforme a fonte e o sistema operacional.
 */

import type { ReactNode } from 'react';

type Props = { className?: string };

function Base({ className = 'icone', children }: Props & { children: ReactNode }) {
  return (
    <svg className={className} viewBox="0 0 16 16" fill="none" aria-hidden="true" focusable="false">
      {children}
    </svg>
  );
}

const traco = {
  stroke: 'currentColor',
  strokeWidth: 1.4,
  strokeLinecap: 'round' as const,
  strokeLinejoin: 'round' as const,
};

export function IconeFechar(props: Props) {
  return (
    <Base {...props}>
      <path d="M4 4l8 8M12 4l-8 8" {...traco} />
    </Base>
  );
}

export function IconeAnterior(props: Props) {
  return (
    <Base {...props}>
      <path d="M10 3.5 5.5 8 10 12.5" {...traco} />
    </Base>
  );
}

export function IconeProximo(props: Props) {
  return (
    <Base {...props}>
      <path d="M6 3.5 10.5 8 6 12.5" {...traco} />
    </Base>
  );
}

export function IconeVoltar(props: Props) {
  return (
    <Base {...props}>
      <path d="M13 8H3.5M7 4 3 8l4 4" {...traco} />
    </Base>
  );
}

export function IconeMais(props: Props) {
  return (
    <Base {...props}>
      <circle cx="3.5" cy="8" r="1.2" fill="currentColor" />
      <circle cx="8" cy="8" r="1.2" fill="currentColor" />
      <circle cx="12.5" cy="8" r="1.2" fill="currentColor" />
    </Base>
  );
}

export function IconeFeito(props: Props) {
  return (
    <Base {...props}>
      <path d="M3.5 8.5 6.5 11.5 12.5 4.5" {...traco} />
    </Base>
  );
}
