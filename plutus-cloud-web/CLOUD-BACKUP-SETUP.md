# Plutus Alpha 4.2 — scheduled cloud backup

Manual Google-authenticated backup/download and optional daily background snapshots.
No automatic uploads on upgrade or sign-in. No multi-device merges or live web
financial data. Local folder backups remain independent; Room stays at 81.

## Before enabling live data

1. Wait for the personal APK workflow to pass including the Firestore emulator
   synthetic rules tests. Install the signed APK as an update; keep local backup.
2. In the existing Firebase project, create a Cloud Firestore database in
   production (locked) mode if it does not yet exist. Do not use test mode.
3. Review and publish this folder's `firestore.rules` in the Firestore Rules tab.
   Only the exact latest/previous/probe documents and live ledger are accessible, only by
   an explicitly approved Google UID. All other client access is denied.
   No production deployment occurs in CI. If there are unrelated deployed
   rules, stop and inspect rather than overwriting them.
4. In Firebase Authentication > Users, identify the UID of your approved Google
   account. In Firestore Data, create collection `plutusCloudOwners` with a
   document whose ID is exactly that UID and boolean field `enabled` set to
   true. Never put this UID or financial data in source control or screenshots.
   Cloud client accounts cannot approve themselves.
5. On the phone: Data Management > Google account > Check cloud access.
   The check writes, reads, checksums and deletes synthetic bytes only. It
   also checks for an existing backup. Do not tap Back up now until this
   and the CI rules tests pass and the production rules are reviewed.
6. The personal APK workflow now gates release on real export, cloud codec,
   restore into disposable Room databases and repeated merge tests on an
   Android emulator. Firestore emulator rules tests separately verify access.
   No production data or Google credentials are used by these tests.
7. Keep an encrypted local backup off-device. After the workflow passes and
   the phone connection check passes, explicitly confirm the first manual
   upload. Download the backup file and keep it safe; do not clear the phone.
   If desired, enable daily backups with separate consent. They use Android
   scheduling, so the exact time is not guaranteed. Network failures retry
   with backoff; an unknown or changed cloud revision pauses the schedule.
   Manual upload, latest download, sign-out or restore pause automation. A
   successful direct merge of the latest backup can establish a recovery checkpoint.
   A fresh device must never overwrite an existing remote backup automatically.
   An already-started upload may finish after pause. CI is not a replacement
   for eventual end-to-end recovery testing against the live service.

## Data handling

There are up to two recovery snapshots per approved account: latest and its previous revision. Upload uses
a transaction comparing the previous revision, server timestamp and checksum. The old latest
is copied exactly into previous in the same commit. Existing backups cannot be replaced
by a blank ledger or an unrecognized installation (recover the latest snapshot first).
The payload is gzip-compressed and limited to 750,000 bytes (raw limit 24 MiB)
to fit Firestore's document limit; larger backups fail without replacing the
existing remote snapshot. Receipt files and licence credentials are excluded.
The full export otherwise includes stored financial SMS/notifications, user
preferences, deleted SMS records and ledger relationships. It is not
end-to-end encrypted. Firebase project administrators can access it. No
plaintext financial data is persisted by the Firestore client cache; on
download the user explicitly selects a local file destination.

On opening the cloud account panel, the app detects the latest snapshot and
offers a confirmed merge restore directly into Android. This does not delete
existing transactions; preferences may be updated. A partial recovery never
establishes a new upload checkpoint. Previous snapshots can be downloaded via
the existing file export flow. Only one previous snapshot is retained, not
unlimited history. A local encrypted backup remains the primary recovery
fallback until live recovery is verified. Two-way sync and receipt cloud
storage remain follow-up work. To revoke account access,
set the approval doc's enabled field to false. To remove stored cloud data,
delete the latest, previous, probe and live ledger docs from the console.
