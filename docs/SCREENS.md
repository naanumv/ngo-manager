# NGO Manager — every screen and its states

Written from the code by docs/tools/screens.py (each area's list of places), so it stays true to the app.
145 screens in areas with their own places; Home, sign-in and settings pages are in the code.

## States every screen shows
- Loading: "Working" said once (a live line) until the records are read.
- Empty: a line saying there is nothing yet, and what to do (for example "No quizzes yet. Make one").
- Error: the problem in plain words, in the error colour, said at once; typed words are kept.
- Offline: changes are kept on the phone and sent when back online; saves that must be online say so.
- No permission: the button is not offered, and the database refuses the change as well (rules tests).
- Busy: buttons are held while a save runs, so nothing is sent twice.
- Done: a short line saying what happened, said at once; focus returns to where the person was.

## Screens by area
- **access** (AccessArea.kt): list, edit, positions, position edit, who can, who has, member
- **activities** (ActivitiesArea.kt): list, details, certificates, edit, setup, import, field, report, export, partners, past guests
- **fees** (FeesArea.kt): list, member, record, setup, edit fee
- **finance** (FinanceArea.kt): home, account, entries, entry, form, shared, not approve, cancel entry, correct, receipt, need bills, paper, add paper, setup, budgets, budget, budget edit, make budget, suggestions, move, place lines, link, budget year, programme, budget meeting, report, year, summaries, summary, preview, import, imports, entries text, export entries, requests, request, request form, contacts, sort contacts, mine, one contact, not approve request
- **inventory** (InventoryArea.kt): list, thing, edit, move, import, settings, link
- **members** (MembersArea.kt): list, check member, details, edit, set up, card design, field, import, requests, applications, application, approve, connection set up, match, access, chat, filter, export, skills, give access, set answer, keep filter, service
- **messages** (MessagesArea.kt): list, write, settings, chat, group chat
- **people** (PeopleArea.kt): everyone, one, chat, details, join, twice, keep filter, by answers setup, by answers rule, same pair, in role, in answers, edit, setup, role setup, questions, question, group filter, group set answer, group export
- **quizzes** (QuizzesArea.kt): list, run, edit, answer, results, check
- **reports** (AnnualReportArea.kt): years, report, section, choose, read, format, format section, paste, import word, design
- **tasks** (TasksArea.kt): list, finished, give, task, answer, decide, cancel, overview, overview part
