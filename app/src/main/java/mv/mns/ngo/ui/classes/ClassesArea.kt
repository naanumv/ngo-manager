package mv.mns.ngo.ui.classes

import mv.mns.ngo.ui.forWords
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import kotlinx.coroutines.sync.withLock
import mv.mns.ngo.R
import mv.mns.ngo.data.ClassCalendar
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.TeacherAttendance
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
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
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/**
 * What this person is in a class, the most first: one who looks after it (manages classes, chosen for it, or in the
 * committee that runs it when it says so), its teacher, one who watches it, one who only marks the teachers'
 * attendance, or its student. Mirrors the database rules.
 */
internal enum class ClassRole { MANAGER, TEACHER, VIEWER, MARKER, EXAMINER, STUDENT }

internal fun roleIn(c: SchoolClass, m: Membership, me: AccessEntry, groups: List<Group>): ClassRole {
    val committee = groups.firstOrNull { it.id == c.runBy }
    return when {
        m.can(Permission.ManageClasses.id) || me.email in c.keepers || (c.committeeKeeps && committee?.includes(me) == true) -> ClassRole.MANAGER
        me.email in c.teacherEmails -> ClassRole.TEACHER
        m.can(Permission.ViewClasses.id) || m.can(Permission.ManageOrganisation.id) || me.email in c.monitors || (me.position != null && me.position in c.monitorPositions) ||
            committee?.let { it.includes(me) || me.email in it.monitors || (me.position != null && me.position in it.monitorPositions) } == true -> ClassRole.VIEWER
        c.teacherAttendance && me.email in c.teacherMarkers -> ClassRole.MARKER
        m.has(mv.mns.ngo.data.Feature.Recitation) && c.recitation && me.email in c.examiners -> ClassRole.EXAMINER
        // Otherwise the class could be read only through one's own view of it, as a student (the list of students
        // is not theirs to read).
        else -> ClassRole.STUDENT
    }
}

@Composable
fun ClassesArea(membership: Membership, actor: Actor, onBack: () -> Unit, source: ClassesSource = ClassesSource(),
                /** Opened from Home at a class's requests to be excused (owner, 2026-12-05): that class, on that page. */
                startExcusesOf: String? = null,
                /** Opened at one class from elsewhere (a person's page in People): Back from it leaves, to there. */
                startClass: String? = null,
                /** A link shared into the app, offered as [startClass]'s online link. */
                startLink: String? = null) {
    val orgId = membership.orgId
    val manages = membership.can(Permission.ManageClasses.id)
    // Those who run the organisation see every class, as they see every committee's work (owner, 2026-12-02).
    val seesAll = membership.can(Permission.ViewClasses.id) || membership.can(Permission.ManageOrganisation.id)
    val me = AccessEntry(actor.email, true, membership.owner, membership.permissions, position = membership.position)
    // The committees, for those that run classes: one's own classes include those of committees one is in or watches.
    var groups by remember(orgId) { mutableStateOf<List<Group>?>(null) }
    LaunchedEffect(orgId) { GroupsSource().watchList(orgId).collect { a -> a.getOrNull()?.let { groups = it } } }
    val committees = groups.orEmpty().filter { g -> g.includes(me) || me.email in g.monitors || (me.position != null && me.position in g.monitorPositions) }
        .map { it.id }
    var classes by remember(orgId) { mutableStateOf<List<SchoolClass>?>(null) }
    var failed by remember(orgId) { mutableStateOf(false) }
    LaunchedEffect(orgId, seesAll, committees) {
        (if (seesAll) source.watchAll(orgId) else source.watchMine(orgId, actor.email, membership.position, committees))
            .collect { a -> a.onSuccess { classes = it; failed = false }.onFailure { failed = true } }
    }
    // Students added by name before are made people in Students once (owner, 2026-12-03: never a bare name), and
    // member students are added there under their member record (owner, 2026-12-30), by one who manages classes, when
    // the classes are first seen; nothing about them in the classes changes.
    val classIds = classes?.map { it.id }
    LaunchedEffect(classIds) {
        val all = classes
        if (manages && all != null) {
            source.keepNamedStudents(orgId, all, actor)
            // Member students are in Students too (owner, 2026-12-30): those already in classes are added once.
            source.keepMemberStudents(orgId, all, actor)
        }
    }
    // The organisation's look and each class's report card design, live (owner, 2026-12-18: a change made on another
    // phone is seen at once), for the cards made, released and designed in every class.
    val lookSource = remember { mv.mns.ngo.data.LookSource() }
    var orgLook by remember(orgId) { mutableStateOf(mv.mns.ngo.data.OrgLook()) }
    var designs by remember(orgId) { mutableStateOf<Map<String, mv.mns.ngo.data.DocDesign>>(emptyMap()) }
    LaunchedEffect(orgId) { lookSource.watch(orgId).collect { a -> a.getOrNull()?.let { orgLook = it } } }
    LaunchedEffect(orgId) { mv.mns.ngo.data.CardDesignSource().watchAll(orgId).collect { a -> a.getOrNull()?.let { designs = it } } }
    val docs = ClassDocs(orgLook, designs, keepLook = { classId -> lookSource.keep(orgId, orgLook, actor, forClass = classId).orEmpty() },
        keptLook = { version -> lookSource.version(orgId, version) })
    androidx.compose.runtime.CompositionLocalProvider(LocalClassDocs provides docs) {
        ClassesList(membership, actor, onBack, source, startExcusesOf, startClass, startLink, groups, classes, failed, me, manages)
    }
}

