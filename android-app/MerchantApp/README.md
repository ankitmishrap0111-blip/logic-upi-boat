# Merchant Demo Android App

Kotlin + Jetpack Compose merchant demo, using CameraX and ML Kit for QR scanning and OkHttp for backend REST/WebSocket communication.

## Build and run

Open this directory in Android Studio, install SDK Platform 35 when prompted, sync Gradle, then run `app` on a camera-enabled emulator or device. Android Studio includes a compatible Java runtime.

The emulator uses `http://10.0.2.2:3000` by default to reach the development computer. Override it for a physical device:

```sh
gradle -p android-app/MerchantApp :app:installDebug -PBACKEND_BASE_URL=http://192.168.1.20:3000 -PMERCHANT_ID=SHOP001
```

Substitute the development computer's LAN IP and ensure the backend is listening on port 3000. The debug/demo manifest permits cleartext HTTP; production must use HTTPS/WSS and authenticated transport.

## Permissions and behavior

- `CAMERA` — requested at scan time.
- `POST_NOTIFICATIONS` — requested on Android 13+.
- `INTERNET` — REST and WebSocket transport.

Only UPI `upi://pay` QR data is parsed. `pa` is required; `pn`, `am`, `cu`, and `tn` are optional. An invalid QR is rejected and scanning remains available. Scanning never initiates or proves a payment. Fixed amounts are prefilled; open amounts can be entered by the operator. Simulation accepts INR only and sends integer paise to the demo backend.

WebSocket events are validated and deduplicated by transaction ID. Notification/sound delivery is best effort while the process is active; a WebSocket-only app cannot promise background delivery.

## Tests

UPI parser JVM tests: `gradle -p android-app/MerchantApp :app:testDebugUnitTest` (or run `testDebugUnitTest` from Android Studio). Camera scanning should additionally be exercised on an emulator camera feed or device.
