# Redesign (approved in principle, 2026-12-20)

Design page: https://claude.ai/artifact/3DREmiAJSXEf2YmsftgLWy (round 2, 19 screens). Independent review of round 2:
8.8/10, "approved in principle, staged implementation on a separate branch, signed test APKs for real-device review".
Branch: `redesign` (from `features`). Each stage: tests pass, a signed test download (publish.yml test_only), owner and
reviewer test on real phones (TalkBack and Jieshuo separately), then merged. Nothing goes to users until approved.

## Rules for every stage (from both reviews)
- Every existing feature, setting, permission, rule, translation and piece of data stays. Database rules change only
  in a separately reviewed functional change.
- One look built from the shared rows (ClassicList) and theme, so every screen changes together.
- Grids adapt: columns by available width and the text size; nothing cut off; long Dhivehi names wrap.
- TalkBack/Jieshuo: headings stay headings, one item per tile or row, decorative icons silent, focus returns.
- Both languages equal; new texts go to the translator before a build.
- No heavy effects or new libraries.

## Stages
1. Navigation and Home: bottom bar Home, Tools, Inbox, Me (side bar on wide screens); Home: compact header with the
   organisation's logo, one-line profile, "Needs you today" (only the person's own), tools as tiles (columns by width
   and text size, Arrange keeps today's choices, no fixed limit); Tools page grouped by purpose; Inbox (what waits
   for you, new notices; empty and error states); Me with settings grouped: Appearance, Accessibility,
   Notifications, Home and navigation, Language, Account and security, Organisation settings, About and support;
   a platform-only admin opens on the platform dashboard. Back at the top of pages.
2. Settings: organisation settings grouped (Organisation, People and access, Work, Records and history; dangerous
   actions in their own Danger zone); settings search limited to what the person may change.
3. Finance: overview (approved balances apart from pending), entries with filters and dates, entry form keeping every
   field (lines, categories, contacts, references, attachments, transfers), projected budget labelled as projected.
4. Members and access: directory, profile (privacy respected), card (expiry only when used); permissions grouped
   with direct, inherited and effective access shown, and an accurate before-save summary.
5. Classes and results; certificate completion rules as their own functional change (tests and database rules).
6. Designer: the same capabilities by sight and step by step, including typed exact position and size, layers,
   undo and redo.
7. Committees, meetings, activities, notices, reports, long forms (after their round 3 designs).

## Round 3 designs (alongside stage 1)
Committees, a meeting, activities, notice board, report preview, a long form, Inbox states, dark and Dhivehi versions
of the new screens, a narrow large-font example, tablet two-pane layouts (members, finance, settings, designer).

## Progress
- 2026-12-20, stage 1 built on `redesign` (781 tests pass; waiting for round 18 texts, then a test download):
  MainFrame (Home, Tools, Inbox, Me; rail from 600 dp), Home dashboard (ClassicRow.Tiles: columns by width and text size,
  one column from 1.75x), ToolsPage, InboxPage, MePage (Appearance apart from Accessibility; Danger zone apart),
  SettingsScreen(part), platform-only admins open on the platform. Not yet: back at the top of tool pages, the
  organisation's logo on Home, Thaana font trials.
- Also on `redesign`: signatures waiting shown in what waits (approvers) and notified (bot event "signature", bot
  0b8df83: signature_waiting to approvers, signature_approved to its owner); report card words copied as sentences;
  "Classes attended" instead of a second "Attendance"; a warning before releasing cards without an approved signature.
- 2026-12-20: round 18 texts in; Back at the top of every ClassicPage (row id "back"); the organisation's logo on Home.
  Test build 255 (branch redesign, signed, 781 tests): https://github.com/naanumv/mns-public/releases/download/ngo-test-255/NGO-Manager-0.1.255.apk
  (users still on 246). Thaana: the app uses the phone's Thaana font; no font change made.
- 2026-12-20, certificates only for students who completed the course (each class chooses: classes attended at least,
  exams that must be sat, pass mark; marks not released count as not yet known; certificates already given stay);
  checked in the app only (the database cannot work out attendance and totals itself). Academic calendar entries ask
  "Who it is for": Everyone, or only some classes. Texts: round 19.
