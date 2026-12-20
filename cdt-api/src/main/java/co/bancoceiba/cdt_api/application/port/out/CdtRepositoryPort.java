package co.bancoceiba.cdt_api.application.port.out;

import co.bancoceiba.cdt_api.domain.model.Cdt;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface CdtRepositoryPort {

    Flux<Cdt> buscarPorCliente(String clienteId);

    Mono<Cdt> registrar(Cdt cdt);
}
