package mv.mns.ngo.ui.finance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    val budget: String = ""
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
                (budget.isEmpty() || (budget == NO_BUDGET && e.lines.none { it.budget.isNotEmpty() }) || e.lines.any { it.budget == budget })
        })
    }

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

/** Every entry the filter lets through, each said as one sentence, with the filter's drop-downs at the top. */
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
    busy: Boolean = false
) {
    val today = Conditions.today()
    val shown = filter.apply(all, today)
    val any = stringResource(R.string.finance_filter_any)
    // Kinds offered, and any others already used, so old entries can still be found.
    val kinds = (s.offeredSpendingKinds + s.offeredIncomeKinds + all.flatMap { e -> e.lines.map { it.kind } }).filter { it.isNotEmpty() }.distinct()
    val used = all.map { it.contact }.toSet()
    val table = if (onExport != null) exportTable(filter.apply(all, today), s, budgets) else emptyList()
    val rows = buildList {
        if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
        else notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Choice("f-period", stringResource(R.string.finance_filter_period), listOf(
            EntryFilter.PERIOD_MONTH to stringResource(R.string.finance_period_month),
            EntryFilter.PERIOD_LAST_MONTH to stringResource(R.string.finance_period_last_month),
            EntryFilter.PERIOD_YEAR to stringResource(R.string.finance_period_year),
            EntryFilter.PERIOD_LAST_YEAR to stringResource(R.string.finance_period_last_year),
            EntryFilter.PERIOD_ALL to stringResource(R.string.finance_period_all)), filter.period) { onFilter(filter.copy(period = it)) })
        if (s.accounts.size > 1) add(ClassicRow.Choice("f-account", stringResource(R.string.finance_filter_account),
            listOf("" to any) + s.accounts.map { it.id to it.name }, filter.account) { onFilter(filter.copy(account = it)) })
        add(ClassicRow.Choice("f-type", stringResource(R.string.finance_filter_type), listOf("" to any,
            FinanceEntry.IN to stringResource(R.string.finance_money_in), FinanceEntry.OUT to stringResource(R.string.finance_money_out),
            FinanceEntry.TRANSFER to stringResource(R.string.finance_transfers), FinanceEntry.REFUND to stringResource(R.string.finance_refunds)),
            filter.type) { onFilter(filter.copy(type = it)) })
        add(ClassicRow.Choice("f-kind", stringResource(R.string.finance_filter_kind), listOf("" to any) + kinds.map { it to kindName(it) },
            filter.kind) { onFilter(filter.copy(kind = it)) })
        // Namesakes are told apart by their detail and place.
        val people = contacts.filter { it.id in used }
        if (people.isNotEmpty()) add(ClassicRow.Choice("f-contact", stringResource(R.string.finance_filter_contact),
            listOf("" to any) + people.map { it.id to it.described }, filter.contact) { onFilter(filter.copy(contact = it)) })
        add(ClassicRow.Choice("f-status", stringResource(R.string.finance_filter_status), listOf("" to any,
            FinanceEntry.WAITING to stringResource(R.string.finance_status_waiting),
            FinanceEntry.NOT_APPROVED to stringResource(R.string.finance_status_sent_back),
            FinanceEntry.REJECTED to stringResource(R.string.finance_status_rejected),
            FinanceEntry.APPROVED to stringResource(R.string.finance_status_approved)), filter.status) { onFilter(filter.copy(status = it)) })
        if (budgets.isNotEmpty()) add(ClassicRow.Choice("f-budget", stringResource(R.string.finance_filter_budget),
            listOf("" to any, EntryFilter.NO_BUDGET to stringResource(R.string.finance_filter_no_budget)) + budgets.map { it.id to it.name },
            filter.budget) { onFilter(filter.copy(budget = it)) })
        // Said as the list changes, so a changed condition is heard at once.
        val (from, to) = filter.range(today)
        add(ClassicRow.Line("found", listOf(
            pluralStringResource(R.plurals.finance_entries_found, shown.size, shown.size),
            stringResource(R.string.finance_found_totals, amounts(FinanceMath.income(shown, s.accounts, from, to)),
                amounts(FinanceMath.spending(shown, s.accounts, from, to)))).joinToString(" "), live = true))
        if (shown.isNotEmpty()) onShare?.let { add(ClassicRow.Action("share", stringResource(R.string.finance_entries_share), onClick = it)) }
        if (shown.isNotEmpty() && onExport != null) {
            add(ClassicRow.Action("export", stringResource(R.string.finance_export_excel), enabled = !busy) { onExport(table, false) })
            if (shown.any { it.receipt }) add(ClassicRow.Action("audit", stringResource(R.string.finance_audit_pack), enabled = !busy) { onExport(table, true) })
        }
        if (onLink != null && budgets.isNotEmpty() && shown.any { it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND }) {
            add(ClassicRow.Action("link", stringResource(R.string.finance_link_entries), onClick = onLink))
        }
        shown.forEach { e -> add(ClassicRow.Item(e.id, entrySentence(e, s), null, stringResource(R.string.org_open)) { onEntry(e.id) }) }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_entries_heading)) }, rows = rows, focusId = returnTo)
}

