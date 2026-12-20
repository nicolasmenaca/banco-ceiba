package co.bancoceiba.cdt_api.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Parámetros vigentes publicados por la Tesorería. */
public record OfertaVigente(long montoMinimo, Instant publicadaEn, List<PlazoOfrecido> plazos) {

    public OfertaVigente {
        Objects.requireNonNull(publicadaEn, "publicadaEn");
        plazos = List.copyOf(Objects.requireNonNull(plazos, "plazos"));
        if (montoMinimo <= 0) {
            throw new IllegalArgumentException("El monto mínimo debe ser positivo");
        }
        if (plazos.isEmpty()) {
            throw new IllegalArgumentException("La oferta necesita al menos un plazo");
        }
    }

    public Optional<PlazoOfrecido> plazo(int dias) {
        return plazos.stream().filter(p -> p.dias() == dias).findFirst();
    }
}
