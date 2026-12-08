# payments-ledger-service

[![CI](https://github.com/pati97084-lgtm/payments-ledger-service/actions/workflows/ci.yml/badge.svg)](https://github.com/pati97084-lgtm/payments-ledger-service/actions/workflows/ci.yml)

A double-entry ledger exposed as a REST API: open wallet and merchant accounts,
move money between them, authorise-then-capture card-style payments, reverse
mistakes and produce statements. Every balance change is a balanced journal
entry, so the books always add up.

## How it works

- **Double entry.** Each operation books a journal entry whose debits equal its
  credits. Deposits and withdrawals are booked against a per-currency clearing
  account, so even money entering or leaving the system is balanced.
- **Balances are derived from postings.** Every posting stores the account balance
  right after it, which makes statements and audits straightforward.
- **Safe concurrency.** Accounts are locked with `SELECT ... FOR UPDATE` in id
  order before posting, so concurrent transfers cannot overdraw an account or deadlock.
- **Idempotent writes.** Send an `Idempotency-Key` header with deposits, withdrawals
  and transfers. A retry with the same key and body returns the original
  transaction (`200` with `Idempotent-Replayed: true`) instead of moving money twice;
  reusing a key for a different body is rejected with `409`.
- **Holds.** Reserve funds now (`ACTIVE`), then capture all or part of them later,
  release them, or let them expire. Active holds reduce the *available* balance
  but not the *ledger* balance.
- **Reversals, not edits.** Entries are immutable; a reversal books the mirror
  entry and flags the original. An entry can be reversed once, and a reversal
  cannot itself be reversed.
- **Account controls.** Frozen accounts can receive but not send; accounts can
  only be closed with a zero balance and no active holds.
- **Currency rules.** Supported currencies are configurable and amounts are checked
  against each currency's minor units.
- **Standing orders.** Daily, weekly or monthly transfers with an optional end date.
  Monthly orders keep their day of the month (the 31st becomes the last day of short
  months). A daily job pays everything due, each payment in its own transaction and
  with an idempotency key per date, so a date can never be paid twice. Failed payments
  are skipped and logged; three failures in a row suspend the order.

## Tech stack

Java 21, Spring Boot 3.5 (Web, Data JPA, Validation, Actuator, Scheduling),
Hibernate, Flyway, PostgreSQL (H2 for local runs and tests), springdoc-openapi,
JUnit 5, AssertJ, MockMvc.

## Running locally

```bash
mvn spring-boot:run
```

The default profile uses in-memory H2. Swagger UI: http://localhost:8080/swagger-ui.html

With PostgreSQL:

```bash
docker compose up --build
```

## API overview

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/accounts` | Open a `CUSTOMER` or `MERCHANT` account |
| `GET` | `/api/accounts?ownerName=` | List accounts (paged) |
| `GET` | `/api/accounts/{id}` | Account details |
| `GET` | `/api/accounts/{id}/balance` | Ledger, held and available balance |
| `GET` | `/api/accounts/{id}/statement?from=&to=` | Statement with opening/closing balance |
| `GET` | `/api/accounts/{id}/history` | Postings, newest first |
| `GET` | `/api/accounts/{id}/holds` | Holds on the account |
| `POST` | `/api/accounts/{id}/freeze` · `/unfreeze` · `/close` | Account status |
| `POST` | `/api/transactions/deposits` | Money in |
| `POST` | `/api/transactions/withdrawals` | Money out |
| `POST` | `/api/transactions/transfers` | Account to account |
| `GET` | `/api/transactions/{reference}` | Transaction with postings |
| `POST` | `/api/transactions/{reference}/reversal` | Reverse a transaction |
| `POST` | `/api/holds` | Place a hold |
| `GET` | `/api/holds/{reference}` | Hold details |
| `POST` | `/api/holds/{reference}/capture` | Capture all or part of a hold |
| `POST` | `/api/holds/{reference}/release` | Release a hold |
| `POST` | `/api/standing-orders` | Set up a recurring transfer |
| `GET` | `/api/standing-orders/{reference}` | Standing order details |
| `GET` | `/api/standing-orders/{reference}/runs` | Payment attempts, newest first |
| `GET` | `/api/accounts/{id}/standing-orders` | Standing orders paid from an account |
| `POST` | `/api/standing-orders/{reference}/pause` · `/resume` · `/cancel` | Order status |
| `POST` | `/api/standing-orders/process?date=` | Operations: pay what is due (no future dates) |

### Example

```bash
curl -s -X POST localhost:8080/api/accounts -H 'Content-Type: application/json' \
  -d '{"ownerName":"Ana Lopez","currency":"USD","type":"CUSTOMER"}'

curl -s -X POST localhost:8080/api/transactions/deposits \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: 4f7d0c9a-topup-1' \
  -d '{"accountId":1,"amount":150.00,"description":"Top-up"}'

curl -s -X POST localhost:8080/api/transactions/transfers \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: 4f7d0c9a-order-88' \
  -d '{"fromAccountId":1,"toAccountId":2,"amount":12.50,"description":"Lunch"}'

curl -s -X POST localhost:8080/api/standing-orders -H 'Content-Type: application/json' \
  -d '{"fromAccountId":1,"toAccountId":2,"amount":40.00,"frequency":"MONTHLY","startOn":"2027-03-31","description":"Gym"}'
```

A transfer response lists both postings:

```json
{
  "reference": "0c2c5a3e-6c43-4a1e-a3a9-5b7f0d2a9c11",
  "type": "TRANSFER",
  "currency": "USD",
  "amount": 12.50,
  "description": "Lunch",
  "reversed": false,
  "reversalOf": null,
  "postings": [
    { "accountId": 1, "accountNumber": "AC4820193377", "direction": "DEBIT",  "amount": 12.50, "balanceAfter": 137.50 },
    { "accountId": 2, "accountNumber": "AC1093847562", "direction": "CREDIT", "amount": 12.50, "balanceAfter": 12.50 }
  ],
  "createdAt": "2027-02-01T10:00:00Z"
}
```

Errors use `application/problem+json`; insufficient funds include the numbers:

```json
{
  "title": "Insufficient funds",
  "status": 422,
  "detail": "Account AC4820193377 has 37.50 available, 40.00 requested",
  "accountNumber": "AC4820193377",
  "available": 37.50,
  "requested": 40.00
}
```

## Configuration

| Property | Default | Meaning |
|----------|---------|---------|
| `ledger.supported-currencies` | `USD,EUR,GBP` | Currencies accounts can use (each needs a clearing account) |
| `ledger.default-hold-expiry` | `PT168H` | Lifetime of holds when the client sets none |
| `ledger.hold-expiry-check-interval` | `PT1M` | How often expired holds are released |
| `ledger.scheduling.enabled` | `true` | Turn background jobs off on extra instances |
| `ledger.standing-orders.cron` | `0 0 6 * * *` | When standing orders are paid (UTC) |
| `ledger.standing-orders.max-consecutive-failures` | `3` | Failures in a row before an order is suspended |

## Project layout

```
src/main/java/io/github/pati97084/ledger/
├── account/       Accounts, balances and account status
├── journal/       Posting engine, transactions, reversals, statements
├── hold/          Authorisation holds and the expiry job
├── standingorder/ Recurring transfers and the daily payment run
├── idempotency/   Idempotency keys for safe retries
├── common/        Money rules, exceptions, paging
├── config/        Settings, clock, scheduling, OpenAPI metadata
└── web/           Error handling
```

## Tests

```bash
mvn verify
```

Domain unit tests, `@WebMvcTest` controller tests, service tests against the real
schema (rolled back per test) and HTTP and scheduling tests with real commits.

## License

[MIT](LICENSE)
