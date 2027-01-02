package mv.mns.ngo.ui.finance

import mv.mns.ngo.ui.shown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.Money
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken
import java.util.Locale

/**
 * What the entries list shows (owner, 2026-10-27: like the members filter, conditions chosen with
 * drop-downs). "" means any.
 */
data class EntryFilter(
    val account: String = "",
    val period: String = PERIOD_YEAR,
    val type: String = "",
    val kind: String = "",
    val contact: String = "",
    val status: String = "",
    /** A budget's id, [NO_BUDGET] for entries linked to none (to link past payments), or any. */
    val budget: String = "",
    /** A label, as typed on the entries' lines (owner's agreed list: the entries filtered by label), or any. */
    val label: String = ""
) {
    /** The entries that meet every condition, newest first; [today] decides the periods. */
    fun apply(all: List<FinanceEntry>, today: String): List<FinanceEntry> {
        val (from, to) = range(today)
        return FinanceMath.sorted(all.filter { e ->
            e.date >= from && e.date <= to &&
                (account.isEmpty() || e.account == account || e.toAccount == account) &&
                (type.isEmpty() || e.type == type) &&
                (kind.isEmpty() || e.lines.any { it.kind == kind }) &&
                (contact.isEmpty() || e.contact == contact) &&
                (status.isEmpty() || e.status == status) &&
                (budget.isEmpty() || (budget == NO_BUDGET && e.lines.none { it.budget.isNotEmpty() }) || e.lines.any { it.budget == budget }) &&
                (label.isEmpty() || e.lines.any { it.label.trim().equals(label, ignoreCase = true) })
        })
    }

    /** The labels used on [all] entries, each once (as first written), in alphabetical order. */
    fun labelsOf(all: List<FinanceEntry>): List<String> = all.flatMap { e -> e.lines.map { it.label.trim() } }
        .filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }

    /** The first and last day of [period], as stored dates. */
    fun range(today: String): Pair<String, String> {
        val year = today.take(4).toInt()
        val month = today.substring(5, 7).toInt()
        return when (period) {
            PERIOD_MONTH -> "%04d-%02d-01".format(Locale.ROOT, year, month) to "%04d-%02d-31".format(Locale.ROOT, year, month)
            PERIOD_LAST_MONTH -> {
                val (y, m) = if (month == 1) year - 1 to 12 else year to month - 1
                "%04d-%02d-01".format(Locale.ROOT, y, m) to "%04d-%02d-31".format(Locale.ROOT, y, m)
            }
            PERIOD_YEAR -> "$year-01-01" to "$year-12-31"
            PERIOD_LAST_YEAR -> "${year - 1}-01-01" to "${year - 1}-12-31"
            else -> "0000-01-01" to "9999-12-31"
        }
    }

    companion object {
        const val NO_BUDGET = "-"
        const val PERIOD_MONTH = "month"
        const val PERIOD_LAST_MONTH = "last_month"
        const val PERIOD_YEAR = "year"
        const val PERIOD_LAST_YEAR = "last_year"
        const val PERIOD_ALL = "all"
    }
}

/**
 * Every entry the filter lets through, each said as one sentence. The filter is one button saying
 * what it shows ("Filter: This year, waiting for approval"), opening its own page with quick choices
 * and every condition (owner, 2026-11-02: seven drop-downs above the list confused, as an approver).
 */