/** The classes, and the one open (see [ClassesArea]). */
@Composable
private fun ClassesList(membership: Membership, actor: Actor, onBack: () -> Unit, source: ClassesSource, startExcusesOf: String?, startClass: String?,
                        startLink: String?, groups: List<Group>?, classes: List<SchoolClass>?, failed: Boolean, me: AccessEntry, manages: Boolean) {
    val orgId = membership.orgId
    var open by rememberSaveable { mutableStateOf(startExcusesOf ?: startClass) }
    // A class opened from "Needs your attention", at the page the item is about.
    var openAt by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var calendarOpen by rememberSaveable { mutableStateOf(false) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (adding && manages) {
        // A committee given "Manage classes" runs the classes its people start (owner, 2026-12-02): the one such
        // committee of theirs is chosen to begin with.
        val myClassCommittee = groups.orEmpty().filter { !it.closed && Permission.ManageClasses.id in it.permissionsOf(me) }
            .singleOrNull()?.id
        ClassSetupArea(membership, null, groups.orEmpty(), classes.orEmpty(), busy, notice, startRunBy = myClassCommittee, onSave = { made ->
            busy = true; notice = null
            scope.launch {
                when (val r = source.save(orgId, made, null, actor)) {
                    ActionResult.Done -> { adding = false; open = made.id; notice = Notice(R.string.class_saved, isError = false) }
                    is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                }
                busy = false
            }
        }, onCancel = { adding = false; notice = null })
        return
    }
    if (calendarOpen) {
        // Each class's timetable and dated work, as this person may see it: a student only what is given to them.
        val all = classes.orEmpty()
        CalendarArea(orgId, actor, all, all.filter { roleIn(it, membership, me, groups.orEmpty()) == ClassRole.STUDENT }.map { it.id }.toSet(),
            manages, onBack = { calendarOpen = false; returnTo = "calendar" }, source = source,
            onOpenClass = { id -> calendarOpen = false; open = id; returnTo = "calendar"; notice = null })
        return
    }
    val shown = classes?.firstOrNull { it.id == open }
    if (open != null && shown != null) {
        val role = roleIn(shown, membership, me, groups.orEmpty())
        mv.mns.ngo.ui.SeenHere(mv.mns.ngo.Notifications.classTopic(orgId, shown.id))
        // Opened at it from elsewhere (People, or Home's requests to be excused): Back goes straight back there.
        val back: () -> Unit = if (shown.id == startClass || shown.id == startExcusesOf) onBack
            else ({ returnTo = openAt?.let { if (it == PAGE_TODAY) "today-${shown.id}" else "a-$it-${shown.id}" } ?: "c-${shown.id}"; open = null; openAt = null; notice = null })
        androidx.compose.runtime.key(shown.id) {
            ClassArea(membership, shown, role, actor, source, notice, groups.orEmpty(), classes.orEmpty(), onNotice = { notice = it }, onBack = back,
                startPage = when { shown.id == startExcusesOf -> PAGE_EXCUSES; shown.id == startClass && startLink != null -> PAGE_LINK; else -> openAt },
                startLink = startLink.takeIf { shown.id == startClass })
        }
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val running = classes.orEmpty().filter { !it.finished }
    val finished = classes.orEmpty().filter { it.finished }
    // The next class of each one this person teaches or learns in (or, for one who only looks after them, of every
    // class running), at the top, each opening its class (owner, 2026-12-05: one connected picture).
    val mineRunning = running.filter { roleIn(it, membership, me, groups.orEmpty()).let { r -> r == ClassRole.TEACHER || r == ClassRole.STUDENT } }
        .ifEmpty { running }
    val changes = rememberChanges(orgId, mineRunning, source)
    val entries = rememberEntries(orgId)
    val (clockDay, clockNow) = rememberClock()
    val next = ClassCalendar.next(clockDay, clockNow, mineRunning, entries, changes).values.sortedWith(compareBy({ it.date }, { it.meeting.slot.from }))
    // What needs this person across the classes they keep (reviewer, 2026-12-21: role dashboards): days not marked,
    // the teachers' days, and requests to be excused, each opening where it is done. Students see their next classes.
    val kept = running.filter { c -> c.joinedInto == null && !c.finished && c.students.none { it.email == actor.email && it.leftOn.isEmpty() } &&
        roleIn(c, membership, me, groups.orEmpty()).let { it == ClassRole.MANAGER || it == ClassRole.TEACHER } }
    val attention = rememberAttention(orgId, kept, source, clockDay, entries, rememberChanges(orgId, kept, source)) { c ->
        roleIn(c, membership, me, groups.orEmpty()) == ClassRole.MANAGER
    }
    // Class managers' figures (owner, 2026-12-26): teachers and students once each, members told apart, as cards.
    val rosters = if (manages) rememberRosters(orgId, running.filter { it.joinedInto == null }, source) else emptyMap()
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp / (mv.mns.ngo.ui.Display.textScale * it.fontScale) >= 340 }
    // A student's dashboard (reviewer, 2026-12-27): each class they learn in as a card, their attendance large and
    // their released result under it; known from their own view of each class (none for anyone else).
    val mine = rememberMyRecords(orgId, running.filter { it.joinedInto == null }, actor.email, source)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (mine.isNotEmpty()) {
            add(ClassicRow.Heading("h-mine", stringResource(R.string.classes_mine_heading)))
            val cards = mine.map { entry ->
                val c = entry.first
                val rec = entry.second
                val (attended, counted) = mv.mns.ngo.data.ClassResults.attendance(c.plan, rec.second, rec.first.sessions)
                ClassicRow.Figure(c.name, if (counted == 0) "-" else mv.mns.ngo.data.ClassResults.percent(attended * 100.0 / counted),
                    listOfNotNull(
                        if (counted == 0) stringResource(R.string.class_my_none) else stringResource(R.string.class_my_attended, attended, counted),
                        rec.first.report?.grade?.ifBlank { null }?.let { stringResource(R.string.class_my_grade, it) }
                    ).joinToString(" "))
            }
            cards.chunked(if (wide) 2 else 1).forEachIndexed { i, line -> add(ClassicRow.Figures("mine-$i", line)) }
        }
        if (manages && running.isNotEmpty()) {
            val f = mv.mns.ngo.data.ClassStats.of(running, rosters)
            add(ClassicRow.Heading("h-glance", stringResource(R.string.classes_glance)))
            add(ClassicRow.Figures("glance-classes", listOf(ClassicRow.Figure(stringResource(R.string.classes_stat_classes), f.classes.toString(),
                stringResource(R.string.classes_stat_once))), main = true))
            val teachers = ClassicRow.Figure(stringResource(R.string.classes_stat_teachers), f.teachers.all.toString(),
                stringResource(R.string.classes_stat_members, f.teachers.members, f.teachers.others))
            val students = ClassicRow.Figure(stringResource(R.string.classes_stat_students), f.students.all.toString(),
                stringResource(R.string.classes_stat_members, f.students.members, f.students.others))
            if (wide) add(ClassicRow.Figures("glance-people", listOf(teachers, students)))
            else { add(ClassicRow.Figures("glance-teachers", listOf(teachers))); add(ClassicRow.Figures("glance-students", listOf(students))) }
        }
        if (attention.isNotEmpty()) {
            add(ClassicRow.Heading("h-attention", stringResource(R.string.classes_attention)))
            attention.forEach { a ->
                val text = when (a.page) {
                    PAGE_SESSIONS -> pluralStringResource(R.plurals.classes_attention_days, a.count, a.cls.name, a.count)
                    PAGE_TEACHERS -> pluralStringResource(R.plurals.classes_attention_teachers, a.count, a.cls.name, a.count)
                    else -> pluralStringResource(R.plurals.classes_attention_excuses, a.count, a.cls.name, a.count)
                }
                // In the tasks' colour, as the class page marks what waits there.
                val icon = when (a.page) { PAGE_SESSIONS -> R.drawable.ic_tool_classes; PAGE_TEACHERS -> R.drawable.ic_tool_people; else -> R.drawable.ic_tool_notices }
                add(ClassicRow.Item("a-${a.page}-${a.cls.id}", text, null, openWord, icon, mv.mns.ngo.ui.home.toolAccent("tasks")) {
                    open = a.cls.id; openAt = a.page; notice = null
                })
            }
        } else if (kept.isNotEmpty()) add(ClassicRow.Line("attention-none", stringResource(R.string.classes_attention_none), tone = ClassicRow.GOOD))
        // The teacher's day first (reviewer, 2026-12-27): a class they keep that is held today, marked in one tap.
        next.filter { n -> n.date == clockDay && kept.any { it.id == n.meeting.cls.id } }.distinctBy { it.meeting.cls.id }.forEach { n ->
            add(ClassicRow.Action("today-${n.meeting.cls.id}", stringResource(R.string.class_mark_today, n.meeting.cls.name), ClassicRow.FILLED) {
                open = n.meeting.cls.id; openAt = PAGE_TODAY; notice = null
            })
        }
        if (next.isNotEmpty()) {
            add(ClassicRow.Heading("h-next", stringResource(R.string.calendar_next_classes)))
            addAll(nextRows(next, clockDay, clockNow, showClass = true, onOpen = { n -> open = n.meeting.cls.id; returnTo = "c-${n.meeting.cls.id}"; notice = null }))
            add(ClassicRow.Heading("h-classes", stringResource(R.string.classes_heading)))
        }
        if (manages) add(ClassicRow.Action("add", stringResource(R.string.class_add), ClassicRow.FILLED) { adding = true; notice = null })
        // Open to all in classes (owner, 2026-12-03): the week's classes, tests coming up and the academic calendar.
        if (manages || classes.orEmpty().isNotEmpty()) add(ClassicRow.Action("calendar", stringResource(R.string.calendar_open)) { calendarOpen = true; notice = null })
        when {
            classes == null && failed -> add(ClassicRow.Line("failed", stringResource(R.string.classes_failed), error = true))
            classes == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            classes.orEmpty().isEmpty() -> add(ClassicRow.Line("none", stringResource(if (manages) R.string.classes_none_manager else R.string.classes_none), tone = ClassicRow.EMPTY))
        }
        running.forEach { c -> add(ClassicRow.Item("c-${c.id}", c.name, classWords(c, roleIn(c, membership, me, groups.orEmpty())), openWord) { open = c.id; notice = null }) }
        if (finished.isNotEmpty()) {
            add(ClassicRow.Heading("h-finished", pluralStringResource(R.plurals.classes_finished, finished.size, finished.size)))
            finished.forEach { c -> add(ClassicRow.Item("c-${c.id}", c.name, classWords(c, roleIn(c, membership, me, groups.orEmpty())), openWord) { open = c.id; notice = null }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notices_back_home), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.classes_heading)) }, rows = rows, focusId = returnTo)
}

