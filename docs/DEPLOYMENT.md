# Deployment — browser only, zero local build

This guide deploys LedgerCore entirely from a **web browser**. You never open a
terminal and never compile anything: GitHub stores the code, and Render builds
each service in the cloud from its committed Dockerfile. Databases (Neon) and
Kafka (Upstash) are managed services configured from their web consoles.

**What you'll create**

| Thing | Provider | Free tier |
|---|---|---|
| Git repo | GitHub | ✅ |
| 2 Postgres databases | Neon | ✅ |
| Kafka cluster + 2 topics | Upstash (or Redpanda Cloud) | ✅ |
| 3 web services | Render | ✅ (sleep on idle) |

---

## 1. Put the code on GitHub (web upload)

1. Go to <https://github.com/new>, create a repo e.g. `ledgercore` (public is fine).
2. On the empty repo page, click **uploading an existing file**.
3. Drag the whole project folder contents in (keep the directory structure:
   `pom.xml`, `common/`, `wallet-service/`, `ledger-service/`, `api-gateway/`,
   `render.yaml`, `docker-compose.yml`, `docs/`). Commit to `main`.
   - The `.gitignore` keeps build output and secrets out. Never upload a real `.env`.

---

## 2. Neon PostgreSQL — two databases (database-per-service)

1. Sign in at <https://console.neon.tech> and **Create project** (pick a region).
2. Neon creates a default database. Open **Databases** → **New Database** and add
   a second one so you have **both**:
   - `ledgercore`  → used by wallet-service
   - `ledgercore_ledger` → used by ledger-service
3. Open **Connection Details**. For each database, note the host, user, password.
   Build the **JDBC URL** for each (SSL is required by Neon):

   ```
   jdbc:postgresql://<host>/ledgercore?sslmode=require
   jdbc:postgresql://<host>/ledgercore_ledger?sslmode=require
   ```

   Keep the **username** and **password** separately — you'll paste them into Render.

> No SQL to run by hand: Flyway creates all tables automatically on first startup.

---

## 3. Kafka — Upstash (managed, SASL/SSL)

1. Sign in at <https://console.upstash.com> → **Kafka** → **Create Cluster**
   (single region, free tier).
2. Create **two topics** (managed tiers don't auto-create):
   - `ledgercore.transactions` — partitions: **3**
   - `ledgercore.transactions.DLT` — partitions: **3**
3. Open the cluster → **Details / Connect**. Note:
   - **Bootstrap endpoint** → `KAFKA_BOOTSTRAP_SERVERS` (e.g. `xxx.upstash.io:9092`)
   - **Username** and **Password** (SASL/SCRAM)
4. Build the JAAS config string (single line, keep the trailing `;`):

   ```
   org.apache.kafka.common.security.scram.ScramLoginModule required username="YOUR_USERNAME" password="YOUR_PASSWORD";
   ```

   This becomes `KAFKA_SASL_JAAS_CONFIG`. Use `KAFKA_SECURITY_PROTOCOL=SASL_SSL`
   and `KAFKA_SASL_MECHANISM=SCRAM-SHA-256`.

> Redpanda Cloud works the same way — create the cluster and the two topics, then
> use its bootstrap URL and SASL credentials.

---

## 4. Render — deploy from the Blueprint

1. Sign in at <https://dashboard.render.com>.
2. **New** → **Blueprint** → connect your GitHub repo. Render reads `render.yaml`
   and proposes: an env-var group `ledgercore-shared` and three web services
   (`wallet-service`, `ledger-service`, `api-gateway`).
3. Render prompts for every `sync: false` value. Fill them in:

   **Env-var group `ledgercore-shared`** (shared by all services)
   | Key | Value |
   |---|---|
   | `JWT_SECRET` | a random string **≥ 32 characters** (same everywhere) |
   | `KAFKA_BOOTSTRAP_SERVERS` | from Upstash |
   | `KAFKA_SASL_JAAS_CONFIG` | the JAAS string from step 3.4 |

   **wallet-service**
   | Key | Value |
   |---|---|
   | `SPRING_DATASOURCE_URL` | JDBC URL for `ledgercore` |
   | `SPRING_DATASOURCE_USERNAME` / `_PASSWORD` | Neon creds |

   **ledger-service**
   | Key | Value |
   |---|---|
   | `SPRING_DATASOURCE_URL` | JDBC URL for `ledgercore_ledger` |
   | `SPRING_DATASOURCE_USERNAME` / `_PASSWORD` | Neon creds |

4. Click **Apply**. Render builds each Dockerfile in the cloud and deploys.
   Watch the logs; each service becomes **Live** once `/actuator/health` passes.
5. **Wire the gateway to the services.** Copy the public URLs of the two backend
   services (e.g. `https://wallet-service-xxxx.onrender.com`), then open
   **api-gateway → Environment** and set:
   - `WALLET_SERVICE_URI` = the wallet-service URL
   - `LEDGER_SERVICE_URI` = the ledger-service URL

   Save — the gateway redeploys.

---

## 5. Verify (in the browser)

Use the wallet-service Swagger UI (public): `https://wallet-service-xxxx.onrender.com/swagger-ui.html`,
or send the same requests through the gateway with a browser REST tool.

1. **Health:** open `…/actuator/health` on each service → `{"status":"UP"}`.
2. **Get a token:** `POST /api/v1/auth/token` with body `{"username":"alice"}`.
   Copy the `token`. For admin calls use `{"username":"admin","roles":["ADMIN"]}`.
3. **Create a wallet:** `POST /api/v1/wallets` with `Authorization: Bearer <token>`
   and body `{"currency":"USD"}`. Note the returned `id`.
4. **Top up:** `POST /api/v1/wallets/{id}/credit` with header `Idempotency-Key: k1`
   and body `{"amount":"100.00","currency":"USD"}`.
5. **Transfer:** create a second wallet, then `POST /api/v1/transfers`
   (`Idempotency-Key: k2`) with `fromWalletId`, `toWalletId`, `"amount":"25.00"`,
   `"currency":"USD"`.
6. **Ledger caught up:** on ledger-service (ADMIN token),
   `GET /api/v1/ledger/reconciliation` → `"balanced": true`. This proves the
   outbox → Kafka → ledger projection worked end-to-end.

---

## 6. Troubleshooting

- **Service won't start / DB errors** — check `SPRING_DATASOURCE_URL` includes
  `?sslmode=require` and points at the right database (`ledgercore` vs
  `ledgercore_ledger`).
- **No ledger entries appear** — confirm the two Kafka topics exist and the
  `KAFKA_*` values match on wallet-service and ledger-service; check the DLT
  topic for poison messages.
- **401 everywhere** — `JWT_SECRET` must be identical (and ≥ 32 chars) on the
  gateway and both services.
- **First request is slow** — free Render services sleep when idle and cold-start
  on the next request; retry once.
- **Gateway 503** — the circuit breaker tripped because a backend was waking up;
  retry after a few seconds.
