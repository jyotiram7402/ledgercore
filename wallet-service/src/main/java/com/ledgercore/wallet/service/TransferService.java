package com.ledgercore.wallet.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.common.domain.AccountType;
import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.common.domain.TransactionStatus;
import com.ledgercore.common.domain.TransactionType;
import com.ledgercore.common.event.AmountCreditedEvent;
import com.ledgercore.common.event.AmountDebitedEvent;
import com.ledgercore.common.event.EventType;
import com.ledgercore.common.event.TransferCompletedEvent;
import com.ledgercore.common.event.TransferInitiatedEvent;
import com.ledgercore.common.event.TransferReversedEvent;
import com.ledgercore.common.money.CurrencyMismatchException;
import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.domain.IdempotencyRecord;
import com.ledgercore.wallet.domain.IdempotencyStatus;
import com.ledgercore.wallet.domain.LedgerEntry;
import com.ledgercore.wallet.domain.Transaction;
import com.ledgercore.wallet.outbox.OutboxEventPublisher;
import com.ledgercore.wallet.repository.AccountRepository;
import com.ledgercore.wallet.repository.IdempotencyRepository;
import com.ledgercore.wallet.repository.LedgerEntryRepository;
import com.ledgercore.wallet.repository.TransactionRepository;
import com.ledgercore.wallet.service.dto.TransferResult;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Currency;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Money-moving operations: wallet-to-wallet transfer, deposit (top-up),
 * withdrawal and reversal (compensation). Everything that changes money happens
 * inside a single {@link Transactional} boundary — balance updates, ledger
 * entries, the idempotency record <b>and the outbox events</b> are all-or-nothing.
 *
 * <p><b>Correctness properties (see README "Design Decisions"):</b>
 * <ul>
 *   <li><b>Double-entry:</b> each operation writes exactly one DEBIT and one
 *       CREDIT of equal amount.</li>
 *   <li><b>Idempotency:</b> a client {@code Idempotency-Key} is reserved via a
 *       unique constraint before any effect; retries replay the stored result,
 *       concurrent duplicates are rejected — exactly one application.</li>
 *   <li><b>Concurrency:</b> accounts are locked {@code FOR UPDATE} in id-sorted
 *       order (deadlock-free); the debit is also a conditional atomic UPDATE
 *       verified to affect one row.</li>
 *   <li><b>Outbox:</b> the same transaction enqueues domain events; a relay
 *       publishes them to Kafka at-least-once, so the ledger-service projection
 *       can never diverge from what actually committed.</li>
 * </ul>
 */
