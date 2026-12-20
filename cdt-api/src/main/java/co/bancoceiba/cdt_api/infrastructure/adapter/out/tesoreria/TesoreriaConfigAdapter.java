package co.bancoceiba.cdt_api.infrastructure.adapter.out.tesoreria;

import co.bancoceiba.cdt_api.application.port.out.ParametrosTesoreriaPort;
import co.bancoceiba.cdt_api.domain.model.OfertaVigente;
import co.bancoceiba.cdt_api.domain.model.PlazoOfrecido;
import co.bancoceiba.cdt_api.infrastructure.config.TesoreriaProperties;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Instant;

/**
 * Oferta tomada de la configuración. Se construye UNA vez al arrancar (inmutable): el GET no paga
 * ningún costo por leerla. Reemplazable por un adaptador a una tabla o servicio de la Tesorería.
 */
public class TesoreriaConfigAdapter implements ParametrosTesoreriaPort {

    private final Mono<OfertaVigente> oferta;

    public TesoreriaConfigAdapter(TesoreriaProperties props, Clock reloj) {
        Instant publicadaEn = props.publicadaEn() != null ? props.publicadaEn().toInstant() : reloj.instant();
        var plazos = props.plazos().stream()
                .map(p -> new PlazoOfrecido(p.dias(), p.tasaEa()))
                .toList();
        this.oferta = Mono.just(new OfertaVigente(props.montoMinimo(), publicadaEn, plazos));
    }

    @Override
    public Mono<OfertaVigente> ofertaVigente() {
        return oferta;
    }
}
