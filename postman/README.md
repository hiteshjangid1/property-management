# Postman demo collection

`Property-Management.postman_collection.json` runs the whole Phase 0–8 backend in order:
portfolio → lease → billing → maintenance/vendor → owner payout → compliance → integrations →
reporting.

## Run

1. Start the demo profile from the repository root:

   ```powershell
   .\gradlew bootRun --args="--spring.profiles.active=demo"
   ```

2. Import the collection into Postman and run all folders in order (Collection Runner, one
   iteration). Or run headless:

   ```powershell
   npx.cmd --yes newman run .\postman\Property-Management.postman_collection.json
   ```

3. The login request stores `accessToken`; every later request stores the IDs it creates, so
   folders must run in order. Tenant, owner, vendor and technician requests switch to their own
   bearer token automatically.

## Variables

| Variable | Default | Notes |
| --- | --- | --- |
| `baseUrl` | `http://localhost:8080/api/v1` | Change if you use another port |
| `adminEmail` / `adminPassword` | `admin@example.com` / `ChangeMe123!` | Seeded bootstrap admin |
| `invitedPassword` | `Str0ngPassw0rd!` | Used when accepting invitations |
| `webhookSecret` | `demo-webhook-secret` | Must match `app.gateway.webhook-secret` |
| `period` | `2026-12` | Billing period used by the demo |
| `today` | `2026-12-03` | Receipt/invoice date used by the demo |

## Fixtures

- `fixtures/opening-balances.csv` — balanced ₹12,000 opening entry.
- `fixtures/lease-agreement.png` — stand-in executed agreement for the document/e-sign flow.

The upload requests reference `postman/fixtures/...` relative to the repository root. If your
Postman installation cannot resolve that path, pick the file manually in the request body and
save it.

## Webhook signature

The Razorpay request computes `X-Razorpay-Signature` in a pre-request script as the hex
HMAC-SHA256 of the exact raw request body using `webhookSecret`. Changing the body without
recomputing the signature will be rejected by the server, which is the point of the test.

## Reset

Stop the app, delete `demo-data` and `demo-storage`, and restart. Flyway rebuilds the schema and
the bootstrap admin is seeded again.
