# NGO Manager — everything still waiting

The one complete list of what is not built yet: every idea, agreement and finding since the first conversation
(Oct 2026), gathered from PROJECT_STATUS.md, FOUNDATION.md, FINANCE_DESIGN.md, the project's docs and past chats.
Keep it updated: when something is built, move it to PROJECT_STATUS with its build; when a new idea comes, add it here.
Started 2026-12-13 (owner: "so many things are still waiting... you never remember").

Marks: [SAFETY] a weak point: fixed without asking. [AGREED] agreed with the owner: build. [SETUP] needs a service set
up with the owner first. [DESIGN] the owner's idea: propose how established systems do it, agree, then build.

## Working rules (owner)
- Translations first: new Dhivehi texts go to the translator BEFORE a build; the build comes only after the
  corrections are applied and checked (no second build for wording; GitHub minutes are limited).
- Safety and weak points are fixed, never asked about. Only real choices (a paid service, a different way of working)
  are agreed first, explained.
- "Build" means build now, with everything waiting that is safe to include.

## MUST be in the January build: Dhivehi documents (owner, 2026-12-19, checked on 247's report cards)
- [FIXED, features] Lines in a Dhivehi document started where their first letter said: English part names, the
  student's name and the class stood on the left. Now the document's direction decides: right to left throughout.
- [FIXED, features, 2026-12-19; owner to check by ear] Screen readers could not read Thaana in the PDFs (Android's PDF
  maker loses which letter each glyph is). The app now makes its own PDFs on Android 12 and newer
  (ui/documents/ReadablePdf.kt): fonts carried in the app (Noto Sans and Serif, Noto Sans Thaana), each glyph says its
  letter, and every line is written in the order Android's PDF reader needs; checked with that reader on Dhivehi and
  English sample report cards (sent to the owner). Readers on computers (poppler) still read Dhivehi out of order.
  Still to decide after the owner listens: "Save as a Word file" as an extra.
- [TO DO, universal] Words people type, in every language the app has (owner, 2026-12-19: never only Dhivehi, never
  only Maldives): the organisation's name, class parts and tests, certificate words and the like get a version per app
  language, as the membership form's questions already do; a document uses its language's version, else the one typed
  first. Nothing written for Dhivehi alone: when a language is added to the app (Hindi, say), these places ask for it
  too, filled by those who set each part up. Same for each language's own font and date words on its documents.
- [TO DO] An official Dhivehi font for documents (Faruma, as Maldivian official papers use) if its licence allows it in
  the app; otherwise the system's Noto Sans Thaana stays. Dates in Dhivehi words ("19 ޑިސެމްބަރު 2026") on Dhivehi
  documents. Check the "out of" mark reads right to left.
- Names typed in English (parts, tests, the class) stay as the teacher typed them.

## Found while testing build 250 (owner, 2026-12-20): for the next build
- [BUILT, features; round 17 texts with the translator] Updates download and install inside the app (Telegram stays as
  another way); what's new written in English and Dhivehi when publishing.
- Hosting the bots (owner, 2026-12-20): Render's free plan answers Telegram with 429 while asleep. Options compared
  (Google Cloud Run dropped: background work would cost about 20 USD a month; Northflank: October 2026 breach; Koyeb:
  new sign-ups restricted). Waiting for the owner: OVHcloud VPS-1 (about 4.50 USD a month, both bots) or Render's paid
  plan for MNS only (7 USD). Nothing changed yet.
- [BUILT, features] Dhivehi report card: attendance shows "%96" (sign on the wrong side); a number with its sign stays one piece.
  The PDF's text itself reads right (checked).
- [BUILT, features] "How certificates look" opens only from a member's record (bottom of their service page): hard to find, and
  one with "Set up certificates" but no access to members cannot reach it at all. Put it in Menu, Certificates, for
  those who set up certificates; there too "Give a certificate" with only the kinds that person may give (permissions
  by kind already exist and the database checks them; a class's keepers give only their own students' course
  certificates, from the class results).
