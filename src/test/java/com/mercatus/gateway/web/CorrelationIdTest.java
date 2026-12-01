package com.mercatus.gateway.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CorrelationIdTest {

    @Test
    void keepsValidIncomingId() {
        assertThat(CorrelationId.resolve("checkout-42")).isEqualTo("checkout-42");
    }

    @Test
    void keepsUuid() {
        String id = UUID.randomUUID().toString();

        assertThat(CorrelationId.resolve(id)).isEqualTo(id);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "has space", "line\nbreak", "<script>", "a;b"})
    void generatesWhenMissingOrInvalid(String incoming) {
        String resolved = CorrelationId.resolve(incoming);

        assertThat(resolved).isNotEqualTo(incoming);
        assertThat(UUID.fromString(resolved)).isNotNull();
    }

    @Test
    void generatesWhenTooLong() {
        String tooLong = "a".repeat(65);

        assertThat(CorrelationId.resolve("a".repeat(64))).hasSize(64);
        assertThat(CorrelationId.resolve(tooLong)).isNotEqualTo(tooLong);
    }
}
