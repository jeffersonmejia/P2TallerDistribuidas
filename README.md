# Restaurant DBMS

A local restaurant-order application for demonstrating PostgreSQL transactions, SOLID, Proxy, Observer, Adapter, Circuit Breaker, and controlled error handling. Payment authorization is simulated and never charges real money.

## Requirements

- Java 25 and Maven 3.9+
- Node.js 20.19+ and pnpm 10+
- Docker Desktop or Docker Engine with Compose v2
- Google Apps Script and a Google spreadsheet only when enabling the optional Sheets mirror

## Local setup

1. If `.env` does not exist, copy `.env.example` to `.env`. If it already exists, add the required variables from `.env.example` without replacing existing local values. Set the same strong local secret for `POSTGRES_PASSWORD` and `DB_PASSWORD`, and distinct values for `LAB_READER_PASSWORD` and `LAB_OPERATOR_PASSWORD`. Keep `.env` private.
2. Start PostgreSQL: `docker compose up -d postgres`.
3. Install JavaScript workspace dependencies from the repository root: `pnpm install`.
4. Start the local simulator from the repository root: `pnpm simulator:start`. To enable simulator fault controls, set `PAYMENT_SIMULATOR_DEMO=true` in the shell first. The simulator listens on `127.0.0.1:8090`.
5. Start the backend: `./scripts/start-backend.ps1 -Profile demo`. Flyway creates the schema and seed data on first startup. Health check: `http://127.0.0.1:8080/api/health`.
6. Start the frontend from the repository root: `pnpm client:dev`. Vite prints its local URL.

For ordinary local use, start the backend with `./scripts/start-backend.ps1 -Profile local`. The demonstration controls are only registered in the `demo` profile. Docker Compose runs PostgreSQL only; the backend, UI, and payment simulator run locally on loopback.

## API security and errors

The regular order and catalog API remains available for the local application. Laboratory reads require HTTP Basic credentials for the `LAB_VIEWER` role. Executing laboratory scenarios additionally requires the `LAB_OPERATOR` role. The Laboratory page has a credential form; the password remains in page memory and is cleared from the input after submission. Configure the credentials through `LAB_READER_USERNAME`, `LAB_READER_PASSWORD`, `LAB_OPERATOR_USERNAME`, and `LAB_OPERATOR_PASSWORD`; blank passwords disable that account. The fixed audit actor `DEMO_OPERATOR` is not a login or credential. State-changing laboratory requests use a CSRF cookie and header.

The API applies an in-memory per-client rate limit configured with `API_RATE_LIMIT_MAX_REQUESTS` and `API_RATE_LIMIT_WINDOW_SECONDS`. Health checks are excluded. Error responses use `status`, `code`, `message`, and `requestId`; client messages are in Spanish and omit internal diagnostics. The `X-Correlation-ID` header value is returned as `requestId` and included in server logs.

Known errors include validation (400), authentication (401), authorization (403), missing resource (404), business or persistence conflict (409), rate limit (429), unexpected server error (500), invalid upstream response (502), temporary dependency/database unavailability (503), and upstream timeout (504).

In the `demo` profile, `POST /api/demo/laboratory/constraint-violation` attempts an invalid audit insert that violates the actual PostgreSQL check constraint. With operator credentials and the CSRF token issued by `GET /api/csrf`, it should return safe HTTP 409; the failed row must not persist. `DatabaseConstraintHttpIntegrationTest` reproduces the request against an isolated PostgreSQL container. `DatabaseUnavailableHttpIntegrationTest` pauses a dedicated PostgreSQL container, verifies HTTP 503, restores it, and verifies the API returns HTTP 200 again.

## Orders and payments

The UI supports searching and paging orders, creating orders, viewing details, replacing items, logical cancellation before payment, and simulated payment confirmation. The backend recalculates totals from current menu prices. The Adapter maps the internal payment port to the simulator's intentionally different HTTP contract. The Proxy records attempts; two independent observers process committed completion events after the database transaction commits.

| Method | Route | Purpose |
| --- | --- | --- |
| `GET` | `/api/orders?page=0&size=20&search=` | Search and page orders |
| `GET` | `/api/orders/{id}` | Read order details |
| `POST` | `/api/orders` | Create a pending order |
| `PUT` | `/api/orders/{id}/items` | Replace items on a pending order |
| `DELETE` | `/api/orders/{id}` | Logically cancel a pending order |
| `POST` | `/api/orders/{id}/payments` | Authorize and confirm a simulated payment |
| `GET` | `/api/customers?search=` | Search customers |
| `GET` | `/api/catalog/menu-items?search=` | Search menu items |
| `GET` | `/api/audit/events?limit=100` | Read audit events |

The Circuit Breaker settings are `PAYMENT_BREAKER_WINDOW_SIZE`, `PAYMENT_BREAKER_MINIMUM_CALLS`, `PAYMENT_BREAKER_FAILURE_THRESHOLD`, `PAYMENT_BREAKER_OPEN_WAIT_MS`, and `PAYMENT_BREAKER_HALF_OPEN_CALLS`. In demo mode, the simulator's `/api/control/failures` and `/api/control/availability` endpoints can produce actual dependency failures.

## Google Sheets mirror

The optional integration mirrors completed orders after PostgreSQL commits. It sends order ID, payment ID, amount, completion time, and request ID; it does not send customer data. Configure `GOOGLE_SHEETS_WEB_APP_URL` and `GOOGLE_SHEETS_SYNC_TOKEN` in the local backend environment. See [`integrations/google-apps-script/README.md`](integrations/google-apps-script/README.md) for Apps Script deployment and spreadsheet setup. The integration is disabled until configured and authorized in the user's Google account; no deployed endpoint or successful exchange is implied by this repository.

## Database and migrations

Original SQL is preserved in `database/original/`, with attribution and migration notes. Flyway runs the schema, seed, and extension migrations; it does not run the destructive example-query script. Hibernate uses `ddl-auto=validate`. Do not manually replay original SQL against an already migrated database.

PostgreSQL is published only on loopback. To stop it, run `docker compose down`. To delete the local database volume deliberately, run `docker compose down -v`.

To reproduce database unavailability against the local lab database, run `docker compose stop postgres`, request `GET http://127.0.0.1:8080/api/orders`, and confirm a safe HTTP 503 response with `code: DATABASE_UNAVAILABLE`. Restore PostgreSQL with `docker compose start postgres`, wait until it is healthy, then repeat the request and confirm HTTP 200. The `DatabaseUnavailableHttpIntegrationTest` performs the same interruption against an isolated Testcontainers PostgreSQL instance and always unpauses it in a `finally` block.

## Verification commands

- Backend: `mvn -f app/pom.xml test` and `mvn -f app/pom.xml package` (integration tests require Docker for Testcontainers).
- Frontend: `pnpm client:lint` and `pnpm client:build`.
- Simulator: `pnpm simulator:test`.
- Apps Script protocol and idempotency: `pnpm sheets:test` (local mocks only; this does not deploy or authorize Google Apps Script).
- Compose configuration: `docker compose config`.
