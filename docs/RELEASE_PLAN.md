# Release plan: security review changes (rounds 1–3 and the self-audit)

Nothing here is done until the auditor has reviewed the evidence and the owner agrees. The repository stays private.

## What changes for people using the app
- Money: approved entries are locked; a mistake is corrected by cancelling with a reason and recording again (linked
  both ways). Nobody approves what they recorded or changed. At most 8 lines per entry.
- Meetings: those who record minutes never write anyone's approval; approved minutes stay as approved (changing what
  was approved sends them back for approval, as the app already did); sharing a decision needs no new approval.
- Votes: one vote per person; a secret vote keeps only its count, which nobody sees until the vote closes (the app
  already said "Nobody, not even the chair, can see who chose what"; now it is so). At most 20 options.
- Signing in: an account no organisation added is still refused at once; the check now happens just after Google
  confirms the account (the person sees no difference).
- Access: every change of who may use the app is saved with its history line (no change people can see).
- Classes: marks approved by one who looks after the class can be changed only by them.
- Policies: published words change only by publishing a new version (as the app already did).
- Sign-in list: says only whether an email may sign in, never which organisation added it.

## Existing data: no conversion
- Money: as in SECURITY_REVIEW.md, round 3 point 1 (tested with records shaped as the published app writes them).
- Meetings: approved minutes stay approved; minutes waiting for approval keep their approvals.
- Votes: ballots cast before keep counting (the app counts ballots by vote, whatever their name). A vote open during the
  release: close it before the pause (see below).
- Access: entries without a history id change normally; the next change gives them one.
- Sign-in list: old entries (which named organisations) cannot be read by anyone from the moment the new rules are
  installed, former members' included; the app then lets the person sign in and the checks after signing in decide.
  Each access manager's phone rewrites its organisation's entries in the new form once after updating.
- Groups whose minutes a position approves: filled in once with who approves, by the phone of someone who runs the
  organisation, when they open Groups. Until then such a group's approvals work as before.
- Requests paid the old way (round 3): "covered" kept as it was (it only stops more being paid). Reconciliation after
  release: finance set-up opens each approved request still open; where "paid" (from the approved payments linked to
  it) differs from what was counted the old way and a payment is blocked, the request is closed and asked for again
  for what is left. Balances and reports come from the entries, so they do not change.
- Policies, classes: nothing to convert.

## Which versions work together
| | Old rules (live now) | New rules |
|---|---|---|
| Old app (0.1.246 and before) | works | refused: money changes, access changes, voting, changing approved minutes or marks |
| New app | refused: voting, some access changes | works |

So the release needs a pause, and the pause is enforced, not only announced.

## Maintenance mode (tested)
firebase/tools/maintenance_rules.py makes, from the real rules, rules where every read is as usual and every write is
refused, for everyone using the app (owners and platform admins included). Installed by hand: GitHub, Actions, "Test
and install database rules", Run workflow, rules: maintenance. Installing the normal rules (the same, rules: normal, or
any push to main) ends it. Tested: maintenance.test.js (reads work, no write of any kind gets through); the same writes
are accepted under the real rules, so the test is not empty.

## Steps (release day, a quiet time)
1. The owner tells everyone: the app is read-only for about an hour.
2. Maintenance rules installed. From now on nothing changes, so the backup is a true picture.
3. Backup (see below), restored in the emulator by the same run.
4. The new rules installed (push to main).
5. The new app published as an important update (the build on main, signed with the existing key on GitHub).
6. Checks on a real phone (below). An old app version is refused only the changed kinds of change, with the usual
   message, so nothing is saved half-way.
7. The notification server branch deployed (mns-tts-bot `security-review` to main; Render deploys it).

## Backup
A complete copy on the free plan: firebase/tools/backup.py reads every document (with all kinds of values kept) into
one file, compressed and encrypted with a passphrase only the owner keeps; the "Back up the database" workflow then
restores it into a private emulator in the same run and keeps the file as a download for 30 days. Tested on every rules
change (backup_test.py: more than a thousand documents of every kind, restored exactly; a wrong passphrase opens
nothing). Reads count against the free plan's 50,000 a day.
Needs the owner's agreement first (a new credential): a robot account that may only read the database ("Cloud Datastore
Viewer") with its key saved as the GitHub secret FIREBASE_BACKUP_KEY, and the passphrase as BACKUP_PASSPHRASE.
Restoring into the real database is never done by the workflow; only with the owner's word, after a restore test.
The app's own exports (finance Audit pack, members, activities) stay as everyday copies.
Paid alternative (not needed): the Blaze plan's managed export.

## Undoing the release
- If something is wrong after release: maintenance rules at once (nothing can change, everyone still reads), the
  cause found, the fix tested here and installed. The rules from before are not put back: they would take away the
  protections of records already saved under the new ones (approved money, history), and the new app's votes and
  sign-in would not work with them. They stay in git for the record.
- If data itself was damaged: maintenance, then restore from the release-day backup, first into the emulator to check,
  then, only with the owner's word, into the real database.
- App: a phone cannot go back to an older version without uninstalling; a corrected version is published instead.
- Server: Render can redeploy the previous commit from its dashboard.

## Checks before ending the pause (real phone, TalkBack, and Jieshuo+)
- Record a money entry, approve it with another person, correct it (cancel with a reason and record again), check
  the balance and the report.
- A payment against an approved request; cancel it; the request's paid amount comes back.
- Give someone access, change it, remove an entry added by mistake; the history shows each.
- A live meeting with a secret vote by two people: nobody sees the count while it is open; close it; the count is right.
- Sign in with a Google account no organisation added: refused at once, and it can sign in after access is given.
- Send minutes for approval, approve them; share a decision afterwards.
- A class test whose part needs approval: the teacher asks, one who looks after the class approves.
- Publish a new version of a policy; a member confirms reading it.
- Largest sizes: an entry with 8 lines; minutes with 20 decisions; an import of more than 400 entries; adding access
  for more than 200 people at once.
- Sign in as someone not added: refused (when refusing is on).

## Signing and the key
No change to signing. The signed build runs only on GitHub with the existing secrets; the encrypted key file stays as it
is. GitHub billing must be fixed first (builds are refused while payments fail); the repository stays private.
