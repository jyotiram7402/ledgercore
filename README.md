# LedgerCore

A wallet and double-entry ledger system, built to practice the backend problems
that actually show up in fintech: not losing money, not double-spending when
requests pile up on the same account, and keeping the books balanced even when a
step fails partway through.

It's a few Spring Boot services talking over Kafka, backed by PostgreSQL. Java 21,
Maven, and it all runs on free cloud tiers.

## Why I built this

Most side projects are CRUD, and CRUD doesn't make you think hard about
concurrency or consistency. A ledger does. Two requests can hit the same wallet at
the same instant. A transfer can debit one account and then die before it credits
the other. If you get any of that wrong, money appears or disappears, and in a
payments system that's the one bug you can't ship.

So I wanted to actually work through those cases instead of hoping they don't
happen: real row locking, idempotency keys, an append-only ledger, and events that
can't get lost between the database and the message broker.

## The rules the code sticks to

These are the invariants I care about. Everything else is built around keeping them true.

1. **Every transaction balances.** Each money movement writes one debit and one
   credit of the same amount. Add up every account balance in the system and you
   get zero.
2. **Money is never a float.** Amounts are stored as integer minor units (cents,
   paise) in a `long`. There's a `Money` value object that does overflow-checked
   arithmetic and refuses to mix currencies. No `double` anywhere near a balance.
3. **The ledger is append-only.** Ledger rows are never updated or deleted. If
   something needs undoing, a reversing entry gets written. History stays intact.
4. **Money operations are idempotent.** Every transfer/credit/debit takes an
   `Idempotency-Key`. Retried once, retried a hundred times, or fired twice at the
   same moment: it applies exactly once.
5. **A wallet can't go negative.** There's no path where concurrent debits drain a
   balance below zero. This is enforced in three independent places (more on that
   below) because it's the one thing I refuse to get wrong.

## Services

It's a Maven multi-module repo:

- **common** — the `Money` type, shared enums, error shapes, event records, and a
  small JWT helper.
- **wallet-service** — owns accounts and balances. Handles create-wallet,
  top-up/withdraw, transfers, and reversals. This is where money actually moves.
- **ledger-service** — owns the immutable ledger. It doesn't touch balances; it
  consumes events and records the double-entry postings, and it's the thing you
  ask "do the books balance?".
- **api-gateway** — Spring Cloud Gateway out front. Routing, rate limiting,
  resilience, and it passes the JWT through.

## How it fits together

```
                       ┌───────────────┐
   client  ─────────►  │  api-gateway  │   routing, rate limit, circuit breaker
                       └───────┬───────┘
                               │
                 ┌─────────────┴──────────────┐
                 ▼                             ▼
        ┌────────────────┐   Kafka    ┌────────────────┐
        │ wallet-service │ ─────────► │ ledger-service │
        │  balances,     │  events    │  append-only   │
        │  transfers     │            │  double-entry  │
        └───────┬────────┘            └───────┬────────┘
                │ outbox table                │
                ▼                             ▼
          Postgres (Neon)              Postgres (Neon)
```

wallet-service and ledger-service each have their own database. They never call
each other directly. wallet-service writes events, ledger-service reads them.

## How a transfer works

This is the part I spent the most time on, so it's worth spelling out.

A transfer between two wallets happens in a single database transaction inside
wallet-service:

1. Reserve the idempotency key (a unique-constrained insert). If the key already
   exists and finished, we just return the stored result. If it's mid-flight, the
   duplicate loses the race and gets a 409.
2. Lock both account rows with `SELECT ... FOR UPDATE`, always in a fixed order by
   id so two opposite transfers can't deadlock each other.
3. Debit the source with a conditional update:
   `UPDATE ... SET balance = balance - :amt WHERE id = :id AND balance >= :amt`,
   then check that exactly one row changed. If zero rows changed, there weren't
   enough funds.
4. Credit the destination.
5. Write the two ledger entries and drop the domain events into an `outbox` table.

All of that commits together or not at all. Because the debit and credit are in the
same transaction, money is never sitting in a "left one account but hasn't reached
the other" limbo.

The `outbox` part is the trick for getting events onto Kafka reliably. You can't
write to the database and publish to Kafka in one atomic step, so instead the
events go into a table in the same transaction as the balance change. A background
relay reads unpublished rows and pushes them to Kafka, marking them done. If the
publish fails, the row stays and gets retried. Worst case an event is delivered
twice, which is fine because ledger-service is idempotent (it tracks processed
event ids and has a unique constraint on the posting).

Deposits and withdrawals are the same machinery with a system account as the other
side, so the books still balance when money enters or leaves.

## No double-spend, and how I know

The one test I actually care about lives in
[`ConcurrentDebitNoDoubleSpendTest`](wallet-service/src/test/java/com/ledgercore/wallet/integration/ConcurrentDebitNoDoubleSpendTest.java).

