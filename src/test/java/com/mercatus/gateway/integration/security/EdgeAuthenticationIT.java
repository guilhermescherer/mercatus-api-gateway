package com.mercatus.gateway.integration.security;

import static org.assertj.core.api.Assertions.assertThat;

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
class EdgeAuthenticationIT {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        Downstreams.register(registry);
        TestTokens.register(registry);
    }

    @LocalServerPort
    int port;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        Downstreams.reset();
        client = GatewayClient.anonymous(port);
    }

    @Test
    void missingTokenIs401AtTheEdge() {
        client.get().uri("/api/v1/orders/1").header("X-Correlation-Id", "no-token").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectHeader().valueEquals("X-Correlation-Id", "no-token")
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.detail").isEqualTo("Authentication required")
                .jsonPath("$.instance").isEqualTo("/api/v1/orders/1");

        assertNoServiceWasCalled();
    }

    static Stream<Arguments> rejectedTokens() {
        return Stream.of(
                Arguments.of("malformed", TestTokens.malformed()),
                Arguments.of("unknown key", TestTokens.signedByUnknownKey()),
                Arguments.of("wrong issuer", TestTokens.wrongIssuer()),
                Arguments.of("expired", TestTokens.expired()),
                Arguments.of("no audience", TestTokens.withoutAudience()),
                Arguments.of("internal service token", TestTokens.withAudience("catalog-service", "customer-service")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rejectedTokens")
    void invalidTokenIs401AtTheEdge(String reason, String token) {
        client.post().uri("/api/v1/orders")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(token))
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().value(HttpHeaders.WWW_AUTHENTICATE,
                        value -> assertThat(value).startsWith("Bearer error=\"invalid_token\""))
                .expectBody()
                .jsonPath("$.detail").isEqualTo("Authentication required");

        assertNoServiceWasCalled();
    }

    @Test
    void userTokenIssuedForTheGatewayAndTheServicesIsForwarded() {
        String bearer = TestTokens.bearer(TestTokens.withAudience("api-gateway", "catalog-service",
                "customer-service", "inventory-service", "order-service"));

        client.get().uri("/api/v1/customers/me").header(HttpHeaders.AUTHORIZATION, bearer).exchange()
                .expectStatus().isOk();

        assertThat(Downstreams.CUSTOMER.last().authorization()).isEqualTo(bearer);
    }

    @Test
    void nonBearerSchemeIs401() {
        client.get().uri("/api/v1/customers/me").header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz").exchange()
                .expectStatus().isUnauthorized();

        assertNoServiceWasCalled();
    }

    @Test
    void validTokenIsForwardedUnchanged() {
        String bearer = TestTokens.bearer(TestTokens.customer());

        client.get().uri("/api/v1/customers/me").header(HttpHeaders.AUTHORIZATION, bearer).exchange()
                .expectStatus().isOk();

        assertThat(Downstreams.CUSTOMER.last().authorization()).isEqualTo(bearer);
    }

    @Test
    void gatewayDoesNotJudgeRolesThatIsTheServiceJob() {
        Downstreams.CATALOG.respond(403, "{\"status\":403,\"detail\":\"Access denied\"}");

        client.post().uri("/api/v1/categories")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(TestTokens.withRoles()))
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                .exchange()
                .expectStatus().isForbidden();

        assertThat(Downstreams.CATALOG.received()).hasSize(1);
    }

    @Test
    void healthIsOpen() {
        client.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void unknownPathOutsideTheApiIs404WithoutToken() {
        client.get().uri("/admin").exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    private static void assertNoServiceWasCalled() {
        assertThat(List.of(Downstreams.CATALOG, Downstreams.CUSTOMER, Downstreams.INVENTORY, Downstreams.ORDER))
                .allSatisfy(stub -> assertThat(stub.received()).isEmpty());
    }
}
