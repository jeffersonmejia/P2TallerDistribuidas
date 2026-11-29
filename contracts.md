# Orders, payments, and simulator contracts

## Order states

- Persistence preserves the original `Order_Status` catalog: `pending`, `in-progress`, `almost-ready`, `completed`, and `canceled`.
- The initial editable and payable state is `pending`. A confirmed payment changes it to `completed`; logical cancellation changes it to `canceled`.
- Existing rows with other statuses are not transformed during bootstrap. The application resolves `status_id` from `status_name`; IDs are not hardcoded.
- `completed` and `canceled` are terminal. Only `pending` orders can be edited or canceled. Payment requires a pending order with at least one item.

## HTTP API

The API base path is `/api`. Amounts use decimal JSON and Java `BigDecimal`; the backend recalculates totals from current catalog prices and positive integer quantities.

- `GET /api/health` returns `{ "status": "UP", "service": "restaurant-app", "timestamp": "..." }`.
- `GET /api/orders?page=0&size=20&search=` lists paginated orders.
- `POST /api/orders` accepts `{ "customerId": 1, "tableId": null, "orderType": "online", "items": [{ "itemId": 1, "quantity": 2 }] }` and creates a pending order. The original customer/table constraints still apply.
- `GET /api/orders/{orderId}` returns order detail, lines, calculated total, and status.
- `PUT /api/orders/{orderId}/items` accepts `{ "items": [{ "itemId": 1, "quantity": 2 }] }` and replaces items only while pending.
- `DELETE /api/orders/{orderId}` performs logical cancellation without deleting rows.
- `POST /api/orders/{orderId}/payments` accepts `{ "paymentMethod": "credit", "idempotencyKey": "..." }`. The client cannot supply an amount. A successful response is HTTP 201 with `{ "paymentId": 10, "orderId": 1, "amount": 25.98, "status": "completed" }`.

Errors use `{ "timestamp": "...", "status": 409, "code": "ORDER_STATE_CONFLICT", "message": "...", "requestId": "..." }`. Public messages are in Spanish and never include SQL, stack traces, provider response bodies, credentials, or internal paths. The request ID matches the `X-Correlation-ID` response header and technical logs.

The lab API uses HTTP Basic credentials configured outside source control. A `LAB_VIEWER` can inspect lab scenarios; `LAB_OPERATOR` can execute them. The rate limiter is configurable with `API_RATE_LIMIT_MAX_REQUESTS` and `API_RATE_LIMIT_WINDOW_SECONDS`. `DEMO_OPERATOR` remains a fixed audit actor, not an authenticated identity.

In the `demo` profile, `POST /api/demo/laboratory/constraint-violation` deliberately attempts an audit row rejected by the database check constraint. It is loopback-only, operator-authorized, CSRF-protected, and returns the common safe persistence-conflict response. PostgreSQL rolls the invalid insert back.

Known error mappings include validation (400), authentication (401), authorization (403), missing resource (404), business and persistence conflicts (409), rate limits (429), unexpected server failures (500), invalid upstream responses (502), temporary dependency/database unavailability (503), and upstream timeouts (504).

## Application contracts

- `PaymentGateway.authorize(orderId, amount, idempotencyKey)` returns a `PaymentAuthorization`. It does not insert a payment row or change the order. The HTTP adapter and the test fake implement this port.
- A `PaymentAuthorization` represents an external simulated authorization, not a real charge. The gateway is idempotent by `idempotencyKey`.
- The order use case performs external authorization before the short SQL transaction, then reloads and locks the order, validates its state and payment status, and persists payment plus completion atomically.
- The original `Payments` table has a unique, non-null `order_id` constraint. `OrderEntity` and `PaymentEntity` belong to separate features; a feature does not access another feature's JPA repositories directly.
- The rollback demonstration throws after order/detail/payment writes and `flush`, before commit, and is enabled only in `demo` or `test`.

## Events, audit, and Sheets mirror

- `OrderCompletedEvent(orderId, paymentId, amount, occurredAt, correlationId)` is published inside the transaction and consumed by `AFTER_COMMIT` listeners.
- `AuditObserver`, `NotificationObserver`, and `GoogleSheetsObserver` are independent subscribers. None processes events from rolled-back transactions. Notification and Sheets failures are logged after commit and do not roll back payment.
- The Google Sheets mirror sends only order ID, payment ID, amount, completion time, and request ID through Apps Script. PostgreSQL remains the system of record. See `integrations/google-apps-script/README.md` for configuration.
- The payment Proxy writes each attempt in a separate `REQUIRES_NEW` transaction, apart from the completion event and payment transaction.
- `GET /api/audit/events?limit=100` returns persisted audit events; the supported limit is 1 through 200.

## External simulator

The simulator runs locally at `http://127.0.0.1:8090` and deliberately uses a different HTTP contract from the application port.

- `POST /api/transactions` accepts `{ "value": 25.98, "code": "ORDER-1", "operationKey": "..." }`.
- An authorization response is `{ "result": "APPROVED", "reference": "SIM-..." }`; a decline is `{ "result": "DECLINED", "message": "..." }`.
- `operationKey` makes authorization idempotent. The simulator does not charge money or require credentials.
- `GET /api/health` reports process availability.
- With `PAYMENT_SIMULATOR_DEMO=true`, loopback-only controls include `GET /api/control/state`, `POST /api/control/failures` with `{ "count": 2 }`, and `PUT /api/control/availability` with `{ "available": false }`. Controls return HTTP 404 outside demo mode.
- `GET /api/demo/payments/circuit-breaker` exposes state and metrics only in the backend `demo` profile and for loopback requests.
