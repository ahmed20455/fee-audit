# Seller Fee Audit

A fee reconciliation and anomaly detection service. It recalculates the fee every seller transaction *should* have been charged from a rules table, flags overcharges, undercharges, zero-fee rows and duplicate billing, and sends an alert when a product category's error rate crosses a threshold.

> **Note:** all data in this project is simulated and the fee rates are illustrative. It is not connected to, or derived from, any real marketplace.

![Dashboard](docs/screenshots/dashboard.png)

| Alert | Tests |
|---|---|
| ![Alert](docs/screenshots/alert.png) | ![Tests](docs/screenshots/tests.png) |

## What it does

- **Ingests** transaction CSVs (batch inserts, per-row validation, safe to re-upload).
- **Reconciles** every transaction against a fee rules table using SQL joins and window functions.
- **Flags** four kinds of anomaly (see below) and stores them with the expected and charged fee.
- **Schedules** a reconciliation run every hour and on demand from the dashboard or API.
- **Alerts** a Discord or Slack webhook when a category's discrepancy rate exceeds a configurable threshold. Alerts are de-duplicated, so the same finding doesn't notify twice.
- **Reports** totals, flagged sellers, fee impact by anomaly type, error rate by category, and detection accuracy against known test labels.
- **Exports** all flagged transactions as CSV, with spreadsheet-formula injection protection.

## How detection works

Expected fee for a transaction:

```
expected_fee = round(sale_amount * referral_pct / 100 + fulfillment_flat, 2)
```

| Anomaly | Rule |
|---|---|
| `OVERCHARGE` | charged fee is higher than the expected fee by more than the tolerance |
| `UNDERCHARGE` | charged fee is lower than the expected fee by more than the tolerance |
| `ZERO_FEE` | charged fee is exactly zero |
| `DUPLICATE` | same seller, SKU, sale amount and fee appear again within the duplicate window (60 s by default); the later row is flagged |

Each reconciliation run is atomic (one database transaction) and guarded by a lock, so a scheduled run and a manual run can never overlap.

## Architecture

```mermaid
flowchart LR
    GEN["Data generator (Python)"] --> CSV["Transactions CSV"]
    CSV -->|"POST /api/ingest"| API
    UI["React dashboard"] -->|"/api"| API

    subgraph BACKEND ["Spring Boot backend"]
        API["REST API"]
        SCH["Hourly scheduler"]
        REC["Reconciliation"]
        ALERT["Alert service"]
        REP["Reports and CSV export"]
        API --> REC
        SCH --> REC
        REC -->|"event"| ALERT
        API --> REP
    end

    API --> DB[("PostgreSQL")]
    REC --> DB
    REP --> DB
    ALERT -->|"webhook"| HOOK["Discord or Slack"]
```

## Tech stack

- **Backend:** Java 17, Spring Boot 4.1, JdbcClient (plain SQL kept in `.sql` files), PostgreSQL 16
- **Frontend:** React 19, TypeScript, Vite 7 (no UI or chart libraries; the chart is plain SVG)
- **Packaging:** Docker, Docker Compose, nginx
- **Testing:** JUnit 5, AssertJ, Mockito

## Quick start

### Option A: everything in Docker

```bash
git clone https://github.com/ahmed20455/fee-audit fee-audit && cd fee-audit
cp .env.example .env
mkdir -p data

docker compose up -d db
python3 generator/generate_data.py
docker compose exec db psql -U feeaudit -d feeaudit -f /scripts/load.sql
docker compose --profile app up -d --build
```

Open <http://127.0.0.1:8081>. On Windows Git Bash, prefix the `docker compose exec` line with `MSYS_NO_PATHCONV=1`.

### Option B: development mode

```bash
docker compose up -d db                      # database only
python3 generator/generate_data.py           # writes data/transactions.csv and data/ground_truth.csv
docker compose exec db psql -U feeaudit -d feeaudit -f /scripts/load.sql

cd backend && mvn spring-boot:run            # API on http://127.0.0.1:8080
cd frontend && npm ci && npm run dev         # UI on http://127.0.0.1:5173
```

### Run the tests

