package mv.mns.ngo.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.BudgetLine
import mv.mns.ngo.data.BudgetMove
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.Money
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** "planned 1,000.00, spent 750.00, left 250.00" (or "over by ..."). */
@Composable
internal fun planWords(planned: Long, spent: Long): String {
    val left = planned - spent
    return stringResource(if (left >= 0) R.string.finance_plan_left else R.string.finance_plan_over,
        Money.shown(planned), Money.shown(spent), Money.shown(kotlin.math.abs(left)))
}

/** The budgets, open ones first, each with what is planned, spent and left. */
@Composable
internal fun BudgetsPage(budgets: List<Budget>, all: List<FinanceEntry>, canManage: Boolean, returnTo: String?,
                         /** Events and projects named in entries without a budget of their own: each has a report too. */
                         others: List<String>,
                         onBudget: (String) -> Unit, onOther: (String) -> Unit, onAdd: () -> Unit, onBack: () -> Unit) {
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        if (canManage) add(ClassicRow.Action("add", stringResource(R.string.finance_budget_add), ClassicRow.FILLED, onClick = onAdd))
        if (budgets.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.finance_budgets_none)))
        budgets.sortedWith(compareBy<Budget> { it.closed }.thenByDescending { it.from }).forEach { b ->
            add(ClassicRow.Item(b.id, b.name, listOfNotNull(
                stringResource(if (b.kind == Budget.ANNUAL) R.string.finance_budget_annual else R.string.finance_budget_event),
                planWords(b.lines.sumOf { b.planned(it.id) }, FinanceMath.spent(b, all)),
                if (b.closed) stringResource(R.string.finance_budget_closed) else null
            ).joinToString(". "), openLabel) { onBudget(b.id) })
        }
        if (others.isNotEmpty()) {
            add(ClassicRow.Heading("h-others", stringResource(R.string.finance_other_events)))
            others.forEach { p -> add(ClassicRow.Item("p-$p", p, stringResource(R.string.finance_report_open), openLabel) { onOther(p) }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_budgets_and_reports)) }, rows = rows, focusId = returnTo)
}

/** One budget: each line with what is planned, spent and left; the moves between lines; its report. */
@Composable
internal fun BudgetPage(b: Budget, all: List<FinanceEntry>, canManage: Boolean, busy: Boolean, notice: Notice?,
                        onChange: () -> Unit, onMove: () -> Unit, onReport: () -> Unit, onBack: () -> Unit) {
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("about", listOfNotNull(
            stringResource(if (b.kind == Budget.ANNUAL) R.string.finance_budget_annual else R.string.finance_budget_event),
            if (b.from.isNotEmpty() || b.to.isNotEmpty()) stringResource(R.string.finance_budget_dates, Dates.shown(b.from), Dates.shown(b.to)) else null,
            b.decision.ifBlank { null }?.let { stringResource(R.string.finance_budget_decision_is, it) },
            if (b.closed) stringResource(R.string.finance_budget_closed) else null
        ).joinToString(". ")))
        val spentAll = FinanceMath.spent(b, all)
        add(ClassicRow.Line("total", stringResource(R.string.finance_budget_total, planWords(b.lines.sumOf { b.planned(it.id) }, spentAll))))
        add(ClassicRow.Heading("h-lines", pluralStringResource(R.plurals.finance_budget_lines, b.lines.size, b.lines.size)))
        b.lines.forEach { line ->
            add(ClassicRow.Line(line.id, "${line.name}: " + planWords(b.planned(line.id), FinanceMath.spent(b, line.id, all)) +
                if (line.perPerson) " " + stringResource(R.string.finance_line_per_person_is, line.people, line.days.coerceAtLeast(1), Money.shown(line.each)) else ""))
        }
        // Spent for the budget without a line chosen: said, so it can be put right.
        val unlined = spentAll - b.lines.sumOf { FinanceMath.spent(b, it.id, all) }
        if (unlined != 0L) add(ClassicRow.Line("unlined", stringResource(R.string.finance_budget_unlined, Money.shown(unlined))))
        if (b.moves.isNotEmpty()) {
            add(ClassicRow.Heading("h-moves", pluralStringResource(R.plurals.finance_budget_moves, b.moves.size, b.moves.size)))
            b.moves.forEachIndexed { index, m ->
                val from = b.lines.firstOrNull { it.id == m.from }?.name.orEmpty()
                val to = b.lines.firstOrNull { it.id == m.to }?.name.orEmpty()
                add(ClassicRow.Line("move-$index", listOf(Dates.shown(m.date), stringResource(R.string.finance_move_words, Money.shown(m.amount), from, to),
                    m.reason, m.by).filter { it.isNotBlank() }.joinToString(". ")))
            }
        }
        if (b.note.isNotBlank()) add(ClassicRow.Line("note", b.note))
        add(ClassicRow.Action("report", stringResource(R.string.finance_report_open), ClassicRow.FILLED, onClick = onReport))
        if (canManage) {
            if (b.lines.size > 1) add(ClassicRow.Action("move", stringResource(R.string.finance_move), enabled = !busy, onClick = onMove))
            add(ClassicRow.Action("change", stringResource(R.string.finance_budget_change), enabled = !busy, onClick = onChange))
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_budgets_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(b.name) }, rows = rows)
}

