import axe from 'axe-core';

/**
 * Roda o axe-core (as mesmas regras WCAG 2.x A/AA usadas na auditoria manual)
 * sobre um trecho renderizado e devolve as violacoes em texto legivel.
 *
 * Contraste de cor fica DESLIGADO aqui: o jsdom nao calcula layout nem estilo
 * computado de verdade, entao a regra daria resposta sem sentido. Contraste e
 * conferido no navegador real (ver README, "Acessibilidade").
 */
export async function violacoesDeAcessibilidade(raiz: HTMLElement): Promise<string[]> {
  const resultado = await axe.run(raiz, {
    runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] },
    rules: { 'color-contrast': { enabled: false }, region: { enabled: false } },
  });
  return resultado.violations.map(
    (v) => `${v.id} [${v.impact}]: ${v.nodes.map((n) => n.target.join(' ')).join(' | ')}`,
  );
}
