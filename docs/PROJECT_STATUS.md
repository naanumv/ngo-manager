# NGO Manager — project status and handoff

Read this first in any new conversation. Keep it updated after every change.
Every key, secret and setting (GitHub, Render, Google Cloud): docs/SECRETS.md, what each is for. Keep it updated.
Owner: Naanu (naanumv), MNS Technologies. Last updated: 2027-01-02 (work for build 307).

BUILT 2027-01-02: 0.1.308 (test download; every test passed; signer checked on the file): 307 plus a committee's
Rules and regulations showing the organisation's rules for its classes (Policy.forCommittee; kept from there by those
who make class rules); translator round 63 answers and round 64 in. Not published: the owner tests first.
BUILT 2027-01-02: 0.1.307 (main = redesign 83b64da; run 53300714529, every test passed; signer 9ECBAA45... checked by the
build; rules installed by run 53300714498, 293 rules tests). Translator round 63 in (49 texts); two questions asked back
(inbox_unread "ނުކިޔާ", policy_area_both "އެކަތި"). Not published yet: waiting for the owner.
WORK IN BUILD 307 (2027-01-02):
Auditor on 306 (8.9): the responsibility principle, in code now: everyone is asked only what is theirs to do.
- Finance home (FinanceDuties): "Needs attention" holds only one's own duties (to approve, where FinanceMath.mayApprove;
  to correct; requests to decide or pay); "Waiting for someone else" holds what only waits (one's own and others').
  My money lists entries as rows. The server (MNS-TTS-Bot 26ef990, ngo_notify._may_approve) tells only those who may
  approve: notOwn is on when never saved (as the app and rules), editors' work is theirs too, the caller is never told.
- Inbox: Needs your action, New for you, notices, Waiting for someone else, live, coming up, latest; "Unread" until
  opened; Mark all as read; the badge counts what came since the Inbox was opened (data/Inbox.kt InboxRead, per org
  and person). Home's "Needs you today" shows action items only.
- Shared receipts and files come in through ShareActivity (taken once; never again from Recents or after signing in
  again); leaving a shared receipt goes back to where one was. Money out/in/refund needs who; receipt reading says it
  may be wrong and how many lines it read; share/export below the entries; Remove under "Cancel or remove".
- Messages: delivered marked by the phone's notification service; last seen in the new chat list (rules: presence read
  by who may start a chat, as the person's own choice allows).
- Policies: class rules (policies.class, in classes.manage) and quiz rules (policies.quiz, in quizzes.manage), each
  rule's area in the "area" field (rules: validArea, areaRuleKeeper); a quiz shows its rules; a chapter word alone takes
  the next short line as its title (PolicyText TITLE_LINE).
- Member page as an identity card: status and dates in one line, access in a few words (position, count) with the list
  a tap away, actions together; no messaging note on one's own page (ChatReach.Offer.Self).
- Activities import: a name in the members column can be kept as a guest (ActivityImport.AS_GUEST); reports count a
  guest who joined later once, as a member (TookPart.count).
- Meetings: "Present: 6 of 4" came from imports: those kept by the name written were present but not counted in the
  total; now counted (MeetingsImport total), and older records say "N present" when the total is short. A held meeting
  can't be dated after today (form error, import problem), and Home's latest leaves later-dated records out.
- Clear test entries: annual reports by year. Starting an organisation retries while the database is busy.
- Tests: ResponsibilityTest, InboxReadTest, ClearTestsTest (years), MeetingsImportTest, MeetingsTest, BoardMeetingsImport
  (2026/03 back in), rules tests for class/quiz rules and presence. Robolectric tests run on GitHub (Maven Central
  rate-limits this workspace). Translator round 63: 49 texts.

TEST BUILD 2026-12-22: 0.1.268 (redesign; test download only, 266 stays published; no rules change since 266).
Owner, 2026-12-22: backup is for later; focus on the app. NEXT (agreed): choosing only some holders of a position for a
committee (needs a group field for excluded holders AND the rules' position check to honour it, with rules tests);
the meetings redesign as agreed with the reviewer (claude/ngo-manager-meetings-design-agreed.md in the project);
then class dashboards, class creation, lesson editor, committee dashboard, activity rows, assessment editor, remaining
live forms, one student's test records in a real class.

RELEASED 2026-12-21: 0.1.264 published as an important update (main = redesign 78c230b; update.json versionCode 264,
notes in English and Dhivehi; the file's SHA-256 checked against update.json). Rules on main installed by run 50754352416.
The owner chose to publish before the database backup (backup.yml still needs its robot account; setup_backup.sh).
Found on the owner's phone the same day: the installer-session update said "Please confirm", then showed "Update?"
and installed nothing. Fixed on redesign: AppUpdates opens Android's own installer screen (ACTION_INSTALL_PACKAGE with
the file through the app's FileProvider, cache/update/), as Telegram and the Haluvi apps (hshareef77/haluvi-app-updates)
do; InstallReceiver and the installer session removed; the button shows the download's progress. 264 itself: install
once from Telegram. Bot: 0b8df83 (signature notifications) and 743d9fb (front page names the running commit) are
committed in the workspace's MNS-TTS-Bot on features but not pushed: pushing to main (the live bot) was stopped by a
safety check and waits for the owner's explicit go-ahead.
Milestone after 264 (redesign, waiting for translation round 27, then one build): see docs/DESIGN_SYSTEM.md section 11.

BRANCH redesign (from features, 2026-12-20; the new look in stages, docs/REDESIGN.md; signed test downloads only,
users stay on 246 until the owner and reviewer approve): stage 1 tested on a phone (build 257); certificates only for
students who completed the course and the calendar's "Who it is for" (round 19 texts out); stages 2 to 6 built
2026-12-21; reviewed three times by the independent reviewer (7/10, then 8.1/10; target 9.5). Test build 259
(2026-12-21, rounds 19-23 in, 842 tests passing): https://github.com/naanumv/mns-public/releases/download/ngo-test-259/NGO-Manager-0.1.259.apk
Next: the owner's phone tests and screen recordings for the reviewer; round 3 designs; open items in docs/REDESIGN.md.

BRANCH features (from security-review, 2026-12-18; tested locally, not built on GitHub until the January minutes):
- 2026-12-20, round 17 texts in, BUILT 254: updates install inside the app again
  (owner, 2026-12-20, reversing 2026-12-07: "check for the updates and download and install directly from the app", as
  a friend's app does; updates no longer wait for the sleeping bot). AppUpdates.update downloads update.json's url
  (https only), checks size and SHA-256 and NGO Manager's certificate (9ECBAA45...), hands it to PackageInstaller
  (AppUpdates.InstallReceiver shows Android's confirmation); REQUEST_INSTALL_PACKAGES, asked once through Android's
  "Install unknown apps" screen, updating starting by itself on return. "Get it in Telegram" stays. What's new in
  both languages: publish.yml input notes_dv -> update.json notesDv, shown in the app's language (English when empty).
  Google Play forbids self-updating: a Play version must leave the installer and permission out.
- 2026-12-20 (round 13 texts with the translator): a number keeps its sign in Dhivehi documents ("96%", not "%96":
  Android laid the sign out as a right-to-left piece; DocumentPdf.numbersKept, invisible marks left out of the text);
  Today left out of Home when nothing waits; certificates: a design and colours per kind (any document design may have
  its own colours), designed from Menu, Certificates, which says where each kind is given, and shown as they will print
  before giving; a group of all members may take only members whose answers match (Group.memberConditions: attendance,
  quorum, votes, counts); the organisation's profile (settings/profile: mission, vision, contacts, achievements, member
  counts kept by those who list members) from Home; the member card designed by those who set up members (MemberForm.card);
  the organisation's own letterhead (OrgLook.head: parts, or a picture), with its motto at each page's foot.
- 2026-12-20, round 14 texts with the translator: signatures (data/Signatures.kt: settings per person, approved, kept as
  versions with certificates, letters and released report cards; the releaser's position and committee on the card);
  the designer (DesignElement in every DocDesign and in the letterhead; ui/documents/ElementsEditor.kt; fonts in
  assets/fonts, FONTS.txt); bringing in a Word letterhead (ui/documents/WordLetterhead.kt); the notice board opens on the
  organisation's own notices; a report card is shared only once released. Build 251 has round 13; the bot's main has
  the 17-18 December updates.
- Today on Home: what is meeting now or later today, what waits for you, new notices, in one line.
- My profile (was My details; your name at the top of Home opens it): details as before; My skills (common list and
  others' additions as one types, "I can teach this", up to 20, no approval), found by skill in Members or, where those
  who set up members allow it, from the Menu; a photo (taken or chosen, made square and about 50 KB on the phone, kept in
  the database: no paid file storage; sent for approval as a change and shown to the approver, or put at once where
  approval is off; the organisation's photo rules shown first; seen by the member and those who see the members list).
  Set up members: Member photos (on, approval, rules).
- Money levels: permission "See finance summaries" (finance.summary, included in See finance); published summaries
  (financeSummaries/{year-YYYY | event-b<budget> | event-n<hash>}) of a year or an event, totals only, previewed before
  publishing, withdrawn with history.
- A tool taken off Home stays in the Menu under "Not on Home".
- Tasks (feature "tasks"): organizations/{org}/tasks/{id} (parts per receiver email or "all", answered with the server's
  time; log subcollection append-only); group fields taskGivers/taskGiverPlaces kept flat (taskGiversAll,
  taskGiverEmails/Positions/Holders); permissions tasks.give, tasks.all. Rules tests 243, app tests 689.
- New English texts wait for the January translation batch (list in docs/WAITING.md).

AFTER 0.1.247 (owner, 2026-12-16 evening; NOT CHECKED YET: GitHub stopped running jobs, payment/spending limit):
- A group's notices and quiet posts are one list, newest posted first (PostsOrder), pinned first; a quiet post says
  "Posted quietly." on its line. Quiet posts keep the time written (Note.writtenAt), ordered by it, not by changes.
- Long texts grow with their words (TextInput Lines: no 12-line cap), so the page scrolls past them when changing.
- A class day's recitation can run on into a later surah ("Up to surah"; Quran.Recited.toSurah, "Al-Fatihah, verse 2
  to Al-Baqarah, verse 10"); the end's verse counts in its own surah; memorised parts and the next day follow the end.
- Places (owner, 2026-12-16: "don't limit the app to us"): each place has its own lowest total (PlacesRule.from; the old
  single least total is read as every place's), and three ways: in order of totals (a place nobody reaches stays empty:
  first from 90, second from 80, a top of 85 is second), everyone in a place's band shares it, or only the band's
  highest. Up to five places (the ministry's awards: first to fifth). Report cards leave the place out unless the class
  ticks "Show the place on report cards" (places are announced at the prize-giving); staff always see them.
- Translation round 10 done and applied (2026-12-17). Translator chose "އާ" for "new" everywhere: about 20 older texts
  with "އައު", and about 80 with ތިޔަ / ތިޔަބޭފުޅާ ("you" is ތިބާ), wait for rounds of their own.

AFTER 0.1.246 (owner, 2026-12-16):
- Real cause found: posting a notice "with a notification" never asked the helper server to send anything (notices were
  never connected; only money, meetings, member changes and classes were). Now: Push.NOTICE after a new notice; the bot's
  _notice sends "notice_posted" to everyone it is for (the board: everyone with access; a group's: the people of each
  group it reaches), never the poster, only when its poster asks. Always comes (NotifyRules.ALWAYS); tapping opens the
  notice; it leaves the phone once read (noticeTopic). Bot tests.
- Notices keep the time posted (postedAt, the database's clock) and are ordered by it within a day; "Posted by X on 14
  Dec 2026, 10:32". Older notices show their day only.
- A newly published version reaches every phone at once (bot app_published -> "app_update"; the app reads update.json
  and notifies once), not up to 12 hours later.
- Sharing into the app, simpler: My notes / A post in one of my groups (-> which group -> with a notification or
  quietly) / the notice board; a link: plan a meeting with it (groups one plans) or a class's online link; a document:
  a new policy (Manage policies) or a section of a started annual report (Make annual reports). A link with words around
  it (as Google Meet shares) is found as the link.

SECURITY REVIEW (outside auditor, from 2026-12-17): docs/SECURITY_REVIEW.md.
EVERYTHING STILL WAITING: docs/WAITING.md (one complete list; keep it updated). Translations go to the translator
BEFORE a build, and the build waits for the corrections (owner, 2026-12-13).

Project rule (owner, 2026-12-06): every list and page is live. A change anyone makes (the calendar's draft included,
while others have it open) shows at once for everyone who may see it, without leaving the page or reloading.


## TEST BUILD 286 (2026-12-28, main): first sent as "285" by mistake: GitHub numbers every build run, and the rules
fixes had already taken 285 with the older app. Lesson: publish the build of the merge commit, and check inside the
file (its texts) before sending the link. Round 47 in (61 texts, none to correct). App tests 1007, rules 281 (on the
installed shortened copy). APK signer SHA-256 9ecbaa45...caefdb checked.

## 2026-12-28, midday (for build 285)
- Inventory: the add form asks "How is it kept?" (counted together, or one item with its own number), sizes or kinds in
  one record (each size counted, given out and passed on by itself; the rules check the size moved), and what we have
  now saved as received today. "Bring in earlier records": any organisation's spreadsheet (Excel, CSV or pasted), its
  own column names or common other ones (Item name, Quantity, Current stock, Responsible person), rows of one thing
  joined, members matched by name, others kept as places. BVISM's sheet prepared as a file in the new columns.
- Home for everyone (Organisation settings): the order of the organisation's tools and how many Home shows; each person
  sees only theirs; their own arrangement wins; a tool given later is offered ("New for you"), not pushed onto Home.
- Your organisations rebuilt as a premium list (Platform with what waits, organisations, You: Settings, Your account);
  the old Menu button is gone. Me: Settings with signing out under one heading.
- Quizzes: daily opening and closing times, a clear "When answers close" with last day and time, a sentence saying
  what will happen; no repeated headings. "Every quiz" says how each quiz is going.
- Messages: committee chat also inside each committee; committee chats say their last message; each message is one
  item for screen readers. Tools' back buttons say "Back to home".
- Tasks report (a committee missing from "For whom"): seen again by the owner, it was there; no change.

## TEST BUILD 284 (2026-12-28, main): round 46 in (105 texts, 7 corrections first). Inventory, Quizzes, Messages,
Settings in sections with Privacy, receipts, On now on Home. App tests 990, rules 280. APK signer SHA-256
9ecbaa45...caefdb checked.
- Rules size: Google refuses rules over 256,000 bytes once compiled; ours had reached 274,019, and Firebase showed
  only a misleading "release already exists" (409). The readable firebase/firestore.rules is unchanged; the install
  now uses a shortened copy made by firebase/tools/minify_rules.py (no comments, short private names, one shared
  function each for request.resource.data, resource.data and the changed fields). The rules tests run on that copy,
  so what is tested is what is installed; minify_rules_test.py checks the shortener itself. The install step now
  prints Google's full answer (sign-in lines left out), so a refusal shows its real reason.
- Waiting: turn Inventory, Quizzes and Messages on for BVISM in the Platform area. Next translator round: texts from
  the self-review of the remaining screens.

## 2026-12-28, afternoon (still for build 284; translator round 46, 101 texts, before building)
- Round 45: 215 texts lined up with their keys, every mark checked; 207 applied; 3 sent back with reasons (white canes,
  "At %1$s" given as "time", "Write to anyone" description inverted); 4 English texts made clearer under new names
  (fees_receipt_covers, fees_receipt_pdf, group_messaging_chosen, group_messagers_who).
- Settings (owner: Me too long): Me has one Settings row; Settings is a page of sections with the language chosen right
  there; Appearance, Accessibility, Notifications, Home, Privacy and security, App updates each open on their own.
  Privacy and security: who may start a chat with me (anyone allowed / positions / my committees / both, kept in
  privacy/{email}, checked by the rules with the organisation's rules), how I sign in, set or change the password.
- Quizzes redone (owner's design): all at once (optional closing day and time) or one question a day (from a first
  day, each on its day, windows kept in the quiz and checked by the rules); questions: choose one, choose all that
  apply, or write the answer (normalised match; close spellings shown to those who run it to decide, marks kept in
  private/marks); right answers one record each (private/{question}), read by those it asked once the results are out
  (closed, or a chosen day and time) or, one a day with "show each day's answer", once that day ended; answers sent one
  question at a time, once, while open; with results out, those it asked read everyone's answers (not their details,
  kept in answers/{email}/private/details) and see the winners: most points, most answers given, or most days in a
  row, for the whole quiz and each week. Details asked come from the member form, filled from one's record. Pages
  live and follow the clock (a question closing shows "Time is up" at once).
- Messages: a message arriving in an open chat is said aloud; days marked Today, Yesterday or their date.
- Rules tests 280.

## 2026-12-28, morning (for build 284)
- Home: one "On now" part right after one's name: live meetings (opening the live page, "Join on Google Meet" etc. when
  online) and one's classes on now (opening the class), "On now: N at the same time" when several; classes' excuses
  and terms to start moved under "Needs you today" (their own headings removed).
- Live meeting page: at-a-glance cards (Present x of y, Discussed, Decisions), the state line toned and live, Join as
  the main button, Leave quiet.
- Account read again each time the app opens (Auth.refreshQuietly): a password added from the emailed link shows
  "Change your password" at once. Google and password are one Firebase account per email.
- Inventory (new feature "inventory", owner's design, choice A): things (counted, or kept one by one with a number),
  holders (member record ids via selfLinks, or a place/someone outside "x:..."), movements in inventoryMoves (received
  from a source, given out to a member/person/at an activity, passed on, lost/damaged/used up, count put right), saved
  in one transaction with the counts. Rights inventory.view / inventory.edit (view includes people.list); a holder
  without them sees what they keep and records giving out, passing on or losing only from their own (rules check the
  counts against the movement). The tool is on Home for everyone where the feature is on. An activity's page lists
  what Inventory recorded at it. Clear test entries clears it. Rules tests 278.
  Not yet: choosing the Finance entry a thing was bought with (the field is kept), donors' page.
- My fee card (My details): every payment, each with its receipt shared as a PDF with the letterhead.
- Quizzes (new feature "quizzes", right quizzes.manage given the usual three ways, e.g. to a quiz committee): quizzes
  for everyone or chosen committees/teams (their people's emails fixed when it opens), questions with options, the
  right one and points; the right answers kept in quizzes/{id}/private/key, read by those who run quizzes or, once
  closed, by those it asked; answered once while open (answers/{email}); closing saves the winners (best scores, the
  same score: who answered first) and how many answered; each sees their score and the right answers. Rules tests 279.
  Not yet: a quiz on Home's "Needs you", posting it on the notice board, positions as an audience.
- Messages (new feature "messages", right messages.send = write to anyone): private chats of two
  (conversations/{a__b} with messages), started by one who may write (settings/messages "anyone", the right, or
  through a committee both are in: its "messaging" everyone / chosen places, kept flat as messagerEmails and
  messagerPositions), answered always; committee chats (groups/{g}/chat) while the committee turns its chat on;
  committee settings got "A chat for its people" and "Who in it may write to its people privately". New chats are
  said first in Messages and counted in Inbox/Home; notifications through the MNS bot (event "message", kinds
  message_private / message_chat), cleared when the chat is opened. Rules: featureOn made cheaper (expression limit).
  Rules tests 280, bot tests 93.

## 2026-12-28 (for build 283; translator round 44, 11 texts, before building)
- Owner's recording of 282: Add to Activities found (top of an approved meeting's minutes).
- Joint meeting rows in a committee's list read as its own meetings: name first, then date, then "Kept by" (jointRow).
- Add to Activities fills the form from the meeting (owner's choice): kind Meeting; members marked present (every
  committee at a joint meeting) as members, others present as guests; notes = decisions, then discussed items, each
  numbered under its heading (never the meeting's own private notes). Note: the reviewer (21 Dec) had asked for no
  decisions or discussions in Activities; the owner chose them on 27 Dec, and the one adding can edit before saving.
- Send to Activities (owner's choice): chairs and those who record a committee's meetings, without activities.edit, send a
  held official meeting; it waits in organizations/{org}/activityRequests/meeting_<group>_<meeting> (rules: sender in
  the committee, meeting held, not yet in Activities, own name; read by activities.edit and the sender; deleted by
  activities.edit or the sender). Shown first in Activities ("N meetings sent to be added") and on Home's Waiting; opens
  the form filled in; adding it removes the request in the same transaction; "Don't add it" lets it go (history entry).
  Cleared with Activities in Clear test entries. Rules tests 277; app tests 968. Round 44 applied (11, placeholders checked).

## 2026-12-27, late (for build 282; no new texts)
- Add to Activities on approved meetings for those who don't record them: the real cause was that an approved meeting opens as its minutes for anyone who is not its chair or minute taker (the owner included), and that page had no Add to Activities. It now carries the same row (activityRow, shared with the meeting page). Not about Home's arrangement: Activities taken off Home stays in Tools with the same rights. Test in MeetingPartsTest; app tests 964.

## TEST BUILD 281 (2026-12-27, main ab2652d): round 43 in (30 texts; 3 for removed approval keys skipped). Joint meeting minutes approved only by the keeping committee, by its own approval setting. App tests 963, rules 276. APK signer SHA-256 9ecbaa45...caefdb checked.

## 2026-12-27, night (on redesign, for build 281; one translator round 43 of 33 texts)
From the review of 280 and the owner. App tests 964 (only the Dhivehi checks wait), rules 275.
- Past meetings counted against who was in the committee that day (Attendance.membersOn, from join and leave days);
  tests for adding, removing and replacing members after a meeting.
- Meetings list: name first, then when; "Minutes approved" apart from the quorum; no double full stops (sentences()).
  Meeting page: figures (present, discussed, decisions), a Quorum part per committee in colour and words, and for joint
  meetings: approved by the committee that kept it, by its own rule (owner's decision; the others are not asked).
- Joint meetings: the separate private notes removed (page, data, rules); "Write a committee note about this meeting"
  opens the committee's own notes for that meeting (owner's choice). Rules test: the keeping committee, the owner and
  another organisation cannot read it.
- Committee page: Meetings as the main action, its places as rows with pictures, Set-up apart.
- Annual report: filled sections say the day they were filled; previews without table rows; "Read, save or share the
  report"; sections moved with two small buttons.
- Classes: a teacher reads how the class is assessed as information; it and the class rules under "About this class".
  Role tests for every mix of roles (ClassRolesTest).
- Designer: place a part by an edge or the middle; adding as a compact toolbar. A long Dhivehi certificate's PDF keeps
  every word (tested).
- Policies list: comments counted with the latest date. Discussed items numbered once everywhere.
- docs/SCREENS.md regenerated with the reviewer's columns; docs/RELEASE_PLAN.md: from 271 to 281.

## TEST BUILD 280 (2026-12-27, main 6117c84): rounds 41-42 in. App tests 947, rules 275. APK SHA-256
da55aa9b9544e94e7974072d22749058b568108000645232ce75cba6621f7055, signed with the app's key. Rules installed from the same
commit. Also in it (after the evening entry below): meetings list states, follow-ups to a known person, Add to
Activities shown at once, discussed count, Mark today's class, classes section in the report, label filter, designer
confirmation and undo. docs/WAITING.md rebuilt from the code.

## 2026-12-27, evening (on redesign; round 41 with the translator before build 280)
From the auditor's review of build 279 and the owner's list of 27 Dec. App tests 944 (only the two Dhivehi checks wait for
round 41), rules tests 275.
- Quran lesson: an impossible verse (surah 2 verse 1526) holds Next and Done, and the page says why; tested.
- Notices: the title is optional, as in notes; left empty, the text's first words become it.
- Annual report: short hint on the writing box; formatting as a toolbar with its explanation once; saved or shared at
  any time, marked "Draft, not yet approved" with unfinished sections named (Word, PDF and the page); a report changed
  after the meeting that approved it says the changes are not yet approved (ReportStanding).
- Class day: "Everyone present" and "same mark for everyone" say what they did.
- Meetings: Import past meetings only while the group's new "Import meetings" setting is on; export stays as a backup.
  Approved minutes keep whether held, official and imported (rules and app). Joint meetings: each committee's own notes
  in meetings/<id>/private/<committee>, read and written only by that committee's people (rules tested).
- Activities from a meeting: added in one transaction (a colleague adding it at the same moment is told it is there),
  and only from a meeting that exists (rules).
- Every import page: an example row read column by column, the formats, and a sample Excel file (ImportSamples; each
  sample tested through its own import). Finance and activities export-then-import stay tested (AuditPackTest,
  ActivityExportTest).
- Notes: shared as text, Word or PDF. PDFs carry a paragraph longer than a page onto the next pages (DocumentPdf.text),
  checked with a 900-word note: every word present.
- Clearing tests: says plainly that everything ticked goes; warns what kept records still point to (TestLinks).
Still to do from the review: teacher workspace, report-card and certificate designers, meeting states and progress,
known-person follow-ups, minutes-template fields, activities filters, joint per-committee approvals and quorum,
Word report import back (assessed: possible from .docx; to agree), screen inventory, CI evidence from the release commit.

## 2026-12-27, morning (on redesign; round 39 with the translator before build 278)
- Meetings: a held meeting's record in parts (details, who was there, discussed, decisions, notes, to follow up),
  each its own page with its own heading; back returns focus to the part; saved from any part (MeetingPartsTest).
- Annual report: approval says the vote on the report when recorded ("by a majority of the N members who voted").
- Decided: the owner's import of past meetings is not in: allowing it went over the rules' 1000-expression limit on
  meeting writes; needs the meeting rules reorganised. Import shows to those who record a committee's meetings and
  manage the organisation.
- Reviewer packages: NGO-Manager-redesign-round-4.zip (15 built-screen pictures, checklist), security evidence 6.

## 2026-12-27, later (on redesign; round 38 with the translator before build 277)
- Classes: a student's dashboard ("Your learning"): a card per class with their attendance and released result, from
  their own view of each class (students cannot read the sessions themselves).
- Annual report: a completion dashboard (done, being written, not started), "Continue" to the next section, states in
  colour; buttons that put list, table-cell and heading marks where the cursor is (the end when it was never placed).
- Meetings: "Recorded so far" at the top of a meeting's record.
- Checked: sign-in already has show password and the choose-a-password link.

## 2026-12-27 (on redesign; round 37 with the translator before build 276)
After the reviewer's review of build 275 and the owner's notes:
- Fixed: an emptied decision is removed (a past meeting is never forced to have one); "Discussed or noted" labels say
  Topic and What was discussed (group's minutes only, not the notice board); My signature shows only for those who sign
  (organisation position holders, class managers and teachers) or who already have one.
- Meetings: attendance of a committee taken off goes with it (cause of "Present: 10 chosen" with "11 present": its
  people stayed in present); each committee's quorum is shown while recording a joint meeting; one main action on a
  meeting's page, corrections only for minutes sent for approval, ending and removing set apart (new red-edged style).
- Clearing test entries: a whole test committee removes its joint pointers and vote counts too (rules test: the owner
  removes a whole committee in batches); structured result; short intro; real-use and class wording corrected.
- Notices: actions grouped (Share; Changes and history); taking a notice off set apart.
- Classes: teachers' attendance as scorecards; short student rows with the full standing on the student's page; a
  target beyond the sessions left before the class ends is said as out of reach.
- Committees: a dashboard (people, meetings and decisions this year, next meeting, follow-ups not done).
- Home tiles: pictures level across a line.
- Still to do from the review: student dashboard, meeting workspace by stage, structured document editor, annual report
  dashboard and formatting controls, sign-in verification pass, screen inventory update, evidence package.

## 2026-12-26, evening (on redesign; waiting for translator round 35 before the next build)
Toward real use on 1 January (owner, 21:21):
- Clear test entries: everything to remove is read before anything is removed (a refused read stops it with nothing
  removed); "Start real use" is its own step and question; the red buttons say exactly what they do; a clearing stopped
  partway offers "Try the rest again" for the parts not yet removed.
- Meetings (reviewer's agreed design): "Discussed or noted" is its own kind of proceeding (title, notes, agenda item; group
  only, never shared, never counted as a decision; in the minutes under Notes); follow-ups can be linked to the decision
  they carry out; kinds of meeting per group (general assembly 3, main committee 2, groups under another 1 so no
  question); a held official meeting offers "Add to Activities" once (date, title, place, outside organisations only;
  linked by fromMeeting, so never twice; back to the meeting after).
- Annual report: a meetings section counts main committees only (new default), all groups or chosen groups, with a
  preview; sections saved before keep their meaning. A joint meeting is kept by one group, so it counts once.
- Classes: "Needs your attention" for teachers and managers (days not marked in 4 weeks, teachers' days, requests to be
  excused), each opening where it is done; "1 mark" and "1 question" said correctly.
- Verified by a test: Settings' "long sections open" opens a member's sections when ticked and keeps the summary when not.
- Still to do: meeting workspace by stage, approval per committee at joint meetings, class creation in sections, lesson
  and assessment editors, committee dashboard, activity rows and form, Me and Home summaries.

## TEST BUILD 274 (2026-12-26, main a3b9972): rounds 32-34 in; notifications by role, Open with, class leaving, teachers'
attendance shown clearly, notices' changes and sharing, joint meetings (a vote may be one committee's), position holders.
Rules installed on the live database (backward compatible). Helper server 890b75d on main (joint meetings, left-out
holders, MV SMS publishing). Production stays 271 until the owner publishes.

## 2026-12-26, later
- Joint meetings (agreed with the reviewer 2026-12-21; owner needs one recorded): one record kept by the organising
  committee (Meeting.jointWith up to 3 committees, outsideOrgs by name); their people marked present with the group's,
  each once; each committee's own attendance and quorum on the meeting; "Held together with ..." on it and under the
  minutes' title; listed in each committee taking part (groups/{g}/joint/{m}, written only in the same step as the
  meeting, rules tests) and read there as its minutes; committees taking part read the record (rules takesPart).
  Helper server (MNS-TTS-Bot features 1d9b4f5, NOT on main yet): announced and live joint meetings reach each
  committee taking part. Not yet: votes counted per committee, approval per committee, planned joint meetings on the
  Home of those taking part.
- A position held by several (Board members): a committee chooses who of its holders serve (Group.positionsLeftOut,
  "position|email"); the app, the rules (inGroup and meeting places, checked only when the position matches: the
  meeting rules are near their limit of 1000 expressions) and the helper server leave them out. Rules tests 272.
- Round 32 applied with two corrections sent back to the translator in round 33 for checking.

## 2026-12-26 (on redesign, round 32 translated)
- Notifications by role (owner, 2026-12-26): Settings, Notifications offers only what can reach this person
  (NotifyRules.Roles / receivable, from their permissions in each organisation, the groups they record, plan or chair
  meetings in, and their classes' roles in the one open); what always comes is listed as it can come to them. Classes
  in three parts: CLASS_MINE (students), CLASS_EXCUSES (teachers and class managers, turned off on its own),
  CLASS_ATTENDANCE; "CLASSES" turned off before stays off in all three. The bot already sends excuse requests to the
  class's teachers and keepers; notices with a notification to everyone they are for (checked, no change).
- "Open with NGO Manager" for text and Word files (VIEW intent): the same choices as sharing in.
- A student already in a class is never taken out by unticking: asked for the day they left (saveStudentLeft, days
  kept); a teacher unticked is taken off only once confirmed.
- Teachers' attendance shown clearly: "19 of 24 days marked" on the class; marked days apart from days waiting; the
  "not marked" warnings say "in the last 4 weeks" and open their page. The teachers' import leaves out days after the
  class was combined into another.
- Notices as quiet posts: each change kept (board/{n}/changes and notices/{n}/changes, rules: only in the same step as
  the change, by the same person; rules tests 270), "Changes made to it" and "Share with another group" on a notice.

## 2026-12-22 (after 0.1.271)
- Reported: teachers' attendance missing from classes. Found from the owner's screenshots: nothing was lost. Arabic
  batch 1 has it exactly as the form (Ali Amjad 19 of 24, 79.2%, 5 on leave, brought in 7 Dec 13:24); the other three
  classes say "no days marked yet": it was never brought in there. Their "Days" lists are the students' days, each
  "No teacher marked", which looked like records without marks. Hifz batch 2 joined Hifz batch 1 on 9 Sep 2026 and its
  last day in the form is 7 Sep, so all of it belongs to batch 2.
- A class combined into another (Hifz batch 2) now also has its teachers' attendance brought in, marked and moved, as
  its students' past days are (it was blocked once the class was combined).
- What a student memorised before is chosen by surah and verse, from and up to, as each day is (owner: "Part 1,
  Part 3" did not match the days). The parts are worked out from them for recitation tests; a range kept by parts
  only stays as it was until changed. Kept with the range: startSurah/startVerse/endSurah/endVerse (rules unchanged).
- NEXT BUILD (owner, 2026-12-22):
  1. Teachers' attendance brought in for a class combined into another leaves out the days after it was combined,
     as the students' import does (a guard; BVISM's form has none after Hifz batch 2's 9 Sep).
  5. DONE 2026-12-24 (build after 272): a notice's paragraphs open to be changed, added after, joined or removed, as a
     quiet post's, by whoever may change the notice; applied to the notice as saved now, so someone else's change
     meanwhile is never overwritten. The owner's rule of 2026-12-13 (recorded above: "quietly or not is only about the
     notification") had been applied only to who changes and takes down; it applies to everything done with a post.
     Still different, to make the same: a quiet post's "Changes made to it" list and "Share to another group".
  4. Teachers' attendance shown clearly: the class page says how many days are marked ("19 of 24 days"); the page
     tells the days the teachers were marked apart from the students' days still waiting for them; the warning says
     it covers the last 4 weeks and opens those days.
  2. Weak point: in a class's set-up, unticking a student already in the class takes them out silently (14 became 13),
     with their days and marks no longer counted. A student already in the class is never removed by unticking: they
     are marked as left on a day (kept in its history, as "left the class" does), and the set-up says so and asks
     first; only someone just ticked and not yet saved is simply unticked. The same for teachers.
  3. Offered, waiting for the owner: say the real amount memorised ("about 1 and a half juz, ending in juz 2") instead
     of "Part 1 to 2" (new text for the translator).

## LIVE DOCUMENT DESIGNS, THE WAKE-UP IN MNS-PUBLIC (features, 2026-12-18)
 - Every document drawn by one painter (ui/documents/DocumentPdf.kt) in the organisation's look (data/Look.kt,
   settings/look) and its kind's design (layout, parts shown). Pages: the look (Menu), letters' design (Set up members),
   each class's report card design (the class's settings, cardDesigns/{class}, kept apart from the class so saving its
   details never undoes a design). Live: changes saved at once, field by field; others' changes seen at once.
 - Issued documents never change: a letter keeps its design and a kept look version (lookVersions, only ever the look as
   it is now, never changed); a released report card keeps both in each student's own view.
 - The hourly wake-up runs from mns-public (ngo-tick.yml, no permissions); the private bot-tick.yml is gone.
 - Screens already live (database listeners): tasks, meetings, classes and their days, tests and results, notices,
   people, the annual report (its words saved as they are written, never over a colleague's), a class's details page
   (only the fields changed are saved; a colleague's change comes into every field not being changed here). Forms that make
   a new record (give a task, a new class, a new member) keep a Save or Give button: the record does not exist until then.

## CERTIFICATES (features, 2026-12-18)
 - data/Certificates.kt, ui/certificates/CertificateScreens.kt: given from a member's service record (permission
   certificates.issue) or a class's results (its keepers); id = number ("2026-14"), so any member checks one by
   reading one record; lists only for givers, those who see people, the person (email or own record), a class's
   keepers. Never changed: only cancelled with a reason. Settings/certificates (design, signers) live.

## THE FOUNDATION (owner, 2026-12-07): one centre, many doors - see docs/FOUNDATION.md
 Every platform (Android, iOS, Windows, Telegram bots and Mini Apps, email, AI) on one database and one copy of the
 app's logic (proposed: a shared Kotlin Multiplatform core, used by the apps and a central server), with each
 organisation's own connections (its Telegram bot, email sender, AI and speech keys). Choices to agree are marked there.

## NEXT BUILD (owner, 2026-12-07, after build 238)
 - Owner's testing of 2026-12-13 (education committee):
   - Fixed: one who may post a group's notices only quietly is no longer asked to choose from one way; Post opens the
     quiet post at once. A notice says who it reaches ("Seen by: ..." or the whole organisation's board), so those
     who did not post it know what was chosen. The Compose drop-downs carry the same sign as the lists.
   - Group setting "Everyone in the group may change its notices" (Group.noticesChangedByAll): anyone in an open
     group changes its notices; taking one down stays with the poster and chairs. A notice says who changed it last
     and when (changedByName, changedAt). Database rules: changesAsMember, tested.
   - Find in a page (ClassicPage findable): a note, a notice, a policy (all of it, or one part): type a word, hear
     how many places, then Next and Previous move to each. PageFindTest.
   - Class rules: a policy can be for some or every class (Policy.classes, "*" = all). Offered to the organisation
     (Manage policies) and to a committee only when it runs classes; individual Manage classes permission also
     counts, so it never depends on committees alone. Read inside each class ("Class rules (N)", and in a student's
     page). A copy only for classes is not on the organisation's own policy list. Rules and tests.
   - What each student has memorised fills itself from the surah and verses chosen on their days (MemorisedDays,
     Quran.partOf): no second place to type it. Noted by hand only for what was memorised before the app; the page
     says the last surah and verses recited.
   - "Who takes the minutes: anyone in the group" is about meetings, not posts. "Posts can be brought in from a file"
     adds "Bring in posts from a file" on the group's notices page, for those who post its notices.
   - Everything still waiting: docs/WAITING.md. (The Home reminder for a class's next term, "/" to insert, committee
     terms one by one and a request never paid twice were already built in 227-228.)
   - Safety (after 0.1.244): money brought in from a file counts at once only when those who set up finance bring it in;
     an import by those who record money waits for approval (rules and tests).
   - Comments on a policy before it is final (after 0.1.244): Manage this policy, "Open for comments": nobody, every
     member, or up to 3 committees (Policy.commentsEveryone / commentsGroups; the rules check each committee). Those asked
     find it under "Open for your comments" at the top of Policies (organizations/{org}/policyComments and
     groups/{g}/policyComments, written with it), read the draft, comment on the whole policy or "Comment on this part",
     answer each other, change or take off their own (policies/{p}/comments). Those who manage and those who see drafts
     always read the comments; closing keeps them. History says who opened and closed it. Clear test entries covers them.
     A group's own rules have no comments yet. Also fixed: changing a policy's classes was not saved (only a new one's).
   - Round 7 translated and built (0.1.245). For round 8: "you" as ތިބާ in meeting_ask_help, delete_records_intro,
     class_my_report_share (translator, 2026-12-13: ތިބާ everywhere).
   - After 0.1.245 (owner, 2026-12-13): a group's "Who can post" decides both ways of posting; each post then asks with
     a notification or quietly. Quiet posts were open to everyone in the group before. Sharing a note into a group is
     offered only where one posts (rules: notes create needs postsNoticesIn, or any member where notices are off).
     Then (owner: quietly or not is only about the notification) changing and taking down follow the notices' settings
     too: the writer (still posting) or a chair; anyone in the group with "Everyone in the group can change its
     notices" (NoticeRights.changesNote / managesNote; rules changesNote). Without notices: as before.
   - Round 8 applied: post_how_help, class_my_report_share. Still to come from the translator: meeting_ask_help and
     delete_records_intro with ތިބާ (their round 8 reply rewrote both with a different meaning; refused).
 - Owner's list of 2026-12-12 (all on next-build, tested on GitHub):
   - A page's part kept at the top (heading, main action) takes at most 40% of the screen and scrolls on its own only
     when longer (PageFrame, for every page): a notice with a long Dhivehi title had hidden its text and buttons.
   - Notifications leave the phone once what they are about is seen in the app, as in Telegram (Notifications.topicOf:
     a class, a committee's meetings, an entry, a request, applications; SeenHere on those pages). A class's
     notification opens that class.
   - Class page: the teachers' days not marked are listed, as the reminders count them
     (ClassCalendar.teachersUnmarked); Teachers' attendance sits next to Sessions and attendance.
   - Who marked and when (Signature): each day's students' marks (ClassSession.marked), a test's marks (marksBy) and
     who gave the work (posted), kept on save against what is stored and shown to students (name and time, never the
     email). Older records have none until changed.
   - A student's page in sections, each on its own page: days (attendance, marks, lesson, who marked), one per marked
     part (class tests, final exam...: its work and marks), tutorials and other work, lesson notes, asking to be
     excused, the report card. One who learns in a class opens it as a student first, then "Teachers' and managers'
     page"; Back from there returns to the student page.
   - Memorising (Hifz) is a class's own setting (SchoolClass.recitation, in its settings where the organisation has
     recitation); a class saved before it is on when it has guest examiners. The surah and verses are chosen
     (data/Quran.kt, 114 surahs, 6236 verses) and written into the day's note; the next day starts after the last
     verse. The note's hint is for any class.
   - Results: a part's points in the total are said apart from a test's own marks, with the part's percentage.
   - People with Members chosen is the real Members list (all its tools), with People's choice of group on it.
   - Policies: "See policy drafts" (policies.drafts, included in Manage policies): reads unpublished policies and
     drafts, changes nothing; the database rules allow it (tested). Comments on a draft are not built yet.
   - Design pass, shared parts first (every screen uses them): a complete calm palette (no Material purple), quiet
     buttons a soft slate in dark, highlights (good, to look at, problems) on soft cards with their sign, headings
     with a bar, the usual actions with their sign (by their id: back, add, change, remove, share, save, retry,
     export, import, set up), a calm danger button, a proper drop-down sign, errors on Compose screens as soft red
     cards, every Android dialog in the app's look (ui/Dialogs.kt). DesignTest checks contrast in the four looks and
     keeps pictures of the shared parts (the check's "screens" files). Date and time pickers keep Android's look.
   - New Dhivehi texts written by the developer, for the translator: teacher_not_marked_days, class_marked_by,
     class_given_by, class_other_work, class_my_sections, class_keep_open, class_work_to_do, class_part_marked,
     class_work_count, class_my_excuses_waiting, class_my_record_back, class_session_note_help (changed),
     class_recitation, class_recitation_help, class_recited_surah, class_recited_from, class_recited_to,
     class_recited_note, class_report_part_points, class_report_part_none, class_test_own_marks,
     perm_policies_drafts_title, perm_policies_drafts_description.
 - Classes accountable (owner, 2026-12-07):
   - Attendance (students' and teachers') is added only on a day the class meets: its timetable, less the calendar's
     breaks and days moved away, plus days moved to or added (ClassCalendar.markingProblem); never a day still to
     come; class managers too. A class held another day is first moved or added in "Days changed". Days already
     marked can still be corrected; files brought in keep their own days. (Before, a day off the timetable became an
     extra class by itself; that is gone.)
   - Who marked the teachers' attendance, and when, is kept on each day (teachersMarkedBy / teachersMarkedAt) and shown
     on the Teachers' attendance page; the database lets only one's own email be written there.
   - Reminders, from the bot (central, so Telegram and email can follow): 30 minutes after a class ends, its teachers
     if the students' attendance is not marked (class_unmarked), and who marks the teachers if theirs is not
     (teachers_unmarked); every morning, those who look after a class with days 2 or more days old not marked, for the
     last 14 days (class_behind). The bot works out class days with the app's own rules (bot: ngo_classes.py), and
     remembers what it sent.
   - One central point for all timed work (owner, 2026-12-07): one schedule (bot-tick.yml) wakes the bot at one address
     (POST /ngo/tick), which decides what is due: website forms, after-class reminders, and once a day from 08:00 the
     morning's reminders. It replaced daily-reminders.yml and website-forms.yml. Hourly in ngo-manager for now; every 30
     minutes once the same file is in the public mns-public repository (free there), then removed here.
 - Dates in Dhivehi with month names; the date picker in English while the app is in Dhivehi.

## BUILT 238 (owner, 2026-12-07)
 (238 also has everything below, from after build 236.)

## BUILT 237-238, NOTES FROM AFTER BUILD 236
 - Updates never install from the app (owner: Play Protect and Google Play): no "install apps" permission and no
   installer in the app. The app still checks (on opening, twice a day, Check for updates) and tells (Home,
   notification, Settings, App updates); "Get the update in Telegram" opens the MNS Technologies bot (start=ngoapp),
   which sends the published APK, and Android's own installer updates it. ngo/update.json keeps its url for the bot.
 - Teachers' attendance, as the students' (owner): each day a teacher is present, absent, on leave ("Salaam") or not
   marked (ClassSession.teachersPresent / teachersExcused / teachersAbsent); only marked days count.
   - A class page "Teachers' attendance" (classes keeping it): totals for each teacher (present N of M days, %,
     absent, on leave) and each day; those who look after or view the class see all; a teacher sees only their own.
   - Marked by those chosen to mark it, else by those who look after the class and do not teach it; the rules now
     stop a teacher changing teachers' marks, their own included, unless chosen.
   - Brought in from a file by those who look after the class (when its import is on): the class managers' Google
     Form works as it is (date, class, one column per teacher; "Name 2" columns are the same teacher), the classes in
     it that are this class chosen (a name written alike chosen already), names matched to teachers, marks given their
     meaning; a date later than the day it was sent is said. A register ("Names of Teachers", dates across) works too.
   - A day with no students' day is kept as a teachers-only day (ClassSession.teachersOnly): never a students' day
     (watchSessions leaves them out unless asked); a students' day later marked on that date becomes it, keeping the
     teachers' marks. On days kept, only missing teachers' marks are added; differences change only when chosen.
 - Teachers' attendance checked against the students' (owner, 2026-12-07, BVISM 2026 sheets): see the four class
   messages sent; Hifz batch 2's teachers recorded separately until 7 September, its students on batch 1's days
   from 4 October.

## BUILT 236 (owner, 2026-12-07, after build 235)
 - Notices open several classes (Responding.joinsClasses; one class, as kept before, still reads): each person picks
   one or more ("Which classes would you like to join?"; one opened is asked by itself), the response keeps them
   (NoticeResponse.classes), shows them ("Asks to join: ..."), exports them (a Classes column when several), and each
   is added from the response ("Add to the class ...").
 - Who sees everyone's responses (owner): whoever manages the notice; a new permission See notice responses
   (notices.responses, included in Post notices) for the board's own notices; the people of up to three committees
   the notice shares them with ("Responses also seen by these committees"); and, when it opens classes, those who
   manage classes. Rules: seesSharedResponses / inOrgGroup; NoticeRights.seesResponses mirrors them. Adding to a
   class is offered to those who manage classes and the shared committees' people (the database decides).
 - A response carries the name in the person's one record (a member's, or theirs in People), not the account's, and
   "Details filled in from their record" offers People's everyday questions too and fills them for anyone in People,
   not only members. personLinks/{email} (person, name), kept by the owner's app (PeopleReachedKeeper) from People's
   email answers as selfLinks links members; one reads their own link and their own everyday answers (rules).
 - Updates without Google Play, as MNS TTS (owner, 2026-12-07): .github/workflows/publish.yml + scripts/publish_update.py
   publish an already-tested signed build (never a debug one) to naanumv/mns-public as release ngo-0.1.N and write
   ngo/update.json (secret MNS_PUBLIC_TOKEN, Contents read and write on mns-public only), then call the bot's
   /build?app=ngo&run=... The app (AppUpdates) reads it each time it comes to the screen (at most every half hour) and
   twice a day in the background (WorkManager), says so on Home and in one notification (daily again if important),
   and Settings, App updates has the version, What's new, Update now, Check for updates and Get it in Telegram.
   Updating downloads, checks size, SHA-256 and that it is signed like the installed app, then Android confirms
   (REQUEST_INSTALL_PACKAGES; Google Play forbids self-updating, so the Play build must leave this out).
 - The MNS bot: NGO Manager in everyone's menu and the /ngo command (Get NGO Manager: the published version as a file,
   uploaded once per version), the start link ngoapp (the app's Get it in Telegram); for the admin: the newest build
   for testing, Publish the newest build (What's new, normal or important; NGO_GITHUB_TOKEN needs Actions read and
   write on ngo-manager) and a message when publishing ended.
 - Leaving work with changes not saved asks first (Save them, Leave without saving, Stay); Back on its details page
   and Cancel there too; a wrong mark asks "Correct the mark" or "Leave without this mark".
 - DONE (not built): Back on a new piece of work, a test or an exam with no name did nothing, so the app had to be
   closed (the details page only left once the details were right). Back now leaves: new work is not added, changes
   to a saved one's details are put back; a Cancel button says so too. Back on a student's mark that is more than the
   most now leaves too, the wrong mark not kept.
 - DONE (not built): People with access sorted A to Z by name in each section; new sections Teachers and Students
   (of classes still running) before "Can sign in only" (was "Members", though not all were); each section shows 6,
   then "Show 15 more (N not shown yet)", focus going to the first one newly shown; searching shows everyone found.
 - A notice's responses join only one class (a drop-down: one class or none). Owner: open it for several or every
   class; to agree: does each person pick one class, or may they pick several?
 - A response carries the name the person signed in with (their Google or account name), not the name in their
   record, and "Details filled in from their record" offers only the member form's questions, never the name. The
   name should come from their one record, and the record's name be offered with the other details.
 - Details from a record are filled only for members ("No member record is linked..."): a student or anyone else
   kept in People who has access should get theirs filled from their one record in People too.

## NEXT BUILD (owner testing build 229, ready to build)
 - Participation on a student's page and the student's own page said as the points of its weight ("Class
   participation: 10 of 10 points"), not "Participation 100%".
 - A student's results list only the tests they were in the class for (Zuruath's showed Hifzu Class 1's June test as
   "Not marked").
 - The report card is official: no "May sit Final exam" (that is for the class during the term), "Not yet" written
   properly, and a grade only once every part has its points, there and on the results (a total so far gave "F").
 - One person, reached everywhere (owner, 2026-12-06: Ali Amjad was added to a committee before he had access and got
   none of its permissions). Committees and classes reach people only by the email they sign in with, and each kept
   the email a person had when added: none for someone added before their record had one, an old one after it
   changed. Now every committee and class follows each person's one record (PersonEmails, PeopleReachedKeeper): a
   member's emails linked to their record and the answers to People's email questions. Added later or changed, the
   email reaches every committee (with what it gives, written to their access) and every class (as teacher or student;
   a student's whole own view, days, marks, work and report card, moves to the new email). Followed while the app is
   open for whoever may change those places (committees: who manages the organisation; classes: who manages classes);
   People's own answers are read by the owner only. Places with someone chosen by email alone stay as chosen.
   Positions and permissions given one by one were already on the access itself; activity guests get nothing in the
   app by email.
 - The calendar month by month (owner, 2026-12-06: "by clicking a day, add to it or open what is on it"): "See the
   calendar month by month" lists each day of a month with what happens on it, with the month before and after; a day
   opens on its own page: its calendar entries (opened to change or take off), the classes that meet, its tests and
   work due (opening their class), and "Add to the academic calendar on this day" with the day filled in. The next 7
   days' rows open their day too, and a test in Coming up opens its class (it opened nothing).
 - Dhivehi checked by translators (owner, 2026-12-06), area by area, each change checked before it went in: one
   spelling of member (މެންބަރު), treasurer (ޚަޒާންދާރު), reject (ރައްދު), approve (ފާސްކުރުން), "sent" said plainly,
   tap as ފިތާލުން, buttons as commands (ކުރޭ), remove (އުނިކުރޭ) apart from delete (ފުހެލާ), plain endings on
   screens (formal kept in letters, minutes and the annual report), a line as ފޮޅުވަތް. Texts that added or lost a
   mark, or changed the meaning, were held back. TranslationsTest now fails the build when any Dhivehi text has other
   marks (%1$s...) than its English, or a text is missing from either language. Still with the translators: files
   08 to 10 (Finance set-up, Classes), finance_setup_asking_help, and whether Approve / Not approve become commands.
 - Published or draft: those who plan see the calendar as published, as everyone sees it, and switch to their draft
   (what is not published yet marked) while changes wait; saving a change shows the draft, publishing shows it
   published again. Before, Coming up mixed the draft in while the next days showed it as published.

## RESULTS IN POINTS, REPORT CARDS AS PDF, KEYBOARD, ONLINE FIRST, CLASSES JOINED (build 229, 2026-12-06)
 - Results in the class's own weights: each part said as the points it gave of its weight ("Class tests: 16 of 20
   points"), the total out of 100 ("Total: 84 of 100."), on a student's results, the student's own report, the places
   and the spreadsheet (ClassResults.points / totalPoints).
 - Report cards as a PDF (Share the report card, and the student's Share your report card): laid out as universities
   issue them, the organisation, "Report card", student, class and place, a table of each part with its weight and
   points and each marked test under it, the total, grade, attendance and what they may sit, and when and by whom it
   was issued; every word in the app's language, right to left in Dhivehi (ui/classes/ReportCardPdf.kt).
 - The keyboard closes whenever a page is shown (Page and ClassicPage, CloseKeyboardOnShow); a field the page itself
   focuses opens it again.
 - People with access: "Online now" or "Last seen" said right after the name, before what they can do. (Checked: the
   list already looks again every minute; what was noted about it was wrong.)
 - Students who came from a joined class with no joined day of their own count in the class from the day it was
   joined: a June test no longer lists batch 2 (SchoolClass.studentsOn). After updating, save the 27 June test in
   Hifzu Class 1 once to take off the marks given to batch 2 there.

## AGREED AND BUILT: REQUESTS PAID ONCE, "/" WHILE WRITING, DELETING AFTER REAL USE, COMMITTEES BETWEEN TERMS (build 228, 2026-12-06)
What the owner agreed after build 227, and everything build 227 left out.
 - An approved money request is never paid twice: a payment that counts at once because of it adds its amount to what
   the request covers ("covered"), in the same step; the database refuses anything past the approved amount and never
   lowers it. Paying in parts still works; a payment changed afterwards adds only what it grows by. Requests paid before
   this build start from nothing covered.
 - Typing "/" on its own (at the start of a line or after a space) offers what to put in at the cursor: in a policy's
   whole text, a point after this one, a point inside it, a new chapter; everywhere (notices, notes, a policy's part) a
   link, a phone number or an email, typed in a small box ("Phone: 7771234"). "http://" and "1/2" are written as typed;
   closing the list keeps the "/" (ui/SlashMenu.kt).
 - Deleting after real use (optional; real use never needs it): Menu, Delete records, for the owner only. A copy of
   everything (each record with its path, JSON) is saved as a file first, then the organisation's name is typed, then
   deleting is open for 25 minutes on the clearing page (any part, chosen people, whole test groups, or everything). The
   database opens it only for the owner, after real use, half an hour at most (settings/wipe); leaving closes it. The
   history is never deleted.
 - Committees between terms: a group can follow the terms of the group above ("Its terms follow those of ..."). From
   the day the group above begins a new term, it says "Between terms" until its own new term is started (after the new
   people are chosen at a meeting), with who goes on ticked one by one. Worked out from both groups, never kept twice;
   its people of the term before keep their access until then.
 - Finance and People's questions: a question asked of Paid or paying can be shown for a person or for a shop, company
   or office (Set up People's questions, "Paid or paying: a person, or a shop or company"). Adding someone new while
   recording money asks those questions: a person's answers go on their new record in People (the database allows
   whoever records money to write that record once, in the same step, Paid or paying's alone); a shop's stay with the
   contact and are changed on its page. In People everyone is a person, so the person's questions show there.
 - Classes take their terms from the academic calendar: a class not keeping its own dates offers "Take Term 1 from the
   academic calendar", and later "Start Term 1 2027 from the academic calendar", which asks who goes on.
 - One person everywhere: a person's page in People shows their committees and teams, now and before, with the
   meetings they were at ("at 12 of 15 meetings"), read with the viewer's own permissions.
 - Fixed after build 228 (owner testing): an exam period saved before build 227 had no "No usual classes" answer and
   was read as classes going on, so the Hifz class showed on 13 December inside the final exams. Such an entry now
   stops the usual classes, as a new one does by default; unticking it on the entry keeps them.
 - Participation for many days (owner, 2026-12-06): besides one mark for everyone, "Each student their own mark",
   starting from their average so far, given only on days they were present (never absent or excused days); each
   student's days can be opened and any one changed before saving; marks already given kept unless chosen otherwise
   (data/Classes.kt ManyDaysParticipation, GiveParticipationPage).
 - A class joined into another (Hifzu Class 2 into Class 1) can still have its past days filled in by those who keep it
   (owner, 2026-12-06): its days opened and changed, a sheet brought in for days up to its last, participation for many
   days, and its tests recorded. No new day is added after it ended, no next class, link or lesson.
 - A test counts only for those in the class on its day (owner, 2026-12-06: a class test of 27 June in Hifzu Class 1
   was marked for batch 2's students, who joined in October, because "Next student" went through every student). Next
   student follows those in the class that day; saving keeps marks only for them; their own views leave it out; results
   count neither a mark nor a zero for anyone else. A test of a class joined in counts for those who came from it.
 - Corrected from build 227's review: the notice counter was not a gap (it counts each person's first answer once,
   checked by the rules), so nothing was changed. Importing by those who record money stays as the owner set it: only
   when the set-up turns importing on.

## STILL TO AGREE OR SET UP
 - App Check (Play Integrity): when the app is published on Google Play. The database rules stay the protection.
 - Push notifications through Cloud Functions (needs Firebase's Blaze plan, after the owner's bank check) and
   Connections (needs a server): to set up when the owner is ready.
 - Meetings' guests, and people named inside notices and notes, stay as written names.

## ONE RECORD EVERYWHERE, SAFER IMPORTS, CALENDAR TERMS, FINER CLEARING, SECURITY REVIEW (build 227, 2026-12-06)
Everything the owner noted while testing build 226, as far as built and tested; what is not built is listed after.
 - A person opened from any group (a group by answers too) shows their whole record, as their own page does (member
   details and every answer the viewer may see), then why they are in it (Place.InAnswers).
 - Finance: a contact linked to a member or someone in People shows "From their record in People" (each question and
   answer, read live with the viewer's own permissions, sensitive answers never) and "Open their record" (to People,
   Back returns to the contact). Its own "Account or phone number" stays for what is Finance's alone (a bank account);
   "Where" is hidden when linked and empty (ui/people/RecordDetails.kt, ContactEditPage, SignedInArea).
 - One search box where people are added (ui/people/PersonSearch.kt PersonFindPage): an activity's guests (the Guests
   group first; typing finds people in other groups too, said with their groups as maybe the same person; names used
   before; "Add <name> as a new guest", kept in Guests) and a committee's people (members first, then those with access
   and everyone in People this person may see; added one after another, Done at the end; someone in People is linked
   by their record, never typed again). A new name like someone's asks "the same person?" first.
 - Emails: a line with several emails offers "Write to all N emails (as Bcc)" and "Copy all N emails".
 - Online after signing out: "left" is said, and waited for (4 seconds at most), before signing out.
 - Clear test entries: the notice board, committees' notices and quiet posts, policies (drafts, versions,
   confirmations), the calendar and its draft, all of a class (days changed, excuses, lessons, recitation), online and
   last seen. Finer: a whole test group (one with no groups under it), or only chosen people from a group's "served
   before". "Start real use" when nothing is ticked. Personal notes stay each person's to remove.
 - Imports never bring something in twice unnoticed (each "maybe" left out unless ticked):
   activities (the same day and kind under another title; guests found in People are linked, namesakes kept as names),
   finance (an entry of the same account, day and amount with another remark; each entry in the books offered for one
   row only), members (a name spelt like a member's: "Mohammed Rasheed" and "Mohamed Rasheed"), notices brought in
   (the same title and day, or the same text, is already here; the same day under another title, maybe).
 - Academic calendar: the organisation's terms in the calendar, followed by every class unless a short course keeps
   its own dates; "Holiday or break" lasts one day, until a day, or until further notice; an exam period stops the usual
   classes (each class's own test day shown under it); next classes everywhere follow the published calendar, never
   the draft.
 - Classes: Home says "Next term to start" for a class whose last term has ended, to those who run it (never one who
   learns in it); opening it opens the class. A student never keeps their own class's records (app and database).
 - Committees: "Share its work with every group above it" (up to four); a new term asks who goes on, one by one
   (everyone ticked at first); plain wording: "Who sees a new notice (each notice can change it)", "How it is assessed
   (it can be changed later)".
 - Security review of the database rules (2026-12-06), each rule read with how the app writes. Fixed and tested: a
   record of answers (personDetails) could be started for anyone by someone with any group's edit permission, making
   themselves its reader; now only for someone really in a group the writer changes (also in one step with adding
   them). Found, not changed (each changes how the organisation works, so to agree with the owner first):
   1. Paying an approved request: each entry within the request's amount counts at once, so one approved request
      could be paid twice before it is closed. Fix proposed: keep what was paid on the request, checked by the rules.
   2. With "importing by those who record money" on, an entry marked imported counts as approved without approval.
      Fix proposed: imports only by those who set up finance, or imported entries waiting for one approval.
   3. (Checked again in build 228: not a gap; the counter counts each person's first answer once, in the rules.)
   4. Whether an email was added somewhere can be asked before signing in (signIn/{fingerprint}), by design.
   5. App Check (Play Integrity) would refuse other apps and changed copies calling the database; it needs the app
      on Google Play. To agree when publishing there. The rules stay the real protection either way.

## SEEN BY, ONLINE, LESSONS, TERMS, CALENDAR DRAFTS, WRITING HELP AND INSERT (build 226, 2026-12-06)
Everything noted while the owner tested build 225, and his new requests the same day.
 - Calls, emails and links: after each line of a note, a group's quiet post, a policy's part or a lesson, a button for
   each phone number ("Call"), email ("Write to") and link ("Open"), as on notices (ui/TextTaps.kt tapRows). The old
   notices brought in now open theirs. A list with commas stays one line, with one button for each (owner agreed).
 - Seen by, with the time: opening a notice already marked it seen; now everyone in the committee that posted it sees
   "Seen by N" and, opened, who and when (date and time), not only those who post. Quiet posts too: opening one marks
   it seen (its writer not counted), and everyone in the group sees who and when (notes/{note}/reads/{email}).
   The organisation's own board stays as it was: only those who post see who has read.
 - Online and last seen on People with access (owner: like WhatsApp and Telegram): "Online now" only while the app is
   on the screen; leaving it or closing it says "Last seen <date, time>". Said again every 2 minutes while open, so a
   phone switched off counts as last seen after 5 (data/Presence.kt, organizations/{org}/presence/{email}: each
   writes only their own; those who see People with access read everyone's). No new service.
 - Lesson notes in classes: teachers and those who look after a class write them (title, day, the lesson, ready
   now or prepared before the day); students read those shared, from their class page; tapping as above
   (data/ClassLessons.kt, ui/classes/ClassLessons.kt, classes/{class}/lessons).
 - Classes: a student chooses an earlier term (or all terms) on their own page: its attendance, tests, work and
   assessment; the report card is the term now's. After a class's last term ends with no next term begun, the
   timetable shows no classes (ClassCalendar.afterLastTerm) and the class page says so, with where to start the next
   term; students read "The next term has not started yet". "No classes" reads "Holiday or break (no classes)".
 - Academic calendar planned and published, like policies: those who manage classes add, change and take off entries
   in a draft (calendarDraft); "N changes are not published yet", Publish the calendar (one step), Throw away the
   changes, Keep one being taken off; each entry says "Not published yet" or "Changed". Everyone else reads it as
   last published. An exam period lists each class's tests on its days ("Hifz class: Final test on 10 Dec").
 - Committee terms: the running term's name or number and its real first day (moving nobody); earlier terms added
   from the records (name, days, who served), removable; starting a new term asks its name and first day, keeps the
   term before among the earlier terms with who served, ending the day before. A group's work stays.
 - How to write it, with examples: a button on the writing pages of policies (whole text and a part), notices and
   notes (ui/WritingHelp.kt).
 - Insert at the cursor for policies (whole text): a point after this one, a point inside this one, or a new chapter,
   written with the right mark in the document's own style ("4.", "(d)", "ށ:", "Chapter 3:", "02.") and the points
   after it numbered on; made in the field itself so a screen reader stays in place (PolicyText.insert).
 Still planned, not in this build:
 - Typing "/" while writing to offer Insert (and links, phones, emails); agree the list with the owner.
 - A new committee term: choosing who goes on one by one (now: keep everyone, or start with nobody). Committees
   following the board's terms together: to agree with the owner.
 - A reminder on Home to start the next term of a class whose last term has ended (now said on the class page).
 - Being told when the calendar is published, and every other notification: Firebase Cloud Functions, after the
   owner checks his bank can pay Firebase.
 - Connections (agreed direction; needs a server part). Parents seeing a student's record.
 - Sharing into a policy draft or the annual report; spreadsheets, photos, PDFs and contact cards shared in.

## HOME AS A LIST, SHARING IN, POSTS BROUGHT IN, CLASSES' FORMER STUDENTS, POLICY SEARCH (build 225, 2026-12-06)
Everything noted while the owner tested build 224, except Connections and Cloud Functions notifications (below).
 - Scrolling with TalkBack, the real cause: Android's list reuses a row that scrolls out of sight to draw the one
   coming in. The screen reader's focus stayed on the reused row, now showing other words, so it read them (often a
   button) and lost its place. Now the row a screen reader is on is marked in use and kept for its own item
   (ui/ClassicList.kt KeepFocusedRow), on every list screen and in every drop-down's list (Choices.kt,
   ClassicList.kt, the minutes' word list). Home was still a Compose scrolling column (which screen readers scroll
   badly, as the build 81 test showed), so Home is now Android's own list too (ClassicPage): heading and Menu fixed at
   the top; classes on now and excuses waiting (classesOnNowRows, excusesWaitingRows), signed in as, the
   notifications offer, Waiting for you, new notices, meetings, your role, the tools, Switch organisation.
 - Home looks: each tool has its picture (Material outlined icons, res/drawable/ic_tool_*.xml) in a soft circle that
   grows with the text size up to half again; cards between headings. Default order (owner): Notice board, Notes,
   Committees and teams, Activities, People, Classes, Finance, Annual reports, Policies, Access, History (each
   person can still arrange their own in Settings).
 - Classes: one "Class settings" page for managers (its details, how it is assessed, terms, join into another
   class); others read "How it is assessed" from the class page. Students who left (or moved to another class) are
   listed apart as former students, not counted, not on a day's marking, tests or participation after their left
   day, and their own days list shows only their days. Each day is counted out of those in the class that day. "Moved
   to <class> on <day>" and "Came from <class> on <day>". A class joined into another is history (read only). The
   about line reads as sentences. The join page says which class ends and which goes on; the button names both.
   Back from Home's excuses returns Home. Teachers change the class's online link (rules allow only that field).
   A new term offers only students still in the class (checked: those who left are never offered).
 - Sharing into the app: text, a text or Word file, or a link shared to NGO Manager asks where it goes (My notes, a
   group's quiet posts, the notice board, a class's online link) and opens that form filled in, to check and save.
 - Groups: "Bring in posts from a file" (a group's setting allows it): the old system's export (Excel or CSV),
   each post listed to leave out or keep, so the same file goes into each committee with only its posts; brought in
   quietly, undo per bringing-in. Internal or public does not matter (owner).
 - Policies: search ("article 12", or words), references in the text open their part, words from the definitions
   explained where used, a part's earlier wording, lists counted in the document's own marks.
 Not built, kept for later: a policy's draft and the annual report as places to share into; a spreadsheet shared
 opening its import, a photo or PDF to an activity or person, a contact card to People.
 Still planned, not in this build:
 - Connections (agreed direction): like Word add-ins and Claude's or ChatGPT's connectors. An organisation's admins
   connect their own services with a key allowing only what it needs (read policies, add class questions, write
   meeting notes...), the app saying what happens; later small tools shown inside the app as web pages in a closed
   frame (Play allows this). Needs a server part (with Cloud Functions). The data stays one store usable from every
   app to come (iOS, Telegram, Windows).
 - Notifications by Firebase Cloud Functions: the owner first checks he can pay Firebase from his bank; no code
   before that.

## PEOPLE'S GROUP PAGES SHOW THEIR DETAILS (build 224, 2026-12-05)
 - Owner's test of 223: a group by answers on a person's page showed only the answers that bring them in. Now it
   shows their details as that group asks them; why they are in it only for those who set up groups or change its
   people; "Open the list of" says the group's name (was empty: the group's own name is blank when it fills
   another group).
 - Participation for many days (owner, 2026-12-05: on its own it could make teachers careless): off unless the
   class's managers turn it on in its settings (for days kept before the app); its first and last day are chosen
   from the days recorded, the last only from the first on. Each day's own page already gives everyone present the
   same mark, then the few who differ are changed, before saving. Offered: the same for a test's marks.
 - Who marks teachers' attendance showed only 2 or 3 people (owner, 2026-12-05, setting up Hifz): the other classes'
   students were taken from the classes themselves, which do not carry their students (kept apart in each class's
   list), and people without an email on the list itself were left out though their member record is linked to the
   app. Now each other class's list is read, and a member's email found through their record. Someone who has never
   used the app still cannot be chosen (marking needs them signed in); they appear once they use it.
 - A student chosen to mark the teachers' attendance only had the teachers' page (being a marker hid their own record
   as a student): now it has "Your own record as a student" too. Markers still never see the students' attendance.
 - Recitation tests reviewed before Hifz uses them (owner, 2026-12-05): questions drawn by the app or from one number
   now come from each block of parts (were drawn from all parts at once, so ten juz could give questions only from
   the first five); the time started, the question on now and its start are kept on the sheet (leaving the page
   restarted it); mistakes saved quietly 3 seconds after each tap (only Save or Finish kept them), never after
   Finish; an examiner's own question taken back while nothing is marked on it; a range outside the class's parts is
   said; after Finish, "Next student" opens the next not examined; students who left before the test's day are not
   listed; those who may not sit it yet are listed apart and not opened unless let sit (as other tests). Test marks
   are not given all at once (owner: each student's differs).
 - A class on a person's page opens only for those who manage classes (others read the line).
 - A finance contact line opens the contact in Finance for those who record money (it was only said); Back returns
   to the person.
 - "103 shown" beside "Now, 99" in blind peoples: people its answers bring in took "now" or "before" from their
   membership, so 4 former members whose record says blind were "before". Owner (2026-12-05): each group keeps its
   own now and before, membership says nothing of another group (one central person, any group: volunteers,
   students, blind people of the whole country). Now everyone its answers bring in is in it now; someone added by
   hand is now or before by their own dates in that group. The tools also say "(N now, M before)" when both show.

## CONNECTED CLASSES, ONE PLACE PER GROUP, POLICIES READ RIGHTLY (build 223, 2026-12-05)
 - Policies (PolicyText): a Thaana letter ending in a colon is a point ("ހ:", "(ހ):"), one kind however the letter is
   written; a list starting again at 1 goes under the part above ("1." straight under "02."), so the owner's draft
   reads as 20 chapters with their points and sub-points (his draft is a test, with chapters > articles > points).
   "1 text" without its dot stays a line (a sentence may start with a number). A part without parts is read whole in
   the list (opened only to share or change); one with parts says how many; "Read all of it" reads a part with
   everything inside. Waiting for the owner's choice: search, references opening, history per part, definitions.
 - Classes: a student's "Left the class" day on their own page (not counted after it; combining leaves them out;
   history says it). Who marks teachers' attendance is chosen from the committee running the class, those who may
   manage classes and the students of every class; on the students' marking page teachers' attendance is changed
   only by them (or, with none chosen, by those who look after the class and do not teach it).
 - Classes connected (owner: "every data should be one center"): the Classes list starts with each class's next
   meeting, which opens the class (as in the calendar); a class on a person's page in People opens it and Back
   returns to them. Marking offers the days the timetable met and nobody marked, today's first, starting with its
   subject; a day marked off the timetable is kept as an extra class. Setting the times shows what they come to a
   week, each month and in all, after the calendar's breaks and changes, against the least classes and hours
   (ClassCalendar.planned, tested). The class page says held, still to come and days not marked. Participation for
   a range of days at once, keeping marks given (Give participation for many days). Which teacher took a day is
   kept by teachers' attendance.
 - People: a group by answers on a person's page opens them in it (the answers that bring them in, and its list),
   Back returns to their page; the list chosen in People is kept after visiting Members (was reset to everyone).
 - One place per group (agreed 2026-12-05): posting in a group asks how, with a notification (a notice, as before:
   readers, responses, approval) or quietly (the group's notes). Both show on the group's page and from Home's notes,
   the same list. Kept where they were (groups/{g}/board and groups/{g}/notes): nothing moved, nothing lost.
   Quiet posts: everyone in the group changes them (rules and tests), paragraph by paragraph (Paragraphs, tested:
   a paragraph is found by its words as opened, so a change never goes to the wrong one and someone else's change
   meanwhile is never overwritten; a new line splits, join with the one above, add after, clear to remove), or
   whole; each change kept with who and when (…/notes/{n}/changes, add only), listed on the note; removed only by
   its writer; shared to another group as a copy. My notes stay private.
 - Hifz import, owner's steps: create Hifz class 2 and its students; bring "Hifz batch 2 before combining 2026" into
   it; set Left the class: Hussain Rasheedh 20 Aug, Zaahiya Umar and Ahmed Amir 27 Jun (class 2), Mariyam
   Rasheedhaa 27 Jun (class 1); join class 2 into class 1 from 9 Sep 2026; bring "Hifz batch 1 with batch 2 2026"
   into class 1. Arabic batch 2: Zubair Mahmoodh left 1 Sep.
 - Waiting for the owner's choice: notifications sent by Firebase Cloud Functions instead of the MNS bot on
   Render's free plan (it sleeps; it also depends on the sender's phone telling it).

## ONE PERSON'S DETAILS EVERYWHERE, LIVE TESTS AND SESSIONS, EXCUSES ON HOME (build 222, 2026-12-05)
 - Owner's test (2026-12-05): in People a member's page said "Not given" to every member question (Ibrahim
   Rushdhee), or showed no details at all (Abdul Latheef Ibrahim, a member in no other group); a group's page only
   offered Change and Remove. Causes: the person page read answers only from People's records, while a member's live
   in their member record; and members' questions were included only when also asked of another of their groups.
   Now (PeopleArea): a member's answers are read from their record and shown with People's for every person, from
   any list; one Change page saves member questions to the member record (as Members does) and People's to People;
   a group's page shows the person's details asked of that group; a group by answers opens its list.
 - Tests and sessions live while two people have them open (cause: the page copied the record once): others' saves
   appear; only what this person changed is theirs until saved.
 - Someone who looks after or teaches a class and learns in it: "Your own record as a student" on the class page.
 - A student's next class opens asking to be excused from it. Home lists classes with students waiting for an
   answer (for their teachers and keepers), each opening its requests.
 - The teacher was not notified of a request: the bot now also tells those who look after the class through the
   committee running it (MNS-TTS-Bot); whether Render deployed the bot and its logs ("[NGO] class_excuse: sent to
   N phone(s)" or "refused: ...") are to be checked by the owner.
 - Least classes and hours: in the class's settings, not its timetable.

## PLACES, COMBINING CLASSES, ASKING TO BE EXCUSED, CLASS REMINDERS, SETTINGS BY TOOL (build 221, 2026-12-04)
 - Places (PlacesRule in the plan; ClassPlaces): how many (0 to 5), the least total for a place, equal totals shared
   (1, 1, 3 as competitions count), decided by a chosen part, or a lucky draw by the app (classDraws, created by those
   who manage classes, never changed; rules tested); classes ranked together (either naming the other is enough; each
   class's results as in its term now). Results show the places, ties waiting for lots and "Draw lots"; the report
   card released carries the student's place. History says class actions in words (marks and reports released, lots).
 - Combining classes (ClassJoins; "Join into another class", those who manage classes): from the day, the students
   still in it come over (the same person kept once; joinedOn that day), the class joined ends the day before; both
   say so. The class joined into reads their days and marks there before the join (tests by their part's name) for
   results, places and the Students page (shown read-only with the other class's name). Imports: into the class
   joined, days after it ended are left out; into the class joined into, a student's days before they came stay out.
   (The owner brings in the Hifz files now: batch 2's before combining, the rest into batch 1.)
 - Asking to be excused (classes/{c}/excuses; rules tested): the student asks (the day, why; name and key from their
   own view), changes or takes it back while unanswered; teachers and those who look after the class answer with a
   note; accepted, a new day's marking starts them excused with the reason (still the teacher's to change).
 - Notifications through the MNS bot (ngo_notify.py updated and tested): asked to be excused (teachers), answered
   (the student), a class's day changed (its students and teachers; always comes, NotifyRules.ALWAYS).
 - Class reminders on the phone (ReminderPlan, ClassReminders): Home keeps the coming 14 days of one's classes
   (taught or learnt in) on the phone; one alarm for the next reminder, set again after a restart; exact when
   "Alarms and reminders" is allowed (SCHEDULE_EXACT_ALARM only), else within 5 minutes; Join from the notification.
 - Settings, Notifications grouped by tool (Finance, Meetings, Members, Classes, the app's features); Classes holds
   "Remind me of my classes": as it begins, before it (5 to 60 minutes), or both; on by default.

## FIELDS, THE PLAN IN SECTIONS, TIMETABLE DETAILS, DAYS CHANGED, NEXT CLASS, ON NOW, WHO MAY SIT (build 220, 2026-12-03)
 - A filled field says its question: TextInput's visible question is read as its own stop once the field holds text
   (cause: the question was only the field's hint, which screen readers read only while it is empty).
 - How it is assessed: a short list (ClassicPage, Save at the top, leaving with changes asks first): each part on its
   own page (PartPage), the participation part with "Most marks for one session"; excused absences a choice; grades
   on their own page. Points say they are the part's share of the 100.
 - Timetable: each weekly time in person (a place) or online; one online link per class (SchoolClass.onlineLink),
   checked to open; an optional "What is taught"; least classes and hours in a term (optional), progress said.
 - Days changed (ClassChange, classes/{c}/changes, rules tested: teachers and those who look after the class write,
   byEmail must be their own; its students read): cancel, move (day and time, in person or online, own link or the
   class's), extra class; with the reason and who; counted by term and by person ("Days changed" on the class page).
   The calendar, coming up and next class follow. (Phone notifications for changes come with the next build.)
 - Next class (ClassCalendar.next) on the class's page, the student's own page and the calendar ("Your next classes"),
   with "Join the class on Google Meet/Zoom/..." when online.
 - Home: one's classes on now (taught or learnt in; ClassesOnNow), until when, Join or where; gone when it ends
   (the time is checked each minute while shown).
 - Who may sit a test: a test's page lists "May sit" and "May not sit yet" apart; a student who may not sit given
   work yet sees it with what is missing but cannot open it, unless the teacher let them (the let-sit and the part go
   to the student's own view with the work).

## PARTICIPATION FROM THE TEACHER'S SHEET, STUDENTS' DAYS, TIMETABLE AND CALENDAR (build 219, 2026-12-03)
 - Owner's answers (2026-12-03): the participation mark's most is the class's own ("Participation mark out of", in
   How it is assessed, per term), not fixed at 10; parts adding up to 100 kept (each part's share of the result; tests
   are out of any mark). The Arabic teacher's sheet: 3, 2, 1 for how well they took part, 0 always absent, words a
   reason (excused); "33" was 3; Zurwath's second row in batch 2 a leftover copy. The master attendance already in the
   app is right (checked: batch 1 296 of 300 days the same, the 4 others the teacher's empty cells; batch 2 all).
 - Import, a third shape (ClassAttendanceImport.readPairs): each day two columns, the date over the names, each mark
   beside it; a row with no marks is the days' labels (topic); a name twice on a day counts once by its filled mark;
   a student not on a day is not counted that day. "The numbers are participation marks" (offered when marks go
   beyond 1): above 0 present with that mark, 0 absent; above the class's most: present, no mark, listed. A word
   meaning excused that is not a usual mark word is kept as the reason (ClassSession.reasons).
 - Days already kept: the file adds only what is missing (participation marks, reasons, students who joined later);
   where it differs (attendance or a mark) each is listed and changed only with "Change these to what the file says".
 - Sessions keep why an excused student was away (session page: "Why X was away"); kept in the student's own view.
 - Staff: a student's page shows their participation rate and each day's mark, changed there.
 - Students: their own page shows their participation rate and "Your days" (there or not when the class shows
   attendance, their mark, the reason); participation marks now go to their view with their day (read both ways).
 - Timetable: each class's weekly times (ClassSlot: day, from, to, where), set under the class's Timetable part;
   "Anything more about when it meets" stays as words. Shown wherever the class is described.
 - Academic calendar (organizations/{org}/calendar, CalendarSource): one for the whole organisation, kept by those
   who manage classes (as agreed 2026-11-17), read by everyone in classes (rules tested): no classes, exams or events,
   one day or several, for every class or some, with a note.
 - "Timetable and calendar" in Classes (ClassCalendar): the next 7 days' classes by their weekly times (none on days
   with no classes for them), coming up (the calendar, tests and work, classes and terms starting and ending),
   and every week's timetable. Each sees their own classes; a student only the work given to them.
 - A test's day is now "Day (held or given)", as the calendar shows it.

## SORTING, ONE ADD, ATTENDANCE BY STUDENT, NAMESAKES TOLD APART (build 218, 2026-12-03)
 - Sorting fixed (cause: People's lists, opened by every group since build 185, always sorted by name; members'
   "sort by" was read only by the old members list). Members in People sort by members' setting; every group has
   its own "Sort its list by" (PeopleRole.sortBy: name or one of its non-sensitive questions) on its set-up page;
   the list says "Sorted by ...". EveryoneScreen(sortedBy).
 - One Add for a group: while the name is typed, members and people of every other group whose name holds it or is
   written alike are listed (with member number or groups); choosing one adds that same person (role doc with
   their id), no copy. Saving someone new asks "same person?" for names written alike (SamePeople.alike), not only
   the same name. The separate "Add a member" (PickMember) is removed. Built-in groups are not offered members.
 - Groups by answers said on each person: in lists and on their page ("Blind peoples, by answers").
 - Shared members' duplicate-checked questions: answers in groups are checked against members' answers too.
 - Namesakes told apart where people are chosen (rememberMembersApart): member number (members' "member number"
   question; read from the list, or privately only for namesakes), else the first list question that differs: class
   students and teachers, committee people, joining, the same-person page, the add list.
 - Long-list search page: the search box sits at the top with Done.
 - Sessions: each student one choice, Present / Absent / Excused / Not counted. Students page: each student opens
   their days, each changed there (saved to that session: results and their own view follow, live).
 - Bringing a file in again: kept days get marks only for students added after them (joinedOn later), whose joined
   date moves back to their first day in the file (saveStudentDates); the page says how many marks are added.
 - Look: list pages (ClassicPage) now give their words the theme's text colour: in the dark theme headings were drawn
   black on the dark top (owner's screenshot). No fixed colours elsewhere in the screens.

## NO BARE NAMES, TERMS, JOINING BY NOTICE, ANSWERED PAIRS (build 217, 2026-12-03)
 - Answered "same person?" pairs came back (owner): People was put together before the joined list was read, and
   pairs were offered before the "different people" list was read (both empty while loading). Now People waits for
   who was joined, pairs wait for who was said apart; a joined record is folded into the one kept even if something
   of it is left in a group (Everyone.merge); a pair said apart stays apart after either is joined into someone
   else (keys taken through the joined); the member check (SamePerson) skips joined records.
 - Built-in groups Students (filled by Classes, classes.manage) and "In our committees" (people from outside in the
   organisation's groups, org.manage or groups.manage); rules recordsInto() extended. Any student who is not a
   member (typed, or using the app) becomes a person in Students when the class is saved; someone from outside typed
   in a group, in "In our committees". Earlier ones made people once (ClassesSource.keepNamedStudents when a class
   manager opens Classes; GroupsSource.keepOutsideNames when an organisation manager opens Groups); their keys in the
   class or group stay (ClassPerson.personId / GroupPerson.personId), so nothing recorded moves. Adding by name is
   offered only to those who may add to Students.
 - Live search: every multi-choice of more than 8 opens a page with a search box (Choices.kt SearchMultiChoice).
 - Terms (ClassTerm, ClassTerms): a class may have terms (name, dates); the term today falls in is counted
   (sessions, work, results, sit rules, students, report cards through ClassTerms.view/sessions/tests); a "Term
   shown" choice gives an earlier one or all. The last term's plan is the class plan; earlier ones keep theirs
   (withNext freezes it); the plan page saves the plan of the term shown (savePlan with term), approvalParts are
   the union over all terms for the rules. "Start the next term": name, dates, students ticked as going on (others
   get leftOn the day before). Students have joinedOn/leftOn: never counted outside them; newcomers to a class under
   way join today. Days before the first term count in it; after the last (when it has an end), in the last.
 - Joining by notice: Responding.joinsClass/joinsClassName; the notice's poster opens a response and adds them
   (ClassesSource.addStudent: a member through their email link, else a person in Students with their email).
 - Not done in this build: the look and feel pass (needs screenshots and the owner's eye; next).

## ATTENDANCE KEPT ELSEWHERE, SHARED MEMBERS' QUESTIONS (build 216, 2026-12-03)
 - Sessions keep excused (absent with a reason) and away (not counted that day: not in the class yet or any more).
   The class plan says how excused counts (AssessmentPlan.excused: attended / left out (start) / absent); every
   count goes through ClassResults.attendance (results, sit rules, students list, the student's own page). Teachers
   tick "excused" for an absent student in a session; students see their excused days; away days are not theirs.
 - Bringing in attendance (ClassAttendanceImport): off until those who look after the class turn it on
   (SchoolClass.attendanceImport, in the class's settings), then its teachers and keepers may. Read as written
   (register or list; a day twice: the later kept), then each name matched to a student (same name or a close
   spelling chosen at once, the rest chosen from the class closest first, or left out; one student chosen twice is
   stopped), each mark word given its meaning (P/A/E and usual words at once; any other word, in any language, and
   empty cells chosen: present, absent, excused, not counted), then the days built. Students missing from a register
   are not counted on its days. Owner's old Google Form (4 classes, Haaziru/Naadhey/Salaam) was turned into one
   register per class (P/A/E, empty where not marked) for this.
 - Members' own questions can also be asked of other groups ("Also ask it of", required or not per group), staying
   members' own (list, filters, database duplicate check); in those groups the same field id is used
   (PeopleAnswers.withShared), answered in the group's details and compared directly by SamePerson. People's
   questions page lists, for a group, the members' questions asked of it. The old "Ask one of these of other groups
   too" (MemberQuestionMove, which moved a question out of members') is removed: one clear way.

## SAME PERSON ACROSS GROUPS, RULES ON THE GROUP (build 215, 2026-12-03)
Owner's asks while testing build 214, all built:
 - "Same person?" page (SamePairScreen, ClassicPage): each name opens that person's page; Back returns to the pair
   (pairBack). Joining asks which name to keep (both spellings, the kept record's first); a member's name is changed
   through PeopleSource.save (history kept), a group record's in roleMembers (PeopleJoin.join name). The name not
   chosen is not remembered (owner). Join is offered only to who may join both. "Join" from a person's page picks
   the other record, then the same pair page.
 - Adding or approving a member (Members' add form, an application) first looks through every group this person sees
   (SamePerson.find, read once at that moment): the same answer to a members' question with the duplicate check, where
   a group asks it (same id, or a People's question with the same words); a different answer there is another
   person; where not asked or not answered, a name written alike. Matches are asked over the form (SameInGroupsDialog,
   the form keeps what was typed): choosing one adds the member and opens the two side by side in People (startPair;
   back returns where the member was added); "not any of them" adds and says name matches apart. Imports do not ask
   (many rows): People's "might be the same" list still offers names written alike.
 - A group's set-up page (RoleSetupScreen) lists "Also brought in by answers": its rules (answers, whom from, how many)
   and "Add people by answers"; such a rule has no name of its own (AnswerGroup.into set, name ""). Set up groups lists
   only groups by answers of their own. Built-in Guests and Paid or paying take no rules (filled by their areas).
 - Rule page says "people" (ToolWords.GROUP) unless taken from members. A rule being set up counts with members' full
   answers and its groups' answers (fixed: a new rule counted 0 where the members filter found 42).
 - Sensitive questions may be used in rules: offered to those who see sensitive answers there; sensitive answers are
   watched (PeopleQuestionsSource.watchSensitiveOf, Live.watchEach) only while a rule asks about one, and only of
   groups whose sensitive answers this person may see, so each person counts only what they may see.

## LIVE SCREENS AND A SMOOTH PEOPLE (2026-12-03, after build 213)
Rule (owner, 2026-12-03): every screen is live: what someone else changes shows at once, without leaving and coming
back. Screens watch (data/Live.kt); a one-time read is only for an action at the moment it is done (saving,
importing, exporting, filling a report, a file). Made live in this build: members' private answers for filters,
export and groups by answers (PeopleSource.watchAnswers: one listener per member, restarted only when who is a
member changes; it replaced reading every member from the server on every change), change requests' answers, a
person's classes (ClassesSource.watchClassesOf), meetings' busy times for clash checks (watchBusyTimes), the annual
report's group chooser, the platform's sign-in switch (SignInList.watchRefusing). Left as one-time on purpose: Clear
test entries' counts (a tool, read each time it opens).
People was slow and froze (owner, same day): every redraw compared every name with every other and worked out every
group by answers on the screen's thread. Now: Everyone is put together once per change; likely pairs and groups by
answers are worked out in the background (produceState + Dispatchers.Default) only when people, answers or groups
change; a pair said apart leaves at once (filtered, not worked out again); missing counts, same-answer checks, group
tools' people and filters are kept (remember) until their parts change. Names written alike (LikelySame): word
order matters ("Ahmad Muhammad" is not "Muhammad Ahmad"); same words in the same order with other spacing; a name of
two words or more that a longer one starts with ("Ahmed Ali" / "Ahmed Ali Manik", never "Ali Manik"); one or two
slips of a letter. Each name is read once, not once per pair.

## BUILT AFTER BUILD 187 (2026-12-01: groups everywhere, one list of people who are paid or pay)
Owner's asks after build 187, all built: "Groups" is the word everywhere (no "roles" in the app). Finance contacts are
no longer a group in People: a contact who is a person is kept in "Paid or paying" (built-in group "payees") and
linked (Contact.person); shops, companies and other bodies stay only in Finance contacts. Whoever sets up people
chooses which group People opens on (People > Set up groups; settings/peopleView.opensOn, rules: people.setup). The
Members view inside People carries the member tools (add, import and other tools, set up), opening Members at that
place (MembersArea startWith); there is no second members list button. One-time pages to sort what came in before:
 - Finance > Contacts > "Which contacts are people?": every unlinked contact, ticked unless the name looks like a
   shop or company (ContactKinds.looksLikeBody); a name a member has is listed apart, to link in Contacts. Keeping
   puts the ticked ones in Paid or paying, linked (FinanceSource.keepContactsAsPeople).
 - Activities > "Bring in past guests": every guest name typed in activities, with its count, all ticked; keeping
   makes one person in Guests per name and moves the name in each activity to that person (keepPastGuests).
 - Imports: a money file can have a "Person" column (yes for a person): a new contact marked so is kept in Paid or
   paying. Activity imports keep typed guests as people in Guests when the importer may record there.
Undoing a finance import leaves people it created in Paid or paying; remove them in People if wanted.
Clear test entries (owner, 2026-12-01: "everything should be supported for clearing as the app grows"): the People
part now clears everyone in every group, the built-in Guests and Paid or paying too (not in settings/roles, so added
by id), everyone's answers (personDetails with sensitive) and joinedPeople. Classes are a part of their own (with
roster, sessions, tests, mine), offered only when the organisation has Classes. People cleared while contacts or
activities stay: contacts are unlinked (person "", to sort again) and activities' chosen people become typed guest
names again, so nothing points at someone gone. Any new module adds its records to TestPiece and refs().
Import files with a "Person" column (yes/no per contact, for the owner to check): scratchpad/full/person/.
Import asks which new contacts are people (owner, 2026-12-01: "an easy view", never editing the file): the import
check shows "N new contacts. People: x. Shops, companies or offices: y." and "Check which are people" opens one page of
ticks (FinanceImport.newContacts; ticked from the file's Person column — Yes/No, blank = not said — or else by
ContactKinds.looksLikeBody). Importing uses the ticks (FinanceImport.decided). Unlinking a contact from a person kept in
Paid or paying takes them out of the group too (FinanceSource.leavePaidOrPaying) when no other contact names them; the
rules let a money recorder delete a payees record only when it is not a member and People keeps no details about them.
People list (owner, 2026-12-01): the phone's back leaves People like its Back button (it closed the app: the list
had no BackHandler). Adding to the group shown ("Add a person to X" / "Add a member") and "Set up groups" are at the
top, out of the scrolling list. The shop-or-company guess also knows Dhivehi words, P.L./PLC/Jamiyyaa and acronyms
("MTCC"); brand names ("Dhiraagu") still need the tick changed by hand.
Contact.notPerson (owner, 2026-12-01: "is it always going to show?"): a contact said to be a shop, company or office —
unticked when sorting, "not a person" on the import page, or added by hand with "A person" left unticked where asked —
is not counted or asked about again. Sorting saves both lists ("Save: N people, M not people"). The save/keep/done
buttons of the three tick pages (sorting contacts, past guests, the import's people page) are at the top, out of the list.
Group tools (owner, 2026-12-01: "every group can work with it"): a group of People shown in People has members' own
list tools — "Filter: …" (MemberFilterPage), "Set one answer for the N shown" (SetAnswerScreen, saved through
PeopleQuestionsSource.save, one change by hand each) and "Export the N shown" (ExportScreen; history people.exported)
— on its everyday questions (sensitive ones are kept apart, not offered). The same screens serve members; their words
come from LocalToolWords (members' by default, ToolWords.GROUP says "people"). Export plumbing is one Exporter
(rememberExporter) for both. Members keep their own tools through "Filter, import or export members". Still to come:
importing into a group (with the same-person check).
Committees and teams (owner, 2026-12-01): "Who plans / chairs / takes the minutes" offer "Anyone in the group"
(Places.EVERYONE, chosen alone; not for a group of all members). It is kept flat for the rules as every email in the
group and every organisation position it uses (Group.positionsIn), so the rules did not change. Choices with several
ticks name what is chosen while three or fewer ("Team leader"), "All" only for a longer list wholly chosen: "All" for
the only position offered read as "everyone".
Group ladder (owner, 2026-12-02: the executive oversees, the education committee under it runs classes): those who
manage the organisation give any group any permission wherever it sits; someone managing groups only inside a group
gives no more than the group above can do or the group could already (rules validGroup: reach within the parent's
reach plus its own earlier reach), so a delegated manager still cannot grant powers nobody gave them. Classes can also
be run by a committee without any permission: a class "Run by" a committee with "Anyone in the committee looks after
it" is changed by its people; creating a class still needs Manage classes.
Those who run the organisation see every committee's work (owner, 2026-12-02, option 1 of 2: "the owner ... can see
everything"): the owner and anyone with "manage the organisation" see each group's meetings, minutes, notices and rules
as if they were monitors (Group.seesWork, rules seesWork), and every class (rules views(), ClassesArea). Recording,
posting and changing stay with those the group chooses. Meeting notices still waiting for a chair stay with its
planners and chairs.
Class set-up (owner, 2026-12-02): anyone can teach (a teacher without the app: those who look after the class mark
its sessions); at least one teacher, not one with the app. Students: members listed; anyone else found by a search over
People's groups and app users (said with where they are from), or added by a new name. Saving takes each chosen
person as known now (a member given app access since gets their email). A new class started by someone whose one
committee was given "Manage classes" is run by that committee to begin with. The calendar and timetable: built
in build 219.
Unsaved set-ups (owner, 2026-12-02: a committee's positions and meeting choices, and a new class, were lost): a
group's and a class's set-up keep changes until Save; going back (the phone's back, now working everywhere, or
Cancel) left silently and threw them away. Now Save is at the top, out of the list; "Changes not saved yet" shows
while there are any; and leaving with changes asks "Save the changes?" (Save them / Leave without saving / Stay
here: UnsavedChangesPage).
Approving new members (owner, 2026-12-02: "adding members also needs an approver"): Set up members ->
"New members need approval" (MemberForm.approval, settings/memberForm.approval). A new permission "Approve new
members" (people.approve; give it to a position or a person). While on, only approvers add members (rules
addsMembers()); anyone else's new member is sent as an application (organizations/{org}/applications/{id}: name,
values, joinedOn, source, requestedBy, status waiting/approved/rejected, reason). Approvers see "N new members
waiting for approval" in Members (ApplicationsScreen): every answer, approve (added through PeopleSource.save with the
application's id: the same checks) or reject with a reason; whoever sent one sees "N new members you added are waiting".
Import is offered only to approvers while it is on. History: member.applied, member.application_rejected. Cleared
with the People part of Clear test entries. Next: the website membership form (applications with source "website",
fields matched to member questions in Set up members, the key kept by the MNS bot), then phone notifications for them.
Website forms / connections (owner, 2026-12-02: "any web platform, not one NGO"; the Connections design agreed
2026-10-27): Set up members -> Website forms. A connection (organizations/{org}/connections/{id}, set up by org.manage):
address (https), values to send (form=...), how the key goes (Bearer, own header, query value), where things are in
the JSON reply (paths: entries, id, answers, when, email, since, cursor; usual ones by default). The key is typed once
and sent over https to the MNS bot (POST /ngo/connections/key), which locks it with CONNECTIONS_SECRET (Fernet) at
connectionKeys/{id} (rules: no app reads it). The bot checks (POST /ngo/connections/check: from the app when someone
who approves opens Members, "Check now", or the schedule) and adds each new entry once as an application (source
"website", answers as sent in "received"); it writes as its own database user "ngo-connections-helper" (a custom
token from the notifier key, exchanged with NGO_AUTH_API_KEY), so the rules limit it to applications from a source,
a connection's status/cursor/fieldsSeen and locked keys. Approvers are notified (application_waiting). Members'
set-up matches each sent field to a question, the name, or "not used" (people.setup may change only the mapping);
answers are read as an import reads a cell; what fills no question, or fits no question, is shown, never lost.
Owner set-up done 2026-12-02: Render CONNECTIONS_SECRET and NGO_AUTH_API_KEY (an API key of the project allowed
only the Identity Toolkit API); checks every hour by .github/workflows/website-forms.yml (agreed 2026-12-02: hourly keeps Render's free plan well inside its hours; same NGO_DAILY_SECRET as the daily reminders).
Clear results (owner, 2026-12-02: after changing the form name nothing seemed to happen, the old "not found" stayed):
every check answers how it went, and the app says it in words. A check within a minute of the last with the same
settings is said ("checked less than a minute ago"), never shown as done; changed settings and a new key are checked
at once, and saving a change in what is asked checks it. The cursor is kept only for what it was asked with
(cursorFor), so another form name or start date starts over. "Only answers sent from" (startAt, optional) leaves out
older answers, such as those an older system handled: sent as "since" the first time, and filtered by date too.
New members waiting for approval are said where approvers look (owner, 2026-12-02: they were only inside "Filter,
import or export members", so the website's applications seemed lost): first in People whatever group is shown, and on
Home under "Waiting for you"; each opens the applications, and Back returns there. A check whose answers could not
be kept says so ("not_kept"), never "Connected, 0 new"; the helper logs each check's counts (no names or answers).
Applications reworked (owner, 2026-12-02: "like the money entries, a list with their names"): a list, one line each
(name, then where it came from); one opened in full (every answer as matched, what fills no question or did not fit,
"This may already be a member: ..." by the same name or a unique answer the list shows); "Approve: check and add"
opens the member form filled in from it (choices, dates, tick boxes as matched; required answers and unique answers
checked as for any new member; joined on the day it was sent, changeable), nothing added until "Approve and add";
"Reject" asks first (reason optional, kept in History).
Questions about people, one question with a setting per group (owner, 2026-12-02: "ID card required for members, not
for others"): "Required for {group}" per group it is asked of (FormField.requiredOf; empty = as before, required for
all); filling in and the missing-answers filter use the groups' own setting (PeopleAnswers.askedFor). People's
questions can be marked "No two people share the same answer" (not for sensitive ones): checked among the answers the
person may see (every group they may read); someone new added to a group with the same answer as someone in another
group is asked "Same person?" (Yes joins them, as with the same name); otherwise the answer is refused, said with
who has it. Members' own unique questions stay checked by the database, and stay members' own.
Recorded twice? (owner, 2026-12-02: a guest also paid, "the system is not doing any job here"): the app finds records
whose names are written alike (same words in any order or spacing, titles aside, a name inside a longer one with two
words or more, one or two slips of a letter; LikelySame) among those the reader may join, never two members. People
says "N pairs may be the same person recorded twice. Check them"; each pair opens "Same person?" (join, member always
kept; or "No, different people", kept in settings/peopleApart, rules: people.edit or people.setup, not offered again).
A person's page says "May be the same person as X (groups). Check" first; the join picker lists names written alike
first. "Add a member to" is not offered for the built-in Guests and Paid or paying (members are recorded as members).
Groups by answers (owner, 2026-12-02: "blind people shown through the answers of specific questions"): settings/
answerGroups (rules: people.setup), each AnswerGroup = name, base (members or a group) and a filter (members' own
filter, any question). Set up directly (owner, 2026-12-02: "link the questions to the groups"): Set up groups > "Add a group by
answers": name, taken from (everyone in any group, members, or one group), which answers bring people in (the members'
filter page over that circle's questions: members' own and People's for members; People's asked of that group; all of
them for everyone); open one to change any of it. Also kept from a filter: show Members or a group, filter it, "Keep
this filter as a group" (the same name again over the same base changes its rule). Shown in People's Show list as "Name (by answers), N" to whoever sees
its base, its people worked out each time from the answers that reader may see (members' private answers only with
people.view or people.edit; sensitive questions never); nothing stored per person, nobody added by hand. Set up roles >
"Groups by answers": change or remove (records unchanged). Not yet: asking questions of, giving permissions to, or
sending notices to a group by answers.
Both at once (owner, 2026-12-03: "the blind people of the country", members among them): a group by answers can be
shown in a group people are added to by hand ("Show them in", AnswerGroup.into): that group's people are then those
added and those the answers bring in, each once (counted once too). Its tools (owner, 2026-12-03) cover both: the
filter and export over its own questions and those of the groups the answers come from; one answer for many changes
only those added by hand (others' answers stay where they are recorded). A group by answers of its own has the filter
and export too (export: whoever may change the group it is taken from; members: those who change members). Notices
still go to committees and app users, not to groups by answers (most of their people do not use the app).

## LAST BUILD (2026-12-01, build 185, commit 36a3c8c: the one people register)
Every check passed (all app tests, all database rules tests); the APK built and the rules installed. People is the one
place on Home; questions about people asked of the groups chosen; one answer per person; sensitive answers per group
with agreement; missing-answers filter; finance contacts, guests and class people linked to the same person; "Same
person?" and joining two records. See the PEOPLE REGISTER notes below for what is still to do.

## BUILD 183 (2026-12-01, commit bbf8881: people in the organisation's own roles)
Built on next-build, every check passed (all app tests with 14 new ones, compile, all database rules tests with 7 new
ones), published to main; the APK built and the rules installed. Build 182 (a0740e1): a new class says what its usual
parts are and its first page leads on with "Go on to the other parts"; "Delete my account" removed (to come back as an
in-app request to the organisation). Build 183 adds People on Home: roles each organisation names (volunteers, people
it serves, donors...), each with its own questions and its own "See" and "Add and change" permissions, given with the
members' permissions; a member added to a role stays one person (name follows Members); someone who stops is kept as
former with the date; clearing test member records includes them.
NEXT BUILD (owner, 2026-12-01, after seeing 183: "one person, linked everywhere, in one view; the system for every kind
of NGO, never limited to disability"): People opens on Everyone: members and every role the reader may see, each person
once (joined by id), with a filter (Everyone, Members, each role, with counts) and a search; a person's page says
everything they belong to, each opening its details (a member's page in Members, Back returns to them in People).
BUILT the same day (build 184, commit da4a820): finance contacts in Everyone (a "Finance contacts" filter for those
who see finance; one linked to someone joins them, a shop stays its own entry); a person's page shows their money
(approved, summary then each entry), the activities they took part in and the classes they teach or learn in, each
for those allowed to see it; finance contacts, activity guests and class teachers and students can be chosen from
People (people in roles who are not members), kept by id (Contact.person, Activity.people/peopleIds,
ClassPerson.personId "p:{id}") apart from members, so member counts and every member feature work as before; someone
new added to a role with the name of someone in the records is asked "Same person?" (never joined by itself).
AGREED WITH THE OWNER (2026-12-01, "make sure the plan is universal and working for the future"), built in this order,
each step tested before the next:
 1. One place: People. Members leaves Home and becomes a group inside People (all member tools kept there).
 2. One questions screen: each question says whom it is asked of (Members, each role, everyone; several can be
    ticked); filtered to one group it shows that group's questions and a new question goes to that group; every kind
    of question as today (drop-downs, tick boxes, dates, conditions).
 3. One answer per person: a question asked of several groups is answered once per person and seen by whoever may
    see that person in any of their groups. Existing member answers stay where they are; asking an existing member
    question of another group copies its answers once, after the app asks. The database protection for this is
    proved by its own rules tests before anything is built on it.
 4. Sensitive questions: marked per question, answers in a separate locked part, with the person's agreement and its
    date recorded. Permissions per group, never hard-coded (owner, 2026-12-01): every group the organisation makes
    gets its own "See", "Add and change" and "See sensitive details" (members: today's members permissions and
    people.sensitive; each role: people.role.{id}.view / .edit / .sensitive), given in the same places as all
    permissions; seeing one group (or its sensitive details) never shows another's.
 5. Complete / incomplete ("Missing answers") filter per group, and filters by answers.
 6. Finance contacts and activity guests who are people: "Add their details" puts them in People in a chosen group,
    asked that group's questions; a shop stays just a contact.
 7. Joining two records of the same person (merging), moving everything that points to either.
Every screen: real headings, clear labels, focus returns, large text, fewest steps. Nothing about disability or
health is built in.
BUILT (2026-12-01, commits 9ba13d2..6bd47e8): steps 2-7.
 - Questions about people (People > Set up roles > Questions about people): one screen, filter by group, each
   question's "Asked of" ticked per group, Sensitive tick; members' own questions listed with them while members
   are shown (edited as in Members' set up). A new question asked of members only and not sensitive becomes one of
   members' own (so the members list, filters and reports use it); every other question is People's (peopleForm).
 - One answer per person (personDetails), seen through any of their groups; sensitive answers apart, only with the
   group's own "See sensitive details" (members: people.sensitive, new permission; each role: .sensitive), kept only
   when the person's agreement is ticked (date recorded). A person's page: Details first (answers, missing count,
   agreement date), "Fill in their details" / "Change their details".
 - "Only those with missing answers" filter per group (required questions; sensitive ones only for those who see them).
 - Adding someone to a role asks the questions asked of that role with their name; someone already kept elsewhere
   (a member, or "Same person?") joins the role and keeps their answers.
 - Finance: a contact who is a person kept nowhere yet can be kept in People in a chosen group ("Keep them in People
   as"), linked, details filled in in People.
 - Joining two records of one person (person's page: "Same person as another record? Join them"): the member is
   always kept; roles move, answers fill what is missing, joinedPeople/{from} points to the one kept so money,
   activities and classes recorded under either show on one page; only by someone who changes every group of both;
   never two members; can be done again safely if stopped.
 - Questions each role had of its own (build 183) are taken into People's questions once.
AGREED AND BUILT (owner, 2026-12-01: "recording activities, recording money and managing people are different
jobs; one network, many ways in"): each area records people into its own group with its own permission, without
seeing anything else in People. Built-in groups (ids fixed for the rules, names the organisation's: "guests" Guests
for activities.edit, "payees" Paid or paying for finance.record), listed and given like any group, renamed or
turned off in Set up roles. Activities: "Someone new" as a guest goes straight into Guests and is linked (Same
person? asked first when the name is already among those offered); without the group, a name as before. Finance: a
new contact has "A person, not a shop or organisation"; a person is kept in Paid or paying in the same save and
linked. Recorders see their group's names to choose from; changing or removing stays with People.
BUILT after build 185 (the three left): one of members' own questions can be asked of other groups too (People >
Questions about people, shown for Members: "Ask one of these of other groups too"; asks first; each member's answer
is copied once into their details, nothing changes unless every answer copied; the question then becomes People's,
retired from members' own, and its groups are ticked next; questions with unique answers stay members' own). A guest
typed by name in an activity: "Keep {name} in People as" a chosen group, then linked as that person. A member's page
in Members shows their answers to People's questions asked of members (sensitive ones only with people.sensitive).
PROGRESS (earlier): step 1 done (commit c1f5cca, all tests pass). Database protection for step 3/4 proved (commit d79ec19,
rules tests pass, including listing a group's answers by asking for that group: readers array-contains).
STORAGE PLAN for steps 2-4 (to build next): memberForm stays the members-only questions, their answers in member
records exactly as today. Every other question (asked of one role, several groups, or members and others) lives in
settings/peopleForm with askedOf: [group ids, "@members" for members]; its answers in personDetails/{person}.values
(sensitive ones in personDetails/{person}/sensitive/answers), readers/editors/sensitiveReaders kept by the app from
the person's groups. A member question asked of other groups too moves to peopleForm and its answers are copied
once, after the app asks. The few role questions made since build 183 (settings/roleForm_{role}) move into
peopleForm the same way. Members' screens show the shared answers in a section of their own.

## BUILD 181 (2026-12-01, commit e3993fc: classes second part, independent review fixes, a neater look)
Built on next-build, every check passed (478 app tests, compile, all database rules tests), published to main; the APK
built and the rules installed. Includes: classes v2 (committee link, monitors, teacher attendance, lesson notes,
conditions on any part, one student per page, usual plan, private roster); the review fixes (focus back on buttons,
no speaking over typing, removing a notice says what goes, response files limited by the rules, responses close at
the end of their last day, delete my account, signing out clears the phone, edits that meet a change, Android's own
dialogs, grouped cards and tool pictures); any currency; "place" not "island"; class results file names in the
person's language; "Ideas for 2027's plan". GitHub minutes: November's allowance ran out on 17 Nov (builds blocked
until the 1 Dec reset); workflows now cancel older runs and test once. Next: the people register (agreed design
below, "ONE PEOPLE REGISTER"), then requests and stock, then the rest of classes and the event report.

## What it is
A native Android app (Kotlin, Jetpack Compose) that runs a whole NGO in one place: people,
positions and committees, finance, activities, meetings and voting, classes, notices, policies,
tasks, letters and reports. A platform for many NGOs; BVISM is the first organisation.
Full design: the "NGO Management App — Design" document in Claude (living plan).
Working name "NGO Manager"; the final visible name is still open (owner raised it again 2026-11-10: "Manager" does
not fit, since every member uses it, not only those who manage). Names suggested 2026-11-10, to choose from or
improve (each to be checked on Google Play first): Gulhun, Ekuveri, Jamiyya, Commons, Kinship. Changing it
later is only display text in a few places, listed so none is missed: the app's name (strings app_name, both
languages), the Firebase project's public-facing name and email sender name (Authentication, Templates), and the
Google sign-in screen's app name (Google Cloud, OAuth branding). Hidden names stay as they are, since users never
see them and changing them would break things: the package ID mv.mns.ngo (fixed for good), the Firebase project
ID ngo-manager-9af98, and the repository name.
Branding (agreed 2026-10-27, design document): each organisation's own name, logo and colour inside the app after
sign-in, for everyone; a separate branded app for one NGO (its own name and icon on the phone, same system
underneath) possible later as a premium option, since each needs its own listing, signing key and updates.
Branding is kept as organisation data, so both use the same code.

## Agreed decisions
- Services: Firebase (Firestore database, Authentication, Cloud Messaging), Render for background
  jobs, GitHub for builds and updates (same update-without-Play system as MNS TTS).
- Sign-in: invite-only; Google sign-in or email and password; email must be confirmed; account
  linked to the member record by email. Google and a password are one account (Firebase keeps one per
  email). No "Create account": the first time with an email, a forgotten password, and adding a password
  to a Google account are one emailed link to choose a password (2026-11-10). A new organisation's owner
  asks from the sign-in screen (signed in with Google) and the platform admin approves or declines. Admins never see passwords and cannot act as someone else
  ("View as" preview, permission check screen and test accounts instead).
- Platform admin (developer) registers organisations but cannot see their data without a
  temporary grant from the organisation owner.
- Nothing about an organisation is hard-coded: categories, committees, positions, duties,
  member fields and permissions are created by its admins.
- BVISM approved the platform approach on 2026-10-18, on condition of the highest security,
  privacy and accessibility.
- UI: Jetpack Compose with Material 3 (chosen over the View-based Ui.kt from MNS TTS for
  modern components, reliable large-text reflow and semantic accessibility; Ui.kt rules —
  headings, one focus per item, focus returning — still apply).
- Languages: English and Dhivehi via Android string files; missing texts fall back to English;
  in-app language choice (AppCompat) plus the phone's own language settings on Android 13+.

## Hard rules
- NEVER keep a person as a bare name, in any module (owner, 2026-12-03: "you shouldn't do this mistake
  repeatedly. Never in any module"). Anyone added anywhere (a student, a teacher, a committee member, a contact, a
  guest, an attendee) is a real person in People: a member, or someone in a group (a built-in one filled by that
  module, or one chosen), found first among members and every group (same person checks), so they can be joined,
  asked questions and recognised later when they become a member, a teacher or anything else.
- Package ID mv.mns.ngo is permanent.
- Every screen: real headings, one focus per item, labelled controls, works at the largest font
  and display size and with magnification; no fixed heights.
- Every part must make sense when TalkBack reads it alone, in reading order: no "or ...", "above",
  "on the right" that only work visually. Each group starts with a heading that says what it is.
- Screen readers: the app must work with TalkBack AND other screen readers such as Jieshuo (the owner
  uses both). Test with both.
- Text fields: always ui/TextInput.kt TextInput (never a Compose text field). It is Android's own
  EditText with a real hint (its name for every screen reader), the visible label above it, errors
  reported as the field's error and read out by a status line. Reason (2026-10-19): Compose's field
  has no real hint; TalkBack coped after fixes, Jieshuo still heard an unnamed "edit box".
  A field's help sentence goes into its hint (TextInput `help`), never as separate text: Jieshuo read
  separate help text in the wrong place. Aim: TalkBack and Jieshuo read every screen the same way.
- Containers: ui/Components.kt Panel / Section, never Material Card or Surface. Card and Surface
  mark reading groups, and Jieshuo then read the last line first and again at the end.
  ReadingOrderTest checks every screen for reading groups (buttons excepted).
- Lines that belong together but are not a button (an email and what that person can do): use
  Modifier.readAsOne(...), never merged semantics; Jieshuo read a merged group and then each line
  again. ReadingOrderTest also checks every screen for this.
- Choices: one item from a list (kind of answer, position, language, sort by, when to ask) is a
  DropDownChoice (Android's own list, owner's choice 2026-10-25: shorter screens, easier to see);
  RadioChoices only for two or three short answers (Yes / No); dates: DateChoice (Android's own
  date picker); yes/no settings: CheckRow. Reordering is done with Move up / Move down buttons,
  never dragging.
- Screens with a long list: the main action (Add) is fixed at the top; the other tools (Import,
  Export, Set up, Positions, Who can do what) come right after the introduction, before the list,
  never after it (owner, 2026-10-25). Only Back comes after the list.
- Long screens scroll as Android's own list (owner, 2026-10-25, after the scrolling test: Compose
  lists barely move after a screen reader's two-finger swipe; Android's ListView moves freely):
  every long screen, now and in future modules, is a ClassicPage (ui/ClassicList.kt): a fixed
  Compose top (heading, main action, search) and ClassicRow rows (Heading, Line, Item, Action,
  Choice), keeping real headings, one item per row, focus return, text size and colours.
  Built: History (82), Members list, a member's page, Activities list (83). Still Compose: People
  with access, Who can do what, positions, an activity's page, set-up screens, forms (short).
- Live by default (owner, 2026-10-25): every screen, now and in every future module (notice board,
  policies, finance...), watches what it shows (data/Live.kt `watch`), so a change saved by anyone
  shows at once without leaving the screen. Only the changed item updates: list items are keyed
  (Compose `key`) so focus stays on the same item; nothing is re-announced. A record being edited
  is never replaced: the screen says "Someone else just changed this" and keeps what was typed.
  The app never polls: one connection per open screen, closed when the screen is left. Only the
  server's answer is shown (offline is never mistaken for "nothing there"); after 10 seconds with
  no answer the screen says there is no internet and fills in by itself once it is back. Changes
  while the app is closed need push notifications (planned, helper server).
- Open question: Jieshuo says "Admin" without "heading" (TalkBack says "heading"). To check: does
  Jieshuo announce headings in other apps?
- Contrast at least 4.5:1 in light and dark (palette in ui/theme/Theme.kt).
- allowBackup stays off (organisation data must not go into phone backups).
- No permission is added unless a built feature uses it.
- A feature added, changed or removed is updated everywhere it is mentioned (owner, 2026-11-03): help texts, set-up
  pages, report sections, history wording, other modules' texts, and this file; nothing may still speak of a removed
  feature (for example the "date joined question" once Joined on is built in).
- Never put a statement inside a chain of calls (db.batch().set(...).set(...)): a loop placed between the batch and
  its first .set broke the build on 2026-11-03. Add steps after the chain, or use batch().apply { }.

## Firebase (project ngo-manager-9af98, owner's Google account, Spark free plan)
- Android app mv.mns.ngo registered with the release key's SHA-1 and SHA-256.
- Sign-in methods on: Google, Email/Password (no phone, no email link). Public-facing name "NGO Manager".
- Firestore (default) database in asia-south1 (Mumbai), production mode (all access denied until
  rules are written). Location is permanent.
- app/google-services.json is the project's public settings file (API key = project address, not a
  secret). Re-download it if fingerprints or sign-in providers change.
- To do: add the MNS Technologies Google account as a second project owner, then switch the
  support email to it.

## Database rules (firebase/)
- firebase/firestore.rules — access decided by the rules, with no server: organizations/{org}/accounts/{email}
  lists who may use the app (keyed by confirmed lower-case email) with owner flag and permissions.
  Owners can do everything; others what their permissions list allows. Platform admin (confirmed email listed in
  platformAdmins/{email}, editable only in the Firebase console) registers organisations, invites the first owner and sets status/modules, but cannot
  read people or other records. Records are archived, never deleted; audit log is append-only;
  every record carries updatedBy/updatedAt checked against the server time.
- Clearing test entries (2026-11-03): rules function clearingTests(org) lets only the organisation's owner delete
  records otherwise kept for good (members, letters, approved meetings, finance, budgets, annual reports...) while
  settings/live does not exist. The owner writes settings/live once ("Real use starts now"); it is never changed or
  removed, and from then on nothing can be cleared. The audit log is never cleared. The rules tests seed
  settings/live, so every other promise is tested as in real use.
- firebase/firestore.indexes.json — account email searchable across organisations ("my organisations").
- firebase/tests/rules.test.js — the promises, tested on the emulator by .github/workflows/rules-tests.yml.
- Installed automatically by the deploy job of rules-tests.yml after all tests pass (main only), as the
  robot account github-rules-deploy-861@ngo-manager-9af98.iam.gserviceaccount.com with roles Firebase
  Rules Admin, Cloud Datastore Index Admin, Service Usage Consumer (no data access). Its key is the
  GitHub secret FIREBASE_SERVICE_ACCOUNT, created 2026-10-19; replace it yearly. An unused account
  github-rules-deploy@ (no roles, no keys) can be deleted.

## Code map (app/src/main/java/mv/mns/ngo)
- MainActivity.kt — single activity; picks Welcome / Confirm email / signed-in area from the sign-in state.
- auth/Auth.kt — Firebase sign-in (Google via Credential Manager, email and password, confirmation,
  the link to choose a password, sign out) and plain-language error messages.
- auth/SignInInput.kt — checks typed email and password before sending.
- ui/welcome/SignInSection.kt — sign-in form; ui/welcome/OrgRequestScreens.kt — asking to register a new
  organisation and its answer; ui/platform/OrgRequestsSection.kt — the platform admin's answer;
  data/OrgRequests.kt — the requests; ui/account/AccountScreens.kt — confirm email.
- data/MyOrganisations.kt — finds the organisations that registered the person's email (always asks
  the server, so offline is never mistaken for "not registered"); names come from directory/{org}.
- ui/home/SignedInArea.kt — after sign-in: opens the only organisation (or the last one opened)
  straight away, otherwise shows the list. ui/home/HomeScreens.kt — the list and the organisation's Home.
- data/Access.kt + ui/access/ — "People with access" (Admin on an organisation's Home, for owners and
  access managers): list, add a person by email, change access (permissions, on/off, owner only by
  owners). Nobody can change their own access (UI and rules). Each change goes into the history.
  Permission (data/Access.kt) lists only permissions the rules enforce.
- data/MemberForm.kt, data/People.kt + ui/members/ — the members register (Manage → Members).
  Each organisation designs its member form (Set up members, org.manage): fields with permanent ids,
  kinds of answer (text, number, date, choice, yes/no, phone, email), required, order (move up/down),
  "show in the members list", retire (answers kept); list sorted by name or a list field.
  Storage in two parts, each guarded by the rules: people/{id} (name, status, list fields: people.list)
  and people/{id}/private/details (other fields + membership history: people.view). Showing/hiding a
  field in the list moves its answers between the parts for every member. Tapping a member opens
  their details; editors get Edit. Former members are kept, never deleted. Separate from app access.
  Since build 41: kinds of answer also link (opens from details) and country (stored as the ISO code,
  named in the phone's language). "Each member's answer must be different" (text, number, phone,
  email, link): claims in organizations/{org}/unique/{field_sha256(answer)}, which the rules let
  nobody claim twice; turning it on checks existing answers first. "When to ask this": a field shows
  only for one answer of a choice, yes/no or country field (no two fields may wait for each other).
  Choices can depend on another choice field (atoll -> island), pasted as "Atoll: island, island"
  lines (ChoiceText); a changed atoll clears the island. More than 7 choices, and countries, are
  chosen on their own page with a search box (ui/Choices.kt ChoicePage). Correcting the spelling
  of one choice also corrects members' answers and dependent fields (ChoiceRename). Adding a member
  with an existing name asks to press Add again.
  Since build 43: a unique answer another member has is shown at that answer (focus moves there,
  everything typed stays). On the details page a phone number starts a call and an email a new
  message; a link shows the organisation's own button text (FormField.linkText).
  Import members (data/Import.kt, ui/members/ImportScreen.kt): turned on or off in Set up members
  (memberForm.importOn, org.manage); offered to people.edit. A CSV file or pasted spreadsheet rows,
  first row = "Full name" + the form's field names (+ optional "Active member"). Every row is checked
  first (choices, dependent choices, conditions, required, dates, yes/no, countries, unique answers,
  names already in the register); rows with problems are listed by row number and not imported.
  One history entry "members.imported"; each member's history says "Imported".
- data/History.kt + ui/history/ — the activity history (Manage → Activity history, audit.view):
  every change as a plain sentence, newest first.
- ui/home: Home's "Manage" section lists only the tools the person may use (HomeTool).
- data/Actions.kt — ActionResult, Actor, plain error wording, history entries.
- ui/Components.kt CheckRow — a real checkbox row for choices.
- data/Platform.kt + ui/platform/ — Platform area (platform admins only): register an organisation
  (organisation, directory name, first owner and a history entry in one all-or-nothing write), list
  organisations, pause/resume with confirmation. Each action is written to that organisation's own
  history (as: "platform"). Writes first check the server is reachable, so nothing is queued offline.
- Languages.kt — supported languages, current choice, switching.
- ui/theme/Theme.kt — colours, light and dark.
- ui/Components.kt — Page (scrolling screen), Notice + StatusText (spoken status), SectionTitle
  (heading), Section (card), InfoRow (one-focus row). ui/TextInput.kt — the text field every screen reader names.
- ui/welcome/WelcomeScreen.kt — first screen: introduction and language choice.
- Tests (app/src/test): LanguagesTest, WelcomeScreenTest, SignInInputTest, SignInScreensTest,
  MyOrganisationsTest, PlatformScreenTest (Robolectric).

## Build
- GitHub Actions .github/workflows/build-apk.yml: unit tests, debug and release builds on every
  push to main. Artifact NGO-Manager-APK. versionCode = run number, versionName 0.1.<run>.
  A failed run explains itself in annotations (compile/R8 errors, Gradle's summary, failed tests),
  because run logs can't always be downloaded.
- compileSdk/targetSdk 36, minSdk 24, AGP 8.10.1, Kotlin 2.0.21, Gradle 8.11.1, Compose BOM 2025.01.00.
- Permanent signing: signing/ngo-release.jks (PKCS12, alias ngo), created once by
  .github/workflows/create-signing-key.yml and locked by the GitHub secret NGO_KEYSTORE_PASSWORD.
  With both present, CI builds a signed, R8-shrunk release APK; otherwise a debug APK.
  The key must never be replaced (updates would stop installing). Owner keeps a backup of the file
  and the password.
- Done 2026-10-19: key created (run 39156837171); build #4 is the first signed release APK (~1 MB).
- Test builds reach the owner through the MNS bot: admin panel → NGO Manager, or /ngo
  (Render setting NGO_GITHUB_TOKEN: Actions read-only on ngo-manager).

## Next steps
-2. AGREED 2026-11-17 (owner), built in this order, each checked before the next:
    a. Group notices (BUILT, build 177): each group posts its own notices (at groups/{g}/board, not the meeting
       notices at groups/{g}/notices); the group chooses who posts (chairs, everyone in it, chosen positions) and
       who they reach at first (the group, with the groups above, with the groups under it); each notice may choose
       otherwise, or groups one by one; a notice for everyone goes on the organisation's board (needs Post notices).
       Copies in each group reached, written with the notice; reads and responses go through a group of one's own
       ("via"). The board shows the organisation's and one's groups' notices with where each is from, and a choice
       to show one place. Not built: "members of a kind" (from the member record) as an audience.
    b. Group rules and procedures (BUILT, build 178): kept at groups/{g}/rules by the group's chairs or chosen
       positions ("Notices and rules" part of the group set-up), with drafts, versions and confirmations as for
       policies; once published, copied to each group it reaches and, when "everyone" is ticked, among the
       organisation's policies (those who manage policies cannot change such a copy). Readers outside the group
       see the version in force (not earlier versions); confirmations go through a group of theirs ("via").
    c. Classes, its own module (the design of 2026-10-21 already had it; a class is NOT a committee: teachers and
       students by those names). A class: teachers, students (members or from outside), schedule and sessions;
       attendance per session; participation marks per session (a mark out of what the plan sets); the
       assessment plan set by the NGO (parts and weights such as attendance 20, class tests 30, participation 10,
       final 40; who may sit what, such as 70% attendance for a class test; its own grade scale such as A+ / HD);
       tests and exams with marks entered by teachers, released to students when the teacher chooses (or on a
       date), final results approved first when the NGO wants; eligibility worked out, said to each student with
       an early warning, and a list the teacher confirms with exceptions and their reasons; report cards and the
       class results; prizes paid from the class's budget; shown in Activities and the annual report. Who sees:
       teachers their classes, the education committee all (or only what is released, a setting), students their
       own (attendance always, unless turned off; marks once released). Students use the app; no public web page.
       BUILT (build 179): feature "classes" (off until the platform gives it), permissions classes.manage and
       classes.view; data/Classes.kt (plan, results, standing, warnings), data/ClassesSource.kt (classes/{c} with
       sessions, tests, and mine/{email}: each student's own view, written with every save, holding attendance when
       shown, participation, released marks and the released report card); ui/classes. Not yet: prizes from the
       class's budget, classes in Activities and the annual report, certificates; the education committee's own
       rules reach classes through group rules for now.
       BUILT (build 180, owner 2026-11-17: "nothing hard-coded or forced"): a class may be run by a committee (its
       people and monitors see it; "anyone in the committee looks after it" lets them keep it), looked after by chosen
       people, watched by chosen people or positions; the teachers' attendance, when kept, marked by anyone chosen;
       conditions to sit a part's tests on any component (or none); the path to the exam (sessions still to attend,
       ClassResults.sessionsToReach); each student's lesson of the day (ClassSession.notes) with the last one shown;
       a new class starts from the usual parts, nothing, or another class's plan. Screens: set-up as parts; sessions
       and tests as lists with a page per student and Next student. Privacy (independent review, 2026-11-17): the
       students are at classes/{c}/roster/current, not in the class's record; a student finds classes through
       collectionGroup("mine") where email (index in firestore.indexes.json) and reads the class via its own view.
       Still to build: notices to members matching conditions; a classes section
       in the annual report (the academic calendar and timetable: build 219) (no class entries in Activities: owner, 2026-11-17).
    Independent review (2026-11-17): findings shared with the owner before changing anything else.
    Links (2026-11-17): a link that opens a notice or result in the app needs a web address the phone trusts
       (Android App Links), which comes with Firebase Hosting; built with the public notice page, not before.
    d. Links: a shared notice or result opens in the app. A public web page (for people without the app) only for
       notices posted for the public, with Firebase Hosting (owner chose Firebase, 2026-11-17; Blaze plan with a
       budget alert, set up step by step with him when built).
-1. BUILT 2026-11-17 (build 175, owner: "platform admin screen is dirty", "no hard-coded categories", "allow changing
    responses", "attach files", "cannot see a direct textbox" in policies):
    - Platform admin: a home with one line per tool (requests waiting, registered organisations, register one,
      signing in, platform admins, history); each organisation opens on its own page (status, owner, features,
      pause or resume). Home tools now start with Notices, then Members, Activities, Finance, Reports, Policies.
    - Notice form: just the title and the words; pin, last day and responses under "More choices" (opens by itself
      when a notice already uses them or has a problem). No categories: a notice is an announcement, or asks for
      responses.
    - Responses: whoever posts chooses up to 3 files per response (PDF or photo, 5 MB each, kept in pieces like
      finance papers), what to attach, whether one is needed, and whether a response may change after sending
      (old notices: yes). Questions can start from an earlier notice's. Whoever posts opens each response on its own
      page with its files. Rules: files only when asked, only one's own, none added or removed once a response that
      may not change is sent, a piece never deleted without its file. Removing a notice removes its files too.
      The responses spreadsheet does not list file names (each file is opened from the response).
    - Policies: a new policy opens straight on "Write the policy" (one big box); its parts under "Contents"; what
      managers do (change the whole text, publish, details, who confirmed, remove) behind "Manage this policy".
    - NOT built, waiting for the owner's choice (rule 11): a shareable link for people without the app (a web page
      to respond). Render free sleeps (a link that seems broken), so the choice is Firebase Hosting + Functions
      (Blaze plan, card needed, normally free, budget alert) or Render paid (about 7 dollars a month).
0. Agreed 2026-11-11 (owner: build each in a smart, professional way that suits any NGO), in this order:
   a. Attendance: BUILT (build 149). Owner will comment more after using it.
   b. BUILT (build 150). Own settings: choose and order Home's tools (hide unused ones); notifications for each part of the app,
      with quiet hours; long sections open or closed. Important alerts cannot be turned off (a meeting of one's
      group announced, moved or cancelled; account safety); quiet hours hold ordinary notices, but urgent ones
      (today's meeting cancelled, a meeting starting within the hour) still come.
   c. BUILT (build 151). Annual report: next year's plan suggestions (activities held every year, with what they cost last time).
   d. The full story of a decision: under a decision, the budget it passed, its payments and the activity that
      followed; the annual report can then write "Decided on 3 March, held on 5 April, spent 4,100". A decision
      with nothing behind it stays a decision.
   e. Decisions become tasks only when someone must act: an optional "Someone needs to do this" (who, by when),
      with reminders. A plain decision is not a task.
   f. A member's timeline (joined, groups, attendance, activities, payments, letters; sections optional), and
      official letters from it: a reference letter for one event, for all they took part in, or a statement of
      what was paid to them.
   g. A notice board / notes, and documents and policies: designed fresh (owner will not describe the old system
      first, so it is not copied).
   Later (owner, 2026-11-11): membership fees with renewal reminders; donors and thank-you letters; a register of
   what the organisation owns linked to the payment that bought it; event sign-up; messages to all members or a
   group. Join dates (at least the year) from the annual reports 2011-2025, once 2025-2026 are set up; the app
   will then need "joined in 2021" when only the year is known.
   Play Protect: ask the owner for the exact words shown when installing; register for Android developer
   verification once the final app name is chosen (global in 2027).
1. Feedback from a low vision tester (large font + third-party app): pending.
2. Test sign-in and "Your organisations" on a phone (Google, email with confirmation, forgot password).
3. Owner adds his platform admin email in the Firebase console (platformAdmins/{email}, lower case),
   then registers BVISM in the app. Decision pending: same email or the MNS Technologies account.
   Done 2026-10-20: BVISM registered; People with access built.
   Done 2026-10-20: members register, activity history, clearer permission names; member form
   set-up, two-part storage with list/details/edit permissions, details page, membership history.
   Done 2026-10-20 (build 41): unique answers, conditional fields, dependent choices, long-list
   page, link and country answers, same-name warning.
   Done 2026-10-21 (build 43): duplicate shown at the field, call/email from details, link button
   text, import members.
   Done 2026-10-21 (build 44): the import check also compares unique answers with the register
   (PeopleSource.checkAgainstRegister); a name repeated in the table is told apart from one already
   in the register; "Warn about members with the same name" (memberForm.nameCheck, default on) can
   be turned off where members share names (the full name itself stays fixed and required); the
   activity history says what changed (auditLog "details") and reads who, what, then the date.
   Noted for a later update (owner, 2026-10-21):
   - Import: fix a problem row inside the app (a "Fix" button opens the row as a member form), and
     a matching map so a column with another name (for example "Name") can be matched to a field.
   Done 2026-10-21 (build 45): language choice also on Home and Your organisations (ui/LanguageChoice.kt).
   Done 2026-10-21 (build 46): Menu (top of Home and Your organisations: language, sign out);
   reasons for leaving (ready-made @resigned/@removed/@suspended/@died + the organisation's own,
   memberForm.leaveReasons; people/{id}.leftReason; list filter by reason); delete a record added
   by mistake (permission people.delete, enforced by the rules; frees its unique answers; history
   "member.deleted"); import reads Excel .xlsx (data/Xlsx.kt; Excel date numbers understood);
   shorter import instructions.
   Done 2026-10-21 (build 47): positions (data/Positions.kt, settings/positions, org.manage):
   name + default permissions; chosen on the access form (ticks its permissions, still changeable);
   shown in People with access; changing a position can also update the people in it (not owners,
   not oneself); removing a position takes it off people, their permissions stay. accounts.position;
   nobody changes their own position (rules).
   Done 2026-10-24 (build 48): permissions grouped by area (PermissionArea; each group opens from
   one button "Members: 2 of 5 chosen"); new access.view ("See who has access", read-only list) and
   people.setup ("Set up the members register", the member form; rules: settings/memberForm needs
   people.setup, other settings org.manage); "Who can do what" screen; Position and Language are
   drop-downs (ui/Choices.kt DropDownChoice, Android's own list dialog); list screens keep their
   heading and main button fixed at the top (Page(top = ...)).
   Done 2026-10-24 (build 51): the agreed design below; Who can do what shows counts and opens
   each permission with everyone as checkboxes (personal permissions change there; ones from a
   position are said and changed in Positions); the Menu shows "Your access in <organisation>";
   removing a position turns its permissions into personal ones; plurals ("1 person").
   Done 2026-10-24 (build 52): import "Update members already in the register" (MemberImport.
   checkUpdate: members found by the first unique-field column, else Full name; only filled cells
   change; "also replace answers" off by default; each change shown per row before saving; saved
   one member at a time through PeopleSource.save, so unique answers and histories work as by hand);
   "Export members" (CSV, UTF-8 for Excel; same columns as import, so a filled copy imports back).
   Done 2026-10-24 (build 54): activities log (data/Activities.kt, ui/activities/; Home tool
   "Activities"; permissions activities.view / activities.edit; rules: activities/{id} with a
   checked date, kind and involvement; settings/activities with activities.edit). Recorded with
   choices: date (today), kind (ready-made @meeting/@workshop/@training/@awareness/@event/@visit/
   @other + the organisation's own), how involved (held/attended/took part), partners and places
   remembered from earlier, members picked from the register (stored with memberIds for a member's
   page), guests, series suggested from the latest activity of the same kind and partner; title and
   notes optional; "Record it again for today"; list by month with counts and search.
   Done 2026-10-24 (build 56): place suggested from the last activity with the partner; title from
   the series' earlier session; guests remembered like partners; a member's page lists the
   activities they took part in (query memberIds); "Make a report" (data/Reports.kt ReportBuilder:
   a series is one item, the same kind and involvement without a series is one item; a first
   wording per item in the app's language, editable; include or leave out each; copy, or save as a
   .doc (simple HTML with a real heading and list) for Word and Google Docs). Reports are not
   stored yet. Later: AI rephrasing in the organisation's own style (helper server).
   Done 2026-10-24 (build 57): members suggest changes to their own details (data/SelfService.kt):
   organizations/{org}/selfLinks/{email} -> member id, kept by PeopleSource.save from the record's
   Email answers (and once for existing members by someone with people.edit + org.manage,
   settings/selfLinks.ready); rules let a person read only the record linked to their email and
   create changeRequests for it only (status waiting); people.edit approves or rejects (never
   deleted). Menu -> "My details" (record, suggestions waiting, "Suggest changes" with the member
   form in self-service mode); Members -> "N changes waiting for approval" (from -> to, Approve /
   Reject). Approving saves through PeopleSource.save with requestedBy, so the member's history
   says "Changed on <date> by <approver>, as asked by <member>" and the activity history too.
   Next: finance (owner, 2026-10-24: after activities).
   Done 2026-10-25 (build 59): Menu -> Settings (Accessibility: text size Normal/Large/Larger/
   Largest on top of the phone's, high contrast; Language) (ui/Display.kt, kept on the phone);
   every screen in ReadingOrderTest is also checked at the largest text (phone 2x and app
   Largest, real text measuring on a 360dp-wide phone): no text may run off the screen; "Set up kinds of activity" needs the new activities.setup;
   names remembered while recording moved to settings/activityNames (activities.edit).
   Next: the activity form's own fields (field builder, activities.setup); "Waiting for you" inbox;
   member categories and guest profiles; then finance.
   Done 2026-10-25 (build 65): permissions as levels (Permission.includes / withIncluded; saved lists
   hold the included ones, which the rules check; ticked and fixed with "Included in: ..."; same on
   Who can do what); clearer labels; "Make activity reports" (activities.report) for the report
   button, now at the fixed top; the activities list shows this year, with a Year drop-down.
   Done 2026-10-25 (build 66): Set up activities (activities.setup): kinds, the organisation's own
   questions on the activity form (the same field builder and storage as members: FormFields; no
   members list or unique answers there), and "Allow importing activities"; answers kept in
   activities/{id}.values and shown on the activity's page; import activities (data/Import.kt
   ActivityImport, ui/activities/ActivityImportScreen.kt): Excel/CSV/pasted, column names in the
   app's language or English, members found by full name (unknown or several listed), checked
   before saving; one history entry.
   Done 2026-10-25 (build 69): "Waiting for you" on Home (data/Inbox.kt), worked out from each
   person's permissions every time they come back to Home; left out when nothing waits. Items now:
   changes to approve (people.edit; opens Members straight at them, Back returns Home) and answers
   to one's own suggested changes (opens My details, which lists the latest answered suggestions,
   approved or not). "Seen" is kept on the phone (members cannot change requests). Back from an
   item that is now done puts focus on Menu. New kinds (expenses, tasks, meetings) join here.
   Done 2026-10-25: live screens everywhere (see Hard rules, "Live by default"): Home and the
   organisation list (access given, changed or turned off shows at once), Waiting for you, Members
   (list, details, the member's activities, changes waiting), My details, Activities (list,
   details, settings), People with access and positions, History, Platform. Saving no longer
   reloads whole lists. Kind of answer, choices depending on another answer, When to ask this and
   Sort members by are now drop-downs.
   Next: Fix problem rows inside the app (members and activities).
     Same name in activity import (owner, 2026-10-25): never guess. The row's Fix shows every
     member with that name, each with their other answers (whatever questions the organisation
     has, nothing fixed in the code), and the person importing chooses who it is. Accepting a
     unique answer (an ID card number) in the cell instead of a name: offered, not agreed.
     Choosing members who took part, smarter (owner's idea, 2026-10-25; next build):
     - each row shows more than the name: the answers the organisation shows in its members list
       (Set up members, "Show in members list"; nothing fixed in the code), so two people with the
       same name are told apart; "Former member" as now;
     - order: Chosen (at the top, to check and untick) -> Office holders (members linked by email
       to someone in People with access who has a position; row says the position, for example
       "Aminath Ali, President") -> Suggested: up to 3 others who often took part in this kind of
       activity or with this partner (not office holders, who are already pinned) -> All members
       A to Z. The live search (already there) searches all of them.
     Activity <-> finance link (owner liked it, 2026-10-25): money spent or given for an activity
     (for example charity: an Iftar for Gaza, a water well) is linked to the activity, so the
     annual report shows what was done and what it cost. Build with finance.
   Done 2026-10-25 (builds 73-79), from the owner's notes:
   - 73: a member's page says their app access (see / manage access; Give app access fills in
     their email; Back returns to the member); People with access says "Member: <name>" and an
     entry opens that member's record; selfLinks readable with people.view; Export only with
     people.edit (owner's decision).
   - 74: History builds only the entries near the screen (ui/LazyPage.kt: LazyPage, block,
     rowsInSection). TO CHECK with the owner (TalkBack and Jieshuo): quicker? each entry still one
     item? anything new heard ("in list")? If kept, the members list and other long lists follow;
     if not, History goes back to Page.
   - 75: Who took part: Chosen, Office holders (with position), Often take part (up to 3, like
     this activity), Everyone else; rows show the members list answers (namesakes told apart);
     groups fixed when the page opens. settings/officeHolders (member -> position) kept by access
     managers' phones (data/OfficeHolders.kt), readable by everyone in the organisation.
   - 77: import Fix (ui/members/ImportFix.kt): Fix row N opens the row as a small form (choices as
     drop-downs, focus on the problem cell), saving checks again and moves focus to the next
     problem row; unknown columns matched to a question by drop-down; members: "a different
     person with the same name"; activities: "Who is <name>?" (namesakes first, with their list
     answers) or leave the name out. Never guesses.
   - 79: members filter (data/MemberFilter.kt, ui/members/MemberFilterScreens.kt; Current members
     by default) and export page (ui/members/ExportScreens.kt, data/ExportStore.kt; Excel written
     by Xlsx.write, CSV, copy as text; save or share through FileProvider (cache/shared only);
     last choices and quick exports on the phone; history "members.exported").
   History lazy list (74): owner tested 2026-10-25 with TalkBack and Jieshuo: no improvement,
     scrolling still feels sticky and heavy. A helper suggested accessibility scroll actions move
     the list too little; not confirmed (two-finger scrolling is usually passed through as a
     finger drag, and Compose's scroll actions move a whole screen). Reference that scrolls well:
     Bakurubeyge Tharujama 1.0.15 (com.ahsam.bakurubey_tharujama, Flutter).
   Result (owner, 2026-10-25, Jieshuo): rows moved per two-finger swipe: 1 as now 11, 2 plain 0,
     3 lazy 2, 4 Android ListView 133 (it measured the swipe at 7003 against about 1600 for
     Compose). Our accessibility extras are not the cause (plain lines just as heavy); Compose's
     scrolling of the swipe the screen reader passes on is. Way 4 feels like the reference app.
     Decision (owner): History uses Android's own list now (ui/ClassicList.kt, build 82); once
     proven, the other long lists follow. LazyPage removed (unused); the test page stays.
   Built 2026-10-25 (build 81, ui/ScrollTest.kt): the scrolling test page below, four ways (1 as
     now: Page + Section + readAsOne; 2 plain lines; 3 LazyColumn; 4 Android ListView). Waiting
     for the owner's results. Was planned as:
   NEXT BUILD (owner agreed 2026-10-25, "next build, not now"): a scrolling test page in
     Settings -> Accessibility: the same 300-row list built three ways (Page/verticalScroll as now,
     LazyPage, Android's classic RecyclerView or ListView), each reporting whether a two-finger
     swipe arrived as a finger drag or an accessibility scroll action, the swipe's speed and how
     many rows it moved. The owner compares with Jieshuo and TalkBack; real screens change only
     after the cause is known, keeping headings, one focus per item and focus return.
   Noted for the next build (owner, 2026-10-25): People with access is a LONG screen, not a short
     one: general members get access too (300-500 people), so the app serves members, not only
     the administration. The foundation already allows it (accounts by email, members with no
     permissions sign in and see My details and Waiting for you; rules and data scale to that
     size); what to build:
     - People with access as a ClassicPage with search by email or name, and groups: Office
       holders, With permissions, Members (no extra permissions), Access turned off;
     - give access to many members at once: from the members filter ("Give app access to these 120
       members", those with an email; nobody gets permissions this way), with a check before saving
       and one history entry;
     - Who can do what and positions as ClassicPages too.
     Also noted (owner, 2026-10-25):
     - Member categories (General member, Volunteer member...; each with its own rights and
       duties, not a position): chosen when adding a member, and set for existing members smartly
       in one step (from the members filter: "Set the category of these 40 members"), like filling
       missing answers by update import. Then give app access to many at once, by category too.
     - Activities list, set up by the organisation (Set up activities), as the members list is:
       which parts each activity shows in the list and in what order (date, title, kind, how we
       were involved, partners, place, number of people, series, own questions). Nothing fixed in
       the code; the owner, for one, would not put the date first, as it is read for every row.
       And no "·" between parts: screen readers say "middle dot"; parts are joined with commas.
     - Annual report, as the owner described BVISM's work (2026-10-25), PROPOSED, to agree before
       building (and ask for the ministry's report format): activities are recorded all year
       without knowing what the report will use; at the year's end the report committee goes
       through every entry, decides what goes in, creates categories (themes such as Education,
       Awareness, Rights, or a partner such as the Ministry of Environment, decided from what the
       entries show), puts each entry under one, writes related entries (a series, or similar
       ones) as one sentence or paragraph, and rewrites single entries in report language. The
       report also has other sections (a message from the president, finance, next year's
       plans), follows a format given by the ministry, and BVISM plays it as audio at the annual
       meeting. Design proposed: a Report per year with sections from a saved template (the
       ministry's format, reused every year); a "sort the entries" flow, one entry at a time with
       a drop-down Put under (categories, Leave out, New category) and progress, the app
       suggesting the category from earlier choices and offering to move all similar entries at
       once; series kept together; several entries chosen and written as one; drafts written
       from title, kind, partners, places, dates and people, edited by the committee (AI
       rephrasing later, helper server); the committee works on it together, live, with history;
       output in order of the format as a Word file, and read aloud into an audio file with the
       phone's voice (MNS TTS for Dhivehi) for the annual meeting. Generic for any NGO.
       Format (owner, 2026-10-25): the ministry's format can change any time, so nothing about it
       is in the code: a format is the organisation's own list of sections (name, order, what
       goes in: written text, activities by category, finance, plans, with the ministry's
       instructions as help), changed whenever needed, started from pasted headings (a Word file
       later); each year's report keeps the format it was made with. BVISM's current ministry
       format (to be sent by the owner) is only the first one set up.
     - Foundation proposed (owner raised it 2026-10-25; to agree before building):
       1. Modules per organisation, turned on or off by the platform admin (Members, Activities,
          Reports, Finance, Classes, Notices...), checked by the app and the database rules; an
          organisation asks for a module from the app; the Platform area grows to manage this.
       2. Groups instead of fixed committees: each organisation creates its own (Executive
          committee, a classes committee, a report committee, a volunteers team...), with members
          from People with access, positions inside a group (today's positions belong to the
          Executive committee), and permissions given to a group like to a position. Nothing
          about committees in the code; an NGO with no report committee gives the permission to
          a person or a position instead.
       3. Annual report as its own module (not inside Activities): it gathers sections from the
          modules (activities by category from Activities; the finance statement made by the
          finance officer in Finance; written parts such as the president's message given to a
          person to write, with progress per section), in the organisation's own format; output
          as a Word file and audio.
       The ministry's sample format (owner sent it 2026-10-25, Dhivehi; it can change any time)
       has 12 sections, most of which other modules can fill by themselves:
        1 the association (name, period, registration number and date) -> organisation profile;
        2 changes to name or office -> written; 3 a statement by a leader -> written;
        4 executive committee meetings (how many; each: date, how many attended, decisions) and
        8 general meetings (same, and the annual general meeting) -> a Meetings module;
        5 changes to the constitution -> written; 6 changes to the executive committee and its
        current members -> Groups and positions (with their history);
        7 work towards the objectives, by area (the ministry suggests: social development,
        education, economic self-reliance, infrastructure, awareness, women, environment,
        occasions and other) -> Activities by category (these as suggested categories);
        9 members who joined and who left -> Members (membership history, already recorded);
        10 money received by source and spent by item, totals and balance -> Finance;
        11 next year's plans with their budget -> a Plans part (with Finance);
        12 approval at the general meeting (which meeting, how many members) and signatures of the
        president, vice president, secretary and treasurer, prepared by / checked by -> positions.
       So a format is a list of sections, each of a kind (written, activities by category,
       meetings, members joined and left, committee and changes, finance statement, plans,
       approval and signatures), with its title and the ministry's help text. Order of work
       (owner agreed 2026-10-25): modules and groups, then the modules the report needs (meetings,
       finance with the owner's last-year finance report as the example, plans), then the report
       module. Until then the activity report stays as it is, improved only by the notes above.
     Then (to agree): features for general members (notices, events and attendance, tasks from the
     executive committee, polls), the member-facing side of the app.
   Done 2026-10-25 from the notes: 85 activities list parts chosen in Set up activities (order,
     commas instead of "·"), better report drafts (titles, Write each one separately, "other");
     86 People with access for hundreds (quick list, search, groups Owners / Office holders /
     With permissions / Members / Access turned off), Who can do what and a permission's page as
     quick lists, Give app access to the members the filter shows (AccessSource.addMany); 87
     member categories (MemberForm.categoryField: a choice question named as the category) and
     Set an answer for the members the filter shows (SetAnswerScreen, via applyUpdates).
   88: features per organisation (data/Features.kt; organizations/{org}.features, no list =
     every feature; askedFor): Platform -> organisation -> Features; Menu -> Features to ask;
     Membership.can and rules featureOn take a missing feature's tools away. New modules add a
     Feature entry, their permissions' prefix, and the prefix in featureOn's list.
   Noted from the owner's tests (2026-10-26), for the next builds:
   - People with access (owner, 2026-10-26, next build): an email added by mistake (a wrong or
     non-existent address) can be fixed: "Correct the email" (the position, permissions and
     groups move to the right address in one step) and "Remove, added by mistake" (the entry is
     deleted, not just turned off; it leaves the office holders list without becoming past
     service; the history keeps who added and removed it). Not for owners, nor for oneself. The
     database rules today never delete accounts ("turned off, never deleted"); the rules and
     their tests change with it.
   - Groups and meetings, agreed with the owner 2026-10-26 (from what NGOs and board apps do:
     minutes record present / apologies / absent, chair, secretary, quorum, each decision as a
     motion with proposer, seconder and votes; minutes are a draft until approved).
     BUILD A (built 2026-10-26): one group page for everyone (GroupView: what it is for, where its
     meetings go, buttons Meetings, "Who is in it: N people" (GroupPeoplePage), "Change this
     group" only for those allowed); the set-up form (GroupPage) only behind that button, with
     Cancel; "Who served before" only in the form (everyone's own history is in their service
     record and letters); the form counts everyone (by hand and by position). Committees and
     teams is on everyone's Home. Meetings: official or informal (informal is never shared; an
     official notice needs its agenda); an online link with a "Join the meeting" button; "Who can
     read this meeting" (only this group / everyone in the organisation), starting from the
     group's "Official meetings are usually shared with". A held official meeting shared with
     everyone writes organizations/{org}/sharedMeetings/{id} in the same step (when, who came by
     name, decisions; never minutes or follow-ups); others open it from the group page or Home.
     Home: "Coming up" and "Latest meetings" (own groups' last 60 days and the newest shared),
     each opening the meeting itself.
     The "0 people" seen earlier: settings/officeHolders started empty after that update and was
     filled the first time People with access was opened; positions only change there, so it
     stays up to date.
     Later: a hidden group (only its people, monitors and those who set groups up see it; needs
     the groups query split by rules); sharing with chosen groups; "the whole record" option.
     Fixed for the next build (owner's test of build 100, 2026-10-26): Committees and teams said
     "0 people" for Hingaa committee until a group was opened and closed. Cause: the list got the
     count through a function and was not redrawn when the position holders arrived a moment
     after the groups; now GroupsArea passes the numbers (and the form gets the holders as a
     value), and Group.byPosition is the one rule for who is in by position.
     Noted from the owner (2026-10-26, for Build B): a decision need not be voted: each decision
     says how it was reached: agreed by everyone (consensus), most agreed (no count), or by vote
     (for / against / abstain); informal meetings often decide by talk alone. Ending a meeting
     with no decisions (or other parts) recorded warns the chair ("No decisions recorded: add
     them now, or end anyway"); they can be added later. Starting or recording a meeting asks
     "Official or informal" first (informal is never shared, so the group set-up has no
     sharing choice for it). Sharing with everyone shares when, who came and the decisions,
     never the minutes; "the whole record, with the minutes" stays a later option.
     Also noted (owner, 2026-10-26): a vote is on a proposal (motion); when it passes, it becomes
     the decision; the chair and those who record meetings write and edit decisions during the
     meeting (from the vote result, an agenda item or a few words) and after it. What is
     approved is the record (attendance, votes, decisions); the minutes are written from it, and
     whoever approves can first see the minutes as they will read. Before approval, others see
     only when, where and who came, with "decisions and minutes to follow"; after, the meeting
     opens as its minutes. Publishing works like leaving activities out of a report: decisions
     can be held back from what is shared (they stay in the group's full minutes, seen by the
     group, its monitors and the group above when it shares its work), and released later. A
     group that usually shares nothing can still share one meeting, or one decision.
     Minutes templates (owner, 2026-10-26): nothing hard-coded; a default template every
     organisation starts with, changed at any time by those allowed, and a group may have its
     own. The owner will share BVISM's current template and system files FOR REFERENCE ONLY:
     never copy them; the new design must be smarter, more automatic and fit any organisation.
     Learned from BVISM's current minutes (reference only, 2026-10-26): a minutes record needs a
     numbered title per group and year (Board meeting 2026/01), date, start and end time, who
     chaired, place or online service, attendance numbered (present, late, apologies, absent),
     the agenda numbered, each decision with who proposed and seconded it and the vote out of
     those present, and closing notes (for example "the online meeting cost nothing"); written
     in the organisation's own language. New design (agreed direction, not a copy): minutes are
     built from parts, not a text full of codes; the template is a list of parts to turn on,
     order and word in the organisation's language, with a live preview on the last real
     meeting; ready sentences for how a decision was reached (vote, everyone agreed, most
     agreed), names and numbers filled in; decisions tied to their agenda item and vote by id;
     numbering automatic; the service named from the link; people from the group itself, never
     app accounts; read in the app and shared as a document.
     Owner's corrections (2026-10-26): in the old system the minutes come with one button; what
     confuses people is editing the template. So the minutes template is set by those who manage
     the group, in the group's set-up (Meetings part); the recorder never edits it. Votes are
     made from an agenda item or a few words, their wording can be tidied, and a decision is
     attached to its vote (or stands alone when agreed without a vote). Approval covers the
     whole record: attendance, the votes' wording and results, the decisions. After approval the
     meeting opens as its minutes everywhere. Each decision has "share" or "keep within the
     group" (like leaving activities out of a report), set when recording and changeable later:
     the group, its monitors and the group above (when it shares its work) see every decision,
     with the kept ones marked; others see the shared minutes only. Releasing a kept decision
     later needs no new approval (only who sees it changes); changing its words after approval
     sends it for approval again.
     BUILT 2026-10-26 (this build, first half of Build B): the group set-up's Meetings part (who
     chairs and who takes the minutes, from the group's positions and organisation positions it
     uses; both record its meetings: groups keep "recorders" and "recorderPositions" flat for the
     rules; how meetings are approved: most of the group / a place / none; who official meetings
     are usually shared with; the minutes template). Minutes (data/Minutes.kt, MinutesScreens):
     parts on/off, in order, with headings, and sentences with [words] filled in; the default in
     the app's language; a live preview on a sample meeting of the group's people; read in the
     app, copied or shared. Meetings: number (2026/01), began and ended, who chaired (from those
     present who may chair), late, apologies (absent worked out), decisions as their own page
     (agenda item, words, by vote with proposer, seconder and counts / everyone agreed / most
     agreed, share or keep), notes for the group only, closing note; draft -> sent for approval
     -> approved (approvals counted in the rules; recording cannot approve; a group with no
     approval is approved as recorded); corrections asked by the group's people; changing what
     was approved sends it back; others see who came at once, and the shared decisions and the
     minutes for outside once approved. People with access: correct an email, or remove one
     added by mistake (rules allow deleting a non-owner entry, not one's own; history says it).
     Fixed 2026-10-27 (owner's tests of build 101): Committees and teams said "0 people" while the
     screen showed 9 (the owner's 14:20 screenshot): the screen reader kept an old copy of the
     Compose line; the list is now a ClassicPage like Members. Every Compose drop-down, date and
     time is said as one, "Field: choice" (clearAndSetSemantics), like the classic lists. A
     planned meeting needs its time, picked on Android's clock (TimeChoice, stored "18:30").
     "Where it is held": in person / online / both, showing only the place or link fields that
     fit. An informal meeting stays in the group, but a decision can be shared on its own
     (Decision.sharedAlone). "Share this meeting with: Nobody outside this group / Everyone".
     Heaviness moving item to item (Home and others): nothing redraws screens repeatedly; to be
     measured with the scrolling test page (swipe item by item, Way 1 Compose vs Way 4 classic)
     before anything changes. Splitting the meeting page: not wanted.
     Noted for the next build (owner, 2026-10-27) - built 2026-10-27, see BUILT below:
     - The minutes template as a short page of buttons (like the activity report): Parts and their
       order (N of 16 in use); The title; Decisions by vote (with passed / not passed words);
       Decisions without a vote; Decisions kept within the group; How the minutes will read; then
       Use this / Back to the default / Cancel. Each small page lists only its own [words], each
       with what it means ("[abstained]: how many did not vote"), and its own preview.
     - Inserting a [word] without typing: an "Insert a word" drop-down under each box, put in at
       the cursor; and typing "[" shows that box's words right under it, announced ("7 words to
       insert") and reachable by swiping, like Telegram's command list (owner: it works for him
       there). Test with TalkBack and Jieshuo.
     - Clearer group set-up line: "Those who chair and those who take the minutes can record this
       group's meetings, even without the 'Record meetings' permission."
     - The meeting's sharing line said "everyone sees ... the decisions" as if at once: say it in
       steps: "Once held, everyone in the organisation sees when it was and who came. Once
       approved, also the decisions it shares and its minutes. Notes and follow-ups stay with
       [group]." (The app already works so: attendance at once, "Decisions and minutes to
       follow" until approved.) A notification when a meeting ends comes with notifications.
     BUILT 2026-10-27 (agreed with the owner): group set-up as a short page of parts (profile;
     people and positions; what it can do in the app; meetings; who sees its work; term), each
     its own page with Done, Save on the parts page. Meetings part: who plans (planners), who
     chairs, who takes the minutes, "Meeting notices need approval: No / By the chairs", minutes
     approval, sharing, minutes template. Planning flow: planners plan and announce; with
     approval on, a planner's notice waits in groups/{g}/notices for a chair ("Approve and
     announce"); a chair who does not plan asks for a meeting (everything optional); announced
     just as asked (MeetingNotice.keepsAsked) it goes out at once; notices not yet out are seen
     only by planners and chairs (rules: plannerEmails/plannerPositions, chairEmails/
     chairPositions kept flat on the group; a planner writes only meetings not yet held). No
     planners chosen: those who record plan, as before. A meeting opens as its page (when,
     where, "Join on Google Meet", agenda, who came, decisions, Read the minutes, Approve, Ask for
     a correction) with "Change this meeting" only for those allowed. Minutes template as a page
     of parts, each word with its meaning, "Insert a word" at the cursor, and typing "[" offers
     the fitting words under the box, announced. Clearer lines for recorders and sharing.
     BUILT (2026-10-27, live meetings; owner's ask: smooth, smart, easy, beautiful, perfect with
     screen readers and large text):
     - Running a meeting live (ui/meetings/LiveMeeting.kt): a chair opens a planned meeting and
       taps "Start this meeting" (the main button on its day); who starts it chairs it. One page
       everyone in the group sees live: who chairs and since when, "You are marked: Present", the
       vote open now, votes taken with counts, attendance with counts, decisions. Group's list and
       Home say "Live now"; "Open the live meeting" joins it.
     - Attendance: each person is one drop-down (Present, Came late, Sent apologies, Absent, Not
       marked yet) for the chair, or the chair and the minute takers (group setting "In a live
       meeting, attendance is marked by"); "Mark everyone not yet marked as present".
     - Votes: the chair starts one (agenda item optional, a few words, proposed/seconded from those
       present, named or secret, timer none/1/2/5/10 minutes). Only those marked present who use
       the app vote, once each (Vote for / Vote against / Abstain, all alike); everyone hears
       "3 of 7 who can vote have voted". Closing stops voting first, then counts from the server.
       Votes kept apart from who voted (voters and ballots), so a secret ballot has no name; the
       rules enforce present only, once only, open vote only, before the timer (tests added).
       "Record as a decision" turns a closed vote into a decision by vote in one tap.
     - Decisions added by the chair and minute takers during it. Hand the chair to another chair
       present. End: confirmation; with no decisions a warning with "Add a decision" or "End it
       anyway". Ended, it becomes a held draft (numbered if official, end time kept; approved at
       once in a group with no approval), shared attendance goes out as before.
     - Cancel this meeting / It was not held (planner or chair, optional reason): stays on record,
       "Cancelled: reason" / "Not held: reason", under "Cancelled or not held".
     - Planned meetings past their date leave "Coming up" and appear under "Waiting to be
       recorded" for planners, chairs and recorders: "Was it held?" with "Yes, record it" (the
       record form filled from the plan) or "It was not held".
     - "Remove, created by mistake": a notice not yet held (planner or recorder) or a record still
       a draft (recorder); confirmation; history says who removed it; rules agree (tests added).
     - History sentences: started, ended, called off, removed. New recorders line as agreed.
     Noted for later (owner, 2026-10-27):
     - Going live (owner: no separate test organisation; BVISM's accounts, access, positions and
       groups stay as set up): an owner-only "Clear test entries" before handing over, choosing
       what to clear in every module that holds records (members register, activities,
       meetings and notices, service records, letters; future modules add theirs), with a
       confirmation. History is NOT cleared (owner, 2026-10-27): it stays, with one line saying
       which test entries were cleared and when (no rules change for history).
     - With notifications: a reminder the day after a meeting waiting to be recorded; the annual
       report counts only meetings recorded as held.
     - Named votes: who chose what is kept; a page showing it may come later if wanted.
     BUILT (2026-10-27, after testing the live meeting):
     - [voted] in the vote sentence: everyone who voted, abstentions included. The default
       sentence says "of [present] present, [voted] voted: ...".
     - "Offer Abstain in votes" (group, Meetings part; on by default; Group.offerAbstain). Off:
       no Abstain button in any vote, the rules refuse it (the meeting keeps openVoteChoices, the
       ballot rule accepts only those), and the group's DEFAULT sentences leave out [abstained]
       (a group's own template is never changed for it). Dhivehi word for Abstain is now
       "އެއްވެސް ފަރާތަކަށް ނުވުން" (was "ވޯޓު ނުދެއްވި", "did not vote"): owner to confirm.
     - Votes between options (Vote.options, Decision.BY_CHOICE, VoteOption): live ("Kind of vote":
       For or against / Choose between options; each option with who proposed it; "Vote for
       Team A" buttons; Abstain when offered) and when recording ("Chosen between options": options
       with votes, add/remove). Most votes wins; a tie is said as a tie. Minutes template: "A
       choice between options" sentence ([options], [results], [chosen], [voted], [abstained],
       [present]) and the words for a tie; older templates get the default ones (completed()).
     - Inserting a word in a template sentence keeps the cursor after it (InputFocus.insert edits
       the field's own text; test added). Owner to try with TalkBack and Jieshuo.
     - Positions: "Usually chairs meetings" / "Usually plans meetings"; adding that position to a
       group pre-fills its chairs / planners there (changeable; the group's set-up decides).
     - Chairs, minute takers, planners: a position held by several is offered whole ("(all 3)")
       and by each holder (Places: "position|email"), who counts only while holding it. Rules:
       recorderHolders / plannerHolders / chairHolders matched to "account position|email".
     - Handing over the chair: the runner chooses, confirms ("Offer the chair to X? They become
       the chair when they accept"); X gets a dialog and a line on the page: Accept / Decline; the
       runner can take the offer back. A chair present who is not running it can "Ask for the
       chair"; the runner gets a dialog: "Give the chair to X" / Decline. Meeting fields
       chairOfferTo(Name), chairAskedBy(Name).
     Decided (owner, 2026-10-27): Home "Coming up" shows meetings of groups one is in, not of
     groups one only monitors. Not voting needs no button (who voted is known).
     Notifications (owner, 2026-10-27): agreed A, the Render bot sends through Firebase Cloud
     Messaging; a few minutes' delay when it sleeps is fine; switch to Cloud Functions later for
     instant. Only notifications go through it: live meetings, votes and chair requests stay
     direct (Firestore, instant). Not built yet.
     Finance BUILT (2026-10-27, steps 1-2 of docs/FINANCE_DESIGN.md; owner agreed the design and
     asked for the steps to be checked on the work branch and delivered in one or two versions):
     - data/Finance.kt: Money (whole hundredths), FinanceAccount (opening on a date; held by the
       bank: left out of the balance shown, never spending; cash; closed), FinanceSettings
       (settings/finance: accounts, kinds ready-made and own, hidden kinds, approval rules per
       type: on / from an amount / approvals needed; notOwn), FinanceEntry (organizations/{org}/
       finance: in, out, transfer, refund; lines with kind, purpose, budget and budget line;
       contact; reference; status approved / waiting / not approved; approvals), Contact
       (contacts/{id}: name + detail + place, namesakes told apart), Budget (budgets/{id}: lines,
       per person x days x each, moves between lines), FinanceMath (balances, income, spending
       with refunds taken off, approval, spent per budget line, event report), FinanceSource.
     - Permissions: finance.view, finance.record, finance.approve, finance.budget, finance.setup
       (each includes view); feature "finance". Rules: entries that need approval can only be
       saved waiting; approvals in one's own name, never on what one recorded when notOwn, as
       many as the rule says; approved entries removed only by approvers; set-up needs
       finance.setup; budgets need finance.budget. Rules tests added.
     - ui/finance: Finance home (total in all accounts, this year's money in and out, waiting for
       approval with "after what is waiting", accounts with balance and held), Money out / Money
       in / Transfer forms (account, who from contacts with search and "someone new" with what
       tells them apart, lines split by kind, event or project or budget and its line, reference,
       note, "will wait for approval" said before saving), entry page (sentence, status,
       approve / not approve with reason, change, record a refund, remove made by mistake),
       entries with a filter (time, account, type, kind, who, approval), set-up (accounts, kinds,
       approval rules, notOwn), budgets and event reports (planned / spent / left per line, moves
       with reasons, report from entries: raised by whom, spent by kind with shares, surplus or
       shortfall, budget vs spent; copy and share), Home tool and "Waiting for you" for approvers.
     - Work-branch check: .github/workflows/check.yml tests and compiles next-build without
       publishing; rules tests also run on next-build (deploy stays on main).
     Steps 1-2 published 2026-10-27 (build after e554cbb). BUILT next (2026-10-31, after the
     owner's weekly limit pause; checked on the work branch):
     - Step 3, asking for money (settings: requestsOn "Pay for us", advancesOn "An advance",
       claimsOn "Pay me back"; approveRequest rule): MoneyRequest (requests/{id}: kind, about,
       lines, by, contact, status waiting / approved / not approved / closed, approvals).
       Permission finance.request "Ask for money" (no other finance access: those who only ask
       see only their own requests). Approved by finance.approve (never one's own when notOwn).
       Paying an approved request counts at once within the approved amount (rules check the
       request). An advance is its own place in the books ("adv-" + id): giving it is a transfer
       to it, spending is money out from it, the rest given back is a transfer back; Finance home
       says who still holds what. Approved requests set aside their budget line (setAside).
       Home "Waiting for you" counts requests to approve too.
     - Step 4: annual financial report per currency (opening, money in by kind and by giver,
       money out by kind with shares, events, accounts at the end, worked out from N entries),
       year chosen on the report; any filtered list of entries as text to read, copy or share
       (statements for a person, sponsor or month).
     - Receipts: photo taken or chosen (photo picker, no permission), shrunk on the phone to at
       most 300 KB, kept in receipts/{entryId} as bytes (rules: under 900 KB), opened and shared
       from the entry; "Receipt attached" in the entry's sentence.
     - Step 5: bring in entries from a file (Excel/CSV; columns of common cash-book apps; old
       categories mapped to kinds, others kept as the NGO's own; refunds as refunds; "Opening
       balance" line offered as the account's start); imported entries are approved and marked
       imported (rules: only with finance.setup); contacts made from names.
     - GitHub storage (owner, 2026-10-31: 0.5 GB full): old app files deleted (NGO Manager 66,
       MNS TTS 95 old proof/debug builds; 5 newest kept in each); NGO Manager app files now kept
       30 days (the bot delivers the newest).
     - Live meetings (owner, 2026-10-31): Home lists them under "Live now", apart from "Coming
       up"; a live meeting started on another day says its date ("Started on 27 Oct at 09:30");
       a chair may take the chair of a meeting still open from an earlier day, to end it (the
       one chairing it fell ill), said in the history ("meeting.taken").
     - Checked (owner's phone: touch dead on the lock screen): NGO Manager has no service,
       overlay, lock-screen or wake permission; it cannot touch the lock screen.
     Asked the owner: who may ask for money, by group or position ("Ask for money" given to a
       team's leader position or to the whole team in the group's set-up, ending with the team),
       or a finance setting "Everyone with access may ask".
     Noted for the next build (owner, 2026-11-01, while testing):
     - Set up finance: the approval rule for requests for money goes under the Approval heading
       with the others (shown only when a way of asking for money is on).
     - "Ask for money" permission: offered in permission lists only when the organisation has
       turned on a way of asking for money (owner's wish as understood; confirm when building).
     - Clearer approval items: "Money out (payments)", "Money in (income)", "Transfers between
       your own accounts (also taking cash from an ATM)", each page saying in one line what it
       means and that it is about entries recorded in the app, not the bank's own approval.
     - No organisation or bank named in app texts (the app is for any NGO): the "held by the
       bank" help says "2,000 for a BML NGO account"; make it general ("for example, a minimum
       balance the bank requires"). Check every text again for such names.
     - Budgets (owner, 2026-11-01, agreed "any smart, easy option that fits everyone"):
       - A budget may be one total with no lines (common for running costs: "we allocate what we
         may need"); lines stay optional for those who plan in detail. The line name hint is
         general ("Such as Food, Travel, Venue"; no local place names).
       - When recording, say in one line if a payment takes a budget or a line over what was
         planned (a warning, never a block); an over-budget line is easy to find on the budget.
       - A budgets summary for a year: every budget's planned, spent, left and money raised,
         with the totals.
       - Make clear on the budget form what a line's kind does (it links payments of that kind
         to the line; it does not limit the kinds offered when recording).
       - A budget is linked to the meeting decision that approved it ("Approved at meeting 11,
         9 Nov 2025"; opening the decision and its minutes); also a change to it or an extra
         budget passed during the year (owner, 2026-11-01: BVISM passes most budgets at the start
         of the year and extra ones, such as an unplanned camp, in later meetings).
       - Planned amount per quarter on a budget, so the annual report's "plans for next year with
         money" comes from the budgets (owner agreed; design the easiest way).
       - Spending stays approved as set up (owner, 2026-11-01: a committee asks, an approver
         approves, the treasurer pays, and the app keeps that trail). A request or entry for a
         budget shows what is left in it, so the approver can decide. No "spend without approval".
       - Past budgets: the owner will enter 2025 (and maybe 2024) budgets from the annual reports;
         link existing entries (also brought-in ones) to a budget several at a time, e.g. from a
         filtered list of entries.
     - Fixed on next-build (owner's report, 2026-11-01): "Ask for money" showed for people with
       Record money; only the "Ask for money" permission gives it now (app and rules, tested).
       Those who see finance still see requests and their status; only approvers approve.
     - Finance home: the record buttons say what they do ("Record money out", "Record money in",
       "Record a transfer"), not read as filters.
     - Bringing in entries like the members and activities imports: named "Import", offered as
       the set-up allows, with the same step-by-step instructions screen.
     - The entry form as easy and flexible as the member and activity forms.
     - Notifications (Render + FCM, agreed earlier) are the next phase after this build: a
       request waiting for approval, approved or not approved, an entry waiting.
     - Positions (owner, 2026-11-01): "Usually chairs" and "Usually takes the minutes/plans" are
       shown after all the permission groups; show them inside the Meetings group, since they are
       about meetings (they mark the usual role; they give no access).
     BUILT on next-build (2026-11-01, from the notes above):
     - Positions: "Usually chairs / Usually plans meetings" are inside the Meetings permission group
       (PermissionChecks areaExtras); the closed group says them after its count ("1 of 3 chosen,
       usually chairs meetings").
     - Set up finance: Approval lists "Money out (payments)", "Money in (income)", "Transfers between
       your own accounts (also taking cash from an ATM)" and, when a way of asking is on, "Requests
       for money"; each approval page says in one line what it covers and that it is the
       organisation's own approval in the app, not the bank's. No bank or NGO named in any text
       (checked every string: held-by-the-bank help is general now).
     - Finance home: "Record money out", "Record money in", "Record a transfer".
     - Import entries (was "Bring in"): turned on in Set up finance ("Allow importing entries",
       FinanceSettings.importOn, off by default, so BVISM turns it on again once), the same steps as
       the members import (prepare the table with the column names to copy, file or pasted rows,
       Check, result, Import N entries). Rules unchanged (imported entries need finance.setup).
     - Budgets: "How it is planned": One total (Budget.amount; new budgets start so) or Split into
       lines; a line's kind is explained where it is chosen; line name hint general; "Plan it by
       quarter" (Budget.quarters, four amounts; a reminder when they do not add up, never a block);
       "Approved at a meeting" chooses a decision from approved meetings shared with everyone
       (sharedMeetings, read only while choosing; Budget.decisionMeeting), or the decision is typed;
       the budget page opens that meeting ("Open the meeting"). "Budgets for the year": every
       budget's planned, spent, left and money raised, the totals and the quarters together.
     - Recording a payment for a budget says what it leaves in its line (or the budget), and in
       warning colour if it goes over ("You can still save it"). A payment or a request waiting for
       approval shows each budget it uses with planned, spent and left.
     - Linking past payments to a budget: entries filter "Budget" (any / not linked / each budget),
       then "Link these payments to a budget" (finance.budget): the budget and its line or "the
       line of each payment's kind"; only the parts' event, budget and line change (rules
       linkingBudget: same amounts and kinds, up to six parts, finance.budget; test added); one
       history entry "finance.linked".
     Published 2026-11-01 as build 113. Then, from the owner's test of 113 (on next-build):
     - Import entries is offered to those who record money once Set up finance allows it, like the
       members and activities imports (owner: setting it on/off stays with finance set-up). Rules:
       importing() accepts finance.record when settings/finance.importOn (test added). Only those
       who set up finance may turn the file's opening balance into the account's start; others are
       told the opening balance and who can do it.
     - Cause of "Ask for money" showing for the owner: the switch "Pay for us" read as "we pay shops
       directly", which is how BVISM works, so the owner turned it on; it really turns on asking
       before spending. Owners can do everything, so the owner saw Ask for money; people with Record
       money only did not, correctly. Fixed the words: the switches are "Asking the organisation to
       pay for something", "Asking for an advance", "Asking to be paid back", and the help says
       paying a shop or person directly needs no setting. Owner to turn the switch off again.
     - Own questions on money in and money out (FinanceSettings.questions, stored as settings/
       finance.fields; answers in FinanceEntry.values): Set up finance -> "Your own questions on
       money in and out", the same question builder as members and activities (every kind of
       answer, required, conditions, dependent choices, move up/down, retire keeping answers);
       asked on the entry form after the usual parts (not on transfers), checked before saving,
       shown on the entry's page.
     Agreed with the owner 2026-11-01 and built on next-build:
     - "Every payment belongs to a budget" (FinanceSettings.budgetRequired, on by default; Set up
       finance -> Budgets): a payment must name its budget (once the organisation has budgets).
       Money in never needs one (general income unless given for a purpose).
     - The budget line drop-down says what each line has left ("Food, 300.00 left").
     - Over the whole budget: the payment always waits for approval, even with approval off
       (FinanceEntry.overBudget, worked out on the phone; the rules cannot add up a budget, so this
       is the app's promise, and the history shows it). Its page says "Over budget by X" as it is
       now (or that the budget now covers it); those who manage budgets get "Increase the budget",
       which opens it with the shortfall added (one total) and returns to the payment to approve.
     - Changing an approved budget's whole plan asks for the meeting decision that allowed it
       (Budget.changes: date, who, from, to, decision, meeting); the budget page lists "Changes to
       the plan" after its first approval, so both meetings are heard in order.
     - Export as Excel and "Audit pack: Excel and receipts" (zip) from the entries list, made from
       the database when asked (ui/finance/FinanceExport.kt), shared through Android's share sheet.
     - Covering a short line from other lines (owner, 2026-11-01; a virement, as professional
       budgets do): when a part of a payment is bigger than its line has left but the budget as a
       whole is not over, "Cover it from other lines" lists the other lines with what each can
       spare, amounts filled in from those with most; one or several lines (FinanceEntry.lineMoves).
       The payment then always waits for approval; the approver hears "When approved, also: 150.00
       moved from Travel to Food"; approving makes the moves on the budget (rules: finance.approve
       may only add moves to a budget, test added). The recorder hears before saving that it will
       wait (also when it goes over the whole budget), so a mistake can be changed first.
     Agreed for later: receipts shared into the app from the bank app (share target: Money out,
     Money in, Attach to an entry without a receipt); automatic copy to Google Drive or moving
     receipts to Firebase Storage when an NGO needs more space; moving money between lines from
     the payment form: built (see above). Next phase: notifications (Render + FCM).
     Published 2026-11-01 as build 114. Noted from the owner's test of 114 (to build next):
     - Own questions on entries: conditions only offer the form's own questions, so nothing can
       depend on money in / money out or the kind. Add "Ask this on: money in and out / money in
       only / money out only" and conditions on the kind. The Required help says "activity" (the
       activity wording reused): give each form its own words.
     - "Requests for money" stays on Finance home while all asking switches are off when earlier
       requests exist (the owner's test request). Show it then only while a request is still open
       (waiting or approved), so it can be finished; "Ask for money" itself already hides.
       Confirm with the owner which button he heard.
     - Ticking a switch or changing a setting feels like the page is rebuilt (owner: different
       from Telegram or WhatsApp). Cause to confirm in ui/ClassicList.kt: a live change redraws the
       whole Android list; change it to update only the changed rows, keeping focus and not
       re-announcing. Not a Firestore limit.
     - Import entries, smarter like the members import: find the table's header row by itself
       (exports often start with title lines; repeated headers and total lines skipped); problem
       rows listed by row number with Fix in the app; old categories matched to kinds on one page
       (remembered for next time); "Mode" (cash / transfer) can send rows to the cash account;
       contacts matched to existing contacts and members by name, never guessed (same name: ask);
       rows already in the books (same date, amount and remark) flagged so nothing is counted
       twice; budgets chosen during import (a Budget column, or by category) as well as later.
     - Who was paid / who paid: connect to the members register (search members and contacts
       together; a member stays linked), so a member's page can show money paid to or received
       from them; most payees stay outside contacts (shops, suppliers, clients).
     Owner's answers (2026-11-01, 16:11), decided:
     - "Ask for money" showing with "everything off": the owner's screenshot shows "Asking for an
       advance" still ticked, so asking was on and the button was right (not a test request, as I
       first assumed: check the evidence before explaining). Built on next-build: the requests list
       on Finance home is now "All requests for money (waiting, approved and past)", shown while a
       way of asking is on or a request is still open; the Required help on finance questions has
       its own words (FieldEditScreen requiredHelp).
     - Import: there is no fixed old file. Design the best import (as members and activities: check,
       Fix problem rows in the app, duplicates, same names never guessed), publish its column
       layout, and the owner prepares BVISM's data to it. Points above (header row, categories to
       kinds, mode to cash account, budgets, duplicates) still apply.
     - Same names among payees (shops, people on other islands; no ID cards asked): a contact keeps
       what tells them apart (island, shop, phone, or account number when known); a new name that
       matches existing contacts asks "the same as ... or someone new?", and the last one used for
       that kind or budget is offered first; members are linked by their record.
     - NEXT VERSION, one build (owner: no separate build): the notes above from build 114 (own
       questions "Ask this on" and kind conditions; only changed rows redraw in ClassicList; smarter
       import; payees linked to members; same-name payees) AND notifications (Render + Firebase Cloud
       Messaging, as agreed 2026-10-27): POST_NOTIFICATIONS asked when first useful, each person's
       device tokens, what each person wants to receive, sender on Render with a service account
       limited to sending and reading what it needs, step-by-step setup for the owner.
     - Code stays clean: anything replaced is deleted, nothing unwired is left.
     BUILT on next-build (2026-11-01, the "next version" above):
     - Lists (ui/ClassicList.kt): cause of "the page is rebuilt" found: every live change called
       notifyDataSetChanged (every visible row bound again), and screens put "Working..." / "Saved"
       as a row above the list, changing its shape twice per save. Now the same rows in the same
       places redraw only the visible rows whose words or state changed (words not set again when
       equal; taps always act on the newest row); live status lines at the start of a ClassicPage's
       rows are shown in its fixed top (still read out). Rows added or removed still redraw the list.
     - Finance questions: "When to ask this" also offers "money in or money out" and "the kind of
       money" (FixedCondition: ids "@type" / "@kind", answered by the entry itself; the kind matches
       when any part has it). Forms that do not answer them (members, activities) never show such a
       question. Test added.
     - Who was paid / who paid: members of the register are found with the contacts (for people
       who may see the members list); choosing one makes a contact linked to the member record
       (Contact.member); contacts used last for that kind of money come first. Not yet: a member's
       page listing money paid to or received from them (next).
     - Import entries: the column names are found by themselves (title lines above are fine);
       blank lines, repeated column names and total lines are skipped and counted; "Mode: Cash"
       puts the row in the cash account; a "Budget" column links the entry to that budget (else it
       becomes the event or project); a name one contact has is linked, a name several contacts share
       is kept as written and listed (never guessed); rows already in the books (same account, date,
       amount and remark) are left out and listed. Published column layout: Date, Remark, Contact,
       Category, Cash in, Cash out, Mode, Budget, Reference. Not yet: Fix problem rows in the app,
       and one page to match old categories to kinds (remembered).
     - Notifications (owner chose, 2026-11-01: sender inside the MNS bot; important vs quiet):
       app: data/Push.kt keeps this phone's address in pushDevices/{email} (rules: only that person;
       tests), removed on sign out; after saving, Push.tell(org, event, ids) tells the bot only what
       was done on which record. The bot (naanumv/MNS-TTS-Bot ngo_notify.py, POST /ngo/notify)
       checks the Firebase sign-in (email confirmed) and the caller's access, reads the record with
       its own read-only key, works out who hears (approvers by permission, the recorder or asker,
       a group's people by email, position or all members, platform admins), never the caller, and
       sends data-only messages; the same event on the same record is sent once in 10 minutes. The
       app writes the words in its language (Notifications.kt): Important (sound): entry or request
       waiting for your approval, your entry or request approved or not, meeting planned, meeting
       started, a feature asked (platform admins); Updates (quiet): member changes to approve,
       answer to your suggested change. Android's own categories, so each can be changed in the
       phone's settings (Settings -> Notifications opens them). Home offers "Turn on notifications"
       once (Android 13+), never a surprise dialog. A tapped notification opens its organisation.
       Not yet: the day-after reminder of a meeting waiting to be recorded (needs a daily trigger,
       for example a scheduled GitHub workflow calling the bot).
       Setup done 2026-11-01 (owner): service account ngo-notifier (Cloud Datastore Viewer + Firebase
       Cloud Messaging API Admin only), its key as the Render Secret File ngo-firebase.json of the MNS
       bot; the bot's log says "[NGO] Notifications on". Replace the key yearly (delete the old one in
       Google Cloud -> Service accounts -> ngo-notifier -> Keys). Moving off Render needs only the key
       file in the new host. Instant notifications later: Firebase Cloud Functions (Blaze, card) or
       Render's paid plan.
     Published 2026-11-01 as build 115 (merged next-build into main).
     From the owner's test of 115 (2026-11-01), built:
     - The "who was paid" page (ui/finance/ContactScreens.kt ContactPage) is a ClassicPage: Jieshuo read
       the Compose radio list as "unchecked, unchecked" without names after scrolling back (stale
       copies, as with "0 people"). Someone new is added on a short page of their own.
     - Finance -> Contacts (those who record money): every contact with how many entries and requests
       name it, search, correct name / detail / place (entries keep the name they were recorded with;
       saveContact was unwired until now), "Remove, added by mistake" only while nothing names it
       (rules: delete with finance.record; test added; history "finance.contact_removed"). Contacts
       added from an entry are saved with the entry, apart from the members register.
     - Import entries shows its column names on the screen (as the members import does) and copies
       them: the usual ones, then the organisation's own questions, whose answers it now reads (checked
       like the members import; an answer that does not fit makes the row a problem row). Old
       categories: one with the name of an existing kind is that kind; the others are listed under
       "Old categories", each with a drop-down "becomes: a new kind of its own / one of the kinds".
       Tests added.
     Published 2026-11-01 as build 116. Noted from the owner's test of 116 (2026-11-02), for the next build:
     - Money in linked to a budget asks for a "Budget line" and says "20,000.00 left": lines are spending
       plans, so money in should not ask for a line (it counts as money raised for that event or project).
     - A budget with only one line: choose that line by itself (no drop-down to answer).
     - The owner's "Video documentary project" budget has one line whose name is a long description
       (typed in the line name, or made before "One total" existed, build 113). Explained: open the
       budget, Change, "How it is planned: One total", or shorten the line name. Consider a budget
       "Description" field so long text has its own place.
     - Explained (no change): an account's balance is the money in the account (approved entries), not
       the budget; a budget is a plan. Two entries waiting (out 52, in 53) give "After what is waiting
       is approved: 1.00". This is how accounting systems keep them apart.
     - Entries in a list say their status last ("... Waiting for approval"), so a screen reader user hears
       the whole sentence before knowing: say "Waiting for approval" / "Not approved" FIRST on such
       entries (approved ones say nothing, as now). An account's page gets "Waiting for approval: N"
       (opens that account's waiting entries), like Finance home's item for all accounts.
     - Import entries: names matched to the members register too (one member with the name: linked to
       their record; several members, or a member and a contact: chosen on the row, never guessed).
     - Share a receipt into the app (from the bank app or photos): Money out, Money in, or attach to an
       entry without a receipt (agreed for later 2026-10-31; owner asked about it 2026-11-02).
     From the owner's test of 116 as an approver (2026-11-02):
     - Shortcuts from Home go straight there and Back returns straight to Home: "Waiting for approval"
       (finance) opens the waiting entries themselves (not Finance home); a meeting under Live now /
       Coming up / Latest opens the meeting and Back goes to Home (today Back walks meetings -> group ->
       groups -> Home). Same rule for every Home item, now and in future modules.
     - The entries filter is seven drop-downs at the top, which confuses: make it like the members
       filter: one "Filter: <what it shows>" button opening a filter page (time, account, type, kind,
       who, approval, budget, each said plainly), with quick choices ("Waiting for approval", "This
       month", "Not linked to a budget"); nothing removed.
     - The totals line said "In: 0.00. Out: 0.00." for 2 waiting entries (totals count approved money
       only): say the listed entries' own totals, and "waiting, not counted yet" when they wait.
     - Approver's choices on a waiting entry, clearer: "Approve"; "Send back for correction" (with what
       to correct; the recorder hears it, changes the entry, and it waits again: works today under the
       name "Not approve"); "Reject" (it should not be in the books: stays in the history and the
       entry's record as rejected, never counts, leaves the waiting lists). Today an approver also sees
       "Remove, made by mistake" on waiting entries (canRemove includes approvers for everything, so a
       wrong APPROVED entry can be removed): show it to approvers only on approved entries.
     - Export as Excel, the audit pack and "Read, copy or share this list" are offered to everyone who sees
       finance (approvers too). Agreed (owner, 2026-11-02): a permission "Export and share finance"
       included in Record money (levels), which an organisation may also give alone (an auditor);
       approvers get it only if given.
     - Opening an entry from a list feels a moment slow (to measure; the data is already on the phone).
     - The donation account shows -2,000.00: opened recently, so its opening balance is 0 on its opening
       date and its whole history will be imported (owner, 2026-11-02: correct way for a new account;
       the first deposit, which covers the 2,000 the bank holds, makes it right). Smarter: while an
       account's balance is below what the bank holds, its page says why in one line ("The bank holds
       2,000.00; record or import the deposits since <opening date>") instead of a bare minus. An entry
       dated before an account's opening date is not counted: the import should say so for such rows.
     BUILT 2026-11-02 (from the notes of 116 above; owner: complete everything waiting, smarter):
     - Approvers: Approve / Send back for correction (status not_approved, said "Sent back for correction"; the
       recorder changes it and it waits again) / Reject (status "rejected": kept, never counted, never
       changed again; may still be removed if made by mistake; rules + test). Approvers remove only
       approved entries. Notifications say sent back or rejected, with the reason (bot updated, test).
       Requests keep Approve / Not approve (DecisionWords.REQUEST).
     - Permission "Export and share finance" (finance.export), included in Record money; Excel, audit pack
       and "Read, copy or share this list" need it (app only; Record money counts too for saved lists
       made before it existed).
     - Entries and requests say their state first; approved entries say nothing about it.
     - Entries filter: one "Filter: <what it shows>" button opening its own page: quick choices (waiting,
       sent back, this month, money out / in this year, payments not linked to a budget), every condition
       as a drop-down, Clear, "Show N entries". The totals add "Waiting, not counted yet: in X, out Y".
     - An account's page: "Waiting for approval in this account: N" (opens them) and, while below zero
       because of what the bank holds, one line saying why and what to record.
     - Home shortcuts: Waiting for approval opens the waiting entries and Back returns to Home; a meeting
       opened from Home (live, coming up, latest) returns to Home on Back. An entry returns to the list
       or account it was opened from (it went to Finance home before).
     - Budgets: money in asks for no line (money raised); a one-line budget uses its line; "Description"
       field (was "Note") for what a budget is for.
     - Import entries: names linked to members of the register (a contact linked to the member is made;
       a name shared by members and contacts is never guessed); unknown columns listed with "Column X
       holds" drop-downs or "Leave it out" (also makes the date column found when named differently);
       rows dated before their account's start are kept out and listed. Tests added.
     - Requests: each says its next step ("Next: someone who approves money approves it or not...").
     Published as build 117. BUILT next (2026-11-02, owner: finish everything waiting before testing):
     - Import entries: every problem row says what is wrong (date, amount, an answer) and "Fix row N" opens
       it as a small form (RowFixPage, shared with members and activities); saved, it is checked again and
       focus goes to the next row. Balance / entry-by / serial columns are left out without asking.
     - A member's page: "Money paid to them or from them: N entries" (FinanceSource.watchForMember:
       contacts linked to the member, then their entries), for those who see finance.
     - Share a receipt into the app (SharedReceipt; share target for images): Finance asks "What is it
       for?": Record money out / in with it attached, or attach it to an entry without a receipt
       (FinanceSource.attachReceipt; rules attachingReceipt: only "receipt" turns on, finance.record;
       test added; history "finance.receipt_added"). People who do not record money: the picture is let go.
     - Daily reminder (Updates channel) of a meeting planned for yesterday and not recorded, to those who
       record, plan or chair that group's meetings (else those in it with Record meetings):
       .github/workflows/daily-reminders.yml (08:17 Maldives) calls the bot's POST /ngo/daily with the
       secret NGO_DAILY_SECRET (GitHub secret + Render setting, same value). Set by the owner 2026-11-02;
       a manual run answered 202 (accepted).
     - Review fixes: an entry's page said its state twice (sentence + status line); removing an entry, and
       opening a payment from a request, now return where they came from.
     Still to measure on the phone: the moment's wait opening an entry (nothing in the code reads the
       database there).
     Agreed with the owner (2026-11-02, testing 118), for the next build:
     - Sent back for correction: the person who recorded it is notified (as now); everyone with Record money
       sees "Sent back for correction: N" in Waiting for you on Home (opens those entries) and may correct
       them (as now). Rejected ones need no action, so they are not in Waiting for you.
     - Who sees what is not approved: entries waiting, sent back or rejected are seen only by those who
       record money, approve money or set up finance. Everyone else who sees finance (See finance only,
       for example members or an auditor) sees approved entries only, and no "after what is waiting"
       figures. To be enforced by the database rules too (read of a non-approved entry needs
       finance.record / finance.approve / finance.setup), so those viewers' list asks the database for
       approved entries only (a query must match the rules); rules tests for both sides. Their own
       requests for money stay visible to those who asked.
     - Answers to one's own entries on Home (owner, 2026-11-02: a rejection must be seen at least once), like
       the answers to one's own suggested changes: "Your entries were decided: 2 approved, 1 rejected"
       (also requests for money), shown until opened once (Seen on the phone), opening a list of them with
       the reasons. Sent back stays as its own item until corrected (every recorder). One item per kind,
       with its count, never one per entry; no time limit: an item leaves when nothing is left in it.
       Refined (owner, 2026-11-02): for those who record money, ONE finance item on Home, not one per state:
       title "Your money entries", detail in one sentence of what matters, most urgent first, parts only
       when not zero: "2 to correct. Since you last looked: 3 approved, 1 rejected. 4 waiting for
       approval." Opens one page with headings in that order (To correct, Decided since you last looked
       with the reasons, Waiting for approval), each entry one item. Seen once covers the decided part
       only; "to correct" stays until corrected. Approvers keep their own item (Waiting for approval).
       Neat and the same look as the other Home items: title, one detail line, nothing else.
     BUILT 2026-11-02 (on next-build, published as the next build):
     - Entries not approved yet (waiting, sent back, rejected) seen only by the finance team (record, approve,
       manage budgets, set up): data/Finance.kt seesUnapproved; their list asks for approved entries only;
       rules: read of a non-approved entry needs one of those permissions (test added).
     - Home "Your money entries" (WaitingItem.MY_MONEY, data MyMoney, FinanceEntry.changedAt from updatedAt):
       "2 to correct. Since you last looked: 3 approved, 1 rejected. 4 waiting for approval." Opens
       MyMoneyPage (to correct: every recorder's; decided since last looked; waiting); Seen.money* on the
       phone; Back returns Home; in ReadingOrderTest at the largest text. Approvers keep Waiting for approval.
     - Programmes (Budget.programme): chosen from those used or typed on the budget form; Budgets lists
       Programmes first, each opening a report of its budgets together and spending by kind across them.
       Labels without a budget are not in programmes yet (later, if wanted).
     - NEXT PHASE STARTED: Annual report module, step 1 (owner, 2026-11-02: start the report phase now).
       data/AnnualReports.kt, ui/reports/AnnualReportArea.kt; feature "reports"; permissions reports.view
       ("See annual reports"), reports.edit ("Make annual reports", includes view); Home tool "Annual
       report"; rules: annualReports/{year} (read view, write edit, never deleted), settings/reportFormat
       (reports.edit); tests (rules + AnnualReportTest).
       Format: the organisation's own sections (title, what fills it: written / the organisation and year /
       activities / meetings / members joined and left / committee / finance / next year's plans / approval,
       and the ministry's instructions), started from a starting format or from pasted headings; move up and
       down, change, remove. Each year's report keeps the sections it was started with ("Sections of this
       report" changes only that year's). A section: its instructions, "Fill from the app" (organisation and
       year; activities of the year grouped in report sentences; the annual financial report; next year's
       budgets with quarters), the words (edited freely; filling never overwrites words already there),
       "This section is done". The whole report: read, copy, share, save as a Word file (real headings).
       An organisation whose features were chosen by the platform needs "Annual report" turned on there.
       Published as build 119. Then BUILT: meetings and committees fill (ReportFillSource, read once when the
       section opens): each group's official held meetings of the year (date, number, attendance, decisions,
       the annual general meeting said; from shared meetings where the group's own record cannot be read);
       committees with people and positions, and who left during the year (positions held through
       organisation positions are not in it yet).
       Published as build 120. Then BUILT (2026-11-02): members who joined and left (ReportPeopleSource: each
       member's history, read once, needs See member details), approval (the annual general meeting after the
       year, signature lines for office holders), committees also say the office holders now and who left a
       position. Import entries: "Who is it?" for names several people share, answered before importing
       (each person with their details; someone new; or not linked); transfers between own accounts
       (Category Transfer / ATM, column "Other account": name or number; out of this account goes to it,
       into this account comes from it; the same transfer from both statements counted once).
       Rule (2026-11-02, two failed checks): a function parameter never shares a name with a local value in
       it (whoIs, not who: the Contact column's index was "who"); text added outside addstr.py is escaped.
       BUILT 2026-11-02 (owner sent BVISM's accepted 2025 report; saved in the project as
       claude/bvism-annual-report-2025.md, with the points to correct in it): the report laid out like it, for
       any organisation and language. Word file: title centred, numbered underlined headings; in the words a
       line starting with "•" is a list item, "a | b" lines are a table (first row heading, a row with only its
       first part is a group title), a short line ending with ":" is a small heading; Thaana, Arabic or Hebrew
       makes the file right to left (Faruma). On the screen a table row is read as one sentence (spokenLine).
       Sections: meetings and committee sections may be about one committee or team (ReportSection.group), so
       executive committee meetings and general meetings are two sections; the organisation section keeps the
       registration number and date (registration, registeredOn) and fills "registered on", the number and
       the period. Meetings fill "Meeting 1:", date, members present, decisions that passed (with votes).
       Committee and office holders one numbered line each ("1. President, Name"). Members one name per item.
       Finance: data/YearStatement.kt (YearStatements.of): received by kind with givers (same giver typed
       differently is one), spent by budget or label with kinds (refunds lower it), totals, start and end
       balances, per currency, as tables. Plans: table by quarter, grouped by programme, with totals.
       Approval: the meeting sentence, a sign table for office holders, Prepared by / Checked by.
       Import entries "Who is it?" asked row by row, each row showing date, amount and remark.
       Still to agree: the two columns per quarter in BVISM's plans table (ލ and ރ). Members' numbers
       (or other answers) next to new members' names, as the 2025 report has.
       Step 2 (next): the activities
       sorted by the committee into the report's categories (the sorting flow designed 2026-10-25).
       Owner's feedback (2026-11-02): "Fill from the app" pours everything into the text box at once; he wants
       to choose, group and leave out first, as the activities quick report does. Proposed (to agree): each
       filled section opens a "Choose what goes in" page before the words: activities (the sorting flow: one
       at a time, Put under a category / Leave out / New category, similar ones moved together, a series
       written as one); meetings and decisions (tick which, leave out routine ones); members (tick); finance
       (group by budget, programme or kind; small rows into "Other"); plans (by programme or area). The
       choices are kept with the section, so filling again after new records keeps them; the words are still
       edited freely at the end.
       Bug found from the owner's test (2026-11-02): "Members joined during the year" counts members entered into the
       app in 2026 (history "imported", or "joined" when typed in by hand) as if they joined BVISM in 2026: 24 shown
       of 33, those entered before the history was kept are missing, and namesakes (two Mariyam Ibrahim, two
       Mohamed Rasheed) cannot be told apart. Fix proposed: the report uses the organisation's own "date joined"
       question (chosen once, like the member category field) and shows the member number (also chosen once)
       next to each name; adding a member by hand asks "New member, or a member from before?"; imported records
       never count as joining.
       Finance in the report (owner, 2026-11-02): per group of money in, choose "each giver on its own line" or
       "one line with how many gave" (sponsors listed one by one, the sausage sizzle's 47 small gifts as one line);
       part of "Choose what goes in".
     Noted (owner, 2026-11-02, after importing the second account's file into the first account by mistake):
       - Undo an import (proposed, to agree): one button on the import's history line removes exactly the
         entries that import added (each import gets its own number on its entries; the import already done
         before this has no number, so it is found by its import time), only for those who approve money or
         set up finance, with a confirmation saying how many entries and the total; history keeps one line.
         Better than deleting the account: an account with history is closed, never deleted, so the books
         keep their trail. Today an approver can remove entries only one at a time.
       - Owner-only "Clear test entries" before handing over (already noted) covers test approvals,
         rejections and sent-back entries.
       - Explained: the shown balance is the balance minus what the bank holds; the second account (opening 0,
         held 2,000) would show 10,684 for the same file. If the bank shows 12,684, the 2,000 deposited when
         the account was opened belongs in its opening balance.
     Proposed (owner, 2026-11-02: the new system must not repeat the old book's mistakes; to agree):
       - The second account's opening: 2,000 moved from the first account when it was opened was never
         recorded in the old book. Correct way: opening balance 0 and a transfer of 2,000 from the first
         account on the opening date (the first account goes down, the second up; neither income nor spending).
       - Setting up an account with money held by the bank and an opening balance below it: the app asks where
         that money came from ("Moved from another of our accounts" records the transfer; "Already in the
         opening balance").
       - Balance said in full: "12,684 in the account, 2,000 held by the bank, 10,684 to use", so it always
         matches the bank statement (today only the amount to use is shown).
       - Check against the bank (bank reconciliation, done monthly by professional books): type the balance
         on the bank statement for a date; the app says it matches, or the difference and the entries around
         it, so a missing entry is found the same month. Import: a Balance column in the bank file is checked
         row by row the same way.
     Noted from the main account's history (2026-11-02, 190 rows, for the helper's import file):
       - Import: "Inaam" (no u) is not understood as Prizes yet; refunds take no kind (should take the kind
         of the spending they reverse, matched by contact and amount, so the report's rows stay clean).
       - Contact names written several ways in the old book (Bml / Bank of Maldives, STO / State trade
         organisation, Maziya / MAZIYA SPORTS AND RECREATION, "Maldives Post" / "maldives port limited"):
         import could offer "Same as an existing contact?" for close names.
     Noted (2026-11-02, idea, not agreed): import rows with the same date, contact and reference (one bank
       payment split by its invoice) could come in as ONE entry with several parts, as the entry form allows.
     Noted (owner, 2026-11-02): "Every payment belongs to a budget" is checked on the entry form only; the import
       lets a payment through with a label or nothing. Proposed: in the import check, a payment dated in a year
       that has budgets and naming none is a problem row ("Which budget?", Fix offers that year's budgets);
       years without budgets keep labels. Likewise a payment with no contact is asked about (a transfer and the
       opening balance never need one; an anonymous gift is written as such, never invented).
     Noted for the next build (owner, 2026-11-02): a question kind "Several choices" (tick boxes, more than one
       answer, for example who approved in the bank), in the member, activity and finance question builders;
       stored as the chosen words, so answers already saved keep their names when the choices change later.
     Agreed in principle (owner, 2026-11-02): record who did and approved a payment in the bank (the old book
       kept it; the bank's maker and approvers). Proposed smarter than a typed list of names: a question kind
       whose choices are the people who hold a permission at the time (here "Approve money"), several allowed,
       so the list follows term changes by itself and saved answers keep the names as they were.
     Noted for the next build (owner, 2026-11-02, testing 123):
       - A "Time" kind of question in the question builders (for the time a bank shows), so an organisation
         that wants it adds it; nothing fixed in the code.
       - Undo an import: offered only while importing is on in Finance setup (as Import entries is), and only
         for 3 days after the import (owner, 2026-11-02), any import in that time, not only the last; older
         imports are not listed;
       - Bug (owner, 2026-11-02): sharing an image, "Attach to an entry" says "Every entry already has a receipt"
         when there is simply no entry to attach to (after undoing an import only rejected ones were left;
         rejected entries and transfers are never offered). Say that there is no entry yet and offer Record
         money out with the image instead; keep the receipt sentence only when entries exist and all have one.
       - Undo an import also removes the contacts that import created, when nothing else names them (no other
         entry or request); each new contact keeps its import's number. For the import already undone (no number):
         Contacts offers "Remove contacts no entry uses" once, with the count, asked first.
       - An account's page: "This year: money in 0, money out 0" reads as if nothing came in when only transfers
         did (transfers are rightly neither income nor spending). Add a line when there are any: "Moved in from
         your other accounts: 360. Moved out: 0." (owner, 2026-11-02). after that the import is part of the books and wrong entries are corrected one by one.
     BUILT 2026-11-08, build 128: Finance home shows each account's Available balance only (the account page both, with
       colours); a budget's page opens with its summary and actions (report, change, move, put on lines), then spending
       by kind and label, then the lines with their payments; the budget form in parts (About the budget, Money and
       decision, Lines; each line on its own page, focus back to it), shorter help; colours with meaning always next to
       words (ui/theme Tones: good, warn; ClassicRow.Line tone); Settings "Light or dark" (as the phone, light, dark;
       Display.theme); finance import reads optional Made by, Approved by, Signed by columns (internet banking or cheque).
     BUILT 2026-11-03, build 126: a label next to the budget on each part of an entry (EntryLine.label; entry form
       "Label (if you want)", chosen from labels used before or typed; import "Label" column; export column); a label's
       report gathers every part carrying it across budgets and years (Budgets page lists labels with events); a
       budget's page shows its spending by kind and by label. Lines stay optional (a decision with only a total keeps
       one total). Clear test entries can be used any number of times until "Real use starts now" is ticked.
     BUILT 2026-11-03 (owner: "all the noted improvements… at once", one version; each item below was noted or agreed
       on 2026-11-03 while testing build 124):
     - Finance, account page and Finance home: "Current balance" (everything, with what the bank holds) and
       "Available balance" (what can be used), as the bank shows them, with why money is held. "inaam" removed from the
       import's known words (nothing misspelt is guessed); "Prizes" is the word.
     - Budget lines worked out as a proposal writes them: How many, Of what (people, rooms, trips, or the organisation's
       own word), Each, How many times, Of what (days, nights, trips, or own word); or one amount. The budget page says
       "(15 rooms × 10 days × 500.00)". Lines saved before (people × days × each) read the same.
     - The amount passed is kept apart from the lines (authorised amount vs allocation): with lines, "Amount passed"
       stays the budget's total, the page says "Passed but not given to a line: X", and the form refuses lines adding
       up to more than was passed (lower a line, or record a change to the amount passed). Empty: the lines' total.
     - One way to choose a payment's line everywhere (FinanceMath.lineOf: the budget's only line, or its one line of
       the kind; else asked, never guessed). The finance import puts payments on their lines and asks "Which line?"
       row by row when the kind does not say; it lists "Lines this import takes over" with "Cover it from" another line
       of the same budget (recorded as a move with who, when and why; for those who manage budgets).
     - A budget's page lists its payments under each line (and "On no line"), each opening the entry, focus back on
       it; "Put the payments on their lines" puts payments on no line on their lines in one step (kind's line
       chosen, the others asked; only the line changes, as the rules' linkingBudget allows).
     - Bank roles: "Decided at a meeting" chosen from a shared meeting's recorded decision (as budgets do), or typed
       when that meeting is not in the app (BankHolder.decisionMeeting).
     - Contacts can be shown as "a well-wisher" in reports (the books keep the name). Money received in the annual
       report: each giver, one line with how many gave, or by event; sales counted as sales.
     - Members: built-in "Joined on" (today for a new member, changeable) and "Left on" when someone becomes a former
       member; the report counts joining and leaving from them; the "date joined question" choice and its code are
       removed from Set up members. Member import and export have Joined on / Left on columns.
     - Meetings: numbered by date within the year (recording a past meeting renumbers the year's later ones).
     - Annual report, committee section: one committee (a new section starts with the top-level committee), seats in
       the positions' order, then "Changes during the year" with dates, or "There were no changes…"; holders not in the
       register are pointed out before filling; an email is never shown; position names tidied when saved.
     - Annual report, activities: tick several and put them under a category in one step; per category "write
       similar ones as one sentence" (the section's choice the default); under each category "In the report it reads",
       each sentence editable and kept with the choices by its group (sorting more later changes only the sentences
       it touches; an edited one whose activities changed says so: Keep my words / Take the new words); categories
       merged; the overview says joining happens when filling; an untitled activity of the organisation's own kind
       reads "an activity on accessibility".
     - Set up activities: "Ask the report area when recording" (off by default). The activity form then offers
       Report area (choose one used before, type a new one, or leave empty), suggested from the partner, then the kind;
       at the year's end "Put N activities under the areas they were recorded with" places them in one step.
     - Filling any annual report section is no longer a one-time paste: the part the app filled is kept with the
       choices (SectionChoices.filled); while the words still hold it, the section says it is up to date, or offers
       "Update the part the app filled", replacing only that part; the committee's own paragraphs stay.
     - Clear test entries (Menu, owner only, until real use starts): members register (with suggested changes and
       letters, whose numbers start again at 1), activities, meetings and notices (with votes), finance (entries,
       receipts, requests, budgets, contacts), annual reports, who held a position before; each with its count,
       asked again with the total; "Real use starts now" turns clearing off for good. The history keeps one line.
       A future module that keeps records adds its part to data/TestEntries.kt (TestPart).
     BUILT 2026-11-02 (the next build; owner: "start", build the whole list as one version):
     - Annual report "Choose what goes in" (ui/reports/ChooseWhatGoesIn.kt; choices kept per section in
       annualReports/{year}.choices.{section}, data/AnnualReports.kt SectionChoices, saved at once, live, one after
       another; not written to the history step by step). The section page shows what is chosen and the button
       (focus returns to it); "Fill from the app" adds below the words; "Fill again, instead of the words" asks first.
       Activities: sorted one item at a time (ActivitySort: a series is one item), Put under a category (the suggested
       one as one button: most used for the same partner, else same kind and involvement), Leave out, New category,
       Skip for now, progress; after each, "Also put the N like it under X" (same kind, involvement and partner);
       categories renamed, moved, removed (their items sorted again); last year's categories offered; "Write similar
       ones as one sentence" (series always one). Filling: each category as a small heading, its activities as report
       sentences; until anything is sorted, the whole year as before.
       Meetings: each meeting and each decision ticked in or out. Members: each joined or left ticked. Finance: each
       kind of money received "each giver" or "one line with how many gave"; money spent grouped by budget, programme
       or kind (YearStatements.of spendBy). Plans: by programme or one list.
     - Members in the report (MemberYear): joining from the organisation's own date-joined question and the member
       number question (MemberForm.joinedField / numberField, Set up members "For the annual report"); without it,
       only members added by hand as new. Imported and "entered" records never count. With numbers, joined and left
       are tables (number, name, reason). Adding by hand asks "New member, or a member from before?" (history
       "entered"); the last answer is offered again for the next one.
     - Question kinds "Several choices" (FieldType.Choices: tick boxes, stored as the chosen words) and "Time"
       (FieldType.Time, "14:05"), in every question builder (members, activities, finance): forms, lists, filters,
       import (comma or semicolon; "2:05 PM", Excel times), set an answer for many.
     - Bank roles (data/Finance.kt BankHolder, ui/finance/BankRoles.kt): Set up finance -> Bank roles, off by
       default; makers, approvers, cheque signatories from members or contacts, each with from/until, the deciding
       meeting, and an account only where the bank works per account; the rule as a reminder. A payment from a bank
       account asks Internet banking or Cheque, then Made in the bank by / Approved in the bank by (several) / Signed
       by (several), offering those in the role on its date; never blocks. Said on the entry's page.
     - Undo an import: only while importing is on, for 3 days (FinanceImports.undoable; the import's number keeps its
       time); removes the contacts it added that nothing else names (contacts keep importId; rules let approvers delete
       only such contacts). Contacts: "Remove N contacts no entry uses", asked first, one history entry.
     - Import checks: with "every payment belongs to a budget", a payment in a year with budgets naming none is a
       problem row (Fix offers that year's budgets; a missing Budget or Contact column is added on the fix page); a row
       with no contact is asked about (an anonymous gift written as such); "Inaam" is Prizes; a refund takes the kind
       and budget of the payment it gives back (same contact, same amount when there is one).
     - Shared image, Attach to an entry with nothing to attach to: says so and offers Record money out with the image.
     - An account's page: "Moved in from your other accounts: X. Moved out: Y." when there are transfers this year.
     Noted (owner, 2026-11-02, after build 124), not built:
       - Bank roles: "Decided at" is typed words today; link it to the meeting's recorded decision instead (choose the
         meeting, then its decision), as budgets do with their deciding meeting.
       - Decided (owner, 2026-11-02): remove "inaam" from the import's known words; nothing misspelt is guessed in the
         code. An unknown old category goes to the "Old categories" page, matched once by the person (remembered).
       - Agreed (owner, 2026-11-02), replaces "balance said in full" in Later: an account's page shows the bank's own two
         lines, "Current balance" (everything in the account, with what the bank holds) and "Available balance" (what can
         be used). Both always shown, as the bank shows them; the same amount when the bank holds nothing.
     Noted (owner's question, 2026-11-03), proposed, not agreed: Annual report offers to start only this year and last
       year. Add "Start a report for another year" (any earlier year, typed or chosen), so an organisation can enter an
       older report or one made by hand before the app.
     Noted (owner, 2026-11-03) (BUILT 2026-11-03, see above):
       - "Clear test entries" before handing over covers EVERY module, now and future: members, activities and activity
         report drafts, meetings, finance (entries, requests, budgets, contacts, imports), annual reports (texts, choices,
         categories), and later notice board, notes, tasks... Each module adds itself to the clear tool when it is built,
         so nothing is missed. Owner only, ticks per module, says the counts, asked twice. Decided (owner, 2026-11-03,
         left to the recommendation): the activity history is NOT cleared; clearing writes one line in it ("Test entries
         cleared: ..."), so the platform stays trustworthy.
       - Agreed (owner, 2026-11-03) for the next build: "Write similar ones as one sentence" per category (together / each
         on its own line), the section's setting as the default; main programmes told one by one, routine ones summed up.
     [BUILT 2026-11-03] Noted from the owner's test of 124 (2026-11-03): an activity with no title and the organisation's own kind reads
       badly in the report sentence ("Held accessibility (4 Jan 2026)."). Better: use the notes' first words or say
       "an activity on accessibility"; to fix in the next build. Also: the sorting explains joining only in the
       checkbox help; say on the sort page that similar ones are joined when the section is filled.
     [BUILT 2026-11-03] Proposed to the owner (2026-11-03, after testing the sorting; waiting for his choice):
       1. Category chosen when recording an activity (optional "Report area", from the report's categories, remembered by
          kind and partner), as monitoring practice tags work at the source; the year-end sort becomes a short review.
       2. The year-end page as a list with tick boxes: tick several, then Put under / Leave out in one step; one at a
          time stays for those who prefer it.
       3. A preview under each category, "In the report it reads:", live while sorting, so nothing waits for Fill.
       4. Filling again after more sorting: say when the sorting changed since the words were filled, and offer to
          refill (asked first, as now).
       Owner's answer (2026-11-03): agrees with 2, 3 and 4 (point 4 must remove the weakness, not only warn); worried about
       1 because categories are not known in advance. Revised proposal AGREED (owner, 2026-11-03), for the next build;
       aim (for the NGOs using it): an organisation can prepare its whole annual report in one day, however many dozens
       of activities and entries the year has; extremely easy:
       - 1 as an option in Set up activities ("Ask the report area when recording", off by default); the list grows any
         time (choose one or type a new one while recording), may be left empty (sorted at year end), and categories can
         be renamed or merged at year end.
       - 3 + 4 together: the preview is editable per sentence (as the activities quick report is); each sentence's words
         are kept with the choices, keyed by its group, so sorting more later adds or updates only the sentences it
         touches; a sentence whose activities changed after it was edited is marked "changed since you edited it"
         (keep yours / take the new one). The section's words are built from the categories and sentences, and the
         free text box stays for paragraphs of the committee's own (intro, closing). Fill is no longer a one-time paste.
     [BUILT 2026-11-03] Noted (owner's question, 2026-11-03), members joining and leaving:
       - Bug found (build 124): once a date-joined question is chosen, a member added in the app as "New member" but
         without that answer is not counted as joining (MemberYear uses only the answer). Fix: the answer when given,
         else the "joined" event's date.
       - Agreed (owner, 2026-11-03), next build: a built-in "Joined on" date on the member form (like the full name, for
         every organisation), filled with today for a new member and changeable (a member from before gets their real
         date); the report counts joining from it. Marking someone a former member asks "Left on" (today by default),
         shown with their status. Owner (2026-11-03): no linking of an own question; organisations add their own questions
         only for what the built-in ones do not cover. No moving of old answers: the app is still being built and only
         tested with BVISM, so nobody has real records yet. The "date joined question" choice (build 124) is simply
         removed from Set up members, with its code.
     [BUILT 2026-11-03] Noted (owner's question, 2026-11-03), past meetings:
       - Today: Record a meeting (group's page) takes any past date, "This meeting has been held", who came, decisions
         (how reached, votes), minutes; the minutes are written from the template. Meeting numbers are given in the order
         meetings are recorded, not by date (Meeting.nextNumber): recording past ones out of order numbers them wrongly.
         Fix: number by date within the year (renumber the year's meetings when an earlier one is added, before approval).
       - Decided (owner, 2026-11-03): only the numbering fix, in the next build. Past meetings are recorded by hand with
         Record a meeting; their minutes come from the group's template like any meeting's. No quick mode, import or
         audio feature for now.
     [BUILT 2026-11-03] Noted from the owner's test of 124 (2026-11-03), the committee section of the annual report:
       - Bug: a group whose seats are organisation positions (Group.orgPositions, BVISM's Hingaa committee) says "nobody
         yet": committeeLines lists only Group.people and ignores Group.byPosition(holders). The same people then appear
         only under "Office holders", so the committee is said twice in two ways.
       - Bug: office holders are listed in the order they were saved, not by the organisation's positions (Raees came
         sixth). Order by the positions list, then name.
       - Bug: a holder not linked to a member is shown by email ("Raees, ium005969@..."); the report must never show an
         email: their name from People with access, else "not in the members register" to fix. Two holders of a position
         meant for one person (two Raees) should be pointed out before filling.
       - Position names with two spaces ("Hingaa  secretary"): spaces tidied when saving a position.
       - Proposed: one list per committee, its seats by position order, then "Changes during the year" (who left a
         position, who took it); office holders outside every committee under "Office holders"; a "Choose what goes in"
         for the committee section is not needed once the data is right. The "served until" lines from testing go with
         "Clear test entries" (office holders' past included).
       - Owner (2026-11-03): the ministry asks only for the executive committee and its changes ("no changes" when none);
         other NGOs may have several top-level bodies. Practice found (UK charity trustees' report template): the
         governing body only, each person with their office, and the dates they acted when not the whole year.
         Proposed: a committee section is about one committee (already possible in Set up the report); a new committee
         section starts with the top-level committee (asked which when there are several; "every committee" stays a
         choice); the fill says its members by position order, then "Changes during the year" with dates (left, took
         over), or "There were no changes to <committee> in <year>." when none.
     [BUILT 2026-11-03] Noted from the owner's test of 124 (2026-11-03), finance in the annual report (2026 statement checked: every total
       adds up; the start balance 982,453.63 is the corrected 2025 end, with the 2,000 in the second account):
       - Proposed: each kind of money received shown three ways: each giver, one line with how many gave, or by event
         (the event or budget the money in was recorded for: "Donation: Sausage sizzle, 47 givers, 2,350.00; Chocolate
         day, 30 givers, 1,200.00"), so fundraising events are told apart without listing small gifts.
       - Wording: "Sales, 5 givers" should not say givers: count words per direction ("5 sales"), or "5 payments".
       - Proposed: a contact can be marked "Show as a well-wisher in reports" (anonymous donor), so the name never
         appears in any report or export for outsiders, without editing words each year.
       - Checked against both import files (2026-11-03): the recognition award is the budget "Agu Vazan Kurumuge Event"
         (plaques 15,066 + plaque fix 858.60 + hall 5,643 + dinner 19,008 = 40,575.60), split from the Buruzu payment as
         instructed; Annual Camp 95,693.40 correct. Donations 40,364 (Sausage Sizzle 8,364 from 47 gifts, 40 givers, plus
         Maziya 25,000, Hassan Haleem 5,000, two of 1,000); sales 1,440 (5 buyers). End balance 978,619.34 = main
         963,575.34 + donation account 15,044, both as the bank shows. No instruction, file or app error. Only finding: the
         Agu Vazan budget has no planned amount (planned 0, "over by 40,575.60"); the owner enters its plan and decision.
         The Sausage Sizzle gifts already carry their event in the Budget column, so "by event" needs no retyping.
     Noted (owner, 2026-11-03), import and budget lines (BUILT 2026-11-03, see above):
       - Bug: an imported payment linked to a budget gets no budget line (FinanceImport sets budget, never budgetLine),
         so a budget with lines shows nothing spent per line. Fix: the line of the same kind, as the entry form does
         (lineFor); several lines of that kind, or none, asked on the import page ("Which line?", like "Who is it?").
       - With it: lines an import takes over are listed after the check, each with "Cover it from another line" (the
         same recorded move between lines as on a payment), before importing.
       - Lines added to a budget after its payments were imported: offered once, "Put the payments on their lines"
         (by kind, the unclear ones asked).
       - Proposed (owner, 2026-11-03): a budget keeps the approved total (from its decision) and its lines apart, as
         professional budgeting does (authorised amount vs allocation): with lines, the approved total stays (220,000)
         and the app shows "Not given to a line: 1,600" by itself; lines adding up to more than the approved total are
         said before saving (a new decision needed). Today "By lines" replaces the total with the lines' sum, so a
         made-up line was the only way to keep the approved figure.
       - Proposed (owner, 2026-11-03): a budget's page lists its payments under each line (and those without a line),
         each opening the entry, for everyone who sees finance; today it shows only planned, spent and left per line.
     Agreed (owner, 2026-11-03), in the build now being made: a budget line worked out as "how many, of what (people,
       rooms, trips...), each, how many times (days, nights, trips)", or one amount, as professional budget templates
       do (quantity x unit cost x frequency); replaces "per person per day" (saved lines read as people x days x each).
     BUILT 2026-11-03 (build 126, owner agreed): a label alongside the budget, as accounting
       systems tag a transaction (Xero tracking categories, QuickBooks classes, fund accounting's fund + project):
       - Today a part of an entry has a budget OR a label (the import's one Budget column links a budget's name, any
         other name becomes a label), so a payment inside a budget cannot also say "T-shirt fundraising".
       - Proposed: each part keeps budget and line, and may also carry a label; the import gets its own "Label" column
         (Budget column only for budgets); the entry form, filter and export get Label.
       - A label's report across budgets and years: money in, money out by kind, "still to recover" (stock bought once
         and sold over years: t-shirts, books, calendars). A budget's page also shows its spending by label and by kind.
       - Lines stay optional: a decision with only a total (Road race 2025: 18,000, stall and t-shirts) keeps one total;
         kinds and labels tell its parts apart. Lines are for plans written as lines in a proposal.
       - Other cases the same answer covers: one decision paying for several activities; a sponsor's money for several
         events (already: the contact's own report); a campaign over several budgets (already: programmes); a shared
         cost split between budgets (already: one payment in parts).
       - BVISM, if agreed: budget "Road race 2025" (18,000, meeting 9 of 2025); row 47 (12,000 printing) and rows 56 to
         58 on it; row 47 and every t-shirt sale (2025 and 2026) labelled "T-shirt fundraising".
     Noted (owner, 2026-11-03), agreed in principle, NOT to build until he says (keep every screen simple and clear):
       - Annual report, money spent "by budget": a budget whose payments carry labels is split by them, as the hand-made
         2025 report did ("Road race 2025: the race 1,065.78; T-shirt fundraising 12,000"). An extra level only: a budget
         without labels reads as now; "by event" for money received is separate and unchanged.
       - "Every payment belongs to a budget" from a year the organisation chooses (Set up finance), so past years can
         have the budgets their decisions passed while their other payments keep event names.
       - 2025 budgets from the 2025 report's committee decisions: AGM and election 40,000 (meeting 1, 27 Jan); bank
         account update 15,000 (meeting 4, 11 Apr; the 3,096 Male trip of 5 May 2025 belongs to it, not running costs);
         creativity exhibition 30,000 (meeting 5, 15 Apr); Sh. atoll awareness camp 55,712 (meeting 8, 23 Jun); Quran
         recording, the remaining 9,000 (meeting 9, 29 Sep); Road race with t-shirts 18,000 (meeting 9); K. Guraidhoo
         awareness camp 10,500 (meeting 10, 23 Oct); third awareness camp, B. atoll, 70,000 (meeting 11, 9 Nov). No
         decision found for: Roadha quiz 1446 prizes, Hifz and Arabic class prizes 2024, Madhaha mubaaraiy 2025, running
         costs 2025 (they keep event names, or get budgets if the committee had passed them elsewhere).
       - Earlier years (2024, 2023...) can be imported: move the account's start to that year's opening balance and date,
         import year by year oldest first, leave out later files' "Opening balance" rows, and check each year's end
         balance against the bank before the next.
     Proposed (owner's questions, 2026-11-03, not agreed yet):
       - Import: names in the Budget column that are no budget yet are listed after the check, each with "Make it a budget"
         (amount passed, dates, decision; for those who manage budgets) or "Keep as an event name"; never made silently,
         since a budget is an authorisation and a typing slip would make a false one (accounting imports work this way:
         unknown codes are flagged and mapped or created on the review page).
       - Real use: approved entries are never deleted, only reversed by a correcting entry kept in the books (today an
         approver can remove an approved entry, with a history line). Clearing test entries already stops for good with
         "Real use starts now"; it clears only the ticked parts of that one organisation, never other organisations,
         People with access, positions, groups, set-ups or the history.
     Fixed 2026-11-08 (owner's test of 126): a worked-out line with "How many times" empty read "x 1 day" and still
       asked "Times of what"; now empty means bought once ("10 trips x 1,340.00") and "Times of what" is asked only
       once a number of times is typed.
     BUILT 2026-11-08 (build 128, owner: build them all), from the owner's test of 126 (the Finance year report stays as it is):
       - Finance home: each account shows only its Available balance; the account's own page keeps both balances.
       - A budget's page: the summary (passed, spent, left), Change the budget, and spending by kind and by label at
         the top, before the long list of lines and payments (as accounting apps open a budget).
       - The budget form in sections, like Set up meetings: About (name, description, programme, dates), Money (amount
         passed, decision, quarters), Lines (a list; each line opens its own page to add or change it).
       - Look: colours that carry meaning, always with words too (Available green, held amber, over budget red); a
         theme choice in Settings (as the phone, light, dark, high contrast); shorter help under fields (the rest behind
         a "More about this" button), slightly more compact fields. TalkBack reading unchanged.
       - Finance import: optional columns for who made, approved or signed a bank payment (internet banking, cheque),
         read when the account asks for them; past rows may leave them empty.
       - Finance's "Annual financial report" and the annual report's finance section both use the same year
         statement; to agree whether Finance keeps its own (the treasurer's working view, any year, any time) or links
         to the annual report's section instead.
       Answered, not bugs: "Since you last looked: 1 rejected" stays on Home until "Your money entries" is opened (kept
       per phone, so it is never missed); "Closed" on a budget only stops it being offered for new payments (its
       report stays; untick to reopen).
     Proposed (owner's question, 2026-11-08): "Imports done (undo one)" is hidden after 3 days (decided 2026-11-02), so
       BVISM's imports of 2-3 Nov can no longer be undone, and "Clear test entries" for finance would also remove the
       budgets. Proposed: before "Real use starts now", any import can be undone however old (the 3 days only in real
       use). Re-importing a changed file never changes entries already in the books: a row is the same when account,
       date, amount and remark match (transfers: both accounts, date, amount); same rows are left out, so a changed
       budget, label, kind or contact is not applied; a changed remark, date or amount is imported as a new entry.
     Agreed in principle (owner, 2026-11-08), NOT to build until he says:
       - Set up finance, "Undoing an import": allowed or not; for how long (3 days, a week, a month); before "Real use
         starts now" any import can always be undone. Replaces the fixed 3 days.
       - "Every payment belongs to a budget" stays a choice in Set up finance (many small NGOs keep no budgets), with
         "from the year": years before it keep event names.
       - "Make it a budget" in two places: (1) the import page, after the check and before importing: names in the
         Budget column that are no budget yet are listed (with how many rows, their years); "Make it a budget" opens
         the whole budget form with the name and dates filled in (amount passed, decision and lines added there), then
         the rows link to it; "Keep as an event name" otherwise. (2) The Budgets page: an event name already in the
         books has "Make it a budget", which then links its past payments to the new budget.
       - With (1), an organisation can clear everything (budgets too) and import, making its budgets on the way.
     BUILT 2026-11-08 (build 129, owner: build the fixes with everything noted):
       - Fixed: "Clear test entries" removed nothing for the owner. It now clears part by part in batches of 100, and
         says what was cleared and which part could not be, with why (TestEntriesSource.clear, rules test with 260
         entries). Ticked boxes say their state first ("Checked", "Not checked").
       - Set up finance, "Undoing an import": not allowed, 3 days, a week or a month (undoDays); before "Real use starts
         now" any import can be undone however old (FinanceImports.undoable with testing).
       - "Every payment belongs to a budget" from the year chosen in Set up finance (budgetFrom; empty: every year);
         earlier years keep event names (import check and the entry form).
       - "Make it a budget": on the import page ("Not a budget yet": each name with its rows and years, "Make ... a
         budget" opens the budget form with the name and dates filled in, or "Keep ... as an event name"), and on the
         Budgets page for an event name already in the books; saving links its payments (FinanceMath.madeBudget).
       - Annual report, money spent by budget: a budget whose payments carry labels is split by them ("Road race 2025:
         T-shirt fundraising"); a budget without labels reads as before.
       - Real use: an approved entry is no longer removed; an approver cancels it with a reason ("Cancel this entry").
         It stays on record as Cancelled with the reason, never counts and is never changed again; the history says
         who. Removing an approved entry stays possible only before "Real use starts now", and for undoing an import
         (rules: cancelling(), trying()). Chosen instead of a reversing entry: simpler, and the books stay clean.
     BUILT 2026-11-10 (build 138, owner: "enter records within a few seconds"): reading receipts.
       - Google's text recognition from Google Play services (play-services-mlkit-text-recognition; the model is
         fetched by Play services at install, manifest com.google.mlkit.vision.DEPENDENCIES=ocr; a few hundred KB
         instead of 4 MB built in). Read on the phone; English letters and digits (Thaana is not read).
       - data/ReceiptReading.kt understands the text: labels as banks write them (BML, MIB, Fahipay), a label's
         value on the same line, beside it (by place on the picture) or below; dates in every usual way; amounts
         (account numbers never), currency, references (also FT... anywhere), who it was to or from, remarks.
       - Entry form: a new receipt photo offers "Fill the form from the receipt"; a receipt shared into the app is
         read at once. "What the receipt says": each value a tick box (ticks remembered per phone), a choice when
         the receipt shows two; "Fill the form" fills only what is ticked; the person: the one contact of that
         name, a new contact when nobody has it, left to choose when several or a member; the amount only while
         the entry has one part. Nothing saved until the entry is saved. The whole text is listed line by line.
       - The receipt page: "Read the text on the receipt", for those who cannot see the photo.
     FIXED 2026-11-10 (build 139, owner tested a BML receipt in build 138):
       - Stuck on "What the receipt says": Fill and Back did nothing. Cause: the receipt part leaves the screen while
         the preview shows, so it forgot it had already read the shared receipt, read it again on coming back and
         reopened the preview. The form now keeps that it was read (once per form).
       - Note "4", remarks missing: the BML receipt has a labels' column and a values' column; "Remarks" was not
         paired with its four lines, and the next line read (the sail logo, read as "4") was taken. Now a value line
         belongs to the nearest label on its left, and lines running on are joined (a footer further down is not).
       - "Bank of Maldives" inside the remarks in the text listed: it was the engine's reading order; now it is
         listed as the receipt shows it, each label with its value ("Remarks: ..."), other lines row by row.
     FIXED 2026-11-10 (build 140, owner's second BML receipt):
       - A remark of seven lines lost its first line: centred on its label, that line was nearer "Amount". Value
         lines are now grouped into blocks running on, and the block (not each line) goes to its label.
       - The reference read in two pieces on one row ("BLAZ3888849" "17976") kept only the first: the pieces of a
         reference are now joined (a reference has no spaces).
     FIXED 2026-11-10 (build 141, owner's BML receipt from the account history):
       - "MVR -3,100.00" read as 100.00: a number with a minus was skipped and its end taken. Numbers are now taken
         whole only (never after a comma or inside a date), and a minus (money out) is ignored for the amount.
       - The value labelled "Reference" is offered before a "Transaction ID"; a piece of a longer reference is not
         offered twice; "Post date" is a date label.
     FIXED 2026-11-11 (build 142, owner importing the main account file): a joined payment asked "Who is it?" for its
       second part too, with no name, date or amount ("Row 29: is"). The person is asked once, on the first row (the
       parts are the same person); a question about a part ("Which line?") names that part's own date, amount and
       remark (Check.parts, Check.row).
     FIXED 2026-11-11 (build 143): with all "Who is it?" answered, the page still said "Not answered yet ... Aminath
       Ali": her payments' second parts are not asked (build 142) but were counted as unanswered. A later part now
       takes the answer given on its payment's first row.
     FIXED 2026-11-11 (build 144): "Which line?" on the first row of a joined payment showed the whole payment
       (2,500) instead of that row's part (1,500); it now shows the row's own part. The import itself was right.
     CHANGED 2026-11-11 (build 145, owner: "those two should be near each other"): in "Which line?", the parts of
       one payment are asked next to each other (the second part follows its first, wherever it is in the file),
       each saying "Part 2 of 2 of one payment, with row 24."
     FIXED 2026-11-11 (build 146; my mistake in build 144): "Who is it?" showed a part (500) of a joined payment
       instead of the whole payment (1,000), because both questions used the same row. Now "Who is it?" shows the
       whole payment (Check.payment) and "Which line?" each part (Check.part). Nothing was saved wrongly.
     Not wanted (owner, 2026-11-11: "could be not stable"): choosing a budget line from words in the remark.
     BUILT 2026-11-11 (build 147, owner: "before opening the section, we can see the summary, the total amounts"):
       profiles in sections.
       - A member's page: "Money paid to them or from them" says the totals first ("Paid to them: 1,500.00 MVR.
         Received from them: 200.00 MVR."), then "Show each entry" opens the entries; "Hide the entries" closes them.
         Activities likewise: the count, then "Show each activity". Both start closed.
       - A contact's page (Finance, Contacts, a name): the same money section first, then "Their details" to correct.
       - Totals: money out to them is "paid", money in and refunds from them "received"; each currency apart
         (FinanceMath.personTotals). A side with nothing is not said (no "0.00").
     BUILT 2026-11-16 (owner: one export, and when it holds everything it imports again; no separate "export to
       import" to confuse people): "Export activities" now asks, as the members export does: which year, kind and
       involvement, which columns, and how (Excel, CSV, or copy as text). Always in the import's columns (fixed English
       names, so the app's language does not matter); it says live whether the file can be imported again (Date and
       Kind of activity kept). For those who may record or report activities. The one-tap export is gone.
       Finance entries the same way (FinanceExportPage): the two exports (a readable Excel and "to import again")
       are one, with choices: account (an import goes into one), columns, Excel, CSV or copy; in the import's columns,
       approved entries only (those not approved are counted and said); importable while it keeps Date and an amount
       column. The audit pack, with receipts and papers, stays on the list for auditors.
     BUILT 2026-11-16 (owner: questions in every language, flexible for languages added later and for other
       interfaces; the audit pack a whole backup that imports back, splits and lines unbroken):
       - Questions in each language: every question the organisation sets up (members, activities, money in and out,
         notice replies; one editor, FieldEditScreen) has "In other languages": its name, and its choices one line per
         choice in the same order, for each language in Languages.supported (a language added there appears by
         itself). People read the question and choices in the app's language (ui/QuestionWords.kt: shown,
         shownChoice); a language with no words shows the organisation's own. Answers stay stored once, in the
         choice's own words, so a translation never changes an answer and filters, reports and exports keep working.
         Stored on the field as "words" (language -> words) and "choiceWords" (a list of {choice, words}: choices may
         hold dots, so not map keys); old forms read as before. A wrong number of lines is refused with how many there
         should be (a missed line would shift every choice after it). Set-up lists and exports keep the organisation's
         own words (imports read them back).
       - Imports read every language: a question's column by its words in any language, a choice by its words in any
         language (stored as the choice itself); the built-in member columns (Full name, Active member, Joined on, Left
         on), yes and no, the activity columns, ready-made kinds and involvement, and ready-made money kinds, in every
         language the app offers whatever language is chosen now (inEveryLanguage). The fixed parts of the app are
         translated in the app's own texts (tools/translations).
       - Audit pack (AuditPack): Entries.xlsx for auditors, plus "Import - <account>.xlsx" for each account (its
         approved entries in the import's columns, FinanceImport.asFile; from the opening balance when the list is
         from the start), Receipts/<date> <Entry>.jpg and Papers/<date> <Entry> <kind>[ n].jpg|pdf. Offered whenever the
         list has entries. The finance import takes the zip: the chosen account's file is read (changing the account
         reads that one; an account the pack lacks is said, with the accounts it has); after the check it says how many
         receipts and bills go back; once the payments are saved, each receipt and paper goes back on its payment by
         its Entry (one payment at a time, so one too-large file never stops the rest; any not put back are counted
         and said). A transfer in both accounts' files is left out the second time as already there. Undoing the
         import removes its receipts too. Entries not approved stay in Entries.xlsx only (an import saves approved).
       - Translation files: tools/translations/export_translations.py makes one CSV per part of the app (English,
         Dhivehi now, where it appears, what it does, a "Corrected Dhivehi" column); apply_translations.py puts the
         filled corrections back into values-dv, refusing a changed placeholder.
     BUILT 2026-11-16 (build 174, owner: "similar to member filtering ... choose the conditions"): the activities list
       has "Filter: <what it shows>" (a drop-down button, like the members and entries filters) opening its own page:
       year (this year at first, as before), month (within the year, or in every year), kind, how we were involved,
       partner and series (each offered once, by name). The number shown is said live on the page and on the list
       ("Showing 12 of 64 activities"); "Show 12 activities" goes back, focus on the filter button. The search works
       inside the filter. The annual report's sorting now says items, not activities: "0 of 38 items sorted, under 7
       categories (64 activities: a series is one item)." (data/Activities.kt ActivityFilter; ui/activities/
       ActivityFilterPage.kt; tests ActivityFilterTest, ActivitiesTest.)
     BUILT 2026-11-16 (same build, owner: "give me completed every pending feature"):
       - People reached (Activity.reached, ReachInput): a total, "This is an estimate", and the organisation's own
         groups (Set up activities, "Groups to count": Women, Men, Children...; none: only the total). Groups never add
         up to more than the total; a total left empty is the groups added up. Shown on the activity, said in the
         report's people sentence ("About 220 people were reached."), exported and imported ("People reached": 220,
         "about 220" or "200+"; "Reached by group": "Women 120; Men 90"; tested round trip). A group taken out of the
         set-up stays on activities that have it.
       - Count at the door: one big button adds one with a short vibration, the number said each time (live region),
         Take one off, Use this number. For a volunteer who cannot see the screen as well as anyone.
       - Ticking members: found by member number as well as name; the next of a series offers "Tick the N people from
         the last one (date)", then untick whoever did not come (a whole group is not ticked: not all of it comes).
         Already: chosen first, office holders, those who often take part.
       - Notice responses (the screens over the data of build 158): a notice may ask people to respond: details filled
         in from each responder's own record (as it is when they respond), questions of the notice's own (the app's
         question editor), a last day and a most. Each person sends and changes only their own; the notice says until
         when and how many places are left; whoever posts sees everyone's and exports them to Excel. Changing a notice
         keeps what it asked (before, saving a change would have dropped it).
       - Notifications sent through Android's background work (WorkManager, NotifyWorker): kept after the app closes,
         sent once online, tried again for about half an hour (30 s doubling); a refusal (signed out, no access) is not
         retried. Nothing is lost if it still fails: the item is in Waiting for you.
       - Members import: rows of members already in the register (same name, where names are checked) are left out and
         said by row, each with "is a different person: import it too". Members export: copying says Copy.
       - Budgets: one with no payment or request linked can be removed while the organisation is still trying the app
         (database rules: finance.budget and trying; tested); in real use a budget is closed instead.
       - Finance export says which entries the list's filter gives. Activities set-up's import section is headed
         "Import activities" (it said "Import members").
       - Partner names differing only in capitals, spaces, punctuation, "&" or "the" (PartnerNames.key; Thaana's vowel
         marks kept) are offered from the activities list: one name chosen for all (every activity changed, one history
         line) or kept apart (remembered in settings/activityNames partnersApart).
       PLANNED next build (owner, 2026-11-16): the same-name warning (adding a member, and the import) shows the
       member already in the register with their other details (member number, island, joined), so it can be decided
       on the spot whether it is the same person.
       NOT in this build, said to the owner: a phone notification for new notices (the bot's server needs the event);
       translating the organisation's own activity kinds and money categories (next).
       Tests: PeopleReachedTest, PartnerNamesTest, NoticeRespondingTest, PushTest, ActivityExportTest, ImportTest, rules.
       - Tests: QuestionWordsTest, AuditPackTest (a pack written, read back and imported: a payment in two parts on
         two budget lines, a gift in the other account, a transfer once).
     BUILT 2026-11-16 (owner: professional reports join related activities, keep the details, and must read well
       aloud and with a screen reader; for every organisation, each a choice):
       - "Join some of these into one point" under a category: tick the items, name the point ("NAPDI"); the report
         says it as one sentence with each activity's title and date. Only the report changes (choices.points); the
         activities stay as recorded. A point can be changed or taken apart.
       - Offered joins: items under a category sharing a short name in capitals in their titles or series ("NAPDI"),
         two or more, not most of them. Only offered.
       - "Say how many members and guests took part": each sentence ends with "7 members and 1 guest took part",
         each person counted once. Off by default, so sentences already edited are not marked changed.
       - "Full list of activities at the end": not added, by month or by category. A numbered list, not a table, so
         it reads well aloud; the activities left out of the report are left out of it too.
       PLANNED next: tidying partner names written differently (the app shows them together; the person chooses).
     FIXED 2026-11-16: the activity import cut partners at every comma, so "Ministry of Health, Family, and Welfare."
       became three partners. Partners are now separated by ";" only (as the import's help always said); members and
       guests still by ";" or ",". Activities imported before keep the cut partners until imported again.
     BUILT 2026-11-15 (owner: someone paid may join later, and a member may leave and still be paid): one person stays
       one contact, linked to their record (ContactMembers). The contacts list says "member" or "former member", and
       "N contacts have the same name as a member: check them" shows only those; a contact's page asks "Same name as
       the member X (joined ...). Is this the same person?" (Yes links, with the register's name, offered on their
       payments too; No is remembered, contact.notMembers), or "This is a member" chooses one; a link made by mistake
       is removed there. Never linked by itself: namesakes. Payments are never rewritten when someone joins or leaves:
       on the member's page and the contact's, one before their joining date says "before they became a member", one
       after their leaving date "after they left".
     BUILT 2026-11-15 (owner: 61 activities recorded, the same file with a few more checked again showed every row
       as new): importing activities leaves out rows of activities already recorded (same day, kind and short title,
       case and spaces aside; without a title, the same place too; each recorded activity stands for one row), says
       which rows ("rows 2 to 62"), names each new row, and does not check until the recorded activities have loaded.
       After importing, the check is put away so the same rows cannot be imported twice. Empty rows are skipped.
     BUILT 2026-11-15 (owner: "Sibghathulla Ahmed" in both imported accounts, "Sibqathulla Ahmed" in the register):
       correcting a contact's name offers "Also use this name on their N payments" (on by default; not rejected or
       cancelled ones). Only the name changes, so amounts and approvals stay and nothing waits again; the database
       allows an entry's name to change alone only to its contact's name (correctingName). One history line.
     AGREED DESIGN, to build after the waiting work passes (owner, 2026-11-27): ONE PEOPLE REGISTER.
       Why: today a person is in up to four unconnected places (members; finance contacts, linked to a member or a
       bare name; activity guests and outside class students, typed names only), and there is nowhere for
       volunteers or for people the organisation meets and serves who are not members.
       - One record per person for everyone the organisation deals with; roles on it, each organisation choosing
         and naming its own (for example Member, Volunteer, Someone we serve, Contact, Guest). Partner bodies
         (councils, companies) are organisations, not people.
       - Nothing about any disability or cause is built in (owner: a universal system for any NGO and any
         service). Each organisation builds its own questions per role, with the member form builder (text,
         choices, conditional questions, documents). A question can be marked sensitive: it then needs the
         person's agreement, kept with its date, and only those given a separate permission see it; who that is
         is the organisation's choice.
       - Everything points to the person: activity guests and helpers, payment contacts, class students,
         volunteer hours. A person's page shows their whole history (membership, activities, help given,
         payments, classes).
       - Adding is quick and duplicates are hard: names typed anywhere offer existing people first; a likely
         duplicate asks "Same person?"; two records can be merged.
       - Statistics from any question the organisation built, as counts only, never names.
       - Moving in: existing finance contacts, activity guests and outside students become people, the app asking
         to confirm likely duplicates.
       - Telling people apart (owner, 2026-11-27): a person is known by a permanent id, never by the name. Each
         organisation chooses the details that tell people apart (for example phone, place, year of birth, an id
         number); they are said wherever a person is chosen: "Aminath Ali, Hithadhoo, member 147, volunteer". The
         People list filters by role; Members stays as the membership view (numbers, categories, positions) of the
         same people. Choosing a person anywhere uses one shared picker; a typed name never silently makes a person.
       - Every module stores the person's id, so any later app (Telegram bot or mini app, Windows, iOS, web) works
         on the same people through the same rules.
     TECHNICAL DESIGN of the people register (2026-12-01, building it):
       - BUILT 2026-12-01 (part 1, step 1), storage decided while building: members stay in organizations/{org}/people
         exactly as before (Members, annual report, finance and every list of members are untouched). Each other role's
         people are kept under the role: roleMembers/{role}/people/{person} {name, status current/former, member,
         since, until, values}. Why: the database rules can then give each role to its own readers by the path (a
         volunteer coordinator reads volunteers and nothing else; someone who sees members does not see the people
         a role serves), which one shared collection could not do safely. A member given a role keeps their member
         id there (member: true) and their name follows Members (Members copies a changed name; deleting the member
         record leaves them in the role with member false). Someone who stops is kept as former with the date.
       - Roles: settings/roles {roles: [{id, name, on}]}; "member" is built in (its name changeable, never removed); each
         organisation adds its own. Questions: the people's common questions (name and the questions every person has,
         settings/memberForm as today, so members lose nothing) plus each role's own (settings/roleForm_{roleId}, the same
         form builder). A question can be marked sensitive: kept in people/{id}/sensitive/answers, read only with the new
         permission "See sensitive details" ("people.sensitive"), with the person's agreement and its date.
       - Who sees whom: today's members permissions stay for members; each other role gets "See" and "Add and change"
         permissions of its own (people.role.{roleId}.view / .edit), given with the members' permissions in People with
         access, positions and groups, so a volunteer coordinator need not see members. BUILT: Home shows "People" to
         whoever was given a role in use and to those who set up members (who name the roles, turn them off, and give
         each role its own questions; the members' "asked of everyone" questions come with step 3).
       - The shared picker reads a small directory, peopleIndex/{id}: name, the identifying details the organisation
         chose, roles. Kept by the app with every save; readable by anyone who records something about people (finance,
         activities, classes, requests), so picking a person never needs the right to see their record.
       - Same person: the picker offers matches as names are typed; adding someone like an existing person asks "Same
         person?" (name, phone and identifying details compared); merging two records keeps one id, moves what points
         to the other, and records it in the history.
       - Order of building: (1) roles and their questions, the People list by role, Members as the member role's view,
         rules and tests; (2) sensitive questions with agreement; (3) peopleIndex and the shared picker, "Same person?";
         (4) activity guests and helpers as people, volunteer hours; then part 2 (finance contacts and outside students
         moved in, the person's page with everything, merging) and part 3 (statistics).
     AGREED DIRECTION (owner, 2026-11-27, example: white canes given to anyone who asks by phone): REQUESTS, built on
       the people register. Each organisation makes its own request types (a white cane, legal help, saplings, a
       waste pick-up...), each with its own questions, who handles it, and its steps (for example received,
       approved, given or done, declined). Whoever answers the phone records it: choose or add the person (they
       join the register with the organisation's role for people it serves), answer the type's questions, save.
       Managers see waiting, in progress, done and overdue, assign and note; the handler is told. Members can ask
       in the app too (replaces the "Ask the organisation" idea); later a public form or the Telegram bot. A type
       can give out stock: with the planned module for things the organisation owns and gives (owner's earlier
       idea), giving one lowers the stock. Counts: requests by type, place and month, never names.
       - Account deletion (owner, 2026-12-01): no "Delete my account" button (removed after build 181: it deleted only the
         sign-in while access by email stayed). Instead a request in the app, to the organisation, as one of the built-in
         request types of Requests; nothing outside the app. If Google Play's form later asks for a deletion link, deal
         with it then.
       Order: part 1 register, roles, own questions, sensitive questions with agreement, volunteers, activity
       guests and helpers linked; part 2 finance contacts and outside students moved in, person page, merging;
       part 3 statistics.
     TO FIX (owner, 2026-11-26, saw "2027" in Budgets and thought it a budget): the "Plan 2027: N activities held
       every year" button reads like a 2027 budget. Say what it is ("Ideas for 2027's plan: N events held every
       year", with one line of help). Checked 2026-12-01: it is already shown only to those who manage budgets (the
       owner saw it as owner); wording changed in the build after the reset.
     IDEAS TO DECIDE (owner, 2026-11-26: good, as settings each organisation turns on or off; he will comment on
       each later; build nothing before):
       - What members see of the finance (organisation setting): nothing (default); published reports only (the
         board approves an event report or the yearly accounts, then "Publish to members", read or heard in the
         app); or a live summary (raised and spent by programme, each approved budget planned against spent, totals
         only, donors named only with their consent). Payments stay with the board and finance team.
       - For ordinary members: My membership (number, joined, category, digital card, fees paid with receipts);
         events (sign up, who is going, reminders, check-in from one's phone); ask the organisation (help, a
         reference letter, a document; routed to the right person, followed by the member); volunteer (offer help,
         choose a role, hours recorded); have your say (surveys, suggestions answered and shown back); the general
         meeting in the app (agenda, report read aloud, voting for those who cannot attend); a library
         (constitution, past reports, recordings); a Today page said in one spoken summary.
     BUILT 2026-12-01: the event report now says the amount passed with spent and left (or over), a "Not on a line"
       row with its total under the lines (so the lines and it add up to what was spent), and "Payments, line by line"
       (date, who, amount, remark; money given back below zero; approved only, oldest first).
     PLANNED (owner, 2026-11-25, asked whether an event report shows everything): the event report today has dates,
       money raised by giver, spent by kind, surplus or shortfall, and each line planned / spent / left or over (unused
       lines show 0 spent). Missing: the amount passed and what is left of it; a "Not on a line" row with its total;
       and, for checking, the payments under each line and under "Not on a line" (date, who, amount, remark).
     PLANNED (owner, 2026-11-25): a place for money spent, the professional way (a "location" tag apart from budgets
       and labels, as accounting systems keep it): an awareness trip to three cities shows what was spent in each, and
       the entries list and reports filter by place. Labels must not be used for places (owner: only official,
       professional ways in the books). Also: the entries list filters by label.
     PLANNED, next build (owner, 2026-11-15, agreed as an improvement): notifications sent sturdily. Now the phone
       that saved something tells the helper (Push.tell) in the app's own background; the helper on Render may sleep
       and take about 45 seconds to wake, and if the app is closed or the phone locked meanwhile, the message can be
       lost with no retry. Hand it to Android's background work (WorkManager), which keeps going after the app closes,
       waits for internet and tries again. (Found while checking an approver who got no notification; his phone had
       not allowed notifications, which he is checking.)
     CHANGED 2026-11-15 (owner: an approver using a screen reader took what came before Approve for the whole entry
       and found the note, reference and papers only later): an entry's page now says everything about it first (lines,
       budgets, bank, reference, note, receipt, papers, who recorded it), then "Your decision" (a heading) with Approve,
       Send back and Reject. The request page already had its details before its buttons.
     BUILT 2026-11-15 (owner: two people on the annual report must never feel their work was wasted; show who is
       writing, not each letter; sorting by two at once, same or different categories):
       - A section's words are saved only if nobody saved that section since this person started (a transaction
         comparing the words they started from). Otherwise nothing is overwritten: "Someone saved this section while
         you were writing", their saved words shown, this person's words kept, and two ways on: "Use their words
         instead of mine", or put them together and "I have put them together in mine", then save. If this person
         had not typed anything yet, the newer words simply appear.
       - Sorting ("Choose what goes in"): each save puts only what this person changed on top of what is saved now
         (SectionChoices.merge, in a transaction): different activities under one category, different categories,
         new, renamed, moved or removed categories, left-out items, all kept. The same activity moved by two: the
         later move stands, and both see it live. An activity put under a category another took away is unsorted.
       - Who is working where: annualReports/{year}/presence/{email} (name, section, writing or sorting, when),
         said on opening a section's words or sorting and every minute after, removed on leaving; not said for two
         minutes is taken as gone. The report's section list says "Ali is writing this", and the section and its
         sorting pages say it live at the top. Database rules: each says it only for themselves, only these fields.
     BUILT 2026-11-14 (owner: bills and quotations "professionally and officially"): a payment or request keeps
       several papers (data/FinanceDocuments.kt, ui/finance/Papers.kt): Bill or invoice, Transfer slip, Quotation,
       Other; a photo (shrunk, as receipts) or a PDF kept whole in pieces under 1 MB (at most 5 MB). Seen on the
       page (PDF pages drawn, each "Page 1 of 3"), its words read aloud, opened in another app, shared, removed.
       Whoever asked adds a quotation or bill to their own request while it waits; the request's papers show with
       the payments that pay it (not copied). The receipt photo an entry had stays as it was. Bill rule (Finance
       set-up, Bills and papers): money out above an amount needs a bill, from the day set; never blocking: said
       while recording, on the payment's page, and on Finance's first page ("N payments need a bill", a list). The
       audit pack carries the papers (Papers/date id kind). Papers go with an entry removed, an import undone, an
       account removed while trying, and test entries cleared.
     BUILT 2026-11-14 (owner: splitting a 696.00 payback; how a request should show its budget):
       - Split: the first split keeps the amount (typed or read from the receipt) as "Whole payment", shown above
         the lines; the line added last takes what is left until its amount is typed (data/SplitShares.kt); under
         the lines "all shared out" or what is still to share out; saving needs the lines to add up. A receipt read
         after splitting fills the whole payment. Back to one line, it is the whole payment again.
       - Asking for money: those who may see budgets see what each line has left and what the request leaves, or
         how much more it asks, never refused (anyone else is not given budget figures: the budgets are not loaded
         for them). Whoever gives the last approval may cover a short line from the budget's other lines; the moves
         are made with that approval, in the same step, with the request as the reason.
     FIXED 2026-11-14 (owner: the notice board and policies appeared at BVISM without being turned on). Cause: an
       organisation whose features the platform never chose (no list) had every feature, so each new feature
       appeared by itself. Now no list means only the first features (Members, Activities, Meetings, Finance,
       Reports: Feature.FROM_THE_START, the same list in the rules' featureOn); any feature added later is off
       until the platform gives it, and the organisation can ask for it (Menu, Features).
     BUILT 2026-11-13 (build 160): a payment in parts says each part's budget and line; on a budget, how much of
       it is on that line.
     BUILT 2026-11-12 (build 159, owner: policies "like a world map", one point changed at a time; notes; export
       to import again):
       - Policies (feature "Policies", permission "Manage policies"): a policy opens as its top parts; each part opens
         to what is inside it. Levels come from the text itself (data/PolicyText.kt: chapters, parts, sections,
         1. 1.1 (1) (a) (i) A. (ހ), bullets, Dhivehi "1 ވަނަ ބާބު"; numbering starting again deeper goes deeper).
         Changing a part replaces exactly its own lines (tests for the old "apple/ball" mistake); add a part after,
         remove one, or paste the whole text with how it was read. The draft is seen only by those who manage
         policies (database rules too, also a policy not published yet); it is saved only if nobody changed it since
         it was opened. Publish as the next version (in force from, passed by, review on); every version is kept.
         Members may be asked to confirm "I have read and understood"; managers see who confirmed which version.
         Share a part with its place, or the whole policy.
       - Notes (feature "Notes"): My notes (only the writer reads them, not even an owner) and each group's notes
         (everyone in the group reads; only the writer changes). A note can be for a meeting.
       - Export to import again (a backup), offered to whoever may import: budgets (Budgets page; the import gained an
         optional Programme column), a group's meetings (with the import), activities (with the import). Each file is
         read back by its own import (tests). Left out, as a file cannot hold them: moves between lines and later
         changes of a budget, lateness and apologies at meetings, an activity's report area.
       - Responses on notices: kept and counted by the database (a notice taking a few never takes more); the
         screens to ask for and send responses are next.
     FIXED 2026-11-12 (build 159, owner's screenshot: "Link 96 payments" on the whole list of entries): "Link these
       payments to a budget" is offered only once the entries are narrowed by Budget (not linked, or one budget's), as
       it was made for (2026-11-01); and payments already linked to another budget are no longer moved by the way:
       "Also move the N payments already linked to other budgets" asks first (off). Before, linking from the whole
       list would have moved every payment of every budget into the one chosen.
     BUILT 2026-11-12 (build 158, owner: notice board, "every paragraph ... separately focusable", phone numbers
       to call): the notice board (a feature, "Notice board", turned on per organisation; permission "Post notices").
       - Home: "Notices" lists new notices not read yet (up to 5), first after "Waiting for you"; Home's tools have
         "Notice board". The board: pinned first, then the newest; each says who posted it, when, and "New" until read.
       - A notice: who posted it and when (changed, last day); each line of its text on its own; after each line, what
         it has to tap: "Call 7553755", "Write to ...", "Open www..." (data/Notices.kt NoticeText: 7 to 15 digits, not a
         date or an amount). "Share or copy the notice". Opening it marks it read (reads/{email}, once).
       - Those who post: "Post a notice" (title, text one paragraph a line, keep at the top, last day on the board),
         change, take it down (asked first), "Read by N" with who and when, and past notices.
       - Every post, change and removal is in the history. A phone notification for new notices is to follow (the
         notification server needs the new event).
     BUILT 2026-11-12 (build 157, owner: "adding the position as a monitor for that group"): a group's "Who sees
       its work" also takes organisation positions ("Also seen by whoever holds"): whoever holds one sees the group's
       work while they hold it; when the holder changes, so does who sees it. Kept flat on the group (monitorPositions)
       for the database rules, which check the person's position. Anyone with access to the app (members or not, an
       auditor say) could already be chosen by name.
     CHANGED 2026-11-12 (build 156, owner: "the menu button to be visible on the top ... like Telegram and Gmail"):
       Home and Your organisations keep their heading and Menu in the fixed top part; the rest scrolls under them.
       Removed Home's early line "Members, meetings, finance and more will appear here, step by step" (they have).
     BUILT 2026-11-12 (build 155, owner: "export ... just like we import the same file ... like a backup ... to migrate"):
       Finance, Entries, "Export <account> to import again (a backup)" (FinanceImport.asFile): one account's approved
       entries shown, in the import's own columns (Date, Remark, Contact, Category, Cash in, Cash out, Budget, Budget
       line, Label, Reference, Other account, Made by, Approved by, Signed by, Entry, then the organisation's own
       questions), so importing it gives the same entries back: budgets and lines by name, labels, contacts by name, a
       payment in parts as one (the new "Entry" column: rows with the same Entry are one payment, whatever their
       reference), a transfer from this account's side, refunds, answers to the own questions. Showing every period:
       the account's opening balance is the first row. Imported into the same books, every row is left out as already
       there (tested both ways). Not in the file (kept by the app, not by an import): approval history, who recorded,
       receipts (the audit pack has them), entries not approved yet (said on the page), budgets themselves and moves
       between their lines (budgets are not cleared with entries; an export of budgets in their import's format is next).
       With several accounts, one is chosen in the filter, as an import goes into one account.
     BUILT 2026-11-11 (build 153, owner: "by entering the lines in the import file ... not a guess"): a "Budget line"
       column (also "Line", "Budget item") in the finance import. Written: the payment goes on that line of its budget
       (by the line's name, any capitals; payments only: money in is raised for the budget, not a line). Empty: as before, the line of the row's category, else "Which line?". A
       name the budget has not: the row is shown to be put right, with the budget's lines. Since 2026-11-03 the
       import has put a payment on the one line of its category by itself (the Agu Vazan budget's lines were of
       different kinds, so nothing was asked); it asks only when two lines share the kind (Hifz class and Arabic class
       are both prizes) or none has it.
     FIXED 2026-11-11 (build 152): in "Which line?", a part's note followed the row's remark with no full stop
       ("... 1 vana inaamu Part 2 of 2 of one payment"), so the remark's own numbers ("batch 2 - 1 vana": batch 2,
       first prize) read like part numbers. A full stop now ends the remark. Rows that are single payments (27 to
       29: the Arabic class batch 2 prizes) rightly have no part note; parts come only from the general rule (same
       date, account, contact and reference), nothing written for these rows.
     BUILT 2026-11-11 (build 151, owner's idea of 2026-11-10): next year's plan from what is held every year
       (data/PlanSuggestions.kt). A budget held in two or more past years, matched by its name without years
       ("Roadha quiz 1445" and "1446" are one), and not planned for next year, is offered in Finance, Budgets,
       "Plan 2027: 2 activities held every year", with the years held and what it spent last time (approved, less
       refunds) and planned. "Plan it" opens a new budget for next year filled in: the name and dates moved on by the
       years (also a Hijri year in the name), the same programme and kind, one total of last time's spending (what was
       planned when nothing was spent) in the quarter it was held, and a note of what it is based on; adjusted, then
       saved as usual. The annual report's plans section warns what is held every year but not planned yet.
     BUILT 2026-11-11 (build 150, owner: "users own preferred settings and customizations"): own settings, on this phone.
       - Settings, Choose notifications: "These always come" (a meeting of one's group announced, a meeting starting
         now: no switch); each part on or off (money waiting for approval, answers to one's entries and requests,
         meetings to record, member details, features asked); quiet hours (from and until, every half hour): ordinary
         notifications come without sound, a meeting starting now or announced for today still sounds. Decided on the
         phone when a notification arrives (data/NotifyRules.kt); nothing about these choices leaves the phone. The
         phone's own settings for Important and Updates stay one button away.
       - Settings, Arrange Home: each tool to show or hide, and "Move ... up" (the focus stays on the tool moved). A
         hidden tool is only off Home; what the person may do is unchanged. New tools appear after the arranged ones.
       - Settings, Accessibility, "Open long sections at once": a member's money, activities and attendance (and a
         contact's money) start open instead of closed.
     BUILT 2026-11-11 (build 149, owner: "each person ... committee leaders ... who manages the organisation"):
       attendance (data/Attendance.kt, ui/meetings/AttendanceScreens.kt).
       - A group's meetings, "Attendance" (once it has an official meeting held): its leaders (those who record, plan
         or chair its meetings), those overseeing it from outside, and those managing the organisation see "What
         stands out" (present most; best and least attended meeting; who has not been at the last 3 meetings), then
         each person ("Present at 9 of 12 meetings (75%). Apologies for 2, absent without notice from 1."), opening to
         each meeting, and each meeting's turnout ("7 of 9 present (78%)") when opened. Anyone else in the group sees
         only their own. A year to choose (this year first), or every year.
       - Menu, "My attendance": the same for oneself in every group one is in.
       - A member's page, "Attendance at meetings": for the groups whose whole attendance the viewer sees; closed,
         each group's line first, "Show each meeting" to open.
       - Fair: a meeting counts for someone only while they were in the group (joined it, left it, held its position,
         or the register's joining and leaving days in a group of all members), or when it marks them present or
         sending apologies (meetings brought in from a file). Only official held meetings count. Facts only: no scores.
       - Nothing new in the database: worked out from meetings each person may already read.
     CHANGED 2026-11-11 (build 148, owner: "something which is not approved ... why should it go to the members?"):
       a member's and a contact's page list approved entries only, for everyone, as Finance's totals do; a waiting
       entry stays in Finance until approved (build 147 listed it, marked waiting, for those who approve).
     File fix 2026-11-11 (my mistake, owner caught it): splitting the prize payments I had rewritten their remarks and
       put the second parts next to the first, which moved every later row number. Rebuilt from the helper's file:
       remarks exactly as in the old book, row numbers unchanged, the second parts at the end (rows 195-199); checked
       cell by cell (only 14 Budget cells, 5 amounts and 10 References differ, all agreed).
     BUILT 2026-11-10 (build 137, owner: "the smartest and the secure professional way"): clearer sign-in.
       - Sign-in screen: Google, then email and password; "Create account" and "Forgot your password?" became one
         "First time with this email, or forgot your password? Get a link to choose one". The app makes the
         account if there is none (a random password nobody knows, on a separate connection so the phone stays
         signed out) and Firebase emails its link; using it proves the email.
       - Menu, Account: "You sign in with Google / Google, or your email and password / your email and password",
         and "Set a password" (Google only) or "Change your password": the same link, to the person's own email.
       - "Register a new organisation" on the sign-in screen: the future owner signs in with Google (let in for
         this only), fills in the organisation's name, registration number, their name, phone and notes, and sees
         "waiting", then the answer, live. The platform page lists waiting requests first: "Approve and
         register" registers the organisation with the requester as first owner in the same step (rules check
         the owner is the request's email); "Decline" needs a reason, which the requester reads, and they may
         send it again. Platform history: organisation.request.declined. Rules: orgRequests/{uid}.
       - One payment in several rows (owner: one transfer for a Hifz and an Arabic class prize; one bill for a hall
         and a dinner): rows of the same day, account, person and reference (never an empty one), money in or out,
         are saved as one entry in parts, each part with its own amount, kind, budget and line; the remarks are put
         together. The page says which rows were joined. A part whose other part still needs fixing waits with it
         (never saved in pieces); imported again, the joined payment is a duplicate. In the app, one entry is split
         by hand with "Split: add another line" (already there).
       - Setup for the owner (Firebase console): the "Password reset" email's words, so it reads as choosing a
         password; the password rule (at least 8 characters). Tried 2026-11-10: Firebase refused saving any
         template ("Email template updates are currently unavailable for this project. For assistance, contact
         Firebase support"), so the default "Reset your password" email is sent for now (it works; the app's own
         message says what the link is for). Options: ask Firebase support; or send our own emails from the
         helper server (Firebase makes the link, an email service sends our wording): to decide.
     FIXED 2026-11-10 (build 136, owner: main account file checked as "Money in 461,630.39, Money out 347,340.71"):
       the line before Import counted every transfer as money in, so 2,000 and 360 moved to the donation account
       showed as money in. A transfer now counts by its direction (FinanceImport.totals). The saved entries were
       always right; only that line was wrong.
     CHANGED 2026-11-10 (build 135, owner: "no need of different sections"): one Finance "Import" page with "What to
       import": Entries (the default) or Budgets. Both follow the same "Allow importing" switch; Budgets is offered to
       those who manage budgets, Entries to those who record money once there is an account (someone with only one of
       these sees no choice). The separate "Import budgets from a file" on the Budgets page is removed.
     BUILT 2026-11-10 (build 134, owner agreed: "I don't have to create the budgets myself"): Budgets, "Import budgets
       from a file" (BudgetsImport): one row per budget (Budget, For Event/Year, From, To, Amount passed, Passed by,
       Description, Jan-Mar..Oct-Dec), a line on its own row (the budget's name again or empty under it; Line, Kind, Line
       amount, or How many, Of what, Each, How many times, Times of what). Checked first: rows that cannot be read are
       listed with why, budgets already made (same name and year) are left as they are, each budget read in one sentence.
       One history line. Making a budget by hand is unchanged. BVISM's 29 budgets for 2024-2026 prepared as such a file.
     FIXED 2026-11-10 (build 133, owner: two lines added, "Lines: 3"): a budget split into lines started with a
       ready-made empty line, so "Add a line" twice made three, and the empty one stopped saving. A new budget now
       starts with no line, and a line left wholly empty is no line (not saved, never blocks saving).
     FIXED 2026-11-10 (build 132, owner: after making one budget from the import page, 57 rows asked to be fixed and
       no second budget could be made): with "Every payment belongs to a budget", a payment naming a budget not made
       yet was a problem row (once its year had one budget), so "Not a budget yet" sat far below them and the fix form
       only offered budgets already made. Now such a payment waits for its budget (Check.waitingForBudget): not a row
       to fix, said in "Not a budget yet", which comes before the rows to fix; it comes in once made or said to be one.
       Kept as an event name, it is asked which budget, as before; a year without budgets keeps its labels.
     FIXED 2026-11-09 (build 131): fixing an imported row showed an Excel date as its day count (45704); the fix form now
       shows it as the date (16/02/2025), which reads back as the same day (RowFixPage dateColumns; finance, members,
       activities).
     BUILT 2026-11-08 (build 130, owner: build what was agreed, carefully):
       - Clear test entries part by part: ticking a module ticks its parts, listed under it, any can be kept (TestPiece).
         Finance: entries and receipts, requests, budgets, contacts, and the accounts' starts (opening balance and date
         set back to empty; the accounts stay). Members: records, suggested changes, letters. Meetings: meetings with
         votes, notices. The history line names parts ("Finance: budgets 4") or a module cleared whole.
       - Set up finance, an account: "Removing this account" says what is possible: no entries, removed; before real
         use, removed with its entries (and receipts; rules: finance.setup while trying); in real use it is closed
         instead, and closing needs its money moved out first (balance 0).
       - Import, "Not a budget yet": "Or is ... a budget already made, written differently?" picks an existing budget
         for a typing slip (FinanceImport.check budgetIs).
       - Meetings: "Import past meetings" (those who record the group's meetings and manage the organisation; rules:
         importsMeetings). Columns Date, Start time, End time, Number, Chaired by, Present, Agenda, Decisions, Notes;
         unknown columns matched after Check, form timestamps left out. Numbered cells split into items (only the next
         number in order splits), "proposed by / seconded by" and "hushaelhumaki (X) husha alhaa (Y)" fill who proposed
         and seconded; those present matched to the group's people, others kept by name. Each meeting can be read as
         it will be kept before importing. Imported meetings: held, approved, numbered by date unless the file gives a
         number, "Recorded before the app" with the row as it was written, shared with everyone as the group chooses
         (so budgets can link to their decisions), no notices or alerts. "Imports done (undo one)" removes an import.
     NOTED 2026-11-08 (owner, after testing 129; build when he agrees):
       - The owner's clearing (build 128) did remove the finance entries (History has its line); it looked as if
         nothing was cleared because Finance home still showed the accounts with their balances: the accounts and
         their starts (opening balance and date, the money the bank holds) are set-up, and set-up stays by design.
         An account with nothing in it and 2,000 held shows -2,000 available.
       - BUILT in build 130: Clear test entries, choose within a module: tapping a module opens its parts, all ticked by default, any
         can be unticked. Finance: entries and receipts, requests, budgets, contacts, and (new) the accounts' starts
         (opening balance and date back to empty) or the accounts themselves. To agree with the owner: accounts
         removed (Set up finance is done again) or only their starts reset. Owner (2026-11-08): keep the accounts and
         reset their starts.
       - BUILT in build 130: Set up finance, removing an account (owner, 2026-11-08: accounts must be removable, as a bank closes one).
         Agreed (owner, 2026-11-08): an account with no entries can always be removed; before "Real use starts
         now" an account can be removed with its entries; in real use an account with entries is closed instead (its
         money moved out first, balance 0), and its history stays in past reports, as a bank keeps a closed account's
         statements. "Closed" already exists (hidden from new entries).
       - BUILT in build 130: Import, a wrong name in the Budget column (owner, 2026-11-08): besides "Make it a budget" and "Keep as an event
         name", a third choice "It is budget ..." picks an existing budget, so a typing slip is corrected on the import
         page. (A budget's name can already be changed in its form, About; payments follow it, they are linked by id.)
       - BUILT in build 130: Importing past meetings (owner, 2026-11-08; agreed the same day): BVISM's old minutes are a Google
         Sheet, one row per meeting (date, start, end, present, agenda and decisions each in one cell as "1: ... 2:
         ..."). Proposal: "Import meetings" in a group, the same steps as the other imports (column names to copy, file
         or pasted rows, Check, Import, undo). The check splits numbered agenda and decisions into separate items,
         takes "proposed by (X) seconded by (Y)" out of a decision, matches names to members (unknown names kept as
         written, for past committee members), and shows each meeting as it will read so it is confirmed or fixed
         first. Imported meetings are held and approved, marked "recorded before the app", keep the original cell
         text as recorded, send no notices or alerts, and read, report and link to budgets like any other meeting.
         Live meetings are not touched (a separate write of the same meeting record; rules and tests).
     Working rule (owner, 2026-11-02): when he asks a question and a bug or improvement is noticed, note it
       here instead of building; build the collected notes when he asks.
     Later (owner, 2026-11-02): each organisation's own connections, set up in the app by its admins (see
       Design decisions: keys write-only, used only by the server): its own email sender, Telegram bot, and
       paid services such as a text-to-speech or AI service it holds a key for (BVISM has one from a Dhivehi
       AI service). The platform never uses an organisation's key. The report read aloud into an audio
       file comes with this. Import entries understanding transfers between the organisation's own
       accounts by itself (owner agreed it is worth doing when possible).
     Built (see above), as proposed 2026-11-02: programmes, the grouping professional NGO books use above
       budgets (fund / programme -> project): a budget may belong to a programme ("Awareness"), and a
       label too; a programme's report adds its budgets and labelled entries: planned, raised, spent by
       kind ("Awareness: 3 camps, 120,000 spent, of which accommodation 25,000"). Feeds the annual
       report's "work by area". Labels keep telling apart fundraisings of the same kind (T-shirts 2025,
       a bake sale 2026).
       Shown whenever any part is not zero (only "4 waiting for approval" is enough); gone when all are zero.
       Live like every screen: an entry approved while the page is open moves from Waiting for approval to
       Decided at once, focus stays where it was. Add the new page to ReadingOrderTest (largest text).
     Noted for later (owner, 2026-11-01: keep to save the weekly limit; remind him): owner-only
       "Clear test entries" before handing over (see 2026-10-27 above). Still to do: Fix problem rows
       inside the finance import; a member's page showing money paid to or received from them; the
       day-after reminder of a meeting waiting to be recorded (daily trigger).
     Still to decide with the owner (not built):
     - "Ask for money" offered in permission lists only when a way of asking is on: the permission
       lists (access, positions, groups) would need the finance set-up read on those screens.
     - A budget change (moving money between lines) linked to its meeting decision too.
     Later (owner, 2026-11-01): things the organisation owns or was given (t-shirts, banner,
       microphone, camera, donated phones or laptops): how many, where, who holds how many, the
       giver's conditions (only for office work, may be given to members, not to be sold), and
       handing out or handing over. Also, if needed, bills still to be paid.
     Later: reading a shared BML receipt (amount, date, reference) on the phone; sharing a
     receipt from the BML app straight into the app.
     - Universal and switchable: every way of paying is a setting each NGO turns on (one or
       several), like the meeting settings: requests approved before spending (rules: who
       approves, optional amount limits), advances (given, spent with receipts, settled, rest
       returned), expense claims (someone paid themselves; one repayment, split by line), paying
       shops directly, cash.
     - Accounts: several, any bank, any currency (BVISM: BML, 2 MVR + 1 USD; one mainly for
       donations/fundraising, one operational; names are the NGO's own). Cash is an account;
       an ATM withdrawal is a transfer bank -> cash, not spending.
     - Entries: income and payments, each may be split across kinds and budget lines; payee;
       bank reference; receipt photo; linked to a request / advance / claim. Remembers like
       activities (payee, kind, budget). Kinds renameable (e.g. event supplies, equipment hire,
       venue hire, refreshments and meals, travel and transport, accommodation).
     - Payees identified by something unique (account number or phone), so namesakes differ.
     - Entries can need approval (BVISM: the president approves each entry the financial
       officer records; a wrong one is not approved). Balances shown as now and "after what is
       waiting for approval", to check against the bank app.
     - Finance home: every account with number and balance, totals across accounts, income and
       spending this year; an account opens to its balance, income, spending and entries.
     - Filter entries like the members filter: conditions with drop-downs (payee, budget, kind,
       account, dates...).
     - Budgets: annual and per event, split into lines (food per person, travel...); spent and
       left per line; moving money between lines recorded with approval; budget changed later
       by a decision.
     - Reports: event report at the click of a button, budget vs spent, by kind, by sponsor,
       annual statement; clean and understandable, as near as possible to the annual report
       made with Claude in January (owner to send it).
     - No statement download for NGO accounts at BML: entries filled mostly from the approved
       request; to test: sharing BML's transfer receipt into the app (attach it, maybe read
       amount, date and reference on the phone with ML Kit text recognition).
     - Smarter, easier and better looking than BVISM's old system.
     - Reference (owner sent 2026-10-27): BVISM's 2025 cash books from its old app (main account
       82 entries, second account 14) and the 2025 annual report made by hand with Claude.
       Reports in English only (owner); translate outside the app if needed. Lessons from them:
       refunds were entered as income (must reduce the spending instead); a transfer to the
       organisation's own second account was counted as an administrative expense (must be a
       transfer between accounts); some entries had no kind, and a few kinds and totals in the
       hand-made report did not match the entries (the app must work every report out from the
       entries). Say "surplus", not "profit", for an NGO's events.
     - Notifications (clarified 2026-10-27): on each person's phone, in the notification panel,
       from the app (Firebase Cloud Messaging); Render only runs the small sender. Not Telegram.
     - Receipt photos (owner, 2026-10-27: A): shrunk on the phone and kept in Firestore (each
       record holds up to 1 MB, so a photo is made about 100-200 KB), on the free plan. Not for
       videos or long PDFs. Can move to Firebase Storage (Blaze) later.
     Video calls in the app only later, after comparing services with the owner.
   - Make a report: kinds and "how we were involved" as drop-downs with several choices (Android's
     list with tick boxes) instead of long tick-box lists; first, explain the report screen step by
     step (done in chat) and let the owner try it.
   - Every drop-down says it is one: spoken as "Label: value, drop-down, double tap to change"
     (DropDownChoice, ChoiceButton, ClassicRow.Choice), so a screen reader user knows it opens a
     list, not only that it is a button.
   - Choice questions in Set up members / activities: offer "Show the choices as: a drop-down"
     (today short lists are round buttons, long ones a page).
   - Members filter, "Their answer" for text: Contains / Does not contain (drop-down).
   - Members list: the order of the parts each row shows, chosen in Set up members (as for
     activities), separate from the order of the questions on the form.
   - Sign-in: an account not registered with any organisation (and not a platform admin) is
     signed out at once and told so on the sign-in screen ("This account isn't registered with
     any organisation. Sign in with the email your organisation added."), so a public app does
     not leave strangers on an empty page.
   - Feature requests: shown to the platform admin by a notification when notifications exist;
     a platform history (what the platform did, across organisations).
   - Categories and positions (owner, 2026-10-26): positions come from the members and rank above
     categories: a member with a position is said by the position (President), not "General
     member"; back to the category when the position ends. Badge on lists: position if any, else
     the category (only when the organisation has more than one, or chooses to show it; one
     category can be renamed, for example "General member"). Each category gets default
     permissions like a position (for example General member: see the members list, not details),
     plus the person's own extras; which categories may hold positions, vote or attend which
     meetings is set per organisation (with Groups and Meetings). Committees are the
     organisation's own groups, each given what it can do; nothing named in the code.
   Done 2026-10-26 (build 89) from these notes: every drop-down is announced as one ("drop-down
     list, double tap to change": Role.DropdownList in Compose, android.widget.Spinner in
     ClassicRow.Choice); Make a report's kinds and involvement as drop-downs with tick boxes
     (MultiDropDownChoice), also the filter's choices and countries; choice questions offer "Show
     the choices as" (automatic, a drop-down, a page with search: FormField.showAs); the filter's
     text answers Contains / Does not contain (Condition.notContains); the members list's order of
     answers on each row (MemberForm.listOrder, Set up members -> Order on each row; history
     "@listorder"); a member with a position is said by it on the list (President), in place of
     the category (from settings/officeHolders, which access managers' phones keep up to date);
     an account no organisation added (and not a platform admin) is signed out with the reason on
     the sign-in screen (MyOrganisations.notRegistered); platform admins add and remove other
     platform admins in the app (never themselves; rules and tests), and every platform action is
     kept in the platform history (platformLog), shown from the Platform page.
     Moved to Groups (to build with them, same idea): each category's default permissions and
     which categories may hold positions, vote or attend which meetings.
     Translation review: a spreadsheet of every text (key, where it shows, English, Dhivehi, a
     column for corrections) is made from strings.xml for the owner; his corrections come back
     the same way. An in-app translation review for platform admins: offered, not agreed.
   Done 2026-10-26 (build 90), from the owner's test of 89: drop-downs keep Android's own
     drop-down role (TalkBack says it; Jieshuo does not, accepted by the owner) and show the usual
     arrow; no written "drop-down" word, which would look wrong to sighted people. Make a report
     rebuilt as a quick report for any period or purpose: From, To, kinds, involvement and partners
     to choose activities; "Group by" (kind and involvement, kind, involvement, the first partner,
     month, or none; each activity in exactly one part); the parts as a quick list, each opening
     its own page (include it, which of its activities, each written separately, wording);
     leaving out belongs to the activity, so it stays when the grouping changes; Preview, Copy,
     Save as a document. The annual report in the ministry's format stays a separate module.
   Done 2026-10-26 (build 91): Groups, the organisation's own committees and teams (data/Groups.kt,
     settings/groups; people with access are put in groups and a group's permissions reach them,
     like a position's: Roles.updates works out everyone's saved permissions; removing a group
     keeps what its people could do as their own; nobody changes their own groups (rules)).
     People with access -> Groups (see for access.view; change with org.manage and access.manage);
     a person's page has a Groups drop-down; Who can do what says "From the group"; Home says
     "Your position" and "Your groups". Drop-downs say "collapsed" (expand action) as the report's
     do; the members filter line is a drop-down too. An account no organisation added is told to
     ask its organisation's admin, or the platform admin to register a new organisation.
     Still to come for groups: positions inside a group (today's positions are the executive
     committee's), category-based groups (everyone in a member category, with its default
     permissions; who may vote or attend which meetings, with Meetings).
   Done 2026-10-26 (build 92), groups rebuilt on the owner's description before anyone used them:
     each group is its own record (organizations/{org}/groups/{group}), a ladder like rules made
     under higher rules: "set up by" another group (parent, ancestors), and never reaching more in
     the app than the group above (reach; the rules check it). Groups are made of people, not app
     accounts: members from the register, people with access, and outside people by name (a
     teacher, a student representative); app permissions reach only those with an email. A group
     may give nothing in the app (most committees), and its positions (Chair, Secretary...) may
     give something. Temporary groups have a planned end; groups are closed, never deleted, so
     their record stays (closing takes away what they gave in the app). Each group's work is its
     own: monitors (a president who is in no sub-committee) and "share with the group above" are
     kept now, for Meetings and documents to use. Who changes groups: org.manage any group; the
     new "Manage groups" (groups.manage) lets people in a group change the groups it set up, never
     their own or one above; changing app permissions still needs Manage access. Groups is its
     own tool on Home; People with access and Who can do what say what comes from a group; Home
     says "Your groups". Positions outside any group (organisation positions) stay as they are.
   Done 2026-10-26 (build 93):
     - Groups: a group may use the organisation's own positions (President...: chosen, not typed);
       their holders are in it by holding them (Group.includes; the rules check the account's
       position too). Optional: most groups choose their people one by one, by capacity, whatever
       their executive position; one person can be in many groups. Each organisation position
       belongs to one group at most. Terms: who joined when (since), "Start a new term" (keep the
       people or start with nobody), and everyone who served before, with dates (past), kept for
       the annual report's "changes to committees".
     - Refusing unregistered accounts before signing in (data/SignInList.kt): signIn/{fingerprint}
       says which organisations added an email (or that it is a platform admin); asked before
       Google, email sign-in and making an account; never listable. Access managers' phones add
       everyone once (People with access), and every new access adds itself; refusing is turned on
       by a platform admin (Platform -> Signing in) only when every active organisation's list is
       ready, so nobody already using the app is locked out. When the answer cannot be had
       (offline), the check after signing in still applies.
     - Meetings (feature "meetings", permission "Record meetings"): each group's meetings (date,
       title, place, agenda, who was there, others who came, decisions, minutes), from the group's
       page. A group's work is its own: its people, its monitors, and the group above when shared
       (rules: seesWork); not even owners unless made monitors. Everyone in a group now has Groups
       on Home, to reach their group and its meetings.
     Rule (2026-11-01, after a failed check): an edit by text replacement must find its target
       exactly once; Python's replace() changes every copy, so the step that makes budget moves on
       approval landed in both approvals (payments and requests) and the build failed. Every scripted
       edit now checks the count first, and every intended edit is confirmed present once.
     Rule (2026-10-26, after three failed builds from name clashes): the workspace cannot build
       Android (Google's servers are blocked), so before every push every new name is searched
       for in its package, and names a package already uses (List, Heading, groups...) are not
       reused. Allowing dl.google.com and maven.google.com would let builds and tests run before
       pushing (offered to the owner).
     Done 2026-10-26 (build 94), from the owner's tests and notes:
     - Bug: a member (not an access manager) saw "Nobody in it" for a committee's organisation
       positions and 0 people, because holders were worked out from People with access, which
       members may not read. Holders now come from settings/officeHolders (readable by everyone in
       the organisation, kept by access managers' phones), which also keeps who held a position
       before, with from and to ("Served before" on the group, and service records).
     - Members see a clean group page (purpose, meetings, who is in it and in which position,
       term, served before) without set-up controls; the set-up words show only to those who set
       groups up; "Share our work with the group above" only for a group with one above; Home says
       "You serve on: ..."; the tool is "Committees and teams".
     - Service record (member's page -> Service record and letters): joined (an entered "member
       since", or when the register first had them), positions held (now and before), committees
       and teams, activities taken part in, and earlier service entered by hand (dates as far as
       known: a day, a month or a year; with its source).
     - Reference letters ("Write reference letters" permission): about the whole service, one
       activity, one committee or a period; a first draft written from the record, edited, then
       issued with the next number ("2026/7", settings/letterCounter, rules: one more each time),
       kept as issued (letters/, never changed) and saved as a Word file with the organisation's
       heading, closing words and signing positions (How letters look, for org.manage).
     Done 2026-10-26 (build 95), Meetings completed: notices (a meeting not yet held: date, time,
       place, agenda; "Coming up" on the group's people's Home, up to five), kinds (ordinary,
       special, annual general meeting, other), a group of all members (General Assembly: everyone
       in the organisation is in it; attendance from the whole register), quorum per group (a share
       or a number; a held meeting says whether it was met), and follow-ups (what, who, by when,
       done), with the open ones listed at the top of the group's meetings.
     Still to come for meetings: sharing minutes as a document; reminders as notifications.
     BUILT 2026-11-11 (build 144, agreed 2026-11-10): clashes while planning a meeting.
       - Each meeting planned in a group (announced to it, not held yet, with a time) keeps a record of its time:
         groups/{group}/busy/{meeting} = date, from, until, people's keys, everyone (a group of all members). Written
         with the meeting (save, announce), removed when held, given no time or removed; read by everyone in the
         organisation; written by those who plan or record the group's meetings (rules, tests). Cleared with test
         meetings.
       - A meeting with no end time lasts the group's usual length: the middle of its held meetings' lengths, 1 hour
         when it has none (data/Clashes.kt).
       - Planning: under the time, a line read out as it changes: "Everyone is free then", or "Busy then: Ali
         (Education committee meeting, 20:00 to 21:00)" for up to 5 people, else "8 people have something else
         then: ..." by meeting; a meeting of all members: "Everyone has something else then". Nothing is blocked.
         "Find a time that suits everyone": the 3 free half-hours that day nearest the time chosen (08:00 to
         22:00), each a button that takes it.
       - Still to come (agreed 2026-11-11): on Home, a short note on a person's own meeting when another of theirs
         is at the same time (no new section: Home stays neat); activities planned ahead with their days and the
         members going (owner: "fine if professionally practised"), then trips and events count as busy.
     Decision waiting (2026-11-11): our own emails (Firebase makes the link on the helper server, an email service
       sends our words). Options checked: Brevo free plan about 300 emails a day; Resend free 3,000 a month, 100 a
       day, needs our own domain. Good delivery needs our own domain (a yearly cost), so it waits for the final name.
     docs/DATABASE.md: a map of the database for developers (2026-11-11, owner asked how it is organised).
     Idea (owner, 2026-11-10, to design later): in the annual report's plan for next year, suggestions rather
       than a copy: activities held every year (Roadha quiz, classes, camp) offered with what they cost last
       time, to choose from and adjust.
     Idea (owner, 2026-11-10, not agreed yet): while planning a meeting, a line under the time says who has
       something else then (another group's meeting, later a class), private where the planner may not see
       that group, never blocking; "Find a time that suits everyone" offers free times. Owner's answers:
       names when 5 or fewer are busy, else how many; a meeting with no end time counts for 30 minutes
       Agreed 2026-11-10: a meeting with no end time lasts the group's usual length (from its past meetings'
       start and end), 1 hour when it has none. Trips and events count once activities can be planned
       ahead with their days and the members going (agreed as the way, to build later).
   Proposed (owner raised 2026-10-26, to agree): (1) refuse an unregistered Google account before
     it is signed in, with a lookup by email that cannot be listed; (2) the Google sign-in screen's
     app name, logo, privacy policy and terms links are set in Google Cloud (OAuth branding) with a
     hosted privacy policy (also needed for Google Play); (3) an in-app translation review for
     platform admins: Dhivehi texts changed in the app, stored in the database and used at once,
     with their history, so no build is needed for a wording fix.
     Design discussed (owner, 2026-10-26: the app must not get slower or use up the free reads):
     the changed texts are one small file with a version number; the app checks the number once
     when it starts (piggybacking on what it already reads), downloads the file only when the
     number changed, keeps it on the phone, and every screen reads texts from memory as now, so
     screens are no slower and reads stay near zero. Not yet agreed.
   Next (agreed order): groups, then Meetings,
     Finance, Plans, and the annual report module. Positions stays a Compose page (a few rows).
   Known limits: answers outside the members list are read for every member while a filter or the
   export needs them (one read per member; fine for an NGO's size, cache later if needed).
   - Offer for the same time (not yet agreed): Telegram-style offline - show the last copy kept on
     the phone with a quiet "Waiting for internet" line, instead of the one-time "no internet".
   Planned before (owner, 2026-10-25): permissions as levels, each including the ones below:
   Members: see the list < see details < add and change < delete records added by mistake (includes
   add and change); likewise See activities < Record activities, See who has access < Manage access.
   Ticking a level shows the lower ones ticked and fixed ("Included in: ..."). Short, clear labels
   that say the level and what it includes, so nobody needs to ask; no long paragraphs.
   Also (owner, 2026-10-25): a separate permission "Make activity reports" (includes See
   activities, not Record), for example for an annual report committee; everything inside the
   report builder (choosing, leaving out, merging, wording) needs it. Suggested with it: saved
   report drafts the committee can open and continue together.
   Also for the activities (owner, 2026-10-25): import activities (turned on in the activities
   set-up, like members; checked before saving; columns Date, Kind, How involved, Partners, Place,
   Members, Guests, Series, Title, Notes and the form's own fields; members matched to the register
   by name or a unique field, unclear names listed; problem rows fixed in the app, as for
   members, without editing the file again); the activities list shows this year by
   default, with a Year drop-down (each year that has activities, and All years).
   Owner's ideas to plan (2026-10-25):
   - Member categories (general member, volunteer, ...) defined by the organisation, each with its
     rights (for example attending and voting at the general assembly); guests become light
     profiles in the same register (category Guest: name, phone, organisation), chosen next time,
     with their own activities, so reference letters work for them too; pickers show a second
     detail (category, island) so people with the same name are told apart.
   - "Waiting for you" inbox on Home, built from each person's permissions (changes to approve,
     later expenses, tasks, meetings), with counts; per kind "also send to my phone" once push
     notifications exist (FCM + helper server); follow-up: items waiting too long are shown to a
     supervisor (a permission), who can send a reminder.
   Agreed 2026-10-24: each access entry keeps its position and its own
   "extras" (permissions given personally) separately; what a person can do = the position's
   permissions + their extras. Editing a position updates everyone in it automatically (the
   "also give these permissions" checkbox goes away); extras are never lost. The access page shows
   "From <position>: ..." and "Given personally: ..."; Who can do what says where each comes from.
   The account's combined permissions list stays what the database rules check.
   Next: link a member record and app access by email ("where they came from"); "also add to the
   members register" on the access form; Google name on first sign-in; owner recovery.
   Noted for a later update (owner, 2026-10-21):
   - A menu button (like Gmail or Telegram) holding Language, Sign out and later settings, instead of
     the bottom of Home; the language as a drop-down there (test it with TalkBack and Jieshuo).
   - Import: open Excel files (.xlsx) as well as CSV; shorten the instructions to one clear line,
     for example "Use a CSV or Excel file, or paste rows copied from a spreadsheet."
   - Delete a member record added by mistake: its own permission (like "change members"), a
     confirmation, the record's unique answers freed, an activity history entry.
   - Why a member left: unticking "Active member" asks for a reason from a list (ready-made:
     Resigned, Removed, Suspended, Passed away; the organisation can rename or add, no free typing,
     so filtering stays reliable). Members list filters and counts by reason.
   - Unique fields: setting "Former members' answers count too" (on for ID card / membership number,
     off for phone: a former member's phone is freed). "Give this answer to the new member": an
     admin with permission moves a unique answer; the old record shows "Phone moved to <name> on
     <date> by <who>" so it never looks as if it was never filled; recorded in the activity history.
   - Activity history stays permanent (owner decided 2026-10-21). Clearing it only through the
     platform, on request of the organisation's owners (every owner agrees), done from the app's
     Platform area instead of the Firebase console; the clearing itself leaves a permanent line.
   - Platform area: manage things now done in the Firebase console (platform admins, resets).
   - Email verification codes need the helper server: Render free tier (no card) + Resend free
     tier is possible; Firebase Functions needs the Blaze plan (card). Decide with the helper choice.
   - Set up members: owner finds it fine with TalkBack and Jieshuo (Jieshuo scrolls a little less
     smoothly, as in other apps). Keep the move up/down buttons; improve only without losing speed.
   Next: positions with
   default permissions; People with access shows who is also a member, with a way to open
   their record (the link by email itself is built); no "also add to members" on the access form
   (owner, 2026-10-25: members are added through the member form);
   Google name on first sign-in; owner recovery; import with matching map; website connection and
   notifications; file attachments (storage to be agreed); welcome message to added people.
4. Update system and Report a problem (from MNS TTS).
5. Phase 1 of the design: organisation setup, people, permissions, audit log, Home.

## Owner's plan for the whole system (2026-10-21) - remind him at the right step
- Target: the full system in about one month (not 3-4), building as much as is safe per build.
- Activities log (before finance): daily entries ("today we held / attended / participated in a meeting,
  workshop, session..."): date, type, place, who held it, partners, and participants - members (any,
  not only executives) and outside people. Anyone permitted can see what was done on any day.
- Report builder, flexible per NGO: choose which entries go in; merge related entries (for example 4
  validation sessions of one disability law) into one report item with its own wording. Make this
  smarter than today's manual merge: suggest groups by title, type and partner; optional written
  draft (AI, helper). Each NGO keeps its own report style.
- Finance reports: for one client or donor, one month or any period, choosing what is included.
- Letters and documents: member reference letters; letters and proposals with the NGO's letterhead and
  signatures, made in the app.
- Telegram bot and email (owner's ideas): reply-to-record, send-as-email, receipt photo to a draft
  expense. Ideas list: project doc claude/ideas-for-later.md.

## Design decisions (2026-10-19)
- One app, one sign-in: NGO roles come from each NGO's access list; platform admin from platformAdmins.
  Platform powers never include an NGO's data.
- Position (Treasurer, board member) is separate from app permissions; a position can carry default
  permissions, and extras like "Admin" can be given to anyone. Home shows e.g. "Treasurer · Admin".
- Old Lua app (BVISM's own Firebase): separate user list, no conflict. Import is a one-time translator
  into the new design, not a copy of the old screens. Recommended: fresh sign-in (Google).
- Connections (NGO's own Telegram bot, Resend email...): admins add keys in the app; keys are
  write-only (never readable by any app), encrypted, and used only by the Render server to send.
  Shared platform email/bot by default for NGOs without their own.

## Ideas for later
- MNS screen reader (owner's idea, 2026-10-19): an MNS screen reader built like MNS TTS, going beyond
  TalkBack (for example reading unlabelled buttons). Possible as an Android accessibility service;
  a separate, large project.

## Reminders
- Before real use: BVISM is used for testing now (decided 2026-10-20). Reset it once before going
  live: delete organizations/{BVISM id} and directory/{BVISM id} in the Firebase console, then
  register BVISM again (owner bvism2010@gmail.com), so its history starts with real entries only.
- GitHub branch diag-labels (a finished diagnostic) can be deleted in GitHub; nothing uses it.
- MNS bot: with its next change, add a "Settings" view to Diagnostics listing every Render setting
  with a plain explanation and whether it is set and working (never its value).

## Classes: work given to students (stage 1 of 3, owner 2026-12-02)
Work = a ClassTest with more: how (marked, the teacher records marks; or only noted as given), the part it counts
towards ("" none: tutorials, practice), instructions and a link, given on, due on, given (the students see it). Each
marks part sets when its marks reach the students (AssessmentPart.release): as soon as given, when the teacher releases
them, or once one who looks after the class approves (plan.approvalParts; the database refuses a teacher's release
of those). The teacher asks for approval (releaseAsked); the class's keepers approve. Students see "Work given to you"
first in their own view (mine/{email}.work: what to do, due, the next due first). Saving work tells the helper
(Push.CLASS_WORK) so students are told; due reminders come with the daily reminders.
Stage 2, answered in the app (how = "app"): the teacher builds questions (multiple choice with one or several answers,
true or false, fill in the blank with accepted answers, short and long written answers), each with its marks; the
students' copy in mine/{email}.work has no right answers. A student answers every question on one page, keeps their
answers and hands them in once (classes/{c}/answers/{work}__{email}; rules: theirs until handed in, then fixed; read by
them, teachers and keepers). The app marks the questions with a right answer (all or nothing; a blank's answer whatever
the case, spaces or full stop); the teacher marks written answers (test.written); the total becomes the mark when all
are marked, released as the part says. Stage 3: Hifz (owner to explain).
Attendance kept elsewhere (owner, 2026-12-03): Sessions > "Bring in attendance from a file" (teachers and keepers):
a register (Name, then a column per day: P/A, Present/Absent, Yes/No, 1/0, a tick) or a list (Date, Topic, Present
names, Notes), from Excel, CSV or pasted. Names matched to the class (case and spaces aside); names not in the class
and unreadable marks or dates listed by row; days already kept left as they are (ClassAttendanceImport). Each day is
saved as one entered by hand (students' own views too).

## Recitation tests (Hifz and the like; owner 2026-12-03; feature "recitation", off unless given)
Nothing fixed: the class names its parts ("Juz") and places ("Page"). A work item of kind "Recited to an examiner"
holds RecitationRules: questions per block of parts memorised (4 for every 5, counted upwards), how questions are
given (the app draws them; the student picks one number, one per block, or one per question, from 1 to N; or the
examiner asks and notes where each started, checked inside the range), the time (none; minutes per question carried
forward; minutes for each question; one time per student; a buzz and words at one minute left and at the end), the
total and the kinds of mistakes with what each takes off. Each student's memorised range: class > "What each student
has memorised" (teachers and keepers; from a sheet too), kept in roster/memorised. The examiner opens a student, gives
the questions, starts the time, taps one button per mistake (take back too), saves as they go and finishes: the mark is
the total less the mistakes (RecitationSheet, saved by field path in test.sheets / test.marks). Guest examiners are
chosen in the class's set-up: they see only its recitation tests (role EXAMINER; rules examines(): read those tests,
the students and their ranges; change only sheets and marks). Marks reach students when the test is saved and released
as its part says. Marking on the Quran text itself: later, if teachers ask (buttons are faster with a screen reader).

## Readable PDFs, fees, response status (2026-12-19, branch features)
- Documents: on Android 12 and newer the app makes its own PDFs (ui/documents/ReadablePdf.kt) with fonts carried in the
  app (Noto Sans and Serif, Noto Sans Thaana): each glyph says its letter and each line is written in the order pdfium
  (Android's and Chrome's PDF reader) needs, so screen readers read Dhivehi and English correctly. Checked with pdfium
  on sample report cards. Readers that sort letters by position (poppler) still read Dhivehi out of order.
- Fees (feature "fees"; permissions fees.record, fees.setup): fees per kind of member and period, payments (optionally
  into Finance), fee cards, those behind; members see "My fees". settings/fees, feePayments/{id}.
- Notices: each response's status (received, being handled, done) and handler, seen by its sender.
- Still on the waiting list: notice types and who posts which per committee, notices to filtered members, messages,
  scheduled quizzes, events headcount and attendance, publishing the annual report, library, timeline and letters.
- 2026-12-20: Dhivehi round 12 finished (all 611 texts since build 247, checked against the English). Features merged
  into main: build 250 (signed from the secret, certificate 9ecbaa45...efdb) and the database rules installed. Waiting
  for the owner's test before publishing.

## 28 Dec 2026, afternoon: test build 287 published (Dhivehi round 48 applied, 1015 app tests pass)
- Messages like Telegram: one list of all chats sorted by the last message, new counts, last seen, replies, Sent/Delivered/Seen, "Seen by" in committees, call or open what a message holds.
- Quizzes: several questions a day; questions' words stay hidden until their time (database rule); a chosen opening time for all-at-once quizzes; questions brought in from a document (file, share, open with, paste; English or Dhivehi) and moved up and down; notifications when questions open, when time is up and when results are out (the bot checks every 30 minutes).
- Inventory: settings page with the switch for bringing in earlier records (organisers), and a choice of who keeps rows that say nobody.
- Asked the translator about "Delivered" (ރައްދުވެއްޖެ) and the History line for turning the import on; any change goes in the next build.

## 28 Dec 2026, evening: build 288 (Dhivehi round 49 applied, 1022 app tests pass)
- Inventory: keepers named in the list ("160, kept by BVISM Distribution Team"); "Link names to People" turns a written keeper into the one person in People (members, guests, students...), never a new one (History: inventory.linked); sizes can be added to what is already counted by splitting each keeper's count; "How is it kept?" says why it is locked.
- Quizzes: "Bring in questions" only inside the quiz form (and by sharing a file).
- Messages: New chat lists everyone with access when the organisation lets them write (chatNames kept by the owner's app: name and person only; database rule chatNames); "Send a message" on a person's page in People and Members.
- Annual report: each format and report has its own language (dv/en; "" = the app's, as before): headings, filled words, dates and the Word/PDF words, right to left for Dhivehi; the starting format is the ministry's 12 headings from the accepted 2025 report; "Bring in a sorting list" places the year's activities in groups from a written list (checked before placing). Removing a group already existed (Groups page).
- Minutes: test shows BVISM's board meeting 2026/01 written from a template exactly in its pattern.
- Activities: old system 74 vs app 70; the 4 missing given to the owner as a file to bring in.
- Asked the translator: "Delivered" (ރައްދުވެއްޖެ), History "turned on" import, report headings 11 and 12.
- Next build: Home button "See N more tools" (tools not on Home); groups for the activities to agree (proposed six, or BVISM's constitution objectives).

## 28 Dec 2026, night: build 289 (Dhivehi round 50 applied, 1025 app tests pass)
- Messages: New chat named members, teachers and students by email. Cause: the names list (chatNames) took names from
  People's groups but not from members' own records. Now: member record, else a group's record, else a class; nobody
  listed by a sign-in address (reviewer: privacy). Each entry keeps both records (member, person: rule allows 'member').
- A person's page in People or Members: "Send a message" when allowed, else says why (does not use the app; settings).
- Home: last button "See N more tools" (those not on Home).
- Annual report: read and change a section paragraph by paragraph; a draft is saved and shared "as a draft"; a section
  with records not yet sorted says so (not "nothing"); sorting list check says lines matched, activities covered, and a
  series written under two groups (why 48 lines became 47 items: CSPN's two activities are one series).
- Inventory: same-named people told apart when linking; linking says what the person will then keep; figures say what
  they count (kinds, pieces, people, places and teams).
- Owner's Read and save: found by the owner after all (not a fault).
  Reviewer's report of 288: quiz workspace, option editor, keyboard, participant view,
  message polish, inventory types and history, long forms: planned in batches after this build.
- Build 290: "Send a message" first on a person's page (filled, like a profile in Telegram); the names list matches
  emails whatever their capitals and also learns people's records and names from committees and classes. (Owner: no
  person page offered a message in 288, for anyone with access.)
- Build 291: the real cause of no "Send a message" on anyone's page: People shows its members list (and member pages)
  through its own copy of the Members area, and Access opens member pages too; the message wiring was passed by hand
  to some of these places and not to People's own. Now one source for every person page (LocalPersonChat, provided
  once in SignedInArea); the hand-passed parameters are removed. Test: the button is first on a member's page.

## 29 Dec 2026: the 31 December batch (for build 292; translator round 51, 44 texts, before building)
- Quizzes: the form in parts (the quiz, who answers, how questions come, questions, results, winners, details asked),
  each opened from an overview that says what it holds and what is missing; each question on its own page with each
  option in its own box (tick the right ones, move up, remove, add), or typed one per line; the tie rule said where
  winners are chosen. The list says every state: being made, opens on a day, open with time left on its last day,
  closed with results to come, results out. QuizMath.questionProblem says what one question still needs.
- Meetings: each meeting keeps the quorum each committee needed when held (Meeting.quorums; ended live or first
  recorded as held), so changing a committee's quorum never changes a past meeting; meetings from before count as
  now. The live meeting shows whether the quorum is met as attendance changes. Members check themselves in ("I am
  here"): each on their own record (meetings/{id}/checkins/{email}, rule: only oneself, of the group, while live, with
  the server's time), never the meeting's, so a hall checking in at once never queues on one record; the runner's
  phone marks them present quietly, in one step. Votes and marks were already transactions or server counts.
- Annual report: "Bring in a report written in Word": headings naming the report's sections (numbered or not,
  styled or not) start them; headings matching nothing and sections not found are listed; shown before saving; each
  section saved only over the words it holds now (ReportImport, SharedContent.docxParagraphs).
- Inventory: sheets may give "Received on" (or Date received, Purchase date...): the part is received on that day;
  a day to come is refused. The list can show one kind: kept one by one, counted together, by people, in places.
- Messages: a message not sent says so beside the box and stays there to send again.
- Rules tests: a holder can never go below none; a movement cannot be sent twice; check-in rules. 283 pass.
- Not done, with why: access managers keeping the names list (chatNames) would need people's own links, which only
  the owner may read (privacy), so it stays with the owner's app. Closing the keyboard when leaving a text box: the
  screen reader moving onto the keyboard's keys looks the same to the app as leaving the box, so a guess could close
  the keyboard while typing; pages already close it when they open, and the keyboard's Done closes it. Muting a chat
  needs the notification server to know who muted what: after 31 December.

## TEST BUILD 292 (2026-12-29, main 7394ab3): round 51 in (44 texts; corrected: "not finished", the number of winners,
options typed one per line). App tests 1034 pass; rules 283 pass, installed by run 226. APK signer SHA-256
9ecbaa45...caefdb checked. Owner: closing the keyboard with Done or by leaving the page is fine (no other change).

## 29 Dec 2026, morning (for build 293; translator round 52, 8 texts, before building)
- Quizzes: the answer page in two parts: "To answer now" (each open question with the time left) and "Your answers so
  far" (each answer, right or not once shown; questions whose time is up). Quiz form wording: "...open the quiz.
  Answers close on..." (a full stop was missing) and "by the most points" (no capital inside the sentence).
- Tasks: the form in parts (The task, When); steps, repeating and priority folded under "More choices" until wanted,
  open from the start when the task already uses one.
- The button to choose a document said "Choose an Excel or CSV file" on the quiz questions, sorting list and report
  pages, which take Word or text files: now "Choose a Word or text file" / "Choose a Word file".
- Pictures for the reviewer: ScreenshotsTest draws the newest screens light, dark and largest text, in English and
  Dhivehi (app/build/shots/screens); docs/SCREENS.md lists every screen and the states all screens show (written from
  the code by docs/tools/screens.py). Found by the pictures: the two wording slips and the file button above.
- Tests: 1038 app tests pass (CertificatesTest passes alone; flaky in the full run as before), apart from the
  translation check that waits for round 52.

## 29 Dec 2026, mid-morning (for build 293; round 52 now 12 texts)
- Real Word files. Cause of "file type not supported" (owner's assistant refused the 2026 draft): every "Word" save
  (annual report, notes and quiet posts, activities report, letters) wrote a web page named .doc; Word opens it, other
  apps do not. Now Docx.fromHtml makes a real .docx from the same pages: Word's heading styles (Title, Heading 1-3),
  real tables (heading row repeats, spanning rows), bullet lists, red draft marker, each paragraph and table right to
  left only when its words are Thaana (an English finance table in a Dhivehi report was mirrored). Checked by opening
  the files with python-docx and LibreOffice, including the owner's own draft.
- Every shared file now ends as its kind does (ShareFile.withExtension): the annual report's shared PDF had no ".pdf".
  Spreadsheets were already real .xlsx (opened with openpyxl); CSV already starts with the UTF-8 mark.
- Word report structure: a numbered group name standing alone (the 7 activity groups) is a heading over the activity
  titles under it (h3 over h4); an activity title ending in ":" on its own line is a heading up to 160 letters (long
  ones were plain paragraphs).
- A year's report started with other sections: "Use the organisation's format for this report" brings it to the
  format (the ministry's 12), keeping words, choices and "done" by same name or same kind (ReportFormat.adopted); the
  format's language comes too when the report has none. The owner's 2026 report had 9 sections.
- Meetings sections: "Main committees" leaves out the general assembly; a new choice, the general assembly's meetings
  (ASSEMBLY), is the starter's section 8 (general meetings). A format saved before keeps section 8 as it was: change
  it once in the format.
- Round 52 in (12 texts, checked one by one; none changed). A format saved from the starting one before 29 Dec: its
  section 8 (id starter7, meetings, no choice made) counts the general assembly by itself (effectiveScope), so the
  owner need not change it by hand; taking the format into a report carries that meaning. 1045 app tests pass.

## TEST BUILD 293 (2026-12-29, main 9311523): round 52 in. Real Word files, report brought to the organisation's
format, general meetings, quiz answer page, task form. App tests 1045 pass; APK signer SHA-256 9ecbaa45...caefdb checked.

## 29 Dec 2026, 08:00 (for build 294)
- Owner's Word file from 293 checked: a real Word file, 12 sections as Word headings, the 7 activity groups and their
  activities as headings below, finance tables real. Words still English in sections 4, 10 and 12: written by the app
  before the report's language became Dhivehi, and kept (saved words are never replaced unasked): "Fill again" in
  each brings them in Dhivehi. Names typed in records (Hingaa committee, budget names, "Ithuru membaru") show as typed.
- Dhivehi corrected (seen in the file): "ނުނިމޭ" (does not end) was used for "not finished" in the report, tasks,
  recitation and finance; "އަދި ނުލިޔެވޭ" (cannot be written) for "not written yet". Now "ނިމިފައެއް ނުވޭ",
  "އަދި ލިޔެފައެއް ނުވޭ", "ފުރިހަމަ ނުވޭ". To tell the translator.
- Finishing a report outside the app (owner, 08:07): bringing a Word file back now keeps tables (a row a line, cells
  parted by " | ", a one-cell row a title row) and list items (•), so a report saved from the app, finished in Word
  or by an assistant and brought back keeps its finance tables; headings the app wrote with "(not finished)" after
  them still find their section. Checked on the owner's own file from 293: 12 sections found, finance as a table.
  "Update the part the app filled" (what the owner pressed) replaces only the app's part without asking, as designed.

## TEST BUILD 294 (2026-12-29, main d68bfd1): Word round trip keeps tables and lists; Dhivehi "not finished" fixed. 1047 app tests; APK signer checked.

## 29 Dec 2026, 09:00 (for build 295)
- Minutes: a vote's result words ([result], passed or not passed) may now hold [voted], [for], [against] and the
  rest (filled after the result is put in), so BVISM's "passed by a majority of 5 of the 9 who voted" and its own
  words when a vote fails are both written right. Template values for BVISM's board minutes given to the owner.
- TEST BUILD 295 (main ac9d59b): 1048 app tests; APK signer checked.

## 29 Dec 2026, 10:30 (for build 296)
- Past meetings from a sheet: new columns Apologies and Closing note (also written when the meetings are saved as a
  file). A decision brought in from old minutes is read as written: no template sentence is added after it (before,
  "everyone agreed" was added after words that already said how it was voted), unless its way is recorded since.
  "hushahelhumakee (X) hushahalhaa (Y)" is read as proposer and seconder too. BVISM board meetings 2026/01 and 2026/02
  made into a sheet from the owner's transcripts (BoardMeetingsImportTest writes it; checked read back).
- Organisation profile: the name given at registration is already in its language's box (Thaana: Dhivehi, else
  English), not asked again.
- Asked, not built (needs agreeing): a name in each language for committees, teams and other records, as the member
  form has (owner's idea, 29 Dec).
- TEST BUILD 296 (main c8d0307): 1050 app tests; APK signer checked.

## 29 Dec 2026, 13:00 (build 297)
- A chair is written with the position they hold here (owner: "Raees Hussain Shareef"): a group position, or the
  organisation position that brings them in; in the chair list of a recorded meeting and when a meeting is started
  live (MeetingRights.titles, myChairName). Other names (prepared by, asked by, votes) stay names only.
- TEST BUILD 297 (main): 1051 app tests; APK signer checked. Owner (13:03): no more one-fix builds; explain each
  finding first, gather fixes and waiting items, and build them together.

## 29 Dec 2026, 13:30: board minutes compared with the transcripts (noted, not built)
- 2026/01 (recorded by hand): decision 1's box also holds decision 2's words (pasted twice): the owner removes them.
  Chair "Hussain Shareef" without the position: chosen before 297; to choose again. Closing note not yet added.
- 2026/02 (imported): reads as the transcript. But "Sibugathullah Ahmed" and "Shafiyya Hussain" did not match the
  records ("Sibqathulla Ahmed", "Shafiyya") and came in as typed names; "Mohamed Sadhaam" also not found.
- Noted for the next batch: (1) importing meetings: a name not found is matched by the person to one of the group's
  people (closest names offered first), or kept as a former member only when they say so, never silently as typed
  text ("No longer in the group, kept by name" is wrong when it is a spelling); (2) minutes date style: the date is
  written in the app's long English form ("Monday, January 19, 2026"); BVISM writes "19-January-2026": a date style
  in the minutes template.

## 2026-12-29, evening (for the next batch build; translator round 53, 32 texts, before building)
The owner's 2026 report Word file checked against the 2025 report and the ministry's form: the 12 sections and tables
are right; owner's record fixes listed in the waiting list (sections 3, 8 empty; section 4 filled before the board
meetings were recorded; names in Latin letters). App fixes, all on redesign with tests:
- Report: a long title ending ":" that starts a paragraph is a heading (blocks()); section 12 signers by ReportSigners:
  one holder per position, the organisation's order, positions ticked off in "Choose what goes in" (SectionRead.Approval,
  ChooseSigners, key "s:positionId" in leftOut), with the ministry's note about founders; the title takes the
  organisation's name in the app's language (OrgProfile.nameIn); "Given by well-wishers" replaces "Not for an event".
- Meetings import: MeetingsImport.check guesses close spellings (ClassAttendanceImport.guess) and takes the person's
  choices ([chosen], AS_WRITTEN keeps a guest); Check.who lists each name not matched exactly; the page asks "Who is X?".
- Minutes template dateStyle (DATE_FULL, DATE_DASHES, DATE_PLAIN), saved with the group; Dates.inMinutes.
- Meeting apologies: meetings/{id}/apologies/{email} (reason, name, at); answered (answer, answeredBy, answeredAt) by
  those who record, plan or chair; Apology.acceptedKeys pre-marks attendance when recording or starting live.
- Teachers' requests to be excused: ExcuseRequest.teacher; askTeacherExcuse; only those who look after the class answer
  (rules); answerable(manages) for counts; TeacherAttendance.withExcused starts a new teachers' day.
Rules tests 285 pass. Not done: the notification server still tells a class's teachers of a teacher's request.
Open with the owner: names in two languages; publishing the approved report to every member.

## 2026-12-29, late (same batch; translator round 53 in with its 3 answers; round 54, 19 texts, sent)
- Names in any language (owner: agreed long ago, for every language the app will have): OtherNames (data) and
  OtherNamesInput (one fold under the name box, one box per Languages.supported) for committees (Group.names), their
  own positions (GroupPosition.names), organisation positions (Position.names), budgets (Budget.names) and members
  (Person.names, rules allow a map of at most 12). Reports name them in the report's language (committees, seats and
  signers, meetings' committee, members joined and left, budgets in finance and plans, the title); committee headings
  and lists on screen use Group.shownName. The organisation profile's names now take any language (rules).
- Word files: every Thaana run names Faruma itself (rFonts ascii/hAnsi/cs) and is marked complex script.
- Published annual reports (owner chose the report tool, not the notice board): publishedReports/{year} copy of the
  words as passed (stage draft or approved), published and taken back from the report's reading page by those who make
  reports; new permission "Read published annual reports" (reports.published, in "See annual reports") for e.g. the
  general assembly; PublishedReportsArea lists years, each section read paragraph by paragraph, PDF and Word; Home shows
  a new or republished report until it is opened on that phone. No notification server change (none needed).
Rules tests 286 pass.

## TEST BUILD 298 (2026-12-29, main efe3404): rounds 53, 54, 55 in. Who is this? in meetings import, minutes date style,
teachers' excuses, meeting apologies, report signers and members' published reports, names in any language, Faruma in
Word; from the reviewer's 288 review: Learning on Tools, shorter Home card, category pages, figure cards wrap evenly,
chat laid out as a messaging app. docs/PRODUCT_QUALITY_STANDARD.md added (reviewer's standard, kept permanently).
App tests 1,062 pass; rules 286 pass and installed (run 227). APK signer SHA-256 9ecbaa45...caefdb checked.

## 2026-12-30 (for build 299; translator round 56, 29 texts, in and checked one by one)
From the reviewer's build-298 report and the owner's notes:
- Attendance counted out of the whole committee on the meeting day (imports stored the present count as the total;
  people and holders entered in late 2026 counted only from then). Records-began rule in Attendance.stintsOf.
- Budgets: Export budgets for those who plan budgets, record finance or may export finance, near the top; one year at
  a time with a year choice (this year first).
- Home for everyone: OrgHome.savedAt (the settings doc's updatedAt); HomeLayout.follow resets a person's arrangement
  once after each save (an older arrangement had made the setting ignored). Classes only for those in a class
  (ClassesSource.watchMine) or with classes.view / classes.manage.
- Messages: empty and waiting notes as calm cards (only WARN is amber, every list); chat page with the messages list
  scrolling and the box with its round send button kept at the bottom; chats list with initials, new counts and times
  (ClassicRow.Item initials/count/time, onClick kept last); what the ticks mean; notifications private on a locked
  phone (public version without the words).
- Quizzes: a picture per part; day wording for one question; preview before opening; participants' details explained,
  never in results or winners, removable by those who run it once closed (rules: delete only when closed; tested).
- Inventory: action order, a loss asked once more, "Keepers written as names" wording.
- Annual report: one main action above the words, others after them; published copies versioned (rules: version
  counts up when given; copies from before have none).
- Platform admin home: organisations, active, paused and waiting at a glance.
Not in 299: the chat names list is keyed by email (a member's phone can read colleagues' emails); proposed: address
people by member id, each person's details shown by People rights (owner's idea, 30 Dec), after agreement. Backup
(backup.yml prepared; needs GCP_WORKLOAD_PROVIDER, GCP_BACKUP_ACCOUNT and BACKUP_PASSPHRASE set with the owner).
Tests: app 1,066; rules 286.

## 2026-12-30, morning (for build 300; translator round 57, 5 texts, in)
Owner's findings on 299: January meetings "10 out of 12" for a committee of 11; imported chair names as the sheet spelt
them; Home showing the Google account's name and calling an unlinked sign-in "member".
- Attendance.membersOn counts one person once (two keys: email in the committee, member record as a position holder).
- Meeting page: "In the committee on this day, N people: names" (who the count is out of).
- Committee form, Term and who served before: a past person, or a past position holder (OfficeHoldersSource.removePast,
  access managers, with history), added by mistake can be taken off. The records-began rule is unchanged.
- Meetings import: the chair and proposers/seconders go through "Who is this?" and are saved as the person.
- Home: the linked People record's name; "Has access" when no record is linked.
Tests: app 1,068; rules 286 (no rules change).

## 2026-12-30, after build 300 (for the next build; no new texts)
- Owner's budgets export checked against claude/bvism-budgets-2025-2026.md: all 37 budgets (29 of 2024-2026, 8 of the
  2027 plan), their lines, quarters, dates and amounts match; line totals add up to each proposal. Found: other-language
  names were not exported (now a "Names in other languages" column, read back on import); amounts were text (now
  numbers in amount columns, Xlsx.write numbers=, never a leading zero).
- Owner: the 12th person was a test account and his own earlier position entries; taken off "Served before"; the
  report now reads right.

## 2026-12-30, backup set up and proved (reviewer's release blocker)
Owner ran firebase/tools/setup_backup.sh's commands in Cloud Shell (robot ngo-backup, read only; pool github, provider
ngo-manager, only this repository on main); repository variables GCP_WORKLOAD_PROVIDER and GCP_BACKUP_ACCOUNT and the
secret BACKUP_PASSPHRASE (owner's, never in chat) added by the owner. First run 52670297423: 2,505 documents saved
encrypted, restored into a private emulator and verified document by document; the file kept 30 days (to 29 Jan 2027),
for the owner to download and keep. Reading took 26 minutes (one request per document and per subcollection list).
Open: a weekly run (needs the owner's agreement), faster reading, and where the owner keeps the downloaded copies.
- Backups now (owner, 30 Dec): every Sunday 21:13 UTC and by hand; each proved copy pushed to the owner's private
  naanumv/backups (ngo-manager/, dated, never overwritten) with the BACKUPS_TOKEN secret (that repository only, Contents
  read and write); no longer attached to the public run. backup.py reads level by level, many at once (16 workers,
  batches of 300); backup_test.py passes in the emulator (1,232 documents, exact).

## Waiting for the next build (on redesign, tested; no new texts)
- Budgets export: names in other languages column (read back on import); amounts as numbers.
- Report from Word: "Not written yet" never taken as a section's words; words straight under a smaller heading ending
  in ":" stay with it (owner's round trip, 30 Dec: 239 of 240 lines identical, that one line now fixed).

## 2026-12-30, afternoon (same next build; translator round 58, 16 texts, sent)
Owner, 30 Dec: build these with the waiting fixes. Full run 1,074 app tests (only the Dhivehi check waits for round 58);
rules 286 passing.
- Inventory only for those who may see or record it, or who keep something (InventorySource.watchHeld by member id).
- Quizzes: "Shuffle the questions" (a day's own among themselves) and "Shuffle the choices"; each person's own order,
  the same every time (QuizMath.places, choiceOrder; seed from quiz, person, question); answers kept by the choices'
  places as written; preview in the order written, said so. Rules: two bools.
- Annual report: those who only see it read each section as a notice, live, with Previous and Next kept below
  (SectionReadPage; the owner's recording); no copy, share or save for them, nor on published copies. Those who make
  it: one "Save or share" at the top (share PDF, save PDF, save Word). Finished: after the published copy is approved,
  "Mark it approved by the authority and finished" (asked once more) sets stage finished; the rules then refuse any
  change to annualReports/{year} until "Open it again" (stage approved). Same words keep their version; new words a new one.
- Owner's idea of publishing to a chosen committee: the right "See annual reports" already lets a committee follow
  the report live while it is written (told to the owner); not built separately.
- Round 58 in (16 texts, checked one by one). The whole-report page (save, share, publish) only for those who make
  reports; those who only see it read section by section, with no second way to read (owner, 30 Dec, his recording).
  Full run 1,074 app tests, 0 failed; picture "67c Report section, read as a notice".

## 2026-12-30, after build 302 (for the next build; 1 new text)
- Meetings: recording starts with nobody marked present (as class attendance), the plan's accepted apologies kept;
  a held meeting with nobody marked present is not saved and says "Mark who was present first" (owner, 30 Dec).
  Meeting roles stay as agreed on 27 Oct (recorders: minute takers, chairs, and anyone in the committee with Record
  meetings); removing stays for a notice or a draft record.
- People with access (owner, 30 Dec): a person's access page shows the app version they have installed and when they
  last opened the organisation, said in red when it is not the newest (organizations/{org}/appVersions/{email}: written
  by the person's own app, read by them and those who manage access; rules tested).
- Meeting invitations (owner's design, 30 Dec 16:10 and 17:56): "Taking part" has "Also invite": groups in People, the
  students (from the classes, members too, for those who manage classes; any committee at the top), a quiz's
  participants (those who run quizzes); up to 5 groups, 500 people, each person once and never one already in the
  committees. Kept on the meeting (invited, invitedPeople, invitedEmails, invitedPresent), apart from attendance: never
  in the quorum, the "present of" figure or votes; those who came are guests in the minutes. Those invited who use the
  app see an invitation on Home (organizations/{org}/meetingInvites/{group}_{meeting}: when, where, agenda, never the
  record). Rules: the groups are checked on the invitation (the meeting's own rules were at the limit of work per write);
  only someone who may invite every group named changes who is invited. Tested with a full record, 5 groups, 300 people.
- People as one record (owner, 30 Dec): member students are in Students under their member record (classes add them on
  saving and once when Classes opens; Students' editors let Students see answers kept before, as People's join does).
  Meeting guests are people: linked to someone kept whose name is theirs alone, otherwise added to Guests with the
  meeting (rules: guestOfMeeting, written with the meeting naming them; at most 10 new at once); past meetings linked
  once by those who record them. Guests shows where Activities or Meetings is on.
- Reviewer's weakest areas: messages (new messages line and opening at it, Send again, characters left, clock times in
  bubbles); quizzes listed under where each stands; inventory people sorted, same names told apart, searched when long.
- Translator round 59 (28 texts) sent 30 Dec evening; build after it is in.
- Owner's findings, 30 Dec evening: a planner's change to a meeting already out went out unapproved (now waits for a
  chair; rules agree); a notice waiting for a chair showed nowhere (Inbox now has "Meetings waiting for you": notices
  for chairs, requests for planners, minutes to approve; bot notifies chairs and planners, be0c193 and after).
- Password emails reach Gmail's spam: Firebase's default sender. Agreed (owner, 30 Dec): keep the professional way
  (each person chooses their own password by the link); sending from the organisation's own Gmail is for later.
- Translator round 59 in, with part 2 (2 corrections, 6 new texts). Build 303: 1,086 app tests, 291 rules tests.
- Build 304 (31 Dec, night): reviewer round on 303 (history on the shared page with names, days and search; quiz preview
  Back at top, spaced details, no personal record; reading pages as paragraphs; balanced figure cards; standard and
  lessons kept); a change waiting for a chair said as a change with before and after; when each notice was sent;
  versions for all who see People with access (rules); share a meeting or a class; 8 shorter permission descriptions.
  Translator round 60 in (one word to correct next round: "މަލީ" in perm_finance_request_description). 1,088 app
  tests, 291 rules tests.
- After 304 (31 Dec, morning), for the next build, waiting for translator round 61 (34 texts, sent 31 Dec):
  - Treasurer publishes finance summaries too (finance.record; rules and test); approvers and setters keep it.
  - Past years' annual reports: "Bring in a past year's report" (data/PastReport.kt) keeps every word under the report's
    own headings, as a finished published report; repeated page headers named; tried first on BVISM's real Word reports
    2020-2024 (all words kept apart from letterheads; 2023 and 2024 all 12 sections; files not kept in the repo). This
    year's "Bring in from Word" keeps unknown headings inside their section and matches differently spelled headings.
    2025 has only a PDF: a Word file is needed first.
  - Reviewer round on 304 (8.8): people's words in their own direction (messages, replies, quiz questions, meeting
    notes, notice titles; headings wholly in the other script); tappable paragraphs read as a page (no bold, no arrows);
    finance places as rows with signs and descriptions; each quiz listed once for those who run it; quiz preview tried
    to the end with made-up details; rules: a minute taker who is no chair changes a meeting already out only through a
    chair where notices need approval (positions looked up only when needed, for the rules' work limit).
  - People with access: each row says the person's app version, for all who see the list.
  - Open, asked of the owner 31 Dec: chats keyed by email (agreed design: address by member record; build after
    launch?); quiz scoring stays on the phone (recommended: no server needed). History: accounts with no member
    record keep their email (no other name is stored for them).
- Build 305 (31 Dec, test download; main b4a3267; round 61 in): everything listed above. 1,096 app tests, 292 rules
  tests; rules installed (run 52889788910); signer SHA-256 9ecbaa45...caefdb checked; APK SHA-256 82ca73a2...b34106.
  Fresh backup 31 Dec: 2,575 documents saved, restored and verified. docs/RELEASE_CANDIDATE.md is now the one
  consolidated evidence document for 305. Owner, 31 Dec: chats by member record after launch. Google refused the card
  for the Blaze upgrade (Google Payments' protective denial); notifications stay on Render; Cloudflare Workers' free
  plan (100,000 requests a day, 10 ms CPU each; whether it needs a card is to be checked) to compare if wanted.
- Build 306 (31 Dec, test download; main b5d08dc; no new texts, no rules change): new chats watched once they exist
  (a first message showed only after reopening: watching a chat not yet made is refused by the rules and a refused
  watch stopped); "Sent" said once; quiz preview answered without details and without the answered count; Members
  tools and bulk actions as rows with signs; account currency said once. 1,097 app tests. Signer checked; APK SHA-256
  e3797126...a9d1c9. Recovery plan corrected (forward build with a higher version; reviewer, 305). Reviewer 305: 8.9.
  Open from the reviewer: chats by member record (after launch, owner); report editor without formatting symbols;
  history name for unlinked accounts; rules installed automatically on every push to main (propose a release gate).
- Reviewer on 306 (owner's 2m21s recording, 31 Dec 11:30): messaging fixed in that test (message shown at once,
  input cleared, chat moved to the top); Members cleaner (seen with a non-owner account; owner's view to confirm).
  For the next build: (1) the member profile as a premium identity card: clear membership status, a compact
  permissions summary with its own details page, actions organised; no "messages do not allow writing to this person"
  on one's own profile; (2) "No internet connection" shown briefly at start (00:16) before it worked: do not say it
  while still connecting; (3) messaging: verify receiving, slow connections and recovering a failed message.
  Owner, 31 Dec: publish 306 to users (published was 271); "What's new" written short and inspiring; Dhivehi from the
  translator (round 62, one text).
- RELEASED 2026-12-31 11:50: 0.1.306 published to users as an important update (was 271), with the What's new in
  English and Dhivehi (translator, round 62). Publish run 52917978248; update.json versionCode 306; the published file's
  SHA-256 E3797126...A9D1C9 matches update.json; signer 9ecbaa45...caefdb.
