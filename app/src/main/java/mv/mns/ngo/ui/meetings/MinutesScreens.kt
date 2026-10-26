package mv.mns.ngo.ui.meetings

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.MinutesTemplate
import mv.mns.ngo.data.TemplatePart
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.TextInput

/** The minutes template every group starts with, in the app's language; each group may change it. */
@Composable
fun defaultMinutesTemplate(): MinutesTemplate = MinutesTemplate(
    parts = MinutesTemplate.PARTS.map { part ->
        // Absent people and the group's own notes are left out until a group turns them on.
        TemplatePart(part, on = part != MinutesTemplate.ABSENT && part != MinutesTemplate.NOTES, heading = defaultHeading(part))
    },
    title = stringResource(R.string.minutes_default_title),
    byVote = stringResource(R.string.minutes_default_by_vote),
    byAll = stringResource(R.string.minutes_default_by_all),
    byMost = stringResource(R.string.minutes_default_by_most),
    passed = stringResource(R.string.minutes_default_passed),
    notPassed = stringResource(R.string.minutes_default_not_passed),
    kept = stringResource(R.string.minutes_default_kept)
)

/** A group's own template, made complete, or the default. */
@Composable
fun minutesTemplateOf(own: MinutesTemplate?): MinutesTemplate {
    val default = defaultMinutesTemplate()
    return own?.withAllParts(default.parts) ?: default
}

@Composable
private fun defaultHeading(part: String): String = when (part) {
    MinutesTemplate.DATE -> stringResource(R.string.minutes_heading_date)
    MinutesTemplate.BEGAN -> stringResource(R.string.minutes_heading_began)
    MinutesTemplate.ENDED -> stringResource(R.string.minutes_heading_ended)
    MinutesTemplate.PLACE -> stringResource(R.string.minutes_heading_place)
    MinutesTemplate.PRESENT -> stringResource(R.string.minutes_heading_present)
    MinutesTemplate.LATE -> stringResource(R.string.minutes_heading_late)
    MinutesTemplate.APOLOGIES -> stringResource(R.string.minutes_heading_apologies)
    MinutesTemplate.ABSENT -> stringResource(R.string.minutes_heading_absent)
    MinutesTemplate.GUESTS -> stringResource(R.string.minutes_heading_guests)
    MinutesTemplate.AGENDA -> stringResource(R.string.minutes_heading_agenda)
    MinutesTemplate.DECISIONS -> stringResource(R.string.minutes_heading_decisions)
    MinutesTemplate.FOLLOW_UPS -> stringResource(R.string.minutes_heading_follow_ups)
    MinutesTemplate.NOTES -> stringResource(R.string.minutes_heading_notes)
    MinutesTemplate.CHAIR -> stringResource(R.string.minutes_heading_chair)
    else -> ""
}

/** What a part is, for the person setting the template up ("Who came late"). */
@Composable
private fun partName(part: String): String = stringResource(when (part) {
    MinutesTemplate.TITLE -> R.string.minutes_part_title
    MinutesTemplate.DATE -> R.string.minutes_part_date
    MinutesTemplate.BEGAN -> R.string.minutes_part_began
    MinutesTemplate.ENDED -> R.string.minutes_part_ended
    MinutesTemplate.PLACE -> R.string.minutes_part_place
    MinutesTemplate.PRESENT -> R.string.minutes_part_present
    MinutesTemplate.LATE -> R.string.minutes_part_late
    MinutesTemplate.APOLOGIES -> R.string.minutes_part_apologies
    MinutesTemplate.ABSENT -> R.string.minutes_part_absent
    MinutesTemplate.GUESTS -> R.string.minutes_part_guests
    MinutesTemplate.AGENDA -> R.string.minutes_part_agenda
    MinutesTemplate.DECISIONS -> R.string.minutes_part_decisions
    MinutesTemplate.FOLLOW_UPS -> R.string.minutes_part_follow_ups
    MinutesTemplate.NOTES -> R.string.minutes_part_notes
    MinutesTemplate.CHAIR -> R.string.minutes_part_chair
    else -> R.string.minutes_part_closing
})

/**
 * Setting up how a group's minutes are written: each part turned on or off, given its heading and
 * moved up or down; the title and how decisions are said; and a preview, written for a sample
 * meeting of the group's own people, under it as it changes.
 */
