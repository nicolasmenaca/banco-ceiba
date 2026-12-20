package co.bancoceiba.cdt_api.infrastructure.adapter.out.persistence;

import co.bancoceiba.cdt_api.application.port.out.TransaccionPort;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/** Transacción reactiva (sin @Transactional): el débito y el registro del CDT se confirman juntos o nada. */
public class TransaccionR2dbcAdapter implements TransaccionPort {

    private final TransactionalOperator operador;

    public TransaccionR2dbcAdapter(TransactionalOperator operador) {
        this.operador = operador;
    }

    @Override
    public <T> Mono<T> ejecutar(Mono<T> operacion) {
        return operador.transactional(operacion);
    }
}
