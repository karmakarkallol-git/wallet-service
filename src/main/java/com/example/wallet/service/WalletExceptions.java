package com.example.wallet.service;

public final class WalletExceptions {
    private WalletExceptions() { }

    public static class AccountNotFoundException extends RuntimeException {
        public AccountNotFoundException(String id) { super("Account not found: " + id); }
    }

    public static class InvalidRequestException extends RuntimeException {
        public InvalidRequestException(String message) { super(message); }
    }

    public static class InsufficientFundsException extends RuntimeException {
        public InsufficientFundsException(String accountId, long balance, long requested) {
            super("Insufficient funds in account " + accountId
                    + ": balance " + balance + " paise, requested " + requested + " paise");
        }
    }

    /** Same Idempotency-Key reused with a different request body. */
    public static class IdempotencyConflictException extends RuntimeException {
        public IdempotencyConflictException(String key) {
            super("Idempotency-Key '" + key + "' was already used with a different request");
        }
    }
}
