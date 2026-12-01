package com.mercatus.gateway.integration.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.mercatus.gateway.support.Downstreams;
import com.mercatus.gateway.support.GatewayClient;
import com.mercatus.gateway.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IdentityProviderDownIT {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        Downstreams.register(registry);
        TestTokens.register(registry);
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", TestTokens::unreachableJwkSetUri);
    }

    @LocalServerPort
    int port;

    @BeforeEach
    void setUp() {
        Downstreams.reset();
    }

    @Test
    void keysUnavailableIs503AndNothingIsForwarded() {
        GatewayClient.authenticated(port).get().uri("/api/v1/orders/1").exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.detail").isEqualTo("Identity provider unavailable");

        assertThat(Downstreams.ORDER.received()).isEmpty();
    }

    @Test
    void requestWithoutTokenIsStill401() {
        GatewayClient.anonymous(port).get().uri("/api/v1/orders/1").exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void healthStaysUp() {
        GatewayClient.anonymous(port).get().uri("/actuator/health").exchange()
                .expectStatus().isOk();
    }
}
