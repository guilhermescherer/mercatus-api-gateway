package com.mercatus.gateway.support;

import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

public final class GatewayClient {

    private GatewayClient() {
    }

    public static WebTestClient anonymous(int port) {
        return WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10)).build();
    }

    public static WebTestClient authenticated(int port) {
        return anonymous(port).mutate()
                .defaultHeader(HttpHeaders.AUTHORIZATION, TestTokens.bearer(TestTokens.customer()))
                .build();
    }
}
