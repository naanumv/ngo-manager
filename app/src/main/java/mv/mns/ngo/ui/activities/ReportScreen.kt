package mv.mns.ngo.ui.activities

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import mv.mns.ngo.data.GroupBy
import mv.mns.ngo.data.ReportBuilder
import mv.mns.ngo.data.ReportGroup
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.TextInput
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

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

@Composable
internal fun didWord(involvement: String?): String = stringResource(
    when (involvement) {
        Activity.HELD -> R.string.report_held
        Activity.ATTENDED -> R.string.report_attended
        else -> R.string.report_took_part
    }
)

/** "January 2026" for "2026-01", in the phone's language. */
private fun monthName(month: String): String = runCatching {
    SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM", Locale.ROOT).parse(month)!!)
}.getOrDefault(month)

/**
 * A first wording for one part of the report, from what was recorded, in the person's language.
 * Always editable. Grouped by kind and involvement (or one activity): "Took part in 3 sessions of
 * Disability Act validation with Elections Commission (3 Jan, 15 Feb, 2 Mar 2026)." or "Held 4
 * awareness programmes in Sh. Atoll and Addu City." Grouped otherwise, what the part holds:
 * "With UNDP: attended 5 meetings and took part in 1 other activity."
 */
@Composable
fun draftFor(group: ReportGroup): String = when {
    group.point.isNotBlank() -> pointDraft(group)
    group.by == GroupBy.KindAndInvolvement || group.by == GroupBy.None -> sameKindDraft(group)
    else -> mixedDraft(group)
}

/**
 * A point the committee joined (owner, 2026-11-16): its name and partners, then each activity by its title and date,
 * so one sentence says the whole story: "NAPDI, with the ministry: the launch (4 Feb 2026) and the orientation (21 May 2026)."
 */
@Composable
private fun pointDraft(group: ReportGroup): String {
    val items = group.activities.sortedBy { it.date }.map { a -> stringResource(R.string.report_named_item, a.title.ifBlank { kindName(a.kind) }, mv.mns.ngo.ui.reports.reportDate(a.date)) }
    val head = if (group.partners.isEmpty()) group.point else group.point + ", " + stringResource(R.string.activity_with, joinNames(group.partners))
    return stringResource(R.string.report_point_sentence, head, joinNames(items))
}

/**
 * How many took part in [activities], members and guests told apart and each person counted once ("7 members and
 * 1 guest took part"); null when none were recorded.
 */
@Composable
fun peopleWords(activities: List<mv.mns.ngo.data.Activity>): String? {
    val members = activities.flatMap { it.members }.distinctBy { it.id.ifBlank { it.name.lowercase() } }.size
    val guests = activities.flatMap { it.guestNames }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().size
    val m = pluralStringResource(R.plurals.report_members, members, members)
    val g = pluralStringResource(R.plurals.report_guests, guests, guests)
    val named = when {
        members > 0 && guests > 0 -> stringResource(R.string.report_people_both, m, g)
        members > 0 -> stringResource(R.string.report_people_one, m)
        guests > 0 -> stringResource(R.string.report_people_one, g)
        else -> null
    }
    // An audience counted as a number (People reached), said after the people named.
    val (reached, estimate) = mv.mns.ngo.data.ReachInput.total(activities)
    val counted = if (reached > 0) pluralStringResource(if (estimate) R.plurals.report_reached_about else R.plurals.report_reached, reached, reached) else null
    return listOfNotNull(named, counted).joinToString(" ").ifBlank { null }
}

/** One activity as a line of the full list: "4 Feb 2026: Launch of NAPDI, with the ministry (attended)". */
@Composable
fun listLine(a: mv.mns.ngo.data.Activity): String {
    val what = a.title.ifBlank { kindName(a.kind) } +
        (if (a.partners.isNotEmpty()) ", " + stringResource(R.string.activity_with, joinNames(a.partners)) else "")
    val how = stringResource(when (a.involvement) {
        Activity.HELD -> R.string.report_list_held
        Activity.ATTENDED -> R.string.report_list_attended
        else -> R.string.report_list_took_part
    })
    return stringResource(R.string.report_list_line, mv.mns.ngo.ui.reports.reportDate(a.date), what, how)
}

