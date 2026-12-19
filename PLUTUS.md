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

## v0.1.2 personal release

Personal output version 114 / 0.1.2. Main-tab switches are immediate instead of
crossfading two full-screen destinations; push/pop and predictive-back
animations stay intact. The main navigation blur source is skipped when the
existing Blur Effects preference is off. Home and ledger loading skeletons
keep their geometry but use static fills rather than independent continuous
shimmer animations. No intentional delay is added.

The Recents task description supplies a decoded Torque bitmap rather than a
resource ID, as a fallback for OEM task switchers. MIUI may still use its own
cached launcher icon; remove the task from Recents and reopen, or reboot.
Do not clear launcher data or uninstall Plutus for this.

Same application ID, signing identity, database, parser, backup format,
permissions and release optimisations as v0.1.1. Export a full backup and
install in place. Runtime performance and the MIUI icon must be confirmed on
the target device.

## v0.4.0-alpha1 — Cloud authentication preview

Personal output version 115, same package and signing key. Google Sign-In is
opt-in from Data Management > Plutus Cloud. Firebase is initialised only when
the personal user opens that dialog. Other build variants compile a no-op
component and do not include the new Google/Firebase SDKs. Existing local
backups, data and SMS tracking are unchanged.

The personal build needs the public Firebase client configuration in the
`PLUTUS_FIREBASE_CONFIG_B64` GitHub Actions secret. No cloud admin credentials
are necessary. The workflow also produces a separate static web hosting
artifact, which verifies Google Sign-In with transient browser auth state.

This preview intentionally has no Firestore client, sync, upload, restore or
display of financial data. Keep Firestore rules denying all access. Test the
same Google account on Android and web, and confirm one user entry in
Firebase Authentication before implementing encrypted sync.
