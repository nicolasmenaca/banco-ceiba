import { Component, inject, signal } from '@angular/core';
import { AbrirCdt } from '../abrir-cdt/abrir-cdt';
import { CdtApi, leerErrorApi } from '../data/cdt-api';
import { CdtAbierto, ResumenCdts } from '../data/modelos';
import {
  FechaPipe, PesosPipe, TasaPipe, formatearFecha, formatearPesos, nombreTipoCuenta, ultimosDigitos,
} from '../ui/formato';
import { mensajeDeCodigo } from '../ui/mensajes';

@Component({
  selector: 'app-mis-cdts',
  imports: [AbrirCdt, PesosPipe, TasaPipe, FechaPipe],
  templateUrl: './mis-cdts.html',
  styleUrl: './mis-cdts.scss',
})
export class MisCdts {
  private readonly api = inject(CdtApi);

  protected readonly datos = signal<ResumenCdts | null>(null);
  protected readonly cargando = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly exito = signal<string | null>(null);
  protected readonly nombreTipo = nombreTipoCuenta;
  protected readonly ultimos = ultimosDigitos;

  constructor() {
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.error.set(null);
    this.api.consultar().subscribe({
      next: (datos) => {
        this.datos.set(datos);
        this.cargando.set(false);
      },
      error: (err) => {
        const e = leerErrorApi(err);
        this.error.set(e ? mensajeDeCodigo(e.codigo) : 'No pudimos cargar tus CDT. Revisa tu conexión e inténtalo de nuevo.');
        this.cargando.set(false);
      },
    });
  }

  protected alAbrir(cdt: CdtAbierto): void {
    this.exito.set(
      `Abrimos tu CDT por ${formatearPesos(cdt.monto)} a ${cdt.plazoDias} días. ` +
        `Recibirás ${formatearPesos(cdt.netoAlVencimiento)} el ${formatearFecha(cdt.vencimiento)}.`);
    this.cargar();
  }
}
