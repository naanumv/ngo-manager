# Making the repository public (prepared 2026-12-19, waiting for the owner's and the auditor's approval)

The owner wants free GitHub Actions builds, which public repositories get. The auditor (2026-12-19) agrees in
principle once the steps below are done, and asked: keep the repository private, do not rewrite the remote history or
change its visibility until the backup and this procedure are verified and approved. Anything made public, even for
a moment, is to be treated as permanently disclosed.

## What the scan found (gitleaks 8.21.2, all 380 commits, every branch)

1. `signing/ngo-release.jks`, the app's signing key, added 2026-10-18 (commit 8365853), locked by the secret
   NGO_KEYSTORE_PASSWORD. The only real blocker: public, it could be attacked offline.
2. The Firebase client key in `app/google-services.json`: public by design (inside every APK); the database rules
   protect the data. Restricting it is on the after-release list.
3. No passwords, tokens or other key files. `docs/SECRETS.md` names secrets, never their values.

Real-looking data in the history (to be replaced by made-up data everywhere in the history, step 4):
- A name and bank account number as a receipt prints them ("HASSAN ALI  7730000000017") in
  `data/ReceiptReading.kt`, `ui/finance/FinanceArea.kt`, `ReceiptReadingTest.kt`, `FinanceTest.kt`.
- Phone numbers in notice tests and code (`NoticesTest.kt`, `Notices.kt`, `NoticesArea.kt`): +9603300001, +9606500002,
  +9607300003, +9606600004, +9607200005, +9609900006, 7553755. The owner says which are real; all are replaced anyway.
- `app/src/test/resources/policy-dhivehi-draft.txt`: BVISM's Dhivehi policy draft, used to test reading policies. The
  owner decides: keep (if the document is public anyway) or replace with a made-up policy in Dhivehi.
- Internal notes in `docs/` (security review, plans, decisions): the owner and the auditor decide whether they stay.
  Every weakness in the security review is already fixed.

## The steps

1. **Backup of the signing key.** The owner confirms his own copy of `ngo-release.jks` and its password (docs/SECRETS.md
   says he keeps both). A second copy goes into the new private repository naanumv/ngo-signing (step 2). The
   published app's certificate is `SHA-256 9ecbaa45cf831e456894f1c9cba9f2140726c00c3ccb7546598023d6d5caefdb`
   (read from NGO-Manager-0.1.246.apk); any copy must sign with exactly this.
2. **The key moves out, unchanged.** The owner creates the private repository naanumv/ngo-signing (one step) and gives
   the Claude app access; Claude pushes the same file there. The owner makes a fine-grained token that can only read
   that one repository, and adds it as the secret NGO_SIGNING_TOKEN in ngo-manager. Nothing of the key passes through
   chat. (The other way, a base64 copy of the file as a secret, would need the file's text typed or pasted somewhere.)
3. **Same signature, proven every build** (branch going-public, build-apk.yml): the key is read from ngo-signing; the
   build checks the APK's certificate is exactly the one above and stops if not; with the signing store set up but the
   key missing, it stops instead of making a differently signed APK. `create-signing-key.yml` is removed: with the key
   gone from the repository it would otherwise make a new key. `.gitignore` refuses key files.
4. **History cleanup procedure** (only after approval, from a fresh mirror):
   - `git clone --mirror` the repository; keep it as a bundle in ngo-signing (the backup of the old history).
   - `git filter-repo --invert-paths --path signing/ngo-release.jks --replace-text replacements.txt` (the data above).
   - Delete the old diagnostic branches diag-labels and diag2; there are no tags or releases.
   - Force-push every branch; delete the 73 old build artifacts and old workflow runs (they hold APKs and logs of the
     old history; logs never held secret values: GitHub hides them).
   - Every clone (this workspace, the bot's builds) is replaced by a fresh clone.
   - Run gitleaks again on the rewritten history: it must find only the Firebase client key.
5. **Review** (done for the code history above): no releases, no tags, no forks, no GitHub Pages.
6. **Was it ever public?** The repository was created private on 2026-10-18 and is private now; its earlier visibility
   cannot be read here. The owner checks GitHub's security log (Settings, Archives, Security log) for "repo.access"
   or visibility changes on ngo-manager. If it was never public, the key was never exposed.
7. **Actions safety.** No workflow runs on pull requests, comments or forks, so outside contributors cannot reach any
   secret; build, check and rules workflows now have read-only permissions. When public: Settings, Actions, "Require
   approval for all outside collaborators"; workflow permissions "Read repository contents".
8. **Final scan** of the cleaned repository, then the owner and the auditor approve making it public.
