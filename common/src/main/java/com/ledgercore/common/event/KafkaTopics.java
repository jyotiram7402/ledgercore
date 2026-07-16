package com.ledgercore.common.event;

/**
 * Kafka topic names shared between producers (wallet-service outbox relay) and
 * consumers (ledger-service).
 *
 * <p>All transaction domain events flow through a single ordered topic keyed by
 * account id, so every event for a given account lands on the same partition
 * (per-account ordering). The dead-letter topic follows Spring Kafka's default
 * "{@code <topic>.DLT}" naming convention.
 */
public final class KafkaTopics {

    /** All transaction domain events (envelope-wrapped), keyed by account id. */
    public static final String TRANSACTIONS = "ledgercore.transactions";

    /** Dead-letter topic for transaction events that fail processing repeatedly. */
    public static final String TRANSACTIONS_DLT = "ledgercore.transactions.DLT";

    private KafkaTopics() {
    }
}
