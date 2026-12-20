/** Contrato de GET/POST /api/v1/cdts (sección 4.2). Los números de cuenta SIEMPRE llegan enmascarados. */

export type TipoCuenta = 'AHORROS' | 'CORRIENTE';

export interface Cuenta {
  id: string;
  tipo: TipoCuenta;
  numero: string;
  saldoDisponible: number;
}

export interface PlazoOfertado {
  dias: number;
  tasaEA: number;
  fechaVencimiento: string;
  diasReales: number;
}

export interface Oferta {
  montoMinimo: number;
  porcentajeRetencion: number;
  publicadaEn: string;
  plazos: PlazoOfertado[];
}

export interface Cdt {
  id: string;
  cuenta: string;
  monto: number;
  plazoDias: number;
  tasaEA: number;
  apertura: string;
  vencimiento: string;
  diasReales: number;
  intereses: number;
  retencion: number;
  netoAlVencimiento: number;
  estado: 'ACTIVO' | 'PAGADO';
}

export interface ResumenCdts {
  cuentas: Cuenta[];
  oferta: Oferta;
  cdts: Cdt[];
}

export interface SolicitudApertura {
  cuentaId: string;
  monto: number;
  plazoDias: number;
  /** La tasa que el cliente vio y aceptó. */
  tasaEA: number;
}

export interface CdtAbierto extends Cdt {
  saldoDisponibleCuenta: number;
  registradoEn: string;
}

export interface ErrorApi {
  codigo: string;
  mensaje: string;
  campos?: { campo: string; codigo: string }[];
  tasaVigente?: number;
}
