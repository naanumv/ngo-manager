package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/*
 * Classes (owner, 2026-11-17): the list of classes this person teaches, learns in, or (managing or viewing classes)
 * every class; a class's own page; and, for those who manage classes, its set-up. Teachers see and keep everything in
 * their classes; a student only ever sees their own page ([MyClassPage]).
 */

@Composable
internal fun ClassHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** What this person is in a class: one who manages classes, its teacher, one who may only view, or its student. */
internal enum class ClassRole { MANAGER, TEACHER, VIEWER, STUDENT }

internal fun roleIn(c: SchoolClass, m: Membership, email: String): ClassRole? = when {
    m.can(Permission.ManageClasses.id) -> ClassRole.MANAGER
    email in c.teacherEmails -> ClassRole.TEACHER
    m.can(Permission.ViewClasses.id) -> ClassRole.VIEWER
    email in c.studentEmails -> ClassRole.STUDENT
    else -> null
}

@Composable
fun ClassesArea(membership: Membership, actor: Actor, onBack: () -> Unit, source: ClassesSource = ClassesSource()) {
    val orgId = membership.orgId
    val manages = membership.can(Permission.ManageClasses.id)
    val seesAll = membership.can(Permission.ViewClasses.id)
    var classes by remember(orgId) { mutableStateOf<List<SchoolClass>?>(null) }
    var failed by remember(orgId) { mutableStateOf(false) }
    LaunchedEffect(orgId, seesAll) {
        (if (seesAll) source.watchAll(orgId) else source.watchMine(orgId, actor.email))
            .collect { a -> a.onSuccess { classes = it; failed = false }.onFailure { failed = true } }
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Starting names for a new class's plan, in the app's language.
    val partNames = mapOf(
        AssessmentPart.ATTENDANCE to stringResource(R.string.class_part_attendance),
        AssessmentPlan.TESTS_NAME to stringResource(R.string.class_part_tests),
        AssessmentPart.PARTICIPATION to stringResource(R.string.class_part_participation),
        AssessmentPlan.FINAL_NAME to stringResource(R.string.class_part_final))

    if (adding && manages) {
        ClassSetupArea(membership, null, busy, notice, onSave = { c ->
            busy = true; notice = null
            scope.launch {
                val made = c.copy(plan = AssessmentPlan.starting { partNames[it] ?: it })
                when (val r = source.save(orgId, made, true, actor)) {
                    ActionResult.Done -> { adding = false; open = made.id; notice = Notice(R.string.class_saved, isError = false) }
                    is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                }
                busy = false
            }
        }, onCancel = { adding = false; notice = null })
        return
    }
    val shown = classes?.firstOrNull { it.id == open }
    if (open != null && shown != null) {
        val role = roleIn(shown, membership, actor.email)
        val back = { returnTo = "c-${shown.id}"; open = null; notice = null }
        if (role == null) {
            LaunchedEffect(Unit) { back() }
        } else {
            androidx.compose.runtime.key(shown.id) {
                ClassArea(membership, shown, role, actor, source, notice, onNotice = { notice = it }, onBack = back)
            }
        }
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val running = classes.orEmpty().filter { !it.finished }
    val finished = classes.orEmpty().filter { it.finished }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (manages) add(ClassicRow.Action("add", stringResource(R.string.class_add), ClassicRow.FILLED) { adding = true; notice = null })
        when {
            classes == null && failed -> add(ClassicRow.Line("failed", stringResource(R.string.classes_failed), error = true))
            classes == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true))
            classes.orEmpty().isEmpty() -> add(ClassicRow.Line("none", stringResource(if (manages) R.string.classes_none_manager else R.string.classes_none)))
        }
        running.forEach { c -> add(ClassicRow.Item("c-${c.id}", c.name, classWords(c, actor.email), openWord) { open = c.id; notice = null }) }
        if (finished.isNotEmpty()) {
            add(ClassicRow.Heading("h-finished", pluralStringResource(R.plurals.classes_finished, finished.size, finished.size)))
            finished.forEach { c -> add(ClassicRow.Item("c-${c.id}", c.name, classWords(c, actor.email), openWord) { open = c.id; notice = null }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notices_back_home), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.classes_heading)) }, rows = rows, focusId = returnTo)
}