@Composable
internal fun EntriesPage(
    filter: EntryFilter,
    s: FinanceSettings,
    all: List<FinanceEntry>,
    contacts: List<Contact>,
    returnTo: String?,
    onFilter: (EntryFilter) -> Unit,
    onEntry: (String) -> Unit,
    onBack: () -> Unit,
    /** These entries as text to read, copy or share (a statement for a person, a sponsor, a month). */
    onShare: (() -> Unit)? = null,
    budgets: List<mv.mns.ngo.data.Budget> = emptyList(),
    /** Linking the payments shown to a budget, for those who manage budgets (null: not offered). */
    onLink: (() -> Unit)? = null,
    notice: Notice? = null,
    /** Exporting the entries shown as an Excel table, alone or (true) with their receipts (an audit pack). */
    onExport: ((List<List<String>>, Boolean) -> Unit)? = null,
    /**
     * Exporting one account's entries shown as a file the import reads back the same (owner, 2026-11-12: a backup, a
     * move, a copy to check), with the account's name for the file's.
     */
    /** Opens the export with choices (see [FinanceExportPage]). */
    onExportEntries: (() -> Unit)? = null,
    busy: Boolean = false
) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    val today = Conditions.today()
    val shown = filter.apply(all, today)
    if (filtering) {
        BackHandler { filtering = false }
        EntryFilterPage(filter, s, all, contacts, budgets, shown.size, onFilter = onFilter, onDone = { filtering = false })
        return
    }
    val table = if (onExport != null) exportTable(shown, s, budgets) else emptyList()
    val rows = buildList {
        if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        else notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Action("filter", stringResource(R.string.finance_filter_button, filterWords(filter, s, contacts, budgets)), dropDown = true) {
            filtering = true
        })
        add(ClassicRow.Line("found", foundWords(filter, shown, s, today), live = true))
        // Only once the list is narrowed by budget (not linked, or one budget's), as it was made for: on the whole list
        // it offered to link every payment at once (owner, 2026-11-12: "Link 96 payments" from all entries).
        if (onLink != null && filter.budget.isNotEmpty() && budgets.isNotEmpty() && shown.any { it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND }) {
            add(ClassicRow.Action("link", stringResource(R.string.finance_link_entries), onClick = onLink))
        }
        shown.forEach { e -> add(entryRow(e.id, e, s, stringResource(R.string.org_open)) { onEntry(e.id) }) }
        // Sharing and saving after the entries, under their own heading (reviewer, build 306: three large buttons came
        // before the entries themselves).
        val keep = buildList {
            if (shown.isNotEmpty()) onShare?.let { add(ClassicRow.Action("share", stringResource(R.string.finance_entries_share), onClick = it)) }
            // One export, with choices, in the import's columns (owner, 2026-11-16); the audit pack apart, for auditors.
            if (shown.isNotEmpty() && onExportEntries != null) add(ClassicRow.Action("export", stringResource(R.string.finance_export_heading), enabled = !busy, onClick = onExportEntries))
            // A whole backup that imports again (owner, 2026-11-16), so offered whenever the list has entries, receipts or not.
            if (shown.isNotEmpty() && onExport != null) add(ClassicRow.Action("audit", stringResource(R.string.finance_audit_pack), enabled = !busy) { onExport(table, true) })
        }
        if (keep.isNotEmpty()) { add(ClassicRow.Heading("h-keep", stringResource(R.string.finance_entries_keep_heading))); addAll(keep) }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_entries_heading)) }, rows = rows, focusId = returnTo)
}

/**
 * "5 entries. In: 300.00 MVR. Out: 150.00 MVR." counting approved money, and, when some of them are
 * not counted yet, what those add up to ("Waiting, not counted yet: in 53.00, out 52.00").
 */
@Composable
private fun foundWords(filter: EntryFilter, shown: List<FinanceEntry>, s: FinanceSettings, today: String): String {
    val (from, to) = filter.range(today)
    val waiting = shown.filter { it.status == FinanceEntry.WAITING }.map { it.copy(status = FinanceEntry.APPROVED) }
    return listOfNotNull(
        pluralStringResource(R.plurals.finance_entries_found, shown.size, shown.size),
        stringResource(R.string.finance_found_totals, amounts(FinanceMath.income(shown, s.accounts, from, to)),
            amounts(FinanceMath.spending(shown, s.accounts, from, to))),
        if (waiting.isEmpty()) null else stringResource(R.string.finance_found_waiting,
            amounts(FinanceMath.income(waiting, s.accounts, from, to)), amounts(FinanceMath.spending(waiting, s.accounts, from, to)))
    ).joinToString(" ")
}