/** The classes [email] learns in now, with their own record and key (a class that is not theirs says nothing). */
@Composable
private fun rememberMyRecords(orgId: String, classes: List<SchoolClass>, email: String, source: ClassesSource):
    List<Pair<SchoolClass, Pair<mv.mns.ngo.data.MyClassRecord, String>>> {
    var records by remember(orgId, email) { mutableStateOf<Map<String, Pair<mv.mns.ngo.data.MyClassRecord, String>>>(emptyMap()) }
    classes.forEach { c ->
        androidx.compose.runtime.key(c.id) {
            LaunchedEffect(c.id) {
                source.watchMyRecord(orgId, c.id, email).collect { a ->
                    val r = a.getOrNull()?.takeIf { it.second.isNotEmpty() && it.first.leftOn.isEmpty() }
                    records = if (r != null) records + (c.id to r) else records - c.id
                }
            }
        }
    }
    return classes.mapNotNull { c -> records[c.id]?.let { c to it } }
}

/** Each class's students, live, by class id (a class not read yet is left out, and its own list counts instead). */
@Composable
private fun rememberRosters(orgId: String, classes: List<SchoolClass>, source: ClassesSource): Map<String, List<mv.mns.ngo.data.ClassPerson>> {
    var rosters by remember(orgId) { mutableStateOf<Map<String, List<mv.mns.ngo.data.ClassPerson>>>(emptyMap()) }
    classes.forEach { c ->
        androidx.compose.runtime.key(c.id) {
            LaunchedEffect(c.id) { source.watchRoster(orgId, c.id).collect { a -> a.getOrNull()?.let { rosters = rosters + (c.id to it) } } }
        }
    }
    return rosters
}

/** One thing needing attention in a class: [page] where it is done, and how many. */
internal data class Attention(val cls: SchoolClass, val page: String, val count: Int)

/** Days not marked (the last 4 weeks, as the reminders), the teachers' days, and requests to be excused, for [classes]. */
@Composable
private fun rememberAttention(orgId: String, classes: List<SchoolClass>, source: ClassesSource, today: String,
                              entries: List<mv.mns.ngo.data.CalendarEntry>, changes: Map<String, List<mv.mns.ngo.data.ClassChange>>,
                              /** Whether this person looks after the class: only they answer its teachers' requests. */
                              manages: (SchoolClass) -> Boolean): List<Attention> {
    var days by remember(orgId) { mutableStateOf<Map<String, List<mv.mns.ngo.data.ClassSession>>>(emptyMap()) }
    var excuses by remember(orgId) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    classes.forEach { c ->
        androidx.compose.runtime.key(c.id) {
            LaunchedEffect(c.id) { source.watchSessions(orgId, c.id, withTeachersOnly = true).collect { a -> a.getOrNull()?.let { days = days + (c.id to it) } } }
            LaunchedEffect(c.id) {
                source.watchExcuses(orgId, c.id).collect { a ->
                    a.getOrNull()?.let { list -> excuses = excuses + (c.id to list.count { it.answerable(manages(c)) }) }
                }
            }
        }
    }
    return attentionOf(classes, days, excuses, today, entries, changes)
}

/** What [rememberAttention] says, from what was read: [days] and waiting [excuses] by class id; a class not read yet says nothing. */
internal fun attentionOf(classes: List<SchoolClass>, days: Map<String, List<mv.mns.ngo.data.ClassSession>>, excuses: Map<String, Int>, today: String,
                         entries: List<mv.mns.ngo.data.CalendarEntry>, changes: Map<String, List<mv.mns.ngo.data.ClassChange>>): List<Attention> =
    classes.flatMap { c ->
        val all = days[c.id]
        val changed = changes[c.id].orEmpty()
        listOfNotNull(
            all?.let { a -> ClassCalendar.unmarked(c, today, a.filter { !it.teachersOnly }, entries, changed).count { it < today } }
                ?.takeIf { it > 0 }?.let { Attention(c, PAGE_SESSIONS, it) },
            all?.let { a -> ClassCalendar.teachersUnmarked(c, today, a, entries, changed).count { it < today } }
                ?.takeIf { it > 0 }?.let { Attention(c, PAGE_TEACHERS, it) },
            excuses[c.id]?.takeIf { it > 0 }?.let { Attention(c, PAGE_EXCUSES, it) }
        )
    }

/** "You teach. Teachers: Aishath. 12 students. Saturdays, 8 pm." */
@Composable
private fun classWords(c: SchoolClass, role: ClassRole): String = listOfNotNull(
    when (role) {
        ClassRole.TEACHER -> stringResource(R.string.class_you_teach)
        ClassRole.STUDENT -> stringResource(R.string.class_you_learn)
        else -> null
    },
    c.teachers.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_teachers_said, it) },
    pluralStringResource(R.plurals.class_students_count, c.studentCount, c.studentCount),
    timetableWords(c)?.let { "$it." },
    if (c.finished) stringResource(R.string.class_finished_said) else null
).joinToString(" ")

