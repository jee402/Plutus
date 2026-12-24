# Plutus 0.5 — transaction intelligence

Alpha 5.1 introduces a pure Kotlin evidence contract and conservative candidate-matching policy. It does not invoke that policy in the production booking pipeline or replace the existing SMS deduplication. Transaction details infer the legacy source from the stored sender, distinguish ambiguous bank aliases, and no longer display a sender as a payment reference. Existing records and backups require no schema migration.

Future stages:
- 5.2: Kotak/GPay notification adapters, explicit opt-in access and allowlisted packages; preserve SMS.
- 5.3: Gmail API adapter with separate consent, incremental retrieval, and privacy-preserving filtering; Gmail notification settings are irrelevant to API access.
- 5.4: persisted evidence identity and reconciliation; integrate matching only after testing exact references, distinct repeated payments, delayed delivery and ambiguous matches. Reference-less lookalikes must not automatically merge. Deduplicate re-delivery using durable source-event identity, never message text or a reusable notification slot alone.
- 5.5: reliability, permission revocation, offline/reboot behaviour, regression tests and recovery.

No Gmail access, notification permission expansion, Firestore rule changes, or new financial upload is introduced in 5.1. The existing upstream notification service and SMS behaviour are retained. Actual historical channels cannot be reconstructed with certainty from legacy fields.

## Alpha 5.2
Kotak 811 and Google Pay India package-specific notification review adapters reuse the existing notification listener and tracked-app consent. Only known completed English INR payment headlines are captured. Pending alerts use the existing bank notification table with processed=true from insertion, so retry processing cannot book them. Exact delivery fingerprints distinguish separate posted events; edited/reposted notifications can still appear twice for review. Dismissal clears message text and retains a fingerprint tombstone. Review shows up to 100 newest pending alerts. A manual draft is optional and never automatically linked or dismissed. SMS continues to book normally; check the ledger before manually adding. Unconfirmed review messages and tombstones are excluded from local and cloud exports; they are device-local and not recovered. No schema migration or new permission. Real GPay notification variants and device delivery still require validation.