/** What the filter shows, in a few words: "This year, waiting for approval, Travel". */
@Composable
internal fun filterWords(f: EntryFilter, s: FinanceSettings, contacts: List<Contact>, budgets: List<mv.mns.ngo.data.Budget>): String = buildList {
    add(periodName(f.period))
    if (f.account.isNotEmpty()) s.account(f.account)?.let { add(it.name) }
    if (f.type.isNotEmpty()) add(typeName(f.type))
    if (f.kind.isNotEmpty()) add(kindName(f.kind))
    if (f.contact.isNotEmpty()) contacts.firstOrNull { it.id == f.contact }?.let { add(it.described) }
    if (f.status.isNotEmpty()) add(statusName(f.status))
    when {
        f.budget == EntryFilter.NO_BUDGET -> add(stringResource(R.string.finance_filter_no_budget))
        f.budget.isNotEmpty() -> budgets.firstOrNull { it.id == f.budget }?.let { add(it.name) }
    }
    if (f.label.isNotEmpty()) add(f.label)
}.joinToString(", ")

@Composable
private fun periodName(period: String): String = stringResource(when (period) {
    EntryFilter.PERIOD_MONTH -> R.string.finance_period_month
    EntryFilter.PERIOD_LAST_MONTH -> R.string.finance_period_last_month
    EntryFilter.PERIOD_LAST_YEAR -> R.string.finance_period_last_year
    EntryFilter.PERIOD_ALL -> R.string.finance_period_all
    else -> R.string.finance_period_year
})

@Composable
private fun typeName(type: String): String = stringResource(when (type) {
    FinanceEntry.IN -> R.string.finance_money_in
    FinanceEntry.TRANSFER -> R.string.finance_transfers
    FinanceEntry.REFUND -> R.string.finance_refunds
    else -> R.string.finance_money_out
})

@Composable
private fun statusName(status: String): String = stringResource(when (status) {
    FinanceEntry.WAITING -> R.string.finance_status_waiting
    FinanceEntry.NOT_APPROVED -> R.string.finance_status_sent_back
    FinanceEntry.REJECTED -> R.string.finance_status_rejected
    FinanceEntry.CANCELLED -> R.string.finance_status_cancelled
    else -> R.string.finance_status_approved
})

/**
 * The filter's own page: quick choices first (the usual questions in one tap), then every
 * condition as Android's own list, then "Show N entries". Nothing is removed from what it can do.
 */
