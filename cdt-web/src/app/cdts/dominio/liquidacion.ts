/**
 * Previsualización de la liquidación. DEBE coincidir peso a peso con CalculadoraLiquidacion (servidor):
 *  - intereses = round(monto × ((1 + tasa/100)^(díasReales/365) − 1)), mismo orden de operaciones
 *    en doble precisión (Java StrictMath.pow y Math.pow de JS siguen IEEE 754).
 *  - retención = intereses × porcentaje / 100 con mitades hacia arriba, en aritmética ENTERA
 *    (centésimas de porcentaje) para no arrastrar errores de punto flotante.
 * Las tasas, el plazo y el porcentaje vienen del servidor: aquí no hay ninguna tabla quemada.
 */
export interface Liquidacion {
  intereses: number;
  retencion: number;
  neto: number;
}

export function calcularIntereses(monto: number, tasaEA: number, diasReales: number): number {
  return Math.round(monto * (Math.pow(1 + tasaEA / 100, diasReales / 365) - 1));
}

export function calcularRetencion(intereses: number, porcentaje: number): number {
  const centesimas = Math.round(porcentaje * 100);
  return Math.floor((intereses * centesimas + 5_000) / 10_000);
}

export function liquidar(monto: number, tasaEA: number, diasReales: number, porcentajeRetencion: number): Liquidacion {
  const intereses = calcularIntereses(monto, tasaEA, diasReales);
  const retencion = calcularRetencion(intereses, porcentajeRetencion);
  return { intereses, retencion, neto: monto + intereses - retencion };
}