- 2026-12-21, stages 2 to 6 built on `redesign` (802 tests; waiting for rounds 19 and 20, then a test download):
  - Stage 2: Organisation settings is one page opened from Me (groups Organisation, People and access, Records and
    history, Danger zone apart), only what the person may change, focus returning to the row a page was opened from;
    Me and that page can be searched (Find in this page). Me: Organisation settings with Switch organisation.
  - Stage 3: Finance's first page in parts under headings (Needs attention, Record money, Accounts, Entries and
    reports, Contacts, importing and setting up); the balance counts approved entries, and what it would be once the
    waiting ones are approved is its own line. Fixed: back from This year now returns to its button. No projected
    budget exists in the app yet, so nothing is labelled projected.
  - Stage 4: a person's access says what they can do in all and where it comes from (position, committees and
    teams, personally); before saving, a person's or a position's page says what saving gives and takes away.
  - Stage 5: a class's page has its buttons under four headings (Attendance and marks, Results and lessons,
    Students, Managing the class).
  - Stage 6: the designer has Undo and Redo (30 steps), layers (Bring forward, Send backward, "Layer 2 of 5"), and
    positions and sizes typed exactly (the 5-point buttons stay).
  - Stage 7 waits for its round 3 designs (committees, meetings, activities, notices, reports, long forms).
- 2026-12-21: rounds 19 and 20 in; test build 258 (stages 1-6, all tests passed on GitHub):
  https://github.com/naanumv/mns-public/releases/download/ngo-test-258/NGO-Manager-0.1.258.apk (users still on 246).
  Reviewer approved stages 2-6 for real-device testing (not release). Since then: the budget before a payment (planned,
  spent approved, this payment, waiting payments apart); a position's change previewed per person through
  Roles.updates (the save's own calculation); pictures of the built screens (shots/ScreenshotsTest, build/screenshots).
  Round 21 (8 texts) with the translator. Certificate eligibility by a server: options given to the reviewer (Cloud
  Functions needs the pay-as-you-go plan; the bot; or the app as now); the owner decides. Next: round 3 designs.
- 2026-12-21, after the reviewer's visual review of 258 (7/10): row pictures and arrows had lost their colours (a
  `compoundDrawableTintList = null` cleared them; black in every theme) - fixed, RowPictureContrastTest; meaningful
  coloured icons for tools and settings (ClassicRow.Item.accent, SettingColour); Home: logo, profile card, Find in
  this page, compact notifications offer (ClassicRow.QUIET), equal tile heights (EvenLine); Finance: figures cards
  (ClassicRow.Figures), recording tiles, newest entries; previews against the live record; DhivehiRuntimeTextsTest
  (found activity_people_count plural never translated; TranslationsTest now counts a plural apart from a text of
  the same name). Round 22 with the translator. Arrange stays in Me only (owner's decision).
  Planned, not done: the database refusing a certificate written without its history entry (as for money); only
  after users have left 246, which writes certificates without an auditId.
- 2026-12-21, after the reviewer's third review (8.1/10): money entry rows (ClassicRow.Money, entryRow), search box
  look (FindBar), save-time conflict checks in a transaction for a person's access and positions (Conflicts,
  AccessEntry.version = auditId; the page reopens with the stored version), someone else's change said at the top,
  whole dialog titles (Dialogs.WholeTitle), ToolTextsTest. Open: design rules written down (with round 3), budget
  pages and reports as money rows, conflict check for committee and team membership, certificate history rule
  (after 246), phone evidence. Round 23 (2 texts) with the translator, then build.
- 2026-12-21, the reviewer's real-device review of 259 (owner's 30-minute recording; 7.8/10):
  Fixed: lists drew outside their place (Compose's view holders do not clip; a list's stretch at its ends covered
  headings, search boxes and buttons) - clipToBounds and the holder clips, ListStaysInItsPlaceTest; search on Home,
  Me and settings filters live (filterRows), a found tile takes focus (findIn by tile), the keyboard closes; the
  profile card opens Me for a sign-in with no member record (BVISM's owner sign-in).
  Explained: the rejected entry removed in the recording was in the trying period (no settings/live yet), when the
  app and the rules allow removing any entry; after real use starts only waiting or sent-back entries can be removed
  (rules: finance delete). The removal stays in the history.
  Next, in this order: (1) the design rules written down (docs/DESIGN_SYSTEM.md) and applied; (2) entry details as a
  structured page; (3) People with access as short rows with a details page; (4) member card: title clipped in the
  header, long names and Dhivehi, test the shared image, sensitive fields off by default with a privacy check;
  (5) action hierarchy (primary, secondary, row, destructive), loading and empty states; (6) notice response form
  without the repeated question; (7) member export as steps; (8) short organisation name on Home; (9) conflict check
  for committee and team membership; then round 3 designs.