@Composable
private fun EntryFilterPage(
    filter: EntryFilter, s: FinanceSettings, all: List<FinanceEntry>, contacts: List<Contact>,
    budgets: List<mv.mns.ngo.data.Budget>, found: Int, onFilter: (EntryFilter) -> Unit, onDone: () -> Unit
) {
    val any = stringResource(R.string.finance_filter_any)
    // Kinds offered, and any others already used, so old entries can still be found.
    val kinds = (s.offeredSpendingKinds + s.offeredIncomeKinds + all.flatMap { e -> e.lines.map { it.kind } }).filter { it.isNotEmpty() }.distinct()
    val used = all.map { it.contact }.toSet()
    fun quick(to: EntryFilter) { onFilter(to); onDone() }
    val rows = buildList {
        add(ClassicRow.Line("found", pluralStringResource(R.plurals.finance_entries_found, found, found), live = true))
        add(ClassicRow.Heading("h-quick", stringResource(R.string.finance_filter_quick)))
        add(ClassicRow.Action("q-waiting", stringResource(R.string.finance_filter_quick_waiting)) {
            quick(EntryFilter(period = EntryFilter.PERIOD_ALL, status = FinanceEntry.WAITING))
        })
        add(ClassicRow.Action("q-sent-back", stringResource(R.string.finance_filter_quick_sent_back)) {
            quick(EntryFilter(period = EntryFilter.PERIOD_ALL, status = FinanceEntry.NOT_APPROVED))
        })
        add(ClassicRow.Action("q-month", stringResource(R.string.finance_filter_quick_month)) { quick(EntryFilter(period = EntryFilter.PERIOD_MONTH)) })
        add(ClassicRow.Action("q-out", stringResource(R.string.finance_filter_quick_out)) { quick(EntryFilter(type = FinanceEntry.OUT)) })
        add(ClassicRow.Action("q-in", stringResource(R.string.finance_filter_quick_in)) { quick(EntryFilter(type = FinanceEntry.IN)) })
        if (budgets.isNotEmpty()) add(ClassicRow.Action("q-no-budget", stringResource(R.string.finance_filter_quick_no_budget)) {
            quick(EntryFilter(period = EntryFilter.PERIOD_ALL, type = FinanceEntry.OUT, budget = EntryFilter.NO_BUDGET))
        })
        add(ClassicRow.Heading("h-conditions", stringResource(R.string.finance_filter_conditions)))
        add(ClassicRow.Choice("f-period", stringResource(R.string.finance_filter_period), listOf(
            EntryFilter.PERIOD_MONTH, EntryFilter.PERIOD_LAST_MONTH, EntryFilter.PERIOD_YEAR, EntryFilter.PERIOD_LAST_YEAR, EntryFilter.PERIOD_ALL
        ).map { it to periodName(it) }, filter.period) { onFilter(filter.copy(period = it)) })
        if (s.accounts.size > 1) add(ClassicRow.Choice("f-account", stringResource(R.string.finance_filter_account),
            listOf("" to any) + s.accounts.map { it.id to it.name }, filter.account) { onFilter(filter.copy(account = it)) })
        add(ClassicRow.Choice("f-type", stringResource(R.string.finance_filter_type), listOf("" to any) +
            listOf(FinanceEntry.IN, FinanceEntry.OUT, FinanceEntry.TRANSFER, FinanceEntry.REFUND).map { it to typeName(it) },
            filter.type) { onFilter(filter.copy(type = it)) })
        add(ClassicRow.Choice("f-kind", stringResource(R.string.finance_filter_kind), listOf("" to any) + kinds.map { it to kindName(it) },
            filter.kind) { onFilter(filter.copy(kind = it)) })
        // Namesakes are told apart by their detail and place.
        val people = contacts.filter { it.id in used }
        if (people.isNotEmpty()) add(ClassicRow.Choice("f-contact", stringResource(R.string.finance_filter_contact),
            listOf("" to any) + people.map { it.id to it.described }, filter.contact) { onFilter(filter.copy(contact = it)) })
        add(ClassicRow.Choice("f-status", stringResource(R.string.finance_filter_status), listOf("" to any) +
            listOf(FinanceEntry.WAITING, FinanceEntry.NOT_APPROVED, FinanceEntry.REJECTED, FinanceEntry.CANCELLED, FinanceEntry.APPROVED).map { it to statusName(it) },
            filter.status) { onFilter(filter.copy(status = it)) })
        if (budgets.isNotEmpty()) add(ClassicRow.Choice("f-budget", stringResource(R.string.finance_filter_budget),
            listOf("" to any, EntryFilter.NO_BUDGET to stringResource(R.string.finance_filter_no_budget)) + budgets.map { it.id to it.name },
            filter.budget) { onFilter(filter.copy(budget = it)) })
        val labels = filter.labelsOf(all)
        if (labels.isNotEmpty()) add(ClassicRow.Choice("f-label", stringResource(R.string.finance_filter_label),
            listOf("" to any) + labels.map { it to it }, labels.firstOrNull { it.equals(filter.label, ignoreCase = true) }.orEmpty()) {
            onFilter(filter.copy(label = it))
        })
        if (filter != EntryFilter()) add(ClassicRow.Action("clear", stringResource(R.string.finance_filter_clear)) { onFilter(EntryFilter()) })
        add(ClassicRow.Action("done", pluralStringResource(R.plurals.finance_filter_show, found, found), ClassicRow.FILLED, onClick = onDone))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_filter_heading)) }, rows = rows)
}

