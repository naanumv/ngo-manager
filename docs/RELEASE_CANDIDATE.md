# NGO Manager — release candidate 305: one evidence document

31 December 2026. This document replaces the 302 and 304 documents and their addenda. Wherever something below has not been checked on a real phone, it says so.

## 1. What this build is

| Item | Value |
|---|---|
| Version | 0.1.305 (versionCode 305) |
| Source revision | branch `redesign`, commit `b4a3267`, also pushed to `main` |
| Build | GitHub Actions "Build Android APK", run 52889788812: unit tests and release build in one job, success |
| Test download | https://github.com/naanumv/mns-public/releases/download/ngo-test-305/NGO-Manager-0.1.305.apk |
| APK SHA-256 | `82ca73a2cb02569b63340e39a43c6e532ee711fb17531ba89e22218db5b34106` |
| Signing certificate SHA-256 | `9ecbaa45cf831e456894f1c9cba9f2140726c00c3ccb7546598023d6d5caefdb`. Checked with `apksigner verify` on the downloaded file; it is the same key as every earlier release. |
| Database rules | Installed from commit `b4a3267` by "Test and install database rules", run 52889788910, success. The rules are tested before they are installed. |
| Published to users | **No.** This is a test download only. Users stay on 264 until the owner and reviewer approve. |

## 2. Tests

| Suite | Result |
|---|---|
| App (unit and screen tests, Robolectric) | **1,096 passed, 0 failed.** Run here and again by the build. |
| Database rules (Firestore emulator) | **292 passed, 0 failed.** |
| Notification server (bot) | 97 passed. The bot is unchanged since 303. |
| Translations | Round 61 is in: 34 texts. Each was checked line by line and every placeholder was compared with the English. The tests confirm every text exists in both languages and that the Dhivehi screens contain Thaana. |

The automated tests are not a substitute for checks on a real device, so section 6 lists what has been run on a phone.

## 3. Backup and recovery

- A fresh backup ran by hand today: run 52891198406. **2,575 documents** were saved and encrypted. They were then restored into a private emulator and verified: "the database holds exactly the 2575 documents of the file".
- Backups run weekly (Sunday 21:13 UTC), and can be started by hand. A read-only robot account signs in through Workload Identity Federation, so no key is stored anywhere. Copies are kept only in the owner's private repository.
- **Recovery:** the encrypted file is restored with the same tool the backup uses to check itself. A real restore into the live database has never been needed. It would follow the same steps, after an export of the current state.

## 4. The reviewer's points on build 304, one by one

For each point: what was found, the cause, what was changed, and the test.

| # | Point | State |
|---|---|---|
| A | English punctuation in the Dhivehi screens | **Confirmed and fixed.** <br>**Cause:** Compose gives every paragraph the screen's direction. <br>**Fix:** one shared style, `inOwnDirection()`, gives people's own words their own direction, paragraph by paragraph. It is used for messages, replies, sender names, quiz questions, meeting notes and notice titles. A second shared rule, `otherDirection()`, shows a heading in its own direction when it is written wholly in the other script. App texts keep the screen's direction, because a Dhivehi text may begin with an English name. Lists and text boxes use Android's own views, which already worked this way. <br>**Tests:** TextDirectionTest, plus the redrawn chat pictures (`chat-new-messages-dv-*`): "Did the canes arrive?" ends with its question mark. |
| B | Notices look like a settings list | **Confirmed.** <br>**Cause:** for people who may edit, each paragraph was an entry: medium-weight text with an arrow. <br>**Fix:** tappable paragraphs now keep the reading weight and have no arrow. Their action label ("Change") still tells screen readers they can be tapped. One quiet line at the top says "To change a paragraph, tap it." The same applies to notes. Paragraphs are spaced as a page, with no rules between them. |
| C | Quizzes listed twice | **Confirmed** for people who both run and answer quizzes. The owner's own screen showed no repeat only because his single quiz was still being made. <br>**Fix:** someone who runs a quiz finds it once, under "Every quiz", marked "Open for you". "Answer it" and the results are on its page. Quizzes they only answer stay under "Open for you". <br>**Test:** QuizzesTest `aQuizIsListedOnceForThoseWhoRunIt`. |
| D | Finance: eight equal buttons | **Fixed.** <br>Places to go are now rows, each with a sign and a line saying what it holds. Buttons are kept for actions. "Set up finance" stays the main button until there is an account. <br>**Picture:** `finance-home-*`. |
| E | Quiz preview cannot be finished | **Fixed.** <br>"Fill in made-up details" fills each detail with "Example …". An answer "sent" in the preview moves on as it would, but it is kept only on that page: nothing is saved, counted or sent. <br>**Test:** `aPreviewIsTriedThroughWithMadeUpDetails`. |
| 6 | History: accounts with no member record | **Not changed.** The app stores no other name for such an account, so its email stays as its name. The audit identity is unchanged. Search narrows the list; date and person filters are not built. |
| 7 | Invitations: responses, calendar, reminders | Not release-critical. Kept on the list for after launch. |

