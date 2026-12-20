/** Mensajes para los códigos del servidor (por campo y generales). */
const MENSAJES: Record<string, string> = {
  REQUERIDO: 'Este campo es obligatorio.',
  DEBE_SER_POSITIVO: 'El valor debe ser mayor que cero.',
  MAXIMO_DOS_DECIMALES: 'La tasa admite máximo dos decimales.',
  TIPO_INVALIDO: 'El valor no tiene el formato esperado.',
  NO_PERMITIDO: 'Este dato no se puede enviar.',
  CUENTA_NO_ENCONTRADA: 'No encontramos esta cuenta entre tus productos.',
  CUENTA_NO_HABILITADA: 'Esta cuenta no puede fondear un CDT.',
  PLAZO_NO_OFRECIDO: 'Este plazo ya no está en la oferta vigente.',
  MONTO_INFERIOR_AL_MINIMO: 'El monto es menor que el mínimo de apertura.',
  SALDO_INSUFICIENTE: 'El monto supera el saldo disponible de la cuenta.',
  CLIENTE_NO_ENCONTRADO: 'No pudimos identificar tu sesión. Vuelve a ingresar.',
};

export function mensajeDeCodigo(codigo: string): string {
  return MENSAJES[codigo] ?? 'No pudimos completar la operación.';
}

/** Campo del formulario al que corresponde un código de negocio cuando el servidor no lo indica. */
export function campoDeCodigo(codigo: string): 'cuentaId' | 'monto' | 'plazoDias' | null {
  switch (codigo) {
    case 'CUENTA_NO_ENCONTRADA':
    case 'CUENTA_NO_HABILITADA':
      return 'cuentaId';
    case 'MONTO_INFERIOR_AL_MINIMO':
    case 'SALDO_INSUFICIENTE':
      return 'monto';
    case 'PLAZO_NO_OFRECIDO':
      return 'plazoDias';
    default:
      return null;
  }
}
