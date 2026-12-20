import axe from 'axe-core';

/**
 * Revisión automática WCAG 2.x A/AA con axe-core sobre el DOM renderizado.
 * jsdom no calcula estilos ni layout: el contraste de color se revisa aparte (ver DECISIONES.md).
 */
export async function violacionesDeAccesibilidad(elemento: Element): Promise<string[]> {
  const resultado = await axe.run(elemento, {
    runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'] },
    rules: { 'color-contrast': { enabled: false } },
  });
  return resultado.violations.map((v) => `${v.id}: ${v.help} (${v.nodes.length})`);
}
