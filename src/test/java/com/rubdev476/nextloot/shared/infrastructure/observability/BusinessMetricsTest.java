package com.rubdev476.nextloot.shared.infrastructure.observability;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessMetricsTest {

    @Test
    void counters_incrementExpectedMicrometerSeries_whenRecorded() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        BusinessMetrics metrics = new BusinessMetrics(registry);

        metrics.recordProductCreated();
        metrics.recordProductPurchased();
        metrics.recordBolaBlocked();
        metrics.recordRefreshTokenReuse();

        assertThat(registry.get("nextloot.products.created").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("nextloot.products.purchased").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("nextloot.security.bola.blocked").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("nextloot.auth.refresh.reuse").counter().count()).isEqualTo(1.0);
    }
}