/** One class, as this person may see it: its page for teachers and those who manage or view classes; one's own page for a student. */
@Composable
private fun ClassArea(membership: Membership, shown: SchoolClass, role: ClassRole, actor: Actor, source: ClassesSource, notice: Notice?,
                      groups: List<Group>, others: List<SchoolClass>, onNotice: (Notice?) -> Unit, onBack: () -> Unit, startPage: String? = null,
                      startLink: String? = null) {
    val c0 = shown
    // Signs what this person marks (owner, 2026-12-12: students see who marked them).
    val myName = LocalMyName.current
    val rules = rememberClassRules(membership.orgId, c0.id, c0.runBy)
    if (role == ClassRole.STUDENT) {
        MyClassPage(membership.orgId, c0, actor, source, onBack)
        return
    }
    val orgId = membership.orgId
    if (role == ClassRole.MARKER) {
        // Only the teachers' attendance: the sessions' days and who taught (never the students' attendance).
        var sessions by remember(c0.id) { mutableStateOf<List<mv.mns.ngo.data.ClassSession>?>(null) }
        LaunchedEffect(c0.id) { source.watchSessions(orgId, c0.id, withTeachersOnly = true).collect { a -> a.getOrNull()?.let { sessions = it } } }
        // A student of the class chosen to mark its teachers keeps their own record as a student too (review,
        // 2026-12-05: being chosen hid it): known by their own view of the class.
        var learns by remember(c0.id) { mutableStateOf(false) }
        LaunchedEffect(c0.id) { source.watchMyRecord(orgId, c0.id, actor.email).collect { a -> learns = a.isSuccess && a.getOrNull()?.second?.isNotEmpty() == true } }
        // As a student first (owner, 2026-12-12), once it is known that they learn here; null until then.
        var mine by rememberSaveable(c0.id) { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(learns) { if (learns && mine == null) mine = true }
        if (mine == true && learns) { MyClassPage(orgId, c0, actor, source, onBack = onBack, onKeep = { mine = false }); return }
        TeacherAttendanceArea(orgId, c0, sessions, actor, source, onBack = if (learns) ({ mine = true }) else onBack, onMine = if (learns) ({ mine = true }) else null)
        return
    }
    // Only in a class that memorises (owner, 2026-12-12: not in every class once the organisation has it).
    val recitationOn = membership.has(mv.mns.ngo.data.Feature.Recitation) && c0.recitation
    // How much each student has memorised, for recitation tests (teachers, keepers and guest examiners).
    var memorised by remember(c0.id) { mutableStateOf<Map<String, mv.mns.ngo.data.Memorised>>(emptyMap()) }
    LaunchedEffect(c0.id, recitationOn) {
        if (recitationOn && role != ClassRole.VIEWER) source.watchMemorised(orgId, c0.id).collect { a -> a.getOrNull()?.let { memorised = it } }
    }
    // The students, kept apart from the class's record; nothing that lists them opens before they are known.
    var roster by remember(c0.id) { mutableStateOf<List<mv.mns.ngo.data.ClassPerson>?>(null) }
    LaunchedEffect(c0.id) { source.watchRoster(orgId, c0.id).collect { a -> a.getOrNull()?.let { roster = it } } }
    val students = roster
    if (students == null) {
        BackHandler(onBack = onBack)
        ClassicPage(top = { ClassHeading(c0.name) }, rows = listOf(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT),
            ClassicRow.Action("back", stringResource(R.string.classes_back), onClick = onBack)))
        return
    }
    val c = c0.copy(students = students)
    // One who learns in this class now never keeps its students' records (owner, 2026-12-06: as one who asks for money
    // never approves it): no marking, marks, excuses or releasing, whatever else they may do; the rules hold it too.
    val learnsHere = c.students.any { it.email == actor.email && it.leftOn.isEmpty() }
    val keeps = (role == ClassRole.MANAGER || role == ClassRole.TEACHER) && !learnsHere
    // Every day kept, with those holding only the teachers' attendance (for its page); the students' days are the others.
    var allDays by remember(c.id) { mutableStateOf<List<mv.mns.ngo.data.ClassSession>?>(null) }
    var tests by remember(c.id) { mutableStateOf<List<mv.mns.ngo.data.ClassTest>?>(null) }
    LaunchedEffect(c.id) { source.watchSessions(orgId, c.id, withTeachersOnly = true).collect { a -> a.getOrNull()?.let { allDays = it } } }
    val sessions = allDays?.filter { !it.teachersOnly }
    // Those who only view classes see released tests, unless the class lets them see all.
    val releasedOnly = role == ClassRole.VIEWER && !c.viewersSeeAll
    LaunchedEffect(c.id, releasedOnly) {
        source.watchTests(orgId, c.id, releasedOnly, recitationOnly = role == ClassRole.EXAMINER).collect { a -> a.getOrNull()?.let { tests = it } }
    }
    // A guest examiner: only the recitation tests, to mark them.
    if (role == ClassRole.EXAMINER) {
        TestsArea(orgId, c, emptyList(), tests, keeps = false, actor = actor, source = source, onBack = onBack,
            recitationOn = true, examines = true, memorised = memorised)
        return
    }
    // One who learns in the class opens it as a student first (owner, 2026-12-12: their highest place in it), and goes
    // on to the teachers' and managers' page from there.
    var page by rememberSaveable(c.id) { mutableStateOf(startPage ?: if (learnsHere) PAGE_MINE else null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    // The term shown (owner, 2026-12-03): the one counted now, an earlier one, or all ("@all"); the class in it.
    var termChoice by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    val today = mv.mns.ngo.data.Conditions.today()
    val nowTerm = mv.mns.ngo.data.ClassTerms.current(c, today)
    val term = if (termChoice == ALL_TERMS) null else c.terms.firstOrNull { it.id == termChoice } ?: nowTerm
    val ct = mv.mns.ngo.data.ClassTerms.view(c, term)
    val termSessions = sessions?.let { mv.mns.ngo.data.ClassTerms.sessions(c, term, it) }
    // What each has memorised, widened by the surah and verses chosen on their days (owner, 2026-12-13: noted once, on
    // the day). Kept as soon as it is wider, by those who keep the class, so a guest examiner, who sees no days, has it too.
    val memorisedNow = if (recitationOn && sessions != null) mv.mns.ngo.data.MemorisedDays.ranges(memorised, sessions, c.students.map { it.key })
        else memorised
    LaunchedEffect(memorisedNow) {
        if (keeps && recitationOn && sessions != null && memorisedNow != memorised) source.saveMemorised(orgId, c, memorisedNow, actor)
    }
    // Each test counts for those in the class on its day (owner, 2026-12-06).
    val termTests = tests?.let { all -> mv.mns.ngo.data.ClassTerms.tests(c, term, all).map { t ->
        t.date.takeIf { it.isNotEmpty() }?.let { d -> t.copy(sitters = c.studentsOn(d).map { it.key }.toSet()) } ?: t } }
    // A class joined into this one: its students' days and marks there before the join count here too (read only).
    val (joinedSessions, joinedTests) = rememberJoinedHistory(orgId, c, others, source)
    val withJoined = termSessions?.let { it + joinedSessions.filter { s -> mv.mns.ngo.data.ClassTerms.inTerm(c, term, s.date) } }
    val testsWithJoined = termTests?.let { it + mv.mns.ngo.data.ClassTerms.tests(c, term, joinedTests) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Pages opened from the class's settings (owner, 2026-12-05: managing the class kept in one place) go back there.
    fun close(done: String?) { backFrom = done; page = if (done in SETTINGS_PAGES && role == ClassRole.MANAGER) PAGE_MANAGE else null }
    val leave: () -> Unit = { close(page); onNotice(null) }
    // A class joined into another is history (owner, 2026-12-05): no new days, links or lessons; its past days can still be
    // filled in and its tests recorded by those who keep it (owner, 2026-12-06).
    val ended = c.joinedInto != null
    val keepsNow = keeps && !ended
    // Requests to be excused (owner, 2026-12-03), for its teachers and those who look after it.
    var excuses by remember(c.id) { mutableStateOf<List<mv.mns.ngo.data.ExcuseRequest>?>(null) }
    // The teacher's own request being changed (null: a new one).
    var teacherExcuse by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(c.id, keeps) { if (keeps) source.watchExcuses(orgId, c.id).collect { a -> a.getOrNull()?.let { excuses = it } } }
    // Its days changed and the academic calendar, for its next class and its changes page.
    val changes = rememberChanges(orgId, listOf(c), source)[c.id]
    val entries = rememberEntries(orgId)
    val (clockDay, clockNow) = rememberClock()
    when (page) {
        PAGE_MANAGE -> {
            BackHandler { backFrom = PAGE_MANAGE; page = null }
            val rows = buildList {
                notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
                // Rows that open their page, each with its picture (reviewer, 2026-12-27: grouped rows, not a stack of
                // large buttons); combining into another class, which changes more, set apart below.
                val accent = mv.mns.ngo.ui.home.toolAccent("classes")
                val open = stringResource(R.string.org_open)
                add(ClassicRow.Item(PAGE_SETUP, stringResource(R.string.class_change_details), null, open, R.drawable.ic_action_edit, accent) {
                    page = PAGE_SETUP; onNotice(null) })
                add(ClassicRow.Item(PAGE_PLAN, stringResource(R.string.class_plan_open), null, open, R.drawable.ic_tool_reports, accent) {
                    page = PAGE_PLAN; onNotice(null) })
                add(ClassicRow.Item(PAGE_TERMS, if (c.terms.isEmpty()) stringResource(R.string.class_terms_set_up)
                    else pluralStringResource(R.plurals.class_terms_open, c.terms.size, c.terms.size), null, open, R.drawable.ic_tool_tasks, accent) {
                    page = PAGE_TERMS; onNotice(null) })
                add(ClassicRow.Item(PAGE_CARD_DESIGN, stringResource(R.string.class_card_design_open,
                    mv.mns.ngo.ui.documents.layoutWords(LocalClassDocs.current.designOf(c.id).layout)), null, open, R.drawable.ic_tool_policies, accent) {
                    page = PAGE_CARD_DESIGN; onNotice(null) })
                if (membership.can(Permission.ManageClasses.id) && c.joinedInto == null && !c.finished) {
                    add(ClassicRow.Divider("d-join"))
                    add(ClassicRow.Item(PAGE_JOIN, stringResource(R.string.class_join_into), null, open, R.drawable.ic_tool_groups, accent) {
                        page = PAGE_JOIN; onNotice(null) })
                }
                add(ClassicRow.Action("back", stringResource(R.string.class_back), ClassicRow.QUIET) { backFrom = PAGE_MANAGE; page = null })
            }
            ClassicPage(top = { ClassHeading(stringResource(R.string.class_settings_heading, c.name)) }, rows = rows, focusId = backFrom)
            return
        }
        PAGE_CARD_DESIGN -> {
            val docs = LocalClassDocs.current
            val me = AccessEntry(actor.email, true, membership.owner, membership.permissions, position = membership.position)
            // The other classes this person looks after: the design can be used for them too.
            val kept = others.filter { it.id != c.id && roleIn(it, membership, me, groups) == ClassRole.MANAGER }
            val designs = remember { mv.mns.ngo.data.CardDesignSource() }
            fun saving(work: suspend () -> ActionResult, done: Notice? = null) {
                busy = true; onNotice(null)
                scope.launch {
                    when (val r = work()) {
                        ActionResult.Done -> onNotice(done)
                        is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                    }
                    busy = false
                }
            }
            CardDesignPage(c, docs.designOf(c.id), docs.look, LocalOrgName.current, kept, notice, busy,
                onLayout = { layout -> saving({ designs.layout(orgId, c.id, layout, actor) }) },
                onPart = { part, shown -> saving({ designs.part(orgId, c.id, part, shown, actor) }) },
                onColours = { main, accent -> saving({ designs.colours(orgId, c.id, main, accent, actor) }) },
                onElements = { list -> saving({ designs.elements(orgId, c.id, list, actor) }) },
                onUseFor = { chosen -> saving({ designs.useFor(orgId, chosen.map { it.id }, docs.designOf(c.id), actor) },
                    Notice(R.string.class_card_design_used, isError = false)) },
                onBack = leave)
            return
        }
        PAGE_JOIN -> {
            JoinPage(orgId, c, others, busy, notice, source, onJoin = { into, on ->
                busy = true; onNotice(null)
                scope.launch {
                    when (val r = source.join(orgId, into, c, on, actor)) {
                        ActionResult.Done -> { close(PAGE_JOIN); onNotice(Notice(R.string.class_join_into_done, args = listOf(into.name), isError = false)) }
                        is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                    }
                    busy = false
                }
            }, onBack = leave)
            return
        }
        PAGE_CHANGES -> {
            ChangesArea(orgId, c, changes, term, termSessions, canChange = keepsNow, actor = actor, source = source, onBack = leave)
            return
        }
        PAGE_SETUP -> {
            // Live (owner, 2026-12-18): each change saved as it is made, one at a time, only what changed; one history
            // entry for the visit, on leaving.
            val saving = remember { kotlinx.coroutines.sync.Mutex() }
            var changedHere by remember { mutableStateOf(false) }
            ClassSetupArea(membership, c, groups, others.filter { it.id != c.id }, busy, notice, onSave = {}, onCancel = {
                if (changedHere) scope.launch { saving.withLock { source.noteChanged(orgId, c, actor) } }
                leave()
            }, onLiveSave = { before, after ->
                scope.launch {
                    saving.withLock {
                        when (val r = source.saveLive(orgId, before, after, actor)) {
                            ActionResult.Done -> { changedHere = true; onNotice(null) }
                            is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                        }
                    }
                }
            }, onStudentLeft = { key, on ->
                scope.launch {
                    saving.withLock {
                        onNotice(when (val r = source.saveStudentLeft(orgId, c, key, on, actor)) {
                            ActionResult.Done -> { changedHere = true; Notice(R.string.access_saved, isError = false) }
                            is ActionResult.Problem -> Notice(r.message, args = r.args)
                        })
                    }
                }
            })
            return
        }
        PAGE_GIVE -> {
            GiveParticipationPage(ct, termSessions.orEmpty(), busy, notice, onSave = { changed ->
                busy = true; onNotice(null)
                scope.launch {
                    var problem: ActionResult.Problem? = null
                    for (s in changed) { (source.saveSession(orgId, ct, s, actor, myName) as? ActionResult.Problem)?.let { problem = it }; if (problem != null) break }
                    problem?.let { onNotice(Notice(it.message, args = it.args)) } ?: run {
                        backFrom = PAGE_GIVE; page = null
                        onNotice(Notice(R.string.class_give_done, args = listOf(changed.size.toString()), isError = false))
                    }
                    busy = false
                }
            }, onBack = leave)
            return
        }
        PAGE_PLAN -> {
            // The plan of the term shown: a decision for one term never changes another's results.
            androidx.compose.runtime.key(term?.id) { PlanPage(ct, editable = role == ClassRole.MANAGER, busy = busy, notice = notice, onSave = { plan ->
                busy = true; onNotice(null)
                scope.launch {
                    when (val r = source.savePlan(orgId, c, plan, actor, term)) {
                        ActionResult.Done -> { close(PAGE_PLAN); onNotice(Notice(R.string.class_plan_saved, isError = false)) }
                        is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                    }
                    busy = false
                }
            }, onBack = leave, others = others) }
            return
        }
        PAGE_TERMS -> {
            TermsArea(c, nowTerm, busy, notice, fromCalendar = mv.mns.ngo.data.ClassTerms.fromCalendar(c, entries), onSave = { terms, students ->
                busy = true; onNotice(null)
                scope.launch {
                    when (val r = source.saveTerms(orgId, c, terms, students, actor)) {
                        ActionResult.Done -> { termChoice = null; onNotice(Notice(R.string.access_saved, isError = false)) }
                        is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                    }
                    busy = false
                }
            }, onBack = leave)
            return
        }
        PAGE_SESSIONS -> {
            // A class joined into another: its past days can still be filled in (owner, 2026-12-06: the sheet brought in,
            // participation agreed later), never a day after it ended.
            SessionsArea(orgId, ct, termSessions, keeps, actor, source, onBack = leave, allSessions = sessions, pastOnly = ended,
                teacherDays = allDays.orEmpty().filter { it.teachersOnly },
                accepted = excuses.orEmpty().filter { it.status == mv.mns.ngo.data.ExcuseRequest.ACCEPTED })
            return
        }
        PAGE_TODAY -> {
            // Straight to today's marking; Back returns to where "Mark today's class" was.
            SessionsArea(orgId, ct, termSessions, keeps, actor, source, onBack = if (startPage == PAGE_TODAY) onBack else leave,
                allSessions = sessions, teacherDays = allDays.orEmpty().filter { it.teachersOnly },
                accepted = excuses.orEmpty().filter { it.status == mv.mns.ngo.data.ExcuseRequest.ACCEPTED }, startToday = true)
            return
        }
        // From Home's "asked to be excused", Back returns to Home (owner, 2026-12-05), not to the class.
        PAGE_TEACHERS -> {
            // Owner, 2026-12-07: those who look after or view the class see every teacher; a teacher sees their own.
            // Marked by those chosen to, else by those who look after it and do not teach it; brought in by those who look after it.
            val mine = c.teachers.firstOrNull { it.email == actor.email }?.key
            val marks = if (c.teacherMarkers.isNotEmpty()) actor.email in c.teacherMarkers else role == ClassRole.MANAGER && mine == null && !learnsHere
            // A class joined into another keeps its teachers' days to fill in, as its students' past days are (owner,
            // 2026-12-22: the teachers' attendance brought in again for every class, the combined one too).
            TeacherAttendanceArea(orgId, c, allDays, actor, source, onBack = leave, marks = marks, accepted = excuses.orEmpty(),
                onlyOf = mine.takeIf { role == ClassRole.TEACHER }, imports = role == ClassRole.MANAGER && !learnsHere && c.attendanceImport,
                moves = role == ClassRole.MANAGER && !learnsHere)
            return
        }
        PAGE_EXCUSES -> { ExcusesArea(orgId, c, excuses, actor, source, onBack = if (startPage == PAGE_EXCUSES) onBack else leave,
            manages = role == ClassRole.MANAGER); return }
        PAGE_TEACHER_EXCUSE -> {
            // A teacher asks to be excused (owner, 2026-12-29), or changes or takes back one not answered yet.
            val editing = excuses.orEmpty().firstOrNull { it.id == teacherExcuse }
            val nextDay = mv.mns.ngo.data.ClassCalendar.next(clockDay, "00:00", listOf(c), entries, changes?.let { mapOf(c.id to it) } ?: emptyMap())[c.id]?.date ?: clockDay
            fun run(done: Int, action: suspend () -> ActionResult) {
                busy = true; onNotice(null)
                scope.launch {
                    when (val r = action()) {
                        ActionResult.Done -> { close(PAGE_TEACHER_EXCUSE); onNotice(Notice(done, isError = false)) }
                        is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                    }
                    busy = false
                }
            }
            AskExcusePage(c, editing, editing?.date ?: nextDay, busy, notice,
                onAsk = { date, reason -> run(R.string.class_excuse_sent) {
                    source.askTeacherExcuse(orgId, c, editing?.id ?: mv.mns.ngo.data.ExcuseRequest.newId(), date, reason, editing?.askedOn.orEmpty(), actor)
                } },
                onWithdraw = editing?.takeIf { it.status == mv.mns.ngo.data.ExcuseRequest.ASKED }?.let { e -> { run(R.string.class_excuse_withdrawn) {
                    source.withdrawExcuse(orgId, c, e, actor) } } },
                onBack = leave, teacher = true)
            return
        }
        PAGE_LINK -> {
            LinkPage(c, busy, notice, start = startLink, onSave = { link ->
                busy = true; onNotice(null)
                scope.launch {
                    when (val r = source.saveLink(orgId, c, link, actor)) {
                        ActionResult.Done -> { if (startPage == PAGE_LINK) onBack() else close(PAGE_LINK); onNotice(Notice(R.string.class_link_saved, isError = false)) }
                        is ActionResult.Problem -> onNotice(Notice(r.message, args = r.args))
                    }
                    busy = false
                }
            }, onBack = if (startPage == PAGE_LINK) onBack else leave)
            return
        }
        PAGE_LESSONS -> { LessonsArea(orgId, c, canWrite = keepsNow, sharedOnly = false, actor = actor, onBack = leave); return }
        PAGE_RULES -> { ClassRulesArea(orgId, c, rules.orEmpty(), actor, myName, onBack = leave); return }
        // Their own record as a student, for one who also looks after or teaches the class (owner, 2026-12-05).
        PAGE_MINE -> { MyClassPage(orgId, c, actor, source, onBack = onBack, onKeep = { backFrom = null; page = null; onNotice(null) }); return }
        PAGE_TESTS -> { TestsArea(orgId, ct, termSessions.orEmpty(), termTests, keeps, actor, source, onBack = leave, approves = role == ClassRole.MANAGER && !learnsHere,
            recitationOn = recitationOn, memorised = memorisedNow); return }
        PAGE_MEMORISED -> {
            MemorisedPage(c, tests.orEmpty().lastOrNull { it.recited }?.recitation, memorisedNow, busy, notice, sessions = sessions.orEmpty(), onSave = { ranges ->
                busy = true; onNotice(null)
                scope.launch {
                    onNotice(when (val r = source.saveMemorised(orgId, c, ranges, actor)) {
                        ActionResult.Done -> Notice(R.string.access_saved, isError = false)
                        is ActionResult.Problem -> Notice(r.message, args = r.args)
                    })
                    busy = false
                }
            }, onBack = leave)
            return
        }
        PAGE_RESULTS -> {
            ResultsArea(orgId, ct, if (learnsHere && role != ClassRole.VIEWER) ClassRole.VIEWER else role, withJoined.orEmpty(),
                testsWithJoined.orEmpty(), actor, source, onBack = leave,
                others = others, manages = membership.can(Permission.ManageClasses.id))
            return
        }
        PAGE_STUDENTS -> {
            // Sessions still planned to its end, so a target beyond them is said as out of reach.
            val today = mv.mns.ngo.data.Conditions.today()
            val remaining = ct.endsOn.takeIf { it.isNotEmpty() && it > today }
                ?.let { ClassCalendar.planned(ct, ClassCalendar.plusDays(today, 1), it, entries, changes.orEmpty()).count }
                ?: if (ct.endsOn.isNotEmpty()) 0 else null
            StudentsPage(ct, withJoined.orEmpty(), testsWithJoined.orEmpty(), onBack = leave, remaining = remaining, busy = busy, notice = notice,
                onSaveSession = if (keeps) ({ s ->
                    busy = true; onNotice(null)
                    scope.launch {
                        onNotice(when (val r = source.saveSession(orgId, ct, s, actor, myName)) {
                            ActionResult.Done -> Notice(R.string.access_saved, isError = false)
                            is ActionResult.Problem -> Notice(r.message, args = r.args)
                        })
                        busy = false
                    }
                }) else null,
                onLeft = if (keeps) ({ key, on ->
                    busy = true; onNotice(null)
                    scope.launch {
                        onNotice(when (val r = source.saveStudentLeft(orgId, ct, key, on, actor)) {
                            ActionResult.Done -> Notice(R.string.access_saved, isError = false)
                            is ActionResult.Problem -> Notice(r.message, args = r.args)
                        })
                        busy = false
                    }
                }) else null)
            return
        }
    }
    // For one who learns here, the class's own page is reached from their page as a student, and Back returns there.
    val outOfClass: () -> Unit = if (learnsHere) ({ backFrom = PAGE_MINE; page = PAGE_MINE; onNotice(null) }) else onBack
    BackHandler(onBack = outOfClass)
    val openWord = stringResource(R.string.org_open)
    // One part of the class, opened: in the classes' colour, or the tasks' when something waits there.
    fun go(id: String, icon: Int, text: String, waiting: Boolean = false, onClick: () -> Unit) =
        ClassicRow.Item(id, text, null, openWord, icon, mv.mns.ngo.ui.home.toolAccent(if (waiting) "tasks" else "classes"), onClick = onClick)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("about", listOfNotNull(
            c.about.ifBlank { null },
            c.teachers.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_teachers_said, it) },
            timetableWords(c)?.let { "$it." },
            // As sentences (owner, 2026-12-05): "Started 9 Jan 2026." or "2 Jan 2026 to 8 Sept 2026."
            when {
                c.startsOn.isNotBlank() && c.endsOn.isNotBlank() -> stringResource(R.string.class_dates_said, Dates.shown(c.startsOn), Dates.shown(c.endsOn))
                c.startsOn.isNotBlank() -> stringResource(R.string.class_started_said, Dates.shown(c.startsOn))
                c.endsOn.isNotBlank() -> stringResource(R.string.class_ends_said, Dates.shown(c.endsOn))
                else -> null
            },
            if (c.finished) stringResource(R.string.class_finished_said) else null,
            // Classes combined (owner, 2026-12-03), said on both.
            c.joinedInto?.let { stringResource(R.string.class_joined_into_said, it.name, Dates.shown(it.on)) },
            c.joinedFrom.map { stringResource(R.string.class_joined_from_said, it.name, Dates.shown(it.on)) }.joinToString(" ").ifBlank { null }
        ).joinToString(" ").ifBlank { stringResource(R.string.class_no_details) }))
        // Its next class, with Join when it is online (owner, 2026-12-03).
        if (!ended) ClassCalendar.next(clockDay, clockNow, listOf(c), entries, mapOf(c.id to changes.orEmpty()))[c.id]?.let { n ->
            addAll(nextRows(listOf(n), clockDay, clockNow, showClass = false))
        }
        // Held, still to come on the timetable, and days it met that nobody marked (owner, 2026-12-05).
        val kept = sessions
        if (keepsNow && c.slots.isNotEmpty() && kept != null) {
            val toCome = if (c.endsOn.isEmpty() || c.finished) null
                else ClassCalendar.planned(c, ClassCalendar.plusDays(clockDay, 1), c.endsOn, entries, changes.orEmpty()).count
            add(ClassicRow.Line("held", listOfNotNull(pluralStringResource(R.plurals.class_held_so_far, kept.size, kept.size),
                toCome?.let { pluralStringResource(R.plurals.class_to_come, it, it, Dates.shown(c.endsOn)) }).joinToString(" ")))
            val missed = ClassCalendar.unmarked(c, clockDay, kept, entries, changes.orEmpty()).filter { it < clockDay }
            // Said with how far back they look (the last 4 weeks, as the reminders), and opening where they are marked
            // (owner, 2026-12-22: it named 1 day while the list had many more).
            if (missed.isNotEmpty()) {
                add(ClassicRow.Line("missed", pluralStringResource(R.plurals.class_not_marked_recent, missed.size, missed.size,
                    missed.take(5).map { dayName(it) }.joinToString("; ")), tone = ClassicRow.WARN))
                add(ClassicRow.Action("missed-open", stringResource(R.string.class_not_marked_open)) { page = PAGE_SESSIONS; onNotice(null) })
            }
            // The teachers' days as well, as the reminders count them (owner, 2026-12-12).
            val teachersMissed = ClassCalendar.teachersUnmarked(c, clockDay, allDays.orEmpty(), entries, changes.orEmpty()).filter { it < clockDay }
            if (teachersMissed.isNotEmpty()) {
                add(ClassicRow.Line("teachers-missed", pluralStringResource(R.plurals.teacher_not_marked_recent,
                    teachersMissed.size, teachersMissed.size, teachersMissed.take(5).map { dayName(it) }.joinToString("; ")), tone = ClassicRow.WARN))
                if (c.teacherAttendance && c.teachers.isNotEmpty())
                    add(ClassicRow.Action("teachers-missed-open", stringResource(R.string.teacher_not_marked_open)) { page = PAGE_TEACHERS; onNotice(null) })
            }
        }
        // The last term over and no next one begun: no classes show until it is (owner, 2026-12-06).
        val lastTerm = c.terms.lastOrNull()
        if (lastTerm != null && !c.finished && !ended && ClassCalendar.afterLastTerm(c, clockDay))
            add(ClassicRow.Line("term-ended", stringResource(R.string.class_term_ended, lastTerm.name, Dates.shown(lastTerm.to)), tone = ClassicRow.WARN))
        // Which term the counts below are of: the one now, an earlier one, or all of them (only for a class with terms).
        if (c.terms.isNotEmpty()) {
            val nowWord = stringResource(R.string.class_term_now)
            add(ClassicRow.Choice("term", stringResource(R.string.class_term_shown),
                c.terms.reversed().map { t -> t.id to (if (t.id == nowTerm?.id) "${t.name}, $nowWord" else t.name) } +
                    (ALL_TERMS to stringResource(R.string.class_term_all)), termChoice ?: nowTerm?.id) { termChoice = it })
        }
        // Its parts in groups under headings (redesign stage 5), so a screen reader's headings jump between them; each an
        // entry with its picture, not a row of pill buttons (reviewer, 2026-12-21: "too many pill buttons").
        add(ClassicRow.Heading("h-class-work", stringResource(R.string.class_section_work)))
        add(go(PAGE_SESSIONS, R.drawable.ic_tool_classes, pluralStringResource(R.plurals.class_sessions_open, termSessions?.size ?: 0, termSessions?.size ?: 0)) { page = PAGE_SESSIONS; onNotice(null) })
        // The teachers' attendance, for classes that keep it (owner, 2026-12-07), next to the students' (owner, 2026-12-12).
        if (c.teacherAttendance && c.teachers.isNotEmpty())
            add(go(PAGE_TEACHERS, R.drawable.ic_tool_people, allDays.orEmpty().let { days ->
                // How many of the class's days have the teachers marked (owner, 2026-12-22: no number said none were).
                val marked = days.count { d -> c.teachers.any { t -> TeacherAttendance.markOf(t.key, d) != null } }
                pluralStringResource(R.plurals.class_teachers_attendance_count, days.size, marked, days.size)
            }) { page = PAGE_TEACHERS; onNotice(null) })
        add(go(PAGE_TESTS, R.drawable.ic_tool_reports, pluralStringResource(R.plurals.class_tests_open, termTests?.size ?: 0, termTests?.size ?: 0)) {
            page = PAGE_TESTS; onNotice(null)
        })
        // What each student has memorised, for recitation tests (organisations given them).
        if (recitationOn && keeps) add(go(PAGE_MEMORISED, R.drawable.ic_tool_notes, stringResource(R.string.recitation_memorised_open, memorisedNow.size, c.students.size)) {
            page = PAGE_MEMORISED; onNotice(null)
        })
        // Participation for many days at once (owner, 2026-12-05: teachers did not mark it every day).
        if (keeps && !c.finished && c.manyDaysParticipation && c.plan.parts.any { it.kind == mv.mns.ngo.data.AssessmentPart.PARTICIPATION })
            add(go(PAGE_GIVE, R.drawable.ic_action_edit, stringResource(R.string.class_give_open)) { page = PAGE_GIVE; onNotice(null) })
        // Students asking to be excused, those waiting said (owner, 2026-12-03).
        if (keepsNow) {
            val waiting = excuses.orEmpty().count { it.answerable(role == ClassRole.MANAGER) }
            add(go(PAGE_EXCUSES, R.drawable.ic_tool_notices, pluralStringResource(R.plurals.class_excuses_open, waiting, waiting), waiting > 0) { page = PAGE_EXCUSES; onNotice(null) })
        }
        // A teacher asks to be excused from a class they teach, as students do (owner, 2026-12-29); those who look after
        // the class answer and arrange cover. Their own requests, and how each stands, under it.
        if (role == ClassRole.TEACHER && keepsNow) {
            val mine = excuses.orEmpty().filter { it.teacher && it.email.equals(actor.email, ignoreCase = true) && it.date >= today }
            add(go(PAGE_TEACHER_EXCUSE, R.drawable.ic_tool_notices, stringResource(R.string.class_excuse_ask)) {
                teacherExcuse = null; page = PAGE_TEACHER_EXCUSE; onNotice(null)
            })
            mine.forEach { e ->
                add(ClassicRow.Item("te-${e.id}", excuseWords(e, withName = false), null,
                    if (e.status == mv.mns.ngo.data.ExcuseRequest.ASKED) stringResource(R.string.class_excuse_change) else null) {
                    if (e.status == mv.mns.ngo.data.ExcuseRequest.ASKED) { teacherExcuse = e.id; page = PAGE_TEACHER_EXCUSE; onNotice(null) }
                })
            }
        }
        // Days cancelled, moved or added, counted (owner, 2026-12-03).
        if (!ended) add(go(PAGE_CHANGES, R.drawable.ic_tool_tasks, pluralStringResource(R.plurals.class_changes_open, changes.orEmpty().size, changes.orEmpty().size)) {
            page = PAGE_CHANGES; onNotice(null)
        })
        add(ClassicRow.Heading("h-class-results", stringResource(R.string.class_section_results)))
        add(go(PAGE_RESULTS, R.drawable.ic_tool_reports, stringResource(R.string.class_results_open)) { page = PAGE_RESULTS; onNotice(null) })
        // Lesson notes, written by its teachers for its students to read (owner, 2026-12-06).
        add(go(PAGE_LESSONS, R.drawable.ic_tool_notes, stringResource(R.string.class_lessons_open)) { page = PAGE_LESSONS; onNotice(null) })
        val stillIn = ct.currentStudents(clockDay).size
        add(ClassicRow.Heading("h-class-students", stringResource(R.string.class_section_students)))
        add(go(PAGE_STUDENTS, R.drawable.ic_tool_members, pluralStringResource(R.plurals.class_students_open, stillIn, stillIn)) {
            page = PAGE_STUDENTS; onNotice(null)
        })
        // The online link, changed by its teachers at any time, not only by those who manage the class (owner, 2026-12-05).
        if (keepsNow && (c.onlineLink.isNotBlank() || c.slots.any { it.online })) add(go(PAGE_LINK, R.drawable.ic_tap_link,
            c.joinLink?.let { stringResource(R.string.class_link_change, mv.mns.ngo.data.Minutes.serviceOf(it)) } ?: stringResource(R.string.class_link_add)) {
            page = PAGE_LINK; onNotice(null)
        })
        // Its teachers share the class, as a meeting's planners do (owner, 2026-12-31): its name, its times and places,
        // and its link to join (Google Meet, Zoom, Teams), sent by any app.
        if (keepsNow) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val text = (listOf(c.name) + c.slots.map { slotWords(it) } + listOfNotNull(c.joinLink)).joinToString("\n")
            add(ClassicRow.Action("share-class", stringResource(R.string.class_share)) {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                context.startActivity(android.content.Intent.createChooser(send, null))
            })
        }
        // What the class follows, read when wanted, below the daily work (owner, 2026-12-27): its rules, kept in Policies by
        // those who look after classes (owner, 2026-12-13), and how it is assessed, read here and changed in its settings.
        val showsPlan = role != ClassRole.MANAGER
        if (!rules.isNullOrEmpty() || showsPlan) {
            add(ClassicRow.Heading("h-class-about", stringResource(R.string.class_section_about)))
            if (!rules.isNullOrEmpty()) add(go(PAGE_RULES, R.drawable.ic_tool_policies, pluralStringResource(R.plurals.class_rules_open, rules.size, rules.size)) {
                page = PAGE_RULES; onNotice(null) })
            if (showsPlan) add(go(PAGE_PLAN, R.drawable.ic_tool_reports, stringResource(R.string.class_plan_open)) { page = PAGE_PLAN; onNotice(null) })
        }
        // One who looks after the class and learns in it too sees what a student sees, as a student (owner, 2026-12-05).
        if (learnsHere && (role == ClassRole.MANAGER || role == ClassRole.TEACHER))
            add(ClassicRow.Line("learns-here", stringResource(R.string.class_you_learn_here), tone = ClassicRow.WARN))
        // Managing the class in one place: its details, how it is assessed, its terms, joining it into another.
        if (role == ClassRole.MANAGER) {
            add(ClassicRow.Heading("h-class-manage", stringResource(R.string.class_section_manage)))
            add(go(PAGE_MANAGE, R.drawable.ic_action_settings, stringResource(R.string.class_settings_open)) { page = PAGE_MANAGE; onNotice(null) })
        }
        add(ClassicRow.Action("back", stringResource(if (learnsHere) R.string.class_my_record_back else R.string.classes_back), onClick = outOfClass))
    }
    ClassicPage(top = { ClassHeading(c.name) }, rows = rows, focusId = backFrom)
}

