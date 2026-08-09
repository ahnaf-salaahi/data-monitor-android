# Contributing to Data Monitor

Thank you for helping improve Data Monitor.

## Before starting

1. Search existing issues and pull requests.
2. Open an issue before a large behavioral or database change.
3. Keep the app Android-only, local-first, and compatible with normal Play Store permissions.
4. Do not add Firebase, analytics, ads, a backend, hidden APIs, root requirements, or accessibility automation.

## Development setup

- Android Studio and Android SDK 36
- JDK 17
- An API 29+ test device or emulator

Keep `local.properties`, keystores, credentials, generated builds, and IDE state out of Git.

Run before submitting:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## Pull requests

- Keep changes focused and preserve working architecture.
- Explain Android/API assumptions and manufacturer-specific behavior.
- Add tests for pure calculations and conversions.
- Never present estimated per-SIM/per-SSID values as exact.
- Update documentation when permissions, behavior, or limitations change.
- Include before/after screenshots for user-interface changes when possible.

## Bug reports

Provide the phone manufacturer/model, Android version, SIM arrangement, permissions granted, expected behavior, actual behavior, and reproducible steps. Do not post phone numbers, subscriber identifiers, SSIDs, screenshots containing personal data, keystores, or credentials.
