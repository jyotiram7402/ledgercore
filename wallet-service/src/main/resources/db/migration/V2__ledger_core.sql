-- ============================================================================
-- V2: double-entry ledger core (single-node / pre-Kafka safety net)
--
--   * transaction     — one row per money-moving operation
--   * ledger_entry    — append-only, immutable, balanced double-entry postings
--   * idempotency_key — dedup store making every money operation idempotent
--
-- Sign convention: a CREDIT entry increases an account balance, a DEBIT entry
-- decreases it. Per transaction, SUM(DEBIT amounts) == SUM(CREDIT amounts).
-- The system is closed, so SUM(all account balances) == 0 at all times.
-- ============================================================================

CREATE TABLE transaction (
    id           UUID         NOT NULL,
    reference    VARCHAR(255),                       -- client idempotency key (unique when present)
    memo         VARCHAR(255),                       -- optional free-text business reference (not unique)
    type         VARCHAR(16)  NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_transaction PRIMARY KEY (id),
    CONSTRAINT ck_transaction_type CHECK (type IN ('TRANSFER', 'DEPOSIT', 'WITHDRAWAL', 'REVERSAL')),
    CONSTRAINT ck_transaction_status CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED', 'REVERSED'))
);

CREATE UNIQUE INDEX ux_transaction_reference ON transaction (reference) WHERE reference IS NOT NULL;

-- Append-only ledger. No UPDATE/DELETE is ever issued against this table;
-- corrections happen through new REVERSAL entries.
CREATE TABLE ledger_entry (
    id             UUID         NOT NULL,
    transaction_id UUID         NOT NULL,
    account_id     UUID         NOT NULL,
    direction      VARCHAR(6)   NOT NULL,
    amount_minor   BIGINT       NOT NULL,
    currency       VARCHAR(3)   NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_ledger_entry PRIMARY KEY (id),
    CONSTRAINT fk_ledger_entry_transaction FOREIGN KEY (transaction_id) REFERENCES transaction (id),
    CONSTRAINT fk_ledger_entry_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT ck_ledger_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    -- Amounts are always positive; direction carries the sign.
    CONSTRAINT ck_ledger_amount_positive CHECK (amount_minor > 0)
);

CREATE INDEX ix_ledger_entry_account ON ledger_entry (account_id, created_at);
CREATE INDEX ix_ledger_entry_transaction ON ledger_entry (transaction_id);

CREATE TABLE idempotency_key (
    id            UUID         NOT NULL,
    idem_key      VARCHAR(255) NOT NULL,
    request_hash  VARCHAR(128) NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    response      TEXT,
    created_at    TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_idempotency_key PRIMARY KEY (id),
    CONSTRAINT ck_idempotency_status CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))
);

-- The dedup guarantee: at most one row per key. A concurrent second request
-- with the same key fails this constraint and is rejected/replayed.
CREATE UNIQUE INDEX ux_idempotency_key ON idempotency_key (idem_key);
