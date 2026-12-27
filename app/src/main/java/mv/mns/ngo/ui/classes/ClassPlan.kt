package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.GradeBand
import mv.mns.ngo.data.PlanInput
import mv.mns.ngo.data.PlacesRule
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.SitCondition
import mv.mns.ngo.data.SitRule
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.UnsavedChangesPage
import mv.mns.ngo.ui.spoken

/**
 * A class's assessment plan (owner, 2026-11-17: decided by the education committee, and changed when it decides), as a
 * short list (owner, 2026-12-03: one long page was hard to go through): each part of the result opens its own page
 * (its name, what it is worked out from, its points, and for tests when marks reach the students and who may sit
 * them; for participation the most marks for one session); how an excused absence counts; and the grades. Those who
 * manage classes change it, saving once at the top; teachers read it.
 */
@Composable
internal fun PlanPage(c: SchoolClass, editable: Boolean, busy: Boolean, notice: Notice?, onSave: (AssessmentPlan) -> Unit, onBack: () -> Unit,
                      /** The organisation's other classes, to rank together with for places. */
                      others: List<SchoolClass> = emptyList()) {
    var parts by remember(c.id) { mutableStateOf(c.plan.parts) }
    var outOf by rememberSaveable(c.id) { mutableStateOf(c.plan.participationOutOf.toString()) }
    var rules by remember(c.id) { mutableStateOf(c.plan.sitRules) }
    var grades by remember(c.id) { mutableStateOf(c.plan.grades.sortedByDescending { it.from }) }
    var excused by rememberSaveable(c.id) { mutableStateOf(c.plan.excused) }
    var places by remember(c.id) { mutableStateOf(c.plan.places) }
    var completion by remember(c.id) { mutableStateOf(c.plan.completion) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val plan = AssessmentPlan(parts, outOf.toIntOrNull() ?: 0, rules.filter { r -> parts.any { it.id == r.part } }, grades, excused,
        places.copy(tiePart = places.tiePart.takeIf { id -> parts.any { it.id == id } }.orEmpty()),
        completion.copy(mustSit = completion.mustSit.filter { id -> parts.any { it.id == id && it.kind == AssessmentPart.MARKS } }))
    val problem = PlanInput.problem(plan)
    val edit = editable && !busy
    val changed = plan != c.plan.copy(grades = c.plan.grades.sortedByDescending { it.from })
    fun save() {
        checked = true
        if (problem == null) onSave(plan.copy(grades = plan.grades.sortedByDescending { it.from }))
    }
    val heading = stringResource(R.string.class_plan_heading, c.name)

    val i = parts.indexOfFirst { it.id == open }
    if (i >= 0) {
        val done = { backFrom = "p-${parts[i].id}"; open = null }
        PartPage(parts, i, rules, outOf, edit, editable, onParts = { parts = it }, onRules = { rules = it }, onOutOf = { outOf = it },
            onRemove = {
                val gone = parts[i].id
                parts = parts.filterIndexed { j, _ -> j != i }
                // Its own rule goes with it, and so do conditions on it in other parts' rules.
                rules = rules.filter { it.part != gone }.map { r -> r.copy(conditions = r.conditions.filter { it.source != gone }) }.filter { it.conditions.isNotEmpty() }
                backFrom = "add"; open = null
            }, onDone = done)
        return
    }
    if (open == PLACES) {
        PlacesPage(places, parts, others.filter { it.id != c.id }, edit, onPlaces = { places = it }, onDone = { backFrom = PLACES; open = null })
        return
    }
    if (open == GRADES) {
        GradesPage(grades, edit, editable, onGrades = { grades = it }, onDone = { backFrom = GRADES; open = null })
        return
    }
    if (leaving) {
        UnsavedChangesPage(heading, busy, notice, heading = { ClassHeading(it) },
            onSave = { leaving = false; save() }, onLeave = onBack, onStay = { leaving = false })
        return
    }
    val leave = { if (editable && changed) leaving = true else onBack() }
    BackHandler(enabled = !busy, onBack = leave)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (!editable) add(ClassicRow.Line("read-only", stringResource(R.string.class_plan_read_only)))
        if (editable && changed) add(ClassicRow.Line("unsaved", stringResource(R.string.unsaved_line)))
        if (checked && problem != null) add(ClassicRow.Line("problem", stringResource(problem), error = true, live = true))
        add(ClassicRow.Heading("h-parts", stringResource(R.string.class_plan_parts)))
        // The total said first, so it is heard as parts change.
        add(ClassicRow.Line("total", stringResource(R.string.class_plan_total, plan.totalWeight), error = checked && plan.totalWeight != 100))
        if (parts.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_plan_empty), tone = ClassicRow.EMPTY))
        parts.forEach { part ->
            val conditions = rules.firstOrNull { it.part == part.id }?.conditions.orEmpty()
            add(ClassicRow.Item("p-${part.id}", stringResource(R.string.class_part_weight, part.name.ifBlank { "?" }, part.weight), listOfNotNull(
                kindWords(part.kind),
                if (part.kind == AssessmentPart.PARTICIPATION) stringResource(R.string.class_plan_most_said, outOf.ifBlank { "?" }) else null,
                if (part.kind == AssessmentPart.MARKS) releaseWords(part.release) else null,
                if (part.kind == AssessmentPart.MARKS && conditions.isNotEmpty()) pluralStringResource(R.plurals.class_plan_conditions_said, conditions.size, conditions.size) else null
            ).joinToString(". "), openWord) { open = part.id })
        }
        if (editable) add(ClassicRow.Action("add", stringResource(R.string.class_plan_part_add), enabled = edit) {
            val made = AssessmentPart(AssessmentPart.newId(), "", AssessmentPart.MARKS, 0)
            parts = parts + made; open = made.id
        })
        add(ClassicRow.Heading("h-more", stringResource(R.string.class_plan_more)))
        // An absence with a reason given (owner, 2026-12-03: their old sheets counted it as attended); each class decides.
        val ways = AssessmentPlan.EXCUSED_WAYS.map { w -> w to stringResource(when (w) {
            AssessmentPlan.EXCUSED_ATTENDED -> R.string.class_plan_excused_attended
            AssessmentPlan.EXCUSED_ABSENT -> R.string.class_plan_excused_absent
            else -> R.string.class_plan_excused_left_out
        }) }
        if (editable) add(ClassicRow.Choice("excused", stringResource(R.string.class_plan_excused), ways, excused) { if (!busy) excused = it })
        else add(ClassicRow.Line("excused", "${stringResource(R.string.class_plan_excused)}: ${ways.firstOrNull { it.first == excused }?.second.orEmpty()}"))
        // Places and grades are said in full here; only those who change them open their pages (owner, 2026-12-27).
        if (editable) add(ClassicRow.Item(PLACES, stringResource(R.string.class_places), placesWords(places, parts, others), openWord) { open = PLACES })
        else add(ClassicRow.Line(PLACES, "${stringResource(R.string.class_places)}: ${placesWords(places, parts, others)}"))
        // What completing the course takes, for its certificate (owner, 2026-12-20); any of the three, or none.
        add(ClassicRow.Heading("h-completion", stringResource(R.string.class_completion_heading)))
        add(ClassicRow.Line("completion-help", stringResource(R.string.class_completion_help)))
        val notNeeded = stringResource(R.string.class_completion_not_needed)
        val attendanceChoices = listOf("0" to notNeeded) + listOf(50, 60, 70, 75, 80, 90).map { it.toString() to stringResource(R.string.class_completion_percent, it) }
        val passChoices = listOf("0" to notNeeded) + listOf(40, 50, 60, 70, 80).map { it.toString() to stringResource(R.string.class_completion_out_of_100, it) }
        val marksParts = parts.filter { it.kind == AssessmentPart.MARKS }.map { it.id to it.name.ifBlank { "?" } }
        if (editable) {
            add(ClassicRow.Choice("completion-attendance", stringResource(R.string.class_completion_min_attendance),
                (attendanceChoices + listOfNotNull(completion.minAttendance.takeIf { it > 0 && attendanceChoices.none { c -> c.first == it.toString() } }
                    ?.let { it.toString() to stringResource(R.string.class_completion_percent, it) })),
                completion.minAttendance.toString()) { if (!busy) completion = completion.copy(minAttendance = it.toInt()) })
            if (marksParts.isNotEmpty()) add(ClassicRow.MultiChoice("completion-sit", stringResource(R.string.class_completion_must_sit), marksParts,
                completion.mustSit.toSet()) { if (!busy) completion = completion.copy(mustSit = marksParts.map { p -> p.first }.filter { id -> id in it }) })
            add(ClassicRow.Choice("completion-pass", stringResource(R.string.class_completion_pass_mark),
                (passChoices + listOfNotNull(completion.passMark.takeIf { it > 0 && passChoices.none { c -> c.first == it.toString() } }
                    ?.let { it.toString() to stringResource(R.string.class_completion_out_of_100, it) })),
                completion.passMark.toString()) { if (!busy) completion = completion.copy(passMark = it.toInt()) })
        } else {
            add(ClassicRow.Line("completion-attendance", "${stringResource(R.string.class_completion_min_attendance)}: " +
                (if (completion.minAttendance > 0) stringResource(R.string.class_completion_percent, completion.minAttendance) else notNeeded)))
            add(ClassicRow.Line("completion-sit", "${stringResource(R.string.class_completion_must_sit)}: " +
                (marksParts.filter { it.first in completion.mustSit }.joinToString(", ") { it.second }.ifBlank { notNeeded })))
            add(ClassicRow.Line("completion-pass", "${stringResource(R.string.class_completion_pass_mark)}: " +
                (if (completion.passMark > 0) stringResource(R.string.class_completion_out_of_100, completion.passMark) else notNeeded)))
        }
        val gradeWords = grades.sortedByDescending { it.from }
            .map { stringResource(R.string.class_grade_from_said, it.grade.ifBlank { "?" }, it.from) }.joinToString(", ")
            .ifBlank { stringResource(R.string.class_plan_grades_none) }
        if (editable) add(ClassicRow.Item(GRADES, stringResource(R.string.class_plan_grades), gradeWords, openWord) { open = GRADES })
        else add(ClassicRow.Line(GRADES, "${stringResource(R.string.class_plan_grades)}: $gradeWords"))
        add(ClassicRow.Action("back", stringResource(if (editable) R.string.notice_cancel else R.string.class_back), enabled = !busy, onClick = leave))
    }
    // Save stays at the top, out of the list, one step from anything (as a class's set-up).
    ClassicPage(top = {
        ClassHeading(heading)
        if (editable) Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_plan_save))
        }
    }, rows = rows, focusId = backFrom)
}

