# NGO Manager design rules

Written 2026-12-21, after the independent reviewer's real-device reviews of builds 259 and 260. Every new screen follows
these rules, and every screen that is changed is brought up to them. The aim is one app that is equally good for
sighted, blind and low-vision people: beautiful, independently usable with TalkBack and Jieshuo+, and comfortable at
the largest text. Each rule says why.

## 1. Principles

1. **One app for everyone.** There is no "accessible version". Every visual choice has an equal for screen readers,
   and every screen-reader choice has a visual equal.
2. **The best screen is the standard.** Finance's first page (balance card, figures, tiles, money rows) is the
   reference. A screen that looks like a plain list of full-width buttons is not finished.
3. **Different screens, different shapes.** A dashboard, a settings page, a record and a form each use the row types
   that fit them (section 5), not one card list for all.
4. **Never smaller, never hidden.** Large text and narrow screens are handled by reflowing (side by side becomes one
   under another), never by shrinking text, cutting words or hiding content.
5. **Said and seen match.** What a screen reader says is what the eye sees, in the same order; extra spoken detail is
   a choice the person makes (Accessibility settings), not a surprise.

## 2. Colour

- **Theme colours only**, from Material 3's scheme in `ui/theme` (light, dark, and both high-contrast). No colour is
  written into a screen, except the named meaning colours below.
- **Meaning colours** (each with its own lighter tint in the dark theme, made in one place):
  - Tools: `toolAccent(id)` in `MainSections.kt`. Settings: `SettingColour`. Money: `MONEY_IN_COLOUR` (green),
    `MONEY_OUT_COLOUR` (red), `MONEY_MOVED_COLOUR` (blue), in `ClassicList.kt`.
  - States: `Tones.good`, `Tones.warn`, `error`, with their backgrounds.
- **Never by colour alone.** A state is always also in words ("Waiting for approval"), an amount always has its sign.
- **Contrast:** text at least 4.5:1, pictures and borders that carry meaning at least 3:1, in both themes and for every
  meaning colour (`RowPictureContrastTest`). High contrast replaces tints with the text colour and thicker borders.

## 3. Text

- Material 3 type scale (`ui/theme/Theme.kt`): `headlineSmall` page headings, `titleMedium` (semi-bold) section titles
  and row names, `bodyLarge` reading text and row details, `bodyMedium` secondary lines. Rows drawn as Android views
  use 15-16 sp for names and 14 sp for secondary lines, times the app's text size.
- Every size follows the phone's text size and the app's own (Settings, Appearance), up to 2x.
- Headings are short. A page about one thing says what it is ("Edit organisation profile"), not the full name again;
  the name is on the page before.
- Plain words, no technical terms; Dhivehi written naturally (project rule 10).

## 4. Space and shape

- Spacing steps: 4, 8, 12, 16, 24 dp. Page sides 16 dp; between rows in a card none (a divider); between cards 8-12 dp.
- Corners: 12 dp small controls (chips, fields), 16-20 dp cards and figures, 26-28 dp the search box and pill buttons.
- Touch targets: at least 48 dp both ways; list rows at least 56-64 dp.
- Elevation is not used for meaning; cards are set apart by colour and a thin outline.

## 5. Row types (the shared list, `ClassicList.kt`)

Choose by what the row is, not by habit:

| Type | For | Spoken as |
|---|---|---|
| `Heading` | a group's name | a heading (screen readers jump between them) |
| `Item` | something that opens a page (a tool, a setting, a person) | name, detail, then what a tap does |
| `Toggle` | an option that changes at once | its name, on or off |
| `Choice` | a value chosen from a list | its name and the value chosen |
| `Action` | a command: FILLED for the page's main one (at most one), OUTLINED for others, QUIET for "Not now", DANGER for what cannot be undone | a button |
| `Tiles` | a few equal choices that need to be seen at a glance (Home's tools, Finance's Record money) | each tile a button; its description too when chosen in Accessibility |
| `Figures` | key numbers (a balance, totals) | one item: label, value, note |
| `Money` | a money entry in a list | one item: the entry's sentence |
| `Chips` | small actions that belong to the line above (Call, Write, Open) | each a button |
| `Line` | reading text and short facts | the text |

- Do not put several full-width buttons in a row for things of different kinds. Group them under a heading by purpose,
  make the main one FILLED, and the rest OUTLINED, or use Tiles or Chips.
- Settings: a row that opens a page has an arrow; an option that changes at once is a Toggle; a command is a button;
  what cannot be undone is in a Danger zone, red, and asks again.

## 6. Pages

- Back is at the top of every page, in the same place (`BackAtTop`).
- The top part (heading, status) scrolls on its own when long, up to 40% of the screen. What must stay in view while
  typing (a page's search) is **pinned** right above the list, never inside the scrolling top (`PageFrame.pinned`;
  `SearchStaysInViewTest`).
- The list is drawn only inside its own place (`ListStaysInItsPlaceTest`).
- Search: a box that looks like one, with a magnifying glass. On lists to choose from (Home, Me, settings) it filters as
  you type and Done goes to the first; on pages to read (notices, notes, policies) it finds with Next and Previous.
- Notices about someone else's change, and problems that stop a save, are said at the top, under the heading.

## 7. States

- **Loading:** a progress indicator with what is being loaded, said once to screen readers; never an empty page with a
  single line (to be brought up to this: the organisations list after sign-in).
- **Empty:** says what would be here and offers the first step ("No entries yet. Record money in").
- **Error:** says what happened in plain words and what to do; offers trying again where it helps.
- **Confirmation before what cannot be undone:** Android's dialog, the title whole at any text size (`Dialogs`), the
  safe choice (Cancel) always there.
