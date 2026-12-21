package mv.mns.ngo.ui.finance

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.FinanceSummary
import mv.mns.ngo.data.Money
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken

/**
 * A published summary in the reader's own language (owner, 2026-12-18, money levels): a year's balances, money in and out
 * by kind and each event's totals, or an event's totals and what its budget passed. Totals only: nothing else is kept.
 */
@Composable
internal fun summaryLines(s: FinanceSummary): List<String> = buildList {
    val year = s.kind == FinanceSummary.YEAR
    add(stringResource(if (year) R.string.finance_summary_year_title else R.string.finance_summary_event_title, s.title))
    if (s.from.isNotEmpty() && s.to.isNotEmpty()) add(stringResource(R.string.finance_report_dates, Dates.shown(s.from), Dates.shown(s.to)))
    s.parts.forEach { p ->
        fun money(v: Long) = "${Money.shown(v)} ${p.currency}".trim()
        fun share(v: Long, of: Long) = if (of > 0) " (${"%.1f".format(java.util.Locale.US, v * 100.0 / of)}%)" else ""
        add("")
        if (s.parts.size > 1 || year) add(stringResource(R.string.finance_year_summary, p.currency))
        p.opening?.let { add(stringResource(R.string.finance_year_opening, money(it))) }
        add(stringResource(R.string.finance_report_raised, money(p.raised)))
        add(stringResource(R.string.finance_report_spent, money(p.spent)))
        add(stringResource(if (p.surplus >= 0) R.string.finance_report_surplus else R.string.finance_report_shortfall, money(kotlin.math.abs(p.surplus))))
        p.closing?.let { add(stringResource(R.string.finance_year_closing, money(it))) }
        p.passed?.let { add(stringResource(R.string.finance_report_passed, planWords(it, p.spent))) }
        if (p.raisedByKind.isNotEmpty()) {
            add("")
            add(stringResource(R.string.finance_year_income_kinds))
            p.raisedByKind.forEach { (kind, v) -> add("- ${kindName(kind)}: ${money(v)}${share(v, p.raised)}") }
        }
        if (p.spentByKind.isNotEmpty()) {
            add("")
            add(stringResource(R.string.finance_year_spending_kinds))
            p.spentByKind.forEach { (kind, v) -> add("- ${kindName(kind)}: ${money(v)}${share(v, p.spent)}") }
        }
        if (p.events.isNotEmpty()) {
            add("")
            add(stringResource(R.string.finance_year_events))
            p.events.forEach { e ->
                val left = e.raised - e.spent
                add("- ${e.name}: " + stringResource(R.string.finance_year_event_words, money(e.raised), money(e.spent),
                    stringResource(if (left >= 0) R.string.finance_report_surplus else R.string.finance_report_shortfall, money(kotlin.math.abs(left)))))
            }
        }
    }
    add("")
    add(s.at?.let { stringResource(R.string.finance_summary_published_by_on, s.publishedBy, Dates.shown(day(it))) }
        ?: stringResource(R.string.finance_summary_published_by, s.publishedBy))
}

/**
 * The published summaries: years first, then events. Those who may only see summaries come here straight from Home;
 * [onRequests] is their own requests for money, when they may ask.
 */
@Composable
internal fun SummariesPage(list: List<FinanceSummary>?, returnTo: String?, onOpen: (String) -> Unit, onBack: () -> Unit, backLabel: Int,
                           onRequests: (() -> Unit)? = null) {
    val open = stringResource(R.string.org_open)
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_summaries_heading)) }, rows = buildList {
        add(ClassicRow.Line("about", stringResource(R.string.finance_summaries_about)))
        when {
            list == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            list.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.finance_summaries_none), tone = ClassicRow.EMPTY))
            else -> list.forEach { s ->
                add(ClassicRow.Item(s.id, stringResource(if (s.kind == FinanceSummary.YEAR) R.string.finance_summary_year_title
                    else R.string.finance_summary_event_title, s.title),
                    s.at?.let { stringResource(R.string.finance_summary_published_on, Dates.shown(day(it))) }, open) { onOpen(s.id) })
            }
        }
        onRequests?.let { add(ClassicRow.Action("requests", stringResource(R.string.finance_requests), onClick = it)) }
        add(ClassicRow.Action("back", stringResource(backLabel), onClick = onBack))
    }, focusId = returnTo)
}

/** The rows a report offers those who publish: publishing its totals (again), with when they were last published. */
@Composable
internal fun publishRows(published: FinanceSummary?, busy: Boolean, notice: Notice?, onPublish: () -> Unit): List<ClassicRow> = buildList {
    when {
        busy -> add(ClassicRow.Line("publish-busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        notice != null -> add(ClassicRow.Line("publish-notice", notice.spoken(), notice.isError, live = true))
    }
    published?.at?.let { add(ClassicRow.Line("published", stringResource(R.string.finance_summary_published_on, Dates.shown(day(it))))) }
    add(ClassicRow.Action("publish", stringResource(if (published == null) R.string.finance_summary_publish else R.string.finance_summary_publish_again),
        enabled = !busy, onClick = onPublish))
}

/** A day as Dates.shown reads it. */
private fun day(at: java.util.Date): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(at)
