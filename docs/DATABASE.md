# The database, as a map

NGO Manager keeps its data in Firestore. Think of it as a file manager: folders (collections) hold files
(documents), and a file can have folders of its own. Every path below is also in `firebase/firestore.rules`, which
says, for each folder, who may read and write it; `firebase/tests/rules.test.js` tests those rules.

The rule of thumb: **everything of one organisation lives inside that organisation's folder, and everything of one
group (committee, team, General Assembly) lives inside that group's folder.** A new kind of record gets its own
folder next to the records it belongs with, never a second copy of them.

Last updated: 2026-11-16.

## One folder per organisation: `organizations/{org}`

The organisation's file holds its name, its modules and its first owner.

| Folder | What is in it |
|---|---|
| `accounts/{email}` | People with access to the app: their position and permissions |
| `selfLinks/{email}` | A person's own link from their account to their member record |
| `feePayments/{id}` | Fee payments (Fees): recorded with their history; read by those who record fees, and each member their own |
| `settings/fees` | The fees and the currency, set by those who set up fees |
| `people/{person}` | The members register; `private/{part}` inside each holds the private parts |
| `unique/{key}` | Answers that must be unique (for example an ID card number), so two records cannot share one |
| `changeRequests/{id}` | Changes to member records waiting for approval |
| `letters/{letter}` | Letters written from member records |
| `groups/{group}` | Committees, teams and the General Assembly (see below) |
| `sharedMeetings/{meeting}` | What a group shares of a meeting with everyone (who came, shared decisions, minutes) |
| `activities/{activity}` | Activities and events held |
| `finance/{entry}` | Money in, out, transfers and refunds |
| `receipts/{entry}` | The receipt photo of a finance entry, same name as the entry |
| `documents/{id}` | A payment's or request's papers (bill or invoice, transfer slip, quotation, other): a photo or a PDF kept whole, in `pieces/{n}` under 1 MB each, at most 5 MB; read by those who see finance and by whoever asked for that request (since 2026-11-14) |
| `requests/{request}` | Requests for money, advances and claims |
| `budgets/{budget}` | Budgets with their lines |
| `contacts/{contact}` | People and businesses money is paid to or received from (member: their record in the register; notMembers: members said to be someone else) |
| `annualReports/{year}` | Annual reports |
| `annualReports/{year}/presence/{email}` | Who is writing or sorting which section now (name, section, doing, at); each writes only their own |
| `notices/{notice}` | The notice board's notices; `reads/{email}` inside each says who has read it (since 2026-11-12) |
| `policies/{policy}` | Policies and rules: the version in force; `draft/current` (only those who manage policies), `versions/{n}` (kept, never changed) and `acks/{email}` (each member's own confirmation of reading) inside each (since 2026-11-12) |
| `myNotes/{note}` | Each person's own notes, read only by their writer, not even an owner (since 2026-11-12) |
| `settings/{name}` | The organisation's set-ups (finance, members, live use, letter numbers, office holders). Each question on a form keeps, besides its own words, `words` (language -> the question in that language) and `choiceWords` (a list of {choice, words: language -> words}); answers are stored once, in the choice's own words (since 2026-11-16) |
| `auditLog/{entry}` | History: who did what and when; never changed or removed |

### One folder per group: `organizations/{org}/groups/{group}`

The group's file holds its name, people, positions and meeting set-up.

| Folder | What is in it | Who reads it |
|---|---|---|
| `meetings/{meeting}` | Its meetings, planned and held: agenda, attendance, decisions, minutes | The group (and those the group shares with) |
| `meetings/{meeting}/voters`, `ballots` | Votes in a live meeting (who voted kept apart from what they chose) | The group |
| `notices/{notice}` | Meeting notices not out yet (waiting for a chair) | Its planners and chairs |
| `busy/{meeting}` | Only the date, the times and whose time a planned meeting takes (since 2026-11-11) | Everyone in the organisation |
| `notes/{note}` | The group's notes, some for one of its meetings; only the writer changes one (since 2026-11-12) | The group |

Why `busy` is its own folder next to `meetings`, and not inside it: a meeting's agenda and minutes are private to
its group, but when it is should be known to everyone planning another meeting. So the time sits apart, like a
date on a shared calendar while the minutes stay in the group's locked drawer. It has the same name as its
meeting, is written in the same step as the meeting, and goes when the meeting is held or removed.

## Outside any organisation (the platform)

| Folder | What is in it |
|---|---|
| `users/{uid}` | A signed-in person's own file |
| `signIn/{key}` | Which organisations added an email (checked before signing in) |
| `orgRequests/{uid}` | Requests to register a new organisation, and their answers |
| `platformAdmins/{email}` | Platform admins |
| `platformLog/{entry}` | The platform's history |
| `platform/{name}` | Platform settings |
| `directory/{org}` | An organisation's public name |
| `pushDevices/{email}` | Phones that receive notifications |
