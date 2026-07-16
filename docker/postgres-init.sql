-- Creates the second database so wallet-service and ledger-service each own one
-- (database-per-service). The primary "ledgercore" DB is created by POSTGRES_DB.
CREATE DATABASE ledgercore_ledger;
