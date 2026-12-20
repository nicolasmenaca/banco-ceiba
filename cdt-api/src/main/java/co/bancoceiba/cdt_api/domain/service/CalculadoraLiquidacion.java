package co.bancoceiba.cdt_api.domain.service;

import co.bancoceiba.cdt_api.domain.model.Liquidacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Liquidación de un CDT según el glosario 4.3.
 *
 * <p>Los intereses se calculan en double con el MISMO orden de operaciones que usa el cliente web
 * ({@code Math.round(monto * (Math.pow(1 + tasa / 100, dias / 365) - 1))}) para que lo que el
 * cliente ve antes de confirmar coincida peso a peso con lo que liquida el servidor. StrictMath
 * garantiza el mismo resultado en cualquier JVM.
 */
public final class CalculadoraLiquidacion {

    private static final double DIAS_ANIO = 365.0;
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private final CalendarioHabil calendario;
    private final BigDecimal porcentajeRetencion;

    public CalculadoraLiquidacion(CalendarioHabil calendario, BigDecimal porcentajeRetencion) {
        this.calendario = Objects.requireNonNull(calendario, "calendario");
        this.porcentajeRetencion = Objects.requireNonNull(porcentajeRetencion, "porcentajeRetencion");
        if (porcentajeRetencion.signum() < 0 || porcentajeRetencion.compareTo(CIEN) > 0) {
            throw new IllegalArgumentException("El porcentaje de retención debe estar entre 0 y 100");
        }
    }

    /** Fecha nominal (apertura + plazo) ajustada al siguiente día hábil. */
    public LocalDate vencimiento(LocalDate apertura, int plazoDias) {
        return calendario.ajustarAHabil(apertura.plusDays(plazoDias));
    }

    public int diasReales(LocalDate apertura, int plazoDias) {
        return Math.toIntExact(ChronoUnit.DAYS.between(apertura, vencimiento(apertura, plazoDias)));
    }

    public Liquidacion liquidar(long monto, int plazoDias, BigDecimal tasaEA, LocalDate apertura) {
        if (monto <= 0) {
            throw new IllegalArgumentException("El monto debe ser positivo");
        }
        if (plazoDias <= 0) {
            throw new IllegalArgumentException("El plazo debe ser positivo");
        }
        Objects.requireNonNull(tasaEA, "tasaEA");
        Objects.requireNonNull(apertura, "apertura");

        LocalDate vencimiento = vencimiento(apertura, plazoDias);
        int diasReales = Math.toIntExact(ChronoUnit.DAYS.between(apertura, vencimiento));

        long intereses = calcularIntereses(monto, tasaEA, diasReales);
        long retencion = calcularRetencion(intereses);
        long neto = Math.addExact(monto, intereses - retencion);

        return new Liquidacion(apertura, vencimiento, diasReales, intereses, retencion, neto);
    }

    /** monto × ((1 + tasa/100)^(d/365) − 1), redondeado al peso (mitades hacia arriba). */
    long calcularIntereses(long monto, BigDecimal tasaEA, int diasReales) {
        double factor = StrictMath.pow(1 + tasaEA.doubleValue() / 100, diasReales / DIAS_ANIO) - 1;
        return Math.round(monto * factor);
    }

    /** Se publica en la oferta para que el cliente previsualice la misma liquidación, peso a peso. */
    public BigDecimal porcentajeRetencion() {
        return porcentajeRetencion;
    }

    /** Retención sobre los intereses YA redondeados, en aritmética decimal exacta. */
    long calcularRetencion(long intereses) {
        return BigDecimal.valueOf(intereses)
                .multiply(porcentajeRetencion)
                .divide(CIEN, 0, RoundingMode.HALF_UP)
                .longValueExact();
    }
}
