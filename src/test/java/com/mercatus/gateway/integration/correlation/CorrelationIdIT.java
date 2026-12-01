package com.mercatus.gateway.integration.correlation;

import static org.assertj.core.api.Assertions.assertThat;

import com.mercatus.gateway.support.Downstreams;
import com.mercatus.gateway.support.GatewayClient;
import com.mercatus.gateway.support.TestTokens;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CorrelationIdIT {

    private static final String HEADER = "X-Correlation-Id";

    @DynamicPropertySource
    static void downstreams(DynamicPropertyRegistry registry) {
        Downstreams.register(registry);
        TestTokens.register(registry);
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
    void generatesAnIdAndSendsTheSameToServiceAndClient() {
        String returned = client.get().uri("/api/v1/orders/1").exchange()
                .expectStatus().isOk()
                .returnResult(String.class).getResponseHeaders().getFirst(HEADER);

        assertThat(UUID.fromString(returned)).isNotNull();
        assertThat(Downstreams.ORDER.last().correlationId()).isEqualTo(returned);
    }

    @Test
    void keepsAValidIncomingId() {
        client.get().uri("/api/v1/orders/1").header(HEADER, "checkout-42").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HEADER, "checkout-42");

        assertThat(Downstreams.ORDER.last().correlationId()).isEqualTo("checkout-42");
    }

    @Test
    void replacesAnInvalidIncomingId() {
        String returned = client.get().uri("/api/v1/orders/1").header(HEADER, "bad id;drop").exchange()
                .expectStatus().isOk()
                .returnResult(String.class).getResponseHeaders().getFirst(HEADER);

        assertThat(UUID.fromString(returned)).isNotNull();
        assertThat(Downstreams.ORDER.last().correlationId()).isEqualTo(returned);
    }

    @Test
    void gatewayErrorsAlsoCarryTheId() {
        client.get().uri("/api/v1/unknown").header(HEADER, "lost-request").exchange()
                .expectStatus().isNotFound()
                .expectHeader().valueEquals(HEADER, "lost-request");
    }

    @Test
    void eachRequestGetsItsOwnId() {
        String first = client.get().uri("/api/v1/orders/1").exchange()
                .returnResult(String.class).getResponseHeaders().getFirst(HEADER);
        String second = client.get().uri("/api/v1/orders/1").exchange()
                .returnResult(String.class).getResponseHeaders().getFirst(HEADER);

        assertThat(first).isNotEqualTo(second);
    }
}
