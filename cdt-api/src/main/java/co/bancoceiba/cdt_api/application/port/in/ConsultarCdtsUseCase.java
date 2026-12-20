package co.bancoceiba.cdt_api.application.port.in;

import co.bancoceiba.cdt_api.domain.model.Cdt;
import co.bancoceiba.cdt_api.domain.model.Cuenta;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface ConsultarCdtsUseCase {

    /** Cuentas que pueden fondear un CDT, oferta para una apertura hoy y los CDT del cliente. */
    Mono<ResumenCliente> consultar(String clienteId);

    record ResumenCliente(List<Cuenta> cuentas, OfertaDelDia oferta, List<CdtConCuenta> cdts) {
    }

    /** El CDT con el número ENMASCARADO de su cuenta de origen (que puede ya no estar habilitada). */
    record CdtConCuenta(Cdt cdt, String cuentaEnmascarada) {
    }

    record OfertaDelDia(long montoMinimo, BigDecimal porcentajeRetencion, Instant publicadaEn,
                        List<PlazoConVencimiento> plazos) {
    }

    record PlazoConVencimiento(int dias, BigDecimal tasaEA, LocalDate fechaVencimiento, int diasReales) {
    }
}
