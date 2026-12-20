package co.bancoceiba.cdt_api.domain.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CalendarioHabilTest {

    private final CalendarioHabil calendario = new CalendarioHabil(List.of(
            LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 1, 11),
            LocalDate.of(2027, 5, 31)));

    @Test
    void unDiaDeSemanaSinFestivoEsHabil() {
        assertThat(calendario.esHabil(LocalDate.of(2027, 3, 1))).isTrue(); // lunes
    }

    @Test
    void sabadoYDomingoNoSonHabiles() {
        assertThat(calendario.esHabil(LocalDate.of(2027, 5, 29))).isFalse();
        assertThat(calendario.esHabil(LocalDate.of(2027, 5, 30))).isFalse();
    }

    @Test
    void unFestivoEntreSemanaNoEsHabil() {
        assertThat(calendario.esHabil(LocalDate.of(2027, 5, 31))).isFalse(); // lunes festivo
    }

    @Test
    void unaFechaHabilNoSeMueve() {
        LocalDate lunes = LocalDate.of(2027, 8, 30);
        assertThat(calendario.ajustarAHabil(lunes)).isEqualTo(lunes);
    }

    @Test
    void domingoSeguidoDeLunesFestivoPasaAlMartes() {
        assertThat(calendario.ajustarAHabil(LocalDate.of(2027, 5, 30)))
                .isEqualTo(LocalDate.of(2027, 6, 1));
    }

    @Test
    void puenteFestivoDeEneroPasaAlMartes12() {
        assertThat(calendario.ajustarAHabil(LocalDate.of(2027, 1, 9)))
                .isEqualTo(LocalDate.of(2027, 1, 12));
    }

    @Test
    void fallaSiNoHayFestivosConfiguradosParaEseAnio() {
        assertThatThrownBy(() -> calendario.ajustarAHabil(LocalDate.of(2029, 3, 1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("2029");
    }

    @Test
    void noAceptaUnCalendarioVacio() {
        assertThatThrownBy(() -> new CalendarioHabil(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
