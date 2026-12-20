package co.bancoceiba.cdt_api.domain.exception;

import java.math.BigDecimal;

/** La tasa vigente bajó respecto de la que el cliente vio y aceptó (409 con "tasaVigente"). */
public class TasaActualizadaException extends ErrorDeNegocio {

    private final BigDecimal tasaVigente;

    public TasaActualizadaException(BigDecimal tasaVigente) {
        super(CodigoError.TASA_ACTUALIZADA, "tasaEA");
        this.tasaVigente = tasaVigente;
    }

    public BigDecimal tasaVigente() {
        return tasaVigente;
    }
}