private const val GRADES = "@grades"
private const val PLACES = "@places"

/** "3 places. In order of totals. First place from 90, Second place from 80. Equal totals: a lucky draw. Not on report cards." */
@Composable
private fun placesWords(r: PlacesRule, parts: List<AssessmentPart>, others: List<SchoolClass>): String {
    if (r.count <= 0) return stringResource(R.string.class_places_none)
    return listOfNotNull(
        pluralStringResource(R.plurals.class_places_count, r.count, r.count),
        stringResource(wayName(r.way)),
        lowestWords(r),
        if (r.tiesMatter) stringResource(R.string.class_places_ties_said, tieWords(r, parts)) else null,
        others.filter { it.id in r.rankedWith }.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_places_with_said, it) },
        stringResource(if (r.onReport) R.string.class_places_on_report_said else R.string.class_places_off_report_said)
    ).joinToString(". ")
}

/** "First place from 90, Second place from 80", or null when no place has a lowest total. */
@Composable
internal fun lowestWords(r: PlacesRule): String? = (1..r.count).filter { r.lowest(it) > 0 }
    .map { stringResource(R.string.class_places_from_said, placeWord(it), r.lowest(it)) }.joinToString(", ").ifBlank { null }

private fun wayName(way: String): Int = when (way) {
    PlacesRule.BANDS_ALL -> R.string.class_places_way_bands_all
    PlacesRule.BANDS_TOP -> R.string.class_places_way_bands_top
    else -> R.string.class_places_way_ranked
}

