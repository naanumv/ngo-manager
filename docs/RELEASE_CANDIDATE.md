# NGO Manager — release candidate, build 302: evidence for review

Prepared 30 December 2026 for the reviewer's build-298 report. Launch target: 1 January 2027.

## 1. The build

| | |
|---|---|
| Build | 302 (version 0.1.302), from main at commit 70267c0 |
| Download (test only) | https://github.com/naanumv/mns-public/releases/download/ngo-test-302/NGO-Manager-0.1.302.apk |
| Signature | Checked after publishing with apksigner: certificate SHA-256 9ecbaa45cf831e456894f1c9cba9f2140726c00c3ccb7546598023d6d5caefdb (the same key as every earlier release, so it installs as an update) |
| Updates | The app updates itself without Google Play (Android's own installer screen, the file's SHA-256 checked against update.json). Build 302 is published as a test download only; the release to everyone is one step after this review. |
| Languages | English and Dhivehi, every text in both (an automatic test refuses a build with a text in one language only). Translator rounds 56, 57 and 58 were checked text by text. |

## 2. Tests

| | Result |
|---|---|
| App tests (unit, screen and accessibility, Robolectric) | 1,074 run, 0 failed |
| Database rules tests (Firebase emulator) | 286 run, 0 failed; the rules are installed only by the workflow that runs these tests first |
| Backup tool test (emulator) | Passed: every kind of value and nesting the app uses, 1,232 documents, saved, restored and checked exactly; a wrong passphrase opens nothing |

