package co.bancoceiba.cdt_api.domain.model;

import java.time.LocalDate;

/** Resultado de liquidar un CDT: fechas de Colombia y montos en pesos enteros. */
public record Liquidacion(
        LocalDate apertura,
        LocalDate vencimiento,
        int diasReales,
        long intereses,
        long retencion,
        long netoAlVencimiento) {
}
