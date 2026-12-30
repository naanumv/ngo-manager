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
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.ChoiceButton
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.MinutesTemplate
import mv.mns.ngo.data.TemplatePart
import mv.mns.ngo.data.VoteOption
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.TextInput

/**
 * The minutes template every group starts with, in the app's language; each group may change it.
 * [abstain]: whether the group's votes offer Abstain; when not, the sentences leave it out, so the
 * minutes never say "0 abstained".
 */
@Composable
fun defaultMinutesTemplate(abstain: Boolean = true): MinutesTemplate = MinutesTemplate(
    parts = MinutesTemplate.PARTS.map { part ->
        // Absent people and the group's own notes are left out until a group turns them on.
        TemplatePart(part, on = part != MinutesTemplate.ABSENT && part != MinutesTemplate.NOTES, heading = defaultHeading(part))
    },
    title = stringResource(R.string.minutes_default_title),
    byVote = stringResource(if (abstain) R.string.minutes_default_by_vote else R.string.minutes_default_by_vote_no_abstain),
    byAll = stringResource(R.string.minutes_default_by_all),
    byMost = stringResource(R.string.minutes_default_by_most),
    passed = stringResource(R.string.minutes_default_passed),
    notPassed = stringResource(R.string.minutes_default_not_passed),
    kept = stringResource(R.string.minutes_default_kept),
    byChoice = stringResource(if (abstain) R.string.minutes_default_by_choice else R.string.minutes_default_by_choice_no_abstain),
    tie = stringResource(R.string.minutes_default_tie)
)

/** A group's own template, made complete, or the default ([abstain] as for [defaultMinutesTemplate]). */
@Composable
fun minutesTemplateOf(own: MinutesTemplate?, abstain: Boolean = true): MinutesTemplate {
    val default = defaultMinutesTemplate(abstain)
    return own?.completed(default) ?: default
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
 * Setting up how a group's minutes are written, as a short page of its parts (owner, 2026-10-27,
 * like the activity report): the parts and their order, the title, how decisions by vote and
 * without a vote are said, and the words after a decision kept within the group; each part on its
 * own page with only its own [words], what each means, and a preview; then the whole preview.
 */
