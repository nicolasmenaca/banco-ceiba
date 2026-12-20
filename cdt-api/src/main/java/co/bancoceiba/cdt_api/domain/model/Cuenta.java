package co.bancoceiba.cdt_api.domain.model;

import co.bancoceiba.cdt_api.domain.exception.CodigoError;
import co.bancoceiba.cdt_api.domain.exception.ErrorDeNegocio;

import java.util.Objects;
import java.util.UUID;

/**
 * Cuenta del cliente. El número completo NUNCA sale del servidor: hacia afuera solo viaja
 * {@link #numeroEnmascarado()}. toString() también lo enmascara para que no llegue a los registros.
 */
public record Cuenta(
        UUID id,
        String clienteId,
        String numero,
        TipoCuenta tipo,
        EstadoCuenta estado,
        long saldoDisponible) {

    private static final String MASCARA = "••••";

    public Cuenta {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(clienteId, "clienteId");
        Objects.requireNonNull(numero, "numero");
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(estado, "estado");
        if (saldoDisponible < 0) {
            throw new IllegalArgumentException("El saldo disponible no puede ser negativo");
        }
    }

    /** Regla del glosario: solo una cuenta ACTIVA puede fondear un CDT. */
    public boolean puedeFondearCdt() {
        return estado == EstadoCuenta.ACTIVA;
    }

    public String numeroEnmascarado() {
        String digitos = numero.replaceAll("\\D", "");
        return MASCARA + digitos.substring(Math.max(0, digitos.length() - 4));
    }

    /** Valida que la cuenta pueda fondear el monto. El débito real lo hace la persistencia de forma atómica. */
    public void validarFondeo(long monto) {
        if (!puedeFondearCdt()) {
            throw new ErrorDeNegocio(CodigoError.CUENTA_NO_HABILITADA, "cuentaId");
        }
        if (monto > saldoDisponible) {
            throw new ErrorDeNegocio(CodigoError.SALDO_INSUFICIENTE, "monto");
        }
    }

    @Override
    public String toString() {
        return "Cuenta[id=" + id + ", numero=" + numeroEnmascarado() + ", tipo=" + tipo + ", estado=" + estado + "]";
    }
}
