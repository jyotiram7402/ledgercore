package com.ledgercore.wallet.integration;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for integration tests that run against a <b>real</b> PostgreSQL via
 * Testcontainers (not H2, not mocks) — so pessimistic {@code SELECT ... FOR
 * UPDATE} locking, {@code ON CONFLICT}, and CHECK constraints behave exactly as
 * in production. A single container is shared across all IT classes (started
 * once, reused; Ryuk tears it down at JVM exit).
 *
 * <p>Requires Docker on the machine running the tests. The project author does
 * not run these locally (zero-local-build); they are deliverables for reviewers
 * and CI.
 */
@SpringBootTest
public abstract class AbstractPostgresIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // Enough connections that concurrent test threads don't starve while
        // waiting on row locks.
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "16");
        // These tests exercise the outbox at the DB level; the Kafka relay is not
        // needed (and no broker is running), so keep it switched off.
        registry.add("ledgercore.outbox.relay-enabled", () -> "false");
    }
}
