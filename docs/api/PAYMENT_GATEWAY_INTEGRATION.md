# Payment Gateway Integration (Razorpay & Cashfree)

RailConnect talks to the **official** Razorpay and Cashfree APIs. There is no simulated gateway and
no client-side shortcut: a payment is only ever marked `CAPTURED` after the provider confirms it.

---

## 1. Architecture

```
Browser                     payment-service (:4004)                 Provider
   │                                  │                                 │
   │ POST /api/v1/payments            │                                 │
   ├─────────────────────────────────►│  create order / session         │
   │                                  ├────────────────────────────────►│
   │  {paymentId, gatewayOrderId,     │                                 │
   │   keyId | paymentSessionId}      │◄────────────────────────────────┤
   │◄─────────────────────────────────┤                                 │
   │                                  │                                 │
   │ open provider SDK (real checkout)│                                 │
   ├──────────────────────────────────────────────────────────────────►│
   │  client result                   │                                 │
   │                                  │                                 │
   │ POST /api/v1/payments/verify     │  verify signature (Razorpay)    │
   ├─────────────────────────────────►│  or re-read order (Cashfree)    │
   │                                  ├────────────────────────────────►│
   │                                  │◄────────────────────────────────┤
   │  {status: CAPTURED}              │  capture if manual              │
   │◄─────────────────────────────────┤                                 │
   │                                  │                                 │
   │                          webhook │◄────────────────────────────────┤
   │                                  │  (reconciliation + refunds)     │
```

The browser **never** invents an order id, payment id or signature. Everything the checkout SDK
needs comes from `POST /api/v1/payments`.

---

## 2. Provider flows

### Razorpay — Orders API with manual capture

| Step | Call | Notes |
| :--- | :--- | :--- |
| 1 | `POST /v1/orders` | Created with `payment_capture=0` when `RAZORPAY_CAPTURE_MODE=MANUAL` |
| 2 | Checkout SDK | Browser opens with `keyId` + `gatewayOrderId` |
| 3 | Signature check | `HMAC_SHA256(order_id + "|" + payment_id, key_secret)` |
| 4 | `POST /v1/payments/:id/capture` | Only after the signature verifies |
| 5 | `payment.captured` webhook | Reconciles anything step 4 missed |

Set `RAZORPAY_CAPTURE_MODE=AUTO` to let Razorpay capture on authorization instead; the backend then
only verifies and fetches status.

### Cashfree — PG v3 with server-side confirmation

| Step | Call | Notes |
| :--- | :--- | :--- |
| 1 | `POST /pg/orders` | Returns `payment_session_id` |
| 2 | Checkout SDK | Browser opens with `paymentSessionId` + `checkoutMode` |
| 3 | `GET /pg/orders/{order_id}` | **Authoritative** — only `PAID` counts as captured |
| 4 | `PAYMENT_SUCCESS_WEBHOOK` | Reconciles late or missed confirmations |

Cashfree has **no client-side payment signature**. The browser's success callback is a hint only;
the backend re-reads the order before confirming. This is why Cashfree works without a public
webhook URL in local development.

---

## 3. Configuration

All values resolve from environment variables (see `backend/.env.example`).

| Variable | Default | Purpose |
| :--- | :--- | :--- |
| `RAZORPAY_KEY_ID` | — | Public key id; also returned to the browser |
| `RAZORPAY_KEY_SECRET` | — | Signing secret; server-side only |
| `RAZORPAY_WEBHOOK_SECRET` | — | Webhook signing secret. **Empty ⇒ webhooks rejected** |
| `RAZORPAY_CAPTURE_MODE` | `MANUAL` | `MANUAL` or `AUTO` |
| `RAZORPAY_CALLBACK_URL` | — | Optional redirect after checkout |
| `RAZORPAY_ENABLED` | `true` | Toggle the provider |
| `CASHFREE_APP_ID` | — | Cashfree App ID |
| `CASHFREE_SECRET_KEY` | — | Cashfree secret; also the webhook signing key |
| `CASHFREE_ENV` | `SANDBOX` | `SANDBOX` or `PRODUCTION`; selects REST base URL and SDK mode |
| `CASHFREE_API_VERSION` | `2023-08-01` | `x-api-version` header |
| `CASHFREE_RETURN_URL` | — | Where Cashfree returns the customer |
| `CASHFREE_ENABLED` | `true` | Toggle the provider |

### Fail-closed behaviour

A credential is treated as **unusable** when it is blank or still contains `placeholder`, `mock`, or
`changeme`. In that state:

- the provider refuses to create an order (`PROVIDER_NOT_CONFIGURED`), and
- signature verification returns `false` rather than being skipped.

