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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.GradeBand
import mv.mns.ngo.data.PlanInput
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.SitCondition
import mv.mns.ngo.data.SitRule
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * A class's assessment plan (owner, 2026-11-17: decided by the education committee, and changed when it decides):
 * the parts of the result and their weights, how much a session's participation mark can be, the attendance needed
 * to sit each part's tests, and the grades. Those who manage classes change it; teachers read it.
 */
@Composable
internal fun PlanPage(c: SchoolClass, editable: Boolean, busy: Boolean, notice: Notice?, onSave: (AssessmentPlan) -> Unit, onBack: () -> Unit) {
    var parts by remember(c.id) { mutableStateOf(c.plan.parts) }
    var outOf by rememberSaveable(c.id) { mutableStateOf(c.plan.participationOutOf.toString()) }
    var rules by remember(c.id) { mutableStateOf(c.plan.sitRules) }
    var grades by remember(c.id) { mutableStateOf(c.plan.grades.sortedByDescending { it.from }) }
    var excused by rememberSaveable(c.id) { mutableStateOf(c.plan.excused) }
    var checked by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onBack)
    val plan = AssessmentPlan(parts, outOf.toIntOrNull() ?: 0, rules.filter { r -> parts.any { it.id == r.part } }, grades, excused)
    val problem = PlanInput.problem(plan)
    val edit = editable && !busy
    Page(top = { ClassHeading(stringResource(R.string.class_plan_heading, c.name)) }) {
        if (!editable) Text(stringResource(R.string.class_plan_read_only), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        // The parts and their weights, said together so the total is heard as it changes.
        SectionTitle(stringResource(R.string.class_plan_parts))
        StatusText(stringResource(R.string.class_plan_total, plan.totalWeight), isError = checked && plan.totalWeight != 100, live = false)
        parts.forEachIndexed { i, part ->
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(part.name, { v -> parts = parts.toMutableList().also { it[i] = part.copy(name = v) } },
                        stringResource(R.string.class_plan_part_name, i + 1), kind = InputKind.Words, enabled = edit)
                    DropDownChoice(stringResource(R.string.class_plan_part_kind), AssessmentPart.KINDS.map { it to kindWords(it) }, part.kind, edit) { k ->
                        parts = parts.toMutableList().also { it[i] = part.copy(kind = k) }
                    }
                    TextInput(part.weight.toString().takeIf { part.weight > 0 }.orEmpty(),
                        { v -> parts = parts.toMutableList().also { it[i] = part.copy(weight = v.filter { ch -> ch.isDigit() }.take(3).toIntOrNull() ?: 0) } },
                        stringResource(R.string.class_plan_part_weight), kind = InputKind.Number, enabled = edit)
                    if (part.kind == AssessmentPart.MARKS) {
                        // When this kind of work's marks reach the students (owner, 2026-12-02: set by those who look after the class).
                        DropDownChoice(stringResource(R.string.class_plan_release), AssessmentPart.RELEASES.map { it to releaseWords(it) }, part.release, edit) { r ->
                            parts = parts.toMutableList().also { it[i] = part.copy(release = r) }
                        }
                        // Who may sit this part's tests (owner, 2026-11-17: any component, any condition, or none at all).
                        val conditions = rules.firstOrNull { it.part == part.id }?.conditions.orEmpty()
                        fun setConditions(list: List<SitCondition>) {
                            rules = rules.filter { it.part != part.id } + listOfNotNull(list.takeIf { it.isNotEmpty() }?.let { SitRule(part.id, it) })
                        }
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
                    if (editable) OutlinedButton(onClick = {
                        parts = parts.filterIndexed { j, _ -> j != i }
                        // Its own rule goes with it, and so do conditions on it in other parts' rules.
                        rules = rules.filter { it.part != part.id }.map { r -> r.copy(conditions = r.conditions.filter { it.source != part.id }) }
                            .filter { it.conditions.isNotEmpty() }
                    },
                        enabled = edit, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.class_plan_part_remove, part.name.ifBlank { (i + 1).toString() }))
                    }
                }
            }
        }
        if (editable) OutlinedButton(onClick = { parts = parts + AssessmentPart(AssessmentPart.newId(), "", AssessmentPart.MARKS, 0) }, enabled = edit,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_plan_part_add)) }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(outOf, { outOf = it.filter { ch -> ch.isDigit() }.take(3) }, stringResource(R.string.class_plan_out_of), kind = InputKind.Number,
                    enabled = edit, help = stringResource(R.string.class_plan_out_of_help))
            }
        }
        // An absence with a reason given (owner, 2026-12-03: their old sheets counted it as attended); each class decides.
        Section {
            Column(Modifier.padding(16.dp)) {
                DropDownChoice(stringResource(R.string.class_plan_excused), mv.mns.ngo.data.AssessmentPlan.EXCUSED_WAYS.map { w ->
                    w to stringResource(when (w) {
                        mv.mns.ngo.data.AssessmentPlan.EXCUSED_ATTENDED -> R.string.class_plan_excused_attended
                        mv.mns.ngo.data.AssessmentPlan.EXCUSED_ABSENT -> R.string.class_plan_excused_absent
                        else -> R.string.class_plan_excused_left_out
                    })
                }, excused, edit) { excused = it }
            }
        }
        // The grades, highest first: each with the lowest total that earns it.
        SectionTitle(stringResource(R.string.class_plan_grades))
        grades.forEachIndexed { i, band ->
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(band.grade, { v -> grades = grades.toMutableList().also { it[i] = band.copy(grade = v.take(10)) } },
                        stringResource(R.string.class_plan_grade, i + 1), enabled = edit)
                    TextInput(band.from.toString(), { v -> grades = grades.toMutableList().also { it[i] = band.copy(from = v.filter { ch -> ch.isDigit() }.take(3).toIntOrNull() ?: 0) } },
                        stringResource(R.string.class_plan_grade_from), kind = InputKind.Number, enabled = edit)
                    if (editable && grades.size > 1) OutlinedButton(onClick = { grades = grades.filterIndexed { j, _ -> j != i } }, enabled = edit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.class_plan_grade_remove, band.grade.ifBlank { (i + 1).toString() }))
                    }
                }
            }
        }
        if (editable) OutlinedButton(onClick = { grades = grades + GradeBand("", 0) }, enabled = edit,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_plan_grade_add)) }
        if (checked && problem != null) StatusText(stringResource(problem), isError = true)
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        if (editable) Button(onClick = {
            checked = true
            if (problem == null) onSave(plan.copy(grades = plan.grades.sortedByDescending { it.from }))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_plan_save)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (editable) R.string.notice_cancel else R.string.class_back))
        }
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
