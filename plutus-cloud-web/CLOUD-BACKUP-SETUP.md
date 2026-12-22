# Plutus Alpha 4.1 — staged cloud backup

This build adds manual, Google-authenticated backup and download. It does not
enable automatic uploads, silent replacement, multi-device merges or live web
financial data. Existing local backup/import works as before; Room stays at 81.

## Before enabling live data

1. Wait for the personal APK workflow to pass including the Firestore emulator
   synthetic rules tests. Install the signed APK as an update; keep local backup.
2. In the existing Firebase project, create a Cloud Firestore database in
   production (locked) mode if it does not yet exist. Do not use test mode.
3. Review and publish this folder's `firestore.rules` in the Firestore Rules tab.
   Only the exact latest/probe documents are readable/writable and only by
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
6. Test recovery with synthetic data in a disposable installation, not by
   clearing the main phone. Confirm the downloaded file can be imported
   through Data Management > Import Data. Test repeated imports before
   relying on cloud recovery for phone replacement.

## Data handling

There is one explicitly replaced snapshot per approved account. Upload uses
a transaction comparing the previous revision, server timestamp and checksum.
The payload is gzip-compressed and limited to 750,000 bytes (raw limit 24 MiB)
to fit Firestore's document limit; larger backups fail without replacing the
existing remote snapshot. Receipt files and licence credentials are excluded.
The full export otherwise includes stored financial SMS/notifications, user
preferences, deleted SMS records and ledger relationships. It is not
end-to-end encrypted. Firebase project administrators can access it. No
plaintext financial data is persisted by the Firestore client cache; on
download the user explicitly selects a local file destination.

The web preview still shows synthetic data. Automatic sync, historical
snapshots, safe first-launch recovery, larger/receipt backups and web
financial read-only access are follow-up work. Until those are tested, local
backup remains the primary recovery mechanism. To revoke account access,
set the approval doc's enabled field to false. To remove stored cloud data,
delete the latest and probe docs from the console.