/** A line as typed: amounts stay text until saved. */
private data class LineInput(val id: String, val name: String, val kind: String, val amount: String, val perPerson: Boolean,
                             val people: String, val days: String, val each: String)

/**
 * Adding or changing a budget: its name, for the year or an event, its dates, the decision that
 * passed it, and its lines; a line is one amount or worked out per person and per day.
 */
@Composable
internal fun BudgetEditPage(start: Budget?, s: FinanceSettings, busy: Boolean, notice: Notice?, onSave: (Budget) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(start?.name.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(start?.kind ?: Budget.EVENT) }
    var from by rememberSaveable { mutableStateOf(start?.from ?: Conditions.today()) }
    var to by rememberSaveable { mutableStateOf(start?.to.orEmpty()) }
    var decision by rememberSaveable { mutableStateOf(start?.decision.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(start?.note.orEmpty()) }
    var closed by rememberSaveable { mutableStateOf(start?.closed ?: false) }
    var lines by remember { mutableStateOf((start?.lines ?: emptyList()).ifEmpty { listOf(BudgetLine(BudgetLine.newId(), "")) }.map {
        LineInput(it.id, it.name, it.kind, Money.typed(it.amount), it.perPerson, it.people.takeIf { n -> n > 0 }?.toString().orEmpty(),
            it.days.takeIf { n -> n > 0 }?.toString().orEmpty(), Money.typed(it.each))
    }) }
    var checked by remember { mutableStateOf(false) }

    fun built(l: LineInput): BudgetLine? {
        if (l.name.isBlank()) return null
        return if (l.perPerson) {
            val people = l.people.trim().toIntOrNull() ?: return null
            val days = l.days.trim().ifBlank { "1" }.toIntOrNull() ?: return null
            val each = Money.parse(l.each) ?: return null
            BudgetLine(l.id, l.name.trim(), l.kind, 0, people, days, each)
        } else BudgetLine(l.id, l.name.trim(), l.kind, Money.parse(l.amount.ifBlank { "0" }) ?: return null)
    }
    val made = lines.map { built(it) }
    val total = made.sumOf { it?.planned ?: 0 }

    Page(top = { FinanceHeading(start?.name ?: stringResource(R.string.finance_budget_add)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.finance_budget_name), kind = InputKind.Words, enabled = !busy,
                    help = stringResource(R.string.finance_budget_name_help),
                    error = if (checked && name.isBlank()) stringResource(R.string.finance_error_budget_name) else null)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.finance_budget_kind), listOf(Budget.EVENT to stringResource(R.string.finance_budget_event),
                Budget.ANNUAL to stringResource(R.string.finance_budget_annual)), kind, !busy) { kind = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.finance_budget_from), from, enabled = !busy) { picked -> picked?.let { from = it } }
            DateChoice(stringResource(R.string.finance_budget_to), to.ifEmpty { null }, enabled = !busy) { picked -> to = picked.orEmpty() }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(decision, { decision = it }, stringResource(R.string.finance_budget_decision), enabled = !busy,
                    help = stringResource(R.string.finance_budget_decision_help))
            }
        }
        lines.forEachIndexed { index, l -> key(l.id) {
            fun changed(n: LineInput) { lines = lines.map { if (it.id == l.id) n else it } }
            SectionTitle(stringResource(R.string.finance_line_heading, index + 1))
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(l.name, { changed(l.copy(name = it)) }, stringResource(R.string.finance_budget_line_name), enabled = !busy,
                        help = stringResource(R.string.finance_budget_line_name_help),
                        error = if (checked && l.name.isBlank()) stringResource(R.string.finance_error_line_name) else null)
                }
                DropDownChoice(stringResource(R.string.finance_kind), listOf("" to stringResource(R.string.finance_no_kind)) +
                    s.offeredSpendingKinds.map { it to kindName(it) }, l.kind, !busy) { changed(l.copy(kind = it)) }
                CheckRow(stringResource(R.string.finance_line_per_person), stringResource(R.string.finance_line_per_person_help), l.perPerson, !busy) {
                    changed(l.copy(perPerson = it))
                }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (l.perPerson) {
                        TextInput(l.people, { changed(l.copy(people = it)) }, stringResource(R.string.finance_line_people), kind = InputKind.Number, enabled = !busy)
                        TextInput(l.days, { changed(l.copy(days = it)) }, stringResource(R.string.finance_line_days), kind = InputKind.Number, enabled = !busy)
                        TextInput(l.each, { changed(l.copy(each = it)) }, stringResource(R.string.finance_line_each), kind = InputKind.Number, enabled = !busy)
                        made[index]?.let { StatusText(stringResource(R.string.finance_line_worked_out, Money.shown(it.planned)), isError = false) }
                    } else {
                        TextInput(l.amount, { changed(l.copy(amount = it)) }, stringResource(R.string.finance_line_amount), kind = InputKind.Number, enabled = !busy)
                    }
                    if (checked && l.name.isNotBlank() && made[index] == null) StatusText(stringResource(R.string.finance_error_amount), isError = true)
                }
                if (lines.size > 1 && !busy) {
                    TextButton(onClick = { lines = lines.filter { it.id != l.id } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.finance_line_remove, index + 1))
                    }
                }
            }
        } }
        OutlinedButton(onClick = { lines = lines + LineInput(BudgetLine.newId(), "", "", "", false, "", "", "") }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_budget_line_add)) }
        StatusText(stringResource(R.string.finance_total_of_lines, Money.shown(total)), isError = false, Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(note, { note = it }, stringResource(R.string.finance_note), kind = InputKind.Lines, enabled = !busy)
            }
            if (start != null) CheckRow(stringResource(R.string.finance_budget_closed_check), stringResource(R.string.finance_budget_closed_help), closed, !busy) { closed = it }
        }
        Button(onClick = {
            checked = true
            if (name.isNotBlank() && made.all { it != null }) {
                onSave(Budget(start?.id ?: Budget.newId(), name.trim(), kind, from, to, made.filterNotNull(), start?.moves.orEmpty(),
                    decision.trim(), note.trim(), closed))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** Moving money from one line of a budget to another, with why (kept with the budget and in the history). */
@Composable
internal fun MovePage(b: Budget, all: List<FinanceEntry>, myName: String, busy: Boolean, notice: Notice?, onSave: (BudgetMove) -> Unit, onCancel: () -> Unit) {
    var from by rememberSaveable { mutableStateOf(b.lines.firstOrNull()?.id.orEmpty()) }
    var to by rememberSaveable { mutableStateOf(b.lines.getOrNull(1)?.id.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf("") }
    var reason by rememberSaveable { mutableStateOf("") }
    var checked by remember { mutableStateOf(false) }
    val value = Money.parse(amount)
    val options = b.lines.map { l -> l.id to "${l.name}: " + planWords(b.planned(l.id), FinanceMath.spent(b, l.id, all)) }
    Page(top = { FinanceHeading(stringResource(R.string.finance_move)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Section {
            DropDownChoice(stringResource(R.string.finance_move_from), options, from, !busy) { from = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.finance_move_to), options, to, !busy,
                error = if (checked && to == from) stringResource(R.string.finance_error_move_same) else null) { to = it }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(amount, { amount = it }, stringResource(R.string.finance_line_amount), kind = InputKind.Number, enabled = !busy,
                    error = if (checked && (value ?: 0) <= 0) stringResource(R.string.finance_error_amount) else null)
                TextInput(reason, { reason = it }, stringResource(R.string.finance_move_reason), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.finance_move_reason_help))
            }
        }
        Button(onClick = {
            checked = true
            if (to != from && (value ?: 0) > 0) onSave(BudgetMove(from, to, value!!, reason.trim(), myName, Conditions.today()))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_move)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * An event's or project's report, written from its entries (never typed, so it always adds up):
 * what it raised and from whom, what it spent by kind with each share, the surplus or shortfall,
 * and the budget against what was spent. Read here, copied or shared.
 */
@Composable
internal fun reportLines(title: String, budget: Budget?, purpose: String, all: List<FinanceEntry>, currency: String): List<String> {
    val r = FinanceMath.eventReport(all, budget, purpose)
    fun money(v: Long) = "${Money.shown(v)} $currency".trim()
    fun share(v: Long, of: Long) = if (of > 0) " (${"%.1f".format(java.util.Locale.US, v * 100.0 / of)}%)" else ""
    return buildList {
        add(title)
        if (r.first.isNotEmpty()) add(stringResource(R.string.finance_report_dates, Dates.shown(r.first), Dates.shown(r.last)))
        add("")
        add(stringResource(R.string.finance_report_raised, money(r.raised)))
        r.raisedBy.forEach { (who, v) -> add("- ${who.ifBlank { stringResource(R.string.finance_contact_none) }}: ${money(v)}") }
        add("")
        add(stringResource(R.string.finance_report_spent, money(r.spent)))
        r.spentOn.forEach { (kind, v) -> add("- ${kindName(kind)}: ${money(v)}${share(v, r.spent)}") }
        add("")
        add(stringResource(if (r.surplus >= 0) R.string.finance_report_surplus else R.string.finance_report_shortfall, money(kotlin.math.abs(r.surplus))))
        if (budget != null && budget.lines.isNotEmpty()) {
            add("")
            add(stringResource(R.string.finance_report_budget))
            budget.lines.forEach { l -> add("- ${l.name}: " + planWords(budget.planned(l.id), FinanceMath.spent(budget, l.id, all))) }
        }
    }
}

/**
 * The annual financial report (owner, 2026-10-27: like the 2025 report, but calculated from the
 * entries so every figure adds up), one part per currency: summary, money in by kind and by who
 * gave it, money out by kind with shares, each event or project, and every account at the end.
 */
@Composable
internal fun yearReportLines(year: String, organisation: String, accounts: List<mv.mns.ngo.data.FinanceAccount>, all: List<FinanceEntry>): List<String> {
    fun share(v: Long, of: Long) = if (of > 0) " (${"%.1f".format(java.util.Locale.US, v * 100.0 / of)}%)" else ""
    return buildList {
        add(stringResource(R.string.finance_year_title, year))
        if (organisation.isNotBlank()) add(organisation)
        add(stringResource(R.string.finance_report_dates, Dates.shown("$year-01-01"), Dates.shown("$year-12-31")))
        accounts.groupBy { it.currency }.forEach { (currency, group) ->
            val ids = group.map { it.id }.toSet()
            val r = FinanceMath.yearReport(year, group, all.filter { it.account in ids || it.toAccount in ids })
            fun money(v: Long) = "${Money.shown(v)} $currency".trim()
            add("")
            add(stringResource(R.string.finance_year_summary, currency))
            add(stringResource(R.string.finance_year_opening, money(r.opening)))
            add(stringResource(R.string.finance_report_raised, money(r.income)))
            add(stringResource(R.string.finance_report_spent, money(r.spending)))
            add(stringResource(if (r.surplus >= 0) R.string.finance_report_surplus else R.string.finance_report_shortfall, money(kotlin.math.abs(r.surplus))))
            add(stringResource(R.string.finance_year_closing, money(r.closing)))
            val held = group.sumOf { it.held }
            if (held > 0) add(stringResource(R.string.finance_held, money(held)))
            if (r.incomeByKind.isNotEmpty()) {
                add("")
                add(stringResource(R.string.finance_year_income_kinds))
                r.incomeByKind.forEach { (kind, v) -> add("- ${kindName(kind)}: ${money(v)}${share(v, r.income)}") }
                add(stringResource(R.string.finance_year_givers))
                r.incomeBy.take(15).forEach { (who, v) -> add("- ${who.ifBlank { stringResource(R.string.finance_contact_none) }}: ${money(v)}") }
            }
            if (r.spendingByKind.isNotEmpty()) {
                add("")
                add(stringResource(R.string.finance_year_spending_kinds))
                r.spendingByKind.forEach { (kind, v) -> add("- ${kindName(kind)}: ${money(v)}${share(v, r.spending)}") }
            }
            if (r.events.isNotEmpty()) {
                add("")
                add(stringResource(R.string.finance_year_events))
                r.events.forEach { (name, e) ->
                    add("- $name: " + stringResource(R.string.finance_year_event_words, money(e.raised), money(e.spent),
                        stringResource(if (e.surplus >= 0) R.string.finance_report_surplus else R.string.finance_report_shortfall, money(kotlin.math.abs(e.surplus)))))
                }
            }
            add("")
            add(stringResource(R.string.finance_year_accounts))
            group.forEach { a ->
                val end = FinanceMath.balanceBefore(a, all, "$year-12-32")
                add("- ${a.name}: ${money(end - a.held)}" + if (a.held > 0) ". " + stringResource(R.string.finance_held, money(a.held)) else "")
            }
            add("")
            add(pluralStringResource(R.plurals.finance_year_made_from, r.entries, r.entries))
        }
    }
}
