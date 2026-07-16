package com.ledgercore.wallet.repository;

import com.ledgercore.wallet.domain.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Fetch the next batch of unpublished rows in insertion order, locking them
     * {@code FOR UPDATE SKIP LOCKED} so multiple relay instances can run
     * concurrently without publishing the same row twice (each instance claims a
     * disjoint set). Must be called inside a transaction.
     */
    @Query(value = """
            select * from outbox
             where status = 'NEW'
             order by created_at, id
             limit :limit
             for update skip locked
            """, nativeQuery = true)
    List<OutboxEvent> lockNextBatch(@Param("limit") int limit);
}
