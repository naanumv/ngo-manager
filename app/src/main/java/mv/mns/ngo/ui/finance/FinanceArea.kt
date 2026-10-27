package mv.mns.ngo.ui.finance

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken

/** Where the person is inside Finance. */
private sealed interface Place {
    data object Home : Place
    data class Account(val id: String) : Place
    data class Entries(val filter: EntryFilter) : Place
    data class Entry(val id: String) : Place
    data class Form(val start: FinanceEntry) : Place
    data class NotApprove(val id: String) : Place
    data object Setup : Place
    data object Budgets : Place
    data class Budget(val id: String) : Place
    data class BudgetEdit(val id: String?) : Place
    data class Move(val id: String) : Place
    /** An event's report: from its budget, or (no budget) from the entries named [purpose]. */
    data class Report(val budget: String?, val purpose: String) : Place
}

/**
 * Finance (step 1): the accounts and their balances, money in and out, transfers and refunds,
 * approval as the organisation set it, the entries with a filter, and the set-up. Everything is
 * live: what anyone records or approves shows at once.
 */
@Composable
fun FinanceArea(
    membership: Membership,
    actor: Actor,
    /** This person's name, said with their approvals. */
    myName: String,
    onBack: () -> Unit,
    /** Opened from Home's "Waiting for you": straight at the entries waiting for approval. */
    startAtWaiting: Boolean = false,
    source: FinanceSource = FinanceSource()
) {
    val orgId = membership.orgId
    val canRecord = membership.can(Permission.RecordFinance.id)
    val canApprove = membership.can(Permission.ApproveFinance.id)
    val canSetUp = membership.can(Permission.SetUpFinance.id)
    val canBudget = membership.can(Permission.ManageBudgets.id)
    var budgets by remember { mutableStateOf<List<Budget>>(emptyList()) }
    var settings by remember { mutableStateOf<FinanceSettings?>(null) }
    var entries by remember { mutableStateOf<List<FinanceEntry>?>(null) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var place by remember { mutableStateOf<Place>(if (startAtWaiting) Place.Entries(EntryFilter(status = FinanceEntry.WAITING)) else Place.Home) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        source.watchSettings(orgId).collect { answer -> answer.fold({ settings = it }, { problem = messageForDatabaseError(it) }) }
    }
    LaunchedEffect(reload) {
        source.watchEntries(orgId).collect { answer -> answer.fold({ entries = it; problem = null }, { problem = messageForDatabaseError(it) }) }
    }
    LaunchedEffect(reload) { source.watchContacts(orgId).collect { answer -> answer.getOrNull()?.let { contacts = it } } }
    LaunchedEffect(reload) { source.watchBudgets(orgId).collect { answer -> answer.getOrNull()?.let { budgets = it } } }

    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }
    fun go(to: Place) { notice = null; place = to }

    val s = settings
    val all = entries
    if (s == null || all == null) {
        BackHandler(onBack = onBack)
        ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_heading)) }, rows = listOf(
            ClassicRow.Line("loading", problem?.let { stringResource(it) } ?: stringResource(R.string.working), error = problem != null, live = true),
            if (problem != null) ClassicRow.Action("again", stringResource(R.string.check_again)) { problem = null; reload++ }
            else ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack)))
        return
    }
    val today = Conditions.today()
    val context = LocalContext.current

    when (val shown = place) {
        Place.Home -> {
            BackHandler(onBack = onBack)
            FinanceHome(s, all, canRecord, canSetUp, busy, notice, returnTo,
                onBudgets = if (budgets.isNotEmpty() || canBudget) ({ returnTo = "budgets"; go(Place.Budgets) }) else null,
                onAccount = { returnTo = it; go(Place.Account(it)) },
                onRecord = { type -> returnTo = "record-$type"; go(Place.Form(newEntry(type, s, today, actor, myName))) },
                onEntries = { filter -> returnTo = if (filter.status.isNotEmpty()) "waiting" else "entries"; go(Place.Entries(filter)) },
                onSetup = { returnTo = "setup"; go(Place.Setup) },
                onBack = onBack)
        }
        is Place.Account -> {
            BackHandler { go(Place.Home) }
            val account = s.account(shown.id)
            if (account == null) { LaunchedEffect(Unit) { go(Place.Home) }; return }
            AccountPage(account, s, all,
                onEntry = { returnTo = it; go(Place.Entry(it)) },
                onBack = { go(Place.Home) })
        }
        is Place.Entries -> {
            BackHandler { go(Place.Home) }
            EntriesPage(shown.filter, s, all, contacts, returnTo,
                onFilter = { place = Place.Entries(it) },
                onEntry = { returnTo = it; go(Place.Entry(it)) },
                onBack = { go(Place.Home) })
        }
        is Place.Entry -> {
            val back = { go(Place.Home) }
            BackHandler(enabled = !busy, onBack = back)
            // As it is now; gone (removed by someone): back to Finance.
            val entry = all.firstOrNull { it.id == shown.id }
            if (entry == null) { LaunchedEffect(Unit) { back() }; return }
            val about = entrySummary(entry, s)
            EntryPage(entry, s, all, busy, notice,
                canApprove = canApprove && FinanceMath.mayApprove(s, entry, actor.email),
                whyNotMe = when {
                    !canApprove || entry.status != FinanceEntry.WAITING -> null
                    actor.email in entry.approvals -> R.string.finance_already_approved
                    s.notOwn && entry.recordedBy == actor.email -> R.string.finance_not_own
                    else -> null
                },
                canChange = canRecord,
                canRemove = (canRecord && entry.status != FinanceEntry.APPROVED) || canApprove,
                onApprove = { run(R.string.finance_approved_done, { source.approve(orgId, entry.id, s, myName, actor, about) }) {} },
                onNotApprove = { go(Place.NotApprove(entry.id)) },
                onChange = { go(Place.Form(entry)) },
                onRefund = if (canRecord && entry.type == FinanceEntry.OUT && entry.status == FinanceEntry.APPROVED) ({
                    go(Place.Form(entry.copy(id = "", type = FinanceEntry.REFUND, date = today, refundOf = entry.id, reference = "", note = "",
                        status = FinanceEntry.APPROVED, approvals = emptyList(), approvedBy = emptyList(), notApprovedReason = "",
                        recordedBy = actor.email, recordedByName = myName)))
                }) else null,
                onRemove = { run(R.string.finance_removed, { source.remove(orgId, entry.id, actor, about) }) { returnTo = null; place = Place.Home } },
                onBack = back)
        }
        is Place.NotApprove -> {
            BackHandler(enabled = !busy) { go(Place.Entry(shown.id)) }
            val entry = all.firstOrNull { it.id == shown.id }
            if (entry == null) { LaunchedEffect(Unit) { go(Place.Home) }; return }
            val about = entrySummary(entry, s)
            NotApprovePage(about, busy, notice,
                onSend = { reason ->
                    run(R.string.finance_not_approved_done, { source.notApprove(orgId, entry.id, reason, actor, about) }) {
                        place = Place.Entry(entry.id)
                    }
                },
                onCancel = { go(Place.Entry(shown.id)) })
        }
        is Place.Form -> {
            val existing = shown.start.id.takeIf { it.isNotEmpty() }
            val back = { if (existing != null) go(Place.Entry(existing)) else go(Place.Home) }
            BackHandler(enabled = !busy, onBack = back)
            EntryForm(shown.start, s, contacts, FinanceMath.purposes(all), budgets.filter { !it.closed }, busy, notice,
                newContactId = { source.newContactId(orgId) },
                onSave = { entry, newContact ->
                    // Saved waiting for approval when the organisation's rule says so; a change starts its approvals afresh.
                    val saved = entry.copy(status = FinanceMath.statusFor(s, entry), approvals = emptyList(), approvedBy = emptyList(),
                        notApprovedReason = "")
                    val summary = summaryText(context, saved, s, newContact?.name ?: saved.contactName)
                    run(if (saved.status == FinanceEntry.WAITING) R.string.finance_saved_waiting else R.string.finance_saved,
                        { source.save(orgId, saved, newContact, actor, summary) }) {
                        returnTo = existing
                        place = if (existing != null) Place.Entry(existing) else Place.Home
                    }
                },
                onCancel = back)
        }
        Place.Budgets -> {
            BackHandler { go(Place.Home) }
            BudgetsPage(budgets, all, canBudget, returnTo,
                others = FinanceMath.purposes(all).filter { p -> budgets.none { it.name.equals(p, ignoreCase = true) } },
                onBudget = { returnTo = it; go(Place.Budget(it)) },
                onOther = { p -> returnTo = "p-$p"; go(Place.Report(null, p)) },
                onAdd = { go(Place.BudgetEdit(null)) },
                onBack = { go(Place.Home) })
        }
        is Place.Budget -> {
            BackHandler(enabled = !busy) { go(Place.Budgets) }
            val b = budgets.firstOrNull { it.id == shown.id }
            if (b == null) { LaunchedEffect(Unit) { go(Place.Budgets) }; return }
            BudgetPage(b, all, canBudget, busy, notice,
                onChange = { go(Place.BudgetEdit(b.id)) },
                onMove = { go(Place.Move(b.id)) },
                onReport = { go(Place.Report(b.id, b.name)) },
                onBack = { go(Place.Budgets) })
        }
        is Place.BudgetEdit -> {
            val existing = shown.id?.let { id -> budgets.firstOrNull { it.id == id } }
            val back = { if (existing != null) go(Place.Budget(existing.id)) else go(Place.Budgets) }
            BackHandler(enabled = !busy, onBack = back)
            BudgetEditPage(existing, s, busy, notice,
                onSave = { b -> run(R.string.finance_saved, { source.saveBudget(orgId, b, actor, if (existing == null) "budget.added" else "budget.changed") }) {
                    returnTo = b.id; place = Place.Budget(b.id)
                } },
                onCancel = back)
        }
        is Place.Move -> {
            BackHandler(enabled = !busy) { go(Place.Budget(shown.id)) }
            val b = budgets.firstOrNull { it.id == shown.id }
            if (b == null) { LaunchedEffect(Unit) { go(Place.Budgets) }; return }
            MovePage(b, all, myName, busy, notice,
                onSave = { move -> run(R.string.finance_moved, { source.saveBudget(orgId, b.copy(moves = b.moves + move), actor, "budget.moved") }) {
                    place = Place.Budget(b.id)
                } },
                onCancel = { go(Place.Budget(shown.id)) })
        }
        is Place.Report -> {
            val b = shown.budget?.let { id -> budgets.firstOrNull { it.id == id } }
            val back = { if (b != null) go(Place.Budget(b.id)) else go(Place.Budgets) }
            BackHandler(onBack = back)
            // The currency of the accounts the event's money went through (the first one).
            val currency = all.firstOrNull { e -> e.lines.any { (b != null && it.budget == b.id) || it.purpose.equals(shown.purpose, ignoreCase = true) } }
                ?.let { s.account(it.account)?.currency }.orEmpty()
            val title = stringResource(R.string.finance_report_title, b?.name ?: shown.purpose)
            mv.mns.ngo.ui.meetings.MinutesPage(title, reportLines(b?.name ?: shown.purpose, b, shown.purpose, all, currency), null, onBack = back)
        }
        Place.Setup -> {
            BackHandler(enabled = !busy) { go(Place.Home) }
            FinanceSetupArea(s, all, busy, notice,
                onSave = { after, change -> run(R.string.access_saved, { source.saveSettings(orgId, after, actor, change) }) {} },
                onBack = { go(Place.Home) })
        }
    }
}

