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

## Round 2 (auditor, 2026-12-17 evening) and what was done
A. Release order: the new rules refuse money changes from older app versions, and the new app's money changes are refused
   by the old rules (tested both ways). So a short, announced finance pause: publish the app as an important update
   (every phone is told at once), install the rules right after; during the pause only money changes wait.
B. Each line on its own: whole, above 0, at most the maximum (rules linesOk). At most 10 lines: 14 lines went past the
   rules' limit of 1000 steps per write (tested), so the app stops at 10 (FinanceMath.MOST_PARTS).
C. Corrections enforced by the rules: counted at once only together with cancelling the old entry, which names it back
   (replacedBy); a waiting correction's approval must cancel the old one in the same write; an entry is corrected once
   (a second correction can never be approved); "replaces" never changes; a reason is required.
D. History entries must say the action that matches the change (finance.added/changed/corrected/approved/approval/
   not_approved/rejected/cancelled/removed/imported/import_undone/receipt_added/linked/contact_renamed, request.*,
   finance.setup). Receipts, budget links and name corrections now require their history entry too. Not required:
   clearing test records (owner only, while trying the app or in the half hour they open after saving a full copy).
E. A cancelled or corrected payment its request counted is given back exactly, in the same write ("released"); the
   request's list and "covered" always match its counted payments. Refunds are separate entries and do not change
   "covered" (it limits what may be paid out). Where approval is off, payments never count against a request (nothing
   skips approval), so "covered" stays 0 there and the app shows what was paid from the entries.
F. Everyone who changed an entry (editors), not only the last, may not approve or turn it down.
G. Notification limit: the server is one process (python app.py on Render), its threads share one lock, so concurrent
   requests are counted correctly; the count starts again when the server restarts (Render's free plan sleeps after
   15 minutes without requests). Not shared across servers, as there is one.
H. The repository stays private (auditor): GitHub billing to be fixed by the owner rather than going public.
Tests: rules 200 pass (7 new round-2 tests fail on the round-1 rules); app 655 pass; server 81 pass.

## Round 3 (auditor, 2026-12-18 morning) and what was done
1. Existing records: no migration is needed. Rules read missing fields as empty (editors, auditId, payments). Tested
   with records shaped as the published app writes them: an old waiting entry (even 12 lines) is approved as it is,
   an old approved entry is corrected, an old request's payment counted the old way is cancelled (its "covered" stays:
   it can only stop more being paid, never allow more), and new payments on an old request count within what is left.
   An old waiting entry with more than 8 lines cannot be changed: it is approved as it is, or sent back and recorded
   again. Balances and reports read approved entries only, so nothing in them changes.
2. Corrections count only through their approval, and only while what they correct is still approved (cancelled in
   the same write, naming them): never through a change (even after approval is switched off), never after a plain
   cancellation. So at most one correction of an entry ever counts.
3. Requests never set "covered", "payments" or "released" themselves (create and change); only payments ("out" or
   "transfer") count, never money in or refunds. "Covered" is what counted at once against the approval; what was
   actually paid is the approved payments linked to it (the app shows it from the entries).
4. Removal in real use: only never-decided entries (waiting, sent back), and an imported entry while its import is
   undone; approved, cancelled and rejected entries stay; a payment a request counted is never removed. The app
   offers removal only for those.
5. Receipt photos, papers and budgets (and approval moves between budget lines) are written only with their history
   entry; a money history entry (exact list of actions in the rules) is believed only with the change it describes
   (its first record written in the same write naming it, or removed in it). Other history is written as before.
   The emergency wipe's "saved" flag is set by the app after the full copy is saved; the rules cannot see the copy
   itself (documented limit).
6. A payment corrected at the same amount: the request's list changes, "covered" stays, the history says corrected.
7. At most 8 lines: the heaviest write (a payment counted on its request, corrected at once) passed the rules' limit
   with 10 lines (tested); 8 pass.
Tests: rules 206 pass (5 of the 6 new ones fail on the round-2 rules; the sixth checks old records keep working); app
655 pass. Release plan: docs/RELEASE_PLAN.md. Then the developer's own review of every other part (below).

## Self-audit of the rest of the app (developer, 2026-12-18)
Every `allow` in the rules read as an attacker would (members and private details, roles, accounts, groups, meetings,
votes, notices and responses, policies and group rules, notes, classes, calendar, annual reports, settings, history,
platform, sign-in list). Found and fixed, each reproduced first (7 of 8 new tests fail on the round-3 rules; the eighth
checks groups without approval keep working):
1. Secret votes: two ballots with one "has voted" record in one write were accepted. Now each ballot is numbered by a
   per-vote count raised with each voter, so one write can hold only one ballot (the app votes in a transaction).
2. Minutes: those who record could write others' approvals, or change approved minutes while they stayed approved.
   Now a recording never adds an approval, sending for approval starts with none, and approved minutes keep what was
   approved (decisions compared one by one up to 20, sharing excepted; with more, any change goes back for approval).
   Where most of the group approves, every person added to the group is asked and more than half are needed.
3. Access: a changed app could give or take access without its history line. Now access changes (and groups or
   positions that change people's permissions) are written only with their history entry, and a history entry saying
   access changed is accepted only with the change. Removal is named after the access removed and when it last changed.
4. Classes: a teacher could change marks a person who looks after the class had approved (or move them to another
   part, or change what they are out of). Now only those who look after the class can; the teacher may take the release
   back or change the rest of the work. The app locks those fields and says why (one new text, for translation).
5. Policies and group rules: the words in force could change without a new version (members' confirmations would then
   cover words they never read), and old versions could be deleted. Now words change only with a new version written in
   the same step; versions are removed only with their policy.
6. Sign-in list: anyone could ask about an email and learn which organisations added it (which can be private: a
   society of blind people, say). Now it says only whether the email may sign in.

Reviewed and kept as designed (stated so the auditor can disagree):
- Access managers may give any permission, including to accounts they create: it is the role's purpose; every grant
  is now bound to its history line, which owners read. An organisation can keep Manage access for owners only.
- History other than money and access is written by the app beside each change, always in the writer's own name; a
  changed app could add a misleading line, but never in someone else's name.
- Where a single place (a position) approves minutes, the rules cannot work out who holds it; the app does, and the
  approvers are listed on the minutes for the whole group to see.
- Settings (including the finance accounts' names and numbers) are read by every member: the inbox, money requests,
  member pages and the annual report use them. Narrowing this is possible later, screen by screen.
- Joining two people's records needs permission to change the one kept, not the one joined in.
Tests: rules 214 pass; app 657 of 658 (the one left checks every text is in both languages: the new text waits for
its Dhivehi). Release plan: docs/RELEASE_PLAN.md.

## Order of release (important)
See docs/RELEASE_PLAN.md: neither the old app with the new rules nor the new app with the old rules does everything, so
the release is a short announced pause: backup, rules, the app as an important update, checks on a real phone, then
the server.

## Working here
Since 2026-12-17 the owner allowed storage.googleapis.com, dl.google.com, services.gradle.org and plugins.gradle.org:
the rules tests run here (cd firebase/tests && npm ci && npm test) without GitHub minutes.
After the fixes: one message for the auditor (in a code block) with what changed, test results and a new evidence zip.
