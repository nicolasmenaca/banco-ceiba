package co.bancoceiba.cdt_api.application.service;

import co.bancoceiba.cdt_api.application.port.in.ConsultarCdtsUseCase;
import co.bancoceiba.cdt_api.application.port.out.CdtRepositoryPort;
import co.bancoceiba.cdt_api.application.port.out.CuentaRepositoryPort;
import co.bancoceiba.cdt_api.application.port.out.ParametrosTesoreriaPort;
import co.bancoceiba.cdt_api.domain.exception.CodigoError;
import co.bancoceiba.cdt_api.domain.exception.ErrorDeNegocio;
import co.bancoceiba.cdt_api.domain.model.Cuenta;
import co.bancoceiba.cdt_api.domain.model.OfertaVigente;
import co.bancoceiba.cdt_api.domain.service.CalculadoraLiquidacion;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import co.bancoceiba.cdt_api.domain.model.Cdt;

/**
 * Solo lee de la base y de la configuración: NO consulta el core. En la v1, consultar el saldo en el
 * core en cada GET fue un amplificador del incidente (líneas 11 a 14 del registro).
 */
public class ConsultarCdtsService implements ConsultarCdtsUseCase {

    private final CuentaRepositoryPort cuentas;
    private final CdtRepositoryPort cdts;
    private final ParametrosTesoreriaPort tesoreria;
    private final CalculadoraLiquidacion calculadora;
    private final Clock relojColombia;

    public ConsultarCdtsService(CuentaRepositoryPort cuentas, CdtRepositoryPort cdts,
                                ParametrosTesoreriaPort tesoreria, CalculadoraLiquidacion calculadora,
                                Clock relojColombia) {
        this.cuentas = Objects.requireNonNull(cuentas);
        this.cdts = Objects.requireNonNull(cdts);
        this.tesoreria = Objects.requireNonNull(tesoreria);
        this.calculadora = Objects.requireNonNull(calculadora);
        this.relojColombia = Objects.requireNonNull(relojColombia);
    }

    @Override
    public Mono<ResumenCliente> consultar(String clienteId) {
        return cuentas.existeCliente(clienteId)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(new ErrorDeNegocio(CodigoError.CLIENTE_NO_ENCONTRADO, null)))
                .flatMap(existe -> Mono.zip(
                        cuentas.buscarPorCliente(clienteId).collectList(),
                        tesoreria.ofertaVigente().map(this::ofertaParaHoy),
                        cdts.buscarPorCliente(clienteId).collectList()))
                .map(t -> armarResumen(t.getT1(), t.getT2(), t.getT3()));
    }

    private ResumenCliente armarResumen(List<Cuenta> todas, OfertaDelDia oferta, List<Cdt> lista) {
        Map<UUID, String> enmascaradas = todas.stream()
                .collect(Collectors.toMap(Cuenta::id, Cuenta::numeroEnmascarado));
        List<Cuenta> habilitadas = todas.stream().filter(Cuenta::puedeFondearCdt).toList();
        List<CdtConCuenta> cdtsConCuenta = lista.stream()
                .map(c -> new CdtConCuenta(c, enmascaradas.getOrDefault(c.cuentaId(), "••••")))
                .toList();
        return new ResumenCliente(habilitadas, oferta, cdtsConCuenta);
    }

    private OfertaDelDia ofertaParaHoy(OfertaVigente oferta) {
        LocalDate hoy = LocalDate.now(relojColombia);
        var plazos = oferta.plazos().stream()
                .map(p -> new PlazoConVencimiento(
                        p.dias(),
                        p.tasaEA(),
                        calculadora.vencimiento(hoy, p.dias()),
                        calculadora.diasReales(hoy, p.dias())))
                .toList();
        return new OfertaDelDia(oferta.montoMinimo(), calculadora.porcentajeRetencion(),
                oferta.publicadaEn(), plazos);
    }
}