- **Saved / done:** said once, politely, where the person is; focus is not moved away from where they were.

## 8. Focus and reading order

- One item per meaningful thing; parts of a card are not separate stops unless each can be acted on.
- Coming back from a page puts focus on the row it was opened from.
- Typing never moves focus away from the box; results are said as a count.
- Reading order equals visual order, in both English and Dhivehi (mirrored layouts for Dhivehi).

## 9. Dhivehi and other languages

- Every text exists in both languages before a build (`TranslationsTest`); every text and plural is also filled in
  Dhivehi as the app fills it (`DhivehiRuntimeTextsTest`).
- Layouts mirror for Dhivehi; pictures that point a way are marked `autoMirrored`.
- Things the organisation writes (its name, a form's questions) can be written in each language it uses, so nobody
  types the same thing twice by guessing (to be built: section 11).

## 10. Evidence for every screen changed

Before a build is sent for review: pictures from `shots.ScreenshotsTest` in light and dark, English and Dhivehi, normal
and 200% text, and with the keyboard's room where there is typing; the full test run; a list of what is still open.
After it: the owner's real-phone recording with TalkBack and Jieshuo+.

## 11. Open, in order

Done 2026-12-21: entry details as an amount card and labelled facts (build 262); People with access as short rows
(after 262). Done after 264 (waiting for translations, then one build):
- Me says a person's access in one short line, every permission on asking; permission groups show an arrow that
  turns when open.
- Member card: up to 8 answers; the words get smaller, then two columns, then the card grows taller (never past a
  square); band across the top or down the side; sensitive answers never on it; the designer says whether everything
  fits; sharing a card with private answers asks first; the exported picture is tested in both layouts.
- States: waiting lines have a "pending" sign, empty lines an "inbox" sign (all 144 of them); a refused action says
  who can give the permission.
- Member export in four steps (Who, What information, The file, Check and export) with private columns said before
  the one Export button.
- Separator lines in notes and policies are a thin line, not an entry with an arrow.
- Organisation profile: its name in each language and a short name for Home (rules changed, with tests).
- Committees and teams: saving checks nobody changed the group, or the access of someone it reaches, meanwhile.
- A class's page: its parts as entries with pictures, not pill buttons.
- Contact buttons: a long email wraps at "@" and "."; Find on every page with 12 or more lines.
- Updates: Android's own installer screen with the file (as Telegram does); the button shows the download's progress.

Rule (owner, 2026-12-21): every screen is live. Lists and reading pages already follow the database as it changes. A
form being filled in follows it too: someone else's change is taken in at once when nothing was changed here,
otherwise it is said at once with "Show their version". One way for every form: ui/LiveForm.kt (rememberLiveForm;
tests LiveFormTest and someoneElsesChange_reachesTheOpenGroupPageAtOnce); the save's own check stays as the last
safety. Done: committees and teams, meeting plans and minutes, notes, notices, member details. Still to do: access,
positions, members set-up, finance set-up and bank roles, class set-up, sessions, tests, changes, excuses and
calendar, annual report, people, connections, activities.

Done after the reviewer's review of 266 (21 December, evening), waiting for rounds 28 and 29, then one build:
- One search per page: a page with its own search never also offers Find (12 pages).
- A success notice leaves the top of the page after 8 seconds (problems and waiting stay) (PassingNoticeTest).
- Me: permissions by area, one labelled line each, on asking.
- Home: a long organisation name with no short name is shown smaller, never cut.
- Member card: never below 32 points; grows taller (to a square) before two columns; answers never cut with "…";
  the band fits a two-line organisation name; tested with long names, long addresses and Thaana.
- Classes: "1 hour" and "1.5 hours" said rightly in timetable and term summaries.
- New committees and classes: the unsaved line says "Add", as the button does.
- Meetings: an agenda item's own typed number is not shown twice ("2. 1."); a meeting over by the clock today leaves
  Coming up and waits to be recorded.
- Activities: report, import, export and set-up as one compact row of small buttons; the list comes sooner.
- Clear test entries: classes made for testing chosen one by one.
Still to do from that review: class dashboards by role and the role review; class creation as sections with a
summary; lesson editor (drafts, preview); committee dashboard and settings sections; people picker; meetings round 3;
activity form grouping; keep unfinished typing when viewing another's version; remaining live forms; one student's
test records in a real class; the per-screen inventory columns (themes, languages, sizes, screen readers).

Still open: the notice response form's "question twice" could not be reproduced from the code or a picture (the
reviewer is asked for the screen where it showed);

8. Round 3 designs (meetings, committees, activities, notices, tasks, reports, calendar, Inbox, tablets).

## 12. Every screen, not only the reviewed ones

The app has 285 screens in 20 areas, each listed in docs/SCREENS.md with its status (made from the code, 2026-12-21:
finance 52, classes 48, members 34, meetings 18, home 17, reports 17, activities 14, people 14, access 13, policies 12,
tasks 7, notes 7, notices 7, shared 5, certificates 5, fees 5, welcome 4, platform 3, documents 2, account 1; an earlier
count of "about 250" was by hand and wrong). Fewer than 40 have been seen by the reviewer.
Each area is brought up to these rules in turn, with its pictures (section 10) before review: after the open items
above, area by area in this order: members, classes, meetings and committees (with round 3), activities, notices and
notes, tasks, reports and certificates, policies, fees, people, platform administration, welcome and sign-in.
