package co.bancoceiba.cdt_api.application.service;

import co.bancoceiba.cdt_api.application.port.in.AbrirCdtUseCase.SolicitudApertura;
import co.bancoceiba.cdt_api.domain.exception.CodigoError;
import co.bancoceiba.cdt_api.domain.exception.ErrorDeNegocio;
import co.bancoceiba.cdt_api.domain.exception.TasaActualizadaException;
import co.bancoceiba.cdt_api.domain.model.Cuenta;
import co.bancoceiba.cdt_api.domain.model.EstadoCuenta;
import co.bancoceiba.cdt_api.domain.model.OfertaVigente;
import co.bancoceiba.cdt_api.domain.model.PlazoOfrecido;
import co.bancoceiba.cdt_api.domain.model.TipoCuenta;
import co.bancoceiba.cdt_api.domain.service.CalculadoraLiquidacion;
import co.bancoceiba.cdt_api.domain.service.CalendarioHabil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CasosDeUsoTest {

    private static final String CLIENTE = "c-48d2a1";
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    /** Lunes 2027-03-01, 10:04:05 en Colombia. */
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2027-03-01T15:04:05Z"), BOGOTA);

    private static final Cuenta AHORROS = cuenta("8f2c41d0-0000-4000-8000-000000004821", CLIENTE,
            "0231-0094-4821", EstadoCuenta.ACTIVA, 18_500_000);
    private static final Cuenta CORRIENTE = cuenta("1a7e93b5-0000-4000-8000-000000000356", CLIENTE,
            "0231-7712-0356", EstadoCuenta.ACTIVA, 3_200_000);
    private static final Cuenta EMBARGADA = cuenta("3c5d7e9f-0000-4000-8000-000000009917", CLIENTE,
            "0231-2208-9917", EstadoCuenta.EMBARGADA, 40_000_000);
    private static final Cuenta DE_OTRO_CLIENTE = cuenta("5e7f9ab2-0000-4000-8000-000000005512", "c-a3f562",
            "0231-6087-5512", EstadoCuenta.ACTIVA, 120_000_000);

    private static final OfertaVigente OFERTA = new OfertaVigente(1_000_000,
            Instant.parse("2027-03-01T13:30:00Z"),
            List.of(new PlazoOfrecido(90, new BigDecimal("9.10")),
                    new PlazoOfrecido(180, new BigDecimal("9.60")),
                    new PlazoOfrecido(360, new BigDecimal("10.20"))));

    private Fakes.CuentasEnMemoria cuentas;
    private Fakes.CdtsEnMemoria cdts;
    private AbrirCdtService abrir;
    private ConsultarCdtsService consultar;

    @BeforeEach
    void preparar() {
        cuentas = new Fakes.CuentasEnMemoria().con(AHORROS, CORRIENTE, EMBARGADA, DE_OTRO_CLIENTE);
        cdts = new Fakes.CdtsEnMemoria();
        var calendario = new CalendarioHabil(List.of(LocalDate.of(2027, 5, 31), LocalDate.of(2028, 1, 10)));
        var calculadora = new CalculadoraLiquidacion(calendario, BigDecimal.valueOf(7));
        var tesoreria = new Fakes.TesoreriaFija(OFERTA);
        abrir = new AbrirCdtService(cuentas, cdts, tesoreria, new Fakes.SinTransaccion(), calculadora, RELOJ);
        consultar = new ConsultarCdtsService(cuentas, cdts, tesoreria, calculadora, RELOJ);
    }

    @Nested
    class AbrirCdt {

        @Test
        void debitaLaCuentaYRegistraElCdtConLaLiquidacionDelEnunciado() {
            StepVerifier.create(abrir.abrir(solicitud(AHORROS, 10_000_000, 90, "9.10")))
                    .assertNext(r -> {
                        var l = r.cdt().liquidacion();
                        assertThat(l.apertura()).isEqualTo(LocalDate.of(2027, 3, 1));
                        assertThat(l.vencimiento()).isEqualTo(LocalDate.of(2027, 6, 1));
                        assertThat(l.diasReales()).isEqualTo(92);
                        assertThat(l.intereses()).isEqualTo(221_954);
                        assertThat(l.retencion()).isEqualTo(15_537);
                        assertThat(l.netoAlVencimiento()).isEqualTo(10_206_417);
                        assertThat(r.cuenta().saldoDisponible()).isEqualTo(8_500_000);
                        assertThat(r.cdt().registradoEn()).isEqualTo(Instant.parse("2027-03-01T15:04:05Z"));
                    })
                    .verifyComplete();

            assertThat(cuentas.saldo(AHORROS.id())).isEqualTo(8_500_000);
            assertThat(cdts.cdts).hasSize(1);
        }

        @Test
        void siLaTasaVigenteEsMayorLiquidaConLaTasaAceptadaPorElCliente() {
            StepVerifier.create(abrir.abrir(solicitud(AHORROS, 10_000_000, 90, "9.00")))
                    .assertNext(r -> assertThat(r.cdt().tasaEA()).isEqualByComparingTo("9.00"))
                    .verifyComplete();
        }

        @Test
        void clienteDesconocido() {
            var s = new SolicitudApertura("c-000000", AHORROS.id(), 10_000_000, 90, new BigDecimal("9.10"));
            esperarError(abrir.abrir(s), CodigoError.CLIENTE_NO_ENCONTRADO, null);
        }

        @Test
        void cuentaInexistente() {
            var s = new SolicitudApertura(CLIENTE, UUID.randomUUID(), 10_000_000, 90, new BigDecimal("9.10"));
            esperarError(abrir.abrir(s), CodigoError.CUENTA_NO_ENCONTRADA, "cuentaId");
        }

        @Test
        void cuentaDeOtroClienteEsNoEncontradaParaNoRevelarQueExiste() {
            esperarError(abrir.abrir(solicitud(DE_OTRO_CLIENTE, 10_000_000, 90, "9.10")),
                    CodigoError.CUENTA_NO_ENCONTRADA, "cuentaId");
        }

        @Test
        void cuentaEmbargadaNoEstaHabilitada() {
            esperarError(abrir.abrir(solicitud(EMBARGADA, 10_000_000, 90, "9.10")),
                    CodigoError.CUENTA_NO_HABILITADA, "cuentaId");
        }

        @Test
        void plazoNoOfrecido() {
            esperarError(abrir.abrir(solicitud(AHORROS, 10_000_000, 120, "9.10")),
                    CodigoError.PLAZO_NO_OFRECIDO, "plazoDias");
        }

        @Test
        void tasaActualizadaCuandoLaVigenteEsMenorQueLaEnviada() {
            StepVerifier.create(abrir.abrir(solicitud(AHORROS, 10_000_000, 90, "9.50")))
                    .expectErrorSatisfies(e -> {
                        assertThat(e).isInstanceOf(TasaActualizadaException.class);
                        assertThat(((TasaActualizadaException) e).tasaVigente()).isEqualByComparingTo("9.10");
                    })
                    .verify();
            assertThat(cuentas.saldo(AHORROS.id())).isEqualTo(18_500_000);
        }

        @Test
        void montoInferiorAlMinimo() {
            esperarError(abrir.abrir(solicitud(AHORROS, 999_999, 90, "9.10")),
                    CodigoError.MONTO_INFERIOR_AL_MINIMO, "monto");
        }

        @Test
        void saldoInsuficiente() {
            esperarError(abrir.abrir(solicitud(CORRIENTE, 3_200_001, 90, "9.10")),
                    CodigoError.SALDO_INSUFICIENTE, "monto");
        }

        @Test
        void siOtraAperturaGanaLaCarreraDelDebitoNoRegistraElCdt() {
            cuentas.perderCarreraDeDebito = true;

            esperarError(abrir.abrir(solicitud(AHORROS, 10_000_000, 90, "9.10")),
                    CodigoError.SALDO_INSUFICIENTE, "monto");
            assertThat(cdts.cdts).isEmpty();
        }

        @Test
        void dosAperturasQueJuntasSuperanElSaldoSoloAbreUna() {
            var primera = abrir.abrir(solicitud(CORRIENTE, 2_000_000, 90, "9.10"));
            var segunda = abrir.abrir(solicitud(CORRIENTE, 2_000_000, 90, "9.10"));

            StepVerifier.create(primera).expectNextCount(1).verifyComplete();
            esperarError(segunda, CodigoError.SALDO_INSUFICIENTE, "monto");
            assertThat(cuentas.saldo(CORRIENTE.id())).isEqualTo(1_200_000);
        }
    }

    @Nested
    class ConsultarCdts {

        @Test
        void devuelveSoloCuentasQuePuedenFondearYLaOfertaParaHoy() {
            StepVerifier.create(consultar.consultar(CLIENTE))
                    .assertNext(r -> {
                        assertThat(r.cuentas()).extracting(Cuenta::id)
                                .containsExactlyInAnyOrder(AHORROS.id(), CORRIENTE.id());
                        assertThat(r.oferta().montoMinimo()).isEqualTo(1_000_000);
                        assertThat(r.oferta().plazos())
                                .extracting(p -> p.dias() + ":" + p.fechaVencimiento() + ":" + p.diasReales())
                                .containsExactly("90:2027-06-01:92", "180:2027-08-30:182", "360:2028-02-24:360");
                        assertThat(r.cdts()).isEmpty();
                    })
                    .verifyComplete();
        }

        @Test
        void incluyeLosCdtAbiertos() {
            StepVerifier.create(abrir.abrir(solicitud(AHORROS, 10_000_000, 90, "9.10"))
                            .then(consultar.consultar(CLIENTE)))
                    .assertNext(r -> {
                        assertThat(r.cdts()).hasSize(1);
                        assertThat(r.cdts().get(0).cuentaEnmascarada()).isEqualTo("••••4821");
                    })
                    .verifyComplete();
        }

        @Test
        void clienteDesconocido() {
            esperarError(consultar.consultar("c-000000"), CodigoError.CLIENTE_NO_ENCONTRADO, null);
        }
    }

    private static SolicitudApertura solicitud(Cuenta cuenta, long monto, int plazo, String tasa) {
        return new SolicitudApertura(CLIENTE, cuenta.id(), monto, plazo, new BigDecimal(tasa));
    }

    private static void esperarError(reactor.core.publisher.Mono<?> mono, CodigoError codigo, String campo) {
        StepVerifier.create(mono)
                .expectErrorSatisfies(e -> {
                    assertThat(e).isInstanceOf(ErrorDeNegocio.class);
                    assertThat(((ErrorDeNegocio) e).codigo()).isEqualTo(codigo);
                    assertThat(((ErrorDeNegocio) e).campo()).isEqualTo(campo);
                })
                .verify();
    }

    private static Cuenta cuenta(String id, String cliente, String numero, EstadoCuenta estado, long saldo) {
        return new Cuenta(UUID.fromString(id), cliente, numero, TipoCuenta.AHORROS, estado, saldo);
    }
}
