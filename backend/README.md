# Demo backend

Express REST API and WebSocket broadcast service for the Merchant UPI Payment Alert System. This is demo-only: no real payment provider or bank is called.

## Run

```sh
npm install
npm test
npm start
```

Defaults: `HOST=0.0.0.0`, `PORT=3000`, `MERCHANT_ID=SHOP001`. Set these environment variables before `npm start`; `.env.example` is documentation only.

## API

- `GET /api/health`
- `POST /api/demo/payment`
- `GET /api/demo/transactions?merchantId=SHOP001&limit=100`
- WebSocket `/events`

POST body fields: `merchantId`, valid `payeeUpiId`, positive integer `amount` in paise, `mode: "DEMO"`, and optional client `transactionId`. The Android app supplies a unique ID. If omitted, the server creates one. Identical retries for an ID are idempotent and do not rebroadcast; changed details for an existing ID return 409.

Events always use `event: "DEMO_PAYMENT_SUCCESS"` and `status: "DEMO_ONLY"`. This success-style event confirms only that the simulated event was created. Transactions are held in a bounded in-memory store and are not durable.

The service is intentionally unauthenticated for local development and must not be used as a production success-event endpoint. Production requires TLS, authenticated merchant access, durable idempotency, and verified provider webhooks. `payment-provider.js` records the future provider interface but is not connected to this simulator.