- [BUILT, features] Each kind of certificate its own design (layout, colours, border/style), like each
  class's report cards; the organisation's logo, letterhead and name stay the same on all (Menu, Organisation's look).
  A kind not designed yet uses the organisation's colours and the classic layout.
- [BUILT, features] Preview a certificate before giving it (one student from the class results, or all): the page as it will
  print, with the person's name, not only "It will read: …".
- [BUILT, features] Member card design, per organisation (owner: not fixed by the app): those who set up members choose which
  member-form details show (photo, ID card number, phone, kind, position…), a card title, "valid until" (and for how
  long), issue date, a line on the back. Sensitive details (ID card number) start off: the card is shared as a picture.
- [DESIGN] Checking certificates from outside: today only signed-in members can check a number. Proposed: a public
  check page (number in, "real, given to <name> for <what> on <date>" or "cancelled" out, nothing else), as
  universities do, so employers and schools can check; needs a public address (agree how first).
- [BUILT in part, features: own letterhead by parts, or a picture; fonts and handwriting with the full designer, below] Letterheads designed by each organisation, as fully as they want (never one fixed shape):
  where the logo stands (left, right, centre), the name in each language and its font, an optional line above all
  (BVISM: the Bismillah), the contact lines in each language on their own side, the line under it (colour, thickness),
  the footer (a motto over a line); a different letterhead per kind of document where wanted, the same by default.
  BVISM's real one, from its sent proposals (Word 2021; checked 2026-12-20): Bismillah centred at the top; on the left
  the Dhivehi name over "Blind and Visually Impaired Society of Maldives" in a script font (Mistral); the round BVISM
  seal on the right; under it, "Office: M. Alunthila, Phone: (+960) 7553755, … E-Mail: bvism2010@gmail.com" on the left
  and the same in Dhivehi on the right; footer: an orange line over "To create equal access in all aspects of life"
  in italic. Fonts: Faruma (Dhivehi), Calibri; Mistral and Calibri are Microsoft's, so the app uses close free fonts.
  (Seen: the May 2026 proposal's letterhead has the phone as "755375", a digit missing; the September one is right.)
- [AGREED, owner 2026-12-20] One designer for every document (certificates, report cards, letters, service and
  reference letters, letterheads), for everyone, not only blind users: any layout, drawings, colours and fonts.
  Start from a ready design or from what the organisation already has (picture, PDF, Word file) brought in as the
  base, then adjust. Sighted people drag and resize on the page; the same parts are a list for screen readers
  (each part: what it is, where, size, colour, with buttons to move and resize), so both work fully. A Word file's
  header and footer come in as separate parts (text stays text, the logo a picture, positions and fonts kept); a
  picture or PDF stays one picture, things can be placed over it but not changed inside it.
  BVISM's default to match its letterhead as closely as possible: same orange lines, spacing and alignment between
  logo, names, contact lines and lines, measured from its sent proposal (A4, Word 2021; e.g. the English name at
  54 pt from the left, 43–57 pt from the top; contact lines at 71–78 pt), the nearest free fonts to Mistral and
  Calibri, Faruma for Dhivehi if its licence allows.
- [BUILT in part, features: (2) a Word letterhead brought in as parts; (1) and (3) still to come] Every way of working supported: (1) writing letters and proposals in the app, official and
  everyday formats, in any app language, as Word or PDF with the letterhead; (2) bringing in a letterhead the
  organisation already has (a picture, a PDF or the Word file one person keeps today) and using it as it is; (3) "put
  our letterhead on this": a Word or PDF document someone wrote comes back with the letterhead, as a PDF (what is done
  by hand today: the document is sent to the one person who has the letterhead file).
- [DESIGN, owner 2026-12-20] Home's tools: room for more tools over time (a library, a document reader like LAILA's,
  letter writing), each switched on per organisation, as the Manage tools are now.
