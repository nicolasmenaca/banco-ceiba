package co.bancoceiba.cdt_api.domain.service;

import co.bancoceiba.cdt_api.domain.model.Liquidacion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CalculadoraLiquidacionTest {

    private static final List<LocalDate> FESTIVOS = List.of(
            LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 16), LocalDate.of(2026, 12, 8),
            LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 11),
            LocalDate.of(2027, 3, 22), LocalDate.of(2027, 3, 25), LocalDate.of(2027, 3, 26),
            LocalDate.of(2027, 5, 1), LocalDate.of(2027, 5, 10), LocalDate.of(2027, 5, 31),
            LocalDate.of(2027, 6, 7), LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 20),
            LocalDate.of(2027, 8, 7), LocalDate.of(2027, 8, 16), LocalDate.of(2027, 10, 18),
            LocalDate.of(2027, 11, 1), LocalDate.of(2027, 11, 15), LocalDate.of(2027, 12, 8),
            LocalDate.of(2027, 12, 25), LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 10),
            LocalDate.of(2028, 3, 20), LocalDate.of(2028, 4, 13), LocalDate.of(2028, 4, 14));

    private final CalculadoraLiquidacion calculadora =
            new CalculadoraLiquidacion(new CalendarioHabil(FESTIVOS), BigDecimal.valueOf(7));

    @Test
    void ejemploDeLiquidacionDelEnunciado() {
        Liquidacion l = calculadora.liquidar(10_000_000, 90, new BigDecimal("9.10"), LocalDate.of(2027, 3, 1));

        assertThat(l.vencimiento()).isEqualTo(LocalDate.of(2027, 6, 1));
        assertThat(l.diasReales()).isEqualTo(92);
        assertThat(l.intereses()).isEqualTo(221_954);
        assertThat(l.retencion()).isEqualTo(15_537);
        assertThat(l.netoAlVencimiento()).isEqualTo(10_206_417);
    }

    @ParameterizedTest(name = "CDT precargado {0} a {1} días al {2}%")
    @CsvSource({
            "8000000,  180, 9.85,  2026-09-14, 2027-03-15, 182, 383669,  26857,  8356812",
            "15000000, 360, 10.40, 2026-12-01, 2027-11-26, 360, 1537571, 107630, 16429941"
    })
    void reproduceLosCdtPrecargados(long monto, int plazo, String tasa, LocalDate apertura,
                                    LocalDate vencimiento, int dias, long intereses, long retencion, long neto) {
        Liquidacion l = calculadora.liquidar(monto, plazo, new BigDecimal(tasa), apertura);

        assertThat(l).isEqualTo(new Liquidacion(apertura, vencimiento, dias, intereses, retencion, neto));
    }

    @ParameterizedTest(name = "oferta del 2027-03-01 a {0} días vence {1}")
    @CsvSource({"90, 2027-06-01, 92", "180, 2027-08-30, 182", "360, 2028-02-24, 360"})
    void ofertaDelContratoParaUnaAperturaEl2027_03_01(int plazo, LocalDate vencimiento, int diasReales) {
        LocalDate apertura = LocalDate.of(2027, 3, 1);

        assertThat(calculadora.vencimiento(apertura, plazo)).isEqualTo(vencimiento);
        assertThat(calculadora.diasReales(apertura, plazo)).isEqualTo(diasReales);
    }

    @Test
    void venceEnElPuenteDeEneroYSePagaElMartesConInteresesHastaEseDia() {
        Liquidacion l = calculadora.liquidar(10_000_000, 90, new BigDecimal("9.10"), LocalDate.of(2026, 10, 11));

        assertThat(l.vencimiento()).isEqualTo(LocalDate.of(2027, 1, 12));
        assertThat(l.diasReales()).isEqualTo(93);
    }

    @Test
    void laRetencionRedondeaLasMitadesHaciaArriba() {
        // 150 × 7 % = 10,5 → 11
        assertThat(calculadora.calcularRetencion(150)).isEqualTo(11);
        // 142 × 7 % = 9,94 → 10 ; 141 × 7 % = 9,87 → 10 ; 135 × 7 % = 9,45 → 9
        assertThat(calculadora.calcularRetencion(142)).isEqualTo(10);
        assertThat(calculadora.calcularRetencion(135)).isEqualTo(9);
    }

    @Test
    void elNetoEsMontoMasInteresesMenosRetencion() {
        Liquidacion l = calculadora.liquidar(3_200_000, 180, new BigDecimal("9.60"), LocalDate.of(2027, 3, 1));

        assertThat(l.netoAlVencimiento()).isEqualTo(3_200_000 + l.intereses() - l.retencion());
    }

    @Test
    void rechazaMontosOPlazosNoPositivos() {
        BigDecimal tasa = new BigDecimal("9.10");
        LocalDate hoy = LocalDate.of(2027, 3, 1);

        assertThatThrownBy(() -> calculadora.liquidar(0, 90, tasa, hoy)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculadora.liquidar(1_000_000, 0, tasa, hoy)).isInstanceOf(IllegalArgumentException.class);
    }
}
