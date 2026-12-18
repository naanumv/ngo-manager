# Release plan: security review changes (rounds 1–3 and the self-audit)

Nothing here is done until the auditor has reviewed the evidence and the owner agrees. The repository stays private.

## What changes for people using the app
- Money: approved entries are locked; a mistake is corrected by cancelling with a reason and recording again (linked
  both ways). Nobody approves what they recorded or changed. At most 8 lines per entry.
- Meetings: those who record minutes never write anyone's approval; approved minutes stay as approved (changing what
  was approved sends them back for approval, as the app already did); sharing a decision needs no new approval.
- Votes: one ballot per person, numbered (no change people can see).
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
- Sign-in list: old entries keep working; each loses its list of organisations the next time it is written. Each access
  manager's phone writes its organisation's entries once after updating. Entries of people whose access was removed
  before then keep the old list until written again (documented limit).
- Policies, classes: nothing to convert.

## Which versions work together
| | Old rules (live now) | New rules |
|---|---|---|
| Old app (0.1.246 and before) | works | refused: money changes, access changes, voting, changing approved minutes or marks |
| New app | refused: voting, some access changes | works |

So the release needs a short pause in finance, access changes and live votes, in both orders.

## Steps (release day, a quiet time)
1. Before: the owner announces a short pause (about one hour): no money entries, no access changes, no live meetings.
2. Backup (see below).
3. Install the new database rules (push to main runs the rules install; already set up in GitHub Actions).
4. Publish the new app as an important update (the build on main; signed with the existing key on GitHub).
5. Everyone updates (the app shows it as an important update). An old version is refused only those changes, with the
   usual "not allowed" message, so nothing is saved half-way.
6. Checks on a real phone (below), then the owner ends the pause.
7. Deploy the notification server branch (mns-tts-bot `security-review` to main; Render deploys it).

## Backup before release
- Free plan (Spark, now): Firebase cannot export the whole database. Before the release the owner saves: the finance
  Audit pack (Finance > Audit pack), the members export and the activities export, and copies of minutes and annual
  reports they want to keep as files. These keep money records, members and activities; classes, policies, notes,
  history and settings are not in them (only the full backup below has everything).
- Full backup (optional): the paid plan (Blaze) allows a complete export of the database to Google Cloud Storage
  (`gcloud firestore export`). The cost of one export of a small database is a few cents; it needs a billing account.
  The owner decides; nothing is turned on without agreement.

## Undoing the release
- Rules: the previous rules are in git (main before the merge) and are installed again by pushing them. Before release
  day a "bridge" rules file is prepared and tested: the previous rules plus only what the new app needs to vote and to
  change access (ballot count, the new sign-in shape), so the new app keeps working if the new rules must be taken back.
- App: a phone cannot go back to an older version without uninstalling; the bridge rules make that unnecessary.
- Server: Render can redeploy the previous commit from its dashboard.

## Checks before ending the pause (real phone, TalkBack, and Jieshuo+)
- Record a money entry, approve it with another person, correct it (cancel with a reason and record again), check
  the balance and the report.
- A payment against an approved request; cancel it; the request's paid amount comes back.
- Give someone access, change it, remove an entry added by mistake; the history shows each.
- A live meeting with a secret vote by two people; close it; the count is right.
- Send minutes for approval, approve them; share a decision afterwards.
- A class test whose part needs approval: the teacher asks, one who looks after the class approves.
- Publish a new version of a policy; a member confirms reading it.
- Largest sizes: an entry with 8 lines; minutes with 20 decisions; an import of more than 400 entries; adding access
  for more than 200 people at once.
- Sign in as someone not added: refused (when refusing is on).

## Signing and the key
No change to signing. The signed build runs only on GitHub with the existing secrets; the encrypted key file stays as it
is. GitHub billing must be fixed first (builds are refused while payments fail); the repository stays private.