/** "You teach. Teachers: Aishath. 12 students. Saturdays, 8 pm." */
@Composable
private fun classWords(c: SchoolClass, email: String): String = listOfNotNull(
    when {
        email in c.teacherEmails -> stringResource(R.string.class_you_teach)
        email in c.studentEmails -> stringResource(R.string.class_you_learn)
        else -> null
    },
    c.teachers.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_teachers_said, it) },
    pluralStringResource(R.plurals.class_students_count, c.students.size, c.students.size),
    c.schedule.ifBlank { null },
    if (c.finished) stringResource(R.string.class_finished_said) else null
).joinToString(" ")

/** One class, as this person may see it: its page for teachers and those who manage or view classes; one's own page for a student. */
@Composable
private fun ClassArea(membership: Membership, c: SchoolClass, role: ClassRole, actor: Actor, source: ClassesSource, notice: Notice?,
                      onNotice: (Notice?) -> Unit, onBack: () -> Unit) {
    if (role == ClassRole.STUDENT) {
        MyClassPage(membership.orgId, c, actor, source, onBack)
        return
    }
    val orgId = membership.orgId
    val keeps = role == ClassRole.MANAGER || role == ClassRole.TEACHER
    var sessions by remember(c.id) { mutableStateOf<List<mv.mns.ngo.data.ClassSession>?>(null) }
    var tests by remember(c.id) { mutableStateOf<List<mv.mns.ngo.data.ClassTest>?>(null) }
    LaunchedEffect(c.id) { source.watchSessions(orgId, c.id).collect { a -> a.getOrNull()?.let { sessions = it } } }
    // Those who only view classes see released tests, unless the class lets them see all.
    val releasedOnly = role == ClassRole.VIEWER && !c.viewersSeeAll
    LaunchedEffect(c.id, releasedOnly) { source.watchTests(orgId, c.id, releasedOnly).collect { a -> a.getOrNull()?.let { tests = it } } }
    var page by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val leave: () -> Unit = { backFrom = page; page = null; onNotice(null) }
    when (page) {
        PAGE_SETUP -> {
            ClassSetupArea(membership, c, busy, notice, onSave = { changed ->
                busy = true; onNotice(null)
                scope.launch {
                    when (val r = source.save(orgId, changed, false, actor)) {
                        ActionResult.Done -> { backFrom = PAGE_SETUP; page = null; onNotice(Notice(R.string.class_saved, isError = false)) }
                        is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                    }
                    busy = false
                }
            }, onCancel = leave)
            return
        }
        PAGE_PLAN -> {
            PlanPage(c, editable = role == ClassRole.MANAGER, busy = busy, notice = notice, onSave = { plan ->
                busy = true; onNotice(null)
                scope.launch {
                    when (val r = source.save(orgId, c.copy(plan = plan), false, actor)) {
                        ActionResult.Done -> { backFrom = PAGE_PLAN; page = null; onNotice(Notice(R.string.class_plan_saved, isError = false)) }
                        is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                    }
                    busy = false
                }
            }, onBack = leave)
            return
        }
        PAGE_SESSIONS -> { SessionsArea(orgId, c, sessions, keeps, actor, source, onBack = leave); return }
        PAGE_TESTS -> { TestsArea(orgId, c, sessions.orEmpty(), tests, keeps, actor, source, onBack = leave); return }
        PAGE_RESULTS -> { ResultsArea(orgId, c, role, sessions.orEmpty(), tests.orEmpty(), actor, source, onBack = leave); return }
        PAGE_STUDENTS -> { StudentsPage(c, sessions.orEmpty(), onBack = leave); return }
    }
    BackHandler(onBack = onBack)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("about", listOfNotNull(
            c.about.ifBlank { null },
            c.teachers.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_teachers_said, it) },
            c.schedule.ifBlank { null },
            listOfNotNull(c.startsOn.ifBlank { null }?.let { Dates.shown(it) }, c.endsOn.ifBlank { null }?.let { Dates.shown(it) })
                .joinToString(" – ").ifBlank { null },
            if (c.finished) stringResource(R.string.class_finished_said) else null
        ).joinToString(" ").ifBlank { stringResource(R.string.class_no_details) }))
        add(ClassicRow.Action(PAGE_SESSIONS, pluralStringResource(R.plurals.class_sessions_open, sessions?.size ?: 0, sessions?.size ?: 0),
            ClassicRow.FILLED) { page = PAGE_SESSIONS; onNotice(null) })
        add(ClassicRow.Action(PAGE_TESTS, pluralStringResource(R.plurals.class_tests_open, tests?.size ?: 0, tests?.size ?: 0)) {
            page = PAGE_TESTS; onNotice(null)
        })
        add(ClassicRow.Action(PAGE_RESULTS, stringResource(R.string.class_results_open)) { page = PAGE_RESULTS; onNotice(null) })
        add(ClassicRow.Action(PAGE_STUDENTS, pluralStringResource(R.plurals.class_students_open, c.students.size, c.students.size)) {
            page = PAGE_STUDENTS; onNotice(null)
        })
        add(ClassicRow.Action(PAGE_PLAN, stringResource(R.string.class_plan_open)) { page = PAGE_PLAN; onNotice(null) })
        if (role == ClassRole.MANAGER) add(ClassicRow.Action(PAGE_SETUP, stringResource(R.string.class_change)) { page = PAGE_SETUP; onNotice(null) })
        add(ClassicRow.Action("back", stringResource(R.string.classes_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(c.name) }, rows = rows, focusId = backFrom)
}