- [BUILT, features; People groups' counts still to come] Organisation profile: the organisation's name at the top of Home opens it (as one's own
  name opens My profile). Logo, full name in each language, mission, vision, founded, registration number, address
  and contacts, members by category ("General members 100, Volunteer members 50") and the other groups People keeps
  ("Volunteers 9", not members), and achievements (each a title, date and a line; those who manage the organisation
  add them). Edited by those who manage the organisation; seen by every member. The platform's own questions
  (asked when an organisation joins) stay with the platform admins, as now.
- [BUILT, features] Who a General Assembly is (owner, 2026-12-20, as agreed): a committee or team of "all members" may
  take only the members whose answers match (a category or any other question, as the members filter does); it keeps
  itself right as members join, leave or change answers, and its attendance, quorum and so its votes (only those marked
  present vote) count only them. No separate voting rights per category: not needed, never to be built.
- [DONE 2026-12-20, owner asked] The bot's updates of 17 and 18 December (security review, website forms, task notifications) are on
  MNS-TTS-Bot's features branch, tested (86 pass); Render deploys main. Moving them to main was refused by an automatic
  safety check on 2026-12-20; the owner may ask for it by name.
- [BUILT, features] Notice board: opening the organisation's notice board shows "Everything" (group notices too) by
  default; it should open on the organisation's own board. The other choices (each committee, everything) stay.
- [BUILT, features] Report cards: where a class's cards are released by those who run it, sharing a card must wait
  for the release (today it can be shared before).
- [BUILT, features] Signatures (letters too; signing on the screen with TalkBack's double tap and hold): a person holding a position (by access or in a committee or team) adds their
  signature from My profile, approved like a photo; documents made by those allowed to make them carry the signer's
  signature, name and position: certificates' signers, letters' signers, and report cards (the one who released them,
  their position and committee). The position and committee are the ones the work comes through (owner: a class manager through the
  Education committee signs report cards as "<name>, <position>, Education committee"), not every one they hold.
- [BUILT, features: first stage] The designer for every document (cards, certificates, letters, letterheads): words in six
  fonts (handwriting and script carried in the app), size, bold, italic, colour, lining up; lines, boxes, circles and
  pictures anywhere on the first page; dragged on the page or moved and sized with buttons in a list. Still to come:
  nothing (built 2026-12-20: freehand drawing; parts on the first, every, or every later page; the annual report as an
  official PDF with cover, contents with pages, numbered pages, its pages designed from Set up the report).
- [BUILT, features] Home's "Today": when nothing waits, leave the section out instead of "Nothing needs you now" (less on the
  screen; owner finds it crowded).

## 1. Safety and weak points
Built: a request is never paid twice (228); approved money is never deleted in real use, only cancelled (228);
notifications retried by Android's background work; money imported by anyone but finance set-up waits for approval
(after 0.1.244). Still open:
- [SETUP] App Check (Play Integrity): when published on Google Play.
- [DESIGN] Refuse an unregistered Google account before it is signed in; Google sign-in branding with a hosted
  privacy policy (needed for Google Play too).

## Agreed 2026-12-18: tools for members and committees (built on branch "features", in this order)
Owner: every tool universal, switchable per organisation, smart for everyone involved, never QR-only (always a way that
works with TalkBack), easy (no long lists of kinds), long-term designs. Less on money, more on useful tools.
- [BUILT, features] Today: one paragraph at the top of Home (meetings now and later today, what waits, new notices).
- [BUILT, features] Member card (owner, 2026-12-18): in My profile, the card in the organisation's colours and logo (name,
  member number where the organisation keeps one, since when, current or former), said as one line to screen readers,
  shared as a picture. Members: "Check a member card" by number (exactly) or name, each said in one line; a former
  member said so. QR not added yet (only an extra; needs a scanning library).
- [BUILT, features, 2026-12-19] Fees, for any organisation (owner: never only BVISM's way). The platform gives "Fees";
  permissions "Record fee payments" (also lists members) and "Set up fees" (includes recording). Fees: a name, an amount
  for each week, month or year, or once, a start date, for everyone or for chosen kinds of member (the member form's
  kind question, shown in the members list); stopped, never removed (what was owed before stays owed). Fees area: who
  is behind and by how much (or everyone), each member's card with their payments, Record a payment (works out the
  periods and the amount; optionally the same money into Finance as membership income, by Finance's own approval
  rules), a mistaken payment cancelled with why. Members see "My fees" in My details. Database rules and tests (5),
  screen tests (4), the period arithmetic (6 tests). Texts wait for the translator.
  Still to do: a reminder to those behind (with Notices); receipts as PDF.
- [BUILT, features, 2026-12-19] Clearing test entries now also clears tasks (with their timelines), fee payments, and
  responses' status. Checked against every collection the rules know: members' own private notes are theirs (nobody
  else may read or remove them); set-ups (designs, connections, fees) stay, as other set-ups do.
- [BUILT, features] Money levels: "See finance summaries" (a permission, given to a person, position or committee;
  included in See finance), so the levels are nothing, summaries, or everything. Those who approve money or set up
  finance publish a year's or an event's totals from its report, after seeing exactly what readers will read (event
  names come from typed labels); withdrawn from the summary itself; each with its history. Totals only: never entries,
  givers, payees or receipts (the rules take nothing else). Read in the reader's own language.
