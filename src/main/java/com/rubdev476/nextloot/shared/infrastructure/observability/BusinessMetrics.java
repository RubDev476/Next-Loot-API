package com.rubdev476.nextloot.shared.infrastructure.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Observability facade encapsulating custom business and security Micrometer counters
 * exposed through {@code /actuator/metrics} and {@code /actuator/prometheus}.
 * Centralizes metric naming so domain/application modules stay decoupled from Micrometer APIs
 * (Facade pattern).
 */
@Component
public class BusinessMetrics {

    /** Total number of hardware/gaming listings published in the marketplace. */
    private final Counter productsCreatedCounter;

    /** Total number of atomic product purchases completed. */
    private final Counter productsPurchasedCounter;

    /** Total number of BOLA/IDOR ownership violations blocked by domain guards. */
    private final Counter bolaBlockedCounter;

    /** Total number of stolen refresh-token reuse attempts detected and revoked. */
    private final Counter refreshReuseDetectedCounter;

    /**
     * Pre-registers all NextLoot business and security counters in the Micrometer registry
     * so Prometheus scrapers see zero-initialized series immediately after startup.
     *
     * @param meterRegistry Spring Boot auto-configured Micrometer {@link MeterRegistry}.
     */
    public BusinessMetrics(MeterRegistry meterRegistry) {
        this.productsCreatedCounter = Counter.builder("nextloot.products.created")
                .description("Total number of marketplace products created")
                .register(meterRegistry);

        this.productsPurchasedCounter = Counter.builder("nextloot.products.purchased")
                .description("Total number of marketplace products atomically purchased")
                .register(meterRegistry);

        this.bolaBlockedCounter = Counter.builder("nextloot.security.bola.blocked")
                .description("Total number of BOLA/IDOR ownership violations blocked")
                .register(meterRegistry);

        this.refreshReuseDetectedCounter = Counter.builder("nextloot.auth.refresh.reuse")
                .description("Total number of refresh token reuse attacks detected")
                .register(meterRegistry);
    }

    /** Increments the created-products business counter by one. */
    public void recordProductCreated() {
        productsCreatedCounter.increment();
    }

    /** Increments the purchased-products business counter by one. */
    public void recordProductPurchased() {
        productsPurchasedCounter.increment();
    }

    /** Increments the blocked BOLA/IDOR security counter by one. */
    public void recordBolaBlocked() {
        bolaBlockedCounter.increment();
    }

    /** Increments the refresh-token reuse detection security counter by one. */
    public void recordRefreshTokenReuse() {
        refreshReuseDetectedCounter.increment();
    }
}
