package mv.mns.ngo.ui.activities

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityFilter
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Choosing which activities the list shows, as the members and entries filters do (owner, 2026-11-16): each condition
 * is one choice, the number found is said as it changes, and "Show N activities" goes back to the list.
 */
@Composable
internal fun ActivityFilterPage(all: List<Activity>, settings: ActivitySettings, filter: ActivityFilter,
                                onFilter: (ActivityFilter) -> Unit, onDone: () -> Unit) {
    val any = stringResource(R.string.activity_export_any)
    val found = filter.apply(all).size
    // Kinds offered, and any others already used, so old activities can still be found.
    val kinds = (settings.allKinds + all.map { it.kind }).filter { it.isNotEmpty() }.distinct()
    val years = all.map { it.date.take(4) }.distinct().sortedDescending()
    val partners = ActivityFilter.partnersIn(all)
    val series = ActivityFilter.seriesIn(all)
    val rows = buildList {
        add(ClassicRow.Line("found", pluralStringResource(R.plurals.activities_showing, all.size, found, all.size), live = true))
        add(ClassicRow.Heading("h-conditions", stringResource(R.string.finance_filter_conditions)))
        add(ClassicRow.Choice("f-year", stringResource(R.string.activities_year), listOf("" to stringResource(R.string.activities_all_years)) +
            years.map { it to it }, filter.year) { onFilter(filter.copy(year = it)) })
        add(ClassicRow.Choice("f-month", stringResource(R.string.activities_filter_month), listOf("" to stringResource(R.string.activities_filter_any_month)) +
            (1..12).map { "%02d".format(it) }.map { it to monthOnly(it) }, filter.month) { onFilter(filter.copy(month = it)) })
        add(ClassicRow.Choice("f-kind", stringResource(R.string.activity_kind), listOf("" to any) + kinds.map { it to kindName(it) },
            filter.kind) { onFilter(filter.copy(kind = it)) })
        add(ClassicRow.Choice("f-involvement", stringResource(R.string.activity_involvement), listOf("" to any) +
            Activity.INVOLVEMENTS.map { it to didWord(it) }, filter.involvement) { onFilter(filter.copy(involvement = it)) })
        if (partners.isNotEmpty()) add(ClassicRow.Choice("f-partner", stringResource(R.string.activities_filter_partner),
            listOf("" to any) + partners.map { it to it }, filter.partner) { onFilter(filter.copy(partner = it)) })
        if (series.isNotEmpty()) add(ClassicRow.Choice("f-series", stringResource(R.string.activity_series),
            listOf("" to any) + series.map { it to it }, filter.series) { onFilter(filter.copy(series = it)) })
        if (!filter.isEmpty) add(ClassicRow.Action("clear", stringResource(R.string.finance_filter_clear)) { onFilter(ActivityFilter()) })
        add(ClassicRow.Action("done", pluralStringResource(R.plurals.activities_filter_show, found, found), ClassicRow.FILLED, onClick = onDone))
    }
    ClassicPage(top = { Heading(stringResource(R.string.activities_filter_heading)) }, rows = rows)
}

/** The filter in words, for the button that opens it: "2026, March, Workshop", or "All activities". */
@Composable
internal fun filterWords(filter: ActivityFilter): String {
    if (filter.isEmpty) return stringResource(R.string.activities_filter_all)
    val parts = buildList {
        if (filter.year.isNotEmpty()) add(filter.year)
        if (filter.month.isNotEmpty()) add(monthOnly(filter.month))
        if (filter.kind.isNotEmpty()) add(kindName(filter.kind))
        if (filter.involvement.isNotEmpty()) add(didWord(filter.involvement))
        if (filter.partner.isNotEmpty()) add(filter.partner)
        if (filter.series.isNotEmpty()) add(filter.series)
    }
    return parts.joinToString(", ")
}

/** "03" -> "March" in the phone's language. */
private fun monthOnly(month: String): String = runCatching {
    SimpleDateFormat("LLLL", Locale.getDefault()).format(SimpleDateFormat("MM", Locale.ROOT).parse(month)!!)
}.getOrDefault(month)