@Composable
private fun sameKindDraft(group: ReportGroup): String {
    val did = didWord(group.involvement)
    val what = when {
        group.series.isNotBlank() -> pluralStringResource(R.plurals.report_sessions_of, group.activities.size, group.activities.size, group.series)
        // No title: "1 workshop" for a built-in kind; "an activity on accessibility" for the organisation's own kind
        // (owner's test of 124: "Held accessibility" read badly).
        group.activities.size == 1 -> group.first.title.ifBlank {
            if (group.first.kind.startsWith("@")) kindCount(group.first.kind, 1)
            else stringResource(R.string.report_activity_on, kindName(group.first.kind).lowercase())
        }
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
        val items = group.activities.map { a -> stringResource(R.string.report_named_item, a.title.ifBlank { kindName(a.kind) }, mv.mns.ngo.ui.reports.reportDate(a.date)) }
        return stringResource(R.string.report_sentence_items, parts.joinToString(" "), joinNames(items))
    }
    val inDhivehi = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language == "dv"
    val dates = group.dates.joinToString(", ") { Dates.shown(it, inDhivehi) }
    return stringResource(R.string.report_sentence, parts.joinToString(" "), dates)
}

/** A part that mixes kinds or involvements, said by what it holds, most first. */
@Composable
private fun mixedDraft(group: ReportGroup): String {
    val counts = group.counts
    val list = if (group.by == GroupBy.Involvement) {
        // "Held 5 meetings, 3 other activities and 2 events": the involvement is said once.
        didWord(group.label) + " " + joinNames(counts.map { (what, n) -> kindCount(what.second, n) })
    } else {
        joinNames(counts.map { (what, n) -> didWord(what.first).replaceFirstChar { it.lowercase() } + " " + kindCount(what.second, n) })
    }
    return when (group.by) {
        GroupBy.Partner ->
            if (group.label.isBlank()) stringResource(R.string.report_with_no_partner, list)
            else stringResource(R.string.report_with_partner, group.label, list)
        GroupBy.Month -> stringResource(R.string.report_lead, monthName(group.label), list)
        else -> stringResource(R.string.report_plain, list.replaceFirstChar { it.titlecase() })
    }
}

/** What a part is, as its heading: "We attended: 26 meetings", "UNDP: 6 activities", "January 2026: 5 activities". */
@Composable
private fun partHeading(group: ReportGroup): String {
    val n = group.activities.size
    val activities = pluralStringResource(R.plurals.report_activity_count, n, n)
    return when (group.by) {
        GroupBy.KindAndInvolvement ->
            if (group.series.isNotBlank()) stringResource(R.string.report_part_series, group.series, n)
            else stringResource(R.string.report_part, involvementName(group.first.involvement), kindCount(group.first.kind, n))
        GroupBy.Kind -> kindCount(group.label, n).replaceFirstChar { it.titlecase() }
        GroupBy.Involvement -> stringResource(R.string.report_part, involvementName(group.label), activities)
        GroupBy.Partner -> stringResource(R.string.report_part, group.label.ifBlank { stringResource(R.string.report_no_partner) }, activities)
        GroupBy.Month -> stringResource(R.string.report_part, monthName(group.label), activities)
        GroupBy.None -> activityName(group.first)
    }
}

/** "Voting rights, 10 Mar 2026": an activity by its title (or kind) and date. */
@Composable
private fun activityName(a: Activity): String = a.title.ifBlank { kindName(a.kind) } + ", " + mv.mns.ngo.ui.reports.reportDate(a.date)

@Composable
private fun groupByName(by: GroupBy): String = stringResource(
    when (by) {
        GroupBy.KindAndInvolvement -> R.string.report_by_kind_involvement
        GroupBy.Kind -> R.string.report_by_kind
        GroupBy.Involvement -> R.string.report_by_involvement
        GroupBy.Partner -> R.string.report_by_partner
        GroupBy.Month -> R.string.report_by_month
        GroupBy.None -> R.string.report_by_none
    }
)

/** "A", "A and B", "A, B and C". */
@Composable
private fun joinNames(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names[0]
    else -> stringResource(R.string.report_and, names.dropLast(1).joinToString(", "), names.last())
}

private fun stored(calendar: Calendar) = Dates.toStored(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))

/** The report's own pages: its parts (the list), one part, or the preview. */
private const val PREVIEW = "@preview"