/** One entry: what it was, its lines, who recorded and approved it, and what can be done with it. */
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
    onReceipt: (() -> Unit)? = null,
    /** The budgets, so a payment waiting for approval says what is left in its budget. */
    budgets: List<mv.mns.ngo.data.Budget> = emptyList(),
    /** For those who manage budgets: opens the budget [String] this payment goes over, with the [Long] it needs. */
    onIncrease: ((String, Long) -> Unit)? = null
) {
    var removing by remember { mutableStateOf(false) }
    val currency = s.account(e.account)?.currency.orEmpty()
    val budgetLines = if (e.status == FinanceEntry.WAITING) budgetStates(e.lines, budgets, all, except = e.id) else emptyList()
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("sentence", entrySentence(e, s)))
        // Answers to the organisation's own questions, retired ones included, each on its own line.
        s.questions.fields.forEach { field ->
            mv.mns.ngo.ui.members.shownValue(field, e.values[field.id])?.let { add(ClassicRow.Line("q-${field.id}", "${field.label}: $it")) }
        }
        val needed = s.ruleFor(e.type).needed.coerceAtLeast(1)
        add(ClassicRow.Line("status", when (e.status) {
            FinanceEntry.APPROVED -> if (e.approvedBy.isEmpty()) stringResource(R.string.finance_counted)
                else stringResource(R.string.finance_approved_by, e.approvedBy.joinToString(", "))
            FinanceEntry.WAITING -> if (needed > 1) stringResource(R.string.finance_waiting_count, e.approvals.size, needed)
                else stringResource(R.string.finance_status_waiting)
            else -> statusWords(e).orEmpty()
        }, error = e.status == FinanceEntry.NOT_APPROVED || e.status == FinanceEntry.REJECTED))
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
        if (canApprove) {
            add(ClassicRow.Action("approve", stringResource(R.string.finance_approve), ClassicRow.FILLED, enabled = !busy, onClick = onApprove))
            add(ClassicRow.Action("not-approve", stringResource(R.string.finance_send_back), enabled = !busy, onClick = onNotApprove))
            add(ClassicRow.Action("reject", stringResource(R.string.finance_reject), enabled = !busy, onClick = onReject))
        } else whyNotMe?.let { add(ClassicRow.Line("not-mine", stringResource(it))) }
        if (e.lines.size > 1) {
            add(ClassicRow.Heading("h-lines", pluralStringResource(R.plurals.finance_lines, e.lines.size, e.lines.size)))
            e.lines.forEachIndexed { index, line ->
                add(ClassicRow.Line("line-$index", listOf("${Money.shown(line.amount)} $currency".trim(), kindName(line.kind), line.purpose)
                    .filter { it.isNotBlank() }.joinToString(", ")))
            }
        }
        e.refundOf.takeIf { it.isNotEmpty() }?.let { id -> all.firstOrNull { it.id == id } }?.let { paid ->
            add(ClassicRow.Line("refund-of", stringResource(R.string.finance_refund_of, entrySentence(paid, s))))
        }
        // Money given back for this payment, which reduces it.
        all.filter { it.refundOf == e.id }.forEach { r -> add(ClassicRow.Line("refund-${r.id}", stringResource(R.string.finance_refunded, entrySentence(r, s)))) }
        if (e.reference.isNotBlank()) add(ClassicRow.Line("reference", stringResource(R.string.finance_reference_is, e.reference)))
        if (e.note.isNotBlank()) add(ClassicRow.Line("note", e.note))
        onReceipt?.let { add(ClassicRow.Action("receipt", stringResource(R.string.finance_receipt_open), onClick = it)) }
        if (e.recordedByName.isNotBlank() || e.recordedBy.isNotBlank()) {
            add(ClassicRow.Line("by", stringResource(R.string.finance_recorded_by, e.recordedByName.ifBlank { e.recordedBy })))
        }
        if (canChange) add(ClassicRow.Action("change", stringResource(R.string.finance_change), enabled = !busy, onClick = onChange))
        onRefund?.let { add(ClassicRow.Action("refund", stringResource(R.string.finance_record_refund), enabled = !busy, onClick = it)) }
        if (canRemove) {
            if (!removing) add(ClassicRow.Action("remove", stringResource(R.string.finance_remove), enabled = !busy) { removing = true })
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
        Button(onClick = { onSend(reason) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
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
    REQUEST(R.string.finance_not_approve, null, R.string.finance_not_approved_reason, R.string.finance_not_approve_send)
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
        stringResource(R.string.finance_col_who), stringResource(R.string.finance_kind), stringResource(R.string.finance_purpose),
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
            listOf(e.id, e.date, types[e.type].orEmpty(), account?.name.orEmpty(), who, if (l.kind.isEmpty()) "" else kindName(l.kind), l.purpose,
                b?.name.orEmpty(), b?.lines?.firstOrNull { it.id == l.budgetLine }?.name.orEmpty(), Money.typed(l.amount).ifEmpty { "0" },
                account?.currency.orEmpty(), e.reference, e.note, statusWords(e) ?: approved, e.approvedBy.joinToString(", "), e.recordedByName,
                if (e.receipt) yes else "") + answers
        }
    }
}
