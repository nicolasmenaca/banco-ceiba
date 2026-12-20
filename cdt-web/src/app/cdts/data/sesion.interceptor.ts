import { HttpInterceptorFn } from '@angular/common/http';

/**
 * Sesión simulada (sección 4.2): en producción la puerta de enlace autentica y propaga X-Cliente-Id.
 * El identificador vive solo en memoria: nada del cliente se guarda en el almacenamiento del navegador.
 */
export const CLIENTE_SIMULADO = 'c-48d2a1';

export const sesionSimuladaInterceptor: HttpInterceptorFn = (req, next) =>
  req.url.startsWith('/api/')
    ? next(req.clone({ setHeaders: { 'X-Cliente-Id': CLIENTE_SIMULADO } }))
    : next(req);
