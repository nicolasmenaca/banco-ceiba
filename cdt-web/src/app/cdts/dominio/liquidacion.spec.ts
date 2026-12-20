import { calcularRetencion, liquidar } from './liquidacion';

describe('liquidar (mismos valores que el servidor)', () => {
  it.each([
    // monto, tasa, díasReales → intereses, retención, neto (ejemplos del enunciado)
    [10_000_000, 9.1, 92, 221_954, 15_537, 10_206_417],
    [8_000_000, 9.85, 182, 383_669, 26_857, 8_356_812],
    [15_000_000, 10.4, 360, 1_537_571, 107_630, 16_429_941],
  ])('%i a %f %% por %i días', (monto, tasa, dias, intereses, retencion, neto) => {
    expect(liquidar(monto, tasa, dias, 7)).toEqual({ intereses, retencion, neto });
  });

  it('redondea la retención con mitades hacia arriba, sin errores de punto flotante', () => {
    expect(calcularRetencion(50, 7)).toBe(4); // 3,5 → 4
    expect(calcularRetencion(150, 7)).toBe(11); // 10,5 → 11
    expect(calcularRetencion(221_954, 7)).toBe(15_537);
  });
});
