package co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto;

import co.bancoceiba.cdt_api.application.port.in.ConsultarCdtsUseCase.CdtConCuenta;
import co.bancoceiba.cdt_api.application.port.in.ConsultarCdtsUseCase.OfertaDelDia;
import co.bancoceiba.cdt_api.application.port.in.ConsultarCdtsUseCase.ResumenCliente;
import co.bancoceiba.cdt_api.domain.model.Cdt;
import co.bancoceiba.cdt_api.domain.model.Cuenta;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Respuesta de GET /api/v1/cdts (contrato 4.2). El número de cuenta SIEMPRE viaja enmascarado. */
public record ConsultaResponse(List<CuentaDto> cuentas, OfertaDto oferta, List<CdtDto> cdts) {

    public static ConsultaResponse desde(ResumenCliente r) {
        return new ConsultaResponse(
                r.cuentas().stream().map(CuentaDto::desde).toList(),
                OfertaDto.desde(r.oferta()),
                r.cdts().stream().map(CdtDto::desde).toList());
    }

    public record CuentaDto(UUID id, String tipo, String numero, long saldoDisponible) {
        static CuentaDto desde(Cuenta c) {
            return new CuentaDto(c.id(), c.tipo().name(), c.numeroEnmascarado(), c.saldoDisponible());
        }
    }

    public record OfertaDto(long montoMinimo, BigDecimal porcentajeRetencion, Instant publicadaEn,
                            List<PlazoDto> plazos) {
        static OfertaDto desde(OfertaDelDia o) {
            return new OfertaDto(o.montoMinimo(), o.porcentajeRetencion(), o.publicadaEn(), o.plazos().stream()
                    .map(p -> new PlazoDto(p.dias(), p.tasaEA(), p.fechaVencimiento(), p.diasReales()))
                    .toList());
        }
    }

    public record PlazoDto(int dias, BigDecimal tasaEA, LocalDate fechaVencimiento, int diasReales) {
    }

    public record CdtDto(UUID id, String cuenta, long monto, int plazoDias, BigDecimal tasaEA,
                         LocalDate apertura, LocalDate vencimiento, int diasReales, long intereses,
                         long retencion, long netoAlVencimiento, String estado) {
        static CdtDto desde(CdtConCuenta cc) {
            Cdt c = cc.cdt();
            var l = c.liquidacion();
            return new CdtDto(c.id(), cc.cuentaEnmascarada(), c.monto(), c.plazoDias(), c.tasaEA(),
                    l.apertura(), l.vencimiento(), l.diasReales(), l.intereses(), l.retencion(),
                    l.netoAlVencimiento(), c.estado().name());
        }
    }
}
