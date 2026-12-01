package com.example.wallet;

import com.example.wallet.domain.Account;
import com.example.wallet.service.WalletExceptions.IdempotencyConflictException;
import com.example.wallet.service.WalletExceptions.InsufficientFundsException;
import com.example.wallet.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class WalletServiceTest {

    @Autowired
    WalletService wallet;

    private Account fundedAccount(String name, long paise) {
        Account a = wallet.createAccount(name);
        if (paise > 0) {
            wallet.deposit(a.getId(), paise, null);
        }
        return a;
    }

    private long balance(Account a) {
        return wallet.getAccount(a.getId()).getBalancePaise();
    }

    // ---- the two required tests ----

    @Test
    void transferThatWorks_movesMoneyBetweenAccounts() {
        Account alice = fundedAccount("alice", 10_000);
        Account bob = fundedAccount("bob", 500);

        wallet.transfer(alice.getId(), bob.getId(), 2_500, null);

        assertThat(balance(alice)).isEqualTo(7_500);
        assertThat(balance(bob)).isEqualTo(3_000);
    }

    @Test
    void transferThatIsRefused_whenBalanceWouldGoBelowZero_changesNothing() {
        Account alice = fundedAccount("alice", 1_000);
        Account bob = fundedAccount("bob", 0);

        assertThatThrownBy(() -> wallet.transfer(alice.getId(), bob.getId(), 1_001, null))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(balance(alice)).isEqualTo(1_000);
        assertThat(balance(bob)).isEqualTo(0);
    }

    // ---- stretch: idempotency ----

    @Test
    void sameIdempotencyKey_hasTheEffectOfOneRequest() {
        Account alice = fundedAccount("alice", 10_000);
        Account bob = fundedAccount("bob", 0);

        var first = wallet.transfer(alice.getId(), bob.getId(), 1_000, "key-1");
        var second = wallet.transfer(alice.getId(), bob.getId(), 1_000, "key-1");

        assertThat(first.replayed()).isFalse();
        assertThat(second.replayed()).isTrue();
        assertThat(second.transaction().getId()).isEqualTo(first.transaction().getId());
        assertThat(balance(alice)).isEqualTo(9_000);
        assertThat(balance(bob)).isEqualTo(1_000);
    }

    @Test
    void sameKeyWithDifferentAmount_isRejected() {
        Account alice = fundedAccount("alice", 10_000);
        Account bob = fundedAccount("bob", 0);
        wallet.transfer(alice.getId(), bob.getId(), 1_000, "key-2");

        assertThatThrownBy(() -> wallet.transfer(alice.getId(), bob.getId(), 2_000, "key-2"))
                .isInstanceOf(IdempotencyConflictException.class);
        assertThat(balance(alice)).isEqualTo(9_000);
    }

    // ---- stretch: concurrency ----

    @Test
    void concurrentTransfers_neitherCreateNorDestroyMoney() throws Exception {
        final int accountCount = 5;
        final long startingBalance = 100_000;
        List<Account> accts = new ArrayList<>();
        for (int i = 0; i < accountCount; i++) {
            accts.add(fundedAccount("acct-" + i, startingBalance));
        }
        long totalBefore = accountCount * startingBalance;

        int tasks = 400;
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < tasks; i++) {
            futures.add(pool.submit(() -> {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                int from = r.nextInt(accountCount);
                int to = (from + 1 + r.nextInt(accountCount - 1)) % accountCount; // never equal to 'from'
                long amount = 1 + r.nextLong(60_000); // large enough that some get refused
                try {
                    startGate.await();
                    wallet.transfer(accts.get(from).getId(), accts.get(to).getId(), amount, null);
                    ok.incrementAndGet();
                } catch (InsufficientFundsException e) {
                    refused.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return null;
            }));
        }

        startGate.countDown();
        for (Future<?> f : futures) {
            f.get(60, TimeUnit.SECONDS); // surfaces any unexpected exception (deadlock timeouts etc.)
        }
        pool.shutdown();

        long totalAfter = 0;
        for (Account a : accts) {
            long b = balance(a);
            assertThat(b).as("no account may go negative").isGreaterThanOrEqualTo(0);
            totalAfter += b;
        }
        assertThat(totalAfter).as("money is conserved").isEqualTo(totalBefore);
        assertThat(ok.get() + refused.get()).isEqualTo(tasks);
        assertThat(ok.get()).as("some transfers should have succeeded").isPositive();
    }
}
