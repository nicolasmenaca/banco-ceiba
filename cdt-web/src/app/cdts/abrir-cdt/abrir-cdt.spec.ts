import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CDT_ABIERTO, CUENTAS, OFERTA } from '../../testing/datos';
import { violacionesDeAccesibilidad } from '../../testing/accesibilidad';
import { CdtAbierto } from '../data/modelos';
import { AbrirCdt } from './abrir-cdt';

describe('AbrirCdt', () => {
  let fixture: ComponentFixture<AbrirCdt>;
  let el: HTMLElement;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [AbrirCdt],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(AbrirCdt);
    fixture.componentRef.setInput('cuentas', CUENTAS);
    fixture.componentRef.setInput('oferta', OFERTA);
    el = fixture.nativeElement;
    http = TestBed.inject(HttpTestingController);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  async function llenar(cuentaId: string, monto: string, plazo: number | null): Promise<void> {
    const select = el.querySelector<HTMLSelectElement>('#cuentaId')!;
    select.value = cuentaId;
    select.dispatchEvent(new Event('change'));
    const input = el.querySelector<HTMLInputElement>('#monto')!;
    input.value = monto;
    input.dispatchEvent(new Event('input'));
    if (plazo != null) el.querySelector<HTMLInputElement>(`#plazo-${plazo}`)!.click();
    await fixture.whenStable();
  }

  async function pulsar(texto: string): Promise<void> {
    const boton = [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(texto));
    if (!boton) throw new Error(`No hay botón "${texto}"`);
    boton.click();
    await fixture.whenStable();
  }

  const texto = (selector: string) => el.querySelector(selector)?.textContent ?? '';

  it('muestra tasa, vencimiento, intereses, retención y neto antes de enviar, sin llamar a la API', async () => {
    await llenar('cta-ahorros', '10000000', 90);
    await pulsar('Revisar condiciones');

    const resumen = texto('.resumen');
    expect(resumen).toContain('9,10 % E.A.');
    expect(resumen).toContain('92 días reales');
    expect(resumen).toContain('221.954');
    expect(resumen).toContain('15.537');
    expect(resumen).toContain('10.206.417');
    http.expectNone('/api/v1/cdts');
  });

  it('envía solo tras la confirmación explícita, con la tasa que el cliente vio', async () => {
    const abiertos: CdtAbierto[] = [];
    fixture.componentInstance.abierto.subscribe((c) => abiertos.push(c));
    await llenar('cta-ahorros', '10000000', 90);
    await pulsar('Revisar condiciones');
    await pulsar('Confirmar y abrir CDT');

    const req = http.expectOne({ method: 'POST', url: '/api/v1/cdts' });
    expect(req.request.body).toEqual({ cuentaId: 'cta-ahorros', monto: 10_000_000, plazoDias: 90, tasaEA: 9.1 });
    req.flush(CDT_ABIERTO, { status: 201, statusText: 'Created' });
    await fixture.whenStable();

    expect(abiertos).toEqual([CDT_ABIERTO]);
    expect(el.querySelector('#monto')).not.toBeNull(); // vuelve al formulario limpio
  });

  it('exige todos los campos', async () => {
    await pulsar('Revisar condiciones');
    expect(texto('#cuentaId-error')).toContain('Elige la cuenta');
    expect(texto('#monto-error')).toContain('Escribe el monto');
    expect(texto('#plazoDias-error')).toContain('Elige un plazo');
    expect(el.querySelector('.resumen')).toBeNull();
  });

  it('rechaza un monto menor al mínimo, igual que el servidor', async () => {
    await llenar('cta-ahorros', '999999', 90);
    await pulsar('Revisar condiciones');
    expect(texto('#monto-error')).toContain('mínimo de apertura');
    expect(el.querySelector('#monto')!.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('.resumen')).toBeNull();
  });

  it('rechaza un monto mayor al saldo de la cuenta elegida', async () => {
    await llenar('cta-corriente', '5000000', 90);
    await pulsar('Revisar condiciones');
    expect(texto('#monto-error')).toContain('supera el saldo disponible');
  });

  it('rechaza montos con puntos o decimales en vez de truncarlos', async () => {
    await llenar('cta-ahorros', '10.000.000', 90);
    await pulsar('Revisar condiciones');
    expect(texto('#monto-error')).toContain('solo números');
  });

  it('muestra junto al campo el error que devuelve el servidor', async () => {
    await llenar('cta-ahorros', '10000000', 90);
    await pulsar('Revisar condiciones');
    await pulsar('Confirmar y abrir CDT');

    http.expectOne('/api/v1/cdts').flush(
      { codigo: 'SALDO_INSUFICIENTE', mensaje: 'El monto supera el saldo disponible de la cuenta.',
        campos: [{ campo: 'monto', codigo: 'SALDO_INSUFICIENTE' }] },
      { status: 422, statusText: 'Unprocessable Entity' });
    await fixture.whenStable();

    expect(texto('#monto-error')).toContain('supera el saldo disponible');
    expect(el.querySelector('#monto')!.getAttribute('aria-invalid')).toBe('true');
    expect(texto('[role="alert"]')).toContain('Revisa los campos marcados');
  });

  it('si la tasa bajó, muestra la nueva liquidación y pide confirmar otra vez', async () => {
    let recargas = 0;
    fixture.componentInstance.datosDesactualizados.subscribe(() => recargas++);
    await llenar('cta-ahorros', '10000000', 90);
    await pulsar('Revisar condiciones');
    await pulsar('Confirmar y abrir CDT');

    http.expectOne('/api/v1/cdts').flush(
      { codigo: 'TASA_ACTUALIZADA', mensaje: 'La tasa cambió.', campos: [{ campo: 'tasaEA', codigo: 'TASA_ACTUALIZADA' }],
        tasaVigente: 9.0 },
      { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();

    expect(texto('.alerta--aviso')).toContain('9,00 % E.A.');
    expect(texto('.resumen')).toContain('9,00 % E.A.');
    expect(recargas).toBe(1);
    http.expectNone('/api/v1/cdts'); // no reintenta solo

    await pulsar('Confirmar y abrir CDT');
    const req = http.expectOne('/api/v1/cdts');
    expect(req.request.body.tasaEA).toBe(9.0);
    req.flush(CDT_ABIERTO, { status: 201, statusText: 'Created' });
  });

  it('impide el doble envío mientras espera la respuesta', async () => {
    await llenar('cta-ahorros', '10000000', 90);
    await pulsar('Revisar condiciones');
    await pulsar('Confirmar y abrir CDT');
    await pulsar('Abriendo CDT');
    expect(http.match('/api/v1/cdts').length).toBe(1);
  });

  it('no tiene violaciones de accesibilidad en el formulario ni en la confirmación', async () => {
    expect(await violacionesDeAccesibilidad(el)).toEqual([]);
    await pulsar('Revisar condiciones'); // con errores visibles
    expect(await violacionesDeAccesibilidad(el)).toEqual([]);
    await llenar('cta-ahorros', '10000000', 90);
    await pulsar('Revisar condiciones');
    expect(await violacionesDeAccesibilidad(el)).toEqual([]);
  });
});