@Composable
fun MinutesTemplatePage(
    start: MinutesTemplate,
    groupName: String,
    /** A few of the group's people, for the preview. */
    sampleNames: List<String>,
    onDone: (MinutesTemplate) -> Unit,
    onDefault: () -> Unit,
    onCancel: () -> Unit
) {
    var t by remember { mutableStateOf(start) }
    fun move(index: Int, by: Int) {
        val to = index + by
        if (to !in t.parts.indices) return
        t = t.copy(parts = t.parts.toMutableList().apply { add(to, removeAt(index)) })
    }
    val sample = sampleMeeting(sampleNames)
    Page(top = { Heading(stringResource(R.string.minutes_template_heading, groupName)) }) {
        Text(stringResource(R.string.minutes_template_intro), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        SectionTitle(stringResource(R.string.minutes_template_parts))
        Section {
            t.parts.forEachIndexed { index, part -> key(part.part) {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val name = partName(part.part)
                CheckRow(name, null, part.on) { on -> t = t.copy(parts = t.parts.map { if (it.part == part.part) it.copy(on = on) else it }) }
                if (part.on && part.part != MinutesTemplate.TITLE) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        TextInput(part.heading, { h -> t = t.copy(parts = t.parts.map { if (it.part == part.part) it.copy(heading = h) else it }) },
                            stringResource(R.string.minutes_template_heading_for, name), kind = InputKind.Words)
                    }
                }
                val up = stringResource(R.string.minutes_template_up, name)
                val down = stringResource(R.string.minutes_template_down, name)
                Column(Modifier.padding(horizontal = 8.dp)) {
                    if (index > 0) TextButton(onClick = { move(index, -1) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = up }) {
                        Text(stringResource(R.string.minutes_template_up_short))
                    }
                    if (index < t.parts.size - 1) TextButton(onClick = { move(index, 1) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = down }) {
                        Text(stringResource(R.string.minutes_template_down_short))
                    }
                }
            } }
        }
        SectionTitle(stringResource(R.string.minutes_template_sentences))
        Text(stringResource(R.string.minutes_template_words, MinutesTemplate.WORDS.joinToString(", ")), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(t.title, { t = t.copy(title = it) }, stringResource(R.string.minutes_template_title))
                TextInput(t.byVote, { t = t.copy(byVote = it) }, stringResource(R.string.minutes_template_by_vote), kind = InputKind.Lines)
                TextInput(t.passed, { t = t.copy(passed = it) }, stringResource(R.string.minutes_template_passed))
                TextInput(t.notPassed, { t = t.copy(notPassed = it) }, stringResource(R.string.minutes_template_not_passed))
                TextInput(t.byAll, { t = t.copy(byAll = it) }, stringResource(R.string.minutes_template_by_all))
                TextInput(t.byMost, { t = t.copy(byMost = it) }, stringResource(R.string.minutes_template_by_most))
                TextInput(t.kept, { t = t.copy(kept = it) }, stringResource(R.string.minutes_template_kept))
            }
        }
        // What the minutes will look like, written for a sample meeting as the template changes.
        SectionTitle(stringResource(R.string.minutes_template_preview))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Minutes.write(t, sample, groupName, sample.present.associateWith { it } + sample.apologies.associateWith { it },
                    Dates::full, outside = false).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        }
        Button(onClick = { onDone(t) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.minutes_template_done))
        }
        OutlinedButton(onClick = onDefault, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.minutes_template_default))
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/** A sample meeting for the preview, with the group's own people where it has them. */
@Composable
private fun sampleMeeting(names: List<String>): Meeting {
    val people = names.take(5).ifEmpty { listOf(stringResource(R.string.minutes_sample_person, 1), stringResource(R.string.minutes_sample_person, 2),
        stringResource(R.string.minutes_sample_person, 3)) }
    val agenda = listOf(stringResource(R.string.minutes_sample_agenda_1), stringResource(R.string.minutes_sample_agenda_2))
    return Meeting(
        id = "sample", date = Conditions.today(), time = "09:30", endTime = "10:30", number = Conditions.today().take(4) + "/01",
        place = stringResource(R.string.minutes_sample_place), agenda = agenda,
        present = people.dropLast(1), late = people.drop(1).take(1), apologies = people.takeLast(1),
        chair = people.first(), closingNote = stringResource(R.string.minutes_sample_closing),
        decisions = listOf(
            Decision("s1", agenda[0], agendaItem = 0, how = Decision.BY_VOTE, proposedBy = people.first(),
                secondedBy = people.getOrElse(1) { people.first() }, inFavour = (people.size - 1).coerceAtLeast(1)),
            Decision("s2", agenda[1], agendaItem = 1, how = Decision.BY_ALL, shared = false)
        )
    )
}

/**
 * A meeting's minutes as written by the template, read in the app, copied, or handed to another
 * app (WhatsApp, Telegram, email) through Android's share sheet.
 */
@Composable
fun MinutesPage(title: String, lines: List<String>, note: String?, onBack: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    val text = lines.joinToString("\n")
    val rows = buildList {
        note?.let { add(ClassicRow.Line("note", it)) }
        if (copied) add(ClassicRow.Line("copied", stringResource(R.string.minutes_copied), live = true))
        lines.forEachIndexed { index, line -> add(ClassicRow.Line("l$index", line)) }
        add(ClassicRow.Action("copy", stringResource(R.string.minutes_copy)) { clipboard.setText(AnnotatedString(text)); copied = true })
        add(ClassicRow.Action("share", stringResource(R.string.minutes_share)) {
            runCatching {
                context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
            }
        })
        add(ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(title) }, rows = rows)
}

/** "Waiting for approval: 3 of 5 approved." and the like, for a held meeting. */
@Composable
internal fun approvalWords(m: Meeting): String = when (m.status) {
    Meeting.DRAFT -> stringResource(R.string.meeting_status_draft)
    Meeting.FOR_APPROVAL -> stringResource(R.string.meeting_status_waiting, m.approvals.size, m.approvalsNeeded)
    else -> stringResource(R.string.meeting_status_approved)
}
