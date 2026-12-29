package mv.mns.ngo.ui.finance

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.LaunchedEffect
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
import mv.mns.ngo.data.BudgetChange
import mv.mns.ngo.data.BudgetLine
import mv.mns.ngo.data.BudgetMove
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.PlanSuggestions
import mv.mns.ngo.data.SharedMeeting
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ChoiceButton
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

/**
 * For each budget (and line) [lines] are linked to: "Awareness Camp 1, Food: planned 1,000.00,
 * spent 750.00, left 250.00", so whoever approves sees what is left before deciding (owner,
 * 2026-11-01). Counts approved spending, leaving out [except] (the entry itself).
 */
@Composable
internal fun budgetStates(lines: List<mv.mns.ngo.data.EntryLine>, budgets: List<Budget>, all: List<FinanceEntry>, except: String = ""): List<String> =
    lines.filter { it.budget.isNotEmpty() }.map { it.budget to it.budgetLine }.distinct().mapNotNull { (budgetId, lineId) ->
        val b = budgets.firstOrNull { it.id == budgetId } ?: return@mapNotNull null
        val line = b.lines.firstOrNull { it.id == lineId }
        val what = listOfNotNull(b.name, line?.name).joinToString(", ")
        stringResource(R.string.finance_budget_state, what,
            planWords(line?.let { b.planned(it.id) } ?: b.total, FinanceMath.spentExcept(b, line?.id, all, except)))
    }

/** The budgets, open ones first, each with what is planned, spent and left; the year's summary. */
@Composable
internal fun BudgetsPage(budgets: List<Budget>, all: List<FinanceEntry>, canManage: Boolean, returnTo: String?,
                         /** Events and projects named in entries without a budget of their own: each has a report too. */
                         others: List<String>,
                         onBudget: (String) -> Unit, onOther: (String) -> Unit, onAdd: () -> Unit, onYear: (String) -> Unit, onBack: () -> Unit,
                         /** Opens a programme's report (its budgets together). */
                         onProgramme: (String) -> Unit = {},
                         /** Making an event name already in the books a budget (those who manage budgets; null: not offered). */
                         onMakeBudget: (() -> Unit)? = null,
                         /** How many activities held every year are not planned for [nextYear] yet (0: not offered). */
                         suggestions: Int = 0, nextYear: String = "", onSuggestions: () -> Unit = {},
                         /** The budgets as a file to import again (those who plan budgets or may take finance out; null: not offered). */
                         onExport: (() -> Unit)? = null, busy: Boolean = false, notice: Notice? = null,
                         /** This year ("2026"): shown first; next year's plans and earlier years are chosen from a list. */
                         thisYear: String = "") {
    val openLabel = stringResource(R.string.org_open)
    // One year at a time (owner, 2026-12-30: next year's plans, this year's running budgets and last year's together on
    // one page were too much): this year first, or the newest when this year has none; the others a choice away.
    val yearOf = { b: Budget -> b.from.take(4).ifBlank { b.to.take(4) } }
    val years = budgets.map(yearOf).filter { it.isNotBlank() }.distinct().sortedDescending()
    var year by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    val shownYear = year.takeIf { it in years } ?: thisYear.takeIf { it in years } ?: years.firstOrNull().orEmpty()
    val inYear = budgets.filter { yearOf(it) == shownYear || (yearOf(it).isBlank() && shownYear == years.firstOrNull()) }
    val nextWord = stringResource(R.string.finance_year_next)
    val thisWord = stringResource(R.string.finance_year_this)
    val lastWord = stringResource(R.string.finance_year_last)
    val yearLabels = years.map { y ->
        val n = budgets.count { yearOf(it) == y }
        val which = thisYear.toIntOrNull()?.let { t -> when (y.toIntOrNull()) { t + 1 -> nextWord; t -> thisWord; t - 1 -> lastWord; else -> null } }
        y to androidx.compose.ui.res.pluralStringResource(R.plurals.finance_year_budgets, n, listOfNotNull(y, which).joinToString(", "), n)
    }
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        if (canManage) add(ClassicRow.Action("add", stringResource(R.string.finance_budget_add), ClassicRow.FILLED, onClick = onAdd))
        // Near the top, where it is found (owner, 2026-12-30: at the end of a long list it went unnoticed).
        if (onExport != null && budgets.isNotEmpty()) add(ClassicRow.Action("export", stringResource(R.string.finance_budgets_export), enabled = !busy, onClick = onExport))
        if (suggestions > 0) add(ClassicRow.Action("suggestions",
            pluralStringResource(R.plurals.plan_suggestions_open, suggestions, nextYear, suggestions), onClick = onSuggestions))
        if (years.size > 1) add(ClassicRow.Choice("which-year", stringResource(R.string.finance_budgets_which_year), yearLabels, shownYear) { year = it })
        if (budgets.isNotEmpty()) add(ClassicRow.Action("year", stringResource(R.string.finance_budgets_year_of, shownYear.ifBlank { thisYear }), onClick = { onYear(shownYear.ifBlank { thisYear }) }))
        if (budgets.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.finance_budgets_none), tone = ClassicRow.EMPTY))
        // Programmes first: each a series of budgets reported together.
        val byProgramme = inYear.filter { it.programme.isNotBlank() }.groupBy { it.programme }
        if (byProgramme.isNotEmpty()) {
            add(ClassicRow.Heading("h-programmes", stringResource(R.string.finance_programmes)))
            byProgramme.toSortedMap(String.CASE_INSENSITIVE_ORDER).forEach { (p, list) ->
                add(ClassicRow.Item("prog-$p", p, listOf(pluralStringResource(R.plurals.finance_programme_budgets, list.size, list.size),
                    planWords(list.sumOf { it.total }, list.sumOf { FinanceMath.spent(it, all) })).joinToString(". "), openLabel) { onProgramme(p) })
            }
            add(ClassicRow.Heading("h-budgets", stringResource(R.string.finance_budgets_each)))
        }
        inYear.sortedWith(compareBy<Budget> { it.closed }.thenByDescending { it.from }).forEach { b ->
            add(ClassicRow.Item(b.id, b.name, listOfNotNull(
                stringResource(if (b.kind == Budget.ANNUAL) R.string.finance_budget_annual else R.string.finance_budget_event),
                planWords(b.total, FinanceMath.spent(b, all)),
                if (b.closed) stringResource(R.string.finance_budget_closed) else null
            ).joinToString(". "), openLabel) { onBudget(b.id) })
        }
        if (others.isNotEmpty()) {
            add(ClassicRow.Heading("h-others", stringResource(R.string.finance_other_events)))
            others.forEach { p -> add(ClassicRow.Item("p-$p", p, stringResource(R.string.finance_report_open), openLabel) { onOther(p) }) }
            onMakeBudget?.let { add(ClassicRow.Action("make-budget", stringResource(R.string.finance_make_budget_from_name), onClick = it)) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_budgets_and_reports)) }, rows = rows, focusId = returnTo)
}

