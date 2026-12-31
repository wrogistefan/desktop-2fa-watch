# 🛡️ Desktop-2FA for Wear OS

> Investigation archive only: the 0.4.1 candidates did not resolve Samsung
> touch-keyboard input. The owner deferred this work as known issue #115.
> This branch is not an accepted fix or a published release. Published baseline:
> [v0.4.0](https://github.com/wrogistefan/desktop-2fa-watch/releases/tag/v0.4.0).

An offline TOTP authenticator for your wrist. Built with Kotlin and Jetpack
Compose for Wear OS, with a local encrypted vault designed around the
[Desktop-2FA](https://github.com/wrogistefan/desktop-2fa) file format.

🌐 **Project website:** [desktop-2fa.org](https://desktop-2fa.org/)

![Version](https://img.shields.io/badge/version-0.4.1--pre--release-blue)
![Status](https://img.shields.io/badge/status-experimental-orange)
![Minimum API](https://img.shields.io/badge/Android_API-30%2B-green)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![Build](https://github.com/wrogistefan/desktop-2fa-watch/actions/workflows/android.yml/badge.svg)](https://github.com/wrogistefan/desktop-2fa-watch/actions)

**0.4.0 is a synthetic-only experimental pre-release.** It introduces the
approved d2FA Watch visual direction and ecosystem launcher/startup branding,
password confirmation, visible vault-operation progress and an explicitly enabled
manual Desktop receiver. Ordinary debug/release builds remain offline.

**0.4.1 fixes the owner-reported one-character name-input regression in 0.4.0.**
It preserves Compose's IME text/selection while keeping suggestions/correction
and Autofill disabled. See the [patch evidence](docs/testing/release-0.4.1.md).
The original 0.4.0 artifacts/checksums are retained; both versions are synthetic-only.

The first owner-run physical transfer of 50 synthetic accounts reported **49 added /
1 skipped**. Unexpected termination errors were also reported on both applications;
cleanup and the remaining acceptance gates stay open. This is not real-secret
approval or a completed security review. See [release notes](docs/releases/0.4.0.md),
[paired evidence](docs/testing/paired-transfer-attempt-2026-12-30.md) and
[receiver build instructions](docs/transfer/receiver-debug.md).

---

The receiver-only 15-minute RAM session is a temporary test setting, with the
limitations described in [session policy](docs/session-policy.md). New sessions
still require the password. Transfer requires manual IPv4/port, a writable unlocked
Watch v2 vault, explicit Connect and separate on-watch account approval. LAN
permission requires another Connect. Import/export and synchronization remain
separate roadmap work. See the [transfer implementation status](docs/transfer/README.md).

## ✨ Features

| Feature | Description |
|---------|-------------|
| 🔐 **Vault Security** | AES-256-GCM encryption with Argon2id key derivation |
| ⏱️ **Live TOTP Codes** | Account cards with codes and countdowns refreshed every second |
| ⌚ **Wear OS Interface** | Native scrolling list with rounded account cards |
| ➕ **Manual Account Setup** | Three-step wizard with one field per screen, secret visibility, and Base32 validation |
| 🔓 **Password-only Sessions** | Enter the vault password for every session; Lock clears active access immediately |
| 🔒 **Manual Lock** | Immediately clear active access and attempt cleanup of leftover legacy credentials |
| 📴 **Offline Operation** | No registration, cloud service, or phone companion required |
| 📁 **Versioned Vault** | `.d2fa` v1 layout and cryptographic parameters match the desktop implementation |

New accounts use SHA1, 6 digits, and a 30-second period. The model and generator
also support SHA256/SHA512 and other account parameters; the current form does
not expose those settings.

---

## 📸 Screenshots

### 0.4.0 native component renders

These are native Compose test renders from the physical SM-L705F, using fixed
demonstration text. The account images show the shared card component under the
round/square layout configurations, not complete watch screens. The displayed
numerals are fixed placeholders, not generated TOTP. The progress image is a
synthetic operation illustration, not evidence of a transfer/save result.

| Account card, round layout | Account card, square layout | Operation fixture |
|:-------------------------:|:--------------------------:|:-----------------:|
| <img src="assets/screenshots/0.4.0/native-synthetic-account-round.png" width="220" alt="Native synthetic card in the round layout"> | <img src="assets/screenshots/0.4.0/native-synthetic-account-square.png" width="220" alt="Native synthetic card in the square layout"> | <img src="assets/screenshots/0.4.0/native-synthetic-progress.png" width="220" alt="Native synthetic operation progress fixture"> |

See the [release verification report](docs/testing/release-0.4.0.md). A physical
square watch was not tested; shape and density configurations were controlled
inside the native fixture. The [approved design board](docs/design/watch-v1/README.md)
remains available separately and is labeled as a prototype.

### Historical UI — Wear OS emulator

Captured from the Large Round Wear OS emulator (454 × 454), using synthetic
accounts. Duplicate names are intentional regression-test data. These are
actual application screenshots, not mockups or physical-device results.

| Live accounts | Vault actions | Empty vault |
|:-------------:|:-------------:|:-----------:|
| <img src="assets/screenshots/accounts.png" width="240" alt="Live TOTP cards for synthetic accounts with duplicate names"> | <img src="assets/screenshots/vault-actions.png" width="240" alt="Add Account and Lock Vault actions at the end of the list"> | <img src="assets/screenshots/empty-vault.png" width="240" alt="Empty vault with account and lock actions"> |

The development version adds a guided, one-field-per-screen setup:

| Account wizard | Setup key feedback |
|:--------------:|:------------------:|
| <img src="assets/screenshots/account-wizard.png" width="240" alt="Service name step with a heading above its single input"> | <img src="assets/screenshots/setup-key-validation.png" width="240" alt="Setup key step explaining that zero is not a Base32 character"> |

### Historical UI — Galaxy Watch Ultra

The wizard was also checked on a physical Galaxy Watch Ultra (SM-L705F).
See the [device report](docs/testing/galaxy-watch-ultra.md) for test results,
more screenshots, and the Samsung fullscreen-keyboard limitation.

| Single-field setup | Validation | Account added |
|:------------------:|:----------:|:-------------:|
| <img src="assets/screenshots/galaxy-watch-ultra/service-name.png" width="220" alt="Setup wizard on a physical Galaxy Watch Ultra"> | <img src="assets/screenshots/galaxy-watch-ultra/setup-key-validation.png" width="220" alt="Readable Base32 validation on Galaxy Watch Ultra"> | <img src="assets/screenshots/galaxy-watch-ultra/account-added.png" width="220" alt="Successfully added synthetic account on Galaxy Watch Ultra"> |

---

## 🚀 Quick Start

### Build and install

Open this repository in Android Studio with Android SDK Platform 37 installed.
The Gradle wrapper uses a Java 25 daemon toolchain configured in the repository.
See the [development guide](docs/development.md) for prerequisites and device setup.

```bash
./gradlew assembleDebug
adb -s <device-serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows PowerShell, use `.\gradlew.bat assembleDebug`. Install `adb` through
Android SDK Platform-Tools, or run the app directly from Android Studio.

### First use

1. Open **desktop-2fa for Wear OS** and create a vault with a strong password.
2. Keep your original vault password: Remember and automatic cached unlock are removed.
3. Tap **Add Account** and follow three steps: service name, account name,
   and setup key. Each step has one field, with Back and Cancel actions.
4. Read the current code and countdown from the account card.
5. Scroll to **Lock Vault** when finished.

The app does not currently scan QR codes or accept `otpauth://` links. Keep your
service recovery codes: the MVP has no user-facing vault backup or export flow.
The [user manual](docs/user_manual.md) covers setup, storage, and troubleshooting.

---

## 📁 Vault Lifecycle & Desktop Compatibility

The watch keeps `vault.d2fa` in its private application files directory. The
file uses the desktop v1 header, Argon2id parameters, AES-GCM layout, and JSON
field names. Normal app updates with the same application ID and signing key
retain app data; uninstalling or clearing storage removes it.

**Shared format does not yet mean a supported transfer workflow.** Automated
Python ↔ Kotlin round trips, aligned validation, and encrypted watch
import/export are tracked in [issue #10](https://github.com/wrogistefan/desktop-2fa-watch/issues/10).
See the [compatibility assessment](docs/compatibility.md) for current boundaries.

---

## 🔒 Security

- **AES-256-GCM** authenticates and encrypts the vault payload.
- **Argon2id** derives the key with 4 iterations, 128 MiB memory, and parallelism 2.
- Legacy Keystore-protected credential preferences are scheduled for cleanup;
  this version never reads them for unlock or stores new passwords there.
  The vault itself remains password encrypted.
- **Backup exclusions** cover the vault and credential preferences in the
  configured Android cloud-backup and device-transfer rules.

The watch password-strength check is a local character/length heuristic, not
the desktop app's zxcvbn evaluation. Unlock sessions are held in memory and lock
on screen off/device lock, Activity stop or 60 seconds without user input.
Every new session requires a vault password.
See the [security model](docs/SECURITY.md) for limitations.

Legacy cache removal failures show a separate warning without keeping the
vault open. Setup refuses uncertain storage and cannot replace an existing file.
Vaults with unknown JSON fields are rejected unchanged instead of losing metadata.

---

## 📚 Documentation

| Document | Description |
|----------|-------------|
| [User Manual](docs/user_manual.md) | Setup, account entry, locking, and troubleshooting |
| [Security Model](docs/SECURITY.md) | Trust boundaries, password caching, and data-loss risks |
| [Cryptography](docs/crypto.md) | Vault layout, parameters, and persistence behavior |
| [Watch UX](docs/ux.md) | Screen behavior and MVP boundaries |
| [Desktop Compatibility](docs/compatibility.md) | Source-level parity and planned import/export |
| [Development](docs/development.md) | Build, tests, emulator, and physical-device checks |
| [UI Test Reports](docs/testing/README.md) | Emulator and Galaxy Watch Ultra results, screenshots, and limitations |
| [Changelog](CHANGELOG.md) | Version history |
| [Security Reporting](SECURITY.md) | Private vulnerability disclosure |

---

## 🧪 Testing

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The unit suite includes the full RFC 6238 TOTP table, supported parameters,
controlled-time period/countdown boundaries, and unsupported-input failures.
It also covers vault round trips, wrong passwords, unsupported payload
versions, password strength, and wizard validation, navigation, and save guards. Manual emulator
checks cover duplicate/unnamed entries, scrolling, live codes, the empty state,
opening the add-account form, and manual lock. The account wizard has also been
checked on a physical Galaxy Watch Ultra; see the device report above for the
scope and remaining keyboard limitation. Full automated Python ↔ Kotlin vault
interoperability remains outstanding.

---

## 🏗️ Project Structure

```text
app/src/main/java/org/desktop2fa/desktop/watch/
├── model/          # Serializable vault and TOTP entry models
├── presentation/   # Compose screens and theme
└── vault/          # Encryption, persistence, credential cache, and TOTP

app/src/test/       # JVM unit tests
assets/screenshots/ # Emulator captures with synthetic accounts
docs/               # User and developer documentation
```

---

## 📄 License

GNU General Public License v3.0. See [LICENSE](LICENSE).

## 👤 Author & Contact

Łukasz Perek · [contact@desktop-2fa.org](mailto:contact@desktop-2fa.org)

Report bugs and feature requests through
[GitHub Issues](https://github.com/wrogistefan/desktop-2fa-watch/issues).
For vulnerabilities, follow [Security Reporting](SECURITY.md).
