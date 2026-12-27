# From 0.1.271 to the next stable release (2026-12-27, for the reviewer's questions on build 280)

**Where things are.** Phones are offered 0.1.271 (ngo/update.json in mns-public, checked 2026-12-27). Test builds have
reached 280; 281 is next. The database rules in production are those of main 6117c84 (installed with test build 280 by
"Test and install database rules"), which the new app is tested against (every rules test uses the app's own write shapes).

**Is production compatible with 271?** Reading everything, and almost all work, yes. Refused for 271 under these rules:
- changing the notes, what was discussed, the written minutes, the committees or organisations taking part, or whether
  it was held, official or imported, of minutes already approved (since 279 and 280 these are part of what was approved;
  271 would save such a change without sending it back for approval, so the save is refused and an error shown).
  The new app sends such a change back for approval instead.
Nothing else 271 does is refused: the activity-from-meeting link, the meeting import switch, and the owner's import
are new and only allow more. No conversion of stored data was needed.

**Are users seeing refused saves?** None reported to us (users report through "Report a problem" and the owner). The app
keeps no record of refused saves, so this cannot be known for certain; the case above needs approved minutes changed
in 271, which is rare.

**Ready for the public:** everything in 272-281 that the owner and reviewer have checked: the redesign rounds, meetings
in parts, past attendance counted by the day's members, committee notes on joint meetings, imports with samples,
annual report drafts and Word, notes as Word and PDF, class role fixes. **Still to verify before it goes out** (the
reviewer's condition): past attendance and quorum on the owner's phone (a member added and removed after a meeting),
and committee-only notes from two accounts.

**Blocking publishing:** only those two checks on 281 and the owner's go-ahead. Joint minutes: approved by the committee
that kept the meeting, by its own approval rule (owner, 2026-12-27); the other committees are not asked (rules test).

**Next stable release: 0.1.281**, as an important update, on these steps:
1. Backup first. The automatic weekly backup is not set up yet (its read-only robot account and passphrase wait for the
   owner); so the owner takes the app's own exports the same day: Finance audit pack, Members export, Activities export,
   and each committee's meetings export ("to import again"). Each is kept off the phone.
2. Main is already at the tested commit (rules installed from it); publish.yml (not a test) publishes 281, signed with
   the same key (certificate SHA-256 9ecbaa45cf831e456894f1c9cba9f2140726c00c3ccb7546598023d6d5caefdb).
3. The owner checks on his phone at once: sign in, Home, a meeting's page and minutes, an approval, an activity, a money
   entry, a class day. Then the two verifications above.
**Undoing it.** Phones cannot go back to an older app. If 281 has a fault: maintenance mode (reads keep working) while a
fixed 282 is published. If a rules change is at fault: the rules workflow is run at the previous main commit, which
installs the rules as they were (271-compatible as before 279).

# Where things stand, and the next production update (2026-12-21)

**Found while answering the reviewer:** the new security rules are already installed (main, 2026-12-20, with the
features merge), but phones are still told about 0.1.246, which is older than those rules. By the table below, 246 is
refused when it records or changes money, changes access, votes, or changes approved minutes or marks. Reading works.
So the production update is not blocked by anything technical: it is overdue, and the only release step left from the
plan is step 5 (publishing the new app), with the checks of step 7.

**Evidence (checked 2026-12-21):**
- Rules in production: installed by "Test and install database rules" run 50590634719 on main, 2026-12-20 06:24 UTC
  (11:24 Maldives), commit 1a56f9e; the rules file's last change 864e1a3 (2026-12-20 11:04); compiled and released
  successfully; RULES_MODE not set, so the real (not maintenance) rules. They include the whole security review
  (money changes only with their history, access changes only with their history, one vote per person, approved
  minutes and marks locked).
- What 0.1.246 can no longer do under them (this plan's table, from the security review's tests with records shaped as
  246 writes them): record or change money, change access, vote, change approved minutes or approved marks. Reading
  everything, and the rest of its work, still go through.
- The new app with those rules: every rules test runs the app's own write shapes (all pass on the redesign branch,
  whose rules file is identical to main's), and the test builds 254-263 have been used against production by the owner.
- Notification server: the audited version and commit 0b8df83 (signature notifications) are to be deployed on Render
  by the owner; not confirmed yet.
- Backup: the workflow is on main but has never run; its sign-in (a read-only robot account, borrowed without a stored
  key) and passphrase are not set up yet. firebase/tools/setup_backup.sh does the Google part in one run of Cloud Shell.
- Failures seen by users: unknown; only people still on 246 would see them (an error when saving the operations above).

**What blocks it now:** only the owner's go-ahead after a short real-phone check of the main workflows on the test
build (below). The redesign's remaining items (member card, loading screens, other areas) are not release blockers:
every screen works; they are being made better.

**Milestone 1 (as soon as the owner agrees):** the redesign branch as it is when the owner's check passes (all of the
security review, the in-app updates, stages 1-6 and the reviewed fixes), as an important update:
1. Backup first (the "Back up the database" workflow, once its read-only robot account is set up; otherwise the app's
   own exports: Finance Audit pack, Members export). No maintenance pause is needed: the rules are already the new
   ones, and the new app works with them.
2. The redesign branch merged into main (its rules are the same as main's, so the rules workflow reinstalls the same).
3. The build on main published (publish.yml, not a test): phones offer it inside the app, signed with the same key.
4. The owner checks on his phone: signing in, recording and approving money, changing someone's access, a vote,
   minutes, Home, search. If something is wrong: maintenance mode at once (reads keep working), fixed, released again.
5. The notification server: commit 0b8df83 (signature notifications) deployed on Render.

**Owner's check before milestone 1 (about 15 minutes, on the test build, in BVISM while it is still trying the app):**
sign in; Home and search; record a money entry, approve it from the second account, open its details; change one
permission of a test person and save; start a vote in a test meeting and vote; open Me and Settings.

**After milestone 1:** each area finished in the area-by-area pass is published as its own update when its tests, its
pictures, the reviewer's comments and the owner's check are done; rule changes, if an area needs any, come with the
same table and, where old phones would be refused, the maintenance pause above. The certificate history rule waits
until phones have left 246 (most will update within days; the update is marked important).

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
refused, for everyone using the app (owners and platform admins included). Which rules are installed is the GitHub
repository variable RULES_MODE: "maintenance", or anything else for the real ones. While it says maintenance, every
install stays maintenance, a push to main included, so nothing ends it by accident; only setting it back and running
"Test and install database rules" again ends it. Tested: maintenance.test.js (reads work, no write of any kind gets
through); the same writes are accepted under the real rules, so the test is not empty.
Before release day (step 0): the workflow and the tool reach main alone, with main's present rules unchanged, so
maintenance can be installed before the security branch is merged. That push reinstalls the same rules (no change for
anyone). Then maintenance is tried once on a quiet day: on, the app is read-only, off.
Writers outside the rules during the backup: none. The website-forms helper writes as an ordinary user through the
rules (so maintenance stops it); the notification server's admin key only reads and sends notifications; the bot's own
store is another Firebase project (MNS TTS); the GitHub rules robot cannot read or write data.

## Steps (release day, a quiet time)
1. The owner tells everyone: the app is read-only for about an hour.
2. RULES_MODE set to maintenance, and the rules workflow run. From now on nothing changes, so the backup is a true picture.
3. Backup (see below): restored and checked against the file by the same run; the owner downloads the file.
4. The security branch merged into main: its push installs the maintenance form of the new rules (still read-only).
5. The new app published as an important update (the build on main, signed with the existing key on GitHub).
6. RULES_MODE set back, the rules workflow run: the new rules are in force.
7. Checks on a real phone (below). If something is wrong: maintenance again (step 2) while it is fixed.
8. The notification server branch deployed (mns-tts-bot `security-review` to main; Render deploys it).

## Backup
What it covers: the Firestore database (every record of NGO Manager). Not Firebase sign-in accounts (people sign in
again; their access is in the database), not GitHub, Render or cloud settings, which their own services keep.
A complete copy on the free plan: firebase/tools/backup.py reads every document (with all kinds of values kept) into
one file, compressed and encrypted with a passphrase only the owner keeps; the "Back up the database" workflow then
restores it into a private emulator in the same run, checks it document by document against the file, and keeps the
file as a download for 30 days; the owner downloads it and keeps it safe before then. Restoring writes in batches sized
by bytes (papers and receipts come close to 1 MB each). Tested on every rules change (backup_test.py: over a thousand
documents of every kind and four 7-piece papers, restored exactly in batches by size; a copy missing one document is
caught; a wrong passphrase opens nothing). Reads count against the free plan's 50,000 a day.
Needs the owner's agreement first: a robot account that may only read the database ("Cloud Datastore Viewer"), lent to
the backup workflow on main for each run through Workload Identity Federation (no stored key), and the passphrase as the
secret BACKUP_PASSPHRASE.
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
