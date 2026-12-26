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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassSlot
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.PositionsSource
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.UnsavedChangesPage
import mv.mns.ngo.ui.spoken

/**
 * A class added or changed, with who can be chosen: members from the register (those who use the app, with their
 * email), people with access, and students from outside by name; the committees and positions of the organisation.
 * [others]: the other classes, to start a new class's plan from one of them.
 */
@Composable
internal fun ClassSetupArea(membership: Membership, existing: SchoolClass?, groups: List<Group>, others: List<SchoolClass>, busy: Boolean,
                            notice: Notice?, startRunBy: String? = null, onSave: (SchoolClass) -> Unit, onCancel: () -> Unit,
                            /** An existing class: each change saved at once (from the class as last read), instead of Save. */
                            onLiveSave: ((before: SchoolClass, after: SchoolClass) -> Unit)? = null,
                            onStudentLeft: ((key: String, on: String) -> Unit)? = null) {
    val orgId = membership.orgId
    val canList = membership.can(Permission.ListPeople.id)
    val canSeeAccess = membership.can(Permission.ViewAccess.id) || membership.can(Permission.ManageAccess.id)
    var register by remember(orgId) { mutableStateOf<List<Person>>(emptyList()) }
    var everyone by remember(orgId) { mutableStateOf<List<AccessEntry>>(emptyList()) }
    var links by remember(orgId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var positions by remember(orgId) { mutableStateOf<List<Position>>(emptyList()) }
    LaunchedEffect(orgId) { if (canList) PeopleSource().watchList(orgId).collect { a -> a.getOrNull()?.let { register = it } } }
    LaunchedEffect(orgId) { if (canSeeAccess) AccessSource().watchList(orgId).collect { a -> a.getOrNull()?.let { everyone = it } } }
    LaunchedEffect(orgId) { if (canSeeAccess) PeopleSource().watchLinks(orgId).collect { a -> a.getOrNull()?.let { links = it } } }
    LaunchedEffect(orgId) { PositionsSource().watchList(orgId).collect { a -> a.getOrNull()?.let { positions = it } } }
    // Members told apart by their member number (owner, 2026-12-03: two of the same name).
    var memberForm by remember(orgId) { mutableStateOf<mv.mns.ngo.data.MemberForm?>(null) }
    LaunchedEffect(orgId) { PeopleSource().watchForm(orgId).collect { a -> a.getOrNull()?.let { memberForm = it } } }
    val apart = mv.mns.ngo.ui.people.rememberMembersApart(orgId, register.filter { it.current }, memberForm)
    val emailOf = links.entries.associate { (email, member) -> member to email }
    // People in roles who are not members (for those given the roles): taught or teaching as the same person (owner, 2026-12-01).
    val inPeople = mv.mns.ngo.ui.people.rememberOthersInPeople(membership, register.map { it.id }.toSet())
    val candidates = (register.filter { it.current }.map { p -> ClassPerson(ClassPerson.keyFor(p.id, null, p.name), p.name, p.id, emailOf[p.id]) } +
        inPeople.values.filter { it.current }.map { o -> ClassPerson(ClassPerson.keyForPerson(o.id), o.name, personId = o.id) } +
        everyone.filter { it.active && it.email !in emailOf.values }.map { e -> ClassPerson(ClassPerson.keyFor(null, e.email, e.email), e.email, null, e.email) })
        .sortedBy { it.name.lowercase() }
    val tests = stringResource(R.string.class_part_tests)
    val final = stringResource(R.string.class_part_final)
    val attendance = stringResource(R.string.class_part_attendance)
    val participation = stringResource(R.string.class_part_participation)
    val usual = remember { AssessmentPlan.starting { when (it) {
        AssessmentPlan.TESTS_NAME -> tests
        AssessmentPlan.FINAL_NAME -> final
        mv.mns.ngo.data.AssessmentPart.ATTENDANCE -> attendance
        else -> participation
    } } }
    // Where each one who is not a member comes from, so a search tells two people of the same name apart.
    val usesApp = stringResource(R.string.class_from_app)
    val from = register.mapNotNull { p -> apart[p.id]?.let { ClassPerson.keyFor(p.id, null, p.name) to it } }.toMap() +
        inPeople.values.associate { ClassPerson.keyForPerson(it.id) to it.roles } +
        everyone.filter { it.active && it.email !in emailOf.values }.associate { ClassPerson.keyFor(null, it.email, it.email) to usesApp }
    // Those who may manage classes, by their access (owner, 2026-12-05: who marks teachers is chosen from them and the students).
    val managers = everyone.filter { e -> e.active && (e.owner || Permission.ManageClasses.id in (e.permissions + e.fromRoles(positions, groups))) }.map { it.email }
    // The other classes' students (owner, 2026-12-05: a student of another class marks this class's teachers): read
    // from each class's list of students, which the class itself does not carry.
    var otherStudents by remember(orgId) { mutableStateOf<List<ClassPerson>>(emptyList()) }
    LaunchedEffect(others.map { it.id }) {
        if (others.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.flow.combine(others.map { o -> ClassesSource().watchRoster(orgId, o.id) }) { all -> all.flatMap { it.getOrNull().orEmpty() } }
            .collect { otherStudents = it }
    }
    // The academic calendar and the class's days changed, for what its timetable comes to.
    val entries = rememberEntries(orgId)
    val changes = rememberChanges(orgId, listOfNotNull(existing), ClassesSource())[existing?.id].orEmpty()
    ClassSetupPage(existing, candidates, groups.filter { !it.closed }, positions, others, busy, notice, onSave, onCancel, usual, onLiveSave = onLiveSave,
        onStudentLeft = onStudentLeft,
        from = from, managers = managers, entries = entries, changes = changes, otherStudents = otherStudents, startRunBy = startRunBy, recitationOn = membership.has(mv.mns.ngo.data.Feature.Recitation),
        addsByName = mv.mns.ngo.data.BuiltInGroups.recordsInto(membership, mv.mns.ngo.data.BuiltInGroups.STUDENTS) ||
            membership.can("people.role.${mv.mns.ngo.data.BuiltInGroups.STUDENTS}.edit"))
}

/** How a new class's assessment starts: the usual parts, nothing, or a copy of another class's. */
internal const val START_USUAL = "@usual"
internal const val START_EMPTY = "@empty"

/**
 * The set-up as a short page of parts (as a group's is), so no page is crowded: about the class; its teachers and
 * students; who looks after and watches it; and its settings. [onSave] gets the class; a new one's plan is set by
 * [ClassSetupPage]'s start choice (see [startPlan]).
 */
@Composable
internal fun ClassSetupPage(existing: SchoolClass?, candidates: List<ClassPerson>, groups: List<Group>, positions: List<Position>,
                            others: List<SchoolClass>, busy: Boolean, notice: Notice?, onSave: (SchoolClass) -> Unit, onCancel: () -> Unit,
                            /** The usual parts a new class may start from, named in the app's language. */
                            usual: AssessmentPlan = AssessmentPlan(),
                            /** For those who are not members: where they are from ("Guests", "Uses the app"). */
                            from: Map<String, String> = emptyMap(),
                            /** Emails of those who may manage classes. */
                            managers: List<String> = emptyList(),
                            /** The students of the organisation's other classes. */
                            otherStudents: List<ClassPerson> = emptyList(),
                            /** The academic calendar and this class's days changed, for what its timetable comes to. */
                            entries: List<mv.mns.ngo.data.CalendarEntry> = emptyList(),
                            changes: List<mv.mns.ngo.data.ClassChange> = emptyList(),
                            /** The committee a new class is run by to begin with. */
                            startRunBy: String? = null,
                            /** The organisation has recitation tests: guest examiners can be chosen. */
                            recitationOn: Boolean = false,
                            /**
                             * A student can be added by name, made a person in Students (only by one who may add to that
                             * group): otherwise students are chosen from members, People and those who use the app.
                             */
                            addsByName: Boolean = true,
                            /**
                             * An existing class, live (owner, 2026-12-18): each change saved a moment after it is made, from
                             * the class as last read ([existing]); others' changes come in to whatever this person has not
                             * changed. Null for a new class, which is added once with its button.
                             */
                            onLiveSave: ((before: SchoolClass, after: SchoolClass) -> Unit)? = null,
                            /**
                             * A student already in the class marked as left on a day (owner, 2026-12-22: unticking one took
                             * them out silently, 14 became 13): never taken out by unticking; their days stay.
                             */
                            onStudentLeft: ((key: String, on: String) -> Unit)? = null) {
    // Those saved in the class before this visit: unticking one asks first, never takes them out silently.
    val savedStudents = remember(existing?.id) { if (onLiveSave != null) existing?.students.orEmpty().map { it.key }.toSet() else emptySet() }
    val savedTeachers = remember(existing?.id) { if (onLiveSave != null) existing?.teachers.orEmpty().map { it.key }.toSet() else emptySet() }
    var askLeave by rememberSaveable { mutableStateOf<String?>(null) }
    var leaveOn by rememberSaveable { mutableStateOf(Conditions.today()) }
    var askTeacher by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var about by rememberSaveable { mutableStateOf(existing?.about.orEmpty()) }
    var startsOn by rememberSaveable { mutableStateOf(existing?.startsOn ?: Conditions.today()) }
    var endsOn by rememberSaveable { mutableStateOf(existing?.endsOn.orEmpty()) }
    var ownDates by rememberSaveable { mutableStateOf(existing?.ownDates ?: false) }
    var schedule by rememberSaveable { mutableStateOf(existing?.schedule.orEmpty()) }
    var slots by remember { mutableStateOf(existing?.slots.orEmpty()) }
    var onlineLink by rememberSaveable { mutableStateOf(existing?.onlineLink.orEmpty()) }
    var leastClasses by rememberSaveable { mutableStateOf(existing?.leastClasses ?: 0) }
    var leastHours by rememberSaveable { mutableStateOf(existing?.leastHours ?: 0) }
    var start by rememberSaveable { mutableStateOf(START_USUAL) }
    var teachers by remember { mutableStateOf(existing?.teachers.orEmpty()) }
    var students by remember { mutableStateOf(existing?.students.orEmpty()) }
    var outsideName by rememberSaveable { mutableStateOf("") }
    // The committee given to begin with is for a new class only: an existing one keeps its own, or none.
    var runBy by rememberSaveable { mutableStateOf(if (existing != null) existing.runBy.orEmpty() else startRunBy.orEmpty()) }
    var committeeKeeps by rememberSaveable { mutableStateOf(existing?.committeeKeeps ?: false) }
    var keepers by remember { mutableStateOf(existing?.keepers.orEmpty()) }
    var monitors by remember { mutableStateOf(existing?.monitors.orEmpty()) }
    var monitorPositions by remember { mutableStateOf(existing?.monitorPositions.orEmpty()) }
    var teacherAttendance by rememberSaveable { mutableStateOf(existing?.teacherAttendance ?: false) }
    var markers by remember { mutableStateOf(existing?.teacherMarkers.orEmpty()) }
    var examiners by remember { mutableStateOf(existing?.examiners.orEmpty()) }
    var recitation by rememberSaveable { mutableStateOf(existing?.recitation ?: false) }
    var seeAttendance by rememberSaveable { mutableStateOf(existing?.studentsSeeAttendance ?: true) }
    var attendanceImport by rememberSaveable { mutableStateOf(existing?.attendanceImport ?: false) }
    var manyDays by rememberSaveable { mutableStateOf(existing?.manyDaysParticipation ?: false) }
    var viewersSeeAll by rememberSaveable { mutableStateOf(existing?.viewersSeeAll ?: true) }
    var approval by rememberSaveable { mutableStateOf(existing?.reportsNeedApproval ?: false) }
    var finished by rememberSaveable { mutableStateOf(existing?.finished ?: false) }
    var part by rememberSaveable { mutableStateOf(if (existing == null) PART_ABOUT else null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val newId = remember { SchoolClass.newId() }
    /** The class as set up on this page now; [plan] only for a new one (its start is chosen once). */
    fun current(withPlan: Boolean): SchoolClass = (existing ?: SchoolClass(newId, "", plan = if (withPlan) startPlanOf(start, others, usual) else AssessmentPlan())).copy(
        name = name.trim(), about = about.trim(), startsOn = startsOn, endsOn = endsOn, ownDates = ownDates, schedule = schedule.trim(),
        slots = ClassSlot.sorted(slots.filter { it.from.isNotEmpty() }), onlineLink = onlineLink.trim(),
        leastClasses = leastClasses, leastHours = leastHours,
        teachers = teachers, students = students, studentsSeeAttendance = seeAttendance, attendanceImport = attendanceImport, manyDaysParticipation = manyDays, viewersSeeAll = viewersSeeAll,
        reportsNeedApproval = approval, finished = finished, runBy = runBy.ifEmpty { null }, committeeKeeps = runBy.isNotEmpty() && committeeKeeps,
        keepers = keepers, monitors = monitors, monitorPositions = monitorPositions, teacherAttendance = teacherAttendance,
        teacherMarkers = if (teacherAttendance) markers else emptyList(), examiners = if (recitationOn) examiners else existing?.examiners.orEmpty(),
        recitation = if (recitationOn) recitation else existing?.recitation ?: false)
    // As it was opened: leaving with anything changed asks first, so nothing is lost by going back before saving.
    val startState = remember { current(withPlan = false) }
    // Live (an existing class): the class as last read, so a colleague's change is taken into every field this person
    // has not changed (a field changed here stays theirs until it is saved).
    var lastRead by remember { mutableStateOf(existing) }
    LaunchedEffect(existing) {
        val was = lastRead
        if (onLiveSave == null || existing == null || was == null || existing == was) return@LaunchedEffect
        if (name == was.name) name = existing.name
        if (about == was.about) about = existing.about
        if (startsOn == was.startsOn) startsOn = existing.startsOn
        if (endsOn == was.endsOn) endsOn = existing.endsOn
        if (ownDates == was.ownDates) ownDates = existing.ownDates
        if (schedule == was.schedule) schedule = existing.schedule
        if (slots == was.slots) slots = existing.slots
        if (onlineLink == was.onlineLink) onlineLink = existing.onlineLink
        if (leastClasses == was.leastClasses) leastClasses = existing.leastClasses
        if (leastHours == was.leastHours) leastHours = existing.leastHours
        if (teachers == was.teachers) teachers = existing.teachers
        if (students == was.students) students = existing.students
        if (committeeKeeps == was.committeeKeeps) committeeKeeps = existing.committeeKeeps
        if (keepers == was.keepers) keepers = existing.keepers
        if (monitors == was.monitors) monitors = existing.monitors
        if (monitorPositions == was.monitorPositions) monitorPositions = existing.monitorPositions
        if (teacherAttendance == was.teacherAttendance) teacherAttendance = existing.teacherAttendance
        if (markers == was.teacherMarkers) markers = existing.teacherMarkers
        if (examiners == was.examiners) examiners = existing.examiners
        if (recitation == was.recitation) recitation = existing.recitation
        if (seeAttendance == was.studentsSeeAttendance) seeAttendance = existing.studentsSeeAttendance
        if (attendanceImport == was.attendanceImport) attendanceImport = existing.attendanceImport
        if (manyDays == was.manyDaysParticipation) manyDays = existing.manyDaysParticipation
        if (viewersSeeAll == was.viewersSeeAll) viewersSeeAll = existing.viewersSeeAll
        if (approval == was.reportsNeedApproval) approval = existing.reportsNeedApproval
        if (finished == was.finished) finished = existing.finished
        if (runBy == was.runBy.orEmpty()) runBy = existing.runBy.orEmpty()
        lastRead = existing
    }
    // Those already chosen stay choosable even when the lists cannot be read (someone added before).
    val pool = (candidates + teachers + students).distinctBy { it.key }
    fun said(p: ClassPerson) = listOfNotNull(p.name, p.email?.takeIf { it != p.name }, from[p.key]).joinToString(", ")
    val withApp = pool.filter { it.email != null }
    // Members first (and whoever is chosen already); everyone else in People, and new names, through the search below
    // (owner, 2026-12-02: the whole of every group in one list was hard to go through).
    val listed = pool.filter { it.key.startsWith("m:") || it.key in (teachers + students).map { c -> c.key } }
    // People chosen by email (looking after, watching, marking): anyone who uses the app, known or already chosen.
    val emails = (withApp.map { it.email!! to said(it) } + (keepers + monitors + markers + examiners).filter { e -> withApp.none { it.email == e } }.map { it to it })
        .distinctBy { it.first }
    // Who may mark the teachers' attendance (owner, 2026-12-05: not every member): each person of the committee running
    // it and those who may manage classes, and the students of every class (a student of another class may mark the
    // teacher); and whoever is chosen already.
    // Each one's email as the app knows them: on the list itself, or a member's through their record's link.
    fun emailOf(key: String, memberId: String?, email: String?) = email ?: pool.firstOrNull { it.key == key }?.email
        ?: memberId?.let { m -> pool.firstOrNull { it.memberId == m }?.email }
    val committeePeople = groups.firstOrNull { it.id == runBy }?.people.orEmpty().mapNotNull { gp -> emailOf(gp.key, gp.memberId, gp.email)?.let { it to gp.name } }
    val studentsAll = (students + otherStudents).mapNotNull { sp -> emailOf(sp.key, sp.memberId, sp.email)?.let { it to sp.name } }
    val markerChoices = (committeePeople + managers.map { e -> e to (withApp.firstOrNull { it.email == e }?.let(::said) ?: e) } + studentsAll +
        markers.map { e -> e to (emails.firstOrNull { it.first == e }?.second ?: e) })
        .distinctBy { it.first }.sortedBy { it.second.lowercase() }
    val nameProblem = if (name.isBlank()) R.string.class_error_name else null
    // A link that cannot be opened is said on its field, and the timetable is opened to it when saving.
    val linkProblem = onlineLink.isNotBlank() && current(withPlan = false).joinLink == null
    // Anyone can teach (owner, 2026-12-02): one who uses the app marks its sessions there; without the app, those
    // who look after the class mark them.
    val teacherProblem = if (teachers.isEmpty()) R.string.class_error_teacher else null
    val done: () -> Unit = { backFrom = part; part = null }
    // Each as known now: a member given app access since is chosen with their email, to use the class.
    fun known(c: SchoolClass) = c.copy(teachers = c.teachers.map { t -> candidates.firstOrNull { it.key == t.key } ?: t },
        students = c.students.map { s -> candidates.firstOrNull { it.key == s.key } ?: s })
    val live = onLiveSave != null && existing != null
    val valid = nameProblem == null && !linkProblem && teacherProblem == null
    val now = current(withPlan = false)
    // Live: saved a moment after a change, when it can be (a class needs its name and a teacher; the problem is said).
    LaunchedEffect(now, existing) {
        if (!live || existing == null || now == existing) return@LaunchedEffect
        kotlinx.coroutines.delay(1200)
        if (valid) onLiveSave?.invoke(existing, known(now)) else checked = true
    }

    if (part != null) {
        BackHandler(enabled = !busy, onBack = done)
        Page(top = { ClassHeading(stringResource(partTitle(part.orEmpty()))) }) {
            when (part) {
                PART_ABOUT -> Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextInput(name, { name = it }, stringResource(R.string.class_name), kind = InputKind.Words, enabled = !busy,
                            help = stringResource(R.string.class_name_help), error = if (checked) nameProblem?.let { stringResource(it) } else null)
                        TextInput(about, { about = it }, stringResource(R.string.class_about), kind = InputKind.Lines, enabled = !busy)
                        if (existing == null) {
                            // A new class starts its assessment from the usual parts, nothing, or another class's (owner: nothing forced).
                            DropDownChoice(stringResource(R.string.class_start_plan), listOf(START_USUAL to stringResource(R.string.class_start_usual),
                                START_EMPTY to stringResource(R.string.class_start_empty)) +
                                others.map { it.id to stringResource(R.string.class_start_copy, it.name) }, start, !busy) { start = it }
                            // What the choice gives, said in full (owner, 2026-12-01: "the usual parts" said nothing by itself).
                            Text(planSaid(startPlanOf(start, others, usual)), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DateChoice(stringResource(R.string.class_starts), startsOn.ifEmpty { null }, enabled = !busy) { startsOn = it.orEmpty() }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DateChoice(stringResource(R.string.class_ends), endsOn.ifEmpty { null }, enabled = !busy) { endsOn = it.orEmpty() }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // The academic calendar's terms, the same for every class, unless a short course keeps its own dates.
                    CheckRow(stringResource(R.string.class_own_dates), stringResource(R.string.class_own_dates_help), ownDates, !busy) { ownDates = it }
                }
                PART_TIMES -> {
                    Text(stringResource(R.string.class_slots_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                    SlotsEditor(slots, !busy) { slots = it }
                    // What these times come to, worked out as they are changed (owner, 2026-12-05).
                    val planned = plannedLines(current(withPlan = false), entries, changes)
                    if (planned.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.class_planned_heading))
                        Section {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                planned.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                            }
                        }
                    }
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // One link for all its online times; asked once any time is online.
                            if (slots.any { it.online } || onlineLink.isNotBlank()) TextInput(onlineLink, { onlineLink = it },
                                stringResource(R.string.class_online_link), kind = InputKind.Link, enabled = !busy,
                                help = stringResource(R.string.class_online_link_help),
                                error = if (linkProblem) stringResource(R.string.class_online_link_error) else null)
                            TextInput(schedule, { schedule = it }, stringResource(R.string.class_schedule), enabled = !busy,
                                help = stringResource(R.string.class_schedule_help))
                        }
                    }
                }
                PART_PEOPLE -> Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MultiDropDownChoice(stringResource(R.string.class_teachers), (listed + withApp).distinctBy { it.key }.map { it.key to said(it) },
                            teachers.map { it.key }.toSet(), enabled = !busy) { picked ->
                            // A teacher saved in the class is taken off only once confirmed.
                            val out = teachers.filter { it.key !in picked && it.key in savedTeachers }
                            teachers = pool.filter { it.key in picked } + out
                            out.firstOrNull()?.let { askTeacher = it.key }
                        }
                        Text(stringResource(R.string.class_teachers_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (checked && teacherProblem != null) StatusText(stringResource(teacherProblem), isError = true)
                        val listedStudents = listed.filter { !it.key.startsWith("n:") }
                        MultiDropDownChoice(stringResource(R.string.class_students), listedStudents.map { it.key to said(it) },
                            students.filter { !it.key.startsWith("n:") }.map { it.key }.toSet(), enabled = !busy) { picked ->
                            // Only those listed are changed here; one added by the search and not listed stays. One saved in
                            // the class stays too: unticking them asks for the day they left.
                            val unticked = students.filter { s -> s.key !in picked && listedStudents.any { it.key == s.key } }
                            students = students.filter { s -> unticked.none { it.key == s.key } || s.key in savedStudents } +
                                listedStudents.filter { it.key in picked && students.none { s -> s.key == it.key } }
                            unticked.firstOrNull { it.key in savedStudents }?.let { leaveOn = Conditions.today(); askLeave = it.key }
                        }
                        Text(stringResource(R.string.class_students_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // Anyone else: found in People (any group) or among those who use the app, or added by name.
                        TextInput(outsideName, { outsideName = it }, stringResource(R.string.class_find_student), kind = InputKind.Words, enabled = !busy,
                            help = stringResource(R.string.class_find_student_help))
                        val typed = outsideName.trim()
                        // Already in the class (by key, or as the person a name added before was made) is not offered again.
                        val found = if (typed.length < 2) emptyList() else pool.filter { p -> p.key !in students.map { it.key } &&
                            (p.personId == null || students.none { it.personId == p.personId }) && p.name.contains(typed, ignoreCase = true) }.take(8)
                        found.forEach { p ->
                            OutlinedButton(onClick = { students = students + p; outsideName = "" }, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_add_found, said(p))) }
                        }
                        // Someone new: a person in Students once the class is saved (never only a name).
                        if (addsByName) OutlinedButton(onClick = {
                            val key = ClassPerson.keyFor(null, null, typed)
                            if (typed.isNotEmpty() && students.none { it.key == key }) students = students + ClassPerson(key, typed)
                            outsideName = ""
                        }, enabled = !busy && typed.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.class_outside_add_named, typed))
                        }
                        students.filter { s -> listedStudents.none { it.key == s.key } && !s.key.startsWith("n:") }.forEach { p ->
                            OutlinedButton(onClick = { if (p.key in savedStudents) { leaveOn = Conditions.today(); askLeave = p.key } else students = students.filter { it.key != p.key } }, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_outside_remove, p.name)) }
                        }
                        students.filter { it.key.startsWith("n:") }.forEach { p ->
                            OutlinedButton(onClick = { if (p.key in savedStudents) { leaveOn = Conditions.today(); askLeave = p.key } else students = students.filter { it.key != p.key } }, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_outside_remove, p.name)) }
                        }
                        StatusText(pluralStringResource(R.plurals.class_students_count, students.size, students.size), isError = false, live = false)
                    }
                    askLeave?.let { key -> students.firstOrNull { it.key == key } }?.let { p ->
                        androidx.compose.material3.AlertDialog(onDismissRequest = { askLeave = null },
                            title = { Text(stringResource(R.string.class_leave_ask_title, p.name)) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(stringResource(R.string.class_left_help))
                                    DateChoice(stringResource(R.string.class_left_on), leaveOn) { leaveOn = it ?: Conditions.today() }
                                }
                            },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = { onStudentLeft?.invoke(p.key, leaveOn); askLeave = null },
                                    enabled = onStudentLeft != null) { Text(stringResource(R.string.class_left_save)) }
                            },
                            dismissButton = { androidx.compose.material3.TextButton(onClick = { askLeave = null }) { Text(stringResource(R.string.class_leave_keep)) } })
                    }
                    askTeacher?.let { key -> teachers.firstOrNull { it.key == key } }?.let { p ->
                        androidx.compose.material3.AlertDialog(onDismissRequest = { askTeacher = null },
                            title = { Text(stringResource(R.string.class_teacher_remove_title, p.name)) },
                            text = { Text(stringResource(R.string.class_teacher_remove_body)) },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = { teachers = teachers.filter { it.key != p.key }; askTeacher = null }) {
                                    Text(stringResource(R.string.class_teacher_remove_confirm))
                                }
                            },
                            dismissButton = { androidx.compose.material3.TextButton(onClick = { askTeacher = null }) { Text(stringResource(R.string.class_leave_keep)) } })
                    }
                }
                PART_CARE -> {
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            DropDownChoice(stringResource(R.string.class_run_by), listOf("" to stringResource(R.string.class_run_by_none)) +
                                Group.inLadderOrder(groups).map { it.first }.map { it.id to it.name }, runBy, !busy) { runBy = it }
                            Text(stringResource(R.string.class_run_by_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (runBy.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            CheckRow(stringResource(R.string.class_committee_keeps), stringResource(R.string.class_committee_keeps_help), committeeKeeps, !busy) {
                                committeeKeeps = it
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            MultiDropDownChoice(stringResource(R.string.class_keepers), emails, keepers.toSet(), enabled = !busy) { picked ->
                                keepers = emails.map { it.first }.filter { it in picked }
                            }
                            Text(stringResource(R.string.class_keepers_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MultiDropDownChoice(stringResource(R.string.class_monitors), emails, monitors.toSet(), enabled = !busy) { picked ->
                                monitors = emails.map { it.first }.filter { it in picked }
                            }
                            if (positions.isNotEmpty()) MultiDropDownChoice(stringResource(R.string.class_monitor_positions), positions.map { it.id to it.name },
                                monitorPositions.toSet(), enabled = !busy) { picked -> monitorPositions = positions.map { it.id }.filter { it in picked } }
                            Text(stringResource(R.string.class_monitors_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Section {
                        CheckRow(stringResource(R.string.class_teacher_attendance), stringResource(R.string.class_teacher_attendance_help), teacherAttendance, !busy) {
                            teacherAttendance = it
                        }
                        if (teacherAttendance) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Column(Modifier.padding(16.dp)) {
                                MultiDropDownChoice(stringResource(R.string.class_teacher_markers), markerChoices, markers.toSet(), enabled = !busy) { picked ->
                                    markers = markerChoices.map { it.first }.filter { it in picked }
                                }
                            }
                        }
                    }
                    // Guest examiners of its recitation tests: they mark those tests and see nothing else of the class.
                    // Memorising, only in the classes it is turned on for (owner, 2026-12-12); then its guest examiners.
                    if (recitationOn) Section {
                        CheckRow(stringResource(R.string.class_recitation), stringResource(R.string.class_recitation_help), recitation, !busy) { recitation = it }
                        if (recitation) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Column(Modifier.padding(16.dp)) {
                                MultiDropDownChoice(stringResource(R.string.class_examiners), emails, examiners.toSet(), enabled = !busy) { picked ->
                                    examiners = emails.map { it.first }.filter { it in picked }
                                }
                                Text(stringResource(R.string.class_examiners_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                else -> Section {
                    CheckRow(stringResource(R.string.class_see_attendance), stringResource(R.string.class_see_attendance_help), seeAttendance, !busy) { seeAttendance = it }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(stringResource(R.string.class_attendance_import), stringResource(R.string.class_attendance_import_help), attendanceImport, !busy) { attendanceImport = it }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(stringResource(R.string.class_many_days), stringResource(R.string.class_many_days_help), manyDays, !busy) { manyDays = it }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(stringResource(R.string.class_viewers_see_all), stringResource(R.string.class_viewers_see_all_help), viewersSeeAll, !busy) { viewersSeeAll = it }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(stringResource(R.string.class_reports_approval), stringResource(R.string.class_reports_approval_help), approval, !busy) { approval = it }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // For classes that must be held a number of times or hours in a term (owner: "every case"); a
                    // setting of the class, not of its timetable (owner, 2026-12-05).
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextInput(leastClasses.takeIf { it > 0 }?.toString().orEmpty(), { leastClasses = it.filter(Char::isDigit).take(3).toIntOrNull() ?: 0 },
                            stringResource(R.string.class_least_classes), kind = InputKind.Number, enabled = !busy, help = stringResource(R.string.class_least_help))
                        TextInput(leastHours.takeIf { it > 0 }?.toString().orEmpty(), { leastHours = it.filter(Char::isDigit).take(4).toIntOrNull() ?: 0 },
                            stringResource(R.string.class_least_hours), kind = InputKind.Number, enabled = !busy, help = stringResource(R.string.class_least_help))
                    }
                    if (existing != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CheckRow(stringResource(R.string.class_finished), stringResource(R.string.class_finished_help), finished, !busy) { finished = it }
                    }
                }
            }
            // A new class's first part leads on to the others (owner, 2026-12-01: "Done" read as if the class were finished).
            Button(onClick = done, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (existing == null) R.string.class_part_next else R.string.class_part_done))
            }
        }
        return
    }
    val changed = current(withPlan = false) != startState
    val leave: () -> Unit = when {
        // Live: a change not saved yet goes with leaving.
        live -> ({ if (existing != null && now != existing && valid) onLiveSave?.invoke(existing, known(now)); onCancel() })
        changed -> ({ leaving = true })
        else -> onCancel
    }
    fun save() {
        checked = true
        when {
            nameProblem != null -> part = PART_ABOUT
            linkProblem -> part = PART_TIMES
            teacherProblem != null -> part = PART_PEOPLE
            else -> onSave(known(current(withPlan = true)))
        }
    }
    if (leaving) {
        UnsavedChangesPage(name.ifBlank { stringResource(R.string.class_add) }, busy, notice, heading = { ClassHeading(it) },
            onSave = { leaving = false; save() }, onLeave = onCancel, onStay = { leaving = false })
        return
    }
    BackHandler(enabled = !busy, onBack = leave)
    val openWord = stringResource(R.string.org_open)
    val committee = groups.firstOrNull { it.id == runBy }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (live) add(ClassicRow.Line("live", stringResource(R.string.design_live)))
        else if (changed) add(ClassicRow.Line("unsaved",
            if (existing == null) stringResource(R.string.unsaved_new_line, stringResource(R.string.class_add_now)) else stringResource(R.string.unsaved_line)))
        if ((checked || live) && (nameProblem != null || teacherProblem != null)) add(ClassicRow.Line("problem",
            stringResource(nameProblem ?: teacherProblem!!), error = true, live = true))
        add(ClassicRow.Item(PART_ABOUT, stringResource(R.string.class_part_about), listOfNotNull(name.ifBlank { null },
            startsOn.ifBlank { null }?.let { Dates.shown(it) }).joinToString(". "), openWord) { part = PART_ABOUT })
        add(ClassicRow.Item(PART_TIMES, stringResource(R.string.class_part_times),
            timetableWords(current(withPlan = false)) ?: stringResource(R.string.class_slots_none), openWord) { part = PART_TIMES })
        add(ClassicRow.Item(PART_PEOPLE, stringResource(R.string.class_part_people), listOfNotNull(
            teachers.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_teachers_said, it) },
            pluralStringResource(R.plurals.class_students_count, students.size, students.size)).joinToString(" "), openWord) { part = PART_PEOPLE })
        add(ClassicRow.Item(PART_CARE, stringResource(R.string.class_part_care), listOfNotNull(
            committee?.let { stringResource(if (committeeKeeps) R.string.class_run_by_keeps_said else R.string.class_run_by_said, it.name) },
            if (keepers.isNotEmpty()) pluralStringResource(R.plurals.class_keepers_count, keepers.size, keepers.size) else null,
            if (monitors.size + monitorPositions.size > 0) pluralStringResource(R.plurals.class_monitors_count,
                monitors.size + monitorPositions.size, monitors.size + monitorPositions.size) else null,
            if (teacherAttendance) stringResource(R.string.class_teacher_attendance_said) else null
        ).joinToString(" ").ifBlank { stringResource(R.string.class_care_none) }, openWord) { part = PART_CARE })
        add(ClassicRow.Item(PART_SETTINGS, stringResource(R.string.class_part_settings), listOfNotNull(
            stringResource(if (seeAttendance) R.string.class_see_attendance_on else R.string.class_see_attendance_off),
            if (attendanceImport) stringResource(R.string.class_attendance_import_on) else null,
            if (manyDays) stringResource(R.string.class_many_days) else null,
            if (approval) stringResource(R.string.class_reports_approval) else null,
            if (finished) stringResource(R.string.class_finished_said) else null).joinToString(". "), openWord) { part = PART_SETTINGS })
        add(ClassicRow.Action("cancel", stringResource(if (live) R.string.class_back else R.string.notice_cancel), enabled = !busy, onClick = leave))
    }
    // A new class's Add stays at the top, out of the list, so it is one step away from any part (owner, 2026-12-02); a
    // class already made is saved as it changes, with nothing to press.
    ClassicPage(top = {
        ClassHeading(existing?.name ?: stringResource(R.string.class_add))
        if (!live) Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.class_add_now else R.string.notice_save))
        }
    }, rows = rows, focusId = backFrom)
}