/** A new entry of [type], dated today, from the first open account. */
private fun newEntry(type: String, s: FinanceSettings, today: String, actor: Actor, myName: String) = FinanceEntry(
    id = "", type = type, date = today, account = s.openAccounts.firstOrNull()?.id.orEmpty(),
    lines = listOf(mv.mns.ngo.data.EntryLine(0)), recordedBy = actor.email, recordedByName = myName,
    toAccount = if (type == FinanceEntry.TRANSFER) s.openAccounts.getOrNull(1)?.id.orEmpty() else ""
)

@Composable
internal fun FinanceHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** "980,453.63 MVR"; several currencies: "980,453.63 MVR, 120.00 USD". */
internal fun amounts(byCurrency: Map<String, Long>): String =
    byCurrency.filter { it.value != 0L }.ifEmpty { mapOf("" to 0L) }.entries.joinToString(", ") { (c, a) ->
        listOf(Money.shown(a), c).filter { it.isNotBlank() }.joinToString(" ")
    }

/** An account as said in lists: "Main account, BML 7730000000017, MVR". */
@Composable
internal fun accountWords(a: FinanceAccount): String = listOf(a.name,
    if (a.cash) stringResource(R.string.finance_cash) else listOf(a.bank, a.number).filter { it.isNotBlank() }.joinToString(" "),
    a.currency).filter { it.isNotBlank() }.joinToString(", ")