**Also in this build:**
- **Past years' annual reports** can be brought in from Word as they were written, and kept as finished reports for members to read. Before building, this was tried on the organisation's real 2020–2024 reports:
  - Every word was kept, apart from repeated page headers. These are named on the screen with how many times each was taken out.
  - 2023 and 2024 came in with all 12 sections.
  - The real files are not kept in the code.
- **This year's "Bring in from Word"** keeps an unknown heading, with its words, inside the section it is in, instead of dropping it. It also recognises headings spelled differently.
- **The treasurer** (whoever records money) can publish finance summaries. The rules agree, and this is tested.
- **People with access:** each row shows the person's app version, for everyone who can see the list. The rules already allowed this; it is now tested.

## 5. Security and privacy

| Matter | State |
|---|---|
| A minute taker's change to a notice | **Fixed in the rules.** Where notices need a chair's approval, a minute taker who is not a chair can change a meeting that is already out only through a chair. Starting the meeting live, recording it as held and calling it off stay with them, so recording and live meetings keep working. To stay within the rules' limit of work, positions are now looked up only when needed. <br>**Test:** rules test "a minute taker who is no chair…". All 292 rules tests pass, including the limits tests on large batches. |
| Messages carry colleagues' emails | **Open, disclosed, owner's decision.** The chat names list is keyed by email, so a member's phone receives colleagues' emails although no screen shows them. The fix is the owner's own design: address people by their member record, and show details only as far as the viewer's People rights allow. It changes how every chat is stored, the rules and the notification server. The owner decided on 31 Dec to build it **right after launch**, not in a rushed change. |
| Quiz scoring on the phone | **Open, disclosed.** Each phone works out the scores from answers that the rules protect. Answers are given once, only inside each question's time window, and cannot be changed afterwards. The right answers stay hidden until results are out. Everyone who checks therefore sees the same scores. A changed copy of the app could only mislead its own user. Those who run a quiz announce winners after checking the results page. The recommendation to the owner is to keep it so; a server is not needed for correctness. |
| Who receives an invitation | The phone works out the people invited, because the rules cannot list a group's members. The rules check that whoever invites may invite each source (role, students, quiz). They hold each person's invitation in its own document, read only by that person. The limits are tested with 5 sources and 300 people; the app allows up to 500. **Not yet checked on a phone with two accounts.** |
| The old published build (264) against today's rules | **Not run on a phone.** The rules accept everything 264 writes, as far as the tests show. Today's rules change only narrows notice changes by minute takers who are not chairs, in groups where notices need a chair's approval. A minute taker still on 264 could be refused such a change until they update. |

No feature was restricted for this build. The two open matters above are disclosed, with the owner's decision recorded.

## 6. Real-device checks

- **Build 304:** the owner's recording of about 7 minutes on his phone, reviewed by the reviewer (history, quiz preview, notices, finance).
- **Build 305: not yet checked on a phone.** The owner tests it first, then records the same paths as before, plus:
  - a chat in Dhivehi with an English message;
  - a notice as an editor;
  - Finance;
  - Quizzes as a quiz runner;
  - the quiz preview with made-up details;
  - People with access as a view-only user;
  - "Bring in a past year's report" with one old report.
- **TalkBack and Jieshuo:** used daily by the owner on every build. Nothing in 305 has been confirmed on a real device yet.

## 7. Rollout and recovery

1. The owner installs 305 over the current version, records the checks in section 6, and sends them to the reviewer.
2. With approval, 305 is published as an important update: the Publish workflow is run with `test_only=false`. Every phone is told, and update.json carries versionCode 305 and the file's SHA-256.
3. **If something goes wrong after publishing (corrected after the reviewer's note on 305):** Android never installs a lower version over a higher one, so publishing 264 again would not reach phones that already have the newer version. Recovery goes forward instead:
   - The last good source is rebuilt with a higher version number, signed with the same key, and published as an important update. Every release's source commit and APK are kept, so this takes one build of about ten minutes.
   - Writes that the problem affects can be paused with the organisation's features, so the database rules stay as strict as they are.
   - Data is restored from a backup only after the damage is understood, keeping valid records made since the backup, and only with the owner's approval.
4. **Clearing test records before real use stays a separate, owner-approved step.**

## 8. Screen pictures

"NGO Manager 305 - new screens.zip" holds 36 pictures, each in English and Dhivehi, light, dark and large text:
- the chat;
- the Finance page;
- quizzes by stage;
- the quiz preview;
- the report from Word;
- the activity history.

They are drawn from the app's own screens by the tests (Robolectric), not taken on a phone.