/**
 * Finance, Budgets, "Plan 2027": the activities held every year that are not planned yet, each with the years it was
 * held and what it cost last time; one opens a new budget for next year already filled in, to adjust and save.
 */
@Composable
internal fun PlanSuggestionsPage(year: String, suggestions: List<PlanSuggestions.Suggestion>, currency: String, returnTo: String?,
                                 onPick: (String) -> Unit, onBack: () -> Unit) {
    val rows = buildList {
        add(ClassicRow.Line("about", stringResource(R.string.plan_suggestions_about, year)))
        if (suggestions.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.plan_suggestions_none, year), tone = ClassicRow.EMPTY))
        suggestions.forEach { s ->
            val spent = "${Money.shown(s.spent)} $currency".trim()
            val planned = "${Money.shown(s.last.total)} $currency".trim()
            add(ClassicRow.Item("s-${s.key}", s.last.name, stringResource(R.string.plan_suggestion_detail, s.years.joinToString(", "), s.last.year, spent, planned),
                stringResource(R.string.plan_suggestion_use)) { onPick(s.key) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_budgets_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.plan_suggestions_heading, year)) }, rows = rows, focusId = returnTo)
}

/** The four quarters' names, in order. */
@Composable
private fun quarterNames(): List<String> = listOf(R.string.finance_quarter_1, R.string.finance_quarter_2, R.string.finance_quarter_3,
    R.string.finance_quarter_4).map { stringResource(it) }

/** "January to March 5,000.00, April to June 2,000.00, ...", the quarters that have an amount. */
@Composable
private fun quarterWords(quarters: List<Long>): String {
    val names = quarterNames()
    return quarters.mapIndexedNotNull { i, amount -> if (amount > 0) "${names[i]} ${Money.shown(amount)}" else null }.joinToString(", ")
}

/**
 * Every budget of a year, with what was planned, spent and left and the money raised for it, and
 * the totals (owner, 2026-11-01): the year at a glance, and with the quarters, next year's plans.
 */
@Composable
internal fun BudgetYearPage(year: String, budgets: List<Budget>, all: List<FinanceEntry>, onYear: (String) -> Unit,
                            onBudget: (String) -> Unit, onBack: () -> Unit, focusId: String? = null) {
    val openLabel = stringResource(R.string.org_open)
    val years = (budgets.map { it.year }.filter { it.isNotEmpty() } + year).distinct().sortedDescending()
    val inYear = budgets.filter { it.year == year }.sortedBy { it.name.lowercase() }
    fun raised(b: Budget) = FinanceMath.eventReport(all, b, "").raisedBy.sumOf { it.second }
    val rows = buildList {
        add(ClassicRow.Choice("year", stringResource(R.string.finance_year_choice), years.map { it to it }, year, onSelect = onYear))
        if (inYear.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.finance_budgets_year_none), tone = ClassicRow.EMPTY))
        else {
            val planned = inYear.sumOf { it.total }
            val spent = inYear.sumOf { FinanceMath.spent(it, all) }
            add(ClassicRow.Line("total", stringResource(R.string.finance_budgets_year_total, planWords(planned, spent)) + " " +
                stringResource(R.string.finance_raised, Money.shown(inYear.sumOf { raised(it) }))))
            val quarters = (0..3).map { q -> inYear.sumOf { it.quarters.getOrElse(q) { 0L } } }
            if (quarters.any { it > 0 }) add(ClassicRow.Line("quarters", stringResource(R.string.finance_year_quarters, quarterWords(quarters))))
            inYear.forEach { b ->
                add(ClassicRow.Item(b.id, b.name, listOfNotNull(
                    planWords(b.total, FinanceMath.spent(b, all)),
                    raised(b).takeIf { it > 0 }?.let { stringResource(R.string.finance_raised, Money.shown(it)) },
                    if (b.closed) stringResource(R.string.finance_budget_closed) else null
                ).joinToString(". "), openLabel) { onBudget(b.id) })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_budgets_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_budgets_year_heading, year)) }, rows = rows, focusId = focusId)
}

/**
 * One budget: each line with what is planned, spent and left and, under it, the payments on it (each opens the entry,
 * owner 2026-11-03); the payments on no line; the moves between lines; its report.
 */
