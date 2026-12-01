# Wallet Service

Spring Boot 3 / Java 21 / Spring Data JPA / H2 (file-based, so data survives restarts).
All money is in **paise** as `long`.

## Run
```
mvn spring-boot:run        # data stored in ./data/wallet.mv.db
mvn test
```

## API
| Method | Path | Body | Notes |
|---|---|---|---|
| POST | `/api/accounts` | `{"ownerName":"Asha"}` | 201, balance starts at 0 |
| POST | `/api/accounts/{id}/deposits` | `{"amountPaise":10000}` | optional `Idempotency-Key` header |
| POST | `/api/transfers` | `{"fromAccountId":"..","toAccountId":"..","amountPaise":2500}` | optional `Idempotency-Key` header |
| GET | `/api/accounts/{id}/balance` | | |

Status codes: 201 created, 200 + `Idempotent-Replayed: true` on a replay, 400 bad input,
404 unknown account, 409 key reused with a different request, 422 insufficient funds.

```
curl -X POST localhost:8080/api/accounts -H 'Content-Type: application/json' -d '{"ownerName":"Asha"}'
curl -X POST localhost:8080/api/accounts/$A/deposits -H 'Content-Type: application/json' -d '{"amountPaise":10000}'
curl -X POST localhost:8080/api/transfers -H 'Content-Type: application/json' -H 'Idempotency-Key: abc-123' \
     -d '{"fromAccountId":"'$A'","toAccountId":"'$B'","amountPaise":2500}'
```

## Design notes
- **No negative balances:** `Account.debit` refuses; the exception rolls back the whole transaction.
- **Concurrency:** pessimistic row locks (`SELECT ... FOR UPDATE`) on both accounts, always acquired in sorted-id order, so opposite transfers can't deadlock. `@Version` is a second safety net.
- **Idempotency:** the key is stored on the ledger row (unique column). Same key + same request returns the original result; same key + different request returns 409. Refused transfers are not recorded, so a retry after topping up can succeed.
- **Persistence:** file H2. To move to Postgres/MySQL, swap the driver and `spring.datasource.*`; nothing else changes.
