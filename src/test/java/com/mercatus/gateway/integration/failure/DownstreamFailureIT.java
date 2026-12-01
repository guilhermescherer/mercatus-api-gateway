package com.mercatus.gateway.integration.failure;

import com.mercatus.gateway.support.DownstreamStub;
import com.mercatus.gateway.support.Downstreams;
import com.mercatus.gateway.support.GatewayClient;
import com.mercatus.gateway.support.TestTokens;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DownstreamFailureIT {

    @DynamicPropertySource
    static void downstreams(DynamicPropertyRegistry registry) {
        Downstreams.register(registry);
        TestTokens.register(registry);
        registry.add("INVENTORY_URL", DownstreamStub::unreachableUrl);
        registry.add("GATEWAY_RESPONSE_TIMEOUT", () -> "500ms");
    }

    @LocalServerPort
    int port;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        Downstreams.reset();
        client = GatewayClient.authenticated(port);
    }

    @Test
    void serviceDownIs503Problem() {
        client.get().uri("/api/v1/stock/SKU-1").exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.detail").isEqualTo("Service unavailable")
                .jsonPath("$.instance").isEqualTo("/api/v1/stock/SKU-1");
    }

    @Test
    void slowServiceIs504Problem() {
        Downstreams.ORDER.delay(Duration.ofSeconds(2));

        client.get().uri("/api/v1/orders/1").exchange()
                .expectStatus().isEqualTo(504)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(504)
                .jsonPath("$.detail").isEqualTo("Service did not respond in time");
    }

    @Test
    void otherServicesKeepWorkingWhileOneIsDown() {
        client.get().uri("/api/v1/stock/SKU-1").exchange().expectStatus().isEqualTo(503);

        client.get().uri("/api/v1/orders/1").exchange().expectStatus().isOk();
    }
}