private const val PAGE_MANAGE = "manage"
private const val PAGE_LINK = "link"
private const val PAGE_SETUP = "setup"
private const val PAGE_TERMS = "terms"
/** The choice of all terms together. */
private const val ALL_TERMS = "@all"
private const val PAGE_PLAN = "plan"
private const val PAGE_SESSIONS = "sessions"
/** Today's class day, opened for marking at once (from the classes page). */
private const val PAGE_TODAY = "today"
private const val PAGE_TEACHERS = "teachers"
private const val PAGE_RULES = "rules"
private const val PAGE_TESTS = "tests"
private const val PAGE_RESULTS = "results"
private const val PAGE_LESSONS = "lessons"
private const val PAGE_STUDENTS = "students"
private const val PAGE_MEMORISED = "memorised"
private const val PAGE_CHANGES = "changes"
private const val PAGE_JOIN = "join"
private const val PAGE_CARD_DESIGN = "cardDesign"
private const val PAGE_EXCUSES = "excuses"
private const val PAGE_TEACHER_EXCUSE = "teacherExcuse"
private const val PAGE_MINE = "mine"
private const val PAGE_GIVE = "give"
/** The pages opened from the class's settings, which go back there. */
private val SETTINGS_PAGES = setOf(PAGE_SETUP, PAGE_PLAN, PAGE_TERMS, PAGE_JOIN, PAGE_CARD_DESIGN)

