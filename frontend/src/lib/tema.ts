/*
 * Tema claro / escuro.
 *
 * Três estados, não dois: "sistema" é o padrão e acompanha a preferência do
 * sistema operacional. Quem escolhe "claro" ou "escuro" fixa a escolha, e ela
 * passa a valer mesmo que o sistema mude.
 *
 * O atributo `data-tema` no <html> é o que as folhas de estilo leem; a
 * ausência dele significa "siga o sistema" e ativa a media query.
 */

export type Tema = 'sistema' | 'claro' | 'escuro';

const CHAVE = 'terapia.tema';

export function lerTema(): Tema {
  try {
    const valor = localStorage.getItem(CHAVE);
    return valor === 'claro' || valor === 'escuro' ? valor : 'sistema';
  } catch {
    // Armazenamento bloqueado (janela anônima, cookies desativados): o tema
    // segue o sistema nesta sessão em vez de quebrar a aplicação.
    return 'sistema';
  }
}

export function aplicarTema(tema: Tema): void {
  const raiz = document.documentElement;

  if (tema === 'sistema') {
    raiz.removeAttribute('data-tema');
  } else {
    raiz.setAttribute('data-tema', tema);
  }

  try {
    if (tema === 'sistema') {
      localStorage.removeItem(CHAVE);
    } else {
      localStorage.setItem(CHAVE, tema);
    }
  } catch {
    /* sem persistência: a escolha vale só para esta aba */
  }
}

/** Qual tema está realmente na tela agora, resolvendo "sistema". */
export function temaEfetivo(tema: Tema): 'claro' | 'escuro' {
  if (tema !== 'sistema') {
    return tema;
  }
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'escuro' : 'claro';
}

/**
 * Aplica o tema salvo antes do React montar. Chamado do main.tsx para que a
 * primeira pintura já saia no tema certo — sem isso, a tela pisca em claro
 * antes de escurecer.
 */
export function inicializarTema(): void {
  aplicarTema(lerTema());
}