- [BUILT, features] Tasks, its own tool (a feature the platform turns on), as offices and ministries give work (owner,
  2026-12-18): to oneself; in a committee by everyone in it (default), its chairs, or chosen positions (committee
  setting "Who gives tasks here"; an all-members group starts with its chairs); to anyone with "Give tasks to anyone";
  "See and manage all tasks". Each one or together; priority; date. Receivers accept or say "This isn't mine" (reason),
  work, say stuck (reason), ask for more time (date and reason), submit as done (note or link); the giver approves,
  sends back (words), gives more time or keeps the date, changes, cancels (reason, kept). Timeline with comments.
  Chairs follow their committees' tasks. On-time record (server time of submitting) for the person and supervisors.
  On Home: the tool and "Waiting for you". Rules tests 243, app tests 689.
- [BUILT, features] Tasks joined to committees and meetings (one record): a committee's page has Tasks (its tasks, seen
  by its people and chairs, as a team's plan); a held meeting shows "Tasks from this meeting" live, "Make a decision a
  task" and "Give a task from this meeting"; its group's meetings list "Follow-up from meetings" (open tasks from
  meetings). Where Tasks is on, the record form no longer adds old-style follow-ups (those written before stay).
- [BUILT, features] Task notifications through the same helper server (mns-tts-bot, branch features, ngo_notify.py
  _task and _tasks_daily): given, changed, cancelled, answered, decided, comment; daily: due tomorrow, a day late (to
  the receiver and the giver), still late three days on (once to the committee's chairs). Tapping opens the task;
  Settings, Notifications has a Tasks part. Bot tests 85. NOTE: daily reminders need the hourly wake-up (GitHub
  schedule, paused by billing; see "move the wake-up to mns-public" below).
- [BUILT, features] Tasks completed (2026-12-18): Overview for those who supervise (late, due within a week, stuck,
  waiting for approval, asking for more time, people with open, late and on-time record; each a line with its count,
  opened for its list); a checklist (the giver's steps, ticked in each person's own part); repeating weekly, monthly or
  yearly (comes again one period later once finished for everyone); a quick date choice; each person said with their
  positions and open tasks when giving; "Send a reminder" (one a day at most, through the bot); Home's Waiting for you
  says your tasks due today or late; minutes list the tasks given at the meeting. Rules 244, app 695, bot 86.
- Later for tasks (ideas, not agreed yet): a task for a position that moves to the next holder at a handover; files
  attached; a task's time spent.
- [DONE] The hourly wake-up moved to naanumv/mns-public (owner, 2026-12-18: no new repository): ngo-tick.yml, hourly at
  minute 41, no permissions, the key the secret NGO_DAILY_SECRET (added by the owner). Run once by hand: answered 202
  (started). bot-tick.yml disabled and removed from the private repository. Note: GitHub pauses schedules in a public
  repository after 60 days without a commit; each app build publishes update.json there, which keeps it alive.
- [BUILT, features] Document designs (owner, 2026-12-18, like Ristora's bill designer): the organisation's look in the
  Menu (logo, main and accent colours by name or code, font, letterhead, footer; a main colour too light for paper is
  said and printed black). Reference letters: designed by those who set up members (layout Classic, Modern or Simple;
  logo, places to sign, footer shown or not); an issued letter opens as a picture of its page, shared as PDF or saved
  as Word, and keeps the look and design it was issued with. Report cards: each class's design from the class's
  settings (layout; logo, place, grade, attendance, each test's mark, footer), used for every other class one looks
  after or those chosen; a released card keeps the design and look it was released with. Every design page is live:
  each choice saved at once, only what changed, seen at once on colleagues' phones; typed words saved a moment after
  typing stops; no Save button. One painter draws every document (DocumentPdf); the page picture on the screen is the
  same drawing, said in words to screen readers. Rules 247, app 704 (+ the translations waiting).
- [BUILT, features] The annual report written live (owner, 2026-12-18: "if it is better, the best way"): a section's words
  save a moment after typing stops, and colleagues see them at once; a colleague's words come in while one is not
  typing. Saved only if nobody changed the section meanwhile: otherwise both are shown to put together, never saved
  over. Done is saved at once. One history entry per visit. No Save button. Tests: LiveReportWritingTest.
- [BUILT, features] Certificates (agreed 2026-12-18): finished a course, took part, organised or helped, won a place,
  service, or something else; the title and words filled in from what it is for (from the person's record, or the
  class), changed freely. Given from a member's service record by those with "Give certificates" (new permission,
  Members), and by a class's keepers to its students (one, or every student without one, together); each kept with
  the person's record in People. Numbered 2026/1, 2026/2...; kept as given with its signers, design and look; only
  cancelled, with the reason. "How certificates look" (live: layout, logo, signatures, footer, who signs). Menu,
  Certificates, for every member: my certificates, and "Check a certificate" by its number (real, cancelled, or none).
  Clearing tests clears certificates and their numbers. Rules 251, app 713.
- [BUILT, features] Certificates by kind and with standard words (owner, 2026-12-18): one permission per kind (courses,
  taking part, appreciation, places won, service, other) given to a person, position or committee, plus "Set up
  certificates" (standard words, look, signers); a class's keepers give its students certificates of completion without
  one. Each kind's standard professional words with blanks ({about}, {dates}, {venue}, {role}, {place}, {grade}; a
  part in [square brackets] left out when its blank is empty), written live by the organisation or the app's own; each
  person's blanks filled for them (a student's grade and place); the giver may change the words; "It will read" shown
  before giving. An activity gives certificates to those who took part (members and people, without one yet).
