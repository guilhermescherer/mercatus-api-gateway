package com.mercatus.gateway.config;

import com.mercatus.gateway.web.ProblemWriter;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.WebFilterExchange;
import org.springframework.security.web.server.authentication.ServerAuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class SecurityProblemHandler implements ServerAuthenticationEntryPoint, ServerAuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(SecurityProblemHandler.class);

    static final String AUTHENTICATION_REQUIRED = "Authentication required";
    static final String IDENTITY_PROVIDER_UNAVAILABLE = "Identity provider unavailable";

    private final ProblemWriter problems;

    public SecurityProblemHandler(ProblemWriter problems) {
        this.problems = problems;
    }

    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException exception) {
        exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, wwwAuthenticate(exception));
        return problems.write(exchange, HttpStatus.UNAUTHORIZED, AUTHENTICATION_REQUIRED);
    }

    @Override
    public Mono<Void> onAuthenticationFailure(WebFilterExchange filterExchange, AuthenticationException exception) {
        ServerWebExchange exchange = filterExchange.getExchange();
        if (exception instanceof AuthenticationServiceException) {
            log.warn("Token validation unavailable: {}", exception.getMessage());
            return problems.write(exchange, HttpStatus.SERVICE_UNAVAILABLE, IDENTITY_PROVIDER_UNAVAILABLE);
        }
        return commence(exchange, exception);
    }

    private static String wwwAuthenticate(AuthenticationException exception) {
        if (!(exception instanceof OAuth2AuthenticationException oauth2)) {
            return "Bearer";
        }
        OAuth2Error error = oauth2.getError();
        List<String> parameters = new ArrayList<>();
        parameters.add("error=\"" + error.getErrorCode() + "\"");
        if (error.getDescription() != null) {
            parameters.add("error_description=\"" + error.getDescription().replace("\"", "'") + "\"");
        }
        return "Bearer " + String.join(", ", parameters);
    }
}
