package co.bancoceiba.cdt_api.application.port.out;

import co.bancoceiba.cdt_api.domain.model.Cuenta;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface CuentaRepositoryPort {

    Mono<Boolean> existeCliente(String clienteId);

    Flux<Cuenta> buscarPorCliente(String clienteId);

    /** Vacío si la cuenta no existe o no pertenece al cliente: hacia afuera son el mismo 404. */
    Mono<Cuenta> buscarPorIdYCliente(UUID cuentaId, String clienteId);

    /**
     * Débito ATÓMICO: descuenta solo si la cuenta sigue ACTIVA y con saldo suficiente en el momento
     * de escribir. Devuelve la cuenta actualizada, o vacío si otra apertura simultánea ganó la carrera.
     */
    Mono<Cuenta> debitar(UUID cuentaId, String clienteId, long monto);
}
