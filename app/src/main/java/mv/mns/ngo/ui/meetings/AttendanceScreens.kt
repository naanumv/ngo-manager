package mv.mns.ngo.ui.meetings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Attendance
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OfficeHolders
import mv.mns.ngo.data.OfficeHoldersSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.SelfServiceSource
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates

/*
 * Attendance pages (owner, 2026-11-11): each person sees their own; a group's leaders (those who record, plan or
 * chair its meetings) and those overseeing it see everyone's, with what stands out first. Words are plain and
 * official: "Present at 9 of 12 meetings (75%)".
 */

/** "Present at 9 of 12 meetings (75%). 2 sent apologies, 1 absent without notice, 1 came late." */
@Composable
internal fun recordWords(r: Attendance.Record): String = listOfNotNull(
    pluralStringResource(R.plurals.attendance_present_of, r.counted, r.present, r.counted, r.percent),
    listOfNotNull(
        r.apologies.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.attendance_apologies, it, it) },
        r.absent.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.attendance_absent, it, it) },
        r.late.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.attendance_late, it, it) }
    ).joinToString(", ").ifEmpty { null }?.let { "${it.replaceFirstChar { c -> c.uppercase() }}." }
).joinToString(" ")

/** A meeting in a few words: "2026/03, 15 Mar 2026, Planning the quiz". */
internal fun meetingName(m: Meeting): String = listOf(m.number, Dates.shown(m.date), m.title).filter { it.isNotBlank() }.joinToString(", ")

@Composable
private fun markWords(mark: Attendance.Mark): String = stringResource(when (mark) {
    Attendance.Mark.PRESENT -> R.string.attendance_mark_present
    Attendance.Mark.LATE -> R.string.attendance_mark_late
    Attendance.Mark.APOLOGIES -> R.string.attendance_mark_apologies
    Attendance.Mark.ABSENT -> R.string.attendance_mark_absent
})

/** Each meeting that counts for [r] and how they were marked, as rows ([prefix] keeps ids apart on one page). */
@Composable
internal fun meetingLines(r: Attendance.Record, prefix: String): List<ClassicRow> =
    r.lines.map { l -> ClassicRow.Line("$prefix-${l.meeting.id}", stringResource(R.string.attendance_line, meetingName(l.meeting), markWords(l.mark))) }

/** The year to start with: this year when it has meetings, else the newest that has ("" when none has). */
internal fun startYear(years: List<String>): String = Conditions.today().take(4).takeIf { it in years } ?: years.firstOrNull().orEmpty()

@Composable
private fun yearChoice(years: List<String>, year: String, onYear: (String) -> Unit, id: String = "year"): ClassicRow.Choice =
    ClassicRow.Choice(id, stringResource(R.string.attendance_year),
        years.map { it to it } + ("" to stringResource(R.string.attendance_every_year)), year, onYear)

/**
 * A group's attendance. [seesAll]: what stands out, then each person (opening to their meetings) and each meeting's
 * turnout; otherwise only this person's own ([myKeys]), so nobody sees another member's attendance by being in a group.
 */