/** "Attendance (20 points), Class tests (30 points)... Grades: A from 85, B from 70... You can change all of it later." */
@Composable
private fun planSaid(plan: AssessmentPlan): String {
    if (plan.parts.isEmpty()) return stringResource(R.string.class_start_empty_said)
    val parts = plan.parts.map { stringResource(R.string.class_part_weight, it.name, it.weight) }.joinToString(", ")
    val grades = plan.grades.sortedByDescending { it.from }.map { stringResource(R.string.class_grade_from_said, it.grade, it.from) }.joinToString(", ")
    return stringResource(R.string.class_start_said, parts, grades)
}

/** A new class's plan from the start chosen: the [usual] parts, nothing, or another class's, copied whole. */
private fun startPlanOf(start: String, others: List<SchoolClass>, usual: AssessmentPlan): AssessmentPlan = when (start) {
    START_USUAL -> usual
    START_EMPTY -> AssessmentPlan()
    else -> others.firstOrNull { it.id == start }?.plan ?: usual
}

private fun partTitle(part: String): Int = when (part) {
    PART_ABOUT -> R.string.class_part_about
    PART_TIMES -> R.string.class_part_times
    PART_PEOPLE -> R.string.class_part_people
    PART_CARE -> R.string.class_part_care
    else -> R.string.class_part_settings
}

private const val PART_ABOUT = "about"
private const val PART_TIMES = "times"
private const val PART_PEOPLE = "people"
private const val PART_CARE = "care"
private const val PART_SETTINGS = "settings"
