package com.example.wallet.web;

import com.example.wallet.domain.Account;
import com.example.wallet.service.WalletService;
import com.example.wallet.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api")
public class WalletController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final WalletService wallet;

    public WalletController(WalletService wallet) {
        this.wallet = wallet;
    }

    @PostMapping("/accounts")
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest req) {
        Account account = wallet.createAccount(req.ownerName());
        var location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/accounts/{id}/balance").buildAndExpand(account.getId()).toUri();
        return ResponseEntity.created(location).body(AccountResponse.from(account));
    }

    @GetMapping("/accounts/{id}/balance")
    public BalanceResponse balance(@PathVariable String id) {
        return BalanceResponse.from(wallet.getAccount(id));
    }

    @PostMapping("/accounts/{id}/deposits")
    public ResponseEntity<TransactionResponse> deposit(
            @PathVariable String id,
            @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String key,
            @Valid @RequestBody DepositRequest req) {
        return respond(wallet.deposit(id, req.amountPaise(), key));
    }

    @PostMapping("/transfers")
    public ResponseEntity<TransactionResponse> transfer(
            @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String key,
            @Valid @RequestBody TransferRequest req) {
        return respond(wallet.transfer(req.fromAccountId(), req.toAccountId(), req.amountPaise(), key));
    }

    /** 201 for a fresh effect, 200 + Idempotent-Replayed header when the key matched an earlier request. */
    private ResponseEntity<TransactionResponse> respond(WalletService.Result result) {
        var body = TransactionResponse.from(result.transaction());
        if (result.replayed()) {
            return ResponseEntity.ok().header(REPLAYED_HEADER, "true").body(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }
}
