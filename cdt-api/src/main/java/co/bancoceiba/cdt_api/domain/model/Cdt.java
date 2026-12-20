package co.bancoceiba.cdt_api.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record Cdt(
        UUID id,
        String clienteId,
        UUID cuentaId,
        long monto,
        int plazoDias,
        BigDecimal tasaEA,
        Liquidacion liquidacion,
        EstadoCdt estado,
        Instant registradoEn) {

    public Cdt {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(clienteId, "clienteId");
        Objects.requireNonNull(cuentaId, "cuentaId");
        Objects.requireNonNull(tasaEA, "tasaEA");
        Objects.requireNonNull(liquidacion, "liquidacion");
        Objects.requireNonNull(estado, "estado");
        Objects.requireNonNull(registradoEn, "registradoEn");
    }

    /** Un CDT recién abierto: la tasa aceptada queda fija todo el plazo. */
    public static Cdt abrir(String clienteId, UUID cuentaId, long monto, int plazoDias,
                            BigDecimal tasaEA, Liquidacion liquidacion, Instant ahora) {
        return new Cdt(UUID.randomUUID(), clienteId, cuentaId, monto, plazoDias, tasaEA,
                liquidacion, EstadoCdt.ACTIVO, ahora);
    }
}