/** One entry: what it was, its lines, who recorded and approved it, then the approval, then what else can be done with it. */
@Composable
internal fun EntryPage(
    e: FinanceEntry,
    s: FinanceSettings,
    all: List<FinanceEntry>,
    busy: Boolean,
    notice: Notice?,
    canApprove: Boolean,
    /** Why this person, who approves, cannot approve this one (they recorded it, or already approved it); null otherwise. */
    whyNotMe: Int?,
    canChange: Boolean,
    canRemove: Boolean,
    onApprove: () -> Unit,
    onNotApprove: () -> Unit,
    onReject: () -> Unit,
    onChange: () -> Unit,
    onRefund: (() -> Unit)?,
    onRemove: () -> Unit,
    onBack: () -> Unit,
    /** On an approved entry once real use has started: cancel it with a reason instead of removing it. */
    onCancelEntry: (() -> Unit)? = null,
    /** On an approved entry, for those who record: correct it (cancelled and recorded again; it is never changed). */
    onCorrect: (() -> Unit)? = null,
    onReceipt: (() -> Unit)? = null,
    /** The budgets, so a payment waiting for approval says what is left in its budget. */
    budgets: List<mv.mns.ngo.data.Budget> = emptyList(),
    /** For those who manage budgets: opens the budget [String] this payment goes over, with the [Long] it needs. */
    onIncrease: ((String, Long) -> Unit)? = null,
    /** Its bills and papers (see [paperRows]). */
    papers: List<ClassicRow> = emptyList()
) {
    var removing by remember { mutableStateOf(false) }
    val currency = s.account(e.account)?.currency.orEmpty()
    val budgetLines = if (e.status == FinanceEntry.WAITING) budgetStates(e.lines, budgets, all, except = e.id) else emptyList()
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        // The amount large with its state above it and who it was for below (reviewer, 2026-12-21: the entry was one
        // paragraph); then its facts, each a label and its value. A screen reader says the card as one item ("Approved
        // by Ali, minus 1,500.00 MVR, Ever Fresh"), then each fact ("Date: 19 December 2026").
        val needed = s.ruleFor(e.type).needed.coerceAtLeast(1)
        val state = when (e.status) {
            FinanceEntry.APPROVED -> if (e.approvedBy.isEmpty()) stringResource(R.string.finance_counted)
                else stringResource(R.string.finance_approved_by, e.approvedBy.joinToString(", "))
            FinanceEntry.WAITING -> if (needed > 1) stringResource(R.string.finance_waiting_count, e.approvals.size, needed)
                else stringResource(R.string.finance_status_waiting)
            else -> statusWords(e).orEmpty()
        }
        val sign = when (e.type) { FinanceEntry.IN, FinanceEntry.REFUND -> "+"; FinanceEntry.TRANSFER -> ""; else -> "\u2212" }
        val account = s.account(e.account)
        val to = s.account(e.toAccount)
        val stopped = e.status in listOf(FinanceEntry.NOT_APPROVED, FinanceEntry.REJECTED, FinanceEntry.CANCELLED)
        add(ClassicRow.Figures("amount", listOf(ClassicRow.Figure(state, "$sign${Money.shown(e.amount)} $currency".trim(),
            e.contactName.ifBlank { null })), main = e.status == FinanceEntry.APPROVED))
        // Sent back, rejected or cancelled: said again plainly, in its warning colour, so it is never missed.
        if (stopped) add(ClassicRow.Line("status", state, error = true))
        add(ClassicRow.Line("date", Dates.shown(e.date), label = stringResource(R.string.finance_date)))
        if (e.contactName.isNotBlank()) add(ClassicRow.Line("who", e.contactName,
            label = stringResource(if (e.type == FinanceEntry.IN || e.type == FinanceEntry.REFUND) R.string.finance_received_from else R.string.finance_paid_to)))
        if (e.type == FinanceEntry.TRANSFER) {
            account?.let { add(ClassicRow.Line("account", it.name, label = stringResource(R.string.finance_from_account))) }
            to?.let { add(ClassicRow.Line("to-account", it.name + if (e.toAmount > 0) " (${Money.shown(e.toAmount)} ${it.currency})" else "",
                label = stringResource(R.string.finance_to_account))) }
        } else account?.let { add(ClassicRow.Line("account", it.name, label = stringResource(R.string.finance_filter_account))) }
        if (e.type != FinanceEntry.TRANSFER && e.lines.size == 1) {
            val line = e.lines.single()
            kindName(line.kind).takeIf { it.isNotBlank() }?.let { add(ClassicRow.Line("kind", it, label = stringResource(R.string.finance_kind))) }
            line.purpose.takeIf { it.isNotBlank() }?.let { add(ClassicRow.Line("purpose", it, label = stringResource(R.string.finance_purpose))) }
        }
        // Answers to the organisation's own questions, retired ones included, each a label and its value.
        s.questions.fields.forEach { field ->
            mv.mns.ngo.ui.members.shownValue(field, e.values[field.id])?.let { add(ClassicRow.Line("q-${field.id}", it, label = field.shown)) }
        }
        // Moves between budget lines it asked for (a virement): the approver hears them before approving; made on approval.
        if (e.lineMoves.isNotEmpty()) {
            val words = e.lineMoves.map { m ->
                val b = budgets.firstOrNull { it.id == m.budget }
                fun name(id: String) = b?.lines?.firstOrNull { it.id == id }?.name.orEmpty()
                listOfNotNull(b?.name, stringResource(R.string.finance_move_words, "${Money.shown(m.amount)} $currency".trim(), name(m.from), name(m.to))).joinToString(": ")
            }
            add(ClassicRow.Line("moves", stringResource(if (e.status == FinanceEntry.APPROVED) R.string.finance_entry_moves_made else R.string.finance_entry_moves,
                words.joinToString(". "))))
        }
        // Recorded over its budget: said as it is now, so the approver knows whether the budget was increased since.
        if (e.status == FinanceEntry.WAITING && e.overBudget > 0) {
            val nowOver = FinanceMath.overBudget(e, budgets, all)
            add(ClassicRow.Line("over", if (nowOver > 0) stringResource(R.string.finance_over_now, "${Money.shown(nowOver)} $currency".trim())
                else stringResource(R.string.finance_over_covered), error = nowOver > 0))
            val overBudgetId = e.lines.map { it.budget }.distinct().firstOrNull { id ->
                budgets.firstOrNull { it.id == id }?.let { b -> FinanceMath.spentExcept(b, null, all, e.id) + e.lines.filter { it.budget == id }.sumOf { it.amount } > b.total } == true
            }
            if (nowOver > 0 && overBudgetId != null && onIncrease != null) {
                add(ClassicRow.Action("increase", stringResource(R.string.finance_increase_budget), enabled = !busy) { onIncrease(overBudgetId, nowOver) })
            }
        }
        budgetLines.forEachIndexed { index, words -> add(ClassicRow.Line("budget-$index", words)) }
        // Where the money went in the budgets (owner, 2026-11-13: one payment split between the Hifz and Arabic
        // classes): a single part says its budget and line (one waiting says it above, with what is left); a payment
        // in parts says each part's.
        if (e.type != FinanceEntry.TRANSFER && e.lines.size == 1 && budgetLines.isEmpty()) budgetPlace(e.lines.single(), budgets)?.let {
            add(ClassicRow.Line("budget-place", it, label = stringResource(R.string.finance_filter_budget)))
        }
        if (e.lines.size > 1) {
            add(ClassicRow.Heading("h-lines", pluralStringResource(R.plurals.finance_lines, e.lines.size, e.lines.size)))
            e.lines.forEachIndexed { index, line ->
                add(ClassicRow.Line("line-$index", listOfNotNull("${Money.shown(line.amount)} $currency".trim(), kindName(line.kind), line.purpose, line.label,
                    budgetPlace(line, budgets)).filter { it.isNotBlank() }.joinToString(", ")))
            }
        }
        // A correction and what it corrects, each pointing to the other.
        e.replaces.takeIf { it.isNotEmpty() }?.let { id -> all.firstOrNull { it.id == id } }?.let { old ->
            add(ClassicRow.Line("corrects", stringResource(R.string.finance_corrects, entrySentence(old, s), e.replaceReason)))
        }
        e.replacedBy.takeIf { it.isNotEmpty() }?.let { id -> all.firstOrNull { it.id == id } }?.let { newer ->
            add(ClassicRow.Line("corrected-by", stringResource(R.string.finance_corrected_by, entrySentence(newer, s))))
        }
        e.refundOf.takeIf { it.isNotEmpty() }?.let { id -> all.firstOrNull { it.id == id } }?.let { paid ->
            add(ClassicRow.Line("refund-of", stringResource(R.string.finance_refund_of, entrySentence(paid, s))))
        }
        // Money given back for this payment, which reduces it.
        all.filter { it.refundOf == e.id }.forEach { r -> add(ClassicRow.Line("refund-${r.id}", stringResource(R.string.finance_refunded, entrySentence(r, s)))) }
        bankWords(e)?.let { add(ClassicRow.Line("bank", it)) }
        if (e.reference.isNotBlank()) add(ClassicRow.Line("reference", e.reference, label = stringResource(R.string.finance_reference)))
        if (e.note.isNotBlank()) add(ClassicRow.Line("note", e.note, label = stringResource(R.string.finance_note)))
        onReceipt?.let { add(ClassicRow.Action("receipt", stringResource(R.string.finance_receipt_open), onClick = it)) }
        addAll(papers)
        if (e.recordedByName.isNotBlank() || e.recordedBy.isNotBlank()) {
            add(ClassicRow.Line("by", stringResource(R.string.finance_recorded_by, e.recordedByName.ifBlank { e.recordedBy })))
        }
        // The decision comes after everything about the entry (owner, 2026-11-15: an approver using a screen reader took
        // what came before the buttons for all of it, and found the note, reference and papers only later), under a
        // heading of its own, so it can still be reached in one step.
        if (canApprove) {
            add(ClassicRow.Heading("h-decide", stringResource(R.string.finance_decide_heading)))
            add(ClassicRow.Action("approve", stringResource(R.string.finance_approve), ClassicRow.FILLED, enabled = !busy, onClick = onApprove))
            add(ClassicRow.Action("not-approve", stringResource(R.string.finance_send_back), enabled = !busy, onClick = onNotApprove))
            add(ClassicRow.Action("reject", stringResource(R.string.finance_reject), enabled = !busy, onClick = onReject))
        } else whyNotMe?.let { add(ClassicRow.Line("not-mine", stringResource(it))) }
        if (canChange) add(ClassicRow.Action("change", stringResource(R.string.finance_change), enabled = !busy, onClick = onChange))
        onCorrect?.let { add(ClassicRow.Action("correct", stringResource(R.string.finance_correct_entry), enabled = !busy, onClick = it)) }
        onRefund?.let { add(ClassicRow.Action("refund", stringResource(R.string.finance_record_refund), enabled = !busy, onClick = it)) }
        // What cannot be undone, apart from ordinary changes, under its own heading and in the danger colour
        // (reviewer, build 306: Remove looked like editing).
        if (onCancelEntry != null || canRemove) add(ClassicRow.Heading("h-danger", stringResource(R.string.finance_danger_heading)))
        onCancelEntry?.let { add(ClassicRow.Action("cancel-entry", stringResource(R.string.finance_cancel_entry), ClassicRow.DANGER, enabled = !busy, onClick = it)) }
        if (canRemove) {
            if (!removing) add(ClassicRow.Action("remove", stringResource(R.string.finance_remove), ClassicRow.DANGER, enabled = !busy) { removing = true })
            else {
                add(ClassicRow.Line("remove-confirm", stringResource(R.string.finance_remove_confirm), error = true, live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.finance_remove_yes), ClassicRow.DANGER, enabled = !busy) { removing = false; onRemove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.cancel)) { removing = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(when (e.type) {
        FinanceEntry.IN -> R.string.finance_money_in
        FinanceEntry.TRANSFER -> R.string.finance_transfer
        FinanceEntry.REFUND -> R.string.finance_refund
        else -> R.string.finance_money_out
    })) }, rows = rows)
}

