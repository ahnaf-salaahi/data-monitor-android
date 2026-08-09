# Data Monitor

Data Monitor is a lightweight, Android-only data allowance and network-usage monitor. It stores everything locally, supports multiple SIM and WiFi package records, and provides a resizable home-screen widget without accounts, ads, analytics, or a backend.

> Beta software: Android network statistics and device-specific telephony behavior vary. Do not treat Data Monitor as a carrier billing record.

## Features

- Detects active mobile and WiFi connections using supported Android APIs
- Detects active SIM subscriptions and the current mobile-data subscription when Android exposes them
- Supports dual-SIM devices, SIM display names, and separate package records
- Saves WiFi profiles by SSID and supports limited or unlimited plans
- Supports multiple packages per profile with names, priority, allowance, bonus, validity, and price
- Preserves usage baselines when package metadata is edited
- Shows aggregate mobile/WiFi usage, today usage, history, plan status, and estimated remaining data
- Includes a responsive Jetpack Glance widget with package balances, expiry dates, actions, and manual refresh
- Offers optional low-data, expiry, and high-usage notifications
- Opens Android's supported Internet panel/settings for connection controls
- Works locally and offline after Android grants the required access

## Screenshots

| Dashboard | Packages | Large widget |
|---|---|---|
| ![Dashboard setup and connection view](docs/screenshots/Dashboard.png) | ![SIM package management](docs/screenshots/Packages.png) | ![Large responsive home-screen widget](docs/screenshots/Large-Widget.png) |

| History | Settings |
|---|---|
| ![Usage and package history](docs/screenshots/History.png) | ![Permission and notification settings](docs/screenshots/Settings.png) |

## Android support

- Minimum: Android 10 / API 29
- Target and compile SDK: Android 16 / API 36
- UI: Kotlin, Jetpack Compose, Material 3
- Storage: Room and DataStore

Behavior can differ across Samsung, Xiaomi, Oppo, Vivo, Huawei, and other manufacturer Android variants, especially for background work, subscription reporting, WiFi identification, and widgets.

## Dual-SIM behavior

Data Monitor reads active subscriptions with `SubscriptionManager` after Phone/SIM access is granted. It uses the public active-data-subscription API where available. Android does not give ordinary apps a universally reliable, carrier-grade per-SIM usage counter. Data Monitor therefore attributes changes in Android's aggregate mobile counter to locally observed connection sessions and marks that attribution as estimated.

Switches made while the process is stopped, delayed Android accounting, VPN traffic, and manufacturer behavior can reduce attribution accuracy.

## WiFi behavior

The connected SSID is read where Android permits it. Location permission and enabled system location services may be required depending on Android version and manufacturer. Android does not provide a reliable historical per-SSID usage counter to normal apps, so saved-WiFi attribution is also estimated from observed sessions.

## Widget

The responsive widget supports compact, medium, and tall layouts. It refreshes:

- when relevant data changes in the app;
- when the active connection changes while observed;
- when the app resumes;
- when the user taps Refresh; and
- approximately every two hours through WorkManager, subject to Android scheduling and battery restrictions.

Widgets are not real-time services. Android may delay both WorkManager execution and network-stat updates.

## Install from an APK

1. Download the APK from the GitHub release you trust.
2. Verify its published SHA-256 checksum.
3. Allow installation from that source when Android asks.
4. Install and open Data Monitor.
5. Follow the setup guide below.

Debug APKs are intended for testing. Future signed releases should publish reproducible checksums and never expose signing material.

## First setup

Read [the setup guide](docs/SETUP_GUIDE.md) or the printable PDF in `docs/Data-Monitor-Setup-Guide.pdf`.

At minimum:

1. Grant Usage Access in Android Special app access.
2. Grant Phone/SIM access for subscriptions.
3. Grant location access when WiFi SSID identification is needed.
4. On restrictive devices, open App info > Battery and allow unrestricted/background activity for more reliable widget refreshes.
5. Open Packages and add the current remaining allowance for each profile.

## Build from source

Requirements:

- Android Studio with Android SDK 36
- JDK 17

Clone the repository, create your own untracked `local.properties` with the SDK path, then run:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Permissions

| Access | Why it is used | Required? |
|---|---|---|
| Network state | Detect the active transport and connection changes | Core detection |
| Usage Access (`PACKAGE_USAGE_STATS` app-op) | Query Android aggregate network statistics | Required for usage totals |
| Phone state | Read active SIM subscriptions, slots, and carrier names | Optional; required for SIM details |
| Location | Allow Android to reveal the current WiFi SSID on supported versions/devices | Optional |
| WiFi state | Read supported WiFi connection information | Core WiFi detection |
| Notifications | Show enabled package warnings on Android 13+ | Optional |

Data Monitor does not request root, SMS access, accessibility access, `MODIFY_PHONE_STATE`, or privileged telephony permissions.

## Known Android limitations

- Aggregate mobile/WiFi totals come from `NetworkStatsManager`; they are not carrier billing records.
- Exact historical per-SIM and per-SSID totals are not generally available to normal apps.
- The active data SIM can be unavailable or delayed on some devices.
- WiFi SSID can be hidden when permission, location services, or manufacturer policy prevents disclosure.
- Hotspot/tethering traffic is included only when Android reports it in accessible aggregate buckets.
- Usage can be reported late or corrected by Android.
- Connection switches while Data Monitor is not observing cannot be assigned at the exact boundary.
- Background refresh is approximate and can be delayed by Doze or manufacturer battery controls.
- The app cannot toggle mobile data or switch the default data SIM directly; it opens supported Android controls.

## Privacy

Data Monitor has no account, cloud service, ads, or analytics. Profiles, plans, sessions, preferences, and calculated usage remain in the app's local storage. See [PRIVACY.md](PRIVACY.md).

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

## Reporting issues

Use the GitHub issue tracker and include:

- manufacturer and model;
- Android version;
- single/dual-SIM configuration;
- whether active SIM switching and WiFi identification worked;
- expected versus observed usage;
- hotspot involvement;
- widget and battery behavior; and
- reproduction steps with secrets and personal identifiers removed.

For security reports, follow [SECURITY.md](SECURITY.md).

## License

Data Monitor is available under the [MIT License](LICENSE).
