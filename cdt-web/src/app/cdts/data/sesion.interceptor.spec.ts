import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CLIENTE_SIMULADO, sesionSimuladaInterceptor } from './sesion.interceptor';

describe('sesionSimuladaInterceptor', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([sesionSimuladaInterceptor])),
        provideHttpClientTesting(),
      ],
    });
  });

  it('agrega X-Cliente-Id a las llamadas de la API', () => {
    TestBed.inject(HttpClient).get('/api/v1/cdts').subscribe();
    const req = TestBed.inject(HttpTestingController).expectOne('/api/v1/cdts');
    expect(req.request.headers.get('X-Cliente-Id')).toBe(CLIENTE_SIMULADO);
  });

  it('no la envía a otros orígenes', () => {
    TestBed.inject(HttpClient).get('https://otro.example/recurso').subscribe();
    const req = TestBed.inject(HttpTestingController).expectOne('https://otro.example/recurso');
    expect(req.request.headers.has('X-Cliente-Id')).toBe(false);
  });
});