private const val PAGE_SETUP = "setup"
private const val PAGE_PLAN = "plan"
private const val PAGE_SESSIONS = "sessions"
private const val PAGE_TESTS = "tests"
private const val PAGE_RESULTS = "results"
private const val PAGE_STUDENTS = "students"

/**
 * A class added or changed, with who can be chosen as its teachers and students: members from the register (those
 * who use the app with their email), people with access, and students from outside by name.
 */
@Composable
private fun ClassSetupArea(membership: Membership, existing: SchoolClass?, busy: Boolean, notice: Notice?, onSave: (SchoolClass) -> Unit,
                           onCancel: () -> Unit) {
    val orgId = membership.orgId
    val canList = membership.can(Permission.ListPeople.id)
    val canSeeAccess = membership.can(Permission.ViewAccess.id) || membership.can(Permission.ManageAccess.id)
    var register by remember(orgId) { mutableStateOf<List<Person>>(emptyList()) }
    var everyone by remember(orgId) { mutableStateOf<List<AccessEntry>>(emptyList()) }
    var links by remember(orgId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(orgId) { if (canList) PeopleSource().watchList(orgId).collect { a -> a.getOrNull()?.let { register = it } } }
    LaunchedEffect(orgId) { if (canSeeAccess) AccessSource().watchList(orgId).collect { a -> a.getOrNull()?.let { everyone = it } } }
    LaunchedEffect(orgId) { if (canSeeAccess) PeopleSource().watchLinks(orgId).collect { a -> a.getOrNull()?.let { links = it } } }
    val emailOf = links.entries.associate { (email, member) -> member to email }
    val candidates = (register.filter { it.current }.map { p -> ClassPerson(ClassPerson.keyFor(p.id, null, p.name), p.name, p.id, emailOf[p.id]) } +
        everyone.filter { it.active && it.email !in emailOf.values }.map { e -> ClassPerson(ClassPerson.keyFor(null, e.email, e.email), e.email, null, e.email) })
        .sortedBy { it.name.lowercase() }
    ClassSetupPage(existing, candidates, busy, notice, onSave, onCancel)
}

@Composable
internal fun ClassSetupPage(existing: SchoolClass?, candidates: List<ClassPerson>, busy: Boolean, notice: Notice?, onSave: (SchoolClass) -> Unit,
                            onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var about by rememberSaveable { mutableStateOf(existing?.about.orEmpty()) }
    var startsOn by rememberSaveable { mutableStateOf(existing?.startsOn ?: Conditions.today()) }
    var endsOn by rememberSaveable { mutableStateOf(existing?.endsOn.orEmpty()) }
    var schedule by rememberSaveable { mutableStateOf(existing?.schedule.orEmpty()) }
    var teachers by remember { mutableStateOf(existing?.teachers.orEmpty()) }
    var students by remember { mutableStateOf(existing?.students.orEmpty()) }
    var outsideName by rememberSaveable { mutableStateOf("") }
    var seeAttendance by rememberSaveable { mutableStateOf(existing?.studentsSeeAttendance ?: true) }
    var viewersSeeAll by rememberSaveable { mutableStateOf(existing?.viewersSeeAll ?: true) }
    var approval by rememberSaveable { mutableStateOf(existing?.reportsNeedApproval ?: false) }
    var finished by rememberSaveable { mutableStateOf(existing?.finished ?: false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onCancel)
    // Those already chosen stay choosable even when the lists cannot be read (someone added before).
    val pool = (candidates + teachers + students).distinctBy { it.key }
    val options = pool.filter { it.key.startsWith("n:").not() }.map { p -> p.key to (p.email?.takeIf { it != p.name }?.let { "${p.name}, $it" } ?: p.name) }
    val nameProblem = if (name.isBlank()) R.string.class_error_name else null
    val teacherProblem = if (teachers.none { it.email != null }) R.string.class_error_teacher else null
    Page(top = { ClassHeading(stringResource(if (existing == null) R.string.class_add else R.string.class_change)) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.class_name), kind = InputKind.Words, enabled = !busy,
                    help = stringResource(R.string.class_name_help), error = if (checked) nameProblem?.let { stringResource(it) } else null)
                TextInput(about, { about = it }, stringResource(R.string.class_about), kind = InputKind.Lines, enabled = !busy)
                TextInput(schedule, { schedule = it }, stringResource(R.string.class_schedule), enabled = !busy,
                    help = stringResource(R.string.class_schedule_help))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.class_starts), startsOn.ifEmpty { null }, enabled = !busy) { startsOn = it.orEmpty() }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.class_ends), endsOn.ifEmpty { null }, enabled = !busy) { endsOn = it.orEmpty() }
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MultiDropDownChoice(stringResource(R.string.class_teachers), options.filter { (k, _) -> pool.first { it.key == k }.email != null },
                    teachers.map { it.key }.toSet(), enabled = !busy) { picked -> teachers = pool.filter { it.key in picked } }
                Text(stringResource(R.string.class_teachers_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (checked && teacherProblem != null) StatusText(stringResource(teacherProblem), isError = true)
                MultiDropDownChoice(stringResource(R.string.class_students), options, students.filter { !it.key.startsWith("n:") }.map { it.key }.toSet(),
                    enabled = !busy) { picked -> students = students.filter { it.key.startsWith("n:") } + pool.filter { it.key in picked && !it.key.startsWith("n:") } }
                Text(stringResource(R.string.class_students_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Students from outside, by name: kept in the class's record, without the app.
                TextInput(outsideName, { outsideName = it }, stringResource(R.string.class_outside_name), kind = InputKind.Words, enabled = !busy)
                OutlinedButton(onClick = {
                    val n = outsideName.trim()
                    val key = ClassPerson.keyFor(null, null, n)
                    if (n.isNotEmpty() && students.none { it.key == key }) students = students + ClassPerson(key, n)
                    outsideName = ""
                }, enabled = !busy && outsideName.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.class_outside_add))
                }
                students.filter { it.key.startsWith("n:") }.forEach { p ->
                    OutlinedButton(onClick = { students = students.filter { it.key != p.key } }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_outside_remove, p.name)) }
                }
                StatusText(pluralStringResource(R.plurals.class_students_count, students.size, students.size), isError = false)
            }
        }
        Section {
            CheckRow(stringResource(R.string.class_see_attendance), stringResource(R.string.class_see_attendance_help), seeAttendance, !busy) { seeAttendance = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.class_viewers_see_all), stringResource(R.string.class_viewers_see_all_help), viewersSeeAll, !busy) { viewersSeeAll = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.class_reports_approval), stringResource(R.string.class_reports_approval_help), approval, !busy) { approval = it }
            if (existing != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.class_finished), stringResource(R.string.class_finished_help), finished, !busy) { finished = it }
            }
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = {
            checked = true
            if (nameProblem == null && teacherProblem == null) {
                onSave((existing ?: SchoolClass(SchoolClass.newId(), "")).copy(name = name.trim(), about = about.trim(), startsOn = startsOn,
                    endsOn = endsOn, schedule = schedule.trim(), teachers = teachers, students = students, studentsSeeAttendance = seeAttendance,
                    viewersSeeAll = viewersSeeAll, reportsNeedApproval = approval, finished = finished))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.class_add_now else R.string.notice_save))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.notice_cancel))
        }
    }
}
