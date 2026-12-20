package co.bancoceiba.cdt_api.domain.model;

import co.bancoceiba.cdt_api.domain.exception.CodigoError;
import co.bancoceiba.cdt_api.domain.exception.ErrorDeNegocio;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;

class CuentaTest {

    private static Cuenta cuenta(EstadoCuenta estado, long saldo) {
        return new Cuenta(UUID.randomUUID(), "c-48d2a1", "0231-0094-4821", TipoCuenta.AHORROS, estado, saldo);
    }

    @Test
    void enmascaraElNumeroDejandoSoloLosUltimosCuatroDigitos() {
        assertThat(cuenta(EstadoCuenta.ACTIVA, 1).numeroEnmascarado()).isEqualTo("••••4821");
    }

    @Test
    void toStringNuncaExponeElNumeroCompleto() {
        assertThat(cuenta(EstadoCuenta.ACTIVA, 1).toString())
                .doesNotContain("0231-0094-4821")
                .contains("••••4821");
    }

    @Test
    void soloUnaCuentaActivaPuedeFondearUnCdt() {
        assertThat(cuenta(EstadoCuenta.ACTIVA, 1).puedeFondearCdt()).isTrue();
        assertThat(cuenta(EstadoCuenta.INACTIVA, 1).puedeFondearCdt()).isFalse();
        assertThat(cuenta(EstadoCuenta.EMBARGADA, 1).puedeFondearCdt()).isFalse();
    }

    @Test
    void unaCuentaEmbargadaNoEstaHabilitada() {
        assertThatThrownBy(() -> cuenta(EstadoCuenta.EMBARGADA, 40_000_000).validarFondeo(1_000_000))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo()).isEqualTo(CodigoError.CUENTA_NO_HABILITADA);
                    assertThat(e.campo()).isEqualTo("cuentaId");
                });
    }

    @Test
    void unMontoMayorAlSaldoEsSaldoInsuficiente() {
        assertThatThrownBy(() -> cuenta(EstadoCuenta.ACTIVA, 3_200_000).validarFondeo(3_200_001))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo()).isEqualTo(CodigoError.SALDO_INSUFICIENTE);
                    assertThat(e.campo()).isEqualTo("monto");
                });
    }

    @Test
    void puedeFondearExactamenteTodoElSaldo() {
        assertThatNoException().isThrownBy(() -> cuenta(EstadoCuenta.ACTIVA, 3_200_000).validarFondeo(3_200_000));
    }
}
