# Phantom Crystal Browser

A compact Android browser built with Kotlin and Android WebView. The current implementation includes a phone-sized dark interface, real multi-tab navigation, and basic privacy controls.

## Included
- Responsive Android UI with address/search bar, tab strip, add/close/select tabs, back, forward, home, and reload.
- HTTPS-first top-level navigation, mixed-content blocking, rejection of invalid TLS certificates, and Android WebView Safe Browsing where supported.
- JavaScript and cookie controls, third-party cookies disabled by default, and clear browsing data.
- A small built-in ad/analytics host blocklist. This is not a comprehensive tracker database and may occasionally affect site features.
- Shortcuts to Android Private DNS and VPN settings.
- GitHub Actions workflow to build and upload a debug APK.

## Important limitations
- Uses Android System WebView; it is not a separately bundled Chromium or Gecko engine.
- Tabs share Android WebView cookie and website storage; they are not isolated browser profiles.
- Android Private DNS is configured at the operating-system level. The app does not inject SOCKS5 proxies or implement per-tab proxy routing.
- Standard Android WebView does not expose a dependable app-level switch that guarantees prevention of all WebRTC network leaks. No leak-free claim is made.
- Device and WebView identity values are left genuine and unchanged. The app does not spoof hardware/browser fingerprints, falsify location, simulate users, or bypass eligibility, identity, or anti-fraud checks.

## Build
Open this project in Android Studio, or run:

```bash
gradle --no-daemon assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds the APK on pushes and manual workflow dispatch. Download the artifact named `phantom-crystal-debug-apk` from a successful workflow run.