/** Not approving an entry, with a short reason for the one who recorded it. */
@Composable
internal fun NotApprovePage(summary: String, busy: Boolean, notice: Notice?, words: DecisionWords, onSend: (String) -> Unit, onCancel: () -> Unit) {
    var reason by rememberSaveable { mutableStateOf("") }
    Page(top = { FinanceHeading(stringResource(words.title)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        StatusText(summary, isError = false, Modifier.padding(horizontal = 4.dp))
        words.help?.let { Text(stringResource(it), modifier = Modifier.padding(horizontal = 4.dp)) }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(reason, { reason = it }, stringResource(words.reason),
                    kind = InputKind.Lines, help = stringResource(R.string.finance_not_approved_reason_help), enabled = !busy)
            }
        }
        Button(onClick = { onSend(reason) }, enabled = !busy && (words != DecisionWords.CANCEL || reason.isNotBlank()), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(words.send))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/** The words of a decision page: sending an entry back, rejecting it, or not approving a request. */
internal enum class DecisionWords(val title: Int, val help: Int?, val reason: Int, val send: Int) {
    SEND_BACK(R.string.finance_send_back, R.string.finance_send_back_help, R.string.finance_send_back_reason, R.string.finance_send_back_send),
    REJECT(R.string.finance_reject, R.string.finance_reject_help, R.string.finance_reject_reason, R.string.finance_reject_send),
    REQUEST(R.string.finance_not_approve, null, R.string.finance_not_approved_reason, R.string.finance_not_approve_send),
    /** Cancelling an approved entry: a reason is needed (the database refuses one without). */
    CANCEL(R.string.finance_cancel_entry, R.string.finance_cancel_entry_help, R.string.finance_cancel_entry_reason, R.string.finance_cancel_entry_send),
    /** Correcting an approved entry: why, before the corrected one is recorded (security review 2026-12-17). */
    CORRECT(R.string.finance_correct_entry, R.string.finance_correct_entry_help, R.string.finance_correct_entry_reason, R.string.finance_correct_entry_send)
}

/**
 * The entries as a table for Excel: one row per part of an entry (a payment split into kinds has
 * several), with the organisation's own questions as extra columns. The first column after the
 * header row is the entry's id, so receipts in an audit pack can be matched to their rows.
 */
@Composable
internal fun exportTable(list: List<FinanceEntry>, s: FinanceSettings, budgets: List<mv.mns.ngo.data.Budget>): List<List<String>> {
    val questions = s.questions.fields
    val header = listOf("ID", stringResource(R.string.finance_date), stringResource(R.string.finance_col_type), stringResource(R.string.finance_col_account),
        stringResource(R.string.finance_col_who), stringResource(R.string.finance_kind), stringResource(R.string.finance_purpose), stringResource(R.string.finance_label),
        stringResource(R.string.finance_link_budget), stringResource(R.string.finance_budget_line), stringResource(R.string.finance_col_amount),
        stringResource(R.string.finance_col_currency), stringResource(R.string.finance_reference), stringResource(R.string.finance_note),
        stringResource(R.string.finance_col_status), stringResource(R.string.finance_col_approved), stringResource(R.string.finance_col_recorded),
        stringResource(R.string.finance_receipt)) + questions.map { it.label }
    val types = mapOf(FinanceEntry.IN to stringResource(R.string.finance_money_in), FinanceEntry.OUT to stringResource(R.string.finance_money_out),
        FinanceEntry.TRANSFER to stringResource(R.string.finance_transfer), FinanceEntry.REFUND to stringResource(R.string.finance_refund))
    val yes = stringResource(R.string.yes)
    val approved = stringResource(R.string.finance_status_approved)
    return listOf(header) + list.flatMap { e ->
        val account = s.account(e.account)
        val who = if (e.type == FinanceEntry.TRANSFER) s.account(e.toAccount)?.name.orEmpty() else e.contactName
        val answers = questions.map { mv.mns.ngo.ui.members.shownValue(it, e.values[it.id]).orEmpty() }
        e.lines.ifEmpty { listOf(mv.mns.ngo.data.EntryLine(e.amount)) }.map { l ->
            val b = budgets.firstOrNull { it.id == l.budget }
            listOf(e.id, e.date, types[e.type].orEmpty(), account?.name.orEmpty(), who, if (l.kind.isEmpty()) "" else kindName(l.kind), l.purpose, l.label,
                b?.name.orEmpty(), b?.lines?.firstOrNull { it.id == l.budgetLine }?.name.orEmpty(), Money.typed(l.amount).ifEmpty { "0" },
                account?.currency.orEmpty(), e.reference, e.note, statusWords(e) ?: approved, e.approvedBy.joinToString(", "), e.recordedByName,
                if (e.receipt) yes else "") + answers
        }
    }
}

/** "Awareness Trip 1, line Return travel" for a part of a payment, or the budget alone; null when on no budget. */
@Composable
private fun budgetPlace(line: mv.mns.ngo.data.EntryLine, budgets: List<mv.mns.ngo.data.Budget>): String? {
    val b = budgets.firstOrNull { it.id == line.budget } ?: return null
    val onLine = b.lines.firstOrNull { it.id == line.budgetLine }
    return if (onLine == null) b.name else stringResource(R.string.finance_budget_and_line, b.name, onLine.name)
}
