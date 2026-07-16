package com.ledgercore.common.event;

/**
 * Stable string identifiers for domain event types carried in the
 * {@link EventEnvelope#eventType()}. Consumers switch on these values.
 */
public final class EventType {

    public static final String TRANSFER_INITIATED = "TransferInitiated";
    public static final String AMOUNT_DEBITED = "AmountDebited";
    public static final String AMOUNT_CREDITED = "AmountCredited";
    public static final String TRANSFER_COMPLETED = "TransferCompleted";
    public static final String TRANSFER_FAILED = "TransferFailed";
    public static final String TRANSFER_REVERSED = "TransferReversed";

    private EventType() {
    }
}
