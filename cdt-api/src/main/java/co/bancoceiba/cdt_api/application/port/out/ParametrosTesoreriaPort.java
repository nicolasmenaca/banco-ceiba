package co.bancoceiba.cdt_api.application.port.out;

import co.bancoceiba.cdt_api.domain.model.OfertaVigente;
import reactor.core.publisher.Mono;

/**
 * Fuente de la oferta vigente. Hoy la lee de la configuración; mañana puede ser una tabla o un
 * servicio de la Tesorería sin tocar los casos de uso.
 */
public interface ParametrosTesoreriaPort {

    Mono<OfertaVigente> ofertaVigente();
}
