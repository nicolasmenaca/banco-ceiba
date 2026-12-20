package co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto;

import co.bancoceiba.cdt_api.application.port.in.AbrirCdtUseCase.CdtAbierto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Respuesta 201 de POST /api/v1/cdts (contrato 4.2). */
public record CdtAbiertoResponse(UUID id, String estado, String cuenta, long monto, int plazoDias,
                                 BigDecimal tasaEA, LocalDate apertura, LocalDate vencimiento, int diasReales,
                                 long intereses, long retencion, long netoAlVencimiento,
                                 long saldoDisponibleCuenta, Instant registradoEn) {

    public static CdtAbiertoResponse desde(CdtAbierto r) {
        var c = r.cdt();
        var l = c.liquidacion();
        return new CdtAbiertoResponse(c.id(), c.estado().name(), r.cuenta().numeroEnmascarado(), c.monto(),
                c.plazoDias(), c.tasaEA(), l.apertura(), l.vencimiento(), l.diasReales(), l.intereses(),
                l.retencion(), l.netoAlVencimiento(), r.cuenta().saldoDisponible(), c.registradoEn());
    }
}
