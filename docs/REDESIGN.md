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