@Composable
fun MinutesTemplateArea(
    start: MinutesTemplate,
    groupName: String,
    /** A few of the group's people, for the preview. */
    sampleNames: List<String>,
    onDone: (MinutesTemplate) -> Unit,
    onDefault: () -> Unit,
    onCancel: () -> Unit
) {
    var t by remember { mutableStateOf(start) }
    var part by rememberSaveable { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val sample = sampleMeeting(sampleNames)
    val names = sample.present.associateWith { it } + sample.apologies.associateWith { it }
    fun written(template: MinutesTemplate) = Minutes.write(template, sample, groupName, names, Dates.inMinutes(template.dateStyle), outside = false)
    val titleWords = listOf("[group]" to stringResource(R.string.minutes_word_group), "[number]" to stringResource(R.string.minutes_word_number),
        "[title]" to stringResource(R.string.minutes_word_title))
    val voteWords = listOf("[proposer]" to stringResource(R.string.minutes_word_proposer), "[seconder]" to stringResource(R.string.minutes_word_seconder),
        "[present]" to stringResource(R.string.minutes_word_present), "[for]" to stringResource(R.string.minutes_word_for),
        "[against]" to stringResource(R.string.minutes_word_against), "[abstained]" to stringResource(R.string.minutes_word_abstained),
        "[voted]" to stringResource(R.string.minutes_word_voted), "[result]" to stringResource(R.string.minutes_word_result))
    val choiceWords = listOf("[options]" to stringResource(R.string.minutes_word_options), "[results]" to stringResource(R.string.minutes_word_results),
        "[chosen]" to stringResource(R.string.minutes_word_chosen), "[present]" to stringResource(R.string.minutes_word_present),
        "[voted]" to stringResource(R.string.minutes_word_voted), "[abstained]" to stringResource(R.string.minutes_word_abstained))
    val byVote = sample.decisions.first { it.how == Decision.BY_VOTE }
    val byAll = sample.decisions.first { it.how == Decision.BY_ALL }
    val byChoice = sample.decisions.first { it.how == Decision.BY_CHOICE }

    part?.let { open ->
        val done = { backFrom = open; part = null }
        BackHandler(onBack = done)
        if (open == PART_PREVIEW) {
            MinutesPage(stringResource(R.string.minutes_template_preview), written(t), null, onBack = done, headings = t.headings)
            return
        }
        Page(top = { Heading(stringResource(templatePartTitle(open))) }) {
            when (open) {
                PART_PARTS -> {
                    Text(stringResource(R.string.minutes_template_parts_help), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                    Section {
                        t.parts.forEachIndexed { index, p -> key(p.part) {
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val name = partName(p.part)
                            CheckRow(name, null, p.on) { on -> t = t.copy(parts = t.parts.map { if (it.part == p.part) it.copy(on = on) else it }) }
                            if (p.on && p.part != MinutesTemplate.TITLE) {
                                Column(Modifier.padding(horizontal = 16.dp)) {
                                    TextInput(p.heading, { h -> t = t.copy(parts = t.parts.map { if (it.part == p.part) it.copy(heading = h) else it }) },
                                        stringResource(R.string.minutes_template_heading_for, name), kind = InputKind.Words)
                                }
                            }
                            val up = stringResource(R.string.minutes_template_up, name)
                            val down = stringResource(R.string.minutes_template_down, name)
                            fun move(by: Int) {
                                val to = index + by
                                if (to in t.parts.indices) t = t.copy(parts = t.parts.toMutableList().apply { add(to, removeAt(index)) })
                            }
                            Column(Modifier.padding(horizontal = 8.dp)) {
                                if (index > 0) TextButton(onClick = { move(-1) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = up }) {
                                    Text(stringResource(R.string.minutes_template_up_short))
                                }
                                if (index < t.parts.size - 1) TextButton(onClick = { move(1) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = down }) {
                                    Text(stringResource(R.string.minutes_template_down_short))
                                }
                            }
                        } }
                    }
                }
                PART_DATE -> {
                    // Each way shown with the sample meeting's own date, so the choice is heard as it will read.
                    val styles = listOf(MinutesTemplate.DATE_FULL, MinutesTemplate.DATE_DASHES, MinutesTemplate.DATE_PLAIN)
                    Section {
                        Column(Modifier.padding(16.dp)) {
                            mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.minutes_template_dates),
                                styles.map { it to Dates.inMinutes(it)(sample.date) }, t.dateStyle) { t = t.copy(dateStyle = it) }
                        }
                    }
                    PartPreview(listOf(Dates.inMinutes(t.dateStyle)(sample.date)))
                }
                PART_TITLE -> {
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WordsInput(t.title, { t = t.copy(title = it) }, stringResource(R.string.minutes_template_title), titleWords)
                        }
                    }
                    PartPreview(listOf(written(t).first()))
                }
                PART_VOTE -> {
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            WordsInput(t.byVote, { t = t.copy(byVote = it) }, stringResource(R.string.minutes_template_by_vote), voteWords, lines = true)
                            TextInput(t.passed, { t = t.copy(passed = it) }, stringResource(R.string.minutes_template_passed))
                            TextInput(t.notPassed, { t = t.copy(notPassed = it) }, stringResource(R.string.minutes_template_not_passed))
                        }
                    }
                    PartPreview(listOf("1. ${byVote.text}", Minutes.how(t, byVote, sample.present.size)))
                }
                PART_CHOICE -> {
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            WordsInput(t.byChoice, { t = t.copy(byChoice = it) }, stringResource(R.string.minutes_template_by_choice), choiceWords, lines = true)
                            TextInput(t.tie, { t = t.copy(tie = it) }, stringResource(R.string.minutes_template_tie),
                                help = stringResource(R.string.minutes_template_tie_help))
                        }
                    }
                    PartPreview(listOf("3. ${byChoice.text}", Minutes.how(t, byChoice, sample.present.size)))
                }
                PART_AGREED -> {
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextInput(t.byAll, { t = t.copy(byAll = it) }, stringResource(R.string.minutes_template_by_all))
                            TextInput(t.byMost, { t = t.copy(byMost = it) }, stringResource(R.string.minutes_template_by_most))
                        }
                    }
                    PartPreview(listOf("2. ${byAll.text}", Minutes.how(t, byAll.copy(shared = true), sample.present.size),
                        Minutes.how(t, byAll.copy(how = Decision.BY_MOST, shared = true), sample.present.size)))
                }
                else -> {
                    Section {
                        Column(Modifier.padding(16.dp)) {
                            TextInput(t.kept, { t = t.copy(kept = it) }, stringResource(R.string.minutes_template_kept),
                                help = stringResource(R.string.minutes_template_kept_help))
                        }
                    }
                    PartPreview(listOf("2. ${byAll.text}", Minutes.how(t, byAll, sample.present.size) + " " + t.kept))
                }
            }
            Button(onClick = done, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.group_part_done))
            }
        }
        return
    }

    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        add(ClassicRow.Line("intro", stringResource(R.string.minutes_template_intro)))
        add(ClassicRow.Item(PART_PARTS, stringResource(R.string.minutes_template_parts), stringResource(R.string.minutes_template_parts_in_use,
            t.parts.count { it.on }, t.parts.size), openLabel) { part = PART_PARTS })
        add(ClassicRow.Item(PART_TITLE, stringResource(R.string.minutes_template_title), t.title, openLabel) { part = PART_TITLE })
        add(ClassicRow.Item(PART_DATE, stringResource(R.string.minutes_template_dates), Dates.inMinutes(t.dateStyle)(sample.date), openLabel) { part = PART_DATE })
        add(ClassicRow.Item(PART_VOTE, stringResource(R.string.minutes_template_by_vote), t.byVote, openLabel) { part = PART_VOTE })
        add(ClassicRow.Item(PART_CHOICE, stringResource(R.string.minutes_template_by_choice), t.byChoice, openLabel) { part = PART_CHOICE })
        add(ClassicRow.Item(PART_AGREED, stringResource(R.string.minutes_template_agreed), "${t.byAll} ${t.byMost}", openLabel) { part = PART_AGREED })
        add(ClassicRow.Item(PART_KEPT, stringResource(R.string.minutes_template_kept), t.kept, openLabel) { part = PART_KEPT })
        add(ClassicRow.Item(PART_PREVIEW, stringResource(R.string.minutes_template_preview), null, openLabel) { part = PART_PREVIEW })
        add(ClassicRow.Action("done", stringResource(R.string.minutes_template_done), ClassicRow.FILLED) { onDone(t) })
        add(ClassicRow.Action("default", stringResource(R.string.minutes_template_default), onClick = onDefault))
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), onClick = onCancel))
    }
    ClassicPage(top = { Heading(stringResource(R.string.minutes_template_heading, groupName)) }, rows = rows, focusId = backFrom)
}