- Later for certificates: a public page to check one from outside the app (needs Firebase Hosting, [SETUP]).
- [DONE] Self-review of everything built after the audit (docs/SECURITY_REVIEW.md, last section): one weakness fixed
  (certificates enumerable by number with emails), limits made safe; for the auditor to see with the release.
- [BUILT, features] Platform admin redesigned (owner, 2026-12-18: modern, sectioned, live): home in sections (waiting for
  your answer, organisations, joining the platform, keeping it safe); organisations under Open and Paused; an
  organisation's page in sections with its features as tick boxes saved at once (one feature at a time, so two admins
  never undo each other; no Save); the platform's own questions on the request form (any type, required, shown after
  an answer, choices), answered by the one asking and shown with the request. Signers are NOT asked at registration
  (owner: the organisation sets its positions after it gets access).
- Smart nudges ("3 committee members haven't replied", "last week's meeting isn't recorded").
- Library: links to what already exists (annual reports, constitution, recordings), never copies; past annual reports
  imported from the Word files (2020-2025 in the project).
- Timeline and reference letters (one event or all), official: letterhead, number, signature.
- Document reader (from LAILA) inside the app.
- Events: "I'm going" as a headcount only; attendance only by the organiser (ticking names, or bringing in a sign-in
  sheet from Google Forms, Microsoft Forms, Excel or a list, names matched to members, unknown ones asked).
- [BUILT, features, 2026-12-19] Notice kinds: Announcement, Form (applying, survey, poll), Class opening; each committee
  ticks the kinds it posts in its notice settings (none chosen: all); the form follows (only class openings: responses
  always asked, classes offered), and the database rules refuse other kinds. Quizzes join when Quizzes are built.
  On the board too (owner, 2026-12-19): besides "Post notices" (every kind), "Post announcements", "Post forms" and
  "Post class openings" are given one by one, to a person, a position or a committee; they post that kind only and
  manage their own (its readers and responses too).
- [BUILT, features, 2026-12-19] From the board, a new notice goes to everyone or only to chosen committees, teams or
  groups; a kind of member is a group that fills itself from members' answers. Kept with the first group, copied to
  the others; the one who sent it follows and manages it from the board. Rules and tests.
- [BUILT, features, 2026-12-19] Form answers get a status (received, being handled, done) and a handler: on a response,
  "Where it stands" with Status and "I will handle it" (marking it handled when nobody handles it yet makes you the
  handler); the list says each one's status and the counts; the person who sent it sees where it stands. Kept apart
  from the response (responses/{email}/handling/status), so the sender cannot change it. Rules and tests; texts wait
  for the translator.
- Quizzes: a question bank written ahead, posted on a schedule (e.g. one a day for 30 days), results released by the quiz
  committee; reuses the class question builder behind the scenes only.
- Annual report "Publish to members": a link on the board, read or listened to in the app, Word download (Faruma).
- Messages: sent by those given permission, to a group, filtered members or named people; a notification, kept in
  Messages; replies only to the sender.