/** The ready-made kinds in the app's language; the organisation's own as they are. */
@Composable
internal fun kindName(kind: String): String = when (kind) {
    "" -> stringResource(R.string.finance_no_kind)
    "@sponsorship" -> stringResource(R.string.finance_kind_sponsorship)
    "@donation" -> stringResource(R.string.finance_kind_donation)
    "@membership" -> stringResource(R.string.finance_kind_membership)
    "@sales" -> stringResource(R.string.finance_kind_sales)
    "@grant" -> stringResource(R.string.finance_kind_grant)
    "@income_other" -> stringResource(R.string.finance_kind_income_other)
    "@travel" -> stringResource(R.string.finance_kind_travel)
    "@accommodation" -> stringResource(R.string.finance_kind_accommodation)
    "@meals" -> stringResource(R.string.finance_kind_meals)
    "@venue" -> stringResource(R.string.finance_kind_venue)
    "@equipment" -> stringResource(R.string.finance_kind_equipment)
    "@supplies" -> stringResource(R.string.finance_kind_supplies)
    "@prizes" -> stringResource(R.string.finance_kind_prizes)
    "@fees" -> stringResource(R.string.finance_kind_fees)
    "@bank" -> stringResource(R.string.finance_kind_bank)
    "@admin" -> stringResource(R.string.finance_kind_admin)
    "@fundraising" -> stringResource(R.string.finance_kind_fundraising)
    "@projects" -> stringResource(R.string.finance_kind_projects)
    "@spending_other" -> stringResource(R.string.finance_kind_spending_other)
    else -> kind
}