```bash
cd backend && mvn test
```

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/ingest` | Upload a transactions CSV (`multipart/form-data`, field `file`) |
| `POST` | `/api/reconcile` | Run a reconciliation now (returns `409` if one is already running) |
| `GET` | `/api/summary?topSellers=10` | Totals, anomalies by type with fee impact, top flagged sellers |
| `GET` | `/api/categories` | Discrepancy rate per category and whether it is over the threshold |
| `GET` | `/api/accuracy` | Recall and precision against the generator's labels |
| `GET` | `/api/anomalies?type=&sellerId=&limit=&offset=` | Flagged transactions (paged) |
| `GET` | `/api/report.csv` | All flagged transactions as CSV |
| `GET` | `/actuator/health` | Health check |

## Configuration

Set in `backend/src/main/resources/application.yml`, or through environment variables where shown.

| Setting | Default | Meaning |
|---|---|---|
| `recon.cron` | `0 0 * * * *` | Reconciliation schedule (hourly) |
| `recon.amount-tolerance` | `0.01` | Fee differences up to this are treated as rounding noise |
| `recon.duplicate-window-seconds` | `60` | Window for identical charges to count as duplicates |
| `recon.category-threshold` | `0.035` | Category error rate that triggers an alert |
| `alert.webhook-url` (`ALERT_WEBHOOK_URL`) | empty | Discord or Slack webhook; when empty, alerts are only logged |
| `alert.timeout` | `5s` | Webhook connect and read timeout |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local Docker DB | Database connection |
| `SERVER_ADDRESS` | `127.0.0.1` | Interface the API listens on |

## Results on simulated data

The generator creates 12,000 clean transactions, then injects about 3% errors (and labels them) so detection can be measured.

| Anomaly type | Injected | Detected |
|---|---|---|
| Overcharge | 126 | 126 |
| Undercharge | 80 | 80 |
| Zero fee | 54 | 54 |
| Duplicate | 100 | 100 |
| **Total** | **360** | **360** |

Precision and recall are both 100% on this dataset. **Treat that as a correctness check, not a real-world accuracy claim:** the injected errors are large (15-60% off) and clearly separable. Realistic, subtle errors are on the roadmap below.

## Security notes

- Services bind to `127.0.0.1` by default; the database port is published to localhost only.
- Webhook URLs are read from an environment variable only, validated (https Discord/Slack hosts, or localhost for testing), sent with redirects disabled, and never logged.
- Seller IDs and categories come from uploaded files, so they are treated as untrusted: sanitised in alerts (no mention pings) and neutralised in CSV exports (no spreadsheet formulas).
- All SQL is parameterised. Dependencies were reviewed against current advisories (Spring Boot 4.1.x, patched Vite), npm install scripts are disabled, and the production frontend ships with a strict Content-Security-Policy.

## Runbook: when an alert fires

1. Open the dashboard and check which categories are over the threshold.
2. Check **Top flagged sellers**. A few sellers usually means a seller-specific problem; many sellers in one category suggests a wrong fee rule.
3. Pull examples: `GET /api/anomalies?type=OVERCHARGE&limit=50`, or download `/api/report.csv`.
4. Compare the affected category's row in `fee_rules` with the expected fees in the examples.
5. For clusters of `DUPLICATE`, look for upstream retries or double ingestion of the same file.
6. After correcting the source data or rules, run `POST /api/reconcile`. A new alert is sent only if the findings changed.
7. If no alert arrives, check the backend log for `Alert delivery failed` and verify the webhook URL and network access.

## Project structure

```
backend/        Spring Boot service (ingest, reconciliation, alerts, reports) and tests
frontend/       React + TypeScript dashboard, nginx config
db/             Schema, fee rules seed, load and verify scripts
generator/      Synthetic data generator with ground-truth labels
tools/          Local fake webhook receiver for manual testing
docker-compose.yml
```

## Roadmap

- [ ] Subtle, realistic anomalies (small drifts, mid-period rule changes, legitimate promotions) to measure false positives properly
- [ ] Authentication and roles before the API is exposed beyond localhost
- [ ] Deploy to AWS (EC2 with Docker Compose, CloudWatch alarm, SNS notifications), described as infrastructure-as-code
- [ ] CI with GitHub Actions: build, tests, `npm audit` and a dependency scan on every push
- [ ] Database migrations with Flyway instead of init scripts
- [ ] Integration tests for the SQL detection rules using Testcontainers
- [ ] Time-versioned fee rules (effective dates) and re-auditing past periods
- [ ] Anomaly workflow in the UI: seller drill-down, acknowledge and resolve states
- [ ] Metrics and dashboards (Micrometer, Prometheus, Grafana) and structured logs
- [ ] Ingestion from object storage (S3) instead of manual upload
- [ ] A statistical or ML layer for patterns that fixed rules cannot express

## Author

Ahmed Abdul Faheem — [GitHub](https://github.com/ahmed20455) · [LinkedIn](https://www.linkedin.com/in/ahmed-abdul-faheem/)