/**
 * Making an activities report, a quick summary for any period or purpose (a quarter, a donor,
 * one partner): choose the activities (dates, kinds, involvement, partners) and how they are put
 * together into parts ([GroupBy]); each part gets a first wording to edit. A part opens on its own
 * page, to leave out some of its activities or write each one separately. Leaving out belongs to
 * the activity, so it stays when the grouping changes. Preview, copy, or save as a document Word
 * opens. The annual report in the ministry's format is a separate, larger module (planned).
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
    // Partners chosen (lower case); none chosen means every partner.
    var partners by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var groupBy by rememberSaveable { mutableStateOf(GroupBy.KindAndInvolvement.id) }
    // Activities left out, by id: kept whatever the grouping.
    var leftOut by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // Parts written as one item per activity, by part key.
    var separate by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // Wording changed by the person, by item key.
    val wording = remember { mutableStateMapOf<String, String>() }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var backTo by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }

    val by = GroupBy.byId(groupBy)
    val chosen = ReportBuilder.select(all, from, to, chosenKinds.toSet(), involvements.toSet(), partners.toSet())
    val groups = ReportBuilder.groups(chosen, by)
    /** The items a part gives the report: none, itself (without what was left out), or one per activity. */
    fun itemsOf(group: ReportGroup): List<ReportGroup> {
        val kept = group.activities.filter { it.id !in leftOut }
        return when {
            kept.isEmpty() -> emptyList()
            group.key in separate && kept.size > 1 -> kept.map { ReportGroup(group.key + "/" + it.id, listOf(it), GroupBy.None, it.id) }
            else -> listOf(group.copy(activities = kept))
        }
    }
    val items = groups.flatMap(::itemsOf)
    val drafts = items.associate { it.key to draftFor(it) }
    val lines = items.map { wording[it.key] ?: drafts.getValue(it.key) }
    val title = stringResource(R.string.report_title, orgName, Dates.shown(from), Dates.shown(to))
    val text = (listOf(title, "") + lines.map { "• $it" }).joinToString("\n")

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mv.mns.ngo.ui.home.SharedContent.DOCX)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(mv.mns.ngo.data.Docx.fromHtml(wordDocument(title, lines))) }
        }.fold({ R.string.report_saved }, { R.string.export_failed })
    }
    val copy = { clipboard.setText(AnnotatedString(text)); status = R.string.report_copied }
    val save = { saveFile.launch(context.getString(R.string.report_file_name, orgName)) }

    // One part, on its own page.
    val part = groups.firstOrNull { it.key == open }
    if (part != null) {
        val close = { open = null; backTo = part.key }
        BackHandler(onBack = close)
        PartPage(
            group = part,
            items = itemsOf(part),
            leftOut = leftOut.toSet(),
            separate = part.key in separate,
            wording = { item -> wording[item.key] ?: draftFor(item) },
            onLeftOut = { ids -> leftOut = (leftOut.filter { it !in part.activities.map { a -> a.id } } + ids).distinct() },
            onSeparate = { on -> separate = if (on) separate + part.key else separate - part.key },
            onWording = { item, words -> wording[item.key] = words },
            onBack = close
        )
        return
    }
    if (open == PREVIEW) {
        val close = { open = null; backTo = "preview" }
        BackHandler(onBack = close)
        ClassicPage(
            top = { Heading(stringResource(R.string.report_preview_heading)) },
            rows = buildList {
                status?.let { add(ClassicRow.Line("status", stringResource(it), error = it == R.string.export_failed, live = true)) }
                add(ClassicRow.Action("copy", stringResource(R.string.report_copy), ClassicRow.FILLED, onClick = copy))
                add(ClassicRow.Action("save", stringResource(R.string.report_save), onClick = save))
                add(ClassicRow.Heading("title", title))
                if (lines.isEmpty()) add(ClassicRow.Line("nothing", stringResource(R.string.report_nothing), tone = ClassicRow.EMPTY))
                lines.forEachIndexed { index, line -> add(ClassicRow.Item("line$index", line)) }
                add(ClassicRow.Action("back", stringResource(R.string.report_back), onClick = close))
            }
        )
        return
    }

    BackHandler(onBack = onBack)
    val kindOptions = usedKinds.map { it to kindName(it) }
    val involvementOptions = Activity.INVOLVEMENTS.map { it to involvementName(it) }
    val partnerOptions = ReportBuilder.partnerChoices(all.filter { it.date in from..to }).map { name ->
        name.lowercase() to name.ifEmpty { stringResource(R.string.report_no_partner) }
    }
    val openLabel = stringResource(R.string.org_open)
    val leftOutWords = stringResource(R.string.report_left_out)
    val partDetails = groups.associate { group ->
        val kept = group.activities.count { it.id !in leftOut }
        val words = itemsOf(group).joinToString(" ") { wording[it.key] ?: drafts.getValue(it.key) }
        group.key to when {
            kept == 0 -> leftOutWords
            kept < group.activities.size -> pluralStringResource(R.plurals.report_part_some, group.activities.size, kept, group.activities.size) + " " + words
            else -> words
        }
    }
    val headings = groups.associate { it.key to partHeading(it) }
    ClassicPage(
        top = { Heading(stringResource(R.string.report_heading)) },
        focusId = backTo,
        rows = buildList {
            status?.let { add(ClassicRow.Line("status", stringResource(it), error = it == R.string.export_failed, live = true)) }
            // Which activities.
            add(ClassicRow.Action("from", stringResource(R.string.report_from_date, Dates.shown(from))) {
                Dates.pick(context, from) { from = it; status = null }
            })
            add(ClassicRow.Action("to", stringResource(R.string.report_to_date, Dates.shown(to))) {
                Dates.pick(context, to) { to = it; status = null }
            })
            add(ClassicRow.MultiChoice("kinds", stringResource(R.string.activity_kind), kindOptions, chosenKinds.toSet()) { picked ->
                chosenKinds = usedKinds.filter { it in picked }
            })
            add(ClassicRow.MultiChoice("involvement", stringResource(R.string.activity_involvement), involvementOptions, involvements.toSet()) { picked ->
                involvements = Activity.INVOLVEMENTS.filter { it in picked }
            })
            if (partnerOptions.size > 1) {
                val allKeys = partnerOptions.map { it.first }
                add(ClassicRow.MultiChoice("partners", stringResource(R.string.report_partners), partnerOptions,
                    if (partners.isEmpty()) allKeys.toSet() else partners.toSet()) { picked ->
                    // Every partner ticked is the same as no choice: new partners are included too.
                    partners = if (picked.size == allKeys.size) emptyList() else allKeys.filter { it in picked }
                })
            }
            // How they are put together.
            add(ClassicRow.Choice("group-by", stringResource(R.string.report_group_by), GroupBy.entries.map { it.id to groupByName(it) }, groupBy) {
                groupBy = it
            })
            // Tools before the parts, so they are found without going through every part.
            if (lines.isNotEmpty()) {
                add(ClassicRow.Action("preview", stringResource(R.string.report_preview), ClassicRow.FILLED) { status = null; open = PREVIEW })
                add(ClassicRow.Action("copy", stringResource(R.string.report_copy), onClick = copy))
                add(ClassicRow.Action("save", stringResource(R.string.report_save), onClick = save))
            }
            add(ClassicRow.Heading("parts", pluralStringResource(R.plurals.report_parts, groups.size, groups.size)))
            if (groups.isEmpty()) add(ClassicRow.Line("nothing", stringResource(R.string.report_nothing), tone = ClassicRow.EMPTY))
            else add(ClassicRow.Line("help", stringResource(R.string.report_parts_help)))
            groups.forEach { group ->
                add(ClassicRow.Item(group.key, headings.getValue(group.key), partDetails.getValue(group.key), openLabel) {
                    status = null; open = group.key
                })
            }
            add(ClassicRow.Action("back", stringResource(R.string.back_to_activities), onClick = onBack))
        }
    )
}