It funds a wallet with exactly enough for 10 withdrawals, then fires 30 of them at
once (all released together with a latch so they genuinely collide). Then it checks
that exactly 10 succeeded, 20 got rejected for insufficient funds, the balance
landed on zero and never went negative, and the ledger still reconciles.

It runs against a real PostgreSQL through Testcontainers, not H2, because the whole
point is that `SELECT ... FOR UPDATE` and the conditional update behave the way they
do in production.

Three things independently stop the balance going negative: the pessimistic lock
serializes contenders, the conditional `WHERE balance >= :amt` is atomic on its own,
and there's a DB `CHECK` constraint as a last line of defense. Any one of them would
probably do it. I kept all three.

Run just that test (needs Docker):

```bash
mvn -pl wallet-service -am -Dtest=ConcurrentDebitNoDoubleSpendTest test
```

## The other pieces

- **Reversals.** A completed transaction can be reversed. That writes a new
  `REVERSAL` transaction with reversing entries and emits an event; it never edits
  the originals. It's idempotent on the original transaction id.
- **Auth.** Stateless JWT (HS256). Two roles, USER and ADMIN. Each service verifies
  the token itself rather than trusting the gateway, so a service is still safe if
  someone hits it directly. Users can only touch their own wallets (the owner comes
  from the token, and reads/transfers check ownership), which keeps out the classic
  "change the id in the URL" attack.
- **Rate limiting** at the gateway with an in-memory token bucket, keyed per user.
- **Resilience4j** on the gateway-to-service hops: circuit breaker with a 503
  fallback, retry-with-backoff on GETs only (never auto-retrying a POST that moves
  money), and timeouts.
- **Observability.** JSON logs with a correlation id that follows a request across
  services, Actuator health/readiness, and Prometheus metrics including a couple of
  business counters for transfers processed and failed.

## Running it locally

Everything comes up with one command (you need Docker):

```bash
docker compose up --build
```

That starts Postgres (two databases), a single-node Kafka, and all four services.
Then:

- Gateway: <http://localhost:8080>
- Wallet Swagger: <http://localhost:8081/swagger-ui.html>

Grab a token from `POST /api/v1/auth/token` with `{"username":"alice"}`, then send
it as `Authorization: Bearer <token>` on everything else.

To run the tests:

```bash
mvn test
```

The integration and end-to-end tests use Testcontainers, so they need Docker. There
are Postgres tests for the transfer/ledger logic and two Kafka tests that push a
real message through the broker (outbox relay out, ledger consumer in).

## Deploying

There's a full walkthrough in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) that's
browser-only. GitHub for the code, Neon for Postgres, Upstash for Kafka, Render to
build and run. Nothing is compiled locally; Render builds each service from its
Dockerfile. The infra is described in [render.yaml](render.yaml).

## API

Everything goes through the gateway on port 8080. Get a token first, then send it
as a bearer token.

| Method | Path | What it does |
|---|---|---|
| POST | `/api/v1/auth/token` | Demo token issuer (public) |
| POST | `/api/v1/wallets` | Create a wallet for the caller |
| GET | `/api/v1/wallets/{id}` | Wallet + balance (owner/admin only) |
| POST | `/api/v1/wallets/{id}/credit` | Top up (needs `Idempotency-Key`) |
| POST | `/api/v1/wallets/{id}/debit` | Withdraw (needs `Idempotency-Key`) |
| POST | `/api/v1/transfers` | Move money between wallets (needs `Idempotency-Key`) |
| GET | `/api/v1/transfers/{id}` | Transaction + its ledger entries |
| POST | `/api/v1/transfers/{id}/reverse` | Reverse a transaction (admin) |
| GET | `/api/v1/ledger/reconciliation` | Prove the books balance (admin) |

Amounts are sent as decimals like `"12.34"` and converted to exact minor units
server-side.

## Known limitations

I'd rather be upfront about the rough edges than pretend they aren't there:

- **The token endpoint is a demo.** It'll hand out an ADMIN token to anyone who
  asks. It exists so you can try the API without standing up an identity provider.
  Real auth would put Keycloak/Auth0/Cognito in front; the token *verification* in
  the services wouldn't change.
- **Rate limiting is per-instance.** The token bucket lives in memory, so it only
  really works with one gateway instance. For horizontal scale you'd move it to
  Redis.
- **Free-tier cold starts.** The hosted services sleep when idle, so the first
  request after a while is slow. That's the free plan, not the app.
- **Balances and the ledger are eventually consistent.** wallet-service is the
  source of truth for balances and commits them atomically; ledger-service catches
  up from events a moment later. The outbox guarantees it converges, but if you
  query the ledger the instant after a transfer, it might not be there yet.

## Tech

Java 21, Spring Boot 3.3, Spring Cloud Gateway, Spring Security, Spring Data JPA,
Flyway, Apache Kafka, PostgreSQL, Resilience4j, Micrometer/Prometheus,
springdoc/Swagger, JUnit 5 + AssertJ + Testcontainers. Deployed on Render with Neon
Postgres and Upstash Kafka.
