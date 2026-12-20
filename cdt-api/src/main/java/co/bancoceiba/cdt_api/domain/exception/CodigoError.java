package co.bancoceiba.cdt_api.domain.exception;

/**
 * Códigos de error de negocio del contrato 4.2. El dominio no conoce HTTP:
 * el adaptador web traduce cada código a su status.
 */
public enum CodigoError {
    CLIENTE_NO_ENCONTRADO("El cliente no existe."),
    CUENTA_NO_ENCONTRADA("La cuenta no existe."),
    TASA_ACTUALIZADA("La tasa del plazo cambió. Revisa la nueva tasa antes de confirmar."),
    CUENTA_NO_HABILITADA("La cuenta no puede fondear un CDT."),
    PLAZO_NO_OFRECIDO("El plazo no está en la oferta vigente."),
    MONTO_INFERIOR_AL_MINIMO("El monto es menor que el mínimo de apertura."),
    SALDO_INSUFICIENTE("El monto supera el saldo disponible de la cuenta.");

    private final String mensaje;

    CodigoError(String mensaje) {
        this.mensaje = mensaje;
    }

    public String mensaje() {
        return mensaje;
    }
}