@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);
    private static final String AGGREGATE_TYPE = "Transaction";
    static final String SYSTEM_OWNER = "SYSTEM";

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final OutboxEventPublisher outboxEventPublisher;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    public TransferService(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           LedgerEntryRepository ledgerEntryRepository,
                           IdempotencyRepository idempotencyRepository,
                           OutboxEventPublisher outboxEventPublisher,
                           ObjectMapper objectMapper,
                           MeterRegistry meterRegistry) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.outboxEventPublisher = outboxEventPublisher;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
    }

    // ---------------------------------------------------------------------
    // Public operations
    // ---------------------------------------------------------------------

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TransferResult transfer(String idempotencyKey, UUID fromWalletId, UUID toWalletId,
                                   Money amount, String reference) {
        requirePositive(amount);
        if (fromWalletId.equals(toWalletId)) {
            throw new IllegalArgumentException("source and destination wallets must differ");
        }
        String hash = requestHash("TRANSFER", fromWalletId.toString(), toWalletId.toString(),
                amount, reference);
        return executeIdempotent(idempotencyKey, hash,
                () -> movement(TransactionType.TRANSFER, fromWalletId, toWalletId, amount,
                        idempotencyKey, reference));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TransferResult deposit(String idempotencyKey, UUID walletId, Money amount, String reference) {
        requirePositive(amount);
        UUID systemId = getOrCreateSystemAccount(amount.currencyCode()).getId();
        String hash = requestHash("DEPOSIT", walletId.toString(), amount, reference);
        return executeIdempotent(idempotencyKey, hash,
                () -> movement(TransactionType.DEPOSIT, systemId, walletId, amount,
                        idempotencyKey, reference));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TransferResult withdraw(String idempotencyKey, UUID walletId, Money amount, String reference) {
        requirePositive(amount);
        UUID systemId = getOrCreateSystemAccount(amount.currencyCode()).getId();
        String hash = requestHash("WITHDRAWAL", walletId.toString(), amount, reference);
        return executeIdempotent(idempotencyKey, hash,
                () -> movement(TransactionType.WITHDRAWAL, walletId, systemId, amount,
                        idempotencyKey, reference));
    }

    /**
     * Compensating action: reverse a completed transaction with new reversing
     * ledger entries (the originals are never mutated). Idempotent on the
     * original transaction id, so reversing twice returns the same reversal.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TransferResult reverseTransfer(UUID originalTransactionId) {
        // The status guard lives inside the idempotent action so that a repeated
        // reversal of the same transaction replays the stored result (the first
        // reversal has already flipped the original to REVERSED) instead of failing.
        String idempotencyKey = "reversal:" + originalTransactionId;
        String hash = requestHash("REVERSAL", originalTransactionId.toString());
        return executeIdempotent(idempotencyKey, hash,
                () -> applyReversal(originalTransactionId, idempotencyKey));
    }

    // ---------------------------------------------------------------------
    // Core movement (single atomic transaction)
    // ---------------------------------------------------------------------

    /** Immutable outcome of posting a balanced movement. */
    private record Posting(Transaction tx, UUID fromId, UUID toId, Money amount) {
    }

    private TransferResult movement(TransactionType type, UUID fromId, UUID toId,
                                    Money amount, String idempotencyKey, String memo) {
        Posting posting = post(type, fromId, toId, amount, idempotencyKey, memo);
        emitCompletionEvents(type, posting);
        meterRegistry.counter("ledgercore.transfers.completed", "type", type.name()).increment();
        log.info("Applied {} {} from {} to {} (tx={})",
                type, amount, posting.fromId(), posting.toId(), posting.tx().getId());
        return TransferResult.of(posting.tx(), posting.fromId(), posting.toId(), amount);
    }

    private TransferResult applyReversal(UUID originalTransactionId, String idempotencyKey) {
        Transaction original = transactionRepository.findById(originalTransactionId)
                .orElseThrow(() -> new TransactionNotFoundException(originalTransactionId));
        if (original.getStatus() != TransactionStatus.COMPLETED) {
            throw new ReversalNotAllowedException(originalTransactionId, original.getStatus());
        }
        List<LedgerEntry> entries = ledgerEntryRepository
                .findByTransactionIdOrderByCreatedAt(original.getId());
        LedgerEntry debit = entries.stream()
                .filter(e -> e.getDirection() == LedgerDirection.DEBIT).findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "original transaction " + original.getId() + " has no DEBIT entry"));
        LedgerEntry credit = entries.stream()
                .filter(e -> e.getDirection() == LedgerDirection.CREDIT).findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "original transaction " + original.getId() + " has no CREDIT entry"));

        UUID originalFrom = debit.getAccountId();
        UUID originalTo = credit.getAccountId();
        Money amount = Money.ofMinor(debit.getAmountMinor(), debit.getCurrency());

        // Reverse the balance effects: debit the original recipient, credit the original sender.
        Posting posting = post(TransactionType.REVERSAL, originalTo, originalFrom, amount,
                idempotencyKey, "reversal of " + original.getId());
        original.markReversed();

        outboxEventPublisher.publish(AGGREGATE_TYPE, originalFrom, EventType.TRANSFER_REVERSED,
                new TransferReversedEvent(posting.tx().getId(), original.getId(),
                        original.getType().name(), originalFrom, originalTo,
                        amount.minorUnits(), amount.currencyCode(), posting.tx().getCreatedAt()));

        log.info("Reversed tx {} via reversal tx {}", original.getId(), posting.tx().getId());
        return TransferResult.of(posting.tx(), posting.fromId(), posting.toId(), amount);
    }

    /** Locks, debits, credits and writes the transaction + balanced ledger entries. */
    private Posting post(TransactionType type, UUID fromId, UUID toId,
                         Money amount, String idempotencyKey, String memo) {
        Instant now = Instant.now();

        // Lock both accounts FOR UPDATE in a deterministic order to avoid deadlocks.
        UUID firstId = fromId.compareTo(toId) <= 0 ? fromId : toId;
        UUID secondId = firstId.equals(fromId) ? toId : fromId;
        Account first = lock(firstId);
        Account second = lock(secondId);
        Account from = firstId.equals(fromId) ? first : second;
        Account to = firstId.equals(toId) ? first : second;

        requireCurrency(from, amount);
        requireCurrency(to, amount);

        int debited = (from.getType() == AccountType.USER)
                ? accountRepository.debitIfSufficient(from.getId(), amount.minorUnits(), now)
                : accountRepository.debitUnchecked(from.getId(), amount.minorUnits(), now);
        if (debited != 1) {
            meterRegistry.counter("ledgercore.transfers.failed", "reason", "insufficient_funds")
                    .increment();
            throw new InsufficientFundsException(from.getId());
        }

        int credited = accountRepository.credit(to.getId(), amount.minorUnits(), now);
        if (credited != 1) {
            throw new IllegalStateException("credit affected " + credited + " rows for " + to.getId());
        }

        // reference := idempotency key (unique dedup safety net); memo := business reference.
        Transaction tx = transactionRepository.saveAndFlush(
                Transaction.completed(type, idempotencyKey, memo));
        ledgerEntryRepository.saveAll(List.of(
                LedgerEntry.debit(tx.getId(), from.getId(), amount, now),
                LedgerEntry.credit(tx.getId(), to.getId(), amount, now)
        ));
        return new Posting(tx, from.getId(), to.getId(), amount);
    }

    private void emitCompletionEvents(TransactionType type, Posting p) {
        UUID txId = p.tx().getId();
        UUID fromId = p.fromId();
        UUID toId = p.toId();
        long minor = p.amount().minorUnits();
        String currency = p.amount().currencyCode();
        Instant at = p.tx().getCreatedAt();
        String typeName = type.name();

        outboxEventPublisher.publish(AGGREGATE_TYPE, fromId, EventType.TRANSFER_INITIATED,
                new TransferInitiatedEvent(txId, typeName, fromId, toId, minor, currency, at));
        outboxEventPublisher.publish(AGGREGATE_TYPE, fromId, EventType.AMOUNT_DEBITED,
                new AmountDebitedEvent(txId, fromId, minor, currency, at));
        outboxEventPublisher.publish(AGGREGATE_TYPE, toId, EventType.AMOUNT_CREDITED,
                new AmountCreditedEvent(txId, toId, minor, currency, at));
        outboxEventPublisher.publish(AGGREGATE_TYPE, fromId, EventType.TRANSFER_COMPLETED,
                new TransferCompletedEvent(txId, typeName, fromId, toId, minor, currency, at));
    }

    // ---------------------------------------------------------------------
    // Idempotency
    // ---------------------------------------------------------------------

    private TransferResult executeIdempotent(String idempotencyKey, String requestHash,
                                             Supplier<TransferResult> action) {
        Optional<IdempotencyRecord> existing = idempotencyRepository.findByIdemKey(idempotencyKey);
        if (existing.isPresent()) {
            IdempotencyRecord record = existing.get();
            if (!record.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(idempotencyKey,
                        "key reused with a different request payload");
            }
            if (record.getStatus() == IdempotencyStatus.COMPLETED) {
                return deserialize(record.getResponse());
            }
            throw new IdempotencyConflictException(idempotencyKey,
                    "a request with this key is still in progress");
        }

        IdempotencyRecord reserved;
        try {
            reserved = idempotencyRepository.saveAndFlush(
                    IdempotencyRecord.reserve(idempotencyKey, requestHash));
        } catch (DataIntegrityViolationException ex) {
            throw new IdempotencyConflictException(idempotencyKey,
                    "a concurrent request with this key is already in progress");
        }

        TransferResult result = action.get();
        reserved.complete(serialize(result));
        idempotencyRepository.save(reserved);
        return result;
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private Account lock(UUID id) {
        return accountRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new WalletNotFoundException(id));
    }

    private Account getOrCreateSystemAccount(String currency) {
        accountRepository.insertSystemAccountIfAbsent(
                UUID.randomUUID(), SYSTEM_OWNER, currency, Instant.now());
        return accountRepository
                .findByOwnerIdAndCurrencyAndType(SYSTEM_OWNER, currency, AccountType.SYSTEM)
                .orElseThrow(() -> new IllegalStateException(
                        "SYSTEM account missing after provisioning for " + currency));
    }

    private void requireCurrency(Account account, Money amount) {
        if (!account.getCurrency().equals(amount.currencyCode())) {
            throw new CurrencyMismatchException(
                    Currency.getInstance(account.getCurrency()),
                    Currency.getInstance(amount.currencyCode()));
        }
    }

    private void requirePositive(Money amount) {
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }

    private String serialize(TransferResult result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize idempotent response", e);
        }
    }

    private TransferResult deserialize(String json) {
        try {
            return objectMapper.readValue(json, TransferResult.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize idempotent response", e);
        }
    }

    private String requestHash(String... parts) {
        return hash(String.join("|", parts));
    }

    private String requestHash(String op, String id1, String id2, Money amount, String reference) {
        return requestHash(op, id1, id2, canonical(amount), nullSafe(reference));
    }

    private String requestHash(String op, String id1, Money amount, String reference) {
        return requestHash(op, id1, canonical(amount), nullSafe(reference));
    }

    private static String canonical(Money amount) {
        return amount.currencyCode() + ":" + amount.minorUnits();
    }

    private static String nullSafe(String s) {
        return s == null ? "" : s;
    }

    private static String hash(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] out = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(out);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    // ---------------------------------------------------------------------
    // Queries
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Transaction getTransaction(UUID id) {
        return transactionRepository.findById(id)
                .orElseThrow(() -> new TransactionNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> getEntries(UUID transactionId) {
        return ledgerEntryRepository.findByTransactionIdOrderByCreatedAt(transactionId);
    }
}
