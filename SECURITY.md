# Security Policy

## Security Model

`RecordExpenses` processes personal financial records, receipt images, optional cloud sync credentials, optional AI API keys, and PIN lock data. The app enforces the following security invariants:

- **Credential Protection (`CredentialStore` / `secure_prefs`)**: Sensitive secrets (PIN digests, AI API keys, backup passphrases, WebDAV passwords, and S3 secret keys) are stored in `secure_prefs` and excluded from Android auto-backup and device-to-device transfer via `backup_rules.xml` and `data_extraction_rules.xml`. Cloud/API credentials are encrypted using **Android Keystore AES-GCM** with the target `endpoint` bound as Additional Authenticated Data (AAD).
- **Salted PIN Startup Lock & Screen Privacy**: Startup PIN hashes use salted **PBKDF2-HMAC-SHA256** (`v2:<salt>:PBKDF2WithHmacSHA256`, constant-time `MessageDigest.isEqual` verification) with exponential lockout backoff persisted across restarts (`PinLockPolicy`), `ProcessLifecycleOwner` + `ACTION_SCREEN_ON` lock gates, external system-picker suppression (`RecordExpensesApp.suppressNextForegroundLock`), and `FLAG_SECURE` applied when paused or locked.
- **Authenticated Encrypted Backups (`REBK0002`)**: Local `.rebk` backups derive keys via **PBKDF2-HMAC-SHA256** (600,000 iterations) and encrypt streams with **Google Tink `AesGcmHkdfStreaming`** (enforcing a 512 MiB decompressed cap, 8 MiB per-text-entry cap, and 4,096 entry cap). Note that the local Room SQLite database itself is not encrypted with SQLCipher.
- **Transport & Network Boundaries**: `android:usesCleartextTraffic="false"` is enforced in `AndroidManifest.xml`, and HTTP redirects that could leak credentials (`AiChatClient`, `CloudStorageClient`) are blocked.
- **Transparent Telemetry & Optional Services Disclosure**: On-device Chinese receipt recognition bundles Google ML Kit (`text-recognition-chinese:16.0.1`); per Google ML Kit terms, images and recognized text stay on-device while the SDK may send usage and performance metrics to Google. Optional OpenAI-compatible AI parsing, system speech recognition, and BYOC WebDAV/S3 cloud sync transmit user-provided payloads only when explicitly configured and triggered.

## Supported Versions

| Version | Supported |
| :--- | :---: |
| `1.3.x` (`main` / `1.3.0-rc3`) | Yes |
| `< 1.3` | No |

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for security vulnerabilities, credential/backup encryption flaws, or PIN lock bypasses.

1. Use GitHub's **Private Vulnerability Reporting** ("Security" tab → "Report a vulnerability") on this repository, or contact the maintainer privately with reproduction steps, affected Android API level, and security impact.
2. Never attach real keystores, `keystore.properties`, real `.rebk` backups, live API keys, or personal financial databases to public issues or logs.
3. We aim to acknowledge vulnerability reports within 72 hours and deliver a verified fix with regression tests prior to public disclosure.
