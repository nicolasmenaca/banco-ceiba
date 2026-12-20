package co.bancoceiba.cdt_api.infrastructure.adapter.out.persistence;

import co.bancoceiba.cdt_api.application.port.out.CdtRepositoryPort;
import co.bancoceiba.cdt_api.domain.model.Cdt;
import co.bancoceiba.cdt_api.domain.model.EstadoCdt;
import co.bancoceiba.cdt_api.domain.model.Liquidacion;
import io.r2dbc.spi.Readable;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

public class CdtR2dbcAdapter implements CdtRepositoryPort {

    private static final String COLUMNAS = """
            id, cliente_id, cuenta_id, monto, plazo_dias, tasa_ea, apertura, vencimiento, dias_reales,
            intereses, retencion, neto_al_vencimiento, estado, registrado_en""";

    private final DatabaseClient db;

    public CdtR2dbcAdapter(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Flux<Cdt> buscarPorCliente(String clienteId) {
        return db.sql("SELECT " + COLUMNAS + " FROM cdt WHERE cliente_id = :clienteId ORDER BY vencimiento, registrado_en")
                .bind("clienteId", clienteId)
                .map(CdtR2dbcAdapter::aCdt)
                .all();
    }

    @Override
    public Mono<Cdt> registrar(Cdt cdt) {
        Liquidacion l = cdt.liquidacion();
        return db.sql("""
                        INSERT INTO cdt (%s) VALUES
                        (:id, :clienteId, :cuentaId, :monto, :plazoDias, :tasaEa, :apertura, :vencimiento, :diasReales,
                         :intereses, :retencion, :neto, :estado, :registradoEn)""".formatted(COLUMNAS))
                .bind("id", cdt.id())
                .bind("clienteId", cdt.clienteId())
                .bind("cuentaId", cdt.cuentaId())
                .bind("monto", cdt.monto())
                .bind("plazoDias", cdt.plazoDias())
                .bind("tasaEa", cdt.tasaEA())
                .bind("apertura", l.apertura())
                .bind("vencimiento", l.vencimiento())
                .bind("diasReales", l.diasReales())
                .bind("intereses", l.intereses())
                .bind("retencion", l.retencion())
                .bind("neto", l.netoAlVencimiento())
                .bind("estado", cdt.estado().name())
                .bind("registradoEn", OffsetDateTime.ofInstant(cdt.registradoEn(), ZoneOffset.UTC))
                .then()
                .thenReturn(cdt);
    }

    private static Cdt aCdt(Readable row) {
        var liquidacion = new Liquidacion(
                row.get("apertura", LocalDate.class),
                row.get("vencimiento", LocalDate.class),
                row.get("dias_reales", Integer.class),
                row.get("intereses", Long.class),
                row.get("retencion", Long.class),
                row.get("neto_al_vencimiento", Long.class));
        return new Cdt(
                row.get("id", UUID.class),
                row.get("cliente_id", String.class),
                row.get("cuenta_id", UUID.class),
                row.get("monto", Long.class),
                row.get("plazo_dias", Integer.class),
                row.get("tasa_ea", BigDecimal.class),
                liquidacion,
                EstadoCdt.valueOf(row.get("estado", String.class)),
                row.get("registrado_en", OffsetDateTime.class).toInstant());
    }
}