@Composable
internal fun GroupAttendancePage(groupName: String, meetings: List<Meeting>, stints: List<Attendance.Stint>, myKeys: Set<String>,
                                 myName: String, seesAll: Boolean, onBack: () -> Unit) {
    val years = Attendance.years(meetings)
    var year by rememberSaveable { mutableStateOf(startYear(years)) }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    var showMeetings by rememberSaveable { mutableStateOf(mv.mns.ngo.ui.Display.sectionsOpen) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = Attendance.of(meetings, year)
    val records = if (seesAll) Attendance.records(stints, shown) else emptyList()
    val opened = records.firstOrNull { it.key == person }
    if (opened != null) {
        val back = { returnTo = "p-${opened.key}"; person = null }
        BackHandler(onBack = back)
        ClassicPage(top = { Heading(opened.name) }, rows = buildList {
            add(ClassicRow.Line("record", recordWords(opened)))
            addAll(meetingLines(opened, "m"))
            add(ClassicRow.Action("back", stringResource(R.string.attendance_back), onClick = back))
        })
        return
    }
    BackHandler(onBack = onBack)
    val rows = buildList {
        if (years.isNotEmpty()) add(yearChoice(years, year, { year = it }))
        if (shown.none { Attendance.counts(it) }) add(ClassicRow.Line("none", stringResource(R.string.attendance_none), tone = ClassicRow.EMPTY))
        else if (!seesAll) {
            val mine = Attendance.record(myKeys, myName, stints, shown)
            add(ClassicRow.Heading("h-mine", stringResource(R.string.attendance_yours)))
            if (mine.counted == 0) add(ClassicRow.Line("not-in", stringResource(R.string.attendance_not_in)))
            else { add(ClassicRow.Line("mine", recordWords(mine))); addAll(meetingLines(mine, "m")) }
        } else {
            val turnouts = Attendance.turnouts(stints, shown)
            val summary = Attendance.summary(records, turnouts)
            add(ClassicRow.Heading("h-notes", stringResource(R.string.attendance_stands_out)))
            if (summary.mostPresent.isNotEmpty()) add(ClassicRow.Line("most", stringResource(R.string.attendance_most,
                summary.mostPresent.map { stringResource(R.string.attendance_name_of, it.name, it.present, it.counted) }.joinToString("; "))))
            summary.best?.let { add(ClassicRow.Line("best", stringResource(R.string.attendance_best, meetingName(it.meeting), it.present, it.of, it.percent))) }
            summary.lowest?.let { add(ClassicRow.Line("lowest", stringResource(R.string.attendance_lowest, meetingName(it.meeting), it.present, it.of, it.percent))) }
            summary.missing.forEach { add(ClassicRow.Line("missing-${it.key}", stringResource(R.string.attendance_missing, it.name, it.missedInARow))) }
            add(ClassicRow.Line("fair", stringResource(R.string.attendance_fair)))
            add(ClassicRow.Heading("h-people", pluralStringResource(R.plurals.attendance_people, records.size, records.size)))
            records.forEach { r ->
                add(ClassicRow.Item("p-${r.key}", r.name, recordWords(r), stringResource(R.string.org_open)) { person = r.key })
            }
            add(ClassicRow.Heading("h-meetings", pluralStringResource(R.plurals.attendance_meetings, turnouts.size, turnouts.size)))
            add(ClassicRow.Action("meetings-show", stringResource(if (showMeetings) R.string.attendance_hide_meetings else R.string.attendance_show_meetings)) {
                showMeetings = !showMeetings
            })
            if (showMeetings) turnouts.sortedByDescending { it.meeting.date }.forEach { t ->
                add(ClassicRow.Line("t-${t.meeting.id}", stringResource(R.string.attendance_turnout, meetingName(t.meeting), t.present, t.of, t.percent)))
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_meetings), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.attendance_heading, groupName)) }, rows = rows, focusId = returnTo)
}

/** Whether [r]'s holder sees everyone's attendance in the group: its leaders, those overseeing it from outside, and those managing the organisation. */
internal fun seesAllAttendance(r: MeetingRights, m: Membership): Boolean =
    r.canRecord || r.canPlan || r.isChair || !r.inGroup || m.can(Permission.ManageOrganisation.id)

/** One person in one group: their keys in it, who was in it when, and its meetings; [record] for a year ("" every year). */
data class GroupAttendance(val groupId: String, val groupName: String, val name: String, val keys: Set<String>,
                                    val stints: List<Attendance.Stint>, val meetings: List<Meeting>) {
    internal fun record(year: String): Attendance.Record = Attendance.record(keys, name, stints, Attendance.of(meetings, year))
}

/**
 * One person's attendance in each group whose meetings [membership]'s holder ([viewerEmail]) may read, live; null while
 * loading. The person: by [email] and [memberId] ([person]: their record, for a group of all members). [leadingOnly]:
 * only groups whose whole attendance the viewer sees (someone else's page), never one they are merely in.
 */
