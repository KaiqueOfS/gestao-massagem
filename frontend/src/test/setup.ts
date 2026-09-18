import '@testing-library/jest-dom/vitest';

/**
 * jsdom nao implementa matchMedia. Sem este stub, qualquer componente que
 * consulte a preferencia de tema do sistema quebraria nos testes por um
 * motivo que nao existe no navegador.
 */
if (!window.matchMedia) {
  window.matchMedia = (consulta: string) =>
    ({
      matches: false,
      media: consulta,
      onchange: null,
      addEventListener: () => {},
      removeEventListener: () => {},
      addListener: () => {},
      removeListener: () => {},
      dispatchEvent: () => false,
    }) as MediaQueryList;
}