/** How a part of the template reads, written for the sample meeting, under its boxes. */
@Composable
private fun PartPreview(lines: List<String>) {
    SectionTitle(stringResource(R.string.minutes_template_preview))
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

/**
 * A sentence with [words] the app fills in. The words are never typed from memory: typing "["
 * offers the words that fit right under the box (said as it appears, "3 words to insert", each
 * reached by swiping, like Telegram's commands), and "Insert a word" lists them all with what
 * each means; either puts the word where the cursor is.
 */
@Composable
private fun WordsInput(value: String, onChange: (String) -> Unit, label: String, words: List<Pair<String, String>>, lines: Boolean = false) {
    val context = LocalContext.current
    val focus = remember { InputFocus() }
    val cancel = stringResource(R.string.cancel)
    val pick = stringResource(R.string.minutes_insert_word)
    fun put(word: String, from: Int, to: Int) {
        // In the field itself, so the cursor stays after the word; the field then reports the new text.
        if (!focus.insert(from, to, word)) onChange(value.substring(0, from) + word + value.substring(to))
    }
    TextInput(value, onChange, label, kind = if (lines) InputKind.Lines else InputKind.Text, focus = focus)
    // A "[" not yet closed: the words starting with what is typed after it.
    val open = value.lastIndexOf('[')
    val typed = if (open >= 0 && value.indexOf(']', open) < 0) value.substring(open).takeWhile { !it.isWhitespace() } else null
    val offered = typed?.let { t -> words.filter { it.first.startsWith(t, ignoreCase = true) } }.orEmpty()
    if (typed != null && offered.isNotEmpty()) {
        StatusText(pluralStringResource(R.plurals.minutes_words_offered, offered.size, offered.size), isError = false)
        offered.forEach { (word, meaning) ->
            TextButton(onClick = { put(word, open, open + typed.length) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics { contentDescription = "$word: $meaning" }) {
                Text("$word: $meaning")
            }
        }
    }
    ChoiceButton(pick, stringResource(R.string.minutes_insert_word_where), enabled = true, error = null, dropDown = true) {
        mv.mns.ngo.ui.Dialogs.builder(context)
            .setTitle(pick)
            .setItems(words.map { "${it.first}: ${it.second}" }.toTypedArray()) { _, which ->
                val at = (focus.cursor() ?: value.length).coerceIn(0, value.length)
                put(words[which].first, at, at)
            }
            .setNegativeButton(cancel, null)
            .show()
            .listView?.accessibilityDelegate = mv.mns.ngo.ui.KeepFocusedRow()
    }
}

/** The heading of a part of the template's set-up. */
private fun templatePartTitle(part: String): Int = when (part) {
    PART_PARTS -> R.string.minutes_template_parts
    PART_TITLE -> R.string.minutes_template_title
    PART_DATE -> R.string.minutes_template_dates
    PART_VOTE -> R.string.minutes_template_by_vote
    PART_CHOICE -> R.string.minutes_template_by_choice
    PART_AGREED -> R.string.minutes_template_agreed
    else -> R.string.minutes_template_kept
}

private const val PART_PARTS = "parts"
private const val PART_TITLE = "title"
private const val PART_DATE = "date"
private const val PART_VOTE = "vote"
private const val PART_AGREED = "agreed"
private const val PART_CHOICE = "choice"
private const val PART_KEPT = "kept"
private const val PART_PREVIEW = "preview"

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
            Decision("s2", agenda[1], agendaItem = 1, how = Decision.BY_ALL, shared = false),
            // A choice between options: which of two teams goes.
            Decision("s3", stringResource(R.string.minutes_sample_choice), how = Decision.BY_CHOICE, options = listOf(
                VoteOption(stringResource(R.string.minutes_sample_option, 1), people.first(), (people.size - 2).coerceAtLeast(1)),
                VoteOption(stringResource(R.string.minutes_sample_option, 2), people.getOrElse(1) { people.first() }, 1)))
        )
    )
}

