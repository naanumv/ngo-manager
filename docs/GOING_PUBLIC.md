# Making the repository public (prepared 2026-12-19; updated with the auditor's recommendations the same day)

The owner wants free GitHub Actions builds, which public repositories get. The auditor approved the preparation in
principle (2026-12-19); public visibility stays pending the cleanup and final verification. Until the owner gives
explicit approval: the repository stays private, its remote history is not rewritten. Anything made public, even for a
moment, is treated as permanently disclosed.

## What the scan found (gitleaks 8.21.2, all 380 commits, every branch)

1. `signing/ngo-release.jks`, the app's signing key (4,306 bytes), added 2026-10-18 (commit 8365853), locked by the
   secret NGO_KEYSTORE_PASSWORD. The only real blocker: public, it could be attacked offline.
2. The Firebase client key in `app/google-services.json`: public by design (inside every APK); the database rules
   protect the data. Restricting it is on the after-release list.
3. No passwords, tokens or other key files. `docs/SECRETS.md` names secrets, never their values.

Personal and confidential information in the history, and what happens to it (auditor's recommendations):

| What | Where | Decision |
|---|---|---|
| A name with a bank account number, as a receipt prints it | `data/ReceiptReading.kt`, `ui/finance/FinanceArea.kt`, `ReceiptReadingTest.kt`, `FinanceTest.kt` | Removed from the whole history (replaced by a made-up name and number) |
| Phone numbers +9603300001, +9606500002, +9607300003, +9606600004, +9607200005, +9609900006, 7553755 | `NoticesTest.kt`, `Notices.kt`, `NoticesArea.kt` | Replaced by made-up numbers in the whole history |
| BVISM's Dhivehi policy draft | `app/src/test/resources/policy-dhivehi-draft.txt` | Out of the public repository and its history (a made-up Dhivehi policy for the test); kept in the private repository |
| Security review, release plan, secrets list, plans and decisions | `docs/SECURITY_REVIEW.md`, `docs/RELEASE_PLAN.md`, `docs/SECRETS.md`, `docs/WAITING.md`, `docs/PROJECT_STATUS.md`, `docs/FOUNDATION.md`, `docs/FINANCE_DESIGN.md`, this file | Out of the public repository and its history; kept and kept up to date in the private repository |
| Source code, database rules, tests with made-up data, the README | everywhere else | Public |

Moving the documents changes nothing in the app's safety: the app is protected by the database rules on Firebase's
servers and by the secrets, never by its notes being hidden. The notes stay where the developer works on them.

## The steps

**Progress (2026-12-19):** the owner checked his signing password on his own phone (Termux, GitHub CLI): it opens
the app's key (certificate SHA-256 9ecbaa45…efdb), checked on the phone, typed hidden, never in chat. From the same
phone he set the secret NGO_KEYSTORE_BASE64 from the key in the repository, locked by GitHub CLI before sending
(the way the auditor asked). NGO_KEYSTORE_PASSWORD (set 2026-10) is unchanged; the check workflow confirms the pair
once Actions run again. The owner saved a copy of the key file on his phone, to keep on his Google Drive before the
history cleanup. Security log (2026-12-19, `action:repo.access`, last 90 days, which covers ngo-manager's whole life
since 2026-10-18): one event only, naanumv/my-first-work changed from public to private on 2026-10-08. ngo-manager
has no visibility change: it was never public. History backup: a full bundle on the owner's phone (Termux), not locked by
choice. 2026-12-19, with the owner's approval: the history rewritten (git filter-repo, all 820 commits, every branch):
the signing key file and docs/reference (the 2025 cashbooks and financial report, with members' names) removed; the
receipt example's name and account number, the notice tests' phone numbers and the owner's name in tests replaced by
made-up ones (BVISM's own published number and the public policy kept, as the owner said). Checked from a fresh clone:
none left, gitleaks finds only the public Firebase key; 742 app and 262 rules tests pass. Branches diag2 and
diag-labels deleted, all 622 old workflow runs and their files deleted (owner, from Termux). Repository made public
2026-12-19. First build from the secret (run 50521324507): certificate SHA-256 9ecbaa45...efdb, the published app's.
Still to do: the owner installs that build over the published app.

1. **Backups.**
   - The signing key: the owner checks his own copy of the password with the workflow "Check the signing key and its
     backup" (he puts his copy in the secret NGO_PASSWORD_CHECK for that run only; the workflow says only yes or
     no, then he deletes it). The key file itself stays in the secret NGO_KEYSTORE_BASE64 (step 2) and in the
     private copy of the old history (below).
   - The whole repository: `git clone --mirror`, kept as a bundle in the new private repository (the owner creates
     it, one step). Restoring from it is tested before anything is rewritten.
2. **The key moves into an encrypted secret, unchanged** (the auditor's choice: no extra repository or token). The
   key as base64 text is 5,744 characters, well under GitHub's 48 KB. The owner copies it into the secret
   NGO_KEYSTORE_BASE64 without it passing through chat (how: agreed with the owner; an automatic safety check refused
   putting the text on a temporary private branch, which the owner may ask for again). The check workflow then says
   whether the secret holds the app's own key and the password unlocks it.
3. **Same signature, proven every build** (branch going-public, `build-apk.yml`): the key is written from the secret
   for the build only; every APK's certificate must be exactly
   `SHA-256 9ecbaa45cf831e456894f1c9cba9f2140726c00c3ccb7546598023d6d5caefdb` (read from the published
   NGO-Manager-0.1.246.apk) or the build stops; with the secret set but the key or password missing it stops instead
   of making a differently signed APK. `create-signing-key.yml` is removed (with the key gone it would make a new
   one). `.gitignore` refuses key files. Then one build is installed over the published app on the owner's phone, as
   a real update, before anything else.
4. **History cleanup** (only after the owner's explicit approval, from a fresh mirror):
   - `git filter-repo --invert-paths --path signing/ngo-release.jks --path app/src/test/resources/policy-dhivehi-draft.txt`
     and every document in the table, plus `--replace-text` for the name, account number and phone numbers.
   - Delete the old diagnostic branches diag-labels and diag2. There are no tags, releases or pull requests.
   - Force-push every branch; delete the 73 old build artifacts and the old workflow runs (APKs and logs of the old
     history; GitHub never showed secret values in logs).
   - Every clone (this workspace, the bot's builds) is replaced by a fresh clone.
5. **Verification of the cleaned repository:** every branch, tag and pull request reference; workflow runs and
   artifacts; gitleaks on the whole new history must find only the Firebase client key; a search for each removed
   name, number and file must find nothing.
6. **Was it ever public?** The repository was created on 2026-10-18 and is private now. The owner checks
   https://github.com/settings/security-log for visibility changes of ngo-manager. GitHub keeps that log for 90 days,
   which covers the whole life of the repository; whatever it shows is written here.
7. **Actions safety.** No workflow runs on pull requests, comments or forks, so outside contributors cannot reach any
   secret; build, check and rules workflows have read-only permissions; the check workflow has none; signing and
   deployment secrets are used only by workflows started by the owner or by pushes from the owner's side. When
   public: Settings, Actions, "Require approval for all outside collaborators" and workflow permissions "Read
   repository contents".
8. **Final scan and approval:** the owner and the auditor see the results of step 5, then the owner approves making
   the repository public.
