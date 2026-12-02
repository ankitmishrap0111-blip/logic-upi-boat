# Merchant UPI Payment Alert System (Demo)

This repository contains a demo-only Android merchant app and a Node.js/Express/WebSocket backend. It scans and parses UPI payment QR data, then lets the operator explicitly simulate a payment event. **No bank, PSP, UPI network, or real payment is contacted.** A scanned QR is never treated as proof of payment.

## Project layout

- `backend/` — REST endpoints, `/events` WebSocket, in-memory demo transaction store, and Node tests.
- `android-app/MerchantApp/` — Kotlin, Jetpack Compose, CameraX, ML Kit QR scanning, REST/WebSocket client, notifications, and parser unit tests.

The backend store is in memory and is reset when the process restarts. PostgreSQL and real payment-provider integration are future work.

## Requirements

- Node.js 20+ and npm.
- Android Studio with Android SDK Platform 35 and a compatible JDK (Android Studio includes a JBR).
- Android emulator or Android device with a camera. The emulator camera can use a host webcam or a virtual scene.

## Stage 1: start and test the backend

```sh
cd backend
npm install
npm test
npm start
```

By default it listens on `0.0.0.0:3000`, with merchant ID `SHOP001`. Configure `PORT`, `HOST`, or `MERCHANT_ID` in the shell if needed; `.env.example` documents the variables (the app does not load `.env` files automatically). If changing the merchant ID, pass the same ID to Android using `-PMERCHANT_ID=...`.

Endpoints:

- `GET /api/health`
- `POST /api/demo/payment`
- `GET /api/demo/transactions?merchantId=SHOP001&limit=100`
- WebSocket `ws://<backend-host>:3000/events`

Example request (amount is integer paise):

```sh
curl -X POST http://localhost:3000/api/demo/payment \
  -H 'content-type: application/json' \
  -d '{"merchantId":"SHOP001","payeeUpiId":"merchant@upi","amount":50000,"mode":"DEMO","transactionId":"DEMO-CURL-0001"}'
```

Repeated `transactionId` requests with identical details return the original event and do not rebroadcast it. Reusing an ID with different payment details returns HTTP 409. IDs are retained in a bounded in-memory store (up to 1,000 transactions).

## Stage 2: open/build Android

1. Open `android-app/MerchantApp/` in Android Studio and allow Gradle sync.
2. Select an emulator/device and run the `app` configuration.
3. For an emulator, the default backend URL `http://10.0.2.2:3000` reaches the host machine.
4. For a physical device, keep the phone and development computer on the same trusted network, make the backend reachable through the computer's LAN address, and override the URL:

   ```sh
   gradle -p android-app/MerchantApp :app:installDebug -PBACKEND_BASE_URL=http://192.168.1.20:3000 -PMERCHANT_ID=SHOP001
   ```

   Replace the example address with the computer's actual LAN IP. This requires a compatible system Gradle installation; alternatively use Android Studio's Gradle panel with the same `-PBACKEND_BASE_URL=...` project property. The app manifest permits cleartext HTTP for this local demo only; production must use HTTPS/WSS and authenticated connections.

The app requests camera access when scanning and notification access on Android 13+. The QR scanner accepts UPI `upi://pay` payloads and extracts `pa`, `pn`, `am`, `cu`, and `tn`. It supports fixed/open amount QR codes, but simulation is limited to INR. For an open-amount QR, enter the amount manually.

## Demo flow and safety

1. Start the backend and open the merchant app.
2. Tap **SCAN UPI QR**, then scan a UPI QR payload.
3. Confirm payee/UPI ID and amount, then tap **SIMULATE PAYMENT**.
4. The backend creates a `DEMO_PAYMENT_SUCCESS` event with `status: DEMO_ONLY`, broadcasts it, and stores it in memory.
5. The app validates merchant/event/status/amount fields, deduplicates transaction IDs, updates the dashboard and displays a notification/sound.

Screens and transaction history identify demo mode. The success-style result means only that a demo event was accepted—not that money moved or a bank confirmed a transaction. WebSockets are not guaranteed background delivery; this prototype does not implement a push-notification service.

## Tests

Backend API, validation, history, idempotency, and WebSocket broadcast tests:

```sh
cd backend && npm test
```

UPI URI parsing tests are under `android-app/MerchantApp/app/src/test/`. Run them from Android Studio (`app > Tasks > verification > testDebugUnitTest`) or with:

```sh
gradle -p android-app/MerchantApp :app:testDebugUnitTest
```

The project also includes a camera-based QR scanner. Physical camera testing requires an emulator camera feed or Android device; parsing unit tests do not require a camera.

## Troubleshooting

- **Emulator cannot connect:** confirm the backend is listening on port 3000 and use `10.0.2.2`, not `localhost`.
- **Physical device cannot connect:** set `BACKEND_BASE_URL` to the host computer's LAN IP, allow local port 3000 through the firewall, and ensure both devices share a trusted network.
- **Connection shows Offline:** WebSocket retries automatically while the app process is active. Check backend logs and ensure `/events` is reachable.
- **Camera view is blank:** grant camera permission, check that another app is not using the camera, and select a camera-enabled emulator image.
- **No notification:** grant notifications on Android 13+, check notification channel settings, and keep the app process running for WebSocket events.
- **Build fails during Gradle sync:** install SDK Platform 35 and use Android Studio's bundled JBR or another compatible JDK.

## Security and future real payments

This development service intentionally has no user authentication and accepts only `mode: DEMO`; do not expose it as a production payment service. Before production, add authenticated/authorized merchant identities, TLS, durable PostgreSQL idempotency, rate limits, audit logging, and strict webhook verification. Do not treat QR data, screenshots, SMS, or client-supplied events as proof of payment.

`backend/payment-provider.js` defines the future provider boundary (`createPayment`, `verifyPayment`, `processWebhook`). It is deliberately not wired to the demo event path. Real payment notifications must only be emitted after an authorized provider's server-side verification.