/**
 * One part of the report: include it or not, which of its activities are in, each written
 * separately or not, and the wording of each item. A short page, so it is Compose.
 */
@Composable
private fun PartPage(
    group: ReportGroup,
    items: List<ReportGroup>,
    leftOut: Set<String>,
    separate: Boolean,
    wording: @Composable (ReportGroup) -> String,
    onLeftOut: (List<String>) -> Unit,
    onSeparate: (Boolean) -> Unit,
    onWording: (ReportGroup, String) -> Unit,
    onBack: () -> Unit
) {
    val ids = group.activities.map { it.id }
    val kept = ids.filter { it !in leftOut }
    Page(top = { Heading(partHeading(group)) }) {
        Section {
            CheckRow(stringResource(R.string.report_include_part), stringResource(R.string.report_include_part_help), kept.isNotEmpty()) { on ->
                onLeftOut(if (on) emptyList() else ids)
            }
            if (group.activities.size > 1) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MultiDropDownChoice(stringResource(R.string.report_part_activities), group.activities.map { it.id to activityName(it) }, kept.toSet()) { picked ->
                    onLeftOut(ids.filter { it !in picked })
                }
            }
            if (kept.size > 1) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.report_separately), stringResource(R.string.report_separately_help), separate, onChange = onSeparate)
            }
        }
        items.forEach { item -> key(item.key) {
            Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(
                        wording(item), { onWording(item, it) },
                        if (items.size > 1) stringResource(R.string.report_wording_of, activityName(item.first)) else stringResource(R.string.report_wording),
                        kind = InputKind.Lines
                    )
                }
            }
        } }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.report_back))
        }
    }
}

/**
 * The report as a simple document Word and Google Docs open (a real .docx, from this page: Docx): a real heading
 * and a real list, so screen readers in those apps read its structure.
 */
internal fun wordDocument(title: String, lines: List<String>): String {
    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return "<html><head><meta charset=\"utf-8\"><title>${esc(title)}</title></head><body>" +
        "<h1>${esc(title)}</h1><ul>" + lines.joinToString("") { "<li>${esc(it)}</li>" } + "</ul></body></html>"
}
