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

## Findings and their state
1. Approved finance entries could be changed (rules lines ~1284-1287): a recorder edits an approved entry that keeps
   "approved" when no approval is needed, when it pays an approved request, or when kept "imported" by finance.setup.
   Worse (found by Claude): recorder B edits A's entry (recordedBy stays A) and then approves it himself.
   PLAN: an approved entry stays approved after a change only when no approval is needed; otherwise back to waiting;
   "imported" and "paid request" only on create; the last one who changed an entry cannot approve it.
   OPEN QUESTION FOR THE OWNER: lock approved entries fully even where approval is off (recommended: yes; corrections by
   cancelling and recording again)?
2. Paying an approved request: two payments in one batch count once (paid twice possible); "covered" can be raised
   alone. PLAN: the request keeps the list of payments; each new payment adds its id and exactly its amount in the same
   write; a changed payment waits for approval again (app: FinanceMath.statusFor / addsToRequest, Finance.save).
3. Notification server: any member could ask for finance, request, meeting, change and feature notifications; a
   suspended organisation was not refused. FIXED on mns-tts-bot branch `security-review` (commit 8b7cfc9, NOT deployed):
   each event checks the caller's role, organisation must be active, 60 requests per 10 minutes per person. Tests first.
4. Website forms (SSRF): FIXED on the same branch: https on 443 only, no user:password, public addresses only (numbers
   or names), no redirects, at most 2 MB, timeouts. Left: DNS rebinding between check and request.
5. Audit entries are not required by the rules. PLAN: rules require a matching audit entry (known id, actor, action,
   record, server time) in the same write for finance, approvals, cancellations, requests and permission changes.
6. org.manage can write settings "finance" and "reportFormat" (missing from the exceptions). PLAN: add both, with tests.
7. Arithmetic: lines must add up to the amount (capped lines), positive whole laari, a maximum; boundary tests.
8. Tests are written first, failing, then the fix.

Later (agreed in principle by the auditor): signing key out of the repository (history cleanup only after backup and
review; key never changes), API key restrictions (separate key for the server), App Check with Play Integrity
(outside-Play settings; needs a Google Play developer account) in monitoring mode first, usage alerts, an OWASP MASVS
checklist with evidence. Paid server-side checks: investigate rules first (auditor). Commercial code protection: not needed.

## Working here
Since 2026-12-17 the owner allowed storage.googleapis.com, dl.google.com, services.gradle.org and plugins.gradle.org:
the rules tests run here (cd firebase/tests && npm ci && npm test) without GitHub minutes.
After the fixes: one message for the auditor (in a code block) with what changed, test results and a new evidence zip.
