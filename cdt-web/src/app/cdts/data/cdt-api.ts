import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CdtAbierto, ErrorApi, ResumenCdts, SolicitudApertura } from './modelos';

const URL = '/api/v1/cdts';

@Injectable({ providedIn: 'root' })
export class CdtApi {
  private readonly http = inject(HttpClient);

  consultar(): Observable<ResumenCdts> {
    return this.http.get<ResumenCdts>(URL);
  }

  abrir(solicitud: SolicitudApertura): Observable<CdtAbierto> {
    return this.http.post<CdtAbierto>(URL, solicitud);
  }
}

/** Devuelve el cuerpo de error del contrato, o null si es un fallo de red o una respuesta inesperada. */
export function leerErrorApi(error: unknown): ErrorApi | null {
  if (error instanceof HttpErrorResponse && error.error && typeof error.error.codigo === 'string') {
    return error.error as ErrorApi;
  }
  return null;
}
