-- ============================================================================
-- V3: transactional outbox
-- Written atomically with the state change it describes; a relay publishes NEW
-- rows to Kafka in id order and marks them PUBLISHED.
-- ============================================================================

CREATE TABLE outbox (
    id             UUID         NOT NULL,
    aggregate_type VARCHAR(64)  NOT NULL,
    aggregate_id   VARCHAR(64)  NOT NULL,     -- Kafka key (account id) for per-account ordering
    event_type     VARCHAR(64)  NOT NULL,
    topic          VARCHAR(128) NOT NULL,
    payload        TEXT         NOT NULL,     -- EventEnvelope JSON
    status         VARCHAR(16)  NOT NULL,
    attempts       INTEGER      NOT NULL DEFAULT 0,
    last_error     TEXT,
    created_at     TIMESTAMPTZ  NOT NULL,
    published_at   TIMESTAMPTZ,

    CONSTRAINT pk_outbox PRIMARY KEY (id),
    CONSTRAINT ck_outbox_status CHECK (status IN ('NEW', 'PUBLISHED'))
);

-- The relay polls unpublished rows in insertion order; this index keeps that
-- scan cheap as published rows accumulate.
CREATE INDEX ix_outbox_unpublished ON outbox (created_at) WHERE status = 'NEW';
