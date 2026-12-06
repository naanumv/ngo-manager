package mv.mns.ngo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.ui.home.PageHeading

/**
 * How to write it, with examples anyone can follow (owner, 2026-12-06: "it should be clearly explained, which anyone
 * can understand, maybe with some few examples, in the help button"). [forPolicy]: how a policy's lines become its
 * chapters, points and sub points; otherwise how notices and notes are read, and their numbers, emails and links.
 */
@Composable
fun WritingHelpPage(forPolicy: Boolean, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val lines = if (forPolicy) listOf(
        R.string.writing_help_policy_1, R.string.writing_help_policy_2, R.string.writing_help_policy_3, R.string.writing_help_policy_4,
        R.string.writing_help_policy_5, R.string.writing_help_policy_6
    ) else listOf(R.string.writing_help_notes_1, R.string.writing_help_notes_2, R.string.writing_help_notes_3)
    val example = if (forPolicy) listOf(R.string.writing_help_example_1, R.string.writing_help_example_2, R.string.writing_help_example_3,
        R.string.writing_help_example_4, R.string.writing_help_example_5) else emptyList()
    val rows = buildList {
        lines.forEachIndexed { i, id -> add(ClassicRow.Line("l-$i", stringResource(id))) }
        if (example.isNotEmpty()) {
            add(ClassicRow.Heading("h-example", stringResource(R.string.writing_help_example)))
            example.forEachIndexed { i, id -> add(ClassicRow.Line("e-$i", stringResource(id))) }
            add(ClassicRow.Line("e-said", stringResource(R.string.writing_help_example_said)))
        }
        add(ClassicRow.Action("back", stringResource(R.string.writing_help_back), onClick = onBack))
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.writing_help_heading)) }, rows = rows)
}
