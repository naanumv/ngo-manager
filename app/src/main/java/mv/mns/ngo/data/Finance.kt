package mv.mns.ngo.data

import android.util.Log
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await
import java.util.Locale

/*
 * Finance (owner, 2026-10-27; docs/FINANCE_DESIGN.md). Built in steps; this is step 1: accounts,
 * money in, money out, transfers, refunds, approval as each organisation sets it, and the lists to
 * check balances against the bank. Everything here fits any NGO: the ways of working are settings.
 */

/**
 * Money is kept as whole hundredths (laari, cents), never as a decimal number, so totals are
 * exact however many entries are added up.
 */
object Money {
    /** "1,234.5" or "1234.50" as 123450; null when it is not an amount (or has more than two decimals). */
    fun parse(text: String): Long? {
        val clean = text.trim().replace(",", "").replace(" ", "")
        if (!Regex("^[0-9]+(\\.[0-9]{0,2})?$").matches(clean)) return null
        val whole = clean.substringBefore('.').toLongOrNull() ?: return null
        val fraction = clean.substringAfter('.', "").padEnd(2, '0')
        return whole * 100 + fraction.toLong()
    }

    /** 123450 as "1,234.50". */
    fun shown(amount: Long): String {
        val sign = if (amount < 0) "-" else ""
        val a = kotlin.math.abs(amount)
        return sign + "%,d.%02d".format(Locale.US, a / 100, a % 100)
    }

    /** For a text box: 123450 as "1234.50", 0 as "". */
    fun typed(amount: Long): String = if (amount == 0L) "" else "%d.%02d".format(Locale.US, amount / 100, amount % 100)
}

/**
 * Where the organisation keeps money: a bank account, or cash. [opening] on [openingDate] sums up
 * everything before the app was used (no old years needed). [held]: money the bank keeps and does
 * not let the organisation use (a minimum balance, 2,000 for a BML NGO account); it is still the
 * organisation's, so it is never spending, but the balance shown leaves it out, as the bank does.
 */