@Composable
private fun tieWords(r: PlacesRule, parts: List<AssessmentPart>): String = when (r.ties) {
    PlacesRule.PART -> stringResource(R.string.class_places_ties_part_named, parts.firstOrNull { it.id == r.tiePart }?.name ?: "?")
    PlacesRule.DRAW -> stringResource(R.string.class_places_ties_draw)
    else -> stringResource(R.string.class_places_ties_shared)
}

/**
 * Places (owner, 2026-12-03 and 12-16): how many, the way they are given, each place's lowest total, how equal totals
 * are settled, the classes ranked together with this one (one class divided in two is ranked as one), and whether
 * report cards say the place.
 */
@Composable
private fun PlacesPage(r: PlacesRule, parts: List<AssessmentPart>, others: List<SchoolClass>, edit: Boolean, onPlaces: (PlacesRule) -> Unit, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    Page(top = { ClassHeading(stringResource(R.string.class_places)) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DropDownChoice(stringResource(R.string.class_places_how_many), listOf("0" to stringResource(R.string.class_places_none)) +
                    (1..PlacesRule.MOST).map { it.toString() to pluralStringResource(R.plurals.class_places_count, it, it) }, r.count.toString(), edit) {
                    val n = it.toInt()
                    onPlaces(r.copy(count = n, from = r.from.take(n)))
                }
                if (r.count > 0) {
                    DropDownChoice(stringResource(R.string.class_places_way), PlacesRule.WAYS.map { it to stringResource(wayName(it)) }, r.way, edit) {
                        onPlaces(r.copy(way = it))
                    }
                    Text(stringResource(when (r.way) {
                        PlacesRule.BANDS_ALL -> R.string.class_places_way_bands_all_help
                        PlacesRule.BANDS_TOP -> R.string.class_places_way_bands_top_help
                        else -> R.string.class_places_way_ranked_help
                    }), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    for (place in 1..r.count) {
                        TextInput(r.lowest(place).takeIf { it > 0 }?.toString().orEmpty(), { v ->
                            val low = (v.filter(Char::isDigit).take(3).toIntOrNull() ?: 0).coerceAtMost(100)
                            onPlaces(r.copy(from = (1..r.count).map { if (it == place) low else r.lowest(it) }))
                        }, stringResource(R.string.class_places_from, placeWord(place)), kind = InputKind.Number, enabled = edit,
                            help = if (place == 1) stringResource(if (r.way == PlacesRule.RANKED) R.string.class_places_from_help_ranked
                                else R.string.class_places_from_help_bands) else null)
                    }
                    if (r.tiesMatter) {
                        DropDownChoice(stringResource(R.string.class_places_ties), listOf(PlacesRule.SHARED to stringResource(R.string.class_places_ties_shared),
                            PlacesRule.PART to stringResource(R.string.class_places_ties_part), PlacesRule.DRAW to stringResource(R.string.class_places_ties_draw)),
                            r.ties, edit) { onPlaces(r.copy(ties = it)) }
                        if (r.ties == PlacesRule.PART) DropDownChoice(stringResource(R.string.class_places_tie_part), parts.map { it.id to it.name.ifBlank { "?" } },
                            r.tiePart.ifEmpty { null }, edit) { onPlaces(r.copy(tiePart = it)) }
                    }
                    if (others.isNotEmpty()) {
                        MultiDropDownChoice(stringResource(R.string.class_places_with), others.map { it.id to it.name }, r.rankedWith.toSet(), enabled = edit) { picked ->
                            onPlaces(r.copy(rankedWith = others.map { it.id }.filter { it in picked }))
                        }
                        Text(stringResource(R.string.class_places_with_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (r.count > 0) CheckRow(stringResource(R.string.class_places_on_report), stringResource(R.string.class_places_on_report_help),
                r.onReport, enabled = edit) { onPlaces(r.copy(onReport = it)) }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
    }
}

/** One part of the result: its name, what it is worked out from, its points, and what belongs to its kind. */
@Composable
private fun PartPage(parts: List<AssessmentPart>, i: Int, rules: List<SitRule>, outOf: String, edit: Boolean, editable: Boolean,
                     onParts: (List<AssessmentPart>) -> Unit, onRules: (List<SitRule>) -> Unit, onOutOf: (String) -> Unit,
                     onRemove: () -> Unit, onDone: () -> Unit) {
    val part = parts[i]
    fun set(p: AssessmentPart) = onParts(parts.toMutableList().also { it[i] = p })
    BackHandler(onBack = onDone)
    // For a teacher, or anyone who cannot change it: the part told as information, not a form of switched-off fields
    // (owner, 2026-12-27).
    if (!editable) {
        val conditions = rules.firstOrNull { it.part == part.id }?.conditions.orEmpty()
        val names = mapOf(SitCondition.ATTENDANCE to stringResource(R.string.class_part_attendance)) + parts.associate { it.id to it.name.ifBlank { "?" } }
        ClassicPage(top = { ClassHeading(part.name.ifBlank { "?" }) }, rows = buildList {
            add(ClassicRow.Line("kind", "${stringResource(R.string.class_plan_part_kind)}: ${kindWords(part.kind)}"))
            add(ClassicRow.Line("weight", stringResource(R.string.class_part_weight, part.name.ifBlank { "?" }, part.weight)))
            if (part.kind == AssessmentPart.PARTICIPATION) add(ClassicRow.Line("out-of", stringResource(R.string.class_plan_most_said, outOf.ifBlank { "?" })))
            if (part.kind == AssessmentPart.MARKS) {
                add(ClassicRow.Line("release", "${stringResource(R.string.class_plan_release)}: ${releaseWords(part.release)}"))
                add(ClassicRow.Line("sit", if (conditions.isEmpty()) stringResource(R.string.class_plan_sit_anyone)
                    else stringResource(R.string.class_plan_sit_when, part.name.ifBlank { (i + 1).toString() })))
                conditions.forEach { cond ->
                    add(ClassicRow.Line("c-${cond.source}", "${names[cond.source] ?: "?"}: ${stringResource(R.string.class_plan_rule_at_least, cond.min)}"))
                }
            }
            add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onDone))
        })
        return
    }
    Page(top = { ClassHeading(part.name.ifBlank { stringResource(R.string.class_plan_part_new) }) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(part.name, { v -> set(part.copy(name = v)) }, stringResource(R.string.class_plan_part_name_one), kind = InputKind.Words, enabled = edit)
                DropDownChoice(stringResource(R.string.class_plan_part_kind), AssessmentPart.KINDS.map { it to kindWords(it) }, part.kind, edit) { k ->
                    set(part.copy(kind = k))
                }
                TextInput(part.weight.toString().takeIf { part.weight > 0 }.orEmpty(),
                    { v -> set(part.copy(weight = v.filter { ch -> ch.isDigit() }.take(3).toIntOrNull() ?: 0)) },
                    stringResource(R.string.class_plan_part_weight), kind = InputKind.Number, enabled = edit,
                    help = stringResource(R.string.class_plan_part_weight_help))
                // The most marks for one session belongs with participation (owner, 2026-12-03: it was far below, easy to miss).
                if (part.kind == AssessmentPart.PARTICIPATION) TextInput(outOf, { v -> onOutOf(v.filter { ch -> ch.isDigit() }.take(3)) },
                    stringResource(R.string.class_plan_out_of), kind = InputKind.Number, enabled = edit, help = stringResource(R.string.class_plan_out_of_help))
            }
        }
        if (part.kind == AssessmentPart.MARKS) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // When this kind of work's marks reach the students (owner, 2026-12-02: set by those who look after the class).
                DropDownChoice(stringResource(R.string.class_plan_release), AssessmentPart.RELEASES.map { it to releaseWords(it) }, part.release, edit) { r ->
                    set(part.copy(release = r))
                }
                // Who may sit this part's tests (owner, 2026-11-17: any component, any condition, or none at all).
                val conditions = rules.firstOrNull { it.part == part.id }?.conditions.orEmpty()
                fun setConditions(list: List<SitCondition>) =
                    onRules(rules.filter { it.part != part.id } + listOfNotNull(list.takeIf { it.isNotEmpty() }?.let { SitRule(part.id, it) }))
                val sources = listOf(SitCondition.ATTENDANCE to stringResource(R.string.class_part_attendance)) +
                    parts.filter { it.id != part.id && it.kind != AssessmentPart.ATTENDANCE }.map { it.id to it.name.ifBlank { "?" } }
                Text(if (conditions.isEmpty()) stringResource(R.string.class_plan_sit_anyone)
                    else stringResource(R.string.class_plan_sit_when, part.name.ifBlank { (i + 1).toString() }),
                    style = MaterialTheme.typography.bodyLarge)
                conditions.forEachIndexed { j, cond ->
                    DropDownChoice(stringResource(R.string.class_plan_cond_source, j + 1), sources, cond.source, edit) { v ->
                        setConditions(conditions.toMutableList().also { it[j] = cond.copy(source = v) })
                    }
                    DropDownChoice(stringResource(R.string.class_plan_cond_min, j + 1),
                        (5..100 step 5).map { it.toString() to stringResource(R.string.class_plan_rule_at_least, it) }, cond.min.toString(), edit) { v ->
                        setConditions(conditions.toMutableList().also { it[j] = cond.copy(min = v.toInt()) })
                    }
                    if (editable) OutlinedButton(onClick = { setConditions(conditions.filterIndexed { k, _ -> k != j }) }, enabled = edit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.class_plan_cond_remove, j + 1))
                    }
                }
                if (editable) OutlinedButton(onClick = { setConditions(conditions + SitCondition(SitCondition.ATTENDANCE, 75)) }, enabled = edit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_plan_cond_add)) }
            }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
        if (editable) OutlinedButton(onClick = onRemove, enabled = edit, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_plan_part_remove, part.name.ifBlank { (i + 1).toString() }))
        }
    }
}

