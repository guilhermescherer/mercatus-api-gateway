package com.mercatus.gateway.integration.routing;

import static org.assertj.core.api.Assertions.assertThat;

import com.mercatus.gateway.support.DownstreamStub;
import com.mercatus.gateway.support.Downstreams;
import com.mercatus.gateway.support.GatewayClient;
import com.mercatus.gateway.support.TestTokens;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RoutingIT {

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

    static Stream<Arguments> routes() {
        return Stream.of(
                Arguments.of("/api/v1/categories", Downstreams.CATALOG),
                Arguments.of("/api/v1/categories/123", Downstreams.CATALOG),
                Arguments.of("/api/v1/products/1/skus/2/price-history", Downstreams.CATALOG),
                Arguments.of("/api/v1/skus", Downstreams.CATALOG),
                Arguments.of("/api/v1/customers", Downstreams.CUSTOMER),
                Arguments.of("/api/v1/customers/me", Downstreams.CUSTOMER),
                Arguments.of("/api/v1/customers/1/addresses/2/default", Downstreams.CUSTOMER),
                Arguments.of("/api/v1/stock/SKU-1", Downstreams.INVENTORY),
                Arguments.of("/api/v1/reservations/1/confirm", Downstreams.INVENTORY),
                Arguments.of("/api/v1/orders", Downstreams.ORDER),
                Arguments.of("/api/v1/orders/1/cancel", Downstreams.ORDER));
    }

    @ParameterizedTest
    @MethodSource("routes")
    void eachResourceReachesItsServiceWithTheSamePath(String path, DownstreamStub expected) {
        client.get().uri(path).exchange().expectStatus().isOk();

        assertThat(expected.last().path()).isEqualTo(path);
        assertThat(others(expected)).allSatisfy(stub -> assertThat(stub.received()).isEmpty());
    }

    @Test
    void colonActionsReachTheCustomerService() {
        client.post().uri("/api/v1/customers/1:deactivate").exchange().expectStatus().isOk();

        assertThat(Downstreams.CUSTOMER.last().path()).isEqualTo("/api/v1/customers/1:deactivate");
    }

    @Test
    void forwardsMethodQueryBodyAndAuthorization() {
        String token = TestTokens.bearer(TestTokens.operator());
        client.post().uri("/api/v1/orders?dryRun=true&page=2")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"customerId\":\"c-1\"}")
                .exchange()
                .expectStatus().isOk();

        DownstreamStub.Received received = Downstreams.ORDER.last();
        assertThat(received.method()).isEqualTo("POST");
        assertThat(received.query()).isEqualTo("dryRun=true&page=2");
        assertThat(received.body()).isEqualTo("{\"customerId\":\"c-1\"}");
        assertThat(received.authorization()).isEqualTo(token);
    }

    @Test
    void returnsTheServiceStatusAndBodyUnchanged() {
        String problem = "{\"status\":409,\"detail\":\"Customer already registered\"}";
        Downstreams.CUSTOMER.respond(409, problem);

        client.post().uri("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody(String.class).isEqualTo(problem);
    }

    @Test
    void unknownPathIs404ProblemWithoutCallingAnyService() {
        client.get().uri("/api/v1/unknown").exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(404)
                .jsonPath("$.detail").isEqualTo("Resource not found")
                .jsonPath("$.instance").isEqualTo("/api/v1/unknown");

        assertThat(List.of(Downstreams.CATALOG, Downstreams.CUSTOMER, Downstreams.INVENTORY, Downstreams.ORDER))
                .allSatisfy(stub -> assertThat(stub.received()).isEmpty());
    }

    @Test
    void prefixWithoutSeparatorIsNotRouted() {
        client.get().uri("/api/v1/ordersx").exchange().expectStatus().isNotFound();

        assertThat(Downstreams.ORDER.received()).isEmpty();
    }

    private static List<DownstreamStub> others(DownstreamStub expected) {
        return Stream.of(Downstreams.CATALOG, Downstreams.CUSTOMER, Downstreams.INVENTORY, Downstreams.ORDER)
                .filter(stub -> stub != expected)
                .toList();
    }
}
