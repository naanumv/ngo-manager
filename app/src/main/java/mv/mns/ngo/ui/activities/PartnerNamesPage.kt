package mv.mns.ngo.ui.activities

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken

/**
 * Partner names written differently for one partner (owner, 2026-11-16: "any name can be wrongly merged", so the
 * person chooses): each group shows its spellings with how many activities use each; one is chosen for all of them,
 * or the group is kept apart and not offered again.
 */
@Composable
internal fun PartnerNamesPage(groups: List<List<Pair<String, Int>>>, busy: Boolean, notice: Notice?,
                              onUse: (from: List<String>, to: String) -> Unit, onApart: (List<String>) -> Unit, onBack: () -> Unit) {
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.partner_names_intro)))
        if (groups.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.partner_names_none), live = true, tone = ClassicRow.EMPTY))
        groups.forEachIndexed { i, group ->
            val names = group.map { it.first }
            val total = group.sumOf { it.second }
            add(ClassicRow.Heading("g-$i", stringResource(R.string.partner_names_group, i + 1, groups.size)))
            add(ClassicRow.Line("l-$i", group.map { (name, n) ->
                stringResource(R.string.partner_names_spelling, name, pluralStringResource(R.plurals.activity_export_count, n, n))
            }.joinToString("; ")))
            group.forEachIndexed { j, (name, _) ->
                add(ClassicRow.Action("u-$i-$j", pluralStringResource(R.plurals.partner_names_use, total, name, total), enabled = !busy) {
                    onUse(names.filter { it != name }, name)
                })
            }
            add(ClassicRow.Action("a-$i", stringResource(R.string.partner_names_apart), enabled = !busy) { onApart(names) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_activities), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.partner_names_heading)) }, rows = rows)
}
