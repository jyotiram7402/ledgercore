-- ============================================================================
-- V1: wallet-service schema
-- Owns the account/wallet table and its materialized balance.
-- Balances are stored as integer minor units (BIGINT) — never floating point.
-- ============================================================================

CREATE TABLE account (
    id            UUID         NOT NULL,
    owner_id      VARCHAR(255) NOT NULL,
    currency      VARCHAR(3)   NOT NULL,
    type          VARCHAR(16)  NOT NULL,
    balance_minor BIGINT       NOT NULL DEFAULT 0,
    version       BIGINT       NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_account PRIMARY KEY (id),
    CONSTRAINT ck_account_type CHECK (type IN ('USER', 'SYSTEM', 'LIABILITY')),
    -- Defense-in-depth against negative balances for non-overdraft account types.
    -- SYSTEM/LIABILITY accounts are allowed to carry a negative balance because
    -- they represent the platform's own counterparty position.
    CONSTRAINT ck_account_non_negative CHECK (type <> 'USER' OR balance_minor >= 0)
);

-- A given owner holds at most one wallet per (currency, type).
CREATE UNIQUE INDEX ux_account_owner_currency_type
    ON account (owner_id, currency, type);

-- Support lookups by owner.
CREATE INDEX ix_account_owner ON account (owner_id);
