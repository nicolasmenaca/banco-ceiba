import {
  Component, DestroyRef, ElementRef, Injector, OnInit, afterNextRender, effect, inject, input, output, signal, untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { CdtApi, leerErrorApi } from '../data/cdt-api';
import { CdtAbierto, Cuenta, Oferta } from '../data/modelos';
import { liquidar } from '../dominio/liquidacion';
import { FechaPipe, PesosPipe, TasaPipe, formatearPesos, formatearTasa, nombreTipoCuenta } from '../ui/formato';
import { campoDeCodigo, mensajeDeCodigo } from '../ui/mensajes';

type Campo = 'cuentaId' | 'monto' | 'plazoDias';
type Paso = 'editar' | 'confirmar' | 'enviando';

interface Resumen {
  cuenta: Cuenta;
  monto: number;
  plazoDias: number;
  diasReales: number;
  fechaVencimiento: string;
  tasaEA: number;
  intereses: number;
  retencion: number;
  neto: number;
}

const SOLO_DIGITOS = /^\d+$/;

@Component({
  selector: 'app-abrir-cdt',
  imports: [ReactiveFormsModule, PesosPipe, TasaPipe, FechaPipe],
  templateUrl: './abrir-cdt.html',
  styleUrl: './abrir-cdt.scss',
})
export class AbrirCdt implements OnInit {
  readonly cuentas = input.required<Cuenta[]>();
  readonly oferta = input.required<Oferta>();
  readonly abierto = output<CdtAbierto>();
  /** Pide al contenedor recargar cuentas y oferta (cambió la tasa o no sabemos si la apertura se aplicó). */
  readonly datosDesactualizados = output<void>();

  private readonly api = inject(CdtApi);
  private readonly injector = inject(Injector);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly form = new FormGroup({
    cuentaId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    monto: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    plazoDias: new FormControl<number | null>(null, { validators: [Validators.required] }),
  });

  protected readonly paso = signal<Paso>('editar');
  protected readonly intentoRevisar = signal(false);
  protected readonly resumen = signal<Resumen | null>(null);
  protected readonly errorGeneral = signal<string | null>(null);
  protected readonly avisoTasa = signal<string | null>(null);
  /**
   * Errores que devolvió el servidor, por campo. Van aparte de los validadores: Angular vuelve a validar
   * los controles al re-renderizar el formulario y borraría un setErrors manual. Se limpian al editar el campo.
   */
  protected readonly erroresServidor = signal<Partial<Record<Campo, string>>>({});
  protected readonly nombreTipo = nombreTipoCuenta;

  constructor() {
    // Si el contenedor recarga cuentas u oferta, las reglas se vuelven a evaluar con los datos nuevos.
    effect(() => {
      this.cuentas();
      this.oferta();
      untracked(() => this.revalidar());
    });
  }

  ngOnInit(): void {
    const { cuentaId, monto, plazoDias } = this.form.controls;
    cuentaId.addValidators((c) => this.validarCuenta(c));
    monto.addValidators((c) => this.validarMonto(c));
    plazoDias.addValidators((c) => this.validarPlazo(c));
    cuentaId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => monto.updateValueAndValidity({ emitEvent: false }));
    for (const campo of ['cuentaId', 'monto', 'plazoDias'] as const) {
      const control: AbstractControl = this.form.controls[campo];
      control.valueChanges
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe(() => this.erroresServidor.update(({ [campo]: _, ...resto }) => resto));
    }
    this.revalidar();
  }

  // ---- Reglas: las mismas que valida el servidor ------------------------------------------------

  private validarCuenta(c: AbstractControl): ValidationErrors | null {
    return !c.value || this.cuentas().some((x) => x.id === c.value) ? null : { cuentaNoHabilitada: true };
  }

  private validarMonto(c: AbstractControl): ValidationErrors | null {
    const texto = String(c.value ?? '').trim();
    if (!texto) return null; // lo cubre "required"
    if (!SOLO_DIGITOS.test(texto) || !Number.isSafeInteger(Number(texto))) return { entero: true };
    const monto = Number(texto);
    if (monto <= 0) return { positivo: true };
    if (monto < this.oferta().montoMinimo) return { minimo: true };
    const cuenta = this.cuentaSeleccionada();
    if (cuenta && monto > cuenta.saldoDisponible) return { saldo: true };
    return null;
  }

  private validarPlazo(c: AbstractControl): ValidationErrors | null {
    return c.value == null || this.oferta().plazos.some((p) => p.dias === c.value) ? null : { plazoNoOfrecido: true };
  }

  private revalidar(): void {
    for (const control of Object.values(this.form.controls)) {
      control.updateValueAndValidity({ emitEvent: false });
    }
  }

  protected cuentaSeleccionada(): Cuenta | undefined {
    return this.cuentas().find((c) => c.id === this.form.controls.cuentaId.value);
  }

  protected mensajeError(campo: Campo): string | null {
    const delServidor = this.erroresServidor()[campo];
    if (delServidor) return mensajeDeCodigo(delServidor);
    const control = this.form.controls[campo];
    if (!control.errors || !(control.touched || this.intentoRevisar())) return null;
    const e = control.errors;
    if (e['required']) {
      return { cuentaId: 'Elige la cuenta de origen.', monto: 'Escribe el monto a invertir.', plazoDias: 'Elige un plazo.' }[campo];
    }
    if (e['entero']) return 'Escribe el monto en pesos, solo números, sin puntos ni decimales.';
    if (e['positivo']) return 'El monto debe ser mayor que cero.';
    if (e['minimo']) return `El monto mínimo de apertura es ${formatearPesos(this.oferta().montoMinimo)}.`;
    if (e['saldo']) {
      return `El monto supera el saldo disponible de la cuenta (${formatearPesos(this.cuentaSeleccionada()?.saldoDisponible ?? 0)}).`;
    }
    if (e['cuentaNoHabilitada']) return mensajeDeCodigo('CUENTA_NO_HABILITADA');
    if (e['plazoNoOfrecido']) return mensajeDeCodigo('PLAZO_NO_OFRECIDO');
    return 'Revisa este campo.';
  }

  protected invalido(campo: Campo): boolean {
    return this.mensajeError(campo) !== null;
  }

  // ---- Flujo: editar → confirmar → enviar -------------------------------------------------------

  protected revisar(): void {
    this.intentoRevisar.set(true);
    this.errorGeneral.set(null);
    this.avisoTasa.set(null);
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      this.enfocar('[aria-invalid="true"]');
      return;
    }
    this.resumen.set(this.calcularResumen());
    this.paso.set('confirmar');
    this.enfocar('#titulo-resumen');
  }

  protected modificar(): void {
    this.paso.set('editar');
    this.avisoTasa.set(null);
    this.errorGeneral.set(null);
    this.enfocar('#monto');
  }

  protected confirmar(): void {
    const r = this.resumen();
    if (!r || this.paso() !== 'confirmar') return; // sin confirmación explícita no hay envío
    this.paso.set('enviando');
    this.errorGeneral.set(null);
    this.api
      .abrir({ cuentaId: r.cuenta.id, monto: r.monto, plazoDias: r.plazoDias, tasaEA: r.tasaEA })
      .subscribe({
        next: (cdt) => {
          this.form.reset();
          this.intentoRevisar.set(false);
          this.resumen.set(null);
          this.avisoTasa.set(null);
          this.paso.set('editar');
          this.abierto.emit(cdt);
        },
        error: (err) => this.manejarError(err),
      });
  }

  private calcularResumen(tasaForzada?: number): Resumen {
    const valores = this.form.getRawValue();
    const plazo = this.oferta().plazos.find((p) => p.dias === valores.plazoDias)!;
    const cuenta = this.cuentaSeleccionada()!;
    const monto = Number(valores.monto);
    const tasaEA = tasaForzada ?? plazo.tasaEA;
    const l = liquidar(monto, tasaEA, plazo.diasReales, this.oferta().porcentajeRetencion);
    return {
      cuenta, monto, plazoDias: plazo.dias, diasReales: plazo.diasReales, fechaVencimiento: plazo.fechaVencimiento,
      tasaEA, intereses: l.intereses, retencion: l.retencion, neto: l.neto,
    };
  }

  private manejarError(err: unknown): void {
    const error = leerErrorApi(err);

    if (error?.codigo === 'TASA_ACTUALIZADA' && error.tasaVigente != null) {
      // La tasa bajó: recalculamos con la vigente y pedimos una NUEVA confirmación.
      this.resumen.set(this.calcularResumen(error.tasaVigente));
      this.avisoTasa.set(
        `La tasa de este plazo cambió a ${formatearTasa(error.tasaVigente)}. Revisa los nuevos valores y confirma de nuevo.`);
      this.paso.set('confirmar');
      this.datosDesactualizados.emit();
      this.enfocar('#titulo-resumen');
      return;
    }

    const porCampo = new Map<Campo, string>();
    for (const c of error?.campos ?? []) {
      if (c.campo === 'cuentaId' || c.campo === 'monto' || c.campo === 'plazoDias') porCampo.set(c.campo, c.codigo);
    }
    const campoInferido = error ? campoDeCodigo(error.codigo) : null;
    if (porCampo.size === 0 && campoInferido) porCampo.set(campoInferido, error!.codigo);

    if (porCampo.size > 0) {
      this.erroresServidor.set(Object.fromEntries(porCampo));
      this.paso.set('editar');
      this.errorGeneral.set('No pudimos abrir el CDT. Revisa los campos marcados.');
      this.enfocar('[aria-invalid="true"]');
      return;
    }

    // Error sin campo o fallo de red: puede que la apertura sí se haya aplicado. Recargamos antes de reintentar.
    this.paso.set('confirmar');
    this.errorGeneral.set(error
      ? mensajeDeCodigo(error.codigo)
      : 'No pudimos confirmar la apertura. Revisa tu lista de CDT antes de intentarlo de nuevo.');
    this.datosDesactualizados.emit();
  }

  private enfocar(selector: string): void {
    afterNextRender(() => this.host.nativeElement.querySelector<HTMLElement>(selector)?.focus(), {
      injector: this.injector,
    });
  }
}
