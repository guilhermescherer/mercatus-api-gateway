package com.mercatus.gateway.web;

import java.net.ConnectException;
import java.net.UnknownHostException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

@Component
@Order(-2)
public class GatewayErrorHandler implements WebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorHandler.class);

    static final String NOT_FOUND = "Resource not found";
    static final String SERVICE_UNAVAILABLE = "Service unavailable";
    static final String GATEWAY_TIMEOUT = "Service did not respond in time";
    static final String UNEXPECTED = "Unexpected error";

    private final ProblemWriter problems;

    public GatewayErrorHandler(ProblemWriter problems) {
        this.problems = problems;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(error);
        }

        HttpStatusCode status = statusFor(error);
        if (status.is5xxServerError()) {
            String correlationId = exchange.getAttribute(CorrelationId.ATTRIBUTE);
            log.atWarn()
                    .addKeyValue("correlationId", correlationId)
                    .log("Request to {} failed with {}: {}", exchange.getRequest().getPath().value(),
                            status.value(), rootMessage(error));
        }
        return problems.write(exchange, status, detailFor(status));
    }

    private static HttpStatusCode statusFor(Throwable error) {
        if (causedBy(error, ConnectException.class) || causedBy(error, UnknownHostException.class)) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        if (error instanceof ResponseStatusException statusError) {
            return statusError.getStatusCode();
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private static String detailFor(HttpStatusCode status) {
        HttpStatus known = HttpStatus.resolve(status.value());
        return switch (status.value()) {
            case 404 -> NOT_FOUND;
            case 503 -> SERVICE_UNAVAILABLE;
            case 504 -> GATEWAY_TIMEOUT;
            case 500 -> UNEXPECTED;
            default -> known == null ? UNEXPECTED : known.getReasonPhrase();
        };
    }

    private static boolean causedBy(Throwable error, Class<? extends Throwable> type) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                return true;
            }
        }
        return false;
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage();
    }
}