/** The grades, highest first: each with the lowest total that earns it. */
@Composable
private fun GradesPage(grades: List<GradeBand>, edit: Boolean, editable: Boolean, onGrades: (List<GradeBand>) -> Unit, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    Page(top = { ClassHeading(stringResource(R.string.class_plan_grades)) }) {
        grades.forEachIndexed { i, band ->
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(band.grade, { v -> onGrades(grades.toMutableList().also { it[i] = band.copy(grade = v.take(10)) }) },
                        stringResource(R.string.class_plan_grade, i + 1), enabled = edit)
                    TextInput(band.from.toString(), { v -> onGrades(grades.toMutableList().also { it[i] = band.copy(from = v.filter { ch -> ch.isDigit() }.take(3).toIntOrNull() ?: 0) }) },
                        stringResource(R.string.class_plan_grade_from), kind = InputKind.Number, enabled = edit)
                    if (editable && grades.size > 1) OutlinedButton(onClick = { onGrades(grades.filterIndexed { j, _ -> j != i }) }, enabled = edit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.class_plan_grade_remove, band.grade.ifBlank { (i + 1).toString() }))
                    }
                }
            }
        }
        if (editable) OutlinedButton(onClick = { onGrades(grades + GradeBand("", 0)) }, enabled = edit,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_plan_grade_add)) }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
    }
}

/** "Tests and exams", "Attendance", "Participation in sessions". */
@Composable
internal fun kindWords(kind: String): String = stringResource(when (kind) {
    AssessmentPart.ATTENDANCE -> R.string.class_kind_attendance
    AssessmentPart.PARTICIPATION -> R.string.class_kind_participation
    else -> R.string.class_kind_marks
})

/** When a part's marks reach the students, in words. */
@Composable
internal fun releaseWords(release: String): String = stringResource(when (release) {
    AssessmentPart.RELEASE_AT_ONCE -> R.string.class_release_at_once
    AssessmentPart.RELEASE_APPROVAL -> R.string.class_release_approval
    else -> R.string.class_release_teacher
})
