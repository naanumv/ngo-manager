package mv.mns.ngo.ui.activities

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ReportBuilder
import mv.mns.ngo.data.ReportGroup
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import java.util.Calendar

/** A kind said with a number: "4 awareness programmes"; the organisation's own kinds as "Sports day (2)". */
@Composable
private fun kindCount(kind: String, count: Int): String = when (kind) {
    "@meeting" -> pluralStringResource(R.plurals.report_meetings, count, count)
    "@workshop" -> pluralStringResource(R.plurals.report_workshops, count, count)
    "@training" -> pluralStringResource(R.plurals.report_trainings, count, count)
    "@awareness" -> pluralStringResource(R.plurals.report_awareness, count, count)
    "@event" -> pluralStringResource(R.plurals.report_events, count, count)
    "@visit" -> pluralStringResource(R.plurals.report_visits, count, count)
    "@other" -> pluralStringResource(R.plurals.report_others, count, count)
    else -> if (count == 1) kindName(kind) else stringResource(R.string.report_kind_count, kindName(kind), count)
}

/**
 * A first wording for one report item, from what was recorded, in the person's language:
 * "Took part in 3 sessions of Disability Act validation with Elections Commission (3 Jan, 15 Feb,
 * 2 Mar 2026)." or "Held 4 awareness programmes in Sh. Atoll and Addu City." Always editable.
 */
@Composable
fun draftFor(group: ReportGroup): String {
    val did = stringResource(
        when (group.involvement) {
            Activity.HELD -> R.string.report_held
            Activity.ATTENDED -> R.string.report_attended
            else -> R.string.report_took_part
        }
    )
    val what = when {
        group.series.isNotBlank() -> pluralStringResource(R.plurals.report_sessions_of, group.activities.size, group.activities.size, group.series)
        group.activities.size == 1 -> group.first.title.ifBlank { kindName(group.first.kind).lowercase() }
        else -> kindCount(group.first.kind, group.activities.size)
    }
    // Several different activities (not a series): each by its title and date, so the draft says
    // what happened rather than listing places; places only when there are few.
    val named = group.series.isBlank() && group.activities.size > 1 && group.activities.any { it.title.isNotBlank() }
    val parts = buildList {
        add("$did $what")
        if (group.partners.isNotEmpty()) add(stringResource(R.string.activity_with, joinNames(group.partners)))
        if (group.places.isNotEmpty() && group.places.size <= 3 && !named) add(stringResource(R.string.report_in, joinNames(group.places)))
    }
    if (named) {
        val items = group.activities.map { a -> stringResource(R.string.report_named_item, a.title.ifBlank { kindName(a.kind) }, Dates.shown(a.date)) }
        return stringResource(R.string.report_sentence_items, parts.joinToString(" "), joinNames(items))
    }
    val dates = group.dates.joinToString(", ") { Dates.shown(it) }
    return stringResource(R.string.report_sentence, parts.joinToString(" "), dates)
}

/** "A", "A and B", "A, B and C". */
@Composable
private fun joinNames(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names[0]
    else -> stringResource(R.string.report_and, names.dropLast(1).joinToString(", "), names.last())
}

private fun stored(calendar: Calendar) = Dates.toStored(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))

/**
 * Making an activities report: choose the period, the kinds and how the organisation was
 * involved. The activities are grouped (a series is one item, repeated kinds one item), each with
 * a first wording to keep, change or leave out. The report is then copied or saved as a document
 * that opens in Word or Google Docs.
 */