New tests since build 298 include:
- quiz shuffling (each person's own order, stable, never moving a question to another day)
- quiz participant details (who may read them, removal only after closing)
- report versions and finishing (a finished report cannot be changed until opened again)
- one person counted once at meetings
- Home for everyone followed once
- the Word round trip (placeholders never taken as words, sentences under headings kept)
- amounts written as numbers in exports
- the section reading page

## 3. Priority 0 items from the review

| Item | Status |
|---|---|
| Verified backup and restore | **Done.** An encrypted Firestore backup runs weekly and by hand. It signs in with a read-only robot account through Workload Identity Federation, so no key is stored anywhere. Each run restores the copy into a private emulator and verifies it document by document. First run on 30 Dec: 2,505 documents saved, restored and verified. Copies are kept in the owner's private repository, never attached to the public repository's runs. Takes about one minute. |
| Rules compatibility with published and new APKs | New fields added since 298 are optional in the rules (shuffle switches, report version and finishing, published report stage), so documents written by older builds still pass. Rules tests cover copies without the new fields. Not yet checked by running the old published build (264) against the new rules on a phone: listed under limits. |
| Authorisation and isolation of the new tools | Each new tool's reads and writes are limited by the rules and tested: <ul><li>quiz details: the person themselves and quiz managers only</li><li>published reports: readers with the right; writing only by report makers</li><li>a finished report: no changes at all</li><li>inventory holders: only their own items</li></ul>Tools also appear only to people who can use them: Classes, Inventory, Finance, Activities, People. |
| Quiz privacy and scoring | <ul><li>Answers are given once, only inside each question's time window (enforced by the rules).</li><li>Questions are readable only from their opening time.</li><li>The right answers are hidden until results are out.</li><li>Scoring is worked out from those protected answers.</li><li>Participant details are off by default and explained to participants, seen only by those who run the quiz, never in results or winners, never written to the member record, and removable after closing.</li></ul>Server-side scoring is listed under limits. |
| Real-account checks | Being done by the owner with his own accounts on his phone (owner, member, report-reader, access-only). Results to follow. |
| Signing and updates | Same signing key, checked on every published file (see section 1). |

## 4. Priority 1 items from the review

| Item | Done in build |
|---|---|
| Chat composer anchored at the bottom; messages scroll independently | 299 |
| Messages empty state no longer amber; waiting and empty notes calm everywhere (amber only for real warnings) | 299 |
| Chat list: initials avatars, unread count badge, bold unread name, time at a glance | 299 |
| Check marks explained in a message's options | 299 |
| Notification privacy: content hidden on a locked phone set to hide private content | 299 |
| Quiz: a distinct icon for each of the seven parts | 299 |
| Quiz: schedule wording for one question, no repeated closing date | 299 |
| Quiz: participant preview before opening | 299 |
| Quiz: participant details safeguards (see section 3) | 299 |
| Inventory: action hierarchy on an asset; confirmation before recording a loss; places and teams not shown as errors | 299 |
| Annual report: one primary action above the content, the rest grouped after it | 299, then 302 ("Save or share" opens its choices) |
| Annual report versions: each publishing versioned; new words need a new version (rules) | 299, 302 |
| Platform admin figures (organisations, active, paused, waiting) | 299 |

## 5. Found in real use and fixed (owner's testing)

| Build | Fixes |
|---|---|
| 299 | <ul><li>Meeting attendance counted out of the committee on the meeting day, not only those who came.</li><li>Budgets one year at a time; Export budgets offered to those who record finance.</li><li>Home for everyone applied to everyone once when saved.</li><li>Classes only for those involved.</li></ul> |
| 300 | <ul><li>One person counted once.</li><li>The committee on the day named on each meeting.</li><li>Mistaken past entries removable.</li><li>Imported chair and proposers saved as the person.</li><li>Home shows the linked record's name; unlinked accounts are not called members.</li></ul> |
| 302 | <ul><li>Annual report read-only for those who only see it: each section read as a notice, with Previous and Next kept on screen. No copy, share or save for them or on published copies.</li><li>A final "approved by the authority and finished" step locks the report.</li><li>The Word round trip (one line out of 240 changed style; now fixed).</li><li>Budget export with names in other languages and numeric amounts.</li><li>Inventory only for those involved.</li><li>Quiz shuffling of questions and choices.</li></ul> |

## 6. Screens

The attached "NGO Manager 302 - screen pictures.zip" has 48 pictures made from build 302's code:
- Home, Tools, Me, settings, Finance, Inventory, Quizzes, Messages (including the empty list), a committee chat, and a report section read as a notice
- each in light and dark, Dhivehi, and text at 150 and 200 percent where it matters

The "screens" folder adds 24 more: inventory, quiz answer, quiz form and report from Word, each in English and Dhivehi, light, dark and large text. The full screen list with each screen's status is kept in docs/SCREENS.md.

## 7. Known limits (open, not hidden)

1. **The chat names list is keyed by email.** A member's phone downloads colleagues' emails, though no screen shows them. The planned fix is to address people by their member record, showing each person's details only as far as the viewer's People rights allow. It's proposed and waiting for the owner's agreement, after launch.
2. **Quiz scoring is worked out on the phone** from answers the rules protect, not by a server. Official winners are announced by those who run the quiz after checking the results page. Server-side scoring needs a server and the owner's approval of its cost.
3. **The old published build (264) has not been run against the new rules on a phone.** The rules accept everything it writes, as far as the tests show.
4. Organisations' own scheduled backups to their own Google Drive are an idea for later. The platform backup covers every organisation now.
5. Joint meetings with each committee's own approval, and a page where quiz managers read participants' details, come after launch.

## 8. How to record a review of build 302

Install the test download over the current version, then:

1. **Home:** check the tools shown match the account's rights; open Messages.
2. **Messages:**
   - Open a chat. Type a long message: the box stays at the bottom and the messages scroll.
   - Open a message's options to see what the ticks mean.
   - Go back to the list: initials, counts and times.
3. **Quizzes:**
   - Make a quiz with three questions; open each part (each has its own picture).
   - In Questions, turn on both shuffle switches.
   - Choose "See it as those answering will".
   - Open it, then answer it from two accounts: each sees its own order.
4. **Inventory:**
   - Open an item: one main action, the others lighter, the loss last.
   - Record a loss: it asks once more.
5. **Annual report, report maker:**
   - Open 2026, then Read: one "Save or share" at the top.
   - Publishing is after the words; after an approved copy, "Mark it approved by the authority and finished".
6. **Annual report, account that only sees reports:** open 2026, then a section. It reads as a notice, with Previous and Next at the bottom, and nothing to save or share.
7. **Meetings:** open a January board meeting. It says who was in the committee that day, by name.
8. **Platform admin:** the figures at the top.


## Build 303 (30 December 2026, evening)
Changes since 302: attendance starts unmarked and a held meeting needs someone present; meeting invitations from People's
groups, students and quiz participants (rules check who may invite; invitations in Inbox; notifications); each person's
installed app version for access managers; member students in Students and meeting guests as People records; notices
needing a chair's approval also for changes, enforced by the rules; Inbox "Meetings waiting for you" with notifications;
messages (new-messages line, send again, characters left, clock times); quizzes grouped by stage; inventory person
choice sorted, told apart and searchable.
Tests: 1,086 app tests passed; 291 database rules tests passed (new: invitations within the limit of work with a full
record, 5 groups and 300 people; installed versions; member students joining Students; meeting guests made people;
chair approval of planners' notices). Notification server: 97 tests passed.
Known limits: invitations' people are worked out by the phone (the rules cannot list a group's people); a minute
taker's changes to a notice are held to the chair's approval by the app only, so recording and live meetings keep working.


## Build 304 (31 December 2026) — the reviewer's round on 303
| Reviewer item | State |
|---|---|
| 1. Black "Activity history" heading | Fixed at the cause: the only screen with its own frame now uses the shared one (theme colours). No other screen builds its own frame; ScreenFrameTest fails if one does. Verified on dark and large-text pictures. |
| 2. Activity history in the design system | Done: standard Back at the top, names instead of emails (email kept under each entry as the record), initials, entries under each day, search narrowing the list. Read only with "See history" (rules, unchanged). Implemented; awaiting real-device check. |
| 3. Quiz preview fields crowded | Done: each detail its own field with space around it. |
| 4. Back at the top of the preview | Done (shared Back at top). |
| 5. Preview clearly a preview, nothing submitted | Said at the top and at the end; sending only says nothing was sent; nothing is written. |
| 6. Real personal information in the preview | Removed: the preview never loads the organiser's record; fields are empty. Details are asked only when the quiz names them; kept privately (rules). |
| 7. Paragraph separators on reading pages | Done for notices, lessons, notes, policies and report sections (space, no lines). |
| 8. Third figure card on half a line | Done: balanced lines (BalancedLinesTest). |
| Long permission descriptions | The 8 longest shortened. |
| Quiz scoring on a server | Not yet: needs a server set up with the owner. |
Also: a change to a meeting waiting for a chair is said as a change, with "As it is now" and "After the change";
each notice says when it was sent; installed versions for everyone who sees People with access (rules tested);
sharing a meeting or a class with its online link.
Tests: 1,088 app tests passed; 291 database rules tests passed.