/**
 * The history of the classes joined into [c] (its students' days and marks there before each join), worked out live;
 * empty where it cannot be read (one may teach this class and not the other).
 */
@Composable
private fun rememberJoinedHistory(orgId: String, c: SchoolClass, others: List<SchoolClass>, source: ClassesSource):
    Pair<List<mv.mns.ngo.data.ClassSession>, List<mv.mns.ngo.data.ClassTest>> {
    var history by remember(c.id) { mutableStateOf<Map<String, Pair<List<mv.mns.ngo.data.ClassSession>, List<mv.mns.ngo.data.ClassTest>>>>(emptyMap()) }
    // Only those whose plan is known (the class is seen): their tests' parts are matched by name.
    val known = c.joinedFrom.mapNotNull { j -> others.firstOrNull { it.id == j.classId }?.let { j to it.plan } }
    known.forEach { (j, fromPlan) ->
        androidx.compose.runtime.key(j.classId) {
            LaunchedEffect(j.classId, j.on, c.students.size) {
                kotlinx.coroutines.flow.combine(source.watchSessions(orgId, j.classId), source.watchTests(orgId, j.classId)) { s, t ->
                    s.getOrNull()?.let { days -> mv.mns.ngo.data.ClassJoins.history(c, j, days, t.getOrNull().orEmpty(), fromPlan) }
                }.collect { h -> if (h != null) history = history + (j.classId to h) }
            }
        }
    }
    return history.values.flatMap { it.first } to history.values.flatMap { it.second }
}

/** The class's online link: one that opens (https://), or none. */
@Composable
private fun LinkPage(c: SchoolClass, busy: Boolean, notice: Notice?, start: String? = null, onSave: (String) -> Unit, onBack: () -> Unit) {
    var link by rememberSaveable(c.id) { mutableStateOf(start ?: c.onlineLink) }
    var checked by rememberSaveable(c.id) { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onBack)
    val opens = link.isBlank() || c.copy(onlineLink = link).joinLink != null
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ClassHeading(stringResource(R.string.class_online_link)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(link, { link = it }, stringResource(R.string.class_online_link), kind = InputKind.Link, enabled = !busy,
                    help = stringResource(R.string.class_online_link_help),
                    error = if (checked && !opens) stringResource(R.string.class_online_link_error) else null)
            }
        }
        Button(onClick = { checked = true; if (opens) onSave(link) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.access_save_button)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}
