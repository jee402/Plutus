# Plutus (personal Android fork)

Modified 2026-12-19 from PennyWise AI by Sarim Ahmed (https://github.com/sarim2000/pennywiseai-tracker).
Plutus is an independent derivative, not affiliated with or endorsed by the original project.
Distributed source remains AGPL-3.0; see LICENSE and TRADEMARKS.md. Original copyright notices are retained.

v0.1 is the personal fork milestone, not a change to the upstream Android versionCode/versionName.
Android identity is com.plutus.finance (standard debug: com.plutus.finance.debug).
The Android display name and brand artwork are replaced with the original Torque artwork provided by the fork owner.
The upstream web/iOS projects, protocol identifiers, license text, database and backup formats remain unchanged.

## v0.1.1 personal release

The GitHub Actions personal workflow builds the upstream F-Droid release flavor
(R8 optimisation, resource shrinking and the committed baseline profiles).
This removes debug-only LeakCanary/StrictMode overhead and uses the upstream
open-source F-Droid entitlement implementation. Unused optional features are
left as-is; no independent licensing check is modified.

For an in-place update, the personal F-Droid release output retains
`com.plutus.finance.debug`. The workflow supplies personal output version
113 / 0.1.1 without changing the upstream release version declarations. It signs
using the same existing private key and checks the installed v0.1 public
certificate digest, the package/version, non-debuggable flag and baseline profile
before uploading. No database schema, parser, permission-flow or backup-format
changes are intended.

F-Droid omits Play billing, Play in-app review/update, and receipt-photo OCR
(Tesseract). SMS tracking, text statement imports and manual transactions remain.
Do not uninstall v0.1 to update; export a complete backup first and install with
ADB's `install -r`. If Android rejects the update, stop and report the error.
