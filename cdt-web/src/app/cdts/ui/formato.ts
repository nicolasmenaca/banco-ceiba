import { Pipe, PipeTransform } from '@angular/core';
import { TipoCuenta } from '../data/modelos';

const PESOS = new Intl.NumberFormat('es-CO', { style: 'currency', currency: 'COP', maximumFractionDigits: 0 });
const PORCENTAJE = new Intl.NumberFormat('es-CO', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
// Las fechas del contrato son fechas de Colombia (AAAA-MM-DD) sin hora: se formatean en UTC para no correr el día.
// Opciones explícitas (no dateStyle): el resultado no depende de la versión de ICU del navegador.
const FECHA = new Intl.DateTimeFormat('es-CO', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' });

export const formatearPesos = (valor: number): string => PESOS.format(valor);
export const formatearTasa = (tasa: number): string => `${PORCENTAJE.format(tasa)} % E.A.`;
export const formatearFecha = (fecha: string): string => FECHA.format(new Date(`${fecha}T00:00:00Z`));
export const nombreTipoCuenta = (tipo: TipoCuenta): string => (tipo === 'AHORROS' ? 'Ahorros' : 'Corriente');
/** "••••4821" → "4821", para leerlo como "terminada en 4821" en lectores de pantalla. */
export const ultimosDigitos = (numeroEnmascarado: string): string => numeroEnmascarado.replace(/\D/g, '');

@Pipe({ name: 'pesos' })
export class PesosPipe implements PipeTransform {
  transform(valor: number): string {
    return formatearPesos(valor);
  }
}

@Pipe({ name: 'tasa' })
export class TasaPipe implements PipeTransform {
  transform(valor: number): string {
    return formatearTasa(valor);
  }
}

@Pipe({ name: 'fechaCo' })
export class FechaPipe implements PipeTransform {
  transform(valor: string): string {
    return formatearFecha(valor);
  }
}
