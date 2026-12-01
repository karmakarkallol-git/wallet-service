package com.example.wallet.domain;

import com.example.wallet.service.WalletExceptions.InsufficientFundsException;
import com.example.wallet.service.WalletExceptions.InvalidRequestException;
import jakarta.persistence.*;
import java.util.UUID;

/** An account. The balance is stored in paise (1 INR = 100 paise) as a long: no floating point. */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    private String id;

    @Column(nullable = false)
    private String ownerName;

    @Column(nullable = false)
    private long balancePaise;

    /** Safety net on top of the pessimistic locks: a stray concurrent write fails instead of overwriting. */
    @Version
    private long version;

    protected Account() { }

    public Account(String ownerName) {
        this.id = UUID.randomUUID().toString();
        this.ownerName = ownerName;
        this.balancePaise = 0L;
    }

    public void credit(long amountPaise) {
        try {
            this.balancePaise = Math.addExact(this.balancePaise, amountPaise);
        } catch (ArithmeticException e) {
            throw new InvalidRequestException("Balance would overflow");
        }
    }

    /** Refuses to take the balance below zero. */
    public void debit(long amountPaise) {
        if (amountPaise > this.balancePaise) {
            throw new InsufficientFundsException(id, balancePaise, amountPaise);
        }
        this.balancePaise -= amountPaise;
    }

    public String getId() { return id; }
    public String getOwnerName() { return ownerName; }
    public long getBalancePaise() { return balancePaise; }
}
