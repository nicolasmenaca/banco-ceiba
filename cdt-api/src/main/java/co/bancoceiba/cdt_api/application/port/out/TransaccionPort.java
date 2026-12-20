package co.bancoceiba.cdt_api.application.port.out;

import reactor.core.publisher.Mono;

/** Ejecuta un flujo reactivo en una sola transacción: todo se confirma o nada. */
public interface TransaccionPort {

    <T> Mono<T> ejecutar(Mono<T> operacion);
}
