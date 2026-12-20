package co.bancoceiba.cdt_api.infrastructure.adapter.in.web;

import co.bancoceiba.cdt_api.domain.exception.CodigoError;
import co.bancoceiba.cdt_api.domain.exception.ErrorDeNegocio;
import co.bancoceiba.cdt_api.domain.exception.TasaActualizadaException;
import co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto.ErrorResponse;
import co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto.ErrorResponse.CampoError;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;

import java.util.List;

/** Traduce cada error al formato y status del contrato 4.2. Nunca expone detalles internos. */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);
    private static final String VALIDACION = "VALIDACION";
    private static final String MENSAJE_VALIDACION = "Revisa los datos enviados.";

    @ExceptionHandler(ErrorDeNegocio.class)
    ResponseEntity<ErrorResponse> negocio(ErrorDeNegocio e) {
        List<CampoError> campos = e.campo() == null ? List.of() : List.of(new CampoError(e.campo(), e.codigo().name()));
        var cuerpo = e instanceof TasaActualizadaException t
                ? new ErrorResponse(e.codigo().name(), e.getMessage(), campos, t.tasaVigente())
                : new ErrorResponse(e.codigo().name(), e.getMessage(), campos);
        return ResponseEntity.status(status(e.codigo())).body(cuerpo);
    }

    /** Bean Validation sobre el cuerpo: falta un campo o no cumple la forma. */
    @ExceptionHandler(WebExchangeBindException.class)
    ResponseEntity<ErrorResponse> validacion(WebExchangeBindException e) {
        List<CampoError> campos = e.getFieldErrors().stream()
                .map(f -> new CampoError(f.getField(), codigoValidacion(f)))
                .distinct()
                .toList();
        return ResponseEntity.badRequest().body(new ErrorResponse(VALIDACION, MENSAJE_VALIDACION, campos));
    }

    /** JSON mal formado, tipo equivocado ("monto": "abc", "monto": 10.5) o campo desconocido. */
    @ExceptionHandler(ServerWebInputException.class)
    ResponseEntity<ErrorResponse> entrada(ServerWebInputException e) {
        List<CampoError> campos = buscarCausa(e, JsonMappingException.class)
                .filter(j -> !j.getPath().isEmpty())
                .map(j -> List.of(new CampoError(
                        j.getPath().get(j.getPath().size() - 1).getFieldName(),
                        j instanceof UnrecognizedPropertyException ? "NO_PERMITIDO" : "TIPO_INVALIDO")))
                .orElse(List.of());
        return ResponseEntity.badRequest().body(new ErrorResponse(VALIDACION, MENSAJE_VALIDACION, campos));
    }

    /** 404 de ruta, 405, 415, etc.: se respeta el status del framework, no se convierten en 500. */
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ErrorResponse> framework(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(new ErrorResponse("SOLICITUD_NO_SOPORTADA", "La solicitud no es válida para este recurso.", List.of()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> inesperado(Exception e) {
        // Solo el tipo y el mensaje técnico; el cuerpo de la petición (con datos del cliente) no se registra.
        log.error("Error no controlado: {}", e.toString());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse("ERROR_INTERNO", "No pudimos procesar la solicitud. Intenta más tarde.", List.of()));
    }

    static HttpStatus status(CodigoError codigo) {
        return switch (codigo) {
            case CLIENTE_NO_ENCONTRADO, CUENTA_NO_ENCONTRADA -> HttpStatus.NOT_FOUND;
            case TASA_ACTUALIZADA -> HttpStatus.CONFLICT;
            case CUENTA_NO_HABILITADA, PLAZO_NO_OFRECIDO, MONTO_INFERIOR_AL_MINIMO, SALDO_INSUFICIENTE ->
                    HttpStatus.UNPROCESSABLE_ENTITY;
        };
    }

    private static String codigoValidacion(FieldError f) {
        String regla = f.getCode() == null ? "" : f.getCode();
        return switch (regla) {
            case "NotNull" -> "REQUERIDO";
            case "Positive", "DecimalMin" -> "DEBE_SER_POSITIVO";
            case "Digits" -> "MAXIMO_DOS_DECIMALES";
            default -> "INVALIDO";
        };
    }

    private static <T extends Throwable> java.util.Optional<T> buscarCausa(Throwable t, Class<T> tipo) {
        for (Throwable actual = t; actual != null; actual = actual.getCause()) {
            if (tipo.isInstance(actual)) {
                return java.util.Optional.of(tipo.cast(actual));
            }
        }
        return java.util.Optional.empty();
    }
}
