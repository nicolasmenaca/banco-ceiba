package co.bancoceiba.cdt_api.infrastructure.adapter.in.web;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * "Nada del cliente se guarda en el almacenamiento del navegador": la caché HTTP del navegador
 * también es almacenamiento. Las respuestas de la API (saldos, CDT) no se guardan en disco.
 */
@Component
public class SinCacheWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (exchange.getRequest().getPath().value().startsWith("/api/")) {
            HttpHeaders headers = exchange.getResponse().getHeaders();
            headers.setCacheControl("no-store");
            headers.setPragma("no-cache");
        }
        return chain.filter(exchange);
    }
}
