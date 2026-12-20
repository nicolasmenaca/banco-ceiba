package co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Solo validación de FORMA (400 VALIDACION). Las reglas de negocio (mínimo, saldo, plazo ofrecido)
 * viven en el caso de uso y responden 422. Tipos envoltorio para distinguir "falta" de "cero".
 */
public record AperturaRequest(
        @NotNull UUID cuentaId,
        @NotNull @Positive Long monto,
        @NotNull @Positive Integer plazoDias,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 3, fraction = 2) BigDecimal tasaEA) {
}
