package co.bancoceiba.cdt_api.infrastructure.adapter.in.web;

import co.bancoceiba.cdt_api.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba de punta a punta: HTTP → casos de uso → R2DBC → PostgreSQL real (Testcontainers). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, CdtApiIntegracionTest.RelojFijo.class})
class CdtApiIntegracionTest {

    private static final String CLIENTE = "c-48d2a1";
    private static final String AHORROS = "8f2c41d0-0000-4000-8000-000000004821";
    private static final String CORRIENTE = "1a7e93b5-0000-4000-8000-000000000356";
    private static final String EMBARGADA = "3c5d7e9f-0000-4000-8000-000000009917";
    private static final String DE_OTRO_CLIENTE = "5e7f9ab2-0000-4000-8000-000000005512";

    /** Lunes 2027-03-01, 10:04:05 en Colombia: la fecha de los ejemplos del contrato. */
    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {
        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(Instant.parse("2027-03-01T15:04:05Z"), ZoneId.of("America/Bogota"));
        }
    }

    @Autowired
    WebTestClient http;
    @Autowired
    DatabaseClient db;
    @LocalServerPort
    int puerto;

    /** Cada prueba arranca con los datos de 4.1, sin importar el orden de ejecución. */
    @BeforeEach
    void restaurarDatosIniciales() {
        db.sql("DELETE FROM cdt WHERE id NOT IN ('5d90c7e2-0000-4000-8000-000000000001', '5d90c7e2-0000-4000-8000-000000000002')")
                .then()
                .then(Flux.fromIterable(Map.of(
                                AHORROS, 18_500_000L, CORRIENTE, 3_200_000L, EMBARGADA, 40_000_000L,
                                DE_OTRO_CLIENTE, 120_000_000L).entrySet())
                        .concatMap(e -> db.sql("UPDATE cuenta SET saldo_disponible = :s WHERE id = :id")
                                .bind("s", e.getValue()).bind("id", UUID.fromString(e.getKey())).then())
                        .then())
                .block();
    }

    @Nested
    class Consultar {

        @Test
        void devuelveCuentasHabilitadasOfertaYCdtsSinExponerNumerosCompletos() {
            http.get().uri("/api/v1/cdts").header("X-Cliente-Id", CLIENTE)
                    .exchange()
                    .expectStatus().isOk()
                    .expectHeader().cacheControl(org.springframework.http.CacheControl.noStore())
                    .expectBody()
                    .jsonPath("$.cuentas.length()").isEqualTo(2)
                    .jsonPath("$.cuentas[?(@.id=='" + AHORROS + "')].numero").isEqualTo("••••4821")
                    .jsonPath("$.cuentas[?(@.id=='" + AHORROS + "')].saldoDisponible").isEqualTo(18_500_000)
                    .jsonPath("$.cuentas[?(@.id=='" + EMBARGADA + "')]").isEmpty()
                    .jsonPath("$.oferta.montoMinimo").isEqualTo(1_000_000)
                    .jsonPath("$.oferta.porcentajeRetencion").isEqualTo(7)
                    .jsonPath("$.oferta.publicadaEn").isEqualTo("2027-03-01T13:30:00Z")
                    .jsonPath("$.oferta.plazos[0].dias").isEqualTo(90)
                    .jsonPath("$.oferta.plazos[0].tasaEA").isEqualTo(9.10)
                    .jsonPath("$.oferta.plazos[0].fechaVencimiento").isEqualTo("2027-06-01")
                    .jsonPath("$.oferta.plazos[0].diasReales").isEqualTo(92)
                    .jsonPath("$.oferta.plazos[1].fechaVencimiento").isEqualTo("2027-08-30")
                    .jsonPath("$.oferta.plazos[2].fechaVencimiento").isEqualTo("2028-02-24")
                    .jsonPath("$.cdts.length()").isEqualTo(2)
                    .jsonPath("$.cdts[0].cuenta").isEqualTo("••••4821")
                    .jsonPath("$.cdts[0].netoAlVencimiento").isEqualTo(8_356_812);

            String crudo = http.get().uri("/api/v1/cdts").header("X-Cliente-Id", CLIENTE)
                    .exchange().expectBody(String.class).returnResult().getResponseBody();
            assertThat(crudo).doesNotContain("0231-").doesNotContain("clienteId");
        }

        @Test
        void sinCabeceraDeCliente() {
            http.get().uri("/api/v1/cdts").exchange()
                    .expectStatus().isNotFound()
                    .expectBody().jsonPath("$.codigo").isEqualTo("CLIENTE_NO_ENCONTRADO");
        }

        @Test
        void clienteDesconocido() {
            http.get().uri("/api/v1/cdts").header("X-Cliente-Id", "c-ffffff").exchange()
                    .expectStatus().isNotFound()
                    .expectBody().jsonPath("$.codigo").isEqualTo("CLIENTE_NO_ENCONTRADO");
        }
    }

    @Nested
    class Abrir {

        @Test
        void abreElCdtDelEjemploYDebitaLaCuenta() {
            abrir(CLIENTE, Map.of("cuentaId", AHORROS, "monto", 10_000_000, "plazoDias", 90, "tasaEA", 9.10))
                    .expectStatus().isCreated()
                    .expectBody()
                    .jsonPath("$.estado").isEqualTo("ACTIVO")
                    .jsonPath("$.cuenta").isEqualTo("••••4821")
                    .jsonPath("$.apertura").isEqualTo("2027-03-01")
                    .jsonPath("$.vencimiento").isEqualTo("2027-06-01")
                    .jsonPath("$.diasReales").isEqualTo(92)
                    .jsonPath("$.intereses").isEqualTo(221_954)
                    .jsonPath("$.retencion").isEqualTo(15_537)
                    .jsonPath("$.netoAlVencimiento").isEqualTo(10_206_417)
                    .jsonPath("$.saldoDisponibleCuenta").isEqualTo(8_500_000)
                    .jsonPath("$.registradoEn").isEqualTo("2027-03-01T15:04:05Z");

            http.get().uri("/api/v1/cdts").header("X-Cliente-Id", CLIENTE).exchange()
                    .expectBody()
                    .jsonPath("$.cdts.length()").isEqualTo(3)
                    .jsonPath("$.cuentas[?(@.id=='" + AHORROS + "')].saldoDisponible").isEqualTo(8_500_000);
        }

        @Test
        void faltaUnCampo() {
            abrir(CLIENTE, Map.of("cuentaId", AHORROS, "plazoDias", 90, "tasaEA", 9.10))
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.codigo").isEqualTo("VALIDACION")
                    .jsonPath("$.campos[0].campo").isEqualTo("monto")
                    .jsonPath("$.campos[0].codigo").isEqualTo("REQUERIDO");
        }

        @Test
        void montoConTipoEquivocado() {
            abrir(CLIENTE, Map.of("cuentaId", AHORROS, "monto", "diez millones", "plazoDias", 90, "tasaEA", 9.10))
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.codigo").isEqualTo("VALIDACION")
                    .jsonPath("$.campos[0].campo").isEqualTo("monto")
                    .jsonPath("$.campos[0].codigo").isEqualTo("TIPO_INVALIDO");
        }

        @Test
        void montoConDecimalesNoSeTruncaEnSilencio() {
            abrir(CLIENTE, Map.of("cuentaId", AHORROS, "monto", 10_000_000.5, "plazoDias", 90, "tasaEA", 9.10))
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.campos[0].campo").isEqualTo("monto");
        }

        @Test
        void tasaConMasDeDosDecimales() {
            abrir(CLIENTE, Map.of("cuentaId", AHORROS, "monto", 10_000_000, "plazoDias", 90, "tasaEA", 9.105))
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.campos[0].codigo").isEqualTo("MAXIMO_DOS_DECIMALES");
        }

        @Test
        void cuentaDeOtroCliente() {
            abrir(CLIENTE, Map.of("cuentaId", DE_OTRO_CLIENTE, "monto", 10_000_000, "plazoDias", 90, "tasaEA", 9.10))
                    .expectStatus().isNotFound()
                    .expectBody().jsonPath("$.codigo").isEqualTo("CUENTA_NO_ENCONTRADA");
        }

        @Test
        void tasaActualizadaIncluyeLaTasaVigente() {
            abrir(CLIENTE, Map.of("cuentaId", AHORROS, "monto", 10_000_000, "plazoDias", 90, "tasaEA", 9.50))
                    .expectStatus().isEqualTo(409)
                    .expectBody()
                    .jsonPath("$.codigo").isEqualTo("TASA_ACTUALIZADA")
                    .jsonPath("$.tasaVigente").isEqualTo(9.10);
        }

        @Test
        void cuentaNoHabilitada() {
            esperar422(Map.of("cuentaId", EMBARGADA, "monto", 10_000_000, "plazoDias", 90, "tasaEA", 9.10),
                    "CUENTA_NO_HABILITADA");
        }

        @Test
        void plazoNoOfrecido() {
            esperar422(Map.of("cuentaId", AHORROS, "monto", 10_000_000, "plazoDias", 120, "tasaEA", 9.10),
                    "PLAZO_NO_OFRECIDO");
        }

        @Test
        void montoInferiorAlMinimo() {
            esperar422(Map.of("cuentaId", AHORROS, "monto", 999_999, "plazoDias", 90, "tasaEA", 9.10),
                    "MONTO_INFERIOR_AL_MINIMO");
        }

        @Test
        void saldoInsuficiente() {
            esperar422(Map.of("cuentaId", CORRIENTE, "monto", 3_200_001, "plazoDias", 90, "tasaEA", 9.10),
                    "SALDO_INSUFICIENTE");
        }

        /** Requisito 6: aperturas simultáneas (app y portal) con la misma cuenta nunca dejan saldo negativo. */
        @Test
        void veinteAperturasSimultaneasNuncaDejanSaldoNegativo() {
            WebClient cliente = WebClient.create("http://localhost:" + puerto);
            Map<String, Object> cuerpo = Map.of("cuentaId", DE_OTRO_CLIENTE, "monto", 10_000_000, "plazoDias", 90, "tasaEA", 9.10);

            List<Integer> estados = Flux.range(0, 20)
                    .flatMap(i -> cliente.post().uri("/api/v1/cdts")
                            .header("X-Cliente-Id", "c-a3f562")
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(cuerpo)
                            .exchangeToMono(r -> Mono.just(r.statusCode().value())), 20)
                    .collectList()
                    .block();

            assertThat(estados).filteredOn(s -> s == 201).hasSize(12);
            assertThat(estados).filteredOn(s -> s == 422).hasSize(8);
            Long saldo = db.sql("SELECT saldo_disponible FROM cuenta WHERE id = :id")
                    .bind("id", UUID.fromString(DE_OTRO_CLIENTE))
                    .map(row -> row.get(0, Long.class))
                    .one()
                    .block();
            assertThat(saldo).isZero();
        }

        private void esperar422(Map<String, Object> cuerpo, String codigo) {
            abrir(CLIENTE, cuerpo)
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.codigo").isEqualTo(codigo);
        }
    }

    private WebTestClient.ResponseSpec abrir(String clienteId, Map<String, Object> cuerpo) {
        return http.post().uri("/api/v1/cdts")
                .header("X-Cliente-Id", clienteId)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange();
    }
}