@Composable
internal fun rememberAttendance(membership: Membership, viewerEmail: String, name: String, email: String?, memberId: String?,
                                person: Person?, leadingOnly: Boolean): List<GroupAttendance>? {
    val orgId = membership.orgId
    var groups by remember(orgId) { mutableStateOf<List<Group>?>(null) }
    var holders by remember(orgId) { mutableStateOf(OfficeHolders()) }
    var meetings by remember(orgId) { mutableStateOf<Map<String, List<Meeting>>>(emptyMap()) }
    LaunchedEffect(orgId) { GroupsSource().watchList(orgId).collect { answer -> groups = answer.getOrNull() ?: groups ?: emptyList() } }
    LaunchedEffect(orgId) { OfficeHoldersSource().watchAll(orgId).collect { answer -> answer.getOrNull()?.let { holders = it } } }
    // To read a group of all members' rule (which members it takes), only when one has a rule.
    var form by remember(orgId) { mutableStateOf<mv.mns.ngo.data.MemberForm?>(null) }
    val needsForm = groups.orEmpty().any { it.allMembers && it.memberConditions.isNotEmpty() }
    LaunchedEffect(orgId, needsForm) { if (needsForm) mv.mns.ngo.data.PeopleSource().watchForm(orgId).collect { a -> a.getOrNull()?.let { form = it } } }
    val all = groups
    val me = AccessEntry(viewerEmail, true, membership.owner, membership.permissions, position = membership.position)
    val shown = all.orEmpty().filter { g ->
        g.seesWork(me, all.orEmpty()) && (!leadingOnly ||
            seesAllAttendance(mv.mns.ngo.ui.access.meetingRights(g, g.byPosition(holders.now), membership, viewerEmail, me), membership))
    }.mapNotNull { g -> Attendance.myKeys(g, holders, email, memberId).takeIf { it.isNotEmpty() }?.let { g to it } }
    val ids = shown.map { it.first.id }
    LaunchedEffect(orgId, ids) {
        coroutineScope {
            // A group whose meetings cannot be read counts as having none, so the page never waits for ever.
            ids.forEach { id -> launch { MeetingsSource().watchList(orgId, id).collect { answer -> meetings = meetings + (id to answer.getOrNull().orEmpty()) } } }
        }
    }
    if (all == null || ids.any { it !in meetings }) return null
    return shown.map { (g, keys) ->
        val stints = Attendance.stintsOf(g, holders, null) + listOfNotNull(person?.takeIf { g.takesMember(it, form) }?.let { Attendance.memberStint(it) })
        GroupAttendance(g.id, g.name, name, keys, stints, meetings[g.id].orEmpty())
    }
}

/**
 * A person's attendance in every group shown, as rows: a heading ([heading], or none), the year, one summary line per
 * group, and "Show each meeting" to open them ([shown], kept by the page). Null [groups]: still loading.
 */
@Composable
internal fun attendanceRows(heading: String?, groups: List<GroupAttendance>?, year: String?, onYear: (String) -> Unit,
                            shown: Boolean, onShow: (Boolean) -> Unit): List<ClassicRow> = buildList {
    heading?.let { add(ClassicRow.Heading("h-attendance", it)) }
    if (groups == null) { add(ClassicRow.Line("attendance-working", stringResource(R.string.working), tone = ClassicRow.WAIT)); return@buildList }
    // The years with meetings that count for this person, in any of the groups.
    val years = Attendance.years(groups.flatMap { g -> g.record("").lines.map { it.meeting } })
    val chosen = year ?: startYear(years)
    if (years.isNotEmpty()) add(yearChoice(years, chosen, onYear, "attendance-year"))
    val counted = groups.map { it to it.record(chosen) }.filter { it.second.counted > 0 }
    if (counted.isEmpty()) { add(ClassicRow.Line("attendance-none", stringResource(R.string.attendance_none_any), tone = ClassicRow.EMPTY)); return@buildList }
    counted.forEach { (g, r) -> add(ClassicRow.Line("att-${g.groupId}", stringResource(R.string.attendance_group, g.groupName, recordWords(r)))) }
    add(ClassicRow.Action("attendance-show", stringResource(if (shown) R.string.attendance_hide_meetings else R.string.attendance_show_meetings)) { onShow(!shown) })
    if (shown) counted.forEach { (g, r) ->
        add(ClassicRow.Heading("h-att-${g.groupId}", g.groupName))
        addAll(meetingLines(r, "am-${g.groupId}"))
    }
}

/** Menu, My attendance: this person's attendance in each group they are or were in (owner, 2026-11-11). */
@Composable
internal fun MyAttendanceArea(membership: Membership, email: String, name: String, memberId: String?, onBack: () -> Unit) {
    var person by remember(memberId) { mutableStateOf<Person?>(null) }
    LaunchedEffect(membership.orgId, memberId) {
        if (memberId != null) SelfServiceSource().watchMyRecord(membership.orgId, memberId).collect { answer -> answer.getOrNull()?.let { person = it.first } }
    }
    val groups = rememberAttendance(membership, email, person?.name ?: name, email, memberId, person, leadingOnly = false)
    var year by rememberSaveable { mutableStateOf<String?>(null) }
    var shown by rememberSaveable { mutableStateOf(mv.mns.ngo.ui.Display.sectionsOpen) }
    BackHandler(onBack = onBack)
    ClassicPage(top = { Heading(stringResource(R.string.attendance_mine_heading)) }, rows =
        attendanceRows(null, groups, year, { year = it }, shown, { shown = it }) +
            ClassicRow.Action("back", stringResource(R.string.menu_back), onClick = onBack))
}