data class FinanceAccount(
    val id: String,
    val name: String,
    val cash: Boolean = false,
    val bank: String = "",
    val number: String = "",
    /** Chosen for each account (any currency); "MVR" only reads accounts kept before the choice existed (the first organisation's). */
    val currency: String = "MVR",
    val opening: Long = 0,
    val openingDate: String = "",
    val held: Long = 0,
    val closed: Boolean = false
) {
    companion object {
        fun newId(): String = "a" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * When entries of one type need approval: [on], only from [from] upwards (0: every amount), and
 * how many approvals ([needed]) by people with "Approve money".
 */
data class ApprovalRule(val on: Boolean = false, val from: Long = 0, val needed: Int = 1) {
    fun needs(amount: Long): Boolean = on && (from <= 0 || amount >= from)
}

/** One organisation's finance set-up (settings/finance), changed with finance.setup. */
data class FinanceSettings(
    val accounts: List<FinanceAccount> = emptyList(),
    /** Kinds the organisation added, besides the ready-made ones. */
    val incomeKinds: List<String> = emptyList(),
    val spendingKinds: List<String> = emptyList(),
    /** Ready-made kinds it does not use: no longer offered (entries keep them). */
    val hiddenKinds: List<String> = emptyList(),
    val approveIn: ApprovalRule = ApprovalRule(),
    val approveOut: ApprovalRule = ApprovalRule(),
    val approveTransfer: ApprovalRule = ApprovalRule(),
    /** The person who recorded an entry may not approve it (separation of duties). */
    val notOwn: Boolean = true,
    /**
     * The ways of working with money the organisation turned on (owner, 2026-10-27: any of them,
     * changeable later): asking before spending, advances to a team leader, paying people back.
     */
    val requestsOn: Boolean = false,
    val advancesOn: Boolean = false,
    val claimsOn: Boolean = false,
    /** When a request needs approval (always, unless from an amount upwards only). */
    val approveRequest: ApprovalRule = ApprovalRule(on = true),
    /** Importing past entries from a file is offered (like the members and activities imports). */
    val importOn: Boolean = false,
    /**
     * The organisation's own questions on money in and money out (owner, 2026-11-01: as flexible
     * as the member and activity forms), built with the same question builder; answers are kept
     * in [FinanceEntry.values].
     */
    val questions: MemberForm = MemberForm(emptyList()),
    /**
     * Every payment belongs to a budget (owner, 2026-11-01: on by default, as professional NGOs
     * code every expense to a programme, event or running costs; off for those without budgets).
     */
    val budgetRequired: Boolean = true,
    /**
     * The year the budget rule starts ("" every year that has budgets; owner, 2026-11-08): earlier years may hold the
     * budgets their decisions passed while their other payments keep event names.
     */
    val budgetFrom: String = "",
    /** Days an import can be undone ([FinanceImports.UNDO_CHOICES]; 0: not allowed). */
    val undoDays: Int = FinanceImports.UNDO_DAYS,
    /**
     * Who does what in the bank (agreed with the owner 2026-11-02), an optional part of Finance, off by default:
     * the people in each bank role ([BankHolder]) and the rule the deciding meeting set ([bankRule], said as a
     * reminder on a payment, never blocking: the bank itself decides what it lets through).
     */
    val bankRolesOn: Boolean = false,
    val bankHolders: List<BankHolder> = emptyList(),
    val bankRule: String = "",
    /**
     * Payments of money out above this amount need a bill or invoice (owner, 2026-11-14; 0: no rule), from the day
     * [billFrom] the rule was set, so earlier payments are not asked for one. Never blocking: the payment is saved,
     * and approvers are told.
     */
    val billOver: Long = 0,
    val billFrom: String = ""
) {
    /** Any way of asking for money is on. */
    val asking: Boolean get() = requestsOn || advancesOn || claimsOn

    val offeredIncomeKinds: List<String> get() = READY_INCOME.filter { it !in hiddenKinds } + incomeKinds
    val offeredSpendingKinds: List<String> get() = READY_SPENDING.filter { it !in hiddenKinds } + spendingKinds
    val openAccounts: List<FinanceAccount> get() = accounts.filter { !it.closed }

    /** The rule for [type]: a refund is money coming in. */
    fun ruleFor(type: String): ApprovalRule = when (type) {
        FinanceEntry.OUT -> approveOut
        FinanceEntry.TRANSFER -> approveTransfer
        else -> approveIn
    }

    fun account(id: String): FinanceAccount? = accounts.firstOrNull { it.id == id }

    companion object {
        val READY_INCOME = listOf("@sponsorship", "@donation", "@membership", "@sales", "@grant", "@income_other")
        val READY_SPENDING = listOf("@travel", "@accommodation", "@meals", "@venue", "@equipment", "@supplies", "@prizes",
            "@fees", "@bank", "@admin", "@fundraising", "@projects", "@spending_other")
    }
}

/**
 * Someone in a bank role: [role] [BankHolder.MAKER] (makes payments in internet banking), [BankHolder.APPROVER]
 * (approves them in the bank) or [BankHolder.SIGNATORY] (signs cheques); a member ([member]) or a contact
 * ([contact]) by [name]; from and until a date ("" open), the meeting that decided it, and the one [account] it is
 * for ("" every account, as most banks set it for the organisation as a whole).
 */
data class BankHolder(val id: String, val role: String, val name: String, val member: String = "", val contact: String = "",
                      val from: String = "", val until: String = "", val decision: String = "", val account: String = "",
                      /** The shared meeting whose decision [decision] is, when chosen from one (owner, 2026-11-03); "" when typed. */
                      val decisionMeeting: String = "") {
    /** In the role on [date] for [accountId]. */
    fun holds(date: String, accountId: String): Boolean =
        (from.isEmpty() || from <= date) && (until.isEmpty() || until >= date) && (account.isEmpty() || account == accountId)

    companion object {
        const val MAKER = "maker"
        const val APPROVER = "approver"
        const val SIGNATORY = "signatory"
        val ROLES = listOf(MAKER, APPROVER, SIGNATORY)
        fun newId(): String = "h" + java.util.UUID.randomUUID().toString().replace("-", "").take(8)
    }
}

/**
 * A part of an entry: its amount, its kind, and the event or project it was for ("" none). When
 * it belongs to a budget, [budget] and its [budgetLine] (ids), and [purpose] is the budget's name.
 * [label]: what it belongs to across budgets and years, as accounting systems tag a transaction (owner, 2026-11-03):
 * "T-shirt fundraising" on the printing paid from the Road race budget and on every sale after it.
 */
data class EntryLine(val amount: Long, val kind: String = "", val purpose: String = "", val budget: String = "", val budgetLine: String = "",
                     val label: String = "") {
    /** The event, project or label it is reported under when it has no budget (a label alone is enough). */
    val reportedFor: String get() = purpose.trim().ifEmpty { label.trim() }
}

/**
 * A line of a budget: what it is for, its kind of spending, and how much is planned: one amount, or worked out as
 * professional budget templates do (owner, 2026-11-03: quantity x unit cost x frequency): [count] of [unit] (people,
 * rooms, trips) at [each], [times] times ([timesUnit]: days, nights, trips), "15 rooms x 10 days x 500".
 */
data class BudgetLine(val id: String, val name: String, val kind: String = "", val amount: Long = 0, val count: Int = 0, val times: Int = 0,
                      val each: Long = 0, val unit: String = "", val timesUnit: String = "") {
    val workedOut: Boolean get() = each > 0
    /** The planned amount: worked out when it is, else as given. */
    val planned: Long get() = if (workedOut) count.toLong() * times.coerceAtLeast(1) * each else amount

    companion object {
        fun newId(): String = "l" + java.util.UUID.randomUUID().toString().replace("-", "").take(8)
        /** Ready-made words for what is counted, said in the person's language; any other word is the organisation's own. */
        const val PEOPLE = "@people"
        const val ROOMS = "@rooms"
        const val TRIPS = "@trips"
        const val DAYS = "@days"
        const val NIGHTS = "@nights"
        val UNITS = listOf(PEOPLE, ROOMS, TRIPS)
        val TIMES = listOf(DAYS, NIGHTS, TRIPS)
    }
}

/**
 * A change to a budget's whole plan (owner, 2026-11-01: an extra amount passed at a later
 * meeting): when, by whom, from and to what total, and the decision that allowed it.
 */
data class BudgetChange(val date: String, val by: String, val before: Long, val after: Long, val decision: String = "", val meeting: String = "")

/**
 * Money a payment asks to move between lines of one budget to cover a part bigger than its line
 * has left (a virement): applied to the budget only when the payment is approved.
 */
data class LineMove(val budget: String, val from: String, val to: String, val amount: Long)

/** Money moved from one budget line to another (a sponsor paid the travel, so it goes to food), with why. */
data class BudgetMove(val from: String, val to: String, val amount: Long, val reason: String, val by: String, val date: String)

/**
 * A budget: for the year (the organisation's running costs) or for an event or project. Planned
 * as one total ([amount], common for running costs) or line by line; spending is linked to the
 * budget (and its line) when recorded, so it shows what is left.
 * [decision]: the meeting decision that passed it, in words; [decisionMeeting] the shared meeting
 * it came from, when chosen from one, so it opens from the budget.
 * [quarters]: what is planned for each quarter of its year (four amounts, or none), for plans.
 */
data class Budget(
    val id: String,
    val name: String,
    val kind: String = EVENT,
    val from: String = "",
    val to: String = "",
    val lines: List<BudgetLine> = emptyList(),
    val moves: List<BudgetMove> = emptyList(),
    val decision: String = "",
    val note: String = "",
    val closed: Boolean = false,
    val amount: Long = 0,
    val decisionMeeting: String = "",
    val quarters: List<Long> = emptyList(),
    /**
     * The programme it belongs to ("Awareness"), the level above budgets in NGO books (owner, 2026-11-02):
     * a series of camps reported together. Empty: it stands alone.
     */
    val programme: String = "",
    /** Changes to the whole plan after it was first approved, oldest first. */
    val changes: List<BudgetChange> = emptyList(),
    /** Its name in other languages ([OtherNames]), so a Dhivehi report names it in Dhivehi. */
    val names: Map<String, String> = emptyMap()
) {
    /** Its name in [language], else its main name. */
    fun nameIn(language: String): String = OtherNames.shown(name, names, language)

    /** A line's plan after the moves in and out of it. */
    fun planned(lineId: String): Long = (lines.firstOrNull { it.id == lineId }?.planned ?: 0) +
        moves.filter { it.to == lineId }.sumOf { it.amount } - moves.filter { it.from == lineId }.sumOf { it.amount }

    /**
     * The whole plan: the amount passed when it is given ([amount], also with lines: professional budgets keep the
     * authorised amount apart from how it is allocated), else the lines' sum. Moves between lines leave it unchanged.
     */
    val total: Long get() = if (amount > 0 || lines.isEmpty()) amount else allocated
    /** What the lines plan together. */
    val allocated: Long get() = lines.sumOf { it.planned }
    /** Passed but not given to any line yet ("Not given to a line: 1,600"); 0 without lines or a passed amount. */
    val unallocated: Long get() = if (lines.isEmpty() || amount <= 0) 0 else amount - allocated

    /** The year the budget belongs to: the year it starts. */
    val year: String get() = from.take(4)

    companion object {
        const val ANNUAL = "annual"
        const val EVENT = "event"
        fun newId(): String = "b" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * Money in, money out, a transfer between the organisation's own accounts, or a refund (money
 * back for a payment, which reduces that spending; it is never income). A payment covering
 * different things has several [lines]. [contact]: who was paid or who paid ([Contact.id]), with
 * the name as it was then. [status]: [APPROVED] counts; [WAITING] and [NOT_APPROVED] do not yet.
 */
data class FinanceEntry(
    val id: String,
    val type: String,
    val date: String,
    val account: String,
    val lines: List<EntryLine>,
    /** A transfer: the account it went to, and what arrived there when the currencies differ (0: the same). */
    val toAccount: String = "",
    val toAmount: Long = 0,
    val contact: String = "",
    val contactName: String = "",
    val reference: String = "",
    val note: String = "",
    val status: String = APPROVED,
    /** Emails of those who approved it, and their names (for reading). */
    val approvals: List<String> = emptyList(),
    val approvedBy: List<String> = emptyList(),
    val notApprovedReason: String = "",
    val recordedBy: String = "",
    val recordedByName: String = "",
    /** A refund: the payment it returns money for. */
    val refundOf: String = "",
    /** The approved request ([MoneyRequest]) this pays, gives as an advance, or spends from. */
    val request: String = "",
    /** A photo of its receipt is kept (receipts/{id}). */
    val receipt: Boolean = false,
    /** Imported from a file of entries kept before the app. */
    val imported: Boolean = false,
    /** The import it came in with, so one import can be undone as a whole ("" for imports before this was kept). */
    val importId: String = "",
    /** Answers to the organisation's own questions ([FinanceSettings.questions]), by question id. */
    val values: Map<String, Any> = emptyMap(),
    /** When it was last changed (milliseconds), as the server stamped it; read only, never written by the app. */
    val changedAt: Long = 0,
    /** How far it took its budget over the whole plan when recorded (0: within it); such a payment always waits for approval. */
    val overBudget: Long = 0,
    /** Moves between budget lines this payment asks for; made when it is approved, so it always waits for approval. */
    val lineMoves: List<LineMove> = emptyList(),
    /**
     * How a payment was made in the bank ([BANK_ONLINE] internet banking, [BANK_CHEQUE] a cheque, "" not said) and by
     * whom, by name as they were then (kept as written when people change roles later): who made it, who approved
     * it in the bank, and who signed the cheque.
     */
    val bankPaid: String = "",
    val bankMadeBy: String = "",
    val bankApprovedBy: List<String> = emptyList(),
    val bankSignedBy: List<String> = emptyList(),
    /**
     * Everyone who changed it while it waited (security review 2026-12-17, round 2: all who worked on it, not only the
     * last), who may then not approve it; empty when never changed.
     */
    val editors: List<String> = emptyList(),
    /**
     * An approved entry is never changed (security review 2026-12-17): it is cancelled and recorded again. [replaces]:
     * the entry this one corrects, with why ([replaceReason]); [replacedBy]: on the cancelled one, its correction.
     */
    val replaces: String = "",
    val replaceReason: String = "",
    val replacedBy: String = ""
) {
    val amount: Long get() = lines.sumOf { it.amount }
    val arrived: Long get() = if (toAmount > 0) toAmount else amount

    /** What it does to [accountId]'s balance. */
    fun effectOn(accountId: String): Long = when (type) {
        IN, REFUND -> if (account == accountId) amount else 0
        OUT -> if (account == accountId) -amount else 0
        TRANSFER -> (if (account == accountId) -amount else 0) + (if (toAccount == accountId) arrived else 0)
        else -> 0
    }

    companion object {
        const val IN = "in"
        const val OUT = "out"
        const val TRANSFER = "transfer"
        const val REFUND = "refund"
        const val BANK_ONLINE = "online"
        const val BANK_CHEQUE = "cheque"

        /** What an entry answers by itself for questions asked only on money in or out, or for a kind. */
        const val ASK_TYPE = "@type"
        const val ASK_KIND = "@kind"
        val TYPES = listOf(IN, OUT, TRANSFER, REFUND)

        const val APPROVED = "approved"
        const val WAITING = "waiting"
        const val NOT_APPROVED = "not_approved"
        /** Rejected by an approver: it should not be in the books. Kept, said as rejected, never counted or changed. */
        const val REJECTED = "rejected"
        /**
         * Cancelled after it was approved (owner, 2026-11-08): once real use has started an approved entry is not
         * removed; it is kept with why it was cancelled, never counted or changed again (the history says who).
         */
        const val CANCELLED = "cancelled"
    }
}

/**
 * Someone the organisation pays or is paid by: a person, shop or company. [detail] tells two with
 * the same name apart (an account number, a phone number, a registration number); [place] where
 * they are (an island).
 */
data class Contact(
    val id: String, val name: String, val detail: String = "", val place: String = "",
    /**
     * The member of the register this is (owner, 2026-11-01: a member paid or paying stays linked
     * to their record); empty for shops, suppliers and other people outside the register.
     */
    val member: String = "",
    /** The import that added this contact ("" for one added by hand): undoing that import removes it while nothing else names it. */
    val importId: String = "",
    /**
     * Shown as "A well-wisher" in every report (owner, 2026-11-03: a giver who does not want their name read out),
     * so the name never appears there; the books themselves keep it.
     */
    val wellWisher: Boolean = false,
    /** Members the finance team said this contact is not (a namesake), so the app does not ask again (see [ContactMembers]). */
    val notMembers: List<String> = emptyList(),
    /**
     * Someone in People who is not a member (a volunteer, someone the organisation serves...) this contact is (owner,
     * 2026-12-01: one person, linked everywhere); [member] stays for members only, so everything about members works
     * as before. Empty when not linked.
     */
    val person: String = "",
    /**
     * Said to be a shop, company or office, not a person (sorted, or answered on importing or adding it), so "Which
     * contacts are people?" does not ask again (owner, 2026-12-01). Adding them to People later still works.
     */
    val notPerson: Boolean = false,
    /**
     * Answers to the questions asked of Paid or paying in People (owner, 2026-12-06): kept here only for a shop,
     * company or office (not in People); a person's go on their one record in People when they are added.
     */
    val values: Map<String, Any> = emptyMap()
) {
    /** Who in the register this contact is: the member, or someone in People; empty for a shop or someone not added. */
    val linkedTo: String get() = member.ifEmpty { person.takeIf { it != NEW_PERSON }.orEmpty() }

    companion object {
        /** In [person] of a contact not saved yet: a person, to be kept in People when the contact is saved. */
        const val NEW_PERSON = "@new"
    }

    /** "Mohamed Ahmed, 7712345, Hithadhoo": said whenever namesakes must be told apart. */
    val described: String get() = listOf(name, detail, place).filter { it.isNotBlank() }.joinToString(", ")
}

/**
 * Asking for money before it is spent (owner, 2026-10-27, the president's idea), traced from the
 * asking to the approval and the payments:
 * - [REQUEST]: the organisation pays a shop or person for this (for example 500 for event
 *   supplies, paid as bought);
 * - [ADVANCE]: money given to the one asking, spent by them with receipts, the rest given back;
 * - [CLAIM]: they already paid with their own money and are paid back.
 * The lines say how much, of what kind, for which event or budget line.
 */
data class MoneyRequest(
    val id: String,
    val kind: String,
    val date: String,
    val about: String,
    val lines: List<EntryLine>,
    val by: String,
    val byName: String,
    /** Who is to be paid: the shop (a request), the one receiving the advance, or the one paid back. */
    val contact: String = "",
    val contactName: String = "",
    val note: String = "",
    val status: String = FinanceEntry.WAITING,
    val approvals: List<String> = emptyList(),
    val approvedBy: List<String> = emptyList(),
    val notApprovedReason: String = "",
    /**
     * How much of it payments have counted at once, as approved by this request (owner, 2026-12-06: one approved request
     * must never be paid twice). Kept by the database rules: a payment counted at once adds its amount, never past [amount].
     */
    val covered: Long = 0,
    /** The payments counted in [covered], each once (security review 2026-12-17); a cancelled one is taken off. */
    val payments: List<String> = emptyList()
) {
    val amount: Long get() = lines.sumOf { it.amount }

    /** The advance's own place in the books: what was given, spent and given back moves through it. */
    val advanceAccount: String get() = ADVANCE_PREFIX + id

    companion object {
        const val REQUEST = "request"
        const val ADVANCE = "advance"
        const val CLAIM = "claim"
        /** Done: paid, or the advance settled; what was not used goes back to the budget. */
        const val CLOSED = "closed"
        const val ADVANCE_PREFIX = "adv-"
    }
}

/** Pure rules for finance, apart from the database so they can be tested. */
object FinanceMath {
    /**
     * What one person or business was paid and gave (owner, 2026-11-11: the totals on their page before the entries),
     * per currency, approved entries only (waiting ones may still change): paid = money out to them; received = money
     * in from them and refunds they gave back.
     */
    fun personTotals(entries: List<FinanceEntry>, currencyOf: (String) -> String): Pair<Map<String, Long>, Map<String, Long>> {
        val approved = entries.filter { it.status == FinanceEntry.APPROVED }
        fun sum(types: Set<String>) = approved.filter { it.type in types }.groupBy { currencyOf(it.account) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }.filterValues { it != 0L }
        return sum(setOf(FinanceEntry.OUT)) to sum(setOf(FinanceEntry.IN, FinanceEntry.REFUND))
    }

    /**
     * [account]'s balance from its opening: everything approved since its opening date (and what
     * waits too when [withWaiting]). The bank's own figure leaves out what it holds ([shown]).
     */
    fun balance(account: FinanceAccount, entries: List<FinanceEntry>, withWaiting: Boolean = false): Long =
        account.opening + entries.filter { counts(it, withWaiting) && it.date >= account.openingDate }.sumOf { it.effectOn(account.id) }

    /**
     * What [account] held at the start of [date] (approved entries before it), counting what the
     * bank holds; 0 for an account not yet started then.
     */
    fun balanceBefore(account: FinanceAccount, entries: List<FinanceEntry>, date: String): Long =
        if (account.openingDate.isNotEmpty() && account.openingDate >= date) 0
        else account.opening + entries.filter { it.status == FinanceEntry.APPROVED && it.date >= account.openingDate && it.date < date }
            .sumOf { it.effectOn(account.id) }

    /**
     * The year's figures for the annual report, from the approved entries of [year] (owner,
     * 2026-10-27: calculated, never typed, so every figure adds up). Accounts that started during
     * the year bring their starting balance in as part of the opening.
     */
    fun yearReport(year: String, accounts: List<FinanceAccount>, entries: List<FinanceEntry>): YearReport {
        val from = "$year-01-01"
        val to = "$year-12-31"
        val inYear = entries.filter { it.status == FinanceEntry.APPROVED && it.date >= from && it.date <= to }
        val opening = accounts.sumOf { a ->
            if (a.openingDate.isNotEmpty() && a.openingDate >= from && a.openingDate <= to) a.opening else balanceBefore(a, entries, from)
        }
        val closing = accounts.sumOf { a -> if (a.openingDate.isNotEmpty() && a.openingDate > to) 0 else balanceBefore(a, entries, "$year-12-32") }
        fun lines(type: String) = inYear.filter { it.type == type }.flatMap { e -> e.lines.map { e to it } }
        val income = lines(FinanceEntry.IN)
        val out = lines(FinanceEntry.OUT).map { it.second.kind to it.second.amount } + lines(FinanceEntry.REFUND).map { it.second.kind to -it.second.amount }
        fun grouped(pairs: List<Pair<String, Long>>) = pairs.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
            .toList().filter { it.second != 0L }.sortedByDescending { it.second }
        val events = (inYear.flatMap { e -> e.lines.flatMap { listOf(it.purpose, it.label) } }).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        return YearReport(
            year = year, opening = opening, closing = closing,
            incomeByKind = grouped(income.map { it.second.kind to it.second.amount }),
            incomeBy = grouped(income.map { it.first.contactName to it.second.amount }),
            spendingByKind = grouped(out),
            events = events.map { p -> p to eventReport(inYear, null, p) }.sortedByDescending { it.second.spent + it.second.raised },
            entries = inYear.size
        )
    }

    /** The balance as the bank shows it: without what the bank holds. */
    fun shown(account: FinanceAccount, entries: List<FinanceEntry>, withWaiting: Boolean = false): Long =
        balance(account, entries, withWaiting) - account.held

    private fun counts(e: FinanceEntry, withWaiting: Boolean) = e.status == FinanceEntry.APPROVED || (withWaiting && e.status == FinanceEntry.WAITING)

    /** Income in [entries] (approved), by currency of their accounts. */
    fun income(entries: List<FinanceEntry>, accounts: List<FinanceAccount>, from: String, to: String): Map<String, Long> =
        byCurrency(entries.filter { it.type == FinanceEntry.IN }, accounts, from, to) { it.amount }

    /** Spending in [entries] (approved), refunds taken off, by currency. */
    fun spending(entries: List<FinanceEntry>, accounts: List<FinanceAccount>, from: String, to: String): Map<String, Long> =
        byCurrency(entries.filter { it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND }, accounts, from, to) {
            if (it.type == FinanceEntry.REFUND) -it.amount else it.amount
        }

    private fun byCurrency(list: List<FinanceEntry>, accounts: List<FinanceAccount>, from: String, to: String, value: (FinanceEntry) -> Long) =
        list.filter { it.status == FinanceEntry.APPROVED && it.date >= from && it.date <= to }
            .groupBy { e -> accounts.firstOrNull { it.id == e.account }?.currency ?: "" }
            .mapValues { (_, l) -> l.sumOf(value) }

    /**
     * How [entry] is saved: waiting for approval when the rule says so, otherwise it counts at
     * once; paying an approved request counts at once (it was approved before the spending).
     */
    fun statusFor(settings: FinanceSettings, entry: FinanceEntry, request: MoneyRequest? = null): String =
        if (settings.ruleFor(entry.type).needs(entry.amount) && !coveredBy(request, entry)) FinanceEntry.WAITING else FinanceEntry.APPROVED

    /**
     * What a new payment adds to its request's [MoneyRequest.covered] when the request is what lets it count at once:
     * its amount; 0 when it waits, needs no approval, or is a change (a change never counts again: the database rules
     * count a payment once, when it is made; security review 2026-12-17).
     */
    fun addsToRequest(settings: FinanceSettings, entry: FinanceEntry): Long =
        if (entry.id.isEmpty() && entry.request.isNotEmpty() && entry.status == FinanceEntry.APPROVED && settings.ruleFor(entry.type).needs(entry.amount))
            entry.amount else 0

    /**
     * [contactId]'s entries not written with [name] (a spelling corrected on the contact), to correct with it; not those
     * rejected or cancelled, which are never changed again.
     */
    fun namedOtherwise(entries: List<FinanceEntry>, contactId: String, name: String): List<FinanceEntry> =
        entries.filter { it.contact == contactId && it.contactName.trim() != name.trim() && it.status !in listOf(FinanceEntry.REJECTED, FinanceEntry.CANCELLED) }

    /** Whether [email] may approve [entry] now. */
    fun mayApprove(settings: FinanceSettings, entry: FinanceEntry, email: String): Boolean =
        entry.status == FinanceEntry.WAITING && email !in entry.approvals && !ownWork(settings, entry, email)

    /**
     * Whether [entry] is [email]'s own work, which they may not approve or turn down when the organisation says so:
     * they recorded it, or changed it (security review 2026-12-17).
     */
    fun ownWork(settings: FinanceSettings, entry: FinanceEntry, email: String): Boolean =
        settings.notOwn && (entry.recordedBy == email || email in entry.editors)

    /**
     * Whether [email] may cancel approved [entry] (to correct it): those who approve money, or those who record it
     * where the entry needed no approval (security review 2026-12-17; the database rules say the same).
     */
    fun mayCancel(settings: FinanceSettings, entry: FinanceEntry, approves: Boolean, records: Boolean): Boolean =
        entry.status == FinanceEntry.APPROVED && (approves || (records && !settings.ruleFor(entry.type).needs(entry.amount)))

    /**
     * At most this many lines in an entry or a request: the database rules check and add them up one by one, and more
     * go past their limit of steps for one write (security review 2026-12-17).
     */
    const val MOST_PARTS = 8

    /** [entry] with [email]'s approval: approved once enough have approved. */
    fun approvedBy(settings: FinanceSettings, entry: FinanceEntry, email: String, name: String): FinanceEntry {
        val approvals = entry.approvals + email
        return entry.copy(approvals = approvals, approvedBy = entry.approvedBy + name,
            status = if (approvals.size >= settings.ruleFor(entry.type).needed.coerceAtLeast(1)) FinanceEntry.APPROVED else FinanceEntry.WAITING)
    }

    /** Newest first; the same day, the latest recorded first (ids are not ordered, so the list keeps its order). */
    fun sorted(entries: List<FinanceEntry>): List<FinanceEntry> = entries.sortedByDescending { it.date }

    /** Spent on [lineId] of [budget]: approved payments, less money given back for them. */
    fun spent(budget: Budget, lineId: String, entries: List<FinanceEntry>): Long = linesOf(entries) { it.budget == budget.id && it.budgetLine == lineId }

    /** Spent on [budget] altogether, its lines and anything linked to it without a line. */
    fun spent(budget: Budget, entries: List<FinanceEntry>): Long = linesOf(entries) { it.budget == budget.id }

    /**
     * Spent on [budget], or on its [lineId] when given, leaving out [except] (an entry being
     * changed, so it is not counted twice while the form shows what it leaves).
     */
    fun spentExcept(budget: Budget, lineId: String?, entries: List<FinanceEntry>, except: String): Long =
        linesOf(entries.filter { except.isEmpty() || it.id != except }) { it.budget == budget.id && (lineId == null || it.budgetLine == lineId) }

    /**
     * Payments waiting for approval on [budget], or on its [lineId] when given, leaving out [except]: committed but not
     * yet spent, said apart from what is spent (reviewer, 2026-12-21: pending commitments clearly distinguished).
     */
    fun waitingExcept(budget: Budget, lineId: String?, entries: List<FinanceEntry>, except: String): Long =
        entries.filter { (except.isEmpty() || it.id != except) && it.status == FinanceEntry.WAITING && it.type == FinanceEntry.OUT }
            .sumOf { e -> e.lines.filter { it.budget == budget.id && (lineId == null || it.budgetLine == lineId) }.sumOf { it.amount } }

    /**
     * How far [entry] takes the budgets it pays from over their whole plans, counting approved
     * spending but not [entry] as it was before (0: within them). Only payments go over.
     */
    fun overBudget(entry: FinanceEntry, budgets: List<Budget>, all: List<FinanceEntry>): Long =
        if (entry.type != FinanceEntry.OUT) 0L
        else entry.lines.filter { it.budget.isNotEmpty() }.groupBy { it.budget }.entries.sumOf { (id, parts) ->
            val b = budgets.firstOrNull { it.id == id } ?: return@sumOf 0L
            (spentExcept(b, null, all, entry.id) + parts.sumOf { it.amount } - b.total).coerceAtLeast(0)
        }

    /** [lineId]'s plan in [budget] once [moves] (proposed by a payment, not yet made) are counted. */
    fun plannedWith(budget: Budget, lineId: String, moves: List<LineMove>): Long = budget.planned(lineId) +
        moves.filter { it.budget == budget.id && it.to == lineId }.sumOf { it.amount } - moves.filter { it.budget == budget.id && it.from == lineId }.sumOf { it.amount }

    /** Payments split into more parts than this are linked one by one (the rules check each part's amount and kind). */
    const val MOST_LINES_TO_LINK = 6

    /**
     * [entry] with every part linked to [budget]: to [lineId], or when it is null to the line of
     * the part's kind (none when the budget has no such line). Only payments and money given back
     * are linked; anything else, or one split into too many parts, gives null.
     */
    fun linked(entry: FinanceEntry, budget: Budget, lineId: String?): FinanceEntry? {
        if (entry.type != FinanceEntry.OUT && entry.type != FinanceEntry.REFUND) return null
        if (entry.lines.size > MOST_LINES_TO_LINK) return null
        return entry.copy(lines = entry.lines.map { l ->
            l.copy(purpose = budget.name, budget = budget.id, budgetLine = lineId ?: lineOf(budget, l.kind))
        })
    }

    /**
     * The line of [budget] a payment of [kind] goes to, the same everywhere (entry form, import, linking): the budget's
     * only line, or its one line of that kind. "" when it is not clear (several lines of the kind, or none), so it is
     * asked ("Which line?") and never guessed. Money in takes none: it is raised for the budget, not spent on a line.
     */
    fun lineOf(budget: Budget, kind: String, type: String = FinanceEntry.OUT): String = when {
        type == FinanceEntry.IN || budget.lines.isEmpty() -> ""
        budget.lines.size == 1 -> budget.lines.first().id
        else -> budget.lines.filter { it.kind.isNotEmpty() && it.kind == kind }.singleOrNull()?.id.orEmpty()
    }

    /**
     * Payments named [name] (an event name, no budget) put on the new [budget] made from it: only their parts of that
     * name, each on the line its kind gives ([lineOf]). Money in keeps the name, which its report goes by.
     */
    fun madeBudget(entries: List<FinanceEntry>, name: String, budget: Budget): List<FinanceEntry> =
        entries.filter { e -> (e.type == FinanceEntry.OUT || e.type == FinanceEntry.REFUND) && e.lines.size <= MOST_LINES_TO_LINK &&
            e.lines.any { it.budget.isEmpty() && it.purpose.trim().equals(name.trim(), ignoreCase = true) } }
            .map { e -> e.copy(lines = e.lines.map { l ->
                if (l.budget.isEmpty() && l.purpose.trim().equals(name.trim(), ignoreCase = true)) l.copy(budget = budget.id, purpose = budget.name, budgetLine = lineOf(budget, l.kind))
                else l
            }) }

    /** Event names in the books with no budget of their own (not labels), with how many payments name them. */
    fun eventNames(entries: List<FinanceEntry>, budgets: List<Budget>): List<Pair<String, Int>> =
        entries.filter { it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND }
            .flatMap { e -> e.lines.filter { it.budget.isEmpty() && it.purpose.isNotBlank() }.map { it.purpose.trim() to e.id } }
            .groupBy({ it.first.lowercase() }, { it }).map { (_, list) -> list.first().first to list.map { it.second }.distinct().size }
            .filter { (n, _) -> budgets.none { it.name.trim().equals(n, ignoreCase = true) } }.sortedBy { it.first.lowercase() }

    /** A line an import would take over its plan: by how much once [adding] is in the books. */
    data class OverLine(val budget: Budget, val line: BudgetLine, val over: Long)

    /** Lines that [adding] takes (further) over their plans, counting what [entries] already spent. */
    fun overLines(budgets: List<Budget>, entries: List<FinanceEntry>, adding: List<FinanceEntry>): List<OverLine> =
        budgets.flatMap { b ->
            b.lines.mapNotNull { l ->
                val added = linesOf(adding) { it.budget == b.id && it.budgetLine == l.id }
                val over = spent(b, l.id, entries) + added - b.planned(l.id)
                if (added > 0 && over > 0) OverLine(b, l, over) else null
            }
        }

    /**
     * Payments of [budget] with a part on no line while it has lines (imported before the lines were added, or
     * unclear): each with the line its kind gives ([lineOf]; "" when it must be chosen).
     */
    fun withoutLine(budget: Budget, entries: List<FinanceEntry>): List<Pair<FinanceEntry, String>> =
        if (budget.lines.isEmpty()) emptyList()
        else entries.filter { e -> e.status == FinanceEntry.APPROVED && (e.type == FinanceEntry.OUT || e.type == FinanceEntry.REFUND) &&
            e.lines.size <= MOST_LINES_TO_LINK && e.lines.any { it.budget == budget.id && it.budgetLine.isEmpty() } }
            .map { e -> e to (e.lines.first { it.budget == budget.id && it.budgetLine.isEmpty() }.let { lineOf(budget, it.kind) }) }

    /** [entry] with its parts of [budget] that have no line put on [lineId]; other parts stay as they are. */
    fun onLine(entry: FinanceEntry, budget: Budget, lineId: String): FinanceEntry =
        entry.copy(lines = entry.lines.map { if (it.budget == budget.id && it.budgetLine.isEmpty()) it.copy(budgetLine = lineId) else it })

    private fun linesOf(entries: List<FinanceEntry>, belongs: (EntryLine) -> Boolean): Long =
        entries.filter { it.status == FinanceEntry.APPROVED && (it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND) }
            .sumOf { e -> e.lines.filter(belongs).sumOf { if (e.type == FinanceEntry.REFUND) -it.amount else it.amount } }

    /**
     * What an event or project raised and spent, for its report: the approved entries linked to
     * [budget] (when it has one) or named [purpose]. Money in by who gave it, money out by kind.
     */
    /** Written in reports instead of the name of a contact shown as a well-wisher ([Contact.wellWisher]). */
    const val WELL_WISHER = "@wellwisher"

    /** [entries] as reports show them: a well-wisher's name replaced by [WELL_WISHER] (the books keep the name). */
    fun forReports(entries: List<FinanceEntry>, contacts: List<Contact>): List<FinanceEntry> {
        val hidden = contacts.filter { it.wellWisher }.map { it.id }.toSet()
        return if (hidden.isEmpty()) entries else entries.map { if (it.contact in hidden) it.copy(contactName = WELL_WISHER) else it }
    }

    fun eventReport(entries: List<FinanceEntry>, budget: Budget?, purpose: String): EventReport {
        // A label's report gathers everything carrying it, whatever its budget or year (t-shirts bought once, sold over years).
        fun belongs(l: EntryLine) = (budget != null && l.budget == budget.id) ||
            (purpose.isNotBlank() && (l.purpose.equals(purpose, ignoreCase = true) || l.label.trim().equals(purpose.trim(), ignoreCase = true)))
        val approved = entries.filter { it.status == FinanceEntry.APPROVED }
        val raised = approved.filter { it.type == FinanceEntry.IN }.flatMap { e -> e.lines.filter(::belongs).map { e.contactName to it.amount } }
        val spent = approved.filter { it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND }
            .flatMap { e -> e.lines.filter(::belongs).map { it.kind to if (e.type == FinanceEntry.REFUND) -it.amount else it.amount } }
        val dates = approved.filter { e -> e.lines.any(::belongs) }.map { it.date }
        return EventReport(
            raisedBy = raised.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.toList().sortedByDescending { it.second },
            spentOn = spent.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.toList().filter { it.second != 0L }.sortedByDescending { it.second },
            first = dates.minOrNull().orEmpty(), last = dates.maxOrNull().orEmpty())
    }

    /**
     * The payments under one line of [budget] ([lineId] "" for those linked to the budget without a line), for checking
     * an event report (owner, 2026-11-25): approved payments and money given back, oldest first, each with its amount
     * on that line (given back below zero).
     */
    fun paymentsOn(budget: Budget, lineId: String, entries: List<FinanceEntry>): List<Pair<FinanceEntry, Long>> =
        entries.filter { it.status == FinanceEntry.APPROVED && (it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND) }
            .mapNotNull { e ->
                val on = e.lines.filter { it.budget == budget.id && it.budgetLine == lineId }.sumOf { it.amount }
                if (on == 0L) null else e to if (e.type == FinanceEntry.REFUND) -on else on
            }.sortedBy { it.first.date }

    /** What has been paid for [request] (approved payments linked to it, less money given back). */
    fun paid(request: MoneyRequest, entries: List<FinanceEntry>): Long =
        entries.filter { it.request == request.id && it.status == FinanceEntry.APPROVED }.sumOf { e ->
            when {
                // An advance: what was given to the person.
                request.kind == MoneyRequest.ADVANCE -> if (e.type == FinanceEntry.TRANSFER && e.toAccount == request.advanceAccount) e.amount else 0
                e.type == FinanceEntry.OUT -> e.amount
                e.type == FinanceEntry.REFUND -> -e.amount
                else -> 0
            }
        }

    /**
     * Set aside on [lineId] of [budget] by approved requests not yet closed: what they may still
     * spend there (their line amounts, less what was already paid for them).
     */
    fun setAside(budget: Budget, lineId: String, requests: List<MoneyRequest>, entries: List<FinanceEntry>): Long =
        requests.filter { it.status == FinanceEntry.APPROVED }.sumOf { r ->
            val asked = r.lines.filter { it.budget == budget.id && it.budgetLine == lineId }.sumOf { it.amount }
            val paid = entries.filter { it.request == r.id && it.status == FinanceEntry.APPROVED && (it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND) }
                .sumOf { e -> e.lines.filter { it.budget == budget.id && it.budgetLine == lineId }.sumOf { if (e.type == FinanceEntry.REFUND) -it.amount else it.amount } }
            (asked - paid).coerceAtLeast(0)
        }

    /** An advance: what the person still holds (given, less spent and given back). */
    fun held(request: MoneyRequest, entries: List<FinanceEntry>): Long =
        entries.filter { it.status == FinanceEntry.APPROVED }.sumOf { it.effectOn(request.advanceAccount) }

    /**
     * Whether an approved request lets a new payment ([entry] not saved yet) count at once: within what is left of it.
     * A change to a payment never does (security review 2026-12-17).
     */
    fun coveredBy(request: MoneyRequest?, entry: FinanceEntry): Boolean =
        entry.id.isEmpty() && request != null && request.status == FinanceEntry.APPROVED && request.covered + entry.amount <= request.amount

    /** How a request is saved: waiting for approval, unless the rule needs none for its amount. */
    fun statusFor(settings: FinanceSettings, request: MoneyRequest): String =
        if (settings.approveRequest.needs(request.amount)) FinanceEntry.WAITING else FinanceEntry.APPROVED

    fun mayApprove(settings: FinanceSettings, request: MoneyRequest, email: String): Boolean =
        request.status == FinanceEntry.WAITING && email !in request.approvals && !(settings.notOwn && request.by == email)

    fun approvedBy(settings: FinanceSettings, request: MoneyRequest, email: String, name: String): MoneyRequest {
        val approvals = request.approvals + email
        return request.copy(approvals = approvals, approvedBy = request.approvedBy + name,
            status = if (approvals.size >= settings.approveRequest.needed.coerceAtLeast(1)) FinanceEntry.APPROVED else FinanceEntry.WAITING)
    }

    /** Every event or project named so far, most recent first, for choosing again. */
    fun purposes(entries: List<FinanceEntry>): List<String> =
        sorted(entries).flatMap { e -> e.lines.map { it.purpose } }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

    /** Labels used so far, most recent first, to choose from (written the same way every time). */
    fun labels(entries: List<FinanceEntry>): List<String> =
        sorted(entries).flatMap { e -> e.lines.map { it.label.trim() } }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

    /** What [budget] spent by [by] (kind or label, "" none), approved, less money given back; largest first. */
    fun spentBy(budget: Budget, entries: List<FinanceEntry>, by: (EntryLine) -> String): List<Pair<String, Long>> =
        entries.filter { it.status == FinanceEntry.APPROVED && (it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND) }
            .flatMap { e -> e.lines.filter { it.budget == budget.id }.map { by(it) to if (e.type == FinanceEntry.REFUND) -it.amount else it.amount } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.toList().filter { it.second != 0L }.sortedByDescending { it.second }

    /**
     * Who was paid (or paid) lately in entries of [type] with a part of [kind], most recent first:
     * offered first when choosing again (owner, 2026-11-01: the shop used last for this kind).
     */
    fun recentContacts(entries: List<FinanceEntry>, type: String, kind: String): List<String> =
        sorted(entries).filter { e -> e.type == type && e.contact.isNotEmpty() && (kind.isEmpty() || e.lines.any { it.kind == kind }) }
            .map { it.contact }.distinct()
}

/** One year's money: opening and closing (all accounts), money in by kind and by who gave it, money out by kind, and each event. */
data class YearReport(
    val year: String,
    val opening: Long,
    val closing: Long,
    val incomeByKind: List<Pair<String, Long>>,
    val incomeBy: List<Pair<String, Long>>,
    val spendingByKind: List<Pair<String, Long>>,
    val events: List<Pair<String, EventReport>>,
    val entries: Int
) {
    val income: Long get() = incomeByKind.sumOf { it.second }
    val spending: Long get() = spendingByKind.sumOf { it.second }
    val surplus: Long get() = income - spending
}

/** What an event raised (by who gave it) and spent (by kind), and the first and last day money moved for it. */
data class EventReport(val raisedBy: List<Pair<String, Long>>, val spentOn: List<Pair<String, Long>>, val first: String, val last: String) {
    val raised: Long get() = raisedBy.sumOf { it.second }
    val spent: Long get() = spentOn.sumOf { it.second }
    /** More raised than spent (a surplus), or less (a shortfall, below zero). */
    val surplus: Long get() = raised - spent
}

/** Reads and saves finance (organizations/{org}/finance, contacts, budgets, settings/finance). */
class FinanceSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun entries(orgId: String) = db.collection("organizations/$orgId/finance")
    private fun contacts(orgId: String) = db.collection("organizations/$orgId/contacts")
    private fun settingsDoc(orgId: String) = db.document("organizations/$orgId/settings/finance")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    /**
     * Every money change is written together with its history entry, which names the records it is about ([records],
     * such as "finance/abc"); each record carries the entry's id as "auditId". The database rules refuse a money change
     * without it (security review 2026-12-17, finding 5). [id]: a fixed id, for a removal ("<id>-removed").
     */
    private fun auditRef(orgId: String, id: String? = null) =
        if (id == null) history(orgId) else db.document("organizations/$orgId/auditLog/$id")

    private fun said(actor: Actor, action: String, about: String?, records: List<String>, details: List<String> = emptyList()): Map<String, Any> =
        historyEntry(actor, "member", action, about, details) + ("records" to records)

    /**
     * How requests change when [released] (a payment being cancelled) is given back and [added] (a new payment counted
     * at once) is counted, by request id: their payments listed exactly once and "covered" by exactly their amounts
     * (security review 2026-12-17, round 2; the database rules check both). Read just before the write; if someone
     * changed the request meanwhile, the rules refuse it and saving again reads it afresh.
     */
    private suspend fun paymentChanges(orgId: String, auditId: String, actor: Actor, released: FinanceEntry?, added: FinanceEntry?): Map<String, Map<String, Any>> {
        val ids = listOfNotNull(released?.request, added?.request).filter { it.isNotEmpty() }.distinct()
        return ids.mapNotNull { id ->
            val r = readRequest(id, requests(orgId).document(id).get(Source.SERVER).await().data.orEmpty())
            val giveBack = released?.takeIf { it.request == id && it.id in r.payments }
            val count = added?.takeIf { it.request == id }
            if (giveBack == null && count == null) null
            else id to (mapOf("covered" to r.covered - (giveBack?.amount ?: 0) + (count?.amount ?: 0),
                "payments" to r.payments.filter { it != giveBack?.id } + listOfNotNull(count?.id), "auditId" to auditId) +
                (giveBack?.let { mapOf("released" to it.id) } ?: emptyMap()) + stamp(actor))
        }.toMap()
    }

    /**
     * Every entry, live. [approvedOnly] for those who only see finance (owner, 2026-11-02): entries not
     * approved yet (waiting, sent back, rejected) are the finance team's work, not the books; the
     * database rules refuse them to others, so their query asks for approved entries only.
     */
    fun watchEntries(orgId: String, approvedOnly: Boolean = false): Flow<Result<List<FinanceEntry>>> =
        (if (approvedOnly) entries(orgId).whereEqualTo("status", FinanceEntry.APPROVED) else entries(orgId))
            .watch { s -> s.documents.map { read(it.id, it.data.orEmpty()) } }

    /** Entries sent back for correction (Home's "Your money entries", for everyone who records). */
    fun watchSentBack(orgId: String): Flow<Result<List<FinanceEntry>>> =
        entries(orgId).whereEqualTo("status", FinanceEntry.NOT_APPROVED).watch { s -> s.documents.map { read(it.id, it.data.orEmpty()) } }

    /** The entries [email] recorded (Home's "Your money entries"). */
    fun watchRecordedBy(orgId: String, email: String): Flow<Result<List<FinanceEntry>>> =
        entries(orgId).whereEqualTo("recordedBy", email).watch { s -> s.documents.map { read(it.id, it.data.orEmpty()) } }

    /** Entries waiting for approval (Home's "Waiting for you"). */
    fun watchWaiting(orgId: String): Flow<Result<List<FinanceEntry>>> =
        entries(orgId).whereEqualTo("status", FinanceEntry.WAITING).watch { s -> s.documents.map { read(it.id, it.data.orEmpty()) } }

    /**
     * The money paid to or received from a member of the register, live: entries naming a contact
     * linked to their record (owner, 2026-11-01). Approved only (owner, 2026-11-11: a waiting entry belongs to
     * Finance until approved). Newest first.
     */
    fun watchForMember(orgId: String, memberId: String): Flow<Result<List<FinanceEntry>>> = watchLinked(orgId, "member", memberId)

    /**
     * The money paid to or received from anyone in the register (a member, or someone in People), live: through the
     * contacts linked to them either way. Approved only, newest first.
     */
    fun watchForPerson(orgId: String, id: String): Flow<Result<List<FinanceEntry>>> =
        kotlinx.coroutines.flow.combine(watchLinked(orgId, "member", id), watchLinked(orgId, "person", id)) { a, b ->
            runCatching { FinanceMath.sorted((a.getOrThrow() + b.getOrThrow()).distinctBy { it.id }) }
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun watchLinked(orgId: String, field: String, id: String): Flow<Result<List<FinanceEntry>>> =
        contacts(orgId).whereEqualTo(field, id).watch { s -> s.documents.map { it.id } }
            .flatMapLatest { found ->
                val ids = found.getOrNull()
                when {
                    ids == null -> kotlinx.coroutines.flow.flowOf(Result.failure(found.exceptionOrNull()!!))
                    ids.isEmpty() -> kotlinx.coroutines.flow.flowOf(Result.success(emptyList()))
                    // A member is one or a few contacts; "in" takes up to 30.
                    else -> entries(orgId).whereIn("contact", ids.take(30))
                        .whereEqualTo("status", FinanceEntry.APPROVED).watch { s ->
                        FinanceMath.sorted(s.documents.map { read(it.id, it.data.orEmpty()) })
                    }
                }
            }

    fun watchContacts(orgId: String): Flow<Result<List<Contact>>> = contacts(orgId).watch { s ->
        s.documents.map { Contact(it.id, it.getString("name").orEmpty(), it.getString("detail").orEmpty(), it.getString("place").orEmpty(),
            it.getString("member").orEmpty(), it.getString("importId").orEmpty(), it.getBoolean("wellWisher") == true,
            (it.get("notMembers") as? List<*>)?.filterIsInstance<String>().orEmpty(), it.getString("person").orEmpty(),
            it.getBoolean("notPerson") == true,
            (it.get("values") as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> v?.let { key to it } } }.toMap()) }
            .sortedBy { it.name.lowercase() }
    }

    fun watchSettings(orgId: String): Flow<Result<FinanceSettings>> = settingsDoc(orgId).watch { readSettings(it) }

    private fun requests(orgId: String) = db.collection("organizations/$orgId/requests")

    /** Every request (those who see finance), or only one's own (those who only ask). */
    fun watchRequests(orgId: String, onlyBy: String?): Flow<Result<List<MoneyRequest>>> =
        (if (onlyBy != null) requests(orgId).whereEqualTo("by", onlyBy) else requests(orgId)).watch { q -> q.documents.map { readRequest(it.id, it.data.orEmpty()) } }

    /** Requests waiting for approval (Home's "Waiting for you"). */
    fun watchWaitingRequests(orgId: String): Flow<Result<List<MoneyRequest>>> =
        requests(orgId).whereEqualTo("status", FinanceEntry.WAITING).watch { q -> q.documents.map { readRequest(it.id, it.data.orEmpty()) } }

    /** Asks for money, or changes one's request (it then waits again), said in the history. */
    suspend fun saveRequest(orgId: String, request: MoneyRequest, newContact: Contact?, actor: Actor): ActionResult = attempt(orgId, actor) {
        val isNew = request.id.isEmpty()
        val ref = if (isNew) requests(orgId).document() else requests(orgId).document(request.id)
        val audit = auditRef(orgId)
        db.batch().apply {
            newContact?.let { c -> addContact(this, orgId, c, actor) }
            set(ref, writeRequest(request) + stamp(actor) + ("auditId" to audit.id))
            set(audit, said(actor, if (isNew) "request.added" else "request.changed", request.about, listOf("requests/${ref.id}")))
        }.commit().await()
        // The approvers hear of a new request (the bot reads it and decides who).
        if (isNew && request.status == FinanceEntry.WAITING) Push.tell(orgId, Push.REQUEST, ref.id)
        ActionResult.Done
    }

    /**
     * Approves request [requestId] in [actor]'s name. [moves]: money moved between budget lines to cover it (owner,
     * 2026-11-14), made only by the approval that completes it, in the same step, with the request as the reason.
     */
    suspend fun approveRequest(orgId: String, requestId: String, settings: FinanceSettings, name: String, actor: Actor,
                               moves: List<LineMove> = emptyList()): ActionResult = attempt(orgId, actor) {
        val ref = requests(orgId).document(requestId)
        db.runTransaction { tx ->
            val now = readRequest(requestId, tx.get(ref).data.orEmpty())
            if (FinanceMath.mayApprove(settings, now, actor.email)) {
                val after = FinanceMath.approvedBy(settings, now, actor.email, name)
                val audit = auditRef(orgId)
                tx.update(ref, mapOf("status" to after.status, "approvals" to after.approvals, "approvedBy" to after.approvedBy, "auditId" to audit.id) + stamp(actor))
                if (after.status == FinanceEntry.APPROVED) {
                    moves.groupBy { it.budget }.forEach { (budgetId, theirs) ->
                        val made = theirs.map { mapOf("from" to it.from, "to" to it.to, "amount" to it.amount, "reason" to now.about, "by" to name,
                            "date" to Conditions.today()) }
                        tx.update(budgets(orgId).document(budgetId), mapOf("moves" to FieldValue.arrayUnion(*made.toTypedArray()), "auditId" to audit.id) + stamp(actor))
                    }
                }
                tx.set(audit, said(actor, if (after.status == FinanceEntry.APPROVED) "request.approved" else "request.approval", now.about,
                    listOf("requests/$requestId") + (if (after.status == FinanceEntry.APPROVED) moves.map { "budgets/${it.budget}" }.distinct() else emptyList())))
            }
            null
        }.await()
        Push.tell(orgId, Push.REQUEST, requestId)
        ActionResult.Done
    }

    suspend fun notApproveRequest(orgId: String, request: MoneyRequest, reason: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        val audit = auditRef(orgId)
        db.batch()
            .update(requests(orgId).document(request.id), mapOf("status" to FinanceEntry.NOT_APPROVED, "notApprovedReason" to reason.trim(),
                "auditId" to audit.id) + stamp(actor))
            .set(audit, said(actor, "request.not_approved", request.about, listOf("requests/${request.id}"), listOfNotNull(reason.trim().ifBlank { null })))
            .commit().await()
        Push.tell(orgId, Push.REQUEST, request.id)
        ActionResult.Done
    }

    /** Done: paid, or the advance settled; what was not used goes back to the budget. */
    suspend fun closeRequest(orgId: String, request: MoneyRequest, actor: Actor): ActionResult = attempt(orgId, actor) {
        val audit = auditRef(orgId)
        db.batch()
            .update(requests(orgId).document(request.id), mapOf("status" to MoneyRequest.CLOSED, "auditId" to audit.id) + stamp(actor))
            .set(audit, said(actor, "request.closed", request.about, listOf("requests/${request.id}")))
            .commit().await()
        ActionResult.Done
    }

    /** Removes a request made by mistake (not yet approved), said in the history. */
    suspend fun removeRequest(orgId: String, request: MoneyRequest, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .delete(requests(orgId).document(request.id))
            .set(auditRef(orgId, "${request.id}-removed"), said(actor, "request.removed", request.about, listOf("requests/${request.id}")))
            .commit().await()
        ActionResult.Done
    }

    private fun budgets(orgId: String) = db.collection("organizations/$orgId/budgets")

    fun watchBudgets(orgId: String): Flow<Result<List<Budget>>> = budgets(orgId).watch { s -> s.documents.map { readBudget(it.id, it.data.orEmpty()) } }

    /** Adds or changes a budget (its lines, or a move between lines), said in the history. */
    /** Makes [made] budgets brought in from a file ([BudgetsImport]), in small batches, with one history line. */
    suspend fun importBudgets(orgId: String, made: List<Budget>, actor: Actor): ActionResult = attempt(orgId, actor) {
        // In steps, each with its history entry naming the budgets it makes (the rules want one with every change).
        made.chunked(399).forEach { chunk ->
            val audit = auditRef(orgId)
            db.batch().apply {
                chunk.forEach { set(budgets(orgId).document(it.id), writeBudget(it) + stamp(actor) + ("auditId" to audit.id)) }
                set(audit, said(actor, "finance.budgets.imported", chunk.size.toString(), chunk.map { "budgets/${it.id}" }))
            }.commit().await()
        }
        ActionResult.Done
    }

    /**
     * Removes a budget made by mistake (owner, 2026-11-16), while the organisation is still trying the app and nothing
     * is linked to it (the screen offers it only then; the database allows it only while trying). One history line.
     */
    suspend fun removeBudget(orgId: String, budget: Budget, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .delete(budgets(orgId).document(budget.id))
            .set(auditRef(orgId, "${budget.id}-removed"), said(actor, "budget.removed", budget.name, listOf("budgets/${budget.id}")))
            .commit().await()
        ActionResult.Done
    }

    suspend fun saveBudget(orgId: String, budget: Budget, actor: Actor, action: String): ActionResult = attempt(orgId, actor) {
        val audit = auditRef(orgId)
        db.batch()
            .set(budgets(orgId).document(budget.id), writeBudget(budget) + stamp(actor) + ("auditId" to audit.id))
            .set(audit, said(actor, action, budget.name, listOf("budgets/${budget.id}")))
            .commit().await()
        ActionResult.Done
    }

    /**
     * Records [entry] (new when its id is empty) and, when it is new, a new [contact] in the same
     * step; the history says what was done. Only an entry not approved yet is changed; the change says who made it
     * ([FinanceEntry.changedBy]) and waits for approval again when the rules say so ([FinanceMath.statusFor]).
     */
    /** An id for a new entry, to be saved with [save]'s fixedId. */
    fun newEntryId(orgId: String): String = entries(orgId).document().id

    suspend fun save(orgId: String, entry: FinanceEntry, newContact: Contact?, actor: Actor, about: String,
                     /** A new receipt photo (JPEG), or null to keep or take off what [entry] says. */
                     receipt: ByteArray? = null,
                     /** What it adds to its request's counted amount ([FinanceMath.addsToRequest]), in the same step. */
                     addsToRequest: Long = 0,
                     /**
                      * A correction ([FinanceEntry.replaces]) counted at once: the entry it corrects is cancelled in the
                      * same step, with the correction's reason. Otherwise the correction waits, and its approval cancels it.
                      */
                     cancelsReplaced: Boolean = false,
                     /** A new entry's id chosen beforehand ([newEntryId]), so a record made with it (a fee payment) can name it. */
                     fixedId: String? = null): ActionResult = attempt(orgId, actor) {
        val isNew = entry.id.isEmpty()
        val ref = if (isNew) (fixedId?.let { entries(orgId).document(it) } ?: entries(orgId).document()) else entries(orgId).document(entry.id)
        // Everyone who changes it is kept (they may then not approve it); a new one has none.
        val saved = if (isNew) entry.copy(editors = emptyList()) else entry.copy(editors = (entry.editors + actor.email).distinct())
        val audit = auditRef(orgId)
        // The entry a correction cancels now, and the request that counted it, if any: given back in the same step.
        val replaced = if (cancelsReplaced && entry.replaces.isNotEmpty()) read(entry.replaces, entries(orgId).document(entry.replaces).get(Source.SERVER).await().data.orEmpty()) else null
        val requestChanges = paymentChanges(orgId, audit.id, actor,
            released = replaced?.takeIf { it.request.isNotEmpty() }, added = if (addsToRequest > 0) entry.copy(id = ref.id) else null)
        val records = listOf("finance/${ref.id}") + listOfNotNull(replaced?.let { "finance/${it.id}" }) + requestChanges.keys.map { "requests/$it" }
        db.batch().apply {
            // Paying an approved request: the request counts this payment, once (its list of payments), in the same step;
            // a corrected payment it counted is given back.
            requestChanges.forEach { (id, change) -> update(requests(orgId).document(id), change) }
            if (replaced != null) update(entries(orgId).document(replaced.id), mapOf(
                "status" to FinanceEntry.CANCELLED, "notApprovedReason" to entry.replaceReason, "replacedBy" to ref.id, "auditId" to audit.id) + stamp(actor))
            // The photo apart from the entry, so lists of entries stay light.
            if (receipt != null) set(receipts(orgId).document(ref.id), mapOf("data" to Blob.fromBytes(receipt), "type" to "image/jpeg",
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            else if (!entry.receipt && !isNew) delete(receipts(orgId).document(ref.id))
            newContact?.let { c -> addContact(this, orgId, c, actor) }
            set(ref, write(saved) + stamp(actor) + ("auditId" to audit.id))
            set(audit, said(actor, when {
                entry.replaces.isNotEmpty() && isNew -> "finance.corrected"
                isNew -> "finance.added"
                else -> "finance.changed"
            }, about, records, if (entry.replaces.isNotEmpty() && isNew) listOf(entry.replaceReason) else emptyList()))
        }.commit().await()
        // Waiting for approval: the approvers hear of it.
        if (entry.status == FinanceEntry.WAITING) Push.tell(orgId, Push.ENTRY, ref.id)
        ActionResult.Done
    }

    /**
     * A new contact, written with the entry or request that names it. One said to be a person ([Contact.NEW_PERSON]) is
     * kept in People at once, in "Paid or paying" ([BuiltInGroups.PAYEES]), and linked (owner, 2026-12-01: one network,
     * the recorder's own permission); a shop or organisation stays just a contact.
     */
    private fun addContact(batch: com.google.firebase.firestore.WriteBatch, orgId: String, c: Contact, actor: Actor, importId: String = "") {
        val person = if (c.person == Contact.NEW_PERSON) db.collection("organizations/$orgId/people").document().id.also { id ->
            batch.set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.PAYEES}/people/$id"), mapOf(
                "name" to c.name.trim(), "status" to "current", "member" to false, "since" to Conditions.today(), "until" to "",
                "values" to emptyMap<String, Any>(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            // Their answers to Paid or paying's questions, on their one record in People (owner, 2026-12-06).
            if (c.values.isNotEmpty()) batch.set(db.document("organizations/$orgId/personDetails/$id"), mapOf("values" to c.values,
                "readers" to PeopleGroups.readers(BuiltInGroups.PAYEES), "editors" to listOf(PeopleGroups.editor(BuiltInGroups.PAYEES)),
                "sensitiveReaders" to listOf(PeopleGroups.sensitive(BuiltInGroups.PAYEES)), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        } else c.person
        // A shop, company or office keeps its answers with the contact.
        val ownValues = if (c.person == Contact.NEW_PERSON) emptyMap() else c.values
        batch.set(contacts(orgId).document(c.id), mapOf("name" to c.name.trim(), "detail" to c.detail.trim(), "place" to c.place.trim(), "member" to c.member, "person" to person,
            "notPerson" to c.notPerson, "values" to ownValues, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()) +
            (if (importId.isNotEmpty()) mapOf("importId" to importId) else emptyMap()))
    }

    /**
     * Contacts who are people, kept in People at last (owner, 2026-12-01: "which of your contacts are people?"): each
     * of [chosen] is kept in Paid or paying ([BuiltInGroups.PAYEES]) and linked, so their money shows on their page;
     * each of [notPeople] is marked a shop, company or office, so it is not asked about again.
     */
    suspend fun keepContactsAsPeople(orgId: String, chosen: List<Contact>, notPeople: List<Contact>, actor: Actor): ActionResult = attempt(orgId, actor) {
        notPeople.filter { !it.notPerson }.chunked(400).forEach { chunk ->
            db.batch().apply { chunk.forEach { update(contacts(orgId).document(it.id), mapOf("notPerson" to true) + stamp(actor)) } }.commit().await()
        }
        chosen.filter { it.linkedTo.isEmpty() }.chunked(200).forEach { chunk ->
            db.batch().apply {
                chunk.forEach { c ->
                    val id = db.collection("organizations/$orgId/people").document().id
                    set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.PAYEES}/people/$id"), mapOf(
                        "name" to c.name.trim(), "status" to "current", "member" to false, "since" to "", "until" to "",
                        "values" to emptyMap<String, Any>(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                    update(contacts(orgId).document(c.id), mapOf("person" to id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                }
            }.commit().await()
        }
        if (chosen.isNotEmpty()) history(orgId).set(historyEntry(actor, "member", "contacts.kept", chosen.size.toString())).await()
        ActionResult.Done
    }

    private fun receipts(orgId: String) = db.collection("organizations/$orgId/receipts")

    /** An entry's receipt photo (JPEG). */
    suspend fun receipt(orgId: String, entryId: String): Result<ByteArray> = runCatching {
        receipts(orgId).document(entryId).get().await().getBlob("data")?.toBytes() ?: error("no receipt")
    }

    /** Approves [entry] in [actor]'s name (one of the approvals it needs), in a transaction so two approvers never undo each other. */
    suspend fun approve(orgId: String, entryId: String, settings: FinanceSettings, name: String, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        val ref = entries(orgId).document(entryId)
        db.runTransaction { tx ->
            val now = read(entryId, tx.get(ref).data.orEmpty())
            // A correction: the entry it corrects, read first (a transaction reads before it writes).
            val replaced = now.replaces.takeIf { it.isNotEmpty() }?.let { id -> read(id, tx.get(entries(orgId).document(id)).data.orEmpty()) }
            // The request that counted it, if any: it gives that payment back when the correction completes.
            val replacedRequest = replaced?.request?.takeIf { it.isNotEmpty() }?.let { id -> readRequest(id, tx.get(requests(orgId).document(id)).data.orEmpty()) }
            // Approved meanwhile by someone else, or changed: nothing to add.
            if (FinanceMath.mayApprove(settings, now, actor.email)) {
                val after = FinanceMath.approvedBy(settings, now, actor.email, name)
                val audit = auditRef(orgId)
                // The approval that completes a correction cancels the entry it corrects, with the correction's reason.
                val cancels = after.status == FinanceEntry.APPROVED && replaced?.status == FinanceEntry.APPROVED
                tx.update(ref, mapOf("status" to after.status, "approvals" to after.approvals, "approvedBy" to after.approvedBy, "auditId" to audit.id) + stamp(actor))
                if (cancels) tx.update(entries(orgId).document(now.replaces), mapOf("status" to FinanceEntry.CANCELLED,
                    "notApprovedReason" to now.replaceReason.ifBlank { about }, "replacedBy" to entryId, "auditId" to audit.id) + stamp(actor))
                val givesBack = cancels && replacedRequest != null && replaced!!.id in replacedRequest.payments
                if (givesBack) tx.update(requests(orgId).document(replacedRequest!!.id), mapOf("covered" to replacedRequest.covered - replaced!!.amount,
                    "payments" to replacedRequest.payments.filter { it != replaced.id }, "released" to replaced.id, "auditId" to audit.id) + stamp(actor))
                // Approved: the moves between budget lines it asked for are made now, with who and why.
                if (after.status == FinanceEntry.APPROVED) {
                    now.lineMoves.groupBy { it.budget }.forEach { (budgetId, moves) ->
                        val made = moves.map { mapOf("from" to it.from, "to" to it.to, "amount" to it.amount, "reason" to about, "by" to name,
                            "date" to Conditions.today()) }
                        tx.update(budgets(orgId).document(budgetId), mapOf("moves" to FieldValue.arrayUnion(*made.toTypedArray()), "auditId" to audit.id) + stamp(actor))
                    }
                }
                tx.set(audit, said(actor, if (after.status == FinanceEntry.APPROVED) "finance.approved" else "finance.approval", about,
                    listOf("finance/$entryId") + (if (cancels) listOf("finance/${now.replaces}") else emptyList()) +
                        (if (givesBack) listOf("requests/${replacedRequest!!.id}") else emptyList()) +
                        (if (after.status == FinanceEntry.APPROVED) now.lineMoves.map { "budgets/${it.budget}" }.distinct() else emptyList())))
            }
            null
        }.await()
        Push.tell(orgId, Push.ENTRY, entryId)
        ActionResult.Done
    }

    /**
     * Sent back for correction (the one who recorded it changes it, and it waits again) or, with
     * [reject], rejected (it should not be in the books; kept and said as rejected), with why.
     */
    suspend fun notApprove(orgId: String, entryId: String, reason: String, actor: Actor, about: String, reject: Boolean = false): ActionResult = attempt(orgId, actor) {
        val audit = auditRef(orgId)
        db.batch()
            .update(entries(orgId).document(entryId), mapOf("status" to if (reject) FinanceEntry.REJECTED else FinanceEntry.NOT_APPROVED,
                "notApprovedReason" to reason.trim(), "auditId" to audit.id) + stamp(actor))
            .set(audit, said(actor, if (reject) "finance.rejected" else "finance.not_approved", about, listOf("finance/$entryId"),
                listOfNotNull(reason.trim().ifBlank { null })))
            .commit().await()
        Push.tell(orgId, Push.ENTRY, entryId)
        ActionResult.Done
    }

    /** Cancels an approved entry with [reason]: kept on record, no longer counted (see [FinanceEntry.CANCELLED]). */
    suspend fun cancel(orgId: String, entryId: String, reason: String, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        val audit = auditRef(orgId)
        // A payment its request counted is given back to it in the same step (security review 2026-12-17, round 2).
        val entry = read(entryId, entries(orgId).document(entryId).get(Source.SERVER).await().data.orEmpty())
        val requestChanges = paymentChanges(orgId, audit.id, actor, released = entry.takeIf { it.request.isNotEmpty() }, added = null)
        db.batch().apply {
            requestChanges.forEach { (id, change) -> update(requests(orgId).document(id), change) }
            update(entries(orgId).document(entryId), mapOf("status" to FinanceEntry.CANCELLED, "notApprovedReason" to reason.trim(),
                "auditId" to audit.id) + stamp(actor))
            set(audit, said(actor, "finance.cancelled", about, listOf("finance/$entryId") + requestChanges.keys.map { "requests/$it" },
                listOf(reason.trim())))
        }.commit().await()
        ActionResult.Done
    }

    /** Attaches a receipt photo to an entry that had none (a receipt shared into the app); nothing else changes. */
    suspend fun attachReceipt(orgId: String, entryId: String, receipt: ByteArray, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        val audit = auditRef(orgId)
        db.batch()
            .set(receipts(orgId).document(entryId), mapOf("data" to Blob.fromBytes(receipt), "type" to "image/jpeg",
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .update(entries(orgId).document(entryId), mapOf("receipt" to true, "auditId" to audit.id) + stamp(actor))
            .set(audit, said(actor, "finance.receipt_added", about, listOf("finance/$entryId")))
            .commit().await()
        ActionResult.Done
    }

    /** A paper (bill, slip...) of an entry: its id and kind, and what to remove, its pieces then itself. */
    private class Paper(val id: String, val kind: String, val refs: List<com.google.firebase.firestore.DocumentReference>)

    /** The papers of [entryIds], to be removed with them. */
    private suspend fun papersOf(orgId: String, entryIds: List<String>): List<Paper> =
        entryIds.chunked(30).flatMap { ids ->
            db.collection("organizations/$orgId/documents").whereIn("entry", ids).get().await().documents.map { d ->
                val pieces = (d.getLong("pieces") ?: 0L).toInt()
                Paper(d.id, d.getString("kind").orEmpty(), (0 until pieces).map { d.reference.collection("pieces").document("$it") } + d.reference)
            }
        }

    /**
     * [p] removed in [batch], pieces and all, with its own history entry: the database rules remove a paper only so
     * (security review, round 3), and its pieces only with it (round 4).
     */
    private fun removePaper(batch: com.google.firebase.firestore.WriteBatch, orgId: String, p: Paper, actor: Actor, about: String) {
        p.refs.forEach { batch.delete(it) }
        batch.set(auditRef(orgId, "${p.id}-removed"), said(actor, "finance.document_removed", about, listOf("documents/${p.id}"), listOf(p.kind)))
    }

    /** [papers] removed in batches of whole papers (each with its pieces and its history entry, at most 9 writes). */
    private suspend fun removePapers(orgId: String, papers: List<Paper>, actor: Actor, about: String) {
        papers.chunked(40).forEach { some -> db.batch().apply { some.forEach { removePaper(this, orgId, it, actor, about) } }.commit().await() }
    }

    /** Removes an entry made by mistake, with its papers, said in the history. */
    suspend fun remove(orgId: String, entryId: String, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        val papers = papersOf(orgId, listOf(entryId))
        db.batch()
            .apply { papers.forEach { removePaper(this, orgId, it, actor, about) } }
            .delete(entries(orgId).document(entryId))
            .delete(receipts(orgId).document(entryId))
            .set(auditRef(orgId, "$entryId-removed"), said(actor, "finance.removed", about, listOf("finance/$entryId")))
            .commit().await()
        ActionResult.Done
    }

    /**
     * Brings in [rows] from a file (approved: they are the organisation's past records), each
     * named person or shop becoming a contact unless one with that name exists; one history entry.
     */
    suspend fun importEntries(orgId: String, rows: List<FinanceImport.Row>, known: List<Contact>, actor: Actor,
                              /** A new contact the file says is a person is kept in People, in Paid or paying ([BuiltInGroups.PAYEES]). */
                              keepPeople: Boolean = false,
                              /** Told, once saved, each row's Entry (from the file) -> its new entry's id, so an audit pack's files follow. */
                              saved: (Map<String, String>) -> Unit = {}): ActionResult = attempt(orgId, actor) {
        // Rows come linked when their name is one contact's (FinanceImport.check). A name some
        // contacts share stays as written, linked to nobody (never guessed); a new name becomes one
        // new contact, shared by all its rows.
        val knownNames = known.map { it.name.trim().lowercase() }.toSet()
        fun personMark(row: FinanceImport.Row) = if (keepPeople && row.person == true) Contact.NEW_PERSON else ""
        // Answered "not a person" on the import page: not asked again when sorting contacts.
        fun newContact(id: String, name: String, row: FinanceImport.Row) =
            Contact(id, name, person = personMark(row), notPerson = keepPeople && row.person == false)
        val ids = mutableMapOf<String, String>()
        // Every entry of this import carries its number, so the import can be undone as a whole.
        val importId = FinanceImports.newId()
        val made = mutableMapOf<String, String>()
        val newContacts = mutableListOf<Contact>()
        val entries = rows.map { row ->
            val name = row.entry.contactName.trim()
            val entry = row.entry.copy(importId = importId)
            when {
                // A member of the register: one contact linked to their record, shared by all their rows.
                row.member.isNotEmpty() -> entry.copy(contact = ids.getOrPut("m:" + row.member) {
                    newContactId(orgId).also { newContacts += Contact(it, name, member = row.member) } })
                // Answered "someone new" on the page: one new contact for that name, shared by its rows.
                row.newContact -> entry.copy(contact = ids.getOrPut("new:" + name.lowercase()) {
                    newContactId(orgId).also { newContacts += newContact(it, name, row) } })
                name.isEmpty() || entry.contact.isNotEmpty() || name.lowercase() in knownNames -> entry
                else -> entry.copy(contact = ids.getOrPut(name.lowercase()) { newContactId(orgId).also { newContacts += newContact(it, name, row) } })
            }
        }
        val contactWrites: List<(com.google.firebase.firestore.WriteBatch) -> Unit> =
            newContacts.map { c -> { b: com.google.firebase.firestore.WriteBatch ->
                // Each new contact keeps its import's number: undoing the import removes it too, when nothing else names it.
                if (c.person == Contact.NEW_PERSON) addContact(b, orgId, c, actor, importId)
                else b.set(contacts(orgId).document(c.id), mapOf("name" to c.name, "detail" to "", "place" to "", "member" to c.member, "importId" to importId,
                    "notPerson" to c.notPerson, "updatedBy" to actor.uid,
                    "updatedAt" to FieldValue.serverTimestamp())); Unit } }
        contactWrites.chunked(400).forEach { chunk -> db.batch().apply { chunk.forEach { it(this) } }.commit().await() }
        val refs = entries.mapIndexed { i, _ ->
            entries(orgId).document().also { ref -> rows[i].group.takeIf { it.isNotBlank() }?.let { made[it.trim()] = ref.id } }
        }
        // In steps of 399 entries, each step with its one history entry naming them (the database rules want each money
        // record written with its history entry; security review 2026-12-17).
        entries.indices.chunked(399).forEach { step ->
            val audit = auditRef(orgId)
            db.batch().apply {
                step.forEach { i -> set(refs[i], write(entries[i]) + stamp(actor) + ("auditId" to audit.id)) }
                set(audit, said(actor, "finance.imported", step.size.toString(), step.map { "finance/${refs[it].id}" }))
            }.commit().await()
        }
        saved(made)
        ActionResult.Done
    }

    /**
     * Puts an audit pack's receipts and papers back on the payments just imported ([made]: the pack's Entry -> the
     * new entry's id; see [AuditPack]). One payment at a time, each well under the database's limits, so one file
     * that can't be saved (too large, say) never stops the rest. Returns how many could not be put back.
     */
    suspend fun attachPackFiles(orgId: String, made: Map<String, String>, pack: AuditPack.Read, actor: Actor, actorName: String,
                                today: String): Int {
        var missed = 0
        pack.receipts.filterKeys { it in made }.forEach { (old, photo) ->
            val id = made.getValue(old)
            runCatching {
                val audit = auditRef(orgId)
                db.batch()
                    .set(receipts(orgId).document(id), mapOf("data" to Blob.fromBytes(photo), "type" to "image/jpeg",
                        "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                    .update(entries(orgId).document(id), mapOf("receipt" to true, "auditId" to audit.id) + stamp(actor))
                    // Said by the payment's number in the audit pack (its Entry column), as the pack names it.
                    .set(audit, said(actor, "finance.receipt_added", old, listOf("finance/$id")))
                    .commit().await()
            }.onFailure { missed++ }
        }
        val papers = FinanceDocumentsSource(db)
        pack.papers.filter { it.entry in made }.forEach { p ->
            val type = if (p.pdf) FinanceDocuments.PDF else FinanceDocuments.JPEG
            val d = FinanceDocument(FinanceDocumentsSource.newId(), p.kind, type, AuditPack.paperFileName(p), p.bytes.size, 0,
                entry = made.getValue(p.entry), addedByName = actorName)
            if (p.bytes.isEmpty() || (p.pdf && !FinanceDocuments.looksLikePdf(p.bytes)) ||
                papers.add(orgId, d, p.bytes, actor, today, d.name) !is ActionResult.Done) missed++
        }
        return missed
    }

    /**
     * Undoes an import made by mistake (owner, 2026-11-02: a file imported into the wrong account): removes
     * exactly the entries of [batch], nothing recorded by hand, and [added]: the contacts it added that nothing
     * else names. One history entry says how many and into which account.
     */
    suspend fun undoImport(orgId: String, batch: ImportBatch, added: List<Contact>, actor: Actor, accountName: String): ActionResult = attempt(orgId, actor) {
        // Its history entry first, with a fixed id the database rules look for while the entries are removed in steps
        // (security review 2026-12-17).
        auditRef(orgId, "undo-${batch.key}").set(said(actor, "finance.import_undone", batch.ids.size.toString(), listOf("import/${batch.key}"),
            listOf(accountName))).await()
        // Papers added to those entries since go with them.
        removePapers(orgId, papersOf(orgId, batch.ids), actor, accountName)
        batch.ids.chunked(400).forEach { chunk ->
            db.batch().apply { chunk.forEach { delete(entries(orgId).document(it)) } }.commit().await()
        }
        // Receipts put back from an audit pack go too; one this person may not remove stays, harmless, rather than
        // stopping an undo that is already done.
        runCatching { batch.ids.chunked(400).forEach { chunk -> db.batch().apply { chunk.forEach { delete(receipts(orgId).document(it)) } }.commit().await() } }
        added.chunked(400).forEach { chunk ->
            db.batch().apply { chunk.forEach { delete(contacts(orgId).document(it.id)) } }.commit().await()
        }
        ActionResult.Done
    }

    /**
     * Links past payments to a budget several at a time (owner, 2026-11-01: budgets entered
     * afterwards from the annual reports). Only each part's event or project, budget and line
     * change; amounts, kinds and approvals stay as they are. One history entry.
     */
    suspend fun linkToBudget(orgId: String, linked: List<FinanceEntry>, budget: Budget, actor: Actor): ActionResult = attempt(orgId, actor) {
        // In steps, each with its history entry naming the payments it links (the rules want one with every change).
        linked.chunked(399).forEach { chunk ->
            val audit = auditRef(orgId)
            db.batch().apply {
                chunk.forEach { e -> update(entries(orgId).document(e.id), mapOf("lines" to write(e)["lines"], "auditId" to audit.id) + stamp(actor)) }
                set(audit, said(actor, "finance.linked", chunk.size.toString(), chunk.map { "finance/${it.id}" }, listOf(budget.name)))
            }.commit().await()
        }
        ActionResult.Done
    }

    /**
     * Removes several contacts no entry or request names (Contacts offers it, asked first): the contacts an
     * import added before imports kept their number. One history entry.
     */
    suspend fun removeContacts(orgId: String, unused: List<Contact>, actor: Actor): ActionResult = attempt(orgId, actor) {
        unused.chunked(400).forEach { chunk -> db.batch().apply { chunk.forEach { delete(contacts(orgId).document(it.id)) } }.commit().await() }
        history(orgId).set(historyEntry(actor, "member", "finance.contacts_removed", unused.size.toString())).await()
        ActionResult.Done
    }

    /** Removes a contact added by mistake (the page offers it only while no entry or request names them). */
    suspend fun removeContact(orgId: String, contact: Contact, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .delete(contacts(orgId).document(contact.id))
            .set(history(orgId), historyEntry(actor, "member", "finance.contact_removed", contact.name))
            .commit().await()
        ActionResult.Done
    }

    /**
     * Changes a contact's name, detail or place. Entries keep the name they were recorded with, unless [renameIn] names
     * some (a spelling corrected, owner, 2026-11-15: "Sibghathulla" for "Sibqathulla" in both imported accounts): only
     * their name changes, to the contact's, so amounts and approvals stay and nothing waits again (the database allows
     * exactly that). The contact first, then the entries; if that stops halfway, saving again offers those left.
     */
    suspend fun saveContact(orgId: String, contact: Contact, actor: Actor, renameIn: List<String> = emptyList(), oldName: String = ""): ActionResult =
        attempt(orgId, actor) {
            val name = contact.name.trim()
            contacts(orgId).document(contact.id).set(mapOf("name" to name, "detail" to contact.detail.trim(),
                "place" to contact.place.trim(), "member" to contact.member, "person" to contact.person, "importId" to contact.importId, "wellWisher" to contact.wellWisher,
                "notMembers" to contact.notMembers, "notPerson" to contact.notPerson, "values" to contact.values,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
            if (renameIn.isNotEmpty()) {
                // In steps, each with its history entry naming the entries it corrects (the rules want one with every change).
                renameIn.chunked(399).forEach { chunk ->
                    val audit = auditRef(orgId)
                    db.batch().apply {
                        chunk.forEach { id -> update(entries(orgId).document(id), mapOf("contactName" to name, "auditId" to audit.id) + stamp(actor)) }
                        set(audit, said(actor, "finance.contact_renamed", name, chunk.map { "finance/$it" }, listOf(oldName.trim(), chunk.size.toString())))
                    }.commit().await()
                }
            }
            ActionResult.Done
        }

    /**
     * A contact unlinked from the person it was kept as in Paid or paying ([BuiltInGroups.PAYEES]): that person is
     * taken out of the group too, when no other contact names them and People holds nothing more about them (not a
     * member, no details; the database checks this too). Owner, 2026-12-01: a shop kept as a person by mistake is
     * undone in one step. True when they were taken out; false when they stay (still named elsewhere, or with
     * details in People, which only People changes).
     */
    suspend fun leavePaidOrPaying(orgId: String, personId: String, contactId: String, groupName: String, actor: Actor): Boolean = try {
        val stillNamed = contacts(orgId).whereEqualTo("person", personId).get(Source.SERVER).await().documents.any { it.id != contactId }
        val ref = db.document("organizations/$orgId/roleMembers/${BuiltInGroups.PAYEES}/people/$personId")
        val held = if (stillNamed) null else ref.get(Source.SERVER).await().takeIf { it.exists() && it.getBoolean("member") != true }
        if (held == null) false else {
            db.batch().delete(ref)
                .set(history(orgId), historyEntry(actor, "member", "person.deleted", held.getString("name").orEmpty(), listOf(groupName)))
                .commit().await()
            true
        }
    } catch (error: Exception) {
        // Refused when People holds details about them: they stay, as People decides.
        Log.w("Finance", "Kept in Paid or paying", error)
        false
    }

    /**
     * Removes [account] from the set-up ([after] is the set-up without it), and while trying the app also its
     * [entryIds] with their receipts (owner, 2026-11-08): in small batches, then one history line. In real use an
     * account with entries is closed instead, so its history stays in past reports.
     */
    suspend fun removeAccount(orgId: String, after: FinanceSettings, account: FinanceAccount, entryIds: List<String>, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            removePapers(orgId, papersOf(orgId, entryIds), actor, account.name)
            entryIds.chunked(200).forEach { chunk ->
                db.batch().apply { chunk.forEach { id -> delete(entries(orgId).document(id)); delete(receipts(orgId).document(id)) } }.commit().await()
            }
            val audit = auditRef(orgId)
            db.batch()
                .set(settingsDoc(orgId), writeSettings(after) + stamp(actor) + ("auditId" to audit.id))
                .set(audit, said(actor, "finance.account.removed", account.name, listOf("settings/finance"), listOf(entryIds.size.toString())))
                .commit().await()
            ActionResult.Done
        }

    /** Saves the finance set-up, said in the history. */
    suspend fun saveSettings(orgId: String, settings: FinanceSettings, actor: Actor, change: String): ActionResult = attempt(orgId, actor) {
        val audit = auditRef(orgId)
        db.batch()
            .set(settingsDoc(orgId), writeSettings(settings) + stamp(actor) + ("auditId" to audit.id))
            .set(audit, said(actor, "finance.setup", change.ifBlank { null }, listOf("settings/finance")))
            .commit().await()
        ActionResult.Done
    }

    fun newContactId(orgId: String): String = contacts(orgId).document().id

    private fun stamp(actor: Actor): Map<String, Any> = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(e: FinanceEntry): Map<String, Any?> = mapOf(
            "type" to e.type, "date" to e.date, "account" to e.account,
            "lines" to e.lines.map { mapOf("amount" to it.amount, "kind" to it.kind, "purpose" to it.purpose, "budget" to it.budget, "budgetLine" to it.budgetLine,
                "label" to it.label.trim()) },
            // Kept whole, so the rules can check the approval limits.
            "amount" to e.amount,
            "toAccount" to e.toAccount, "toAmount" to e.toAmount, "contact" to e.contact, "contactName" to e.contactName,
            "reference" to e.reference, "note" to e.note, "status" to e.status, "approvals" to e.approvals, "approvedBy" to e.approvedBy,
            "notApprovedReason" to e.notApprovedReason, "recordedBy" to e.recordedBy, "recordedByName" to e.recordedByName,
            "refundOf" to e.refundOf, "request" to e.request, "receipt" to e.receipt, "imported" to e.imported, "importId" to e.importId,
            "values" to e.values, "overBudget" to e.overBudget,
            "bankPaid" to e.bankPaid, "bankMadeBy" to e.bankMadeBy, "bankApprovedBy" to e.bankApprovedBy, "bankSignedBy" to e.bankSignedBy,
            "lineMoves" to e.lineMoves.map { mapOf("budget" to it.budget, "from" to it.from, "to" to it.to, "amount" to it.amount) },
            "editors" to e.editors, "replaces" to e.replaces, "replaceReason" to e.replaceReason
        )

        fun read(id: String, d: Map<String, Any?>): FinanceEntry {
            fun text(k: String) = d[k] as? String ?: ""
            fun strings(k: String) = (d[k] as? List<*>).orEmpty().filterIsInstance<String>()
            fun long(v: Any?) = (v as? Number)?.toLong() ?: 0L
            return FinanceEntry(
                id = id, type = text("type"), date = text("date"), account = text("account"),
                lines = (d["lines"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map {
                    EntryLine(long(it["amount"]), it["kind"] as? String ?: "", it["purpose"] as? String ?: "",
                        it["budget"] as? String ?: "", it["budgetLine"] as? String ?: "", it["label"] as? String ?: "")
                },
                toAccount = text("toAccount"), toAmount = long(d["toAmount"]), contact = text("contact"), contactName = text("contactName"),
                reference = text("reference"), note = text("note"), status = text("status").ifEmpty { FinanceEntry.APPROVED },
                approvals = strings("approvals"), approvedBy = strings("approvedBy"), notApprovedReason = text("notApprovedReason"),
                recordedBy = text("recordedBy"), recordedByName = text("recordedByName"), refundOf = text("refundOf"), request = text("request"), receipt = d["receipt"] == true, imported = d["imported"] == true, importId = text("importId"),
                values = (d["values"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String && v != null) k to v else null }.toMap(),
                overBudget = long(d["overBudget"]),
                bankPaid = text("bankPaid"), bankMadeBy = text("bankMadeBy"), bankApprovedBy = strings("bankApprovedBy"), bankSignedBy = strings("bankSignedBy"),
                changedAt = (d["updatedAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L,
                lineMoves = (d["lineMoves"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map {
                    LineMove(it["budget"] as? String ?: "", it["from"] as? String ?: "", it["to"] as? String ?: "", long(it["amount"]))
                },
                editors = strings("editors"), replaces = text("replaces"), replaceReason = text("replaceReason"), replacedBy = text("replacedBy")
            )
        }

        fun writeRequest(r: MoneyRequest): Map<String, Any?> = mapOf(
            "kind" to r.kind, "date" to r.date, "about" to r.about,
            "lines" to r.lines.map { mapOf("amount" to it.amount, "kind" to it.kind, "purpose" to it.purpose, "budget" to it.budget, "budgetLine" to it.budgetLine,
                "label" to it.label.trim()) },
            "amount" to r.amount, "by" to r.by, "byName" to r.byName, "contact" to r.contact, "contactName" to r.contactName,
            "note" to r.note, "status" to r.status, "approvals" to r.approvals, "approvedBy" to r.approvedBy, "notApprovedReason" to r.notApprovedReason
        )

        fun readRequest(id: String, d: Map<String, Any?>): MoneyRequest {
            fun text(k: String) = d[k] as? String ?: ""
            fun strings(k: String) = (d[k] as? List<*>).orEmpty().filterIsInstance<String>()
            return MoneyRequest(id, text("kind").ifEmpty { MoneyRequest.REQUEST }, text("date"), text("about"),
                lines = (d["lines"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map {
                    EntryLine((it["amount"] as? Number)?.toLong() ?: 0, it["kind"] as? String ?: "", it["purpose"] as? String ?: "",
                        it["budget"] as? String ?: "", it["budgetLine"] as? String ?: "", it["label"] as? String ?: "")
                },
                by = text("by"), byName = text("byName"), contact = text("contact"), contactName = text("contactName"), note = text("note"),
                status = text("status").ifEmpty { FinanceEntry.WAITING }, approvals = strings("approvals"), approvedBy = strings("approvedBy"),
                notApprovedReason = text("notApprovedReason"), covered = (d["covered"] as? Number)?.toLong() ?: 0,
                payments = strings("payments"))
        }

        fun writeBudget(b: Budget): Map<String, Any?> = mapOf(
            "name" to b.name, "names" to OtherNames.write(b.names), "kind" to b.kind, "from" to b.from, "to" to b.to,
            "lines" to b.lines.map { mapOf("id" to it.id, "name" to it.name, "kind" to it.kind, "amount" to it.amount,
                "count" to it.count, "times" to it.times, "each" to it.each, "unit" to it.unit, "timesUnit" to it.timesUnit) },
            "moves" to b.moves.map { mapOf("from" to it.from, "to" to it.to, "amount" to it.amount, "reason" to it.reason, "by" to it.by, "date" to it.date) },
            // The whole plan, kept flat for anyone reading the database directly.
            "total" to b.total, "amount" to b.amount, "quarters" to b.quarters,
            "decision" to b.decision, "decisionMeeting" to b.decisionMeeting, "note" to b.note, "closed" to b.closed, "programme" to b.programme,
            "changes" to b.changes.map { mapOf("date" to it.date, "by" to it.by, "before" to it.before, "after" to it.after,
                "decision" to it.decision, "meeting" to it.meeting) }
        )

        fun readBudget(id: String, d: Map<String, Any?>): Budget {
            fun maps(k: String) = (d[k] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            fun long(v: Any?) = (v as? Number)?.toLong() ?: 0L
            fun text(m: Map<*, *>, k: String) = m[k] as? String ?: ""
            return Budget(id, d["name"] as? String ?: "", d["kind"] as? String ?: Budget.EVENT, d["from"] as? String ?: "", d["to"] as? String ?: "",
                // Lines saved before the calculation was general were "per person, per day" (people, days).
                lines = maps("lines").map { BudgetLine(text(it, "id"), text(it, "name"), text(it, "kind"), long(it["amount"]),
                    long(it["count"] ?: it["people"]).toInt(), long(it["times"] ?: it["days"]).toInt(), long(it["each"]),
                    text(it, "unit").ifEmpty { if (it["people"] != null && long(it["each"]) > 0) BudgetLine.PEOPLE else "" },
                    text(it, "timesUnit").ifEmpty { if (it["days"] != null && long(it["each"]) > 0) BudgetLine.DAYS else "" }) },
                moves = maps("moves").map { BudgetMove(text(it, "from"), text(it, "to"), long(it["amount"]), text(it, "reason"), text(it, "by"), text(it, "date")) },
                decision = d["decision"] as? String ?: "", note = d["note"] as? String ?: "", closed = d["closed"] == true,
                amount = long(d["amount"]), decisionMeeting = d["decisionMeeting"] as? String ?: "",
                quarters = (d["quarters"] as? List<*>).orEmpty().map { long(it) }.takeIf { it.size == 4 }.orEmpty(),
                programme = d["programme"] as? String ?: "",
                changes = maps("changes").map { BudgetChange(text(it, "date"), text(it, "by"), long(it["before"]), long(it["after"]),
                    text(it, "decision"), text(it, "meeting")) },
                names = OtherNames.read(d["names"]))
        }

        private fun writeRule(r: ApprovalRule) = mapOf("on" to r.on, "from" to r.from, "needed" to r.needed)
        private fun readRule(v: Any?): ApprovalRule = (v as? Map<*, *>)?.let {
            ApprovalRule(it["on"] == true, (it["from"] as? Number)?.toLong() ?: 0, (it["needed"] as? Number)?.toInt() ?: 1)
        } ?: ApprovalRule()

        fun writeSettings(s: FinanceSettings): Map<String, Any?> = mapOf(
            "accounts" to s.accounts.map { a ->
                mapOf("id" to a.id, "name" to a.name, "cash" to a.cash, "bank" to a.bank, "number" to a.number, "currency" to a.currency,
                    "opening" to a.opening, "openingDate" to a.openingDate, "held" to a.held, "closed" to a.closed)
            },
            "incomeKinds" to s.incomeKinds, "spendingKinds" to s.spendingKinds, "hiddenKinds" to s.hiddenKinds,
            // Kept by type, as the entries name them, so the rules find an entry's rule directly.
            "approve" to mapOf(FinanceEntry.IN to writeRule(s.approveIn), FinanceEntry.OUT to writeRule(s.approveOut),
                FinanceEntry.TRANSFER to writeRule(s.approveTransfer), FinanceEntry.REFUND to writeRule(s.approveIn)),
            "notOwn" to s.notOwn,
            "requestsOn" to s.requestsOn, "advancesOn" to s.advancesOn, "claimsOn" to s.claimsOn,
            "approveRequest" to writeRule(s.approveRequest), "importOn" to s.importOn,
            "budgetFrom" to s.budgetFrom, "undoDays" to s.undoDays,
            "fields" to FormFields.toStored(s.questions.fields), "budgetRequired" to s.budgetRequired,
            "bankRolesOn" to s.bankRolesOn, "bankRule" to s.bankRule, "billOver" to s.billOver, "billFrom" to s.billFrom,
            "bankHolders" to s.bankHolders.map { h -> mapOf("id" to h.id, "role" to h.role, "name" to h.name, "member" to h.member, "contact" to h.contact,
                "from" to h.from, "until" to h.until, "decision" to h.decision, "account" to h.account, "decisionMeeting" to h.decisionMeeting) }
        )

        fun readSettings(doc: DocumentSnapshot): FinanceSettings = readSettings(doc.data.orEmpty())

        fun readSettings(d: Map<String, Any?>): FinanceSettings {
            fun strings(k: String) = (d[k] as? List<*>).orEmpty().filterIsInstance<String>()
            val approve = d["approve"] as? Map<*, *>
            return FinanceSettings(
                accounts = (d["accounts"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { a ->
                    val id = a["id"] as? String ?: return@mapNotNull null
                    FinanceAccount(id, a["name"] as? String ?: "", a["cash"] == true, a["bank"] as? String ?: "", a["number"] as? String ?: "",
                        a["currency"] as? String ?: "MVR", (a["opening"] as? Number)?.toLong() ?: 0, a["openingDate"] as? String ?: "",
                        (a["held"] as? Number)?.toLong() ?: 0, a["closed"] == true)
                },
                incomeKinds = strings("incomeKinds"), spendingKinds = strings("spendingKinds"), hiddenKinds = strings("hiddenKinds"),
                approveIn = readRule(approve?.get(FinanceEntry.IN)), approveOut = readRule(approve?.get(FinanceEntry.OUT)),
                approveTransfer = readRule(approve?.get(FinanceEntry.TRANSFER)),
                notOwn = d["notOwn"] != false,
                requestsOn = d["requestsOn"] == true, advancesOn = d["advancesOn"] == true, claimsOn = d["claimsOn"] == true,
                approveRequest = (d["approveRequest"] as? Map<*, *>)?.let { readRule(it) } ?: ApprovalRule(on = true),
                importOn = d["importOn"] == true,
                questions = MemberForm(FormFields.fromStored(d["fields"])),
                budgetRequired = d["budgetRequired"] != false,
                budgetFrom = d["budgetFrom"] as? String ?: "",
                undoDays = (d["undoDays"] as? Number)?.toInt()?.takeIf { it in FinanceImports.UNDO_CHOICES } ?: FinanceImports.UNDO_DAYS,
                bankRolesOn = d["bankRolesOn"] == true, bankRule = d["bankRule"] as? String ?: "",
                billOver = (d["billOver"] as? Number)?.toLong()?.coerceAtLeast(0) ?: 0, billFrom = d["billFrom"] as? String ?: "",
                bankHolders = (d["bankHolders"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { h ->
                    fun t(k: String) = h[k] as? String ?: ""
                    if (t("id").isEmpty()) null else BankHolder(t("id"), t("role"), t("name"), t("member"), t("contact"), t("from"), t("until"), t("decision"), t("account"), t("decisionMeeting"))
                }
            )
        }
    }
}

/**
 * Whether this person sees entries not approved yet (waiting, sent back, rejected): the finance team,
 * those who record, approve, manage budgets or set up finance. Others who see finance see the
 * approved books only (the database rules agree: [FinanceSource.watchEntries]).
 */
fun seesUnapproved(m: Membership): Boolean =
    listOf(Permission.RecordFinance, Permission.ApproveFinance, Permission.ManageBudgets, Permission.SetUpFinance).any { m.can(it.id) }

/**
 * "Your money entries" on Home, for those who record money (owner, 2026-11-02), most urgent first:
 * entries sent back for correction (anyone who records may correct them), this person's entries
 * decided since they last looked, and theirs still waiting for approval.
 */
/**
 * What one person has to do in finance, kept apart from what they only see waiting for someone else (reviewer, build
 * 306: the recorder's own entry waiting for approval showed under "Needs attention", "Needs you today" and "Waiting for
 * you", with "Open them to approve" they may not do). One rule for Finance, Home, Inbox and its badge.
 * To do: entries and requests [email] may approve now (not their own work, not already approved by them), entries sent
 * back to them to correct, and approved requests to pay for those who record money. Only seen: their own entries and
 * requests waiting for someone else, and the others' waiting ones that they may not decide.
 */
data class FinanceDuties(
    val toApprove: Int = 0,
    val toCorrect: Int = 0,
    val requestsToDecide: Int = 0,
    val requestsToPay: Int = 0,
    val mineWaiting: Int = 0,
    val othersWaiting: Int = 0,
    val myRequestsWaiting: Int = 0,
    val otherRequestsWaiting: Int = 0
) {
    val toDo: Int get() = toApprove + toCorrect + requestsToDecide + requestsToPay

    companion object {
        fun of(settings: FinanceSettings, entries: List<FinanceEntry>, requests: List<MoneyRequest>, email: String,
               approves: Boolean, records: Boolean): FinanceDuties {
            val waiting = entries.filter { it.status == FinanceEntry.WAITING }
            val approvable = if (approves) waiting.filter { FinanceMath.mayApprove(settings, it, email) } else emptyList()
            val mine = waiting.filter { it !in approvable && (it.recordedBy == email || email in it.editors) }
            val waitingRequests = requests.filter { it.status == FinanceEntry.WAITING }
            val decidable = if (approves) waitingRequests.filter { FinanceMath.mayApprove(settings, it, email) } else emptyList()
            val myRequests = waitingRequests.filter { it !in decidable && it.by == email }
            return FinanceDuties(
                toApprove = approvable.size,
                toCorrect = if (records) entries.count { it.status == FinanceEntry.NOT_APPROVED && (it.recordedBy == email || email in it.editors) } else 0,
                requestsToDecide = decidable.size,
                requestsToPay = if (records) requests.count { it.status == FinanceEntry.APPROVED } else 0,
                mineWaiting = mine.size,
                othersWaiting = waiting.size - approvable.size - mine.size,
                myRequestsWaiting = myRequests.size,
                otherRequestsWaiting = waitingRequests.size - decidable.size - myRequests.size
            )
        }
    }
}

data class MyMoney(val toCorrect: List<FinanceEntry>, val decided: List<FinanceEntry>, val waiting: List<FinanceEntry>) {
    val isEmpty: Boolean get() = toCorrect.isEmpty() && decided.isEmpty() && waiting.isEmpty()

    companion object {
        /** From the entries sent back, the ones [email] recorded, and when they last looked ([seen], milliseconds). */
        fun of(sentBack: List<FinanceEntry>, mine: List<FinanceEntry>, seen: Long): MyMoney = MyMoney(
            toCorrect = FinanceMath.sorted(sentBack.filter { it.status == FinanceEntry.NOT_APPROVED }),
            decided = FinanceMath.sorted(mine.filter {
                // Decided by someone: approved by an approver (not counted at once without approval) or rejected.
                ((it.status == FinanceEntry.APPROVED && it.approvedBy.isNotEmpty()) || it.status == FinanceEntry.REJECTED) &&
                    !it.imported && it.changedAt > seen
            }),
            waiting = FinanceMath.sorted(mine.filter { it.status == FinanceEntry.WAITING })
        )
    }
}
