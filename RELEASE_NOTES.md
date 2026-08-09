# Data Monitor v0.1.0-beta

Initial public testing release of the local-first Android data allowance monitor.

## Included

- Dual-SIM and active-data-subscription detection where Android permits
- WiFi connection and SSID detection where Android permits
- Local SIM/WiFi profiles and multiple named package records
- Priority-based package queue with cumulative remaining allowance
- Package edit/delete support with preserved usage baselines
- Aggregate usage history and estimated per-profile attribution
- Responsive home-screen widget and optional warnings
- Full-screen package form and in-app setup/recharge guidance

## Tester feedback requested

Please report:

- phone manufacturer and model;
- Android version;
- dual-SIM detection results;
- behavior after switching the active data SIM;
- WiFi/SSID detection results;
- usage accuracy compared with Android Settings or carrier information;
- whether hotspot/tethering traffic appeared in totals;
- widget refresh and reliability;
- battery behavior over at least 24 hours; and
- exact steps for any failure.

## Known limitations

Per-SIM and per-SSID usage attribution is estimated from locally observed sessions because normal Android apps do not receive universally reliable carrier-grade counters. Android and device manufacturers may delay usage reporting and background widget work. Hotspot inclusion depends on what Android exposes.

This beta APK is for testing and is not a carrier billing authority.