/**
 * An entry said as one sentence (owner, 2026-10-27): "12 Dec 2025. Paid Ever Fresh 150.00 MVR
 * from Main account. Event supplies, B Atoll Awareness. Waiting for approval."
 */
@Composable
internal fun entrySentence(e: FinanceEntry, s: FinanceSettings): String {
    val parts = listOfNotNull(
        Dates.shown(e.date),
        entrySummary(e, s),
        e.lines.takeIf { e.type != FinanceEntry.TRANSFER }?.map { line ->
            listOf(kindName(line.kind), line.purpose).filter { it.isNotBlank() }.joinToString(", ")
        }?.distinct()?.joinToString("; ")?.ifBlank { null },
        statusWords(e)
    )
    return parts.joinToString(". ")
}

/** What the entry did, without the date: "Paid Ever Fresh 150.00 MVR from Main account". */
@Composable
internal fun entrySummary(e: FinanceEntry, s: FinanceSettings): String = summaryText(LocalContext.current, e, s, e.contactName)

/** As [entrySummary], outside a screen (for the history, when saving). */
internal fun summaryText(context: Context, e: FinanceEntry, s: FinanceSettings, who: String): String {
    val account = s.account(e.account)
    val money = "${Money.shown(e.amount)} ${account?.currency.orEmpty()}".trim()
    val from = account?.name.orEmpty()
    return when (e.type) {
        FinanceEntry.IN -> if (who.isBlank()) context.getString(R.string.finance_sentence_in_noone, money, from)
            else context.getString(R.string.finance_sentence_in, money, who, from)
        FinanceEntry.REFUND -> if (who.isBlank()) context.getString(R.string.finance_sentence_refund_noone, money, from)
            else context.getString(R.string.finance_sentence_refund, money, who, from)
        FinanceEntry.TRANSFER -> {
            val to = s.account(e.toAccount)
            val arrived = if (e.toAmount > 0) " (${Money.shown(e.toAmount)} ${to?.currency.orEmpty()})" else ""
            context.getString(R.string.finance_sentence_transfer, money, from, to?.name.orEmpty()) + arrived
        }
        else -> if (who.isBlank()) context.getString(R.string.finance_sentence_out_noone, money, from)
            else context.getString(R.string.finance_sentence_out, who, money, from)
    }
}