@Composable
internal fun BudgetPage(b: Budget, all: List<FinanceEntry>, s: FinanceSettings, canManage: Boolean, busy: Boolean, notice: Notice?,
                        focusId: String?, onEntry: (row: String, entry: String) -> Unit, onPlace: () -> Unit,
                        onChange: () -> Unit, onMove: () -> Unit, onReport: () -> Unit, onMeeting: (() -> Unit)?, onBack: () -> Unit,
                        /** Removing it, offered while the organisation is trying the app and nothing is linked to it; null otherwise. */
                        onRemove: (() -> Unit)? = null) {
    var removing by androidx.compose.runtime.saveable.rememberSaveable(b.id) { androidx.compose.runtime.mutableStateOf(false) }
    val paid = FinanceMath.sorted(all.filter { e -> e.status == FinanceEntry.APPROVED && (e.type == FinanceEntry.OUT || e.type == FinanceEntry.REFUND) &&
        e.lines.any { it.budget == b.id } })
    val open = stringResource(R.string.org_open)
    val spentAll = FinanceMath.spent(b, all)
    val lineIds = b.lines.map { it.id }.toSet()
    val loose = paid.filter { e -> e.lines.any { it.budget == b.id && it.budgetLine !in lineIds } }
    // The summary and what can be done first, as accounting apps open a budget; the long lists after (owner, 2026-11-08).
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("about", listOfNotNull(
            stringResource(if (b.kind == Budget.ANNUAL) R.string.finance_budget_annual else R.string.finance_budget_event),
            if (b.from.isNotEmpty() || b.to.isNotEmpty()) stringResource(R.string.finance_budget_dates, Dates.shown(b.from), Dates.shown(b.to)) else null,
            b.decision.ifBlank { null }?.let { stringResource(R.string.finance_budget_decision_is, it) },
            if (b.closed) stringResource(R.string.finance_budget_closed) else null
        ).joinToString(". ")))
        if (b.note.isNotBlank()) add(ClassicRow.Line("note", b.note))
        add(ClassicRow.Line("total", stringResource(R.string.finance_budget_total, planWords(b.total, spentAll)),
            error = spentAll > b.total && b.total > 0, tone = ClassicRow.GOOD))
        if (b.quarters.any { it > 0 }) add(ClassicRow.Line("quarters", stringResource(R.string.finance_year_quarters, quarterWords(b.quarters))))
        // The amount passed, not yet given to a line (said, so nobody invents a line to make the totals agree).
        if (b.unallocated > 0) add(ClassicRow.Line("not-given", stringResource(R.string.finance_budget_not_given, Money.shown(b.unallocated))))
        if (b.lines.isNotEmpty()) {
            // Spent for the budget without a line chosen: said, so it can be put right.
            val unlined = spentAll - b.lines.sumOf { FinanceMath.spent(b, it.id, all) }
            if (unlined != 0L) add(ClassicRow.Line("unlined", stringResource(R.string.finance_budget_unlined, Money.shown(unlined)), tone = ClassicRow.WARN))
        }
        add(ClassicRow.Action("report", stringResource(R.string.finance_report_open), ClassicRow.FILLED, onClick = onReport))
        if (canManage) {
            add(ClassicRow.Action("change", stringResource(R.string.finance_budget_change), enabled = !busy, onClick = onChange))
            if (b.lines.size > 1) add(ClassicRow.Action("move", stringResource(R.string.finance_move), enabled = !busy, onClick = onMove))
            if (loose.isNotEmpty() && FinanceMath.withoutLine(b, all).isNotEmpty())
                add(ClassicRow.Action("place", stringResource(R.string.finance_place_payments), enabled = !busy, onClick = onPlace))
        }
        onMeeting?.let { add(ClassicRow.Action("meeting", stringResource(R.string.finance_open_meeting), onClick = it)) }
        onRemove?.let { remove ->
            if (!removing) add(ClassicRow.Action("remove", stringResource(R.string.finance_budget_remove, b.name), enabled = !busy) { removing = true })
            else {
                add(ClassicRow.Line("remove-ask", stringResource(R.string.finance_budget_remove_ask, b.name), error = true, live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.finance_budget_remove_yes), ClassicRow.DANGER, enabled = !busy) { removing = false; remove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.finance_budget_remove_no)) { removing = false })
            }
        }
        // Spent by kind, and by label when its payments carry any: one decision paying for two things shows each
        // (Road race 2025: the race, and the t-shirts labelled "T-shirt fundraising").
        val byKind = FinanceMath.spentBy(b, all) { it.kind }
        if (byKind.isNotEmpty()) {
            add(ClassicRow.Heading("h-kinds", stringResource(R.string.finance_spent_by_kind)))
            byKind.forEach { (k, n) -> add(ClassicRow.Line("kind-$k", "${if (k.isEmpty()) stringResource(R.string.finance_kind_none) else kindName(k)}: ${Money.shown(n)}")) }
        }
        val byLabel = FinanceMath.spentBy(b, all) { it.label.trim() }
        if (byLabel.any { it.first.isNotEmpty() }) {
            add(ClassicRow.Heading("h-labels", stringResource(R.string.finance_spent_by_label)))
            byLabel.forEach { (l, n) -> add(ClassicRow.Line("label-$l", "${l.ifEmpty { stringResource(R.string.finance_label_none) }}: ${Money.shown(n)}")) }
        }
        // Each line with what it planned, spent and has left, and its payments under it (each opens the entry).
        if (b.lines.isNotEmpty()) {
            add(ClassicRow.Heading("h-lines", pluralStringResource(R.plurals.finance_budget_lines, b.lines.size, b.lines.size)))
            b.lines.forEach { line ->
                add(ClassicRow.Heading(line.id, "${line.name}: " + planWords(b.planned(line.id), FinanceMath.spent(b, line.id, all)) +
                    if (line.workedOut) " " + lineWorking(line) else ""))
                val on = paid.filter { e -> e.lines.any { it.budget == b.id && it.budgetLine == line.id } }
                if (on.isEmpty()) add(ClassicRow.Line("${line.id}-none", stringResource(R.string.finance_line_no_payments)))
                on.forEach { e ->
                    // A payment in parts: how much of it is on this line, as the line counts only that.
                    val here = e.lines.filter { it.budget == b.id && it.budgetLine == line.id }.sumOf { it.amount }
                    val part = if (e.lines.size > 1) " " + stringResource(R.string.finance_line_part_of, Money.shown(here)) else ""
                    "${line.id}/${e.id}".let { row -> add(ClassicRow.Item(row, entrySentence(e, s, withStatus = false) + part, null, open) { onEntry(row, e.id) }) }
                }
            }
            // Payments of the budget on no line (or on a line since removed).
            if (loose.isNotEmpty()) {
                add(ClassicRow.Heading("h-loose", pluralStringResource(R.plurals.finance_budget_no_line, loose.size, loose.size)))
                loose.forEach { e -> "loose/${e.id}".let { row -> add(ClassicRow.Item(row, entrySentence(e, s, withStatus = false), null, open) { onEntry(row, e.id) }) } }
            }
        }
        // A budget of one total: its payments, each opening the entry (as lines list theirs).
        if (b.lines.isEmpty() && paid.isNotEmpty()) {
            add(ClassicRow.Heading("h-paid", pluralStringResource(R.plurals.finance_budget_payments, paid.size, paid.size)))
            paid.forEach { e -> "paid/${e.id}".let { row -> add(ClassicRow.Item(row, entrySentence(e, s, withStatus = false), null, open) { onEntry(row, e.id) }) } }
        }
        if (b.changes.isNotEmpty()) {
            add(ClassicRow.Heading("h-changes", stringResource(R.string.finance_budget_changes)))
            b.changes.forEachIndexed { index, c ->
                add(ClassicRow.Line("change-$index", listOf(stringResource(R.string.finance_budget_change_line, Dates.shown(c.date), Money.shown(c.before), Money.shown(c.after)),
                    c.decision, c.by).filter { it.isNotBlank() }.joinToString(" ")))
            }
        }
        if (b.moves.isNotEmpty()) {
            add(ClassicRow.Heading("h-moves", pluralStringResource(R.plurals.finance_budget_moves, b.moves.size, b.moves.size)))
            b.moves.forEachIndexed { index, m ->
                val from = b.lines.firstOrNull { it.id == m.from }?.name.orEmpty()
                val to = b.lines.firstOrNull { it.id == m.to }?.name.orEmpty()
                add(ClassicRow.Line("move-$index", listOf(Dates.shown(m.date), stringResource(R.string.finance_move_words, Money.shown(m.amount), from, to),
                    m.reason, m.by).filter { it.isNotBlank() }.joinToString(". ")))
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_budgets_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(b.name) }, rows = rows, focusId = focusId)
}

/**
 * Putting a budget's payments that are on no line on their lines in one step (owner, 2026-11-03: lines added after the
 * payments were imported): each payment with the line of its kind already chosen, the unclear ones to choose; only the
 * line changes (amounts, kinds and approvals stay, as the rules check).
 */
