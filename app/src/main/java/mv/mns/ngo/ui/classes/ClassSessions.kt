package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * A class's sessions, newest first, each with how many were present; a teacher adds one and marks who came and, for
 * each one present, the participation mark of the day.
 */
@Composable
internal fun SessionsArea(orgId: String, c: SchoolClass, sessions: List<ClassSession>?, keeps: Boolean, actor: Actor, source: ClassesSource,
                          onBack: () -> Unit) {
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val session = if (open == NEW) null else sessions?.firstOrNull { it.id == open }
    if (open != null && (open == NEW || session != null)) {
        val close = { returnTo = session?.let { "s-${it.id}" } ?: "add"; open = null; notice = null }
        SessionPage(c, session, keeps, busy, notice,
            onSave = { s ->
                busy = true; notice = null
                scope.launch {
                    when (val r = source.saveSession(orgId, c, s, actor)) {
                        ActionResult.Done -> { returnTo = "s-${s.id}"; open = null; notice = Notice(R.string.class_session_saved, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onRemove = session?.takeIf { keeps }?.let { s -> {
                busy = true; notice = null
                scope.launch {
                    when (val r = source.removeSession(orgId, c, s, actor)) {
                        ActionResult.Done -> { returnTo = "add"; open = null; notice = Notice(R.string.class_session_removed, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            } },
            onBack = close)
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (keeps && !c.finished) add(ClassicRow.Action("add", stringResource(R.string.class_session_add), ClassicRow.FILLED) { open = NEW; notice = null })
        when {
            sessions == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true))
            sessions.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.class_sessions_none)))
        }
        sessions.orEmpty().sortedByDescending { it.date }.forEach { s ->
            add(ClassicRow.Item("s-${s.id}", listOfNotNull(Dates.shown(s.date), s.topic.ifBlank { null }).joinToString(", "),
                stringResource(R.string.class_session_present, s.present.count { k -> c.students.any { it.key == k } }, c.students.size), openWord) {
                open = s.id; notice = null
            })
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_sessions_heading, c.name)) }, rows = rows, focusId = returnTo)
}

private const val NEW = "@new"

/** One session: its day and topic, then each student with Present, and the participation mark for those present. */
@Composable
private fun SessionPage(c: SchoolClass, existing: ClassSession?, keeps: Boolean, busy: Boolean, notice: Notice?, onSave: (ClassSession) -> Unit,
                        onRemove: (() -> Unit)?, onBack: () -> Unit) {
    var date by rememberSaveable { mutableStateOf(existing?.date ?: Conditions.today()) }
    var topic by rememberSaveable { mutableStateOf(existing?.topic.orEmpty()) }
    var present by remember { mutableStateOf(existing?.present ?: emptySet()) }
    var marks by remember { mutableStateOf(existing?.participation ?: emptyMap()) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val edit = keeps && !busy
    BackHandler(enabled = !busy, onBack = onBack)
    val participation = c.plan.parts.any { it.kind == mv.mns.ngo.data.AssessmentPart.PARTICIPATION }
    val outOf = c.plan.participationOutOf
    Page(top = { ClassHeading(stringResource(if (existing == null) R.string.class_session_add else R.string.class_session_heading)) }) {
        Section {
            DateChoice(stringResource(R.string.class_session_date), date, enabled = edit) { picked -> picked?.let { date = it } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp)) {
                TextInput(topic, { topic = it }, stringResource(R.string.class_session_topic), enabled = edit)
            }
        }
        // Who came, said as it changes; everyone at once, then each by name.
        SectionTitle(stringResource(R.string.class_session_who))
        StatusText(stringResource(R.string.class_session_present, present.count { k -> c.students.any { it.key == k } }, c.students.size), isError = false)
        if (keeps) OutlinedButton(onClick = { present = c.students.map { it.key }.toSet() }, enabled = edit,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_session_all_present)) }
        if (c.students.isEmpty()) Text(stringResource(R.string.class_students_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(4.dp))
        c.students.forEach { p ->
            Section {
                CheckRow(p.name, stringResource(R.string.class_session_present_word), p.key in present, edit) { on ->
                    present = if (on) present + p.key else present - p.key
                }
                if (participation && p.key in present) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropDownChoice(stringResource(R.string.class_session_participation, p.name), listOf("" to stringResource(R.string.class_not_marked)) +
                        (0..outOf).map { it.toString() to stringResource(R.string.class_mark_out_of, it.toString(), outOf.toString()) },
                        marks[p.key]?.toString().orEmpty(), edit) { v ->
                        marks = if (v.isEmpty()) marks - p.key else marks + (p.key to v.toInt())
                    }
                }
            }
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        if (keeps) Button(onClick = {
            onSave(ClassSession(existing?.id ?: ClassSession.newId(), date, topic.trim(), present,
                marks.filterKeys { it in present }))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_save)) }
        if (onRemove != null) {
            if (!confirming) OutlinedButton(onClick = { confirming = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.class_session_remove))
            } else {
                StatusText(stringResource(R.string.class_session_remove_ask), isError = false)
                Button(onClick = { confirming = false; onRemove() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.class_remove_yes))
                }
                OutlinedButton(onClick = { confirming = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.notice_remove_no))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (keeps) R.string.notice_cancel else R.string.class_back))
        }
    }
}

/**
 * The students: each with their attendance and, when a part has a rule, whether they may sit it now, so a teacher
 * sees who to warn before a test.
 */
@Composable
internal fun StudentsPage(c: SchoolClass, sessions: List<ClassSession>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val rows = buildList {
        if (c.students.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_students_none)))
        c.students.sortedBy { it.name.lowercase() }.forEach { p ->
            val attended = sessions.count { p.key in it.present }
            val about = listOfNotNull(
                if (sessions.isEmpty()) stringResource(R.string.class_no_sessions_yet)
                else stringResource(R.string.class_attendance_said, ClassResults.percent(attended * 100.0 / sessions.size), attended, sessions.size),
                if (p.email == null) stringResource(R.string.class_student_no_app) else null
            )
            // Below a rule, or close to it: said, and shown as a warning.
            val warnings = c.plan.sitRules.mapNotNull { rule ->
                val part = c.plan.parts.firstOrNull { it.id == rule.part } ?: return@mapNotNull null
                val st = ClassResults.standing(c.plan, rule.part, p.key, sessions) ?: return@mapNotNull null
                when {
                    !st.meets -> stringResource(R.string.class_rule_below, part.name, rule.minAttendance)
                    ClassResults.warns(st) -> stringResource(R.string.class_rule_close, part.name, rule.minAttendance)
                    else -> null
                }
            }
            add(ClassicRow.Line("p-${p.key}", p.name + ". " + (about + warnings).joinToString(" "),
                tone = if (warnings.isNotEmpty()) ClassicRow.WARN else ClassicRow.PLAIN))
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(pluralStringResource(R.plurals.class_students_open, c.students.size, c.students.size)) }, rows = rows)
}
