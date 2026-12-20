package co.bancoceiba.cdt_api.infrastructure.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Parámetros de la Tesorería (prefijo "tesoreria"). Validados al arrancar: si la configuración es
 * inválida, la aplicación NO levanta, en vez de liquidar con datos equivocados.
 */
@Validated
@ConfigurationProperties("tesoreria")
public record TesoreriaProperties(
        @NotNull ZoneId zonaHoraria,
        /* Opcional: si no viene, se usa el instante en que arrancó el servicio. */
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime publicadaEn,
        @Positive long montoMinimo,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal porcentajeRetencion,
        @NotEmpty @Valid List<Plazo> plazos,
        /* Fechas ISO (AAAA-MM-DD): Spring las convierte con LocalDate.parse como formato por defecto. */
        @NotEmpty List<@NotNull LocalDate> festivos) {

    public record Plazo(@Positive int dias, @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal tasaEa) {
    }
}
