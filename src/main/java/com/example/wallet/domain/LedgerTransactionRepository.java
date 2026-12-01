package com.example.wallet.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, String> {
    Optional<LedgerTransaction> findByIdempotencyKey(String idempotencyKey);
}
