package co.bancoceiba.cdt_api.infrastructure.adapter.in.web;

import co.bancoceiba.cdt_api.application.port.in.AbrirCdtUseCase;
import co.bancoceiba.cdt_api.application.port.in.AbrirCdtUseCase.SolicitudApertura;
import co.bancoceiba.cdt_api.application.port.in.ConsultarCdtsUseCase;
import co.bancoceiba.cdt_api.domain.exception.CodigoError;
import co.bancoceiba.cdt_api.domain.exception.ErrorDeNegocio;
import co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto.AperturaRequest;
import co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto.CdtAbiertoResponse;
import co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto.ConsultaResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * El cliente se identifica SOLO por X-Cliente-Id, que propaga la puerta de enlace después de
 * autenticar. El servicio nunca acepta el identificador del cliente en el cuerpo.
 */
@RestController
@RequestMapping("/api/v1/cdts")
public class CdtController {

    static final String CABECERA_CLIENTE = "X-Cliente-Id";

    private final ConsultarCdtsUseCase consultarCdts;
    private final AbrirCdtUseCase abrirCdt;

    public CdtController(ConsultarCdtsUseCase consultarCdts, AbrirCdtUseCase abrirCdt) {
        this.consultarCdts = consultarCdts;
        this.abrirCdt = abrirCdt;
    }

    @GetMapping
    public Mono<ConsultaResponse> consultar(@RequestHeader(value = CABECERA_CLIENTE, required = false) String clienteId) {
        return cliente(clienteId)
                .flatMap(consultarCdts::consultar)
                .map(ConsultaResponse::desde);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<CdtAbiertoResponse> abrir(@RequestHeader(value = CABECERA_CLIENTE, required = false) String clienteId,
                                          @Valid @RequestBody AperturaRequest req) {
        return cliente(clienteId)
                .map(id -> new SolicitudApertura(id, req.cuentaId(), req.monto(), req.plazoDias(), req.tasaEA()))
                .flatMap(abrirCdt::abrir)
                .map(CdtAbiertoResponse::desde);
    }

    private static Mono<String> cliente(String clienteId) {
        return Mono.justOrEmpty(clienteId)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .switchIfEmpty(Mono.error(() -> new ErrorDeNegocio(CodigoError.CLIENTE_NO_ENCONTRADO, null)));
    }
}
