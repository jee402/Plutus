# Plutus Web — Alpha 4.4

An authenticated read-only ledger and a separate, synthetic demo. Android is
authoritative. Daily recovery snapshots remain independent from the live projection, with one previous snapshot retained.

## Release steps

1. Run **Plutus personal APK** and **Plutus Web preview** in Actions. Do not
   install a failed build or deploy before the rules tests pass.
2. In the existing Plutus Firebase project, use Firestore > Rules. Review
   Pause daily cloud backup and live publishing on Android before changing rules.
   Review the complete `firestore.rules` from this directory. It adds atomic
   previous-snapshot protection and explicit publisher takeover. Alpha 4.3
   cannot replace a snapshot under the new rules: upgrade before resuming.
   Do not replace unrelated rules. Existing approved Google accounts are reused.
3. Deploy the index exemption and hosting from the **Plutus-Cloud-Web-alpha4.4**
   workflow artifact (extract it first). The artifact includes generated public
   Firebase configuration, not service credentials. From the extracted folder:
   `firebase deploy --only firestore:indexes,firestore:rules,hosting --project YOUR_PROJECT_ID`.
   Review the project ID before deploying; do not use test-mode rules.
4. Install the personal APK as an update, retaining local data and backups.
   Open Data Management > Google account > Enable live web sync and explicitly
   accept the separate consent. Resume daily backups only after a confirmed checkpoint.
5. Open the Firebase Hosting URL and sign into the same approved Google account.
   Set and confirm a six-digit browser PIN. Refresh and confirm the lock reappears.
   Check the web overview/transactions. Confirm a normal category/tag edit is
   reflected and can be reverted; then test an ordinary new transaction and
   offline catch-up. Do not uninstall or wipe the app for this test.

## Behaviour and limits

- A Room transaction/tag observer queues work after a two-second quiet period;
  Android WorkManager requires connectivity and may delay work in background,
  notably if the OS stops the process. A 15-minute catch-up is best effort.
- Each upload compares the current projection to the server and changes only
  altered row fields, removes deleted fields, and leaves unchanged rows alone.
  First upload sends the whole projection. A Firestore document listener receives
  the full current document. Up to 4,000 records and a conservative 650 KB
  estimated size are supported; an oversized projection fails rather than truncates.
- The projection holds dates, merchants, amounts, currency, category, tags and
  reimbursement status. It does not include raw SMS, account numbers, references,
  notes or receipts. Free-text merchants/categories/tags may still be sensitive.
- All profiles are displayed together, with totals separated by currency using
  Android's counted amount and effective transaction type. The web is not yet a
  full reproduction of Android's account balances, split category breakdowns,
  budgets or goals. Those remain Android-only; demo routes remain separate.
- Cloud records are not end-to-end encrypted. Browser data is held in memory,
  and a sign-out or failed access clears it. The interface has no editing actions;
  approved owners are still permitted to write their own projection by the
  underlying Firebase rules. The publisher token prevents accidental replacement
  by another normal installation; it is not a device-authentication secret.
- Pause or restore stops future publishing (a submitted request may finish);
  the previous web doc remains accessible. To erase it, pause sync first and
  delete `plutusCloud/{uid}/live/ledger` from the Firebase console. A new install
  cannot overwrite a previous publisher's document automatically. Recover the
  latest cloud backup, review local records, enable web sync, then explicitly use
  the takeover control if a publisher conflict is reported. The previous device
  will stop publishing; this does not restore newer web-only changes.
- Google auth is in-memory; refresh requires sign-in. Google sign-in on the
  authorised hosting domain and real Android-to-web latency require live tests.

## Local checks

`npm run check` runs deterministic synthetic-data, render and ledger tests.
`npm install --prefix rules-tests --no-audit --no-fund --package-lock=false`
and `./rules-tests/node_modules/.bin/firebase emulators:exec --only firestore --project demo-plutus-alpha4 "npm --prefix rules-tests test"`
exercise owner isolation and incremental updates using synthetic records.
No production credentials or financial data are needed.
