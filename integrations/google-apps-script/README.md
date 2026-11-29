# Google Sheets order sync

This integration mirrors committed order completions from PostgreSQL into a Google Sheet. PostgreSQL remains the system of record; the integration runs after the payment transaction commits and cannot roll back or replace that transaction. The synchronized fields are order ID, payment ID, amount, completion time, and request ID. Customer details and payment credentials are not sent.

## Deploy with clasp

The Apps Script manifest is versioned in this directory. It configures the V8 runtime, the spreadsheet scope, and a web app that executes as the deploying account. Anonymous web access is required because the backend calls the endpoint without a Google session; every request must include the high-entropy `SYNC_TOKEN` checked by the script. Google Workspace administrators may prohibit anonymous deployments.

1. Install workspace dependencies with `pnpm install --frozen-lockfile`.
2. Authenticate the Google account that owns or can edit the destination spreadsheet with `pnpm sheets:login`.
3. Create a standalone Apps Script project with `pnpm sheets:create`. For an existing Apps Script project, configure its local `.clasp.json` with that project ID instead; do not push until its remote contents are reviewed because `clasp push` replaces the remote project files.
4. Push and publish the web app with `pnpm sheets:personal:push` and `pnpm sheets:personal:deploy` when using the personal account configured for this workspace. Save the resulting `/exec` URL for the backend configuration.
5. In the Apps Script project's **Project Settings → Script Properties**, set `SPREADSHEET_ID` to the destination spreadsheet ID and `SYNC_TOKEN` to a unique random secret. Keep these values out of source control.
6. From the Apps Script editor, select and run `initializeOrderSync` once. Review and grant the spreadsheet authorization prompt for the deploying account.

`clasp` OAuth files and the local project ID are ignored by Git. Deployment runs as the authenticated Google user and may prompt that user to authorize spreadsheet access. The manifest and source code are reproducible; Google account authorization, Script Properties, and the target spreadsheet remain account-specific configuration.

## Configure the application

Set `GOOGLE_SHEETS_WEB_APP_URL` and `GOOGLE_SHEETS_SYNC_TOKEN` in the local environment used to start the backend. Use the same token as the Apps Script `SYNC_TOKEN`. The integration is disabled when either value is empty. Never place the token in the frontend, a committed properties file, or a log.

After a successful order payment commits, the application sends one `ORDER_COMPLETED` event to the script. The script validates the token and event, then inserts or updates the row by order ID so retries are idempotent. An Apps Script error or unreachable endpoint is logged with the order ID and request ID; it does not change the already committed PostgreSQL result.

## Verify the integration

1. Configure the backend environment with the deployed web app URL and the same `SYNC_TOKEN` value, then restart the backend.
2. Complete a simulated payment through the normal order flow.
3. Confirm a matching row appears on the `CompletedOrders` sheet, including the same request ID as the API response/log.
4. Retry the same event and confirm the existing order row is updated rather than duplicated.

The repository contains the editable Apps Script source and setup procedure. A deployment, Google authorization, or successful exchange is not claimed until these steps have been completed in the user's Google account.
