package co.bancoceiba.cdt_api.domain.exception;

import java.util.Objects;

/**
 * Violación de una regla de negocio. {@code campo} indica qué campo del formulario la causó
 * (puede ser null) para que la pantalla muestre el error junto a ese campo.
 */
public class ErrorDeNegocio extends RuntimeException {

    private final CodigoError codigo;
    private final String campo;

    public ErrorDeNegocio(CodigoError codigo, String campo) {
        super(Objects.requireNonNull(codigo, "codigo").mensaje(), null, false, false);
        this.codigo = codigo;
        this.campo = campo;
    }

    public CodigoError codigo() {
        return codigo;
    }

    public String campo() {
        return campo;
    }
}