/** "Waiting for approval", "Not approved: ..."; nothing when approved. */
@Composable
internal fun statusWords(e: FinanceEntry): String? = when (e.status) {
    FinanceEntry.WAITING -> stringResource(R.string.finance_status_waiting)
    FinanceEntry.NOT_APPROVED -> listOf(stringResource(R.string.finance_status_not_approved), e.notApprovedReason)
        .filter { it.isNotBlank() }.joinToString(": ")
    else -> null
}

/** The balances and totals at the top of Finance. */
@Composable
private fun FinanceHome(
    s: FinanceSettings,
    all: List<FinanceEntry>,
    canRecord: Boolean,
    canSetUp: Boolean,
    busy: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAccount: (String) -> Unit,
    onRecord: (String) -> Unit,
    onEntries: (EntryFilter) -> Unit,
    onSetup: () -> Unit,
    onBack: () -> Unit,
    onBudgets: (() -> Unit)? = null
) {
    val year = Conditions.today().take(4)
    val waiting = all.filter { it.status == FinanceEntry.WAITING }
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        if (s.accounts.isEmpty()) {
            add(ClassicRow.Line("none", stringResource(if (canSetUp) R.string.finance_no_accounts_setup else R.string.finance_no_accounts)))
        } else {
            // What the organisation has, as the banks show it, and this year's money in and out.
            val shownTotal = s.openAccounts.groupBy { it.currency }.mapValues { (_, l) -> l.sumOf { FinanceMath.shown(it, all) } }
            add(ClassicRow.Line("total", stringResource(R.string.finance_total, amounts(shownTotal))))
            add(ClassicRow.Line("year", stringResource(R.string.finance_this_year,
                amounts(FinanceMath.income(all, s.accounts, "$year-01-01", "$year-12-31")),
                amounts(FinanceMath.spending(all, s.accounts, "$year-01-01", "$year-12-31")))))
            if (waiting.isNotEmpty()) {
                add(ClassicRow.Item("waiting", pluralStringResource(R.plurals.finance_waiting, waiting.size, waiting.size),
                    stringResource(R.string.finance_waiting_detail), openLabel) { onEntries(EntryFilter(status = FinanceEntry.WAITING)) })
            }
            if (canRecord && s.openAccounts.isNotEmpty()) {
                add(ClassicRow.Action("record-out", stringResource(R.string.finance_money_out), ClassicRow.FILLED) { onRecord(FinanceEntry.OUT) })
                add(ClassicRow.Action("record-in", stringResource(R.string.finance_money_in)) { onRecord(FinanceEntry.IN) })
                if (s.openAccounts.size > 1) add(ClassicRow.Action("record-transfer", stringResource(R.string.finance_transfer)) { onRecord(FinanceEntry.TRANSFER) })
            }
            add(ClassicRow.Heading("h-accounts", pluralStringResource(R.plurals.finance_accounts, s.accounts.size, s.accounts.size)))
            s.accounts.forEach { a ->
                val waitingHere = waiting.any { it.account == a.id || it.toAccount == a.id }
                add(ClassicRow.Item(a.id, a.name, listOfNotNull(
                    accountWords(a).removePrefix(a.name).removePrefix(", ").ifBlank { null },
                    stringResource(R.string.finance_balance, "${Money.shown(FinanceMath.shown(a, all))} ${a.currency}"),
                    if (a.held > 0) stringResource(R.string.finance_held, "${Money.shown(a.held)} ${a.currency}") else null,
                    if (waitingHere) stringResource(R.string.finance_after_waiting, "${Money.shown(FinanceMath.shown(a, all, withWaiting = true))} ${a.currency}") else null,
                    if (a.closed) stringResource(R.string.finance_account_closed) else null
                ).joinToString(". "), openLabel) { onAccount(a.id) })
            }
            add(ClassicRow.Action("entries", stringResource(R.string.finance_all_entries)) { onEntries(EntryFilter()) })
            onBudgets?.let { add(ClassicRow.Action("budgets", stringResource(R.string.finance_budgets_and_reports), onClick = it)) }
        }
        if (canSetUp) add(ClassicRow.Action("setup", stringResource(R.string.finance_setup), if (s.accounts.isEmpty()) ClassicRow.FILLED else ClassicRow.OUTLINED, onClick = onSetup))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_heading)) }, rows = rows, focusId = returnTo)
}

