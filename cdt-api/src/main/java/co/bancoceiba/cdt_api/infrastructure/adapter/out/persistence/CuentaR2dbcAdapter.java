package co.bancoceiba.cdt_api.infrastructure.adapter.out.persistence;

import co.bancoceiba.cdt_api.application.port.out.CuentaRepositoryPort;
import co.bancoceiba.cdt_api.domain.model.Cuenta;
import co.bancoceiba.cdt_api.domain.model.EstadoCuenta;
import co.bancoceiba.cdt_api.domain.model.TipoCuenta;
import io.r2dbc.spi.Readable;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * SQL explícito con DatabaseClient: el débito necesita un UPDATE condicional con RETURNING,
 * algo que un ReactiveCrudRepository no expresa.
 */
public class CuentaR2dbcAdapter implements CuentaRepositoryPort {

    private static final String COLUMNAS = "id, cliente_id, numero, tipo, estado, saldo_disponible";

    /**
     * Débito atómico: Postgres toma un bloqueo de fila y reevalúa el WHERE con el valor más reciente.
     * Dos aperturas simultáneas sobre la misma cuenta se serializan; la que ya no cumple
     * "saldo_disponible >= :monto" no actualiza ninguna fila y RETURNING no devuelve nada.
     */
    private static final String DEBITAR = """
            UPDATE cuenta
               SET saldo_disponible = saldo_disponible - :monto
             WHERE id = :id
               AND cliente_id = :clienteId
               AND estado = 'ACTIVA'
               AND saldo_disponible >= :monto
            RETURNING %s
            """.formatted(COLUMNAS);

    private final DatabaseClient db;

    public CuentaR2dbcAdapter(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Boolean> existeCliente(String clienteId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM cuenta WHERE cliente_id = :clienteId) AS existe")
                .bind("clienteId", clienteId)
                .map(row -> Boolean.TRUE.equals(row.get("existe", Boolean.class)))
                .one();
    }

    @Override
    public Flux<Cuenta> buscarPorCliente(String clienteId) {
        return db.sql("SELECT " + COLUMNAS + " FROM cuenta WHERE cliente_id = :clienteId ORDER BY numero")
                .bind("clienteId", clienteId)
                .map(CuentaR2dbcAdapter::aCuenta)
                .all();
    }

    @Override
    public Mono<Cuenta> buscarPorIdYCliente(UUID cuentaId, String clienteId) {
        return db.sql("SELECT " + COLUMNAS + " FROM cuenta WHERE id = :id AND cliente_id = :clienteId")
                .bind("id", cuentaId)
                .bind("clienteId", clienteId)
                .map(CuentaR2dbcAdapter::aCuenta)
                .one();
    }

    @Override
    public Mono<Cuenta> debitar(UUID cuentaId, String clienteId, long monto) {
        return db.sql(DEBITAR)
                .bind("monto", monto)
                .bind("id", cuentaId)
                .bind("clienteId", clienteId)
                .map(CuentaR2dbcAdapter::aCuenta)
                .one();
    }

    private static Cuenta aCuenta(Readable row) {
        return new Cuenta(
                row.get("id", UUID.class),
                row.get("cliente_id", String.class),
                row.get("numero", String.class),
                TipoCuenta.valueOf(row.get("tipo", String.class)),
                EstadoCuenta.valueOf(row.get("estado", String.class)),
                row.get("saldo_disponible", Long.class));
    }
}
