package com.ledgercore.wallet.repository;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.wallet.domain.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    boolean existsByOwnerIdAndCurrencyAndType(String ownerId, String currency, AccountType type);

    Optional<Account> findByOwnerIdAndCurrencyAndType(String ownerId, String currency, AccountType type);

    /**
     * Primary concurrency-control strategy: acquire a pessimistic write lock
     * ({@code SELECT ... FOR UPDATE}) on the account row. Callers lock accounts
     * in a deterministic (sorted) order to avoid deadlocks.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Defense-in-depth atomic debit for accounts that must not go negative
     * (USER wallets): the {@code balance_minor >= :amount} predicate makes the
     * check-and-decrement a single atomic statement. Returns the number of rows
     * updated — the caller asserts it equals 1, otherwise there were
     * insufficient funds.
     */
    @Modifying
    @Query("""
            update Account a
               set a.balanceMinor = a.balanceMinor - :amount,
                   a.version = a.version + 1,
                   a.updatedAt = :now
             where a.id = :id
               and a.balanceMinor >= :amount
            """)
    int debitIfSufficient(@Param("id") UUID id, @Param("amount") long amount, @Param("now") Instant now);

    /**
     * Unconditional debit for SYSTEM/LIABILITY accounts, which are permitted to
     * carry a negative balance (they are the platform's own counterparty).
     */
    @Modifying
    @Query("""
            update Account a
               set a.balanceMinor = a.balanceMinor - :amount,
                   a.version = a.version + 1,
                   a.updatedAt = :now
             where a.id = :id
            """)
    int debitUnchecked(@Param("id") UUID id, @Param("amount") long amount, @Param("now") Instant now);

    @Modifying
    @Query("""
            update Account a
               set a.balanceMinor = a.balanceMinor + :amount,
                   a.version = a.version + 1,
                   a.updatedAt = :now
             where a.id = :id
            """)
    int credit(@Param("id") UUID id, @Param("amount") long amount, @Param("now") Instant now);

    /**
     * Idempotently provision a SYSTEM account for a currency without throwing on
     * a concurrent race: {@code ON CONFLICT DO NOTHING} against the unique
     * (owner_id, currency, type) index. The caller then SELECTs the row (its own
     * insert or a concurrent winner's committed row).
     */
    @Modifying
    @Query(value = """
            insert into account (id, owner_id, currency, type, balance_minor, version, created_at, updated_at)
            values (:id, :owner, :currency, 'SYSTEM', 0, 0, :now, :now)
            on conflict (owner_id, currency, type) do nothing
            """, nativeQuery = true)
    int insertSystemAccountIfAbsent(@Param("id") UUID id, @Param("owner") String owner,
                                    @Param("currency") String currency, @Param("now") Instant now);

    // ---- Reconciliation helpers ----

    @Query("select coalesce(sum(a.balanceMinor), 0) from Account a")
    long sumAllBalances();

    /**
     * Accounts whose materialized balance disagrees with the signed sum of their
     * ledger entries. Must always be empty in a correct system.
     */
    @Query("""
            select a.id from Account a
             where a.balanceMinor <> (
                 select coalesce(sum(case when l.direction = com.ledgercore.common.domain.LedgerDirection.CREDIT
                                          then l.amountMinor else -l.amountMinor end), 0)
                   from LedgerEntry l
                  where l.accountId = a.id)
            """)
    List<UUID> findAccountsWithBalanceMismatch();
}