This replaces the previous behaviour where a placeholder secret silently disabled verification.

---

## 4. Webhook endpoints

| Provider | Endpoint |
| :--- | :--- |
| Razorpay | `POST /api/v1/webhooks/razorpay` |
| Cashfree | `POST /api/v1/webhooks/cashfree` |

Both are **public** (they carry no `X-User-*` headers) and must be reachable from the internet.

### Signature schemes

- **Razorpay** — `X-Razorpay-Signature: HMAC_SHA256(rawBody, webhookSecret)`
- **Cashfree** — `Base64(HMAC_SHA256(x-webhook-timestamp + rawBody, clientSecret))`, compared in
  constant time

An invalid or missing signature is rejected with `INVALID_WEBHOOK_SIGNATURE`. Webhook bodies are
never trusted without verification.

### Local development

Webhooks need a public URL. Expose the payment service with a tunnel:

```powershell
# Example with a generic tunnel; any equivalent works
ngrok http 4004
```

Then register `https://<tunnel-host>/api/v1/webhooks/razorpay` in the Razorpay dashboard
(Settings → Webhooks) and copy the signing secret into `RAZORPAY_WEBHOOK_SECRET`.

Recommended Razorpay events: `payment.authorized`, `payment.captured`, `payment.failed`,
`refund.created`, `refund.processed`, `refund.failed`.

For Cashfree, register the same path under Developers → Webhooks; the secret key doubles as the
webhook signing key.

> The server-side verify endpoint means **local testing works without a tunnel** — webhooks only add
> reconciliation for events that arrive late or after a crash.

---

## 5. API contract

### `POST /api/v1/payments`

Requires an `Idempotency-Key` header (or `idempotencyKey` in the body).

```json
{
  "bookingId": "bkg_123",
  "pnr": "4820193850",
  "amount": 1228.00,
  "currency": "INR",
  "paymentGateway": "RAZORPAY",
  "paymentMethod": "UPI",
  "customerName": "Asha Menon",
  "customerEmail": "asha@example.com",
  "customerPhone": "9876543210"
}
```

Response (`201`):

```json
{
  "success": true,
  "data": {
    "paymentId": "8f14e45f-...",
    "bookingId": "bkg_123",
    "pnr": "4820193850",
    "amount": 1228.00,
    "currency": "INR",
    "paymentGateway": "RAZORPAY",
    "gatewayOrderId": "order_Nq3kL9mXaBcDeF",
    "status": "PENDING",
    "keyId": "rzp_test_XXXXXXXXXXXX",
    "paymentSessionId": null,
    "checkoutMode": null,
    "manualCapture": true
  }
}
```

For Cashfree, `keyId` is `null` and `paymentSessionId` / `checkoutMode` are populated instead.

### `POST /api/v1/payments/verify`

```json
{
  "paymentId": "8f14e45f-...",
  "gatewayPaymentId": "pay_Nq3kL9mXaBcDeF",
  "gatewaySignature": "9ef4dffbfd84f1318f6739a3ce19f9d85851857ae648f114332d8401e091a8b2"
}
```

`gatewaySignature` is required for Razorpay and omitted for Cashfree. Returns `400` when
verification fails — that is an authoritative rejection, not an unknown outcome.

---

## 6. Failure semantics

| Situation | Result |
| :--- | :--- |
| Signature invalid (Razorpay) | `400`, transaction `FAILED`, no capture attempted |
| Signature valid, capture fails | Falls back to a status fetch; reports `AUTHORIZED` if not captured |
| Cashfree order not `PAID` | Status left non-terminal; client keeps polling |
| Cashfree amount mismatch | `FAILED` — guards against underpayment |
| Provider unreachable | `PROVIDER_OUTCOME_UNKNOWN`; client must **not** auto-retry |
| Credentials missing/placeholder | `PROVIDER_NOT_CONFIGURED`; no order created |
| Duplicate webhook delivery | Deduplicated on `(provider, provider_event_id)` |

The client treats a `COMPLETED` SDK callback as *"verification may now be attempted"*, never as
proof of payment. Only `CAPTURED` from the backend is treated as paid.

---

## 7. Security notes

- No card numbers, CVVs, UPI VPAs or bank credentials are collected by RailConnect. Instrument
  details are entered on the gateway's own PCI-DSS compliant page, keeping the platform out of
  cardholder-data scope.
- The frontend holds only the Razorpay **public** key id and the Cashfree payment session id.
  Neither can be used to fabricate a captured payment.
- Secrets live in `.env` only (gitignored); `.env.example` holds placeholders.
- Webhook signature failures are logged and rejected; they never mutate state.