@Composable
internal fun PlacePaymentsPage(b: Budget, all: List<FinanceEntry>, s: FinanceSettings, busy: Boolean, notice: Notice?,
                               onSave: (List<FinanceEntry>) -> Unit, onCancel: () -> Unit) {
    val waiting = FinanceMath.withoutLine(b, all)
    var chosen by remember(b.id) { mutableStateOf(waiting.associate { (e, line) -> e.id to line }) }
    val placed = waiting.mapNotNull { (e, _) -> chosen[e.id]?.takeIf { it.isNotEmpty() }?.let { FinanceMath.onLine(e, b, it) } }
    Page(top = { FinanceHeading(stringResource(R.string.finance_place_payments)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Text(stringResource(R.string.finance_place_help, b.name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            waiting.forEachIndexed { index, (e, _) ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(entrySentence(e, s, withStatus = false), listOf("" to stringResource(R.string.finance_import_line_none)) +
                    b.lines.map { it.id to it.name }, chosen[e.id].orEmpty(), !busy) { chosen = chosen + (e.id to it) }
            }
        }
        val left = waiting.size - placed.size
        if (left > 0) StatusText(pluralStringResource(R.plurals.finance_place_left, left, left), isError = false, Modifier.padding(horizontal = 4.dp))
        Button(onClick = { if (placed.isNotEmpty()) onSave(placed) }, enabled = !busy && placed.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(R.plurals.finance_place_go, placed.size, placed.size))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** A line as typed: amounts stay text until saved. */
private data class LineInput(val id: String, val name: String, val kind: String, val amount: String, val workedOut: Boolean,
                             val count: String, val times: String, val each: String, val unit: String, val timesUnit: String) {
    /** Nothing written in it: added and left, so it is no line. */
    fun isEmpty() = name.isBlank() && amount.isBlank() && count.isBlank() && each.isBlank() && times.isBlank()
}

/**
 * Adding or changing a budget, in parts like Set up a group (owner, 2026-11-08): About (name, for the year or an
 * event, dates, description, programme), Money (one total or lines, the amount passed, the meeting decision that
 * passed it, quarters) and Lines (each line on its own page: one amount, or worked out as the proposal writes it).
 */
@Composable
internal fun BudgetEditPage(start: Budget?, s: FinanceSettings, busy: Boolean, notice: Notice?,
                            /** Said with a change to the whole plan. */
                            myName: String = "",
                            /** An amount a payment waiting for approval needs added (opened from that payment). */
                            extra: Long = 0,
                            /** Shared meetings to choose the approving decision from; read only while choosing. */
                            meetings: @Composable () -> List<SharedMeeting>?,
                            onSave: (Budget) -> Unit, onCancel: () -> Unit,
                            /** Programmes used by other budgets, offered so the same name is chosen, not typed again. */
                            programmes: List<String> = emptyList(),
                            /**
                             * A new budget's first values: "Make it a budget" (the event name and its payments' dates), or a
                             * suggestion for next year (also its amount, quarter and a note of what it cost last time).
                             */
                            prefill: Budget? = null) {
    val seed = start ?: prefill
    var name by rememberSaveable { mutableStateOf(seed?.name.orEmpty()) }
    var names by remember { mutableStateOf(seed?.names.orEmpty()) }
    var programme by rememberSaveable { mutableStateOf(seed?.programme.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(seed?.kind ?: Budget.EVENT) }
    var from by rememberSaveable { mutableStateOf(seed?.from?.ifEmpty { null } ?: Conditions.today()) }
    var to by rememberSaveable { mutableStateOf(seed?.to.orEmpty()) }
    var decision by rememberSaveable { mutableStateOf(start?.decision.orEmpty()) }
    var decisionMeeting by rememberSaveable { mutableStateOf(start?.decisionMeeting.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(seed?.note.orEmpty()) }
    var closed by rememberSaveable { mutableStateOf(start?.closed ?: false) }
    // A new budget starts as one total, the simplest; lines are there for those who plan in detail.
    var split by rememberSaveable { mutableStateOf(start?.lines?.isNotEmpty() ?: false) }
    // Opened to cover a payment over the budget: a one-total budget already has the shortfall added.
    var amount by rememberSaveable { mutableStateOf(Money.typed((start?.amount ?: prefill?.amount ?: 0) + if (start != null && start.lines.isEmpty()) extra else 0)) }
    var changeWords by rememberSaveable { mutableStateOf("") }
    var changeMeeting by rememberSaveable { mutableStateOf("") }
    var pickingFor by rememberSaveable { mutableStateOf("approval") }
    var byQuarter by rememberSaveable { mutableStateOf(seed?.quarters?.isNotEmpty() ?: false) }
    var quarters by remember { mutableStateOf((seed?.quarters ?: emptyList()).map { Money.typed(it) }.ifEmpty { List(4) { "" } }) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // A new budget starts with no line: each is added with "Add a line" (a ready-made empty one made a line too many).
    var lines by remember { mutableStateOf((start?.lines ?: emptyList()).map {
        LineInput(it.id, it.name, it.kind, Money.typed(it.amount), it.workedOut, it.count.takeIf { n -> n > 0 }?.toString().orEmpty(),
            it.times.takeIf { n -> n > 0 }?.toString().orEmpty(), Money.typed(it.each), it.unit, it.timesUnit)
    }) }
    var checked by remember { mutableStateOf(false) }
    // The part open (null: the short page of parts). A new budget starts with About; back from a part, focus returns to it.
    var part by rememberSaveable { mutableStateOf<String?>(if (start == null) PART_ABOUT else null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }

    if (picking) {
        BackHandler { picking = false }
        // The pattern itself ("meeting, date: decision"), filled in once a decision is chosen.
        val chooseWords = stringResource(R.string.finance_decision_words)
        DecisionPickPage(meetings(), if (pickingFor == "change") changeMeeting else decisionMeeting,
            onPick = { m, words ->
                val chosen = String.format(chooseWords, listOf(m.groupName, m.number).filter { it.isNotBlank() }.joinToString(" "), Dates.shown(m.date), words)
                if (pickingFor == "change") { changeWords = chosen; changeMeeting = m.id } else { decision = chosen; decisionMeeting = m.id }
                picking = false
            },
            onNone = { if (pickingFor == "change") changeMeeting = "" else decisionMeeting = ""; picking = false },
            onCancel = { picking = false })
        return
    }

    fun built(l: LineInput): BudgetLine? {
        if (l.name.isBlank()) return null
        return if (l.workedOut) {
            val count = l.count.trim().toIntOrNull() ?: return null
            // Empty: bought once ("10 trips x 1,340"); kept as 0 so the working does not say "x 1 day".
            val times = l.times.trim().ifBlank { "0" }.toIntOrNull() ?: return null
            val each = Money.parse(l.each) ?: return null
            BudgetLine(l.id, l.name.trim(), l.kind, 0, count, times, each, l.unit.trim(), l.timesUnit.trim())
        } else BudgetLine(l.id, l.name.trim(), l.kind, Money.parse(l.amount.ifBlank { "0" }) ?: return null)
    }
    val made = lines.map { built(it) }
    val amountValue = Money.parse(amount.ifBlank { "0" })
    val allocated = made.sumOf { it?.planned ?: 0 }
    // With lines, the amount passed stays the budget's total (when given); the lines say how it is used.
    val total = if (split && (amountValue ?: 0) <= 0) allocated else amountValue ?: 0
    val overPassed = split && (amountValue ?: 0) > 0 && allocated > (amountValue ?: 0)
    val quarterValues = quarters.map { Money.parse(it.ifBlank { "0" }) }
    // A line left wholly empty is no line (it is not saved), so it never stops the budget from being saved.
    val linesOk = !split || made.zip(lines).all { (m, l) -> m != null || l.isEmpty() }
    val quartersOk = !byQuarter || quarterValues.all { it != null }
    val linesWords = when {
        overPassed -> stringResource(R.string.finance_lines_over_passed, Money.shown(allocated), Money.shown(amountValue ?: 0))
        (amountValue ?: 0) > 0 -> stringResource(R.string.finance_lines_of_passed, Money.shown(allocated), Money.shown((amountValue ?: 0) - allocated))
        else -> stringResource(R.string.finance_total_of_lines, Money.shown(allocated))
    }
    val heading = start?.name ?: stringResource(R.string.finance_budget_add)

    fun save() {
        checked = true
        // Something to put right: its part opens, so the field is found at once.
        when {
            name.isBlank() -> part = PART_ABOUT
            amountValue == null || !quartersOk || overPassed -> part = PART_MONEY
            !linesOk -> part = PART_LINES
            else -> onSave(Budget(start?.id ?: Budget.newId(), name.trim(), kind, from, to, names = names,
                lines = if (split) made.filterNotNull() else emptyList(),
                // Moves belong to lines; a budget planned as one total has none.
                moves = if (split) start?.moves.orEmpty() else emptyList(),
                decision = decision.trim(), note = note.trim(), closed = closed,
                programme = programmes.firstOrNull { it.equals(programme.trim(), ignoreCase = true) } ?: programme.trim(),
                amount = amountValue ?: 0,
                decisionMeeting = decisionMeeting.takeIf { decision.isNotBlank() }.orEmpty(),
                quarters = if (byQuarter) quarterValues.map { it ?: 0L } else emptyList(),
                changes = start?.changes.orEmpty() + listOfNotNull(start?.takeIf { it.total != total }?.let {
                    BudgetChange(Conditions.today(), myName, it.total, total, changeWords.trim(), changeMeeting.takeIf { changeWords.isNotBlank() }.orEmpty())
                })))
        }
    }
    val done = { backFrom = part; part = null }

    when (val open = part) {
        null -> Unit
        PART_LINES -> {
            BackHandler(onBack = done)
            // Each line as one row saying what it plans; it opens on its own page (owner, 2026-11-08).
            val rows = buildList {
                add(ClassicRow.Line("status", linesWords, error = overPassed, live = true))
                lines.forEachIndexed { index, l ->
                    add(ClassicRow.Item(l.id, l.name.ifBlank { stringResource(R.string.finance_line_heading, index + 1) },
                        made[index]?.let { m -> Money.shown(m.planned) + if (m.workedOut) " " + lineWorking(m) else "" }
                            ?: stringResource(R.string.finance_line_incomplete), stringResource(R.string.org_open)) { backFrom = l.id; part = PART_LINE + l.id })
                }
                add(ClassicRow.Action("add-line", stringResource(R.string.finance_budget_line_add), enabled = !busy) {
                    val added = LineInput(BudgetLine.newId(), "", "", "", false, "", "", "", "", "")
                    lines = lines + added
                    part = PART_LINE + added.id
                })
                add(ClassicRow.Action("done", stringResource(R.string.finance_part_done), ClassicRow.FILLED, onClick = done))
            }
            ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_part_lines)) }, rows = rows,
                focusId = backFrom?.takeIf { id -> lines.any { it.id == id } })
            return
        }
        else -> if (open.startsWith(PART_LINE)) {
            val l = lines.firstOrNull { it.id == open.removePrefix(PART_LINE) }
            val index = lines.indexOf(l)
            val backToLines = { backFrom = l?.id; part = PART_LINES }
            BackHandler(onBack = backToLines)
            if (l == null) { LaunchedEffect(Unit) { backToLines() }; return }
            fun changed(n: LineInput) { lines = lines.map { if (it.id == l.id) n else it } }
            Page(top = { FinanceHeading(l.name.ifBlank { stringResource(R.string.finance_line_heading, index + 1) }) }) {
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextInput(l.name, { changed(l.copy(name = it)) }, stringResource(R.string.finance_budget_line_name), enabled = !busy,
                            help = stringResource(R.string.finance_budget_line_name_help),
                            error = if (checked && l.name.isBlank()) stringResource(R.string.finance_error_line_name) else null)
                    }
                    DropDownChoice(stringResource(R.string.finance_kind), listOf("" to stringResource(R.string.finance_no_kind)) +
                        s.offeredSpendingKinds.map { it to kindName(it) }, l.kind, !busy) { changed(l.copy(kind = it)) }
                    Text(stringResource(R.string.finance_line_kind_help), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
                Section {
                    CheckRow(stringResource(R.string.finance_line_worked), stringResource(R.string.finance_line_worked_help), l.workedOut, !busy) {
                        changed(l.copy(workedOut = it, unit = l.unit.ifEmpty { BudgetLine.PEOPLE }, timesUnit = l.timesUnit.ifEmpty { BudgetLine.DAYS }))
                    }
                    if (l.workedOut) {
                        // How many, of what, each, how many times: as the proposal writes it ("15 rooms x 10 days x 500").
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextInput(l.count, { changed(l.copy(count = it)) }, stringResource(R.string.finance_line_count), kind = InputKind.Number, enabled = !busy)
                        }
                        UnitChoice(stringResource(R.string.finance_line_unit), BudgetLine.UNITS, l.unit, !busy) { changed(l.copy(unit = it)) }
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextInput(l.each, { changed(l.copy(each = it)) }, stringResource(R.string.finance_line_each), kind = InputKind.Number, enabled = !busy)
                            TextInput(l.times, { changed(l.copy(times = it)) }, stringResource(R.string.finance_line_times), kind = InputKind.Number, enabled = !busy,
                                help = stringResource(R.string.finance_line_times_help))
                        }
                        // Asked only once there is a number of times: an empty one means bought once.
                        if (l.times.isNotBlank()) UnitChoice(stringResource(R.string.finance_line_times_unit), BudgetLine.TIMES, l.timesUnit, !busy) {
                            changed(l.copy(timesUnit = it))
                        }
                    }
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (l.workedOut) {
                            made[index]?.let { StatusText(stringResource(R.string.finance_line_worked_out, Money.shown(it.planned)) + " " + lineWorking(it), isError = false) }
                        } else {
                            TextInput(l.amount, { changed(l.copy(amount = it)) }, stringResource(R.string.finance_line_amount), kind = InputKind.Number, enabled = !busy)
                        }
                        if (checked && l.name.isNotBlank() && made[index] == null) StatusText(stringResource(R.string.finance_error_amount), isError = true)
                    }
                }
                Button(onClick = backToLines, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_part_done)) }
                if (lines.size > 1 && !busy) {
                    TextButton(onClick = { lines = lines.filter { it.id != l.id }; backFrom = null; part = PART_LINES },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.finance_line_remove_this))
                    }
                }
            }
            return
        } else {
            BackHandler(onBack = done)
            Page(top = { FinanceHeading(stringResource(if (open == PART_ABOUT) R.string.finance_part_about else R.string.finance_part_money)) }) {
                if (open == PART_ABOUT) {
                    Section {
                        Column(Modifier.padding(16.dp)) {
                            TextInput(name, { name = it }, stringResource(R.string.finance_budget_name), kind = InputKind.Words, enabled = !busy,
                                help = stringResource(R.string.finance_budget_name_help),
                                error = if (checked && name.isBlank()) stringResource(R.string.finance_error_budget_name) else null)
                            mv.mns.ngo.ui.OtherNamesInput(names, { names = it }, enabled = !busy)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DropDownChoice(stringResource(R.string.finance_budget_kind), listOf(Budget.EVENT to stringResource(R.string.finance_budget_event),
                            Budget.ANNUAL to stringResource(R.string.finance_budget_annual)), kind, !busy) { kind = it }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DateChoice(stringResource(R.string.finance_budget_from), from, enabled = !busy) { picked -> picked?.let { from = it } }
                        DateChoice(stringResource(R.string.finance_budget_to), to.ifEmpty { null }, enabled = !busy) { picked -> to = picked.orEmpty() }
                    }
                    Section {
                        Column(Modifier.padding(16.dp)) {
                            // What the budget is for, in as many words as needed: its own place, never a line's name.
                            TextInput(note, { note = it }, stringResource(R.string.finance_budget_description), kind = InputKind.Lines, enabled = !busy,
                                help = stringResource(R.string.finance_budget_description_help))
                        }
                    }
                    // The programme it belongs to: one used before, or a new one typed.
                    Section {
                        if (programmes.isNotEmpty()) DropDownChoice(stringResource(R.string.finance_programme_choose),
                            listOf("" to stringResource(R.string.finance_programme_none)) + programmes.map { it to it },
                            programmes.firstOrNull { it.equals(programme.trim(), ignoreCase = true) } ?: "", !busy) { programme = it }
                        Column(Modifier.padding(16.dp)) {
                            TextInput(programme, { programme = it }, stringResource(R.string.finance_programme), kind = InputKind.Words, enabled = !busy,
                                help = stringResource(R.string.finance_programme_help))
                        }
                    }
                    if (start != null) Section {
                        CheckRow(stringResource(R.string.finance_budget_closed_check), stringResource(R.string.finance_budget_closed_help), closed, !busy) { closed = it }
                    }
                } else {
                    Section {
                        DropDownChoice(stringResource(R.string.finance_budget_plan_how), listOf("total" to stringResource(R.string.finance_budget_one_total),
                            "lines" to stringResource(R.string.finance_budget_by_lines)), if (split) "lines" else "total", !busy) { split = it == "lines" }
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // One total: the amount set aside. With lines: the amount passed, kept apart from the lines.
                            TextInput(amount, { amount = it }, stringResource(if (split) R.string.finance_budget_passed else R.string.finance_budget_amount),
                                kind = InputKind.Number, enabled = !busy,
                                help = stringResource(if (split) R.string.finance_budget_passed_help else R.string.finance_budget_amount_help),
                                error = if (checked && amountValue == null) stringResource(R.string.finance_error_amount) else null)
                            if (split) StatusText(linesWords, isError = overPassed)
                        }
                    }
                    if (extra > 0) StatusText(stringResource(R.string.finance_budget_needed, Money.shown(extra)), isError = true, Modifier.padding(horizontal = 4.dp))
                    Section {
                        ChoiceButton(stringResource(R.string.finance_budget_meeting),
                            if (decisionMeeting.isNotEmpty()) decision else stringResource(R.string.field_not_chosen), !busy, error = null) { pickingFor = "approval"; picking = true }
                        Column(Modifier.padding(16.dp)) {
                            TextInput(decision, { decision = it }, stringResource(R.string.finance_budget_decision), enabled = !busy,
                                help = stringResource(R.string.finance_budget_decision_help))
                        }
                    }
                    // A change to the whole plan of an approved budget keeps the decision that allowed it, so the budget's history reads in order.
                    if (start != null && total != start.total) {
                        Section {
                            ChoiceButton(stringResource(R.string.finance_change_meeting),
                                if (changeMeeting.isNotEmpty()) changeWords else stringResource(R.string.field_not_chosen), !busy, error = null) {
                                pickingFor = "change"; picking = true
                            }
                            Column(Modifier.padding(16.dp)) {
                                TextInput(changeWords, { changeWords = it }, stringResource(R.string.finance_change_reason), enabled = !busy,
                                    help = stringResource(R.string.finance_change_reason_help))
                            }
                        }
                    }
                    Section {
                        CheckRow(stringResource(R.string.finance_budget_quarters_check), stringResource(R.string.finance_budget_quarters_help), byQuarter, !busy) { byQuarter = it }
                        if (byQuarter) {
                            val names = quarterNames()
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                quarters.forEachIndexed { q, typed ->
                                    TextInput(typed, { v -> quarters = quarters.mapIndexed { i, old -> if (i == q) v else old } }, names[q],
                                        kind = InputKind.Number, enabled = !busy,
                                        error = if (checked && quarterValues[q] == null) stringResource(R.string.finance_error_amount) else null)
                                }
                                val sum = quarterValues.sumOf { it ?: 0L }
                                // A reminder, never a block: plans can change during the year.
                                StatusText(if (sum == total) stringResource(R.string.finance_quarters_match)
                                    else stringResource(R.string.finance_quarters_sum, Money.shown(sum), Money.shown(total)), isError = false)
                            }
                        }
                    }
                }
                Button(onClick = done, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_part_done)) }
            }
            return
        }
    }

    // The budget as a short page of its parts, each saying what it holds, then Save (as Set up a group does).
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Item(PART_ABOUT, stringResource(R.string.finance_part_about), listOfNotNull(
            name.ifBlank { null },
            stringResource(if (kind == Budget.ANNUAL) R.string.finance_budget_annual else R.string.finance_budget_event),
            if (from.isNotEmpty() || to.isNotEmpty()) stringResource(R.string.finance_budget_dates, Dates.shown(from), Dates.shown(to)) else null,
            programme.trim().ifBlank { null },
            if (closed) stringResource(R.string.finance_budget_closed) else null
        ).joinToString(". "), openLabel) { part = PART_ABOUT })
        add(ClassicRow.Item(PART_MONEY, stringResource(R.string.finance_part_money), listOfNotNull(
            stringResource(if (split) R.string.finance_budget_by_lines else R.string.finance_budget_one_total),
            (amountValue ?: 0).takeIf { it > 0 }?.let { stringResource(if (split) R.string.finance_part_passed_is else R.string.finance_part_amount_is, Money.shown(it)) },
            decision.trim().ifBlank { null }?.let { stringResource(R.string.finance_budget_decision_is, it) }
        ).joinToString(". "), openLabel) { part = PART_MONEY })
        if (split) add(ClassicRow.Item(PART_LINES, stringResource(R.string.finance_part_lines),
            pluralStringResource(R.plurals.finance_budget_lines, lines.size, lines.size) + ". " + linesWords, openLabel) { part = PART_LINES })
        if (extra > 0) add(ClassicRow.Line("extra", stringResource(R.string.finance_budget_needed, Money.shown(extra)), error = true))
        add(ClassicRow.Action("save", stringResource(R.string.finance_save), ClassicRow.FILLED, enabled = !busy) { save() })
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), enabled = !busy, onClick = onCancel))
    }
    ClassicPage(top = { FinanceHeading(heading) }, rows = rows, focusId = backFrom)
}

