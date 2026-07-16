-- ============================================================================
-- ledger-service schema (its OWN database — database-per-service).
--
--   * ledger_entry    — append-only, immutable double-entry postings, built by
--                       consuming transaction events. This is the authoritative,
--                       independently-reconcilable ledger.
--   * processed_event — consumer idempotency: an event id processed once is
--                       never applied again (handles at-least-once redelivery).
-- ============================================================================

CREATE TABLE ledger_entry (
    id             UUID         NOT NULL,
    transaction_id UUID         NOT NULL,
    account_id     UUID         NOT NULL,
    direction      VARCHAR(6)   NOT NULL,
    amount_minor   BIGINT       NOT NULL,
    currency       VARCHAR(3)   NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_ledger_entry PRIMARY KEY (id),
    CONSTRAINT ck_ledger_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ck_ledger_amount_positive CHECK (amount_minor > 0)
);

-- Second idempotency guard: a (transaction, account, direction) posting can
-- exist at most once, even if the same event were somehow applied twice.
CREATE UNIQUE INDEX ux_ledger_entry_posting
    ON ledger_entry (transaction_id, account_id, direction);

CREATE INDEX ix_ledger_entry_account ON ledger_entry (account_id, created_at);

CREATE TABLE processed_event (
    event_id     UUID         NOT NULL,
    event_type   VARCHAR(64)  NOT NULL,
    processed_at TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_processed_event PRIMARY KEY (event_id)
);
