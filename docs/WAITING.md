# NGO Manager — the waiting list, checked against the code

Rebuilt on 2026-12-27 (owner: "many of them are already in the app"). The list kept since 13 Dec marked everything as
waiting and was never ticked off as things were built. Each item below was checked in the code (texts, screens, data,
rules) on branch redesign. Keep it this way: when something is built, move it to "Built" with its build.

Marks: [AGREED] agreed with the owner. [SETUP] needs a service set up with the owner first. [DESIGN] the owner's idea:
propose how established systems do it, agree, then build.

## Built (checked in the code)
Dhivehi documents
- PDFs readable by screen readers in Dhivehi (ReadablePdf, Android 12 and later); lines right to left in Dhivehi documents.
- The organisation's names on documents in its own letterhead (one name per line, any language: the Dhivehi name too).
- Dates in Dhivehi words on Dhivehi pages and documents ("7 ޑިސެމްބަރު 2026").
- Word files: reference letters, the annual report, activity reports, notes (280). Report cards and certificates are
  PDF only (readable).
- Font: Noto Sans Thaana kept in the app. Faruma is not in the app (its licence was never checked).
Members and everyone
- Today on Home; member card and "Check a member card"; My profile with skills, photo and approval; finance summary
  levels; Fees (amounts per kind of member, periods, payments into Finance); service record and reference letters;
  certificates with kinds, numbering, checking and designs; document designs and the organisation's look.
Tasks
- Tasks with committees and meetings, checklists, repeating, overview, notifications and reminders; decisions made tasks.
Policies
- Comments on the organisation's policies (everyone or chosen committees); references in the text open their part;
  definitions explained where used; a part's earlier wording; search inside a page.
Meetings and notices
- Clashes when planning: "Everyone is free then", who is busy, "Find a time that suits everyone".
- Reminder for a planned meeting whose day passed and is not recorded (notification part "meetings to record").
- Notice kinds per committee (announcements, forms for applying, surveys and polls, class openings).
- Form responses with a status (received, being handled, done) and who handles them; details filled from the person's
  record; responses that become requests to join classes (one or more).
- Joint meetings, each committee's own notes (280), the record in parts, what was discussed, meeting to activity.
- Minutes template with words to insert where the cursor is ("Insert a word", or typing "[").
- 280: each meeting's state in the list (approved, draft or waiting, live, called off, planned) as a sign and in words;
  follow-ups given to one of the meeting's people chosen from a list, or someone else typed.
Classes
- Needs your attention, next classes, "Your learning", figures at a glance; 280: "Mark today's class" opens today's
  marking in one tap; a classes section in the annual report (students, days held, attendance).
Finance
- "Every payment belongs to a budget" (a setting); "Make it a budget" at import; fixing problem rows in the import;
  undoing an import; a contact's page with the money paid to or from them; a budget's "Passed by" decision chosen from
  shared decisions; a budget change with its reason; 280: entries filtered by label.
Annual report
- Money by budget, split by labels; sections filled from the app; live writing; PDF and Word; drafts and changes after
  approval marked (280).
Designs
- 280: report-card design asks before replacing other classes' designs; report-card and certificate designs can undo
  the last change.
Activities
- A compact page: tools as small buttons, figures, one filter button opening its own page, "Add an activity" at the top.

## Partly built
- [AGREED] A budget change linked to its decision: a budget is linked to the decision that passed it; a later change
  keeps a typed reason, not a link to a decision.
- [AGREED] Meeting guests as People records: activities link guests to People; meetings still keep guests as typed names.
- [AGREED] Comments on a group's own rules: built for the organisation's policies only; a group's rules cannot be opened
  for comments yet (needs new database rules for groups' drafts). The notification when a policy opens is not built.
- [DESIGN] A member's own money page: contacts have one; a member's own view of what they paid is not built.
- Auditor: designers as a full workspace: preview, live saving, undo and confirmation are built; layers and alignment
  tools are not.

## Agreed, not built
- [AGREED] Classes: prizes paid from the class's budget.
- [AGREED] The full story of a decision (budget, payments, the activity that followed) on one page.
- [AGREED] A hidden group (only its people, those overseeing it and set-up see it). Needs the groups list read in a new
  way first, as one hidden group would otherwise stop the list loading for everyone else.
- [AGREED] Finance: a place for money spent (location) with filters.
- [AGREED] The shared core (Kotlin Multiplatform) for the app's logic.
- Auditor: joint meetings with each committee's own approval and quorum; screen inventory; CI test evidence from the
  release commit; release procedure from 271.
- Word report imported back (.docx): possible; details to agree.
- Old annual reports imported section by section: waiting for the owner's files.

## Waiting for a service ([SETUP])
App Check (Play Integrity) when on Google Play; weekly backup (Workload Identity, BACKUP_PASSPHRASE); secret votes
counted by a server and notifications from Cloud Functions (Firebase pay-as-you-go plan); public pages for notices and
certificate checks (Firebase Hosting); each organisation's own Telegram bot; email from the organisation's domain;
writing with AI and speech; iOS and Windows apps.

## Ideas to agree ([DESIGN])
Refusing an unregistered Google account before sign-in; fee renewal reminders; events with sign-up and check-in;
"Ask the organisation" requests; volunteering with hours; the general meeting in the app (report read aloud, voting
for those away, member categories' rights); a library (links to reports, constitution, recordings); quizzes with a
question bank; messages to groups; smart nudges; annual report published to members; the document reader from LAILA;
receipts shared from the bank app; donors and thank-you letters; things owned and equipment lending; rides for
events; offline like Telegram; video calls; connections for IT people; wording fixed without a build; own database
per organisation.

## Other apps
MNS screen reader; MNS TTS offline Dhivehi voice and voice choices.
