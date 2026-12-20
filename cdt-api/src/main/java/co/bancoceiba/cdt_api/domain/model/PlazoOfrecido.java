package co.bancoceiba.cdt_api.domain.model;

import java.math.BigDecimal;
import java.util.Objects;

/** Un plazo de la oferta vigente de la Tesorería con su tasa E.A. (porcentaje, dos decimales). */
public record PlazoOfrecido(int dias, BigDecimal tasaEA) {

    public PlazoOfrecido {
        Objects.requireNonNull(tasaEA, "tasaEA");
        if (dias <= 0) {
            throw new IllegalArgumentException("El plazo debe ser positivo");
        }
        if (tasaEA.signum() <= 0) {
            throw new IllegalArgumentException("La tasa debe ser positiva");
        }
        // El contrato dice "porcentaje con dos decimales": 9.1 de la configuración se publica como 9.10.
        // UNNECESSARY falla si la Tesorería configura más de dos decimales, en vez de redondear a escondidas.
        tasaEA = tasaEA.setScale(2, java.math.RoundingMode.UNNECESSARY);
    }
}