@Composable
fun ReportScreen(all: List<Activity>, kinds: List<String>, orgName: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var from by rememberSaveable { mutableStateOf(stored(Calendar.getInstance().apply { set(Calendar.DAY_OF_YEAR, 1) })) }
    var to by rememberSaveable { mutableStateOf(stored(Calendar.getInstance())) }
    val usedKinds = (kinds + all.map { it.kind }).distinct().filter { k -> all.any { it.kind == k } }
    var chosenKinds by rememberSaveable { mutableStateOf(usedKinds) }
    var involvements by rememberSaveable { mutableStateOf(Activity.INVOLVEMENTS) }
    // Wording changed by the person, and items left out, by group key.
    val wording = remember { mutableStateMapOf<String, String>() }
    val leftOut = remember { mutableStateMapOf<String, Boolean>() }
    // Groups the person chose to write as separate items, one per activity.
    val separate = remember { mutableStateMapOf<String, Boolean>() }
    var status by remember { mutableStateOf<Int?>(null) }

    val groups = ReportBuilder.groups(ReportBuilder.select(all, from, to, chosenKinds.toSet(), involvements.toSet()))
    val title = stringResource(R.string.report_title, orgName, Dates.shown(from), Dates.shown(to))
    fun itemsOf(group: ReportGroup) =
        if (separate[group.key] == true) group.activities.map { ReportGroup(group.key + "/" + it.id, listOf(it)) } else listOf(group)
    val lines = groups.flatMap(::itemsOf).filter { leftOut[it.key] != true }.map { item -> wording[item.key] ?: draftFor(item) }
    val text = (listOf(title, "") + lines.map { "• $it" }).joinToString("\n")

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/msword")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(wordDocument(title, lines).toByteArray(Charsets.UTF_8)) }
        }.fold({ R.string.report_saved }, { R.string.export_failed })
    }

    Page(top = { Heading(stringResource(R.string.report_heading)) }) {
        Section {
            DateChoice(stringResource(R.string.report_from), from) { if (it != null) from = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.report_to), to) { if (it != null) to = it }
        }
        SectionTitle(stringResource(R.string.activity_kind))
        Section {
            usedKinds.forEachIndexed { index, kind ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(kindName(kind), null, kind in chosenKinds) { on -> chosenKinds = if (on) chosenKinds + kind else chosenKinds - kind }
            }
        }
        SectionTitle(stringResource(R.string.activity_involvement))
        Section {
            Activity.INVOLVEMENTS.forEachIndexed { index, involvement ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(when (involvement) {
                    Activity.ATTENDED -> R.string.involvement_attended
                    Activity.TOOK_PART -> R.string.involvement_took_part
                    else -> R.string.involvement_held
                }), null, involvement in involvements) { on -> involvements = if (on) involvements + involvement else involvements - involvement }
            }
        }

        SectionTitle(pluralStringResource(R.plurals.report_items, groups.size, groups.size))
        if (groups.isEmpty()) {
            StatusText(stringResource(R.string.report_nothing), isError = false, Modifier.padding(horizontal = 4.dp))
        }
        groups.forEach { group ->
            Section {
                Column(Modifier.padding(vertical = 4.dp)) {
                    if (group.activities.size > 1) {
                        CheckRow(stringResource(R.string.report_separately), stringResource(R.string.report_separately_help),
                            separate[group.key] == true) { on -> separate[group.key] = on }
                    }
                    itemsOf(group).forEach { item ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CheckRow(
                            stringResource(R.string.report_include),
                            if (item.activities.size > 1) pluralStringResource(R.plurals.report_item_from, item.activities.size, item.activities.size)
                            else item.first.title.ifBlank { kindName(item.first.kind) } + ", " + Dates.shown(item.first.date),
                            leftOut[item.key] != true
                        ) { on -> leftOut[item.key] = !on }
                        if (leftOut[item.key] != true) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                TextInput(wording[item.key] ?: draftFor(item), { wording[item.key] = it },
                                    stringResource(R.string.report_wording), kind = InputKind.Lines)
                            }
                        }
                    }
                }
            }
        }

        if (lines.isNotEmpty()) {
            Button(onClick = { clipboard.setText(AnnotatedString(text)); status = R.string.report_copied },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.report_copy)) }
            OutlinedButton(onClick = { saveFile.launch(context.getString(R.string.report_file_name, orgName)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.report_save)) }
        }
        status?.let { StatusText(stringResource(it), isError = it == R.string.export_failed, Modifier.padding(horizontal = 4.dp)) }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_activities))
        }
    }
}

/**
 * The report as a simple document Word and Google Docs open (HTML saved as .doc): a real heading
 * and a real list, so screen readers in those apps read its structure.
 */
internal fun wordDocument(title: String, lines: List<String>): String {
    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return "<html><head><meta charset=\"utf-8\"><title>${esc(title)}</title></head><body>" +
        "<h1>${esc(title)}</h1><ul>" + lines.joinToString("") { "<li>${esc(it)}</li>" } + "</ul></body></html>"
}
