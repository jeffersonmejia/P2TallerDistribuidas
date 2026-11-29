# Payment simulator

A local Node.js HTTP service that simulates payment authorization. It has no third-party dependencies and never makes real charges. Node.js 20 or later is required.

## Start

From the repository root, run:

```powershell
pnpm simulator:start
```

The service listens on `127.0.0.1:8090` by default. Set `PAYMENT_SIMULATOR_PORT` to change the port. Set `PAYMENT_SIMULATOR_DEMO=true` before starting it to enable laboratory fault controls; controls are disabled by default.

## HTTP contract

`POST /api/transactions` accepts `{ "value": 25.98, "code": "ORDER-1", "operationKey": "..." }` and returns `APPROVED` with a deterministic reference. Reusing the same key and request returns the same result; reusing a key with a different amount or code returns HTTP 409. `GET /api/health` reports process availability.

In demo mode, loopback-only controls include `GET /api/control/state`, `POST /api/control/failures` with `{ "count": 2 }` to return HTTP 503 for the next authorizations, and `PUT /api/control/availability` with `{ "available": false }` to simulate temporary unavailability. The controls return HTTP 404 when demo mode is disabled.

## Tests

```powershell
pnpm simulator:test
```

Tests use the local HTTP server and Node's built-in test runner; Docker and dependency installation are not required for the simulator package.
