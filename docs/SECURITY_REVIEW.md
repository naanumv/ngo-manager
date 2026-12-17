# Security review (independent auditor, started 2026-12-17)

The owner has an outside security auditor (an AI) reviewing NGO Manager. Everything goes through the owner. Nothing is
deployed, enforced, rewritten or paid for until the owner and the auditor agree (auditor, 2026-12-17).

## Evidence given to the auditor (2026-12-17)
Zip "NGO Manager security evidence": the rules, the rules tests and the latest results (183 tests, all passed, run
49082976366 of 13 Dec, which also deployed the current rules), build configuration and R8 rules, the manifest, the
notification server (mns-tts-bot app.py, ngo_notify.py, ngo_connections.py), the service accounts and their roles, the
update code, and the public link and SHA-256 of the published APK 0.1.246. No secret values.
Earlier mistakes corrected to the auditor: "about 230 tests" was wrong (183 in 25 groups); App Check reduces scripted
clients, it does not block them; the audit log is safe from app users only (the console and admin libraries bypass rules);
budget alerts warn, they do not cap.

## Findings and their state (all on branch `security-review`, ngo-manager and mns-tts-bot; NOT deployed)
Owner and auditor agreed (2026-12-17): approved money entries are locked everywhere, even where approval is off.
1. Approved entries: never changed. Corrected by cancelling with a reason and recording the corrected entry
   (FinanceEntry.replaces / replaceReason / replacedBy; "Correct this entry" on an approved entry). Cancelling: those
   who approve, or those who record where the entry needed no approval. A correction counted at once cancels the old
   in the same write; a waiting one cancels it when its approval completes (FinanceSource.approve). Only waiting or
   sent-back entries are changed, and say who changed them (changedBy). Whoever recorded or changed an entry last
   cannot approve or turn it down (rules notTheirOwn, FinanceMath.ownWork). "Imported" and "paid request" count as
   approved only when created.
2. Payments: each request keeps `payments`; a new payment adds its own id and exactly its amount in the same write
   (rules approvedRequest / paymentAdded); "covered" never grows alone; a change to a payment never counts again
   (FinanceMath.coveredBy / addsToRequest only for new entries).
3. Notification server: each event checks the caller's role; organisation must be active; 60 per 10 min per person.
4. Website forms: https 443 only, no user:password, public addresses only, request sent to the checked address
   itself (no DNS rebinding; certificate still checked against the name, tested against a local secure server), no
   redirects, 2 MB at most, timeouts.
5. History required: every money change (entries, requests, finance set-up) is written with a new auditLog entry in
   the same write, by the same person at the same server time, naming the record ("finance/<id>"), its id kept on the
   record as auditId. Removals in real use: "<id>-removed"; undoing an import: "undo-<importId>" first (30 minutes).
   Imports: one history entry per step of 399 entries. Not required (they never touch an amount): attaching a
   receipt, correcting a contact's spelling, linking to a budget (the app still writes history for them).
6. Settings "finance" and "reportFormat" left out of org.manage's catch-all.
7. Amounts: whole, above 0, at most 10,000,000,000 laari; 1 to 20 lines adding up to the amount (rules partsAddUp;
   the app stops adding lines at 20, FinanceMath.MOST_PARTS). A negative line inside a correct total is not refused.
8. Tests first: 9 new rules tests failed on the old rules (plus one for a 400-entry import and its undo); rules
   tests 193 pass; server tests 81 pass.
Known limits told to the auditor: imports made before entries kept their import number cannot be undone in real use;
a removal or undo that fails half-way cannot reuse its history entry (try again within 30 minutes for an undo).
New texts for translation round 11 (9 texts): see the translator files.

Later (agreed in principle by the auditor): signing key out of the repository (history cleanup only after backup and
review; key never changes), API key restrictions (separate key for the server), App Check with Play Integrity
(outside-Play settings; needs a Google Play developer account) in monitoring mode first, usage alerts, an OWASP MASVS
checklist with evidence. Paid server-side checks: investigate rules first (auditor). Commercial code protection: not needed.

## Order of release (important)
The new rules refuse money changes without a history entry. An app version from before this round cannot save money
changes once they are installed. So: the app version with these changes is published and installed by everyone first
(an important update), then the rules are installed, then the server branch is deployed.

## Working here
Since 2026-12-17 the owner allowed storage.googleapis.com, dl.google.com, services.gradle.org and plugins.gradle.org:
the rules tests run here (cd firebase/tests && npm ci && npm test) without GitHub minutes.
After the fixes: one message for the auditor (in a code block) with what changed, test results and a new evidence zip.
