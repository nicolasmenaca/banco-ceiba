import { CdtAbierto, Cuenta, Oferta, ResumenCdts } from '../cdts/data/modelos';

export const CUENTAS: Cuenta[] = [
  { id: 'cta-ahorros', tipo: 'AHORROS', numero: '••••4821', saldoDisponible: 18_500_000 },
  { id: 'cta-corriente', tipo: 'CORRIENTE', numero: '••••0356', saldoDisponible: 3_200_000 },
];

/** Oferta del enunciado para una apertura el lunes 2027-03-01. */
export const OFERTA: Oferta = {
  montoMinimo: 1_000_000,
  porcentajeRetencion: 7,
  publicadaEn: '2027-03-01T13:30:00Z',
  plazos: [
    { dias: 90, tasaEA: 9.1, fechaVencimiento: '2027-06-01', diasReales: 92 },
    { dias: 180, tasaEA: 9.6, fechaVencimiento: '2027-08-30', diasReales: 182 },
    { dias: 360, tasaEA: 10.2, fechaVencimiento: '2028-02-24', diasReales: 360 },
  ],
};

export const RESUMEN: ResumenCdts = {
  cuentas: CUENTAS,
  oferta: OFERTA,
  cdts: [
    {
      id: 'cdt-1', cuenta: '••••4821', monto: 8_000_000, plazoDias: 180, tasaEA: 9.85, apertura: '2026-09-14',
      vencimiento: '2027-03-15', diasReales: 182, intereses: 383_669, retencion: 26_857, netoAlVencimiento: 8_356_812,
      estado: 'ACTIVO',
    },
  ],
};

export const CDT_ABIERTO: CdtAbierto = {
  id: 'cdt-nuevo', estado: 'ACTIVO', cuenta: '••••4821', monto: 10_000_000, plazoDias: 90, tasaEA: 9.1,
  apertura: '2027-03-01', vencimiento: '2027-06-01', diasReales: 92, intereses: 221_954, retencion: 15_537,
  netoAlVencimiento: 10_206_417, saldoDisponibleCuenta: 8_500_000, registradoEn: '2027-03-01T15:04:05Z',
};
