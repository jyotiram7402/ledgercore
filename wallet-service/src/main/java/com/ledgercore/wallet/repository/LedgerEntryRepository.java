package com.ledgercore.wallet.repository;

import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.wallet.domain.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    List<LedgerEntry> findByTransactionIdOrderByCreatedAt(UUID transactionId);

    @Query("select coalesce(sum(l.amountMinor), 0) from LedgerEntry l where l.direction = :direction")
    long sumByDirection(@Param("direction") LedgerDirection direction);
}
