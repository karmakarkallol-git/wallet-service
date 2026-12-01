package com.example.wallet.service;

import com.example.wallet.domain.*;
import com.example.wallet.domain.LedgerTransaction.Type;
import com.example.wallet.service.WalletExceptions.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class WalletService {

    /** replayed = true when an Idempotency-Key matched an earlier request and nothing was executed. */
    public record Result(LedgerTransaction transaction, boolean replayed) { }

    private final AccountRepository accounts;
    private final LedgerTransactionRepository ledger;

    public WalletService(AccountRepository accounts, LedgerTransactionRepository ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    @Transactional
    public Account createAccount(String ownerName) {
        return accounts.save(new Account(ownerName));
    }

    @Transactional(readOnly = true)
    public Account getAccount(String id) {
        return accounts.findById(id).orElseThrow(() -> new AccountNotFoundException(id));
    }

    @Transactional
    public Result deposit(String accountId, long amountPaise, String idempotencyKey) {
        requirePositive(amountPaise);
        String key = normalizeKey(idempotencyKey);

        Account account = lock(accountId);

        Optional<LedgerTransaction> existing = findExisting(key, Type.DEPOSIT, null, accountId, amountPaise);
        if (existing.isPresent()) {
            return new Result(existing.get(), true);
        }

        account.credit(amountPaise);
        LedgerTransaction tx = ledger.saveAndFlush(LedgerTransaction.deposit(accountId, amountPaise, key));
        return new Result(tx, false);
    }

    @Transactional
    public Result transfer(String fromId, String toId, long amountPaise, String idempotencyKey) {
        requirePositive(amountPaise);
        if (fromId.equals(toId)) {
            throw new InvalidRequestException("Cannot transfer to the same account");
        }
        String key = normalizeKey(idempotencyKey);

        // Always lock in a consistent (sorted) order so two opposite transfers (A->B, B->A)
        // can never wait on each other: that is what prevents deadlocks.
        String firstId = fromId.compareTo(toId) < 0 ? fromId : toId;
        String secondId = firstId.equals(fromId) ? toId : fromId;
        Account first = lock(firstId);
        Account second = lock(secondId);
        Account source = firstId.equals(fromId) ? first : second;
        Account target = source == first ? second : first;

        // Checked after the locks, so concurrent retries of the same request serialize
        // and the second one sees the first one's record.
        Optional<LedgerTransaction> existing = findExisting(key, Type.TRANSFER, fromId, toId, amountPaise);
        if (existing.isPresent()) {
            return new Result(existing.get(), true);
        }

        source.debit(amountPaise);   // throws InsufficientFundsException -> whole tx rolls back
        target.credit(amountPaise);
        LedgerTransaction tx = ledger.saveAndFlush(LedgerTransaction.transfer(fromId, toId, amountPaise, key));
        return new Result(tx, false);
    }

    // ---- helpers ----

    private Account lock(String id) {
        return accounts.findByIdForUpdate(id).orElseThrow(() -> new AccountNotFoundException(id));
    }

    private Optional<LedgerTransaction> findExisting(String key, Type type, String from, String to, long amount) {
        if (key == null) {
            return Optional.empty();
        }
        Optional<LedgerTransaction> found = ledger.findByIdempotencyKey(key);
        found.ifPresent(tx -> {
            if (!tx.sameRequestAs(type, from, to, amount)) {
                throw new IdempotencyConflictException(key);
            }
        });
        return found;
    }

    private static void requirePositive(long amountPaise) {
        if (amountPaise <= 0) {
            throw new InvalidRequestException("Amount must be greater than zero (in paise)");
        }
    }

    private static String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.trim();
        if (trimmed.length() > 255) {
            throw new InvalidRequestException("Idempotency-Key must be at most 255 characters");
        }
        return trimmed;
    }
}
