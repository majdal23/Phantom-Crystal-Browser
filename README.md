# Phantom Crystal Browser

A lightweight Android browser starter built with Kotlin and Android WebView.

## Included
- Address bar and basic browser navigation
- HTTPS-first navigation for typed hostnames
- Android WebView Safe Browsing where supported
- Mixed-content blocking and restricted local file/content access
- Third-party cookie control
- Clear cookies, cache, storage, forms, and browsing history
- GitHub Actions workflow that builds and uploads a debug APK

## Important limitations
This project does not spoof device identity, fabricate human behavior, bypass survey eligibility or anti-fraud checks, or guarantee undetectability. Android WebView does not expose a standard per-app SOCKS5 proxy setting. Proxy routing, DNS behavior, WebRTC exposure, and network isolation require separate platform-level design and independent testing; no leak-free claim is made.

## Build
Open this project in Android Studio, or run:

```bash
gradle --no-daemon assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions also builds the APK on pushes and manual workflow dispatch. Download the artifact named `phantom-crystal-debug-apk` from the successful workflow run.


Build workflow is configured under `.github/workflows/android-apk.yml`.
