package com.ledgercore.wallet.service;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.repository.AccountRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application service for wallet lifecycle and queries.
 *
 * <p>Phase 1 scope: create and read wallets. The money-moving operations
 * (credit / debit / transfer) with locking, idempotency and the ledger are
 * added in Phase 2.
 */
@Service
public class WalletService {

    private final AccountRepository accountRepository;

    public WalletService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    /**
     * Create a new wallet with a zero opening balance.
     *
     * <p>Uniqueness on (owner, currency, type) is enforced both here (fast path)
     * and by a DB unique constraint (authoritative under concurrency): if two
     * concurrent requests race past the existence check, the DB constraint makes
     * exactly one win and we translate the violation into a domain exception.
     */
    @Transactional
    public Account createWallet(String ownerId, String currency, AccountType type) {
        String normalizedCurrency = currency.toUpperCase();
        if (accountRepository.existsByOwnerIdAndCurrencyAndType(ownerId, normalizedCurrency, type)) {
            throw new DuplicateWalletException(ownerId, normalizedCurrency);
        }
        try {
            return accountRepository.save(Account.open(ownerId, normalizedCurrency, type));
        } catch (DataIntegrityViolationException ex) {
            // Lost the race against a concurrent creation of the same wallet.
            throw new DuplicateWalletException(ownerId, normalizedCurrency);
        }
    }

    @Transactional(readOnly = true)
    public Account getWallet(UUID id) {
        return accountRepository.findById(id)
                .orElseThrow(() -> new WalletNotFoundException(id));
    }
}
