package com.example.wallet.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable record of money movement. Also the idempotency store:
 * the unique idempotencyKey column guarantees one key = one effect, even under races.
 */
@Entity
@Table(name = "ledger_transactions")
public class LedgerTransaction {

    public enum Type { DEPOSIT, TRANSFER }

    @Id
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;

    /** null for deposits */
    private String fromAccountId;

    @Column(nullable = false)
    private String toAccountId;

    @Column(nullable = false)
    private long amountPaise;

    @Column(unique = true)
    private String idempotencyKey;

    @Column(nullable = false)
    private Instant createdAt;

    protected LedgerTransaction() { }

    private LedgerTransaction(Type type, String from, String to, long amount, String key) {
        this.id = UUID.randomUUID().toString();
        this.type = type;
        this.fromAccountId = from;
        this.toAccountId = to;
        this.amountPaise = amount;
        this.idempotencyKey = key;
        this.createdAt = Instant.now();
    }

    public static LedgerTransaction deposit(String to, long amount, String key) {
        return new LedgerTransaction(Type.DEPOSIT, null, to, amount, key);
    }

    public static LedgerTransaction transfer(String from, String to, long amount, String key) {
        return new LedgerTransaction(Type.TRANSFER, from, to, amount, key);
    }

    public boolean sameRequestAs(Type t, String from, String to, long amount) {
        return this.type == t
                && java.util.Objects.equals(this.fromAccountId, from)
                && this.toAccountId.equals(to)
                && this.amountPaise == amount;
    }

    public String getId() { return id; }
    public Type getType() { return type; }
    public String getFromAccountId() { return fromAccountId; }
    public String getToAccountId() { return toAccountId; }
    public long getAmountPaise() { return amountPaise; }
    public Instant getCreatedAt() { return createdAt; }
}