- [BUILT, features] My profile (was My details; your name at the top of Home opens it) with My skills: chosen as one
  types from a short common list and those others added (one spelling), "I can teach this" per skill, at most 20, no
  approval. Found by skill (those who can teach first) in Members by those who see or change members' details, and from
  the Menu by every member where those who set up members allow it.
- [BUILT, features] Photo on My profile: taken or chosen, made square and small on the phone (kept in the database, no
  paid file storage), shown first, then sent for approval like other changes (the approver sees it) or put at once where
  the organisation turns approval off; the organisation's photo rules shown before; removing one's own at any time.
  Seen by the member and those who see the members list (on the member's page). Set up members: photos on or off,
  approval, rules. Clearing test members now also clears skills and photos.
- Next: the rest of the agreed list in order; the member card last.
- Volunteers, fees: off by default, ready for any organisation.
- Later: reports and notices as sound files; speak instead of type; Dhivehi to English (AI services, owner to decide).
  Dropped: birthday greetings.
Texts waiting for the translator (sent together before the January build): today_heading, today_live, today_meets_at,
today_meets, today_notices, today_nothing; my_details_heading (now "My profile"), choice_add_typed, my_skills_heading,
my_skills_none, my_skills_add, my_skills_most, skill_can_teach, skill_teaches, skill_add_this, skill_remove, skill_saved,
skills_find, skills_find_help, skills_found_none, skills_teach_only, skills_open_to_all, skills_open_to_all_help, and the
22 common skills skill_braille ... skill_counselling; photo_of, photo_new_of, photo_yours, photo_word, photo_new, every
my_photo_*, setup_photos_heading, setup_photos_title, setup_photos_description, setup_photo_approval_title,
setup_photo_approval_description, setup_photo_rules, setup_photo_rules_help, setup_photo_rules_save, history_photo_approved,
history_detail_photos_on, history_detail_photos_off, history_detail_photo_approval_on, history_detail_photo_approval_off,
history_detail_photo_rules; perm_finance_summary_title, perm_finance_summary_description, every finance_summaries_* and
finance_summary_*, history_finance_summary_published, history_finance_summary_withdrawn; menu_not_on_home, menu_more_heading, and
every tasks_* (and plurals tasks_gave, tasks_late, tasks_mine, tasks_to_answer, tasks_to_check, tasks_waiting),
feature_tasks, feature_tasks_description, group_part_tasks, group_task_givers, group_task_givers_everyone,
group_task_giver_places, group_task_givers_help, perm_area_tasks, perm_tasks_give_title, perm_tasks_give_description,
perm_tasks_all_title, perm_tasks_all_description, tasks_of_group, follow_ups_are_tasks, meeting_task_which_decision,
meeting_task_choose, meeting_task_from_decision, meeting_task_give, plurals meeting_tasks and follow_up_tasks, every
choose_event_givers, notify_task_* (with notify_task_reminded), notify_part_tasks, notify_part_tasks_about, tasks_overview*, tasks_none_short,
tasks_on_time_of, tasks_ticked, tasks_reminded, tasks_remind, tasks_step_reminded, tasks_steps*, tasks_step_ticked,
tasks_quick_*, tasks_repeat*, tasks_repeats_*, tasks_due_waiting_detail, plurals tasks_open_count and tasks_due_waiting;
design_* (every one), colour_* (every one), letter_look_from_org, letter_share_pdf, letter_save_word,
class_card_design_* (every one), class_card_sample_student, class_card_sample_test, class_card_sample_grade, plurals
class_card_design_use_all and class_card_design_use_chosen. reports_saved_as_written; every member_card_* and member_check_*; platform_section_*, platform_org_about_heading, platform_questions_*, platform_question_add,
org_request_more_heading, plurals platform_questions_count, platform_orgs_open, platform_orgs_paused; removed
platform_org_features_change; every certificate_* (the templates' blanks in curly brackets, like {about}, stay in English, and parts in square
brackets stay in square brackets) and certificates_*, perm_area_certificates, every perm_cert_*, plurals
activity_certificates_give and activity_people_count, tests_piece_member_certificates, class_certificate_give, plurals certificates_given,
class_certificates_give_all, tests_count_certificates; report_section_changed_meanwhile CHANGED in
English (now ends "Put them together in yours; they are saved once you do."). Removed (no longer used): letter_look_saved,
letter_look_heading, letter_look_heading_help, letter_save_again;
and home_arrange_about CHANGED in English (now says a hidden tool stays in the Menu under "Not on Home"): its Dhivehi needs
the same sentence added.

## 2. For every member (the daily side of the app)
General members (300-500 people) use the app, not only the board.
- [DESIGN] My membership: number, joined, category, a digital card, fees paid with receipts.
- [DESIGN] Membership fees with renewal reminders.
- [DESIGN] Events: sign up, who is going, reminders, check-in from one's own phone (code or link).
- [DESIGN] Ask the organisation: help, a reference letter, a document, a white cane; routed to the right person,
  followed until answered.
- [DESIGN] Volunteer: offer help, choose a role, hours recorded.
- [DESIGN] Have your say: surveys, polls, suggestions answered and shown back.
- [DESIGN] The general meeting in the app: agenda, the report read aloud, voting for those who cannot attend; member
  categories with their rights (volunteers without voting).
- [DESIGN] A library: constitution, past reports, recordings.
- [DESIGN] Today: what needs this person now, as one spoken summary, optionally sent each morning on Telegram.
- [DESIGN] Quizzes (the organisation's quiz committee, Roadha quiz): questions, rounds, scores; the class question
  builder already exists to start from.
- [DESIGN] Tasks the executive committee gives members, with reminders.
- [DESIGN] What members see of the finance: nothing, published reports only, or a live summary (a setting).
- [DESIGN] A member's timeline and letters: reference letter for one event or all, statement of what was paid to them.
- [DESIGN] Notices to members matching conditions ("members of a kind" as an audience).
- [DESIGN] Messages to all members or a group.

## 3. Policies and documents
- [AGREED] Comments on a group's own rules (the organisation's policies have them since 2026-12-13); being told by a
  notification when a policy is opened for one's comments (with the notifications move).
- [AGREED] Policies: references in the text open their part; definitions explained where used; a part's earlier
  wording (history per part). Search inside a page is built (0.1.244).
- [DESIGN] Letters and proposals with the organisation's letterhead and signatures.
- [DESIGN] A policy's draft and the annual report as places to share into; a photo or PDF shared to an activity or
  person; a contact card to People.

## 4. Classes
- [AGREED] Prizes from the class's budget; certificates; a classes section in the annual report.
- [AGREED] A notice's responses joining several or every class (owner: open it; whether each picks one or several to
  agree).
