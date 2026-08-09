# Security Policy

## Supported versions

Security fixes are currently provided for the latest published beta or stable release.

## Reporting a vulnerability

Do not disclose a vulnerability publicly before maintainers have had a reasonable opportunity to investigate it. Use GitHub's private vulnerability reporting feature when enabled. If it is unavailable, open a minimal issue asking for a private contact channel without including exploit details or personal data.

Include the affected version, Android version, impact, reproduction steps, and any proposed mitigation. Remove subscriber identifiers, SSIDs, phone numbers, paths containing personal names, credentials, and signing material.

## Secrets and signing

The repository must never contain production keystores, private keys, passwords, API keys, signing property files, or local SDK paths. Release signing must use credentials stored outside the repository. Rotate any credential immediately if it is accidentally exposed.
