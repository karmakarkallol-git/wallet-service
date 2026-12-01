package com.example.wallet.web;

import com.example.wallet.domain.Account;
import com.example.wallet.domain.LedgerTransaction;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public final class Dtos {
    private Dtos() { }

    public record CreateAccountRequest(@NotBlank String ownerName) { }

    public record DepositRequest(@Min(value = 1, message = "must be at least 1 paise") long amountPaise) { }

    public record TransferRequest(
            @NotBlank String fromAccountId,
            @NotBlank String toAccountId,
            @Min(value = 1, message = "must be at least 1 paise") long amountPaise) { }

    public record AccountResponse(String id, String ownerName, long balancePaise) {
        public static AccountResponse from(Account a) {
            return new AccountResponse(a.getId(), a.getOwnerName(), a.getBalancePaise());
        }
    }

    public record BalanceResponse(String accountId, long balancePaise) {
        public static BalanceResponse from(Account a) {
            return new BalanceResponse(a.getId(), a.getBalancePaise());
        }
    }

    public record TransactionResponse(String id, String type, String fromAccountId,
                                      String toAccountId, long amountPaise, Instant createdAt) {
        public static TransactionResponse from(LedgerTransaction t) {
            return new TransactionResponse(t.getId(), t.getType().name(), t.getFromAccountId(),
                    t.getToAccountId(), t.getAmountPaise(), t.getCreatedAt());
        }
    }
}