- [DESIGN] Hifz marking on the Quran text itself, if teachers ask.

## 5. Committees, meetings, notices
- [AGREED] Clashes when planning a meeting: "Everyone is free then" or who is busy; "Find a time that suits everyone".
- [AGREED] The full story of a decision (budget, payments, activity that followed).
- [AGREED] Decisions become tasks only when someone must act (who, by when, reminders).
- [AGREED] Day-after reminder of a meeting waiting to be recorded.
- [AGREED] A hidden group (only its people, monitors and set-up see it).
- [AGREED] Meetings' guests and people named in notices and notes as real People records (never typed names).
- [AGREED] A response carries the name from the person's record; details filled from the record for anyone in People
  (not only members).

## 6. Finance
- [AGREED] A place for money spent (location tag) with filters; the entries list filtering by label.
- [AGREED] Set up finance: undoing an import (allowed, how long); "Every payment belongs to a budget" from a year;
  "Make it a budget" at import and on Budgets.
- [AGREED] Fix problem rows inside the finance import; a member's page showing money paid to or received from them.
- [AGREED] A budget change linked to its meeting decision.
- [DESIGN] Receipts shared from the bank app (amount, date, reference read on the phone).
- [DESIGN] Donors and thank-you letters; donor reports in the donor's format; finance report for one donor or period.
- [DESIGN] Finance safety checks: the same receipt twice, a fee overdue.
- [DESIGN] Things the organisation owns or was given (stock, who holds what, giver's conditions, handovers), linked to
  the payment that bought them; white canes given from stock.

## 7. Annual report and activities
- [AGREED] Annual report money "by budget" split by labels.
- [DESIGN] Annual report in one press with a written narrative (AI); read aloud into an audio file for the AGM.
- [DESIGN] Activities planned ahead with their days and members going (counts in clashes).

## 8. The foundation and other doors (FOUNDATION.md, agreed direction, step by step)
- [AGREED] 1. A shared core (Kotlin Multiplatform): one copy of the app's logic; the bot's Python copy removed.
- [SETUP] 2. A central server and each organisation's own connections (where it runs: to compare and agree).
- [SETUP] Notifications by Firebase Cloud Functions: the owner sets up Firebase's paid plan first, then the code moves.
- [SETUP] Public links and web pages for notices (Firebase Hosting), App Links.
- [SETUP] 3. Each organisation's own Telegram bot: link one's Telegram with a code; excuses, attendance, meeting
  attendance, polls, notices to group chats, money entries, lesson notes, reply-to-record, send as email, receipt
  photo to a draft expense; Telegram Mini App.
- [SETUP] 4. Email from the organisation's own domain (Resend), sending as "Event committee".
- [SETUP] 5. Write with AI (notices, decisions, lessons) and speech (DhivehiGPT speech; AI writing through the
  service's website with its agreement); speak a record; email to record.
- [SETUP] 6. iOS and Windows apps from the same core.
- [DESIGN] Connections and plugins for an organisation's IT people (like Word add-ins, Claude connectors).
- [DESIGN] Wording fixed without a build: Dhivehi texts changed in the app for platform admins.
- [DESIGN] Offline like Telegram: the last copy shown with "Waiting for internet".
- [DESIGN] Own database per organisation (option, later).
- [DESIGN] Video calls in the app (services compared first).

## Future, not agreed yet (owner, 2026-12-18)
- Rides for events (need a ride / can give a ride, matched by area; organiser sees who is still without one).
- Equipment lending (who has what, since when, due back, reminders).

## 9. Other apps (from ideas-for-later)
- MNS screen reader; MNS TTS offline Dhivehi voice and voice choices.

## Blocked now (2026-12-16)
- GitHub has stopped running every job: "recent account payments have failed or your spending limit needs to be increased".
  No builds and no checks until the monthly reset (1 January; the owner waits for it). Timed reminders work again
  since 2026-12-18: the wake-up runs from the public mns-public, where it is free.
- Work saved on next-build but not checked yet: one notices list in posting order, long texts grow, recitation across surahs.
- Translation round 10 sent; build after the corrections are in.

## Security review (2026-12-17) — see docs/SECURITY_REVIEW.md and docs/RELEASE_PLAN.md
- Rounds 1–4 and the developer's self-audit corrected on branch security-review (ngo-manager and mns-tts-bot), tested:
  rules 227 + maintenance 2, backup test, app 660, server 81. Audit closed 2026-12-18: conditional release approval.
- Release checklist (in order): GitHub billing (owner); backup identity set up; production backup made and verified;
  signed APK built and checked; real-phone test with TalkBack and Jieshuo+; controlled deployment (RELEASE_PLAN.md).
- After release (auditor): App Check in monitoring mode, API key restrictions, signing key storage, monitoring, MASVS.
- Backup: owner agreed (2026-12-18). Set up with him, one step at a time, once GitHub billing is fixed: Workload
  Identity Federation and the read-only robot (variables GCP_WORKLOAD_PROVIDER, GCP_BACKUP_ACCOUNT), the secret
  BACKUP_PASSPHRASE, then a weekly run.
- [SETUP] Secret votes counted by a server (Cloud Functions), then offered again (the texts live_vote_how,
  live_vote_secret_help wait for it); with it, notifications from Cloud Functions (instant, no sleeping server).
  Needs the owner's agreement to Firebase's pay-as-you-go plan (Blaze; a card; a free monthly amount).
- Only after the auditor agrees: merge security-review into next-build, build, then release as RELEASE_PLAN.md says
  (maintenance rules, backup, new rules, important update, checks on a real phone, then the server branch).
- [BUILT, features] Annual report finance compared with BVISM's 2025 report (2026-12-18): same shape (money received
  by kind with givers and totals, money spent by budget or label with kinds and totals, then received, spent and the
  balance). One gap fixed: money received "each event, with each giver named under it" (BVISM's event sponsorships).
  Presentation only: no amount is counted differently.
- The owner fixes GitHub billing (the auditor: keep the repository private).

- [NOTE 2026-12-20, owner tested] Bot not waking: Telegram's getWebhookInfo showed "429 Too Many Requests" from the bot's address
  at 10:35; the bot's code never answers 429, so Render's free plan turned the wake-up away. Telegram retries and the
  bot answers late. Fix to agree with the owner (rule 11): a host that does not sleep, or Render's paid plan.
- [BUILT, features] Report cards: students save theirs on the phone; teachers copy a card as readable text for a message.
