package co.bancoceiba.cdt_api.application.service;

import co.bancoceiba.cdt_api.application.port.in.AbrirCdtUseCase;
import co.bancoceiba.cdt_api.application.port.out.CdtRepositoryPort;
import co.bancoceiba.cdt_api.application.port.out.CuentaRepositoryPort;
import co.bancoceiba.cdt_api.application.port.out.ParametrosTesoreriaPort;
import co.bancoceiba.cdt_api.application.port.out.TransaccionPort;
import co.bancoceiba.cdt_api.domain.exception.CodigoError;
import co.bancoceiba.cdt_api.domain.exception.ErrorDeNegocio;
import co.bancoceiba.cdt_api.domain.exception.TasaActualizadaException;
import co.bancoceiba.cdt_api.domain.model.Cdt;
import co.bancoceiba.cdt_api.domain.model.Cuenta;
import co.bancoceiba.cdt_api.domain.model.Liquidacion;
import co.bancoceiba.cdt_api.domain.model.OfertaVigente;
import co.bancoceiba.cdt_api.domain.model.PlazoOfrecido;
import co.bancoceiba.cdt_api.domain.service.CalculadoraLiquidacion;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Orden de validación (de lo más barato a lo que depende del estado más volátil):
 * cliente → cuenta → cuenta habilitada → plazo → tasa → monto mínimo → saldo → débito atómico.
 */
public class AbrirCdtService implements AbrirCdtUseCase {

    private final CuentaRepositoryPort cuentas;
    private final CdtRepositoryPort cdts;
    private final ParametrosTesoreriaPort tesoreria;
    private final TransaccionPort transaccion;
    private final CalculadoraLiquidacion calculadora;
    private final Clock relojColombia;

    public AbrirCdtService(CuentaRepositoryPort cuentas, CdtRepositoryPort cdts,
                           ParametrosTesoreriaPort tesoreria, TransaccionPort transaccion,
                           CalculadoraLiquidacion calculadora, Clock relojColombia) {
        this.cuentas = Objects.requireNonNull(cuentas);
        this.cdts = Objects.requireNonNull(cdts);
        this.tesoreria = Objects.requireNonNull(tesoreria);
        this.transaccion = Objects.requireNonNull(transaccion);
        this.calculadora = Objects.requireNonNull(calculadora);
        this.relojColombia = Objects.requireNonNull(relojColombia);
    }

    @Override
    public Mono<CdtAbierto> abrir(SolicitudApertura s) {
        return validarCliente(s.clienteId())
                .then(cuentas.buscarPorIdYCliente(s.cuentaId(), s.clienteId()))
                .switchIfEmpty(error(CodigoError.CUENTA_NO_ENCONTRADA, "cuentaId"))
                .zipWith(tesoreria.ofertaVigente())
                .flatMap(t -> {
                    Cuenta cuenta = t.getT1();
                    OfertaVigente oferta = t.getT2();
                    validarReglas(s, cuenta, oferta);
                    LocalDate hoy = LocalDate.now(relojColombia);
                    // Se liquida con la tasa ACEPTADA: coincide peso a peso con lo que el cliente vio.
                    Liquidacion liquidacion = calculadora.liquidar(s.monto(), s.plazoDias(), s.tasaEA(), hoy);
                    Cdt cdt = Cdt.abrir(s.clienteId(), s.cuentaId(), s.monto(), s.plazoDias(), s.tasaEA(),
                            liquidacion, relojColombia.instant());
                    return transaccion.ejecutar(debitarYRegistrar(cdt));
                });
    }

    private Mono<Void> validarCliente(String clienteId) {
        return cuentas.existeCliente(clienteId)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(error(CodigoError.CLIENTE_NO_ENCONTRADO, null))
                .then();
    }

    private void validarReglas(SolicitudApertura s, Cuenta cuenta, OfertaVigente oferta) {
        if (!cuenta.puedeFondearCdt()) {
            throw new ErrorDeNegocio(CodigoError.CUENTA_NO_HABILITADA, "cuentaId");
        }
        PlazoOfrecido plazo = oferta.plazo(s.plazoDias())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.PLAZO_NO_OFRECIDO, "plazoDias"));
        if (plazo.tasaEA().compareTo(s.tasaEA()) < 0) {
            throw new TasaActualizadaException(plazo.tasaEA());
        }
        if (s.monto() < oferta.montoMinimo()) {
            throw new ErrorDeNegocio(CodigoError.MONTO_INFERIOR_AL_MINIMO, "monto");
        }
        cuenta.validarFondeo(s.monto());
    }

    /** El débito condicional es la verdadera garantía contra el saldo negativo; la validación previa es solo UX. */
    private Mono<CdtAbierto> debitarYRegistrar(Cdt cdt) {
        return cuentas.debitar(cdt.cuentaId(), cdt.clienteId(), cdt.monto())
                .switchIfEmpty(error(CodigoError.SALDO_INSUFICIENTE, "monto"))
                .flatMap(cuenta -> cdts.registrar(cdt).map(registrado -> new CdtAbierto(registrado, cuenta)));
    }

    private static <T> Mono<T> error(CodigoError codigo, String campo) {
        return Mono.error(() -> new ErrorDeNegocio(codigo, campo));
    }
}
