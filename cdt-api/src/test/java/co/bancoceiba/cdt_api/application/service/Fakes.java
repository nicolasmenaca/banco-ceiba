package co.bancoceiba.cdt_api.application.service;

import co.bancoceiba.cdt_api.application.port.out.CdtRepositoryPort;
import co.bancoceiba.cdt_api.application.port.out.CuentaRepositoryPort;
import co.bancoceiba.cdt_api.application.port.out.ParametrosTesoreriaPort;
import co.bancoceiba.cdt_api.application.port.out.TransaccionPort;
import co.bancoceiba.cdt_api.domain.model.Cdt;
import co.bancoceiba.cdt_api.domain.model.Cuenta;
import co.bancoceiba.cdt_api.domain.model.EstadoCuenta;
import co.bancoceiba.cdt_api.domain.model.OfertaVigente;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Adaptadores en memoria para probar los casos de uso sin Spring ni base de datos. */
final class Fakes {

    private Fakes() {
    }

    static final class CuentasEnMemoria implements CuentaRepositoryPort {
        final Map<UUID, Cuenta> cuentas = new ConcurrentHashMap<>();
        /** Simula que otra apertura simultánea vació la cuenta entre la validación y el débito. */
        boolean perderCarreraDeDebito;

        CuentasEnMemoria con(Cuenta... lista) {
            for (Cuenta c : lista) {
                cuentas.put(c.id(), c);
            }
            return this;
        }

        @Override
        public Mono<Boolean> existeCliente(String clienteId) {
            return Mono.fromSupplier(() -> cuentas.values().stream().anyMatch(c -> c.clienteId().equals(clienteId)));
        }

        @Override
        public Flux<Cuenta> buscarPorCliente(String clienteId) {
            return Flux.fromStream(() -> cuentas.values().stream().filter(c -> c.clienteId().equals(clienteId)));
        }

        @Override
        public Mono<Cuenta> buscarPorIdYCliente(UUID cuentaId, String clienteId) {
            return Mono.justOrEmpty(cuentas.get(cuentaId)).filter(c -> c.clienteId().equals(clienteId));
        }

        @Override
        public Mono<Cuenta> debitar(UUID cuentaId, String clienteId, long monto) {
            // Igual que el UPDATE condicional de la base: descuenta solo si se cumplen las condiciones,
            // de forma atómica (synchronized), y si no, no devuelve nada.
            return Mono.fromSupplier(() -> {
                synchronized (cuentas) {
                    Cuenta c = cuentas.get(cuentaId);
                    boolean puedeDebitar = !perderCarreraDeDebito && c != null
                            && c.clienteId().equals(clienteId)
                            && c.estado() == EstadoCuenta.ACTIVA
                            && c.saldoDisponible() >= monto;
                    if (!puedeDebitar) {
                        return null;
                    }
                    Cuenta actualizada = new Cuenta(c.id(), c.clienteId(), c.numero(), c.tipo(), c.estado(),
                            c.saldoDisponible() - monto);
                    cuentas.put(cuentaId, actualizada);
                    return actualizada;
                }
            });
        }

        long saldo(UUID cuentaId) {
            return cuentas.get(cuentaId).saldoDisponible();
        }
    }

    static final class CdtsEnMemoria implements CdtRepositoryPort {
        final List<Cdt> cdts = new CopyOnWriteArrayList<>();

        @Override
        public Flux<Cdt> buscarPorCliente(String clienteId) {
            return Flux.fromStream(() -> cdts.stream().filter(c -> c.clienteId().equals(clienteId)));
        }

        @Override
        public Mono<Cdt> registrar(Cdt cdt) {
            return Mono.fromSupplier(() -> {
                cdts.add(cdt);
                return cdt;
            });
        }
    }

    record TesoreriaFija(OfertaVigente oferta) implements ParametrosTesoreriaPort {
        @Override
        public Mono<OfertaVigente> ofertaVigente() {
            return Mono.just(oferta);
        }
    }

    static final class SinTransaccion implements TransaccionPort {
        @Override
        public <T> Mono<T> ejecutar(Mono<T> operacion) {
            return operacion;
        }
    }
}