/** One account: its balance as the bank shows it, what the bank holds, this year, and its entries. */
@Composable
private fun AccountPage(a: FinanceAccount, s: FinanceSettings, all: List<FinanceEntry>, onEntry: (String) -> Unit, onBack: () -> Unit) {
    val year = Conditions.today().take(4)
    val mine = FinanceMath.sorted(all.filter { (it.account == a.id || it.toAccount == a.id) && it.date >= a.openingDate })
    val money = { v: Long -> "${Money.shown(v)} ${a.currency}" }
    val here = mine.filter { it.account == a.id }
    val rows = buildList {
        add(ClassicRow.Line("about", accountWords(a)))
        add(ClassicRow.Line("balance", stringResource(R.string.finance_balance, money(FinanceMath.shown(a, all)))))
        if (a.held > 0) add(ClassicRow.Line("held", stringResource(R.string.finance_held_long, money(a.held))))
        if (mine.any { it.status == FinanceEntry.WAITING }) {
            add(ClassicRow.Line("after", stringResource(R.string.finance_after_waiting, money(FinanceMath.shown(a, all, withWaiting = true)))))
        }
        add(ClassicRow.Line("year", stringResource(R.string.finance_this_year,
            amounts(FinanceMath.income(here, listOf(a), "$year-01-01", "$year-12-31")),
            amounts(FinanceMath.spending(here, listOf(a), "$year-01-01", "$year-12-31")))))
        if (a.openingDate.isNotEmpty()) add(ClassicRow.Line("opening", stringResource(R.string.finance_started, money(a.opening), Dates.shown(a.openingDate))))
        add(ClassicRow.Heading("h-entries", pluralStringResource(R.plurals.finance_entries, mine.size, mine.size)))
        mine.forEach { e -> add(ClassicRow.Item(e.id, entrySentence(e, s), null, stringResource(R.string.org_open)) { onEntry(e.id) }) }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(a.name) }, rows = rows)
}