/**
 * A meeting's minutes as written by the template (or any report: finance uses it too), read in
 * the app, copied, or handed to another app (WhatsApp, Telegram, email) through Android's share
 * sheet. [first]: a row above the text (the report's year); [backLabel]: where Back goes.
 */
@Composable
fun MinutesPage(title: String, lines: List<String>, note: String?, onBack: () -> Unit, first: ClassicRow? = null, backLabel: String? = null,
                /** Rows of the page's own after [first] (publishing a finance report's totals, for example). */
                extra: List<ClassicRow> = emptyList(),
                /** The lines that are the document's section headings (a minutes template's parts). */
                headings: Set<String> = emptySet(),
                /** Rows after the document's words: the less used ways to save, share and publish it, so they do not stand between the reader and the words. */
                after: List<ClassicRow> = emptyList(),
                /** Whether the words may be copied and shared (false: read only, as an annual report for those who only see it). */
                takeOut: Boolean = true) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    val text = lines.joinToString("\n")
    val rows = buildList {
        first?.let { add(it) }
        addAll(extra)
        note?.let { add(ClassicRow.Line("note", it)) }
        if (copied) add(ClassicRow.Line("copied", stringResource(R.string.minutes_copied), live = true))
        // A structured document (reviewer, 2026-12-27): the template's part headings as real headings, so the minutes
        // are read and moved through by section; the first line, the minutes' own title, is the page heading already.
        lines.forEachIndexed { index, line ->
            when {
                line.isBlank() -> {}
                line.trim() in headings -> add(ClassicRow.Heading("l$index", line.trim()))
                else -> add(ClassicRow.Line("l$index", line))
            }
        }
        addAll(after)
        if (takeOut) add(ClassicRow.Action("copy", stringResource(R.string.minutes_copy), if (after.isEmpty()) ClassicRow.OUTLINED else ClassicRow.QUIET) { clipboard.setText(AnnotatedString(text)); copied = true })
        if (takeOut) add(ClassicRow.Action("share", stringResource(R.string.minutes_share), if (after.isEmpty()) ClassicRow.OUTLINED else ClassicRow.QUIET) {
            runCatching {
                context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
            }
        })
        add(ClassicRow.Action("back", backLabel ?: stringResource(R.string.meeting_back), onClick = onBack))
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
