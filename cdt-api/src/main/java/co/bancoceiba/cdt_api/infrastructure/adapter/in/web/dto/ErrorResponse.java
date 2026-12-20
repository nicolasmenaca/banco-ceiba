package co.bancoceiba.cdt_api.infrastructure.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.util.List;

/** { "codigo", "mensaje", "campos": [ { "campo", "codigo" } ] } y "tasaVigente" solo en 409. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String codigo, String mensaje, List<CampoError> campos, BigDecimal tasaVigente) {

    public ErrorResponse(String codigo, String mensaje, List<CampoError> campos) {
        this(codigo, mensaje, campos, null);
    }

    public record CampoError(String campo, String codigo) {
    }
}
