package co.bancoceiba.cdt_api.domain.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;

/**
 * Días hábiles de Colombia: lunes a viernes, excepto los festivos publicados por la Tesorería.
 * Inmutable y sin estado compartido: seguro para usar desde cualquier hilo del event loop.
 */
public final class CalendarioHabil {

    private final Set<LocalDate> festivos;
    private final int ultimoAnioCubierto;

    public CalendarioHabil(Collection<LocalDate> festivos) {
        Objects.requireNonNull(festivos, "festivos");
        if (festivos.isEmpty()) {
            throw new IllegalArgumentException("El calendario necesita al menos un festivo configurado");
        }
        this.festivos = Set.copyOf(festivos);
        this.ultimoAnioCubierto = this.festivos.stream().mapToInt(LocalDate::getYear).max().orElseThrow();
    }

    public boolean esHabil(LocalDate fecha) {
        DayOfWeek dia = fecha.getDayOfWeek();
        return dia != DayOfWeek.SATURDAY && dia != DayOfWeek.SUNDAY && !festivos.contains(fecha);
    }

    /** La misma fecha si es hábil; si no, el siguiente día hábil. */
    public LocalDate ajustarAHabil(LocalDate fecha) {
        verificarCobertura(fecha);
        LocalDate resultado = fecha;
        while (!esHabil(resultado)) {
            resultado = resultado.plusDays(1);
        }
        verificarCobertura(resultado);
        return resultado;
    }

    /**
     * Sin festivos publicados para ese año no podemos asegurar el vencimiento: fallar es más seguro
     * que liquidar con una fecha equivocada.
     */
    private void verificarCobertura(LocalDate fecha) {
        if (fecha.getYear() > ultimoAnioCubierto) {
            throw new IllegalStateException("No hay festivos configurados para el año " + fecha.getYear());
        }
    }
}
