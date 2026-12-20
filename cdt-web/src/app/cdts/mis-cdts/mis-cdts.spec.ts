import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { violacionesDeAccesibilidad } from '../../testing/accesibilidad';
import { RESUMEN } from '../../testing/datos';
import { MisCdts } from './mis-cdts';

describe('MisCdts', () => {
  let fixture: ComponentFixture<MisCdts>;
  let el: HTMLElement;
  let http: HttpTestingController;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [MisCdts],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(MisCdts);
    el = fixture.nativeElement;
    http = TestBed.inject(HttpTestingController);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  it('muestra el estado de carga y luego los CDT y las cuentas con saldo', async () => {
    expect(el.textContent).toContain('Cargando tus CDT');

    http.expectOne('/api/v1/cdts').flush(RESUMEN);
    await fixture.whenStable();

    const cdts = el.querySelector('[aria-labelledby="titulo-cdts"] tbody')!.textContent!;
    expect(cdts).toContain('••••4821');
    expect(cdts).toContain('8.000.000');
    expect(cdts).toContain('9,85 % E.A.');
    expect(cdts).toContain('15 de marzo de 2027');
    expect(cdts).toContain('8.356.812');
    const cuentas = el.querySelector('[aria-labelledby="titulo-cuentas"] tbody')!.textContent!;
    expect(cuentas).toContain('18.500.000');
    expect(cuentas).toContain('3.200.000');
    expect(el.querySelector('app-abrir-cdt')).not.toBeNull();
  });

  it('muestra el error y permite reintentar', async () => {
    http.expectOne('/api/v1/cdts').flush(null, { status: 503, statusText: 'Service Unavailable' });
    await fixture.whenStable();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('No pudimos cargar tus CDT');

    [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Reintentar'))!.click();
    await fixture.whenStable();
    http.expectOne('/api/v1/cdts').flush(RESUMEN);
    await fixture.whenStable();
    expect(el.querySelector('[role="alert"]')).toBeNull();
  });

  it('indica cuando el cliente no tiene CDT', async () => {
    http.expectOne('/api/v1/cdts').flush({ ...RESUMEN, cdts: [] });
    await fixture.whenStable();
    expect(el.textContent).toContain('Aún no tienes CDT');
  });

  it('no tiene violaciones de accesibilidad', async () => {
    http.expectOne('/api/v1/cdts').flush(RESUMEN);
    await fixture.whenStable();
    expect(await violacionesDeAccesibilidad(el)).toEqual([]);
  });
});
