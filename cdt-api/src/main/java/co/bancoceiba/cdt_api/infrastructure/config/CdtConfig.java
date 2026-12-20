package co.bancoceiba.cdt_api.infrastructure.config;

import co.bancoceiba.cdt_api.application.port.in.AbrirCdtUseCase;
import co.bancoceiba.cdt_api.application.port.in.ConsultarCdtsUseCase;
import co.bancoceiba.cdt_api.application.port.out.CdtRepositoryPort;
import co.bancoceiba.cdt_api.application.port.out.CuentaRepositoryPort;
import co.bancoceiba.cdt_api.application.port.out.ParametrosTesoreriaPort;
import co.bancoceiba.cdt_api.application.port.out.TransaccionPort;
import co.bancoceiba.cdt_api.application.service.AbrirCdtService;
import co.bancoceiba.cdt_api.application.service.ConsultarCdtsService;
import co.bancoceiba.cdt_api.domain.service.CalculadoraLiquidacion;
import co.bancoceiba.cdt_api.domain.service.CalendarioHabil;
import co.bancoceiba.cdt_api.infrastructure.adapter.out.persistence.CdtR2dbcAdapter;
import co.bancoceiba.cdt_api.infrastructure.adapter.out.persistence.CuentaR2dbcAdapter;
import co.bancoceiba.cdt_api.infrastructure.adapter.out.persistence.TransaccionR2dbcAdapter;
import co.bancoceiba.cdt_api.infrastructure.adapter.out.tesoreria.TesoreriaConfigAdapter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;

import java.time.Clock;

/**
 * Único lugar donde se conoce cómo se arma el hexágono: el dominio y los casos de uso no tienen
 * anotaciones de Spring; aquí se les inyectan los adaptadores.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TesoreriaProperties.class)
public class CdtConfig {

    /** Reloj con la zona de Colombia: LocalDate.now(reloj) da la fecha colombiana; instant() sigue en UTC. */
    @Bean
    Clock relojColombia(TesoreriaProperties props) {
        return Clock.system(props.zonaHoraria());
    }

    @Bean
    CalculadoraLiquidacion calculadoraLiquidacion(TesoreriaProperties props) {
        return new CalculadoraLiquidacion(new CalendarioHabil(props.festivos()), props.porcentajeRetencion());
    }

    @Bean
    CuentaRepositoryPort cuentaRepository(DatabaseClient db) {
        return new CuentaR2dbcAdapter(db);
    }

    @Bean
    CdtRepositoryPort cdtRepository(DatabaseClient db) {
        return new CdtR2dbcAdapter(db);
    }

    @Bean
    ParametrosTesoreriaPort parametrosTesoreria(TesoreriaProperties props, Clock reloj) {
        return new TesoreriaConfigAdapter(props, reloj);
    }

    @Bean
    TransaccionPort transaccion(ReactiveTransactionManager txManager) {
        return new TransaccionR2dbcAdapter(TransactionalOperator.create(txManager));
    }

    @Bean
    ConsultarCdtsUseCase consultarCdts(CuentaRepositoryPort cuentas, CdtRepositoryPort cdts,
                                       ParametrosTesoreriaPort tesoreria, CalculadoraLiquidacion calculadora,
                                       Clock reloj) {
        return new ConsultarCdtsService(cuentas, cdts, tesoreria, calculadora, reloj);
    }

    @Bean
    AbrirCdtUseCase abrirCdt(CuentaRepositoryPort cuentas, CdtRepositoryPort cdts,
                             ParametrosTesoreriaPort tesoreria, TransaccionPort transaccion,
                             CalculadoraLiquidacion calculadora, Clock reloj) {
        return new AbrirCdtService(cuentas, cdts, tesoreria, transaccion, calculadora, reloj);
    }
}
