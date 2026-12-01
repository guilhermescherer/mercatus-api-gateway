package com.mercatus.gateway.web;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

@Component
public class AccessLog {

    private static final Logger log = LoggerFactory.getLogger(AccessLog.class);

    public void record(ServerWebExchange exchange, String correlationId, long startedAt) {
        HttpStatusCode status = exchange.getResponse().getStatusCode();
        long durationMs = Duration.ofNanos(System.nanoTime() - startedAt).toMillis();
        String method = exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getPath().value();
        int statusCode = status == null ? 200 : status.value();

        log.atInfo()
                .addKeyValue("correlationId", correlationId)
                .addKeyValue("http.request.method", method)
                .addKeyValue("url.path", path)
                .addKeyValue("http.response.status_code", statusCode)
                .addKeyValue("event.duration_ms", durationMs)
                .log("{} {} -> {} in {} ms", method, path, statusCode, durationMs);
    }
}
