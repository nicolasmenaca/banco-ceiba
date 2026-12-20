package co.bancoceiba.cdt_api.application.port.in;

import co.bancoceiba.cdt_api.domain.model.Cdt;
import co.bancoceiba.cdt_api.domain.model.Cuenta;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.UUID;

public interface AbrirCdtUseCase {

    /** Debita la cuenta y registra el CDT con la tasa que el cliente vio y aceptó. */
    Mono<CdtAbierto> abrir(SolicitudApertura solicitud);

    record SolicitudApertura(String clienteId, UUID cuentaId, long monto, int plazoDias, BigDecimal tasaEA) {
    }

    /** El CDT registrado y la cuenta con el saldo ya debitado. */
    record CdtAbierto(Cdt cdt, Cuenta cuenta) {
    }
}