private const val PART_ABOUT = "about"
private const val PART_MONEY = "money"
private const val PART_LINES = "lines"
/** A line's own page: PART_LINE + the line's id. */
private const val PART_LINE = "line:"

/**
 * Choosing the meeting decision that approved a budget: each decision of the approved meetings
 * shared with everyone, newest first, said with its group, number and date. A meeting kept within
 * its group is not here; its decision is typed instead.
 */
@Composable
internal fun DecisionPickPage(meetings: List<SharedMeeting>?, selectedMeeting: String, onPick: (SharedMeeting, String) -> Unit,
                              onNone: () -> Unit, onCancel: () -> Unit, title: String = stringResource(R.string.finance_budget_meeting)) {
    val rows = buildList {
        add(ClassicRow.Line("help", stringResource(R.string.finance_decision_pick_help)))
        add(ClassicRow.Action("none", stringResource(R.string.finance_decision_none), if (selectedMeeting.isEmpty()) ClassicRow.FILLED else ClassicRow.OUTLINED,
            onClick = onNone))
        when {
            meetings == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            else -> {
                val approved = meetings.filter { it.approved && it.decisions.isNotEmpty() }
                if (approved.isEmpty()) add(ClassicRow.Line("empty", stringResource(R.string.finance_decision_none_found), tone = ClassicRow.EMPTY))
                approved.forEach { m ->
                    add(ClassicRow.Heading("h-${m.id}", listOf(m.groupName, m.number, Dates.shown(m.date)).filter { it.isNotBlank() }.joinToString(", ")))
                    m.decisions.forEachIndexed { i, words ->
                        add(ClassicRow.Action("${m.id}-$i", stringResource(R.string.meeting_decision_numbered, i + 1, words)) { onPick(m, words) })
                    }
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.cancel), onClick = onCancel))
    }
    ClassicPage(top = { FinanceHeading(title) }, rows = rows)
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
        r.raisedBy.forEach { (who, v) -> add("- ${giverName(who)}: ${money(v)}") }
        add("")
        add(stringResource(R.string.finance_report_spent, money(r.spent)))
        r.spentOn.forEach { (kind, v) -> add("- ${kindName(kind)}: ${money(v)}${share(v, r.spent)}") }
        add("")
        add(stringResource(if (r.surplus >= 0) R.string.finance_report_surplus else R.string.finance_report_shortfall, money(kotlin.math.abs(r.surplus))))
        if (budget != null) {
            // The amount passed, and what is left of it (or how far over).
            add("")
            add(stringResource(R.string.finance_report_passed, planWords(budget.total, FinanceMath.spent(budget, all))))
        }
        if (budget != null && budget.lines.isNotEmpty()) {
            add("")
            add(stringResource(R.string.finance_report_budget))
            budget.lines.forEach { l -> add("- ${l.name}: " + planWords(budget.planned(l.id), FinanceMath.spent(budget, l.id, all))) }
            // Paid from the budget without a line: said with its total, so the lines and this add up to what was spent.
            val notOnALine = FinanceMath.spent(budget, "", all)
            if (notOnALine != 0L) add("- " + stringResource(R.string.finance_report_not_on_line, money(notOnALine)))
        }
        if (budget != null) {
            // For checking: each payment under each line, and under "Not on a line".
            val parts = budget.lines.map { it.name to FinanceMath.paymentsOn(budget, it.id, all) } +
                listOf(stringResource(R.string.finance_report_not_on_line_name) to FinanceMath.paymentsOn(budget, "", all))
            if (parts.any { it.second.isNotEmpty() }) {
                add("")
                add(stringResource(R.string.finance_report_payments))
                parts.filter { it.second.isNotEmpty() }.forEach { (name, payments) ->
                    add("$name:")
                    payments.forEach { (e, v) ->
                        add("- " + listOfNotNull(Dates.shown(e.date), giverName(e.contactName).ifBlank { null }, money(v),
                            e.note.trim().ifEmpty { null }).joinToString(", "))
                    }
                }
            }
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
                r.incomeBy.take(15).forEach { (who, v) -> add("- ${giverName(who)}: ${money(v)}") }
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

/**
 * Linking the payments a filter shows to a budget at once (owner, 2026-11-01: budgets entered
 * afterwards, entries brought in from old cash books): which budget, and its line or the line of
 * each payment's kind. Said before saving how many will be linked; amounts and approvals stay.
 */
@Composable
internal fun LinkEntriesPage(entries: List<FinanceEntry>, budgets: List<Budget>, busy: Boolean, notice: Notice?,
                             onLink: (Budget, List<FinanceEntry>) -> Unit, onCancel: () -> Unit) {
    var budgetId by rememberSaveable { mutableStateOf(budgets.firstOrNull()?.id.orEmpty()) }
    var lineId by rememberSaveable { mutableStateOf(BY_KIND) }
    // A payment already linked to another budget moves only when asked (owner, 2026-11-12), never by the way.
    var moveOthers by rememberSaveable { mutableStateOf(false) }
    val b = budgets.firstOrNull { it.id == budgetId }
    val elsewhere = entries.filter { e -> (e.type == FinanceEntry.OUT || e.type == FinanceEntry.REFUND) && e.lines.any { it.budget.isNotEmpty() && it.budget != budgetId } }
    val linked = b?.let { budget -> entries.filter { moveOthers || it !in elsewhere }
        .mapNotNull { FinanceMath.linked(it, budget, lineId.takeIf { id -> id != BY_KIND }) } }.orEmpty()
    val tooBig = entries.count { (it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND) && it.lines.size > FinanceMath.MOST_LINES_TO_LINK }
    Page(top = { FinanceHeading(stringResource(R.string.finance_link_entries)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Text(stringResource(R.string.finance_link_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            DropDownChoice(stringResource(R.string.finance_link_budget), budgets.map { it.id to it.name }, budgetId, !busy) { budgetId = it; lineId = BY_KIND }
            if (b != null && b.lines.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.finance_link_line), listOf(BY_KIND to stringResource(R.string.finance_link_by_kind)) +
                    b.lines.map { it.id to it.name }, lineId, !busy) { lineId = it }
            }
        }
        if (elsewhere.isNotEmpty()) Section {
            CheckRow(pluralStringResource(R.plurals.finance_link_move_others, elsewhere.size, elsewhere.size),
                stringResource(R.string.finance_link_move_others_help), moveOthers, !busy) { moveOthers = it }
        }
        if (tooBig > 0) StatusText(stringResource(R.string.finance_link_too_many_lines, tooBig), isError = true, Modifier.padding(horizontal = 4.dp))
        Button(onClick = { if (b != null && linked.isNotEmpty()) onLink(b, linked) }, enabled = !busy && b != null && linked.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(R.plurals.finance_link_go, linked.size, linked.size))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** On the linking page: each payment goes to the budget's line of its own kind. */
private const val BY_KIND = "@kind"

/**
 * A programme's report: its budgets together (planned, spent, left, raised), and the money spent
 * across all of them by kind, with shares ("Awareness: 3 camps; accommodation 25,000 of 120,000").
 */
internal fun programmeLines(context: android.content.Context, programme: String, budgets: List<Budget>, all: List<FinanceEntry>, currency: String,
                            kindName: (String) -> String): List<String> {
    fun money(v: Long) = "${Money.shown(v)} $currency".trim()
    val reports = budgets.map { it to FinanceMath.eventReport(all, it, "") }
    val planned = budgets.sumOf { it.total }
    val spent = budgets.sumOf { FinanceMath.spent(it, all) }
    val raised = reports.sumOf { it.second.raised }
    val byKind = reports.flatMap { it.second.spentOn }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        .toList().filter { it.second != 0L }.sortedByDescending { it.second }
    return buildList {
        add(programme)
        add(context.getString(R.string.finance_programme_totals, budgets.size, money(planned), money(spent), money(planned - spent), money(raised)))
        add(context.getString(R.string.finance_programme_budgets_heading))
        budgets.sortedBy { it.from }.forEach { b ->
            val r = reports.first { it.first == b }.second
            add(context.getString(R.string.finance_programme_budget_line, b.name, money(b.total), money(FinanceMath.spent(b, all)), money(r.raised)))
        }
        if (byKind.isNotEmpty()) {
            add(context.getString(R.string.finance_programme_kinds_heading))
            byKind.forEach { (kind, v) ->
                add(context.getString(R.string.finance_programme_kind_line, kindName(kind), money(v),
                    if (spent > 0) "%.1f".format(java.util.Locale.US, v * 100.0 / spent) else "0"))
            }
        }
    }
}

/** A giver as reports say them: a well-wisher's name never shown; nobody named said as such. */
@Composable
internal fun giverName(who: String): String = when {
    who == FinanceMath.WELL_WISHER -> stringResource(R.string.finance_well_wisher)
    who.isBlank() -> stringResource(R.string.finance_contact_none)
    else -> who
}

/** "(15 rooms x 10 days x 500.00)": how a worked-out line came to its amount. */
@Composable
internal fun lineWorking(l: BudgetLine): String =
    "(" + listOfNotNull("${l.count} ${unitName(l.unit, l.count)}", if (l.times > 0) "${l.times} ${unitName(l.timesUnit, l.times)}" else null,
        Money.shown(l.each)).joinToString(" × ") + ")"

/** A ready-made unit in the person's language (plural as needed); the organisation's own word as typed. */
@Composable
private fun unitName(unit: String, n: Int): String = when (unit) {
    BudgetLine.PEOPLE -> pluralStringResource(R.plurals.finance_unit_people, n)
    BudgetLine.ROOMS -> pluralStringResource(R.plurals.finance_unit_rooms, n)
    BudgetLine.TRIPS -> pluralStringResource(R.plurals.finance_unit_trips, n)
    BudgetLine.DAYS -> pluralStringResource(R.plurals.finance_unit_days, n)
    BudgetLine.NIGHTS -> pluralStringResource(R.plurals.finance_unit_nights, n)
    else -> unit
}

/** What is counted: a ready-made word from [units], or the organisation's own typed under "Something else". */
@Composable
private fun UnitChoice(label: String, units: List<String>, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val other = "+"
    val own = value.isNotEmpty() && value !in units
    var typing by rememberSaveable { mutableStateOf(own) }
    DropDownChoice(label, units.map { it to unitName(it, 2) } + (other to stringResource(R.string.finance_unit_other)),
        if (typing || own) other else value, enabled) { if (it == other) { typing = true; onChange("") } else { typing = false; onChange(it) } }
    if (typing || own) Column(Modifier.padding(16.dp)) {
        TextInput(if (own) value else "", onChange, stringResource(R.string.finance_unit_own, label), enabled = enabled)
    }
}

/**
 * Choosing an event name already in the books to make a budget of (owner, 2026-11-08): the budget form opens with the
 * name and the dates of its payments, and once saved its past payments are linked to it.
 */
@Composable
internal fun EventNamePickPage(names: List<Pair<String, Int>>, onPick: (String) -> Unit, onCancel: () -> Unit) {
    val rows = buildList {
        add(ClassicRow.Line("help", stringResource(R.string.finance_make_budget_pick_help)))
        names.forEach { (name, count) ->
            add(ClassicRow.Item("n-$name", name, pluralStringResource(R.plurals.finance_payments_count, count, count),
                stringResource(R.string.finance_make_budget_choose)) { onPick(name) })
        }
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), onClick = onCancel))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_make_budget_from_name)) }, rows = rows)
}
