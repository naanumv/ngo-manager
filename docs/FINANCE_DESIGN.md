# Finance: design for agreement

Status: proposal for the owner to check (2026-10-27). Nothing here is built yet.

Aim: one finance module that fits any NGO, however it works today and however it changes
tomorrow; easy for the person recording, clear for anyone reading, ready for an audit; smooth with
TalkBack, Jieshuo and large text.

## 1. Set-up: each NGO chooses how it works

"Set up finance" (its own permission) has switches, like the meeting settings. Turning one on or
off later never breaks what is already recorded.

- **Accounts.** Any number: bank accounts (bank, number, currency, the NGO's own name for it,
  such as "Operations" or "Donations"), and cash. Each can have a **minimum balance the bank
  holds** (BML: 2,000 for an NGO account); the app then shows "Balance 5,240, of which 3,240 can
  be used".
- **Ways of paying** (one or several on):
  - Paid directly (the finance officer pays the shop or person).
  - Spending requests approved before spending.
  - Advances (money given to a team leader, settled later with receipts).
  - Expense claims (someone paid with their own money and is paid back).
  - Cash.
- **Approval rules**, separately for money out, money in and transfers:
  - Who approves (a position, or chosen people; any one of them, or a number of them).
  - Optional limits: "under 500 within an approved budget line needs no approval".
  - Off: entries count as soon as they are saved.
  - BVISM today: money out approved by the president; money in needs no approval.
- **Kinds of income and spending**: ready-made ones the NGO can rename, hide or add to, like
  activity kinds. Income: Sponsorship, Donation, Membership fee, Sales, Grant (a refund is not
  income, see 2). Spending: Travel and transport, Accommodation, Refreshments and meals,
  Venue hire, Equipment hire, Event supplies and materials, Prizes and awards, Fees and
  salaries, Bank charges, Administration, Fundraising costs, Projects.
- **Budgets**: on or off (see 4).

## 2. Three kinds of entry, each with its own short form

Money in, money out and transfers are different things, so each has only the questions it needs.
All three remember like activities (who, kind, budget offered from before) and open with the
most likely answers already chosen.

- **Money in**: date, amount, account, from whom (payer), kind of income, for which event or
  budget (optional), reference, a note, receipt photo (optional). A sponsorship can be marked
  "for a purpose" (restricted to an event or project), so reports show it was used for it.
  Approval only if the NGO turned it on for money in.
- **Money out**: date, account, paid to (payee), reference, receipt photo, and one or more
  lines: amount, kind, budget line. One line for most payments; several when one payment covers
  different things (an expense claim, a mixed bill). Linked to a request, advance or claim when
  it pays one; then most of it is already filled in. Approval as the NGO's rules say.
- **Transfer between own accounts**: from, to, amount, date, reference; a bank charge on it is
  its own small line. Not income, not spending. An ATM withdrawal is a transfer from bank to
  cash.

**A refund** is entered on the payment it returns ("Refund of part of this payment"): it reduces
that spending, never counts as income.

## 3. Payees and payers

A list the app keeps as entries are made. Each has a name and something that tells namesakes
apart: account number, phone, or business registration, and where they are (island). When two
have the same name, both are shown with that detail. "How much did we pay this person?" is
exact.

## 4. Budgets

- An annual budget and a budget per event or project, each split into lines (Travel 1,000;
  Refreshments 250 per person per day x 4 days x 20 people = 20,000...). A line can be worked out
  from per person and per day.
- Each line shows planned, set aside by approved requests, spent, and left.
- Moving money between lines (the travel a sponsor covered, moved to food) is a recorded change,
  approved as the NGO's rules say, with its reason; the history keeps every change.
- A budget can be linked to a meeting decision that approved it.

## 5. Requests, advances and claims (when the NGO turns them on)

- **Spending request**: a team leader asks "500 for event supplies, Awareness Camp 1"; the
  approver approves in the app (and gets a notification). Approved, it shows: approved 500,
  spent 20 + 85, left 395. The finance officer sees only approved requests to pay; closing it
  returns what is left to the budget line.
- **Advance**: approved like a request, paid to the team leader; they add their receipts in the
  app as they spend; settled when receipts plus money returned equal the advance.
- **Expense claim**: someone lists what they paid, each with kind, budget line and receipt; once
  approved, one payment pays it back.

## 6. Finance home and finding entries

- Top: total across accounts (and in each currency), income and spending this year, what is
  waiting for approval, and "Balance after what is waiting is approved" to check against the
  bank app.
- Each account: its number, balance, usable balance, this year's income and spending, its
  entries. Long lists use Android's own list (smooth with screen readers).
- Filter like the members filter: conditions with drop-downs (account, kind, budget, payee,
  dates, amount, waiting or approved, with or without receipt).
- Each entry is read as one sentence: "12 Dec 2025. Paid Ever Fresh 150 MVR. Event supplies,
  B Atoll Awareness. Approved by the president. Receipt attached."

## 7. Reports (English; worked out from the entries, never typed)

- **Event or project report**, one tap: raised (by sponsor), spent (by kind), surplus or
  shortfall, budget vs spent per line.
- **Annual financial report**: opening balance, income by kind and by sponsor, spending by kind
  and by event or project, surplus, closing balance per account; budget vs spent; highlights
  written from the figures. Read in the app, shared, or saved as a document.
- **Payee and sponsor statements**: everything paid to or received from one of them.
- Every figure adds up, because the app calculates it.

## 8. Receipts

A photo of the bill or the bank's transfer receipt, taken or shared into the app, shrunk to about
100-200 KB and kept with the entry (free plan). To test: reading amount, date and reference from
a shared BML receipt on the phone, so less typing.

## 9. History and audit

Every entry, approval, change and budget move is in the history: who, when, what changed. An
approved entry is corrected by a new correcting entry or a recorded change, never silently. Who
approved what is always visible.

## 10. Order of building (proposal)

1. Accounts, kinds, payees, money in / out / transfer with approval, finance home, filter.
2. Budgets and the event report.
3. Requests, advances, claims.
4. Annual report, statements; receipt reading.
5. Import of the old cash books (CSV/Excel), so 2025 and 2026 so far are in the app.

## Questions for the owner

1. The 2,000 minimum balance: the bank holds it while the account is open and normally returns
   it when the account is closed, so in accounting it is still the NGO's money (a transfer, and
   "held by the bank" on that account), not spending. Use the "minimum balance" setting (as
   proposed), or keep recording it as spending?
2. Income approval: off for BVISM, on for NGOs that want it. Agreed?
3. The order of building above. Agreed?
