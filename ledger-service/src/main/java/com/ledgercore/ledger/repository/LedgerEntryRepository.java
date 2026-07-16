package com.ledgercore.ledger.repository;

import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.ledger.domain.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    List<LedgerEntry> findByTransactionIdOrderByCreatedAt(UUID transactionId);

    List<LedgerEntry> findByAccountIdOrderByCreatedAtDesc(UUID accountId);

    @Query("select coalesce(sum(l.amountMinor), 0) from LedgerEntry l where l.direction = :direction")
    long sumByDirection(@Param("direction") LedgerDirection direction);

    /**
     * Transaction ids whose postings do not net to zero (debits != credits).
     * Must always be empty in a correct ledger.
     */
    @Query("""
            select l.transactionId from LedgerEntry l
             group by l.transactionId
            having coalesce(sum(case when l.direction = com.ledgercore.common.domain.LedgerDirection.CREDIT
                                     then l.amountMinor else -l.amountMinor end), 0) <> 0
            """)
    List<UUID> findUnbalancedTransactionIds();
}
