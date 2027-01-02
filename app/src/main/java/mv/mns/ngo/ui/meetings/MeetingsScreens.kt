package mv.mns.ngo.ui.meetings

import mv.mns.ngo.ui.forWords
import mv.mns.ngo.ui.inOwnDirection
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Discussed
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FollowUp
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.neededOf
import mv.mns.ngo.data.MeetingNotice
import mv.mns.ngo.data.MeetingsImport
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.SharedMeeting
import mv.mns.ngo.data.VoteOption
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.rememberLiveForm
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import androidx.compose.ui.platform.LocalUriHandler
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.TimeChoice
import mv.mns.ngo.ui.access.quorumWords
import mv.mns.ngo.ui.spoken

/** A group's meetings as loaded from the server. */
sealed interface MeetingsList {
    data object Loading : MeetingsList
    data class Loaded(val list: List<Meeting>) : MeetingsList
    data class Problem(val message: Int) : MeetingsList
}

@Composable
internal fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

@Composable
internal fun kindName(kind: String): String = stringResource(
    when (kind) {
        Meeting.SPECIAL -> R.string.meeting_kind_special
        Meeting.ANNUAL -> R.string.meeting_kind_annual
        Meeting.OTHER -> R.string.meeting_kind_other
        else -> R.string.meeting_kind_ordinary
    }
)

/**
 * Short pieces said as sentences: "Special meeting. Present: 2 of 5. 0 decisions." Each piece's own full stop is
 * taken off first, so none ends in two (reviewer, 2026-12-27: "Approved.."), in either language.
 */
internal fun sentences(parts: List<String>): String = parts.map { it.trim().trimEnd('.', '۔', ' ') }.filter { it.isNotEmpty() }
    .joinToString(". ").let { if (it.isEmpty()) it else "$it." }

/** "Quorum met: 30 present, 26 needed", or not met; null when the group has no quorum. */
@Composable
internal fun quorumLine(present: Int, needed: Int): String? {
    if (needed <= 0) return null
    return stringResource(if (present >= needed) R.string.meeting_quorum_met else R.string.meeting_quorum_not_met, present, needed)
}

/**
 * "Held together with Education committee, Ministry of Education." for a joint meeting (owner, 2026-12-26), "" for
 * others: the committees taking part by their names in [groups], then the outside organisations.
 */
@Composable
internal fun jointWords(groups: List<Group>): (Meeting) -> String {
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    return { m ->
        if (m.jointWith.isEmpty() && m.outsideOrgs.isEmpty()) ""
        else res.getString(R.string.meeting_joint_with, (m.jointWith.mapNotNull { id -> groups.firstOrNull { it.id == id }?.name } + m.outsideOrgs).joinToString(", "))
    }
}

/** "Prepare the camp budget: Ali, by 15 Nov 2026" */
@Composable
private fun followUpWords(f: FollowUp, decisions: List<Decision> = emptyList()): String = listOfNotNull(
    f.what,
    f.who.ifBlank { null },
    f.due.ifBlank { null }?.let { stringResource(R.string.follow_up_by, Dates.shown(it)) },
    // Carrying out a decision: its number, as the decisions are numbered on the same page.
    decisions.indexOfFirst { it.id == f.decision }.takeIf { it >= 0 }?.let { stringResource(R.string.follow_up_for_decision, it + 1) }
).joinToString(", ")

/**
 * A committee's tasks as its meetings show them (owner, 2026-12-18): a meeting's follow-ups are tasks, the same records
 * as in Tasks. [canGive]: this person gives tasks in the committee; [onGive] opens a task filled in from a meeting and
 * one of its decisions (or none); [onOpen] opens a task.
 */
class MeetingTasks(val tasks: List<mv.mns.ngo.data.WorkTask>, val canGive: Boolean,
                   val onGive: (Meeting, mv.mns.ngo.data.Decision?) -> Unit, val onOpen: (String) -> Unit)

/** What this person may do with a group's meetings, worked out from the group (see GroupsArea). */
data class MeetingRights(
    /** Records its meetings: in it with "Record meetings", or holding a place that chairs or takes the minutes. */
    val canRecord: Boolean,
    /** In the group: reads its drafts and asks for corrections. */
    val inGroup: Boolean,
    /** Plans and announces its meetings (its planners; none chosen: those who record). */
    val canPlan: Boolean,
    /** Chairs its meetings: approves notices and asks the planners for meetings. */
    val isChair: Boolean,
    /** Takes its minutes: adds decisions during a live meeting (and marks attendance, if the group says so). */
    val isMinuteTaker: Boolean,
    /** Starts a planned meeting live: its chairs; with none chosen, those who record its meetings. */
    val canStart: Boolean,
    /** Keys of those who may chair; empty: anyone present. */
    val chairKeys: Set<String>,
    /**
     * Each person's position here (key -> its name), so a chair is written with it, "Raees Hussain Shareef" (owner,
     * 2026-12-29): a position in the group, or the organisation position that brings them in.
     */
    val titles: Map<String, String> = emptyMap(),
    /** Who approves its meetings (emails), and how many must. */
    val approvers: List<String>,
    val approvalsNeeded: Int,
    /** The group needs no approval: a meeting is approved as recorded. */
    val noApproval: Boolean,
    val myEmail: String,
    val myName: String,
    /** My position here, "" for none. */
    val myTitle: String = ""
) {
    /** My name as a chair is written. */
    val myChairName: String get() = if (myTitle.isBlank()) myName else "$myTitle $myName"

    /** [name] with the position of the person [key], when they hold one here. */
    fun titled(key: String, name: String): String = titles[key]?.takeIf { it.isNotBlank() }?.let { "$it $name" } ?: name
}

/**
 * A group's meetings, for those who see its work: notices not yet out (for its planners and
 * chairs), coming ones and held ones, the follow-ups still open, and one meeting to read, plan,
 * record, approve or correct. [people] are who can be marked present (key, name); [startMeeting]:
 * a meeting to open at once (from Home).
 */
@Composable
fun MeetingsArea(
    orgId: String,
    group: Group,
    people: List<Pair<String, String>>,
    rights: MeetingRights,
    actor: Actor,
    onBack: () -> Unit,
    startMeeting: String? = null,
    /** A link shared into the app: a new meeting is planned with it as its online link, for those who plan (owner, 2026-12-16). */
    planLink: String? = null,
    /** key -> email of those who use the app (those present vote in a live meeting). */
    emails: Map<String, String> = emptyMap(),
    /** Brings in past meetings from a file: those who record its meetings and manage the organisation (the rules agree). */
    canImport: Boolean = false,
    /** The organisation's owner: may bring in a group's past meetings without recording its meetings. */
    ownerImports: Boolean = false,
    /** Whether this person is in the group (not only overseeing it). */
    inGroup: Boolean = false,
    /**
     * Writing a note for this committee about a joint meeting: the committee keeping it, the meeting's name and id;
     * null where this person cannot post the committee's notes.
     */
    onCommitteeNote: ((keeper: String, name: String, meetingId: String) -> Unit)? = null,
    myName: String = "",
    /** The organisation's other groups, whose planned meetings a new one is checked against (see [Clashes]). */
    otherGroups: List<Group> = emptyList(),
    /** Who was in the group when, for attendance (see [Attendance.stintsOf]); this person's own keys in it. */
    stints: List<mv.mns.ngo.data.Attendance.Stint> = emptyList(),
    /** The same for another committee (one taking part in a joint meeting), to count its members on the meeting's day. */
    stintsFor: (Group) -> List<mv.mns.ngo.data.Attendance.Stint> = { emptyList() },
    myKeys: Set<String> = emptySet(),
    /** Sees everyone's attendance (its leaders and those overseeing it), not only their own. */
    seesAllAttendance: Boolean = false,
    /** Its tasks, where the organisation has Tasks: they are the meetings' follow-ups. */
    tasks: MeetingTasks? = null,
    /** Another group's people and the emails of those who use the app (key -> email): for joint meetings. */
    peopleOf: (Group) -> List<Pair<String, String>> = { emptyList() },
    emailsOf: (Group) -> Map<String, String> = { emptyMap() },
    /** Inviting from outside the committee when planning or recording (owner, 2026-12-30); null: not offered. */
    invites: InviteSetup? = null,
    /** Everyone kept that this person may see (id, name): members and People's groups, so a guest is linked to who they are. */
    knownPeople: List<Pair<String, String>> = emptyList(),
    /**
     * For those who record activities: a held meeting offers to become one (reviewer, 2026-12-21), with the activity
     * already filled in from it (owner, 2026-12-27).
     */
    onToActivity: ((Meeting, mv.mns.ngo.data.Activity) -> Unit)? = null,
    /**
     * Activities is on but this person cannot record activities: its chairs and those who record its meetings send a
     * held meeting there instead, to be added by those who can (owner, 2026-12-27).
     */
    sendsToActivities: Boolean = false,
    source: MeetingsSource = MeetingsSource()
) {
    mv.mns.ngo.ui.SeenHere(mv.mns.ngo.Notifications.groupTopic(orgId, group.id))
    var state by remember { mutableStateOf<MeetingsList>(MeetingsList.Loading) }
    // The meeting being held live, when this person is in it.
    var liveOf by remember { mutableStateOf<String?>(null) }
    var cancelling by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var notices by remember { mutableStateOf<List<MeetingNotice>>(emptyList()) }
    // What is open: a meeting (its page, or its form when [form] is set), or a notice not yet out.
    var open by remember { mutableStateOf<Meeting?>(null) }
    var openNotice by remember { mutableStateOf<MeetingNotice?>(null) }
    var form by remember { mutableStateOf<String?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var correcting by remember { mutableStateOf(false) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    val today = Conditions.today()
    val template = minutesTemplateOf(group.minutesTemplate, group.offerAbstain)
    val context = androidx.compose.ui.platform.LocalContext.current
    /** The people of the committees taking part in a joint meeting ([ids]), as this group knows them. */
    fun jointPeople(ids: List<String>) = ids.mapNotNull { id -> otherGroups.firstOrNull { it.id == id } }.flatMap(peopleOf)
    /** Everyone who can be marked at [m]: the group's people and, at a joint meeting, those of the committees taking part, each once. */
    fun peopleAt(m: Meeting) = (people + jointPeople(m.jointWith)).distinctBy { it.first }
    /**
     * Who was in [g] on [m]'s day, for its attendance and quorum (reviewer, 2026-12-27): a past meeting's figures never
     * change when people join or leave afterwards.
     */
    fun membersAt(m: Meeting, g: Group): List<Pair<String, String>> = mv.mns.ngo.data.Attendance.membersOn(
        if (g.id == group.id) stints else stintsFor(g), m.date, m.present + m.apologies, if (g.id == group.id) people else peopleOf(g))
    /** Everyone counted at [m]: this committee's members that day and, at a joint meeting, each other committee's. */
    fun countedAt(m: Meeting): List<Pair<String, String>> = (membersAt(m, group) +
        m.jointWith.mapNotNull { j -> otherGroups.firstOrNull { it.id == j } }.flatMap { membersAt(m, it) }).distinctBy { it.first }
    /** "Held together with ..." for a joint meeting, or "". */
    val togetherWords = jointWords(otherGroups + group)
    // Joint meetings other committees keep that this one takes part in (owner, 2026-12-26).
    var joint by remember { mutableStateOf<List<mv.mns.ngo.data.JointMeeting>>(emptyList()) }
    LaunchedEffect(group.id) { source.watchJoint(orgId, group.id).collect { a -> a.getOrNull()?.let { joint = it } } }
    var jointOpen by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(group.id, reload) {
        source.watchList(orgId, group.id).collect { answer ->
            state = answer.fold({ MeetingsList.Loaded(it) }, { MeetingsList.Problem(messageForDatabaseError(it)) })
        }
    }
    // Notices not yet out are for the planners and chairs only (the database rules agree).
    LaunchedEffect(group.id, reload, rights.canPlan, rights.isChair) {
        if (rights.canPlan || rights.isChair) source.watchNotices(orgId, group.id).collect { answer -> answer.getOrNull()?.let { notices = it } }
    }
    val meetings = (state as? MeetingsList.Loaded)?.list.orEmpty()
    val names = people.toMap() + jointPeople(meetings.flatMap { it.jointWith }.distinct()).toMap()
    // Planned meetings of every group from today on, live: whose time they take.
    var plannedTimes by remember { mutableStateOf<List<mv.mns.ngo.data.Clashes.Busy>>(emptyList()) }
    val busyGroups = otherGroups.map { it.id } + group.id
    LaunchedEffect(busyGroups, reload) { source.watchBusyTimes(orgId, busyGroups, today).collect { plannedTimes = it } }
    val usual = mv.mns.ngo.data.Clashes.usualLength(meetings)
    /** Whose time [m] takes while planned: the group's people (everyone, in a group of all members). */
    fun busyOf(m: Meeting) = mv.mns.ngo.data.Clashes.of(group.id, m, people.map { it.first }, group.allMembers, usual)
    val clashCheck = ClashCheck(plannedTimes, names, (otherGroups + group).associate { it.id to it.name }) { d, tm ->
        busyOf(Meeting(open?.id ?: openNotice?.id ?: "", d, tm, held = false))
    }
    // The meeting asked for from Home, opened once the list has come.
    var pending by remember { mutableStateOf(startMeeting) }
    // Opened from Home: Back from that meeting goes straight back to Home (owner, 2026-11-02).
    val fromHome = remember { startMeeting }
    LaunchedEffect(state, pending, notices) {
        val list = (state as? MeetingsList.Loaded)?.list ?: return@LaunchedEffect
        val id = pending ?: return@LaunchedEffect
        // A notice waiting for approval opened from Inbox is the notice, even when the meeting it changes is out already.
        notices.firstOrNull { it.id == id }?.let { openNotice = it; pending = null; return@LaunchedEffect }
        list.firstOrNull { it.id == id }?.let { isNew = false; form = null; open = it }
        // Notices are read apart, by planners and chairs only: one not read yet may still come.
        if (!(rights.canPlan || rights.isChair) || notices.isNotEmpty() || list.any { it.id == id }) pending = null
    }

    fun minutesOf(m: Meeting, outside: Boolean) = Minutes.write(template, m, group.name, peopleAt(m).toMap(), Dates.inMinutes(template.dateStyle), outside,
        tasks?.tasks.orEmpty().filter { it.source?.meeting == m.id }, together = togetherWords(m))
    /** What those outside the group get of [m]: who came by name, and once approved its shared decisions and minutes. */
    // Those present are the group's people by key; a past meeting brought in may also name people no longer in it.
    fun outsideOf(m: Meeting) = MeetingsSource.sharedOf(m, group, m.present.mapNotNull { names[it] ?: it.takeIf { m.imported } }, minutesOf(m, outside = true))
    fun act(done: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(done, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }
    /** [edited] as it is saved: numbered once official and held, and approved, sent back for approval or kept as it was. */
    // Guests are people (owner, 2026-12-30): each linked to who they are, or made a person in Guests with the meeting.
    val known = remember(knownPeople) { mv.mns.ngo.data.MeetingGuests.known(knownPeople) }
    // Meetings recorded before guests were people have their guests linked once, by one who records them, a few at a
    // time; nothing else of them changes. Waits for People to be read, so nobody already kept is made again.
    val unlinkedMeetings = meetings.filter { mv.mns.ngo.data.MeetingGuests.unlinked(it).isNotEmpty() }.map { it.id }
    LaunchedEffect(unlinkedMeetings, known, rights.canRecord) {
        if (!rights.canRecord || knownPeople.isEmpty()) return@LaunchedEffect
        // People's groups are read one after another: wait until they settle (a change starts this again).
        kotlinx.coroutines.delay(3000)
        meetings.filter { it.id in unlinkedMeetings && GuestsLinked.firstTime(orgId, it.id) }.take(20).forEach { m ->
            val (linked, made) = mv.mns.ngo.data.MeetingGuests.linked(m, m.guestIds, known) { source.newPersonId(orgId) }
            if (linked.guestIds != m.guestIds) source.linkGuests(orgId, group, m, linked.guestIds, made, actor)
        }
    }
    var newGuests by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    fun prepared(edited: Meeting, before: Meeting): Meeting {
        val (linked, made) = mv.mns.ngo.data.MeetingGuests.linked(edited, before.guestIds, known) { source.newPersonId(orgId) }
        newGuests = made
        var m = linked
        // Numbered by date among the year's official meetings; a past meeting recorded later moves the later ones on.
        if (m.held && m.official) m = m.copy(number = Meeting.numbering(meetings, m).first)
        if (!isNew) m = m.afterEdit(before, rights.approvers, rights.approvalsNeeded)
        if (m.held && rights.noApproval) m = m.copy(status = Meeting.APPROVED)
        return m
    }
    // Importing past meetings: the import page or the imports done; the id of an import stays while its page is open.
    var importing by remember { mutableStateOf<String?>(null) }
    val importId = remember(importing) { java.util.UUID.randomUUID().toString().replace("-", "").take(12) }
    when (importing) {
        IMPORT -> {
            BackHandler(enabled = !busy) { importing = null }
            MeetingsImportPage(group, people, meetings, importId, today, busy, notice,
                membersOn = { date, marked -> mv.mns.ngo.data.Attendance.membersOn(stints, date, marked, people).size },
                minutesOf = { minutesOf(it, outside = false) },
                newId = { source.newId(orgId, group.id) },
                onImport = { list ->
                    // Numbered by date among the year's official meetings, unless the file gave a number.
                    val numbered = list.sortedWith(compareBy({ it.date }, { it.time })).fold(emptyList<Meeting>()) { done, m ->
                        done + if (m.number.isNotEmpty()) m else m.copy(number = Meeting.numbering(meetings + done, m).first)
                    }
                    act(R.string.meetings_imported, { source.importMeetings(orgId, group, numbered, ::outsideOf, actor) }) { importing = null }
                },
                onBack = { importing = null })
            return
        }
        IMPORTS -> {
            BackHandler(enabled = !busy) { importing = null }
            MeetingImportsPage(group, MeetingsImport.batches(meetings), busy, notice,
                onUndo = { list -> act(R.string.meetings_import_undone, { source.undoImport(orgId, group, list, actor) }) {} },
                onBack = { importing = null })
            return
        }
    }
    var attendance by rememberSaveable { mutableStateOf(false) }
    if (attendance) {
        GroupAttendancePage(group.name, meetings, stints, myKeys, rights.myName, seesAllAttendance,
            onBack = { attendance = false; returnTo = ATTENDANCE })
        return
    }
    fun closeAll() { open?.let { returnTo = it.id }; openNotice?.let { returnTo = "n-${it.id}" }; open = null; openNotice = null; form = null; correcting = false; cancelling = false }

    liveOf?.let { id ->
        val liveJoint = meetings.firstOrNull { it.id == id }?.jointWith.orEmpty()
        LiveMeetingArea(orgId, group, id, (people + jointPeople(liveJoint)).distinctBy { it.first },
            liveJoint.mapNotNull { j -> otherGroups.firstOrNull { it.id == j } }.fold(emails) { all, g -> emailsOf(g) + all }, rights, actor, ::outsideOf,
            nextNumber = { m -> Meeting.nextNumber(meetings, m.date) },
            quorums = (listOf(group to people) + liveJoint.mapNotNull { j -> otherGroups.firstOrNull { it.id == j } }.map { g -> g to peopleOf(g) })
                .associate { (g, its) -> g.id to g.quorum.needed(its.size) }.filterValues { it > 0 },
            onBack = { returnTo = id; liveOf = null }, source = source,
            committees = if (liveJoint.isEmpty()) emptyList() else listOf(Triple(group.id, group.name, people.map { it.first }.toSet())) +
                liveJoint.mapNotNull { j -> otherGroups.firstOrNull { it.id == j } }.map { g -> Triple(g.id, g.name, peopleOf(g).map { it.first }.toSet()) })
        return
    }

    // A notice not yet out: its page (approve, change, drop) or its form.
    openNotice?.let { n ->
        if (form == null) {
            BackHandler(enabled = !busy) { closeAll() }
            NoticeView(n, group, rights, busy, notice, current = meetings.firstOrNull { it.id == n.id && n.state == MeetingNotice.WAITING },
                onApprove = { act(R.string.meeting_announced, { source.announce(orgId, group, n.meeting, actor, busyOf(n.meeting)) }) { closeAll() } },
                onChange = { notice = null; form = if (n.state == MeetingNotice.ASKED && rights.isChair && !rights.canPlan) FORM_ASK else FORM_PLAN },
                onDrop = { act(R.string.meeting_notice_dropped, { source.dropNotice(orgId, group, n, actor) }) { closeAll() } },
                onBack = { closeAll() })
            return
        }
        BackHandler(enabled = !busy) { form = null }
        key(n.id, form) {
            val asking = form == FORM_ASK
            // Announced as the chair asked, or by a chair, it needs no approval again.
            MeetingPage(n.meeting, group, people, rights, form ?: FORM_PLAN, clashCheck = clashCheck,
                stringResource(if (asking) R.string.meeting_ask_send else R.string.meeting_announce), busy, notice,
                onSave = { edited ->
                    when {
                        asking -> act(R.string.meeting_asked, { source.saveNotice(orgId, group, n.copy(meeting = edited, asked = edited), actor) }) { closeAll() }
                        group.noticeApproval && !rights.isChair && !MeetingNotice.keepsAsked(edited, n.asked) ->
                            act(R.string.meeting_notice_waiting, { source.saveNotice(orgId, group,
                                n.copy(state = MeetingNotice.WAITING, meeting = edited, preparedBy = rights.myName), actor) }) { closeAll() }
                        else -> act(R.string.meeting_announced, { source.announce(orgId, group, edited, actor, busyOf(edited)) }) { closeAll() }
                    }
                },
                onSend = null, minutesOf = { minutesOf(it, outside = false) }, onBack = { form = null }, followUpsAreTasks = tasks != null,
                stored = notices.firstOrNull { it.id == n.id }?.meeting, otherGroups = otherGroups, membersOn = { date, marked -> mv.mns.ngo.data.Attendance.membersOn(stints, date, marked, people).size },
                jointPeople = ::jointPeople, invites = invites, committeeEmails = emails.values)
        }
        return
    }

    // A joint meeting another committee keeps: read here as its minutes, live (changed only where it is kept).
    joint.firstOrNull { it.id == jointOpen }?.let { j ->
        BackHandler { returnTo = "j-${j.id}"; jointOpen = null }
        var kept by remember(j.id) { mutableStateOf<Meeting?>(null) }
        LaunchedEffect(j.id) { source.watchOne(orgId, j.from, j.id).collect { a -> a.getOrNull()?.let { kept = it } } }
        val keeper = otherGroups.firstOrNull { it.id == j.from }
        val m = kept
        MinutesPage(stringResource(R.string.meeting_heading, j.fromName),
            if (m == null) listOf(stringResource(R.string.working)) else minutesTemplateOf(keeper?.minutesTemplate, keeper?.offerAbstain ?: true).let { kt ->
                Minutes.write(kt, m, j.fromName, ((keeper?.let(peopleOf) ?: emptyList()) + jointPeople(m.jointWith - group.id) + people).distinctBy { it.first }.toMap(),
                    Dates.inMinutes(kt.dateStyle), outside = false, together = togetherWords(m))
            },
            if (m == null || m.approved) null else stringResource(R.string.minutes_draft_note), onBack = { returnTo = "j-${j.id}"; jointOpen = null },
            extra = listOfNotNull(onCommitteeNote?.let { write -> committeeNoteRow(group.name) {
                write(j.from, m?.let { meetingName(it) } ?: listOf(Dates.shown(j.date), j.title).filter { it.isNotBlank() }.joinToString(", "), j.id)
            } }))
        return
    }

    open?.let { opened ->
        // Viewed as it is now (it may have started, ended or been approved since it was opened);
        // a form keeps what it was opened with ("Record it" opens it already marked as held).
        val meeting = if (form == null) meetings.firstOrNull { it.id == opened.id } ?: opened else opened
        if (form == null) {
            val leave = { if (opened.id == fromHome) onBack() else closeAll() }
            BackHandler(enabled = !busy) { leave() }
            if (cancelling) {
                BackHandler { cancelling = false }
                CancelPage(group, past = meeting.date < today, busy = busy, notice = notice, onCancelMeeting = { reason ->
                    act(R.string.meeting_called_off, { source.changeLive(orgId, group, meeting.id, actor, "meeting.cancelled") { m ->
                        m.copy(notHeld = true, notHeldReason = reason)
                    } }) { cancelling = false }
                }, onBack = { cancelling = false })
                return
            }
            if (correcting) {
                BackHandler { correcting = false }
                CorrectionPage(group, busy, notice, onSend = { text ->
                    act(R.string.meeting_correction_sent, { source.askCorrection(orgId, group, meeting.id, rights.myName, text, actor) }) { correcting = false }
                }, onCancel = { correcting = false })
                return
            }
            // Whether it is in Activities already, followed live, only for those it is offered to.
            var inActivities by remember(meeting.id) { mutableStateOf<Boolean?>(null) }
            if (onToActivity != null && meeting.held) LaunchedEffect(meeting.id) {
                mv.mns.ngo.data.ActivitiesSource().watchFromMeeting(orgId, "${group.id}/${meeting.id}").collect { a -> a.getOrNull()?.let { inActivities = it } }
            }
            // Sent by this person and still waiting to be added, for those who send it rather than add it.
            val sends = onToActivity == null && sendsToActivities && (rights.canRecord || rights.isChair)
            var sentByMe by remember(meeting.id) { mutableStateOf<Boolean?>(null) }
            if (sends && meeting.held) LaunchedEffect(meeting.id) {
                mv.mns.ngo.data.ActivitiesSource().watchMyRequest(orgId, "${group.id}/${meeting.id}").collect { a -> a.getOrNull()?.let { sentByMe = it } }
            }
            val decisionsHeading = stringResource(R.string.minutes_heading_decisions)
            val discussedHeading = stringResource(R.string.discussed_heading)
            val heading = stringResource(R.string.meeting_heading, group.shownName)
            fun draft() = mv.mns.ngo.data.ActivityRules.fromMeeting(meeting, group.id, heading, peopleAt(meeting), decisionsHeading, discussedHeading)
            val toActivities = when {
                onToActivity != null -> ActivityLink(inActivities, onAdd = { onToActivity(meeting, draft()) })
                sends -> ActivityLink(sent = sentByMe, onSend = {
                    act(R.string.meeting_sent_to_activities_done, {
                        mv.mns.ngo.data.ActivitiesSource().sendRequest(orgId, draft(), group.name, rights.myName, actor)
                    }) {}
                })
                else -> null
            }
            // Once approved, those who do not record it read it as its minutes. Whoever may add activities still finds
            // "Add to Activities" there (owner, 2026-12-27: the owner, not the committee's minute taker, never saw it).
            if (meeting.held && meeting.approved && !rights.canRecord) {
                MinutesPage(stringResource(R.string.meeting_heading, group.shownName), minutesOf(meeting, outside = false), null, onBack = { closeAll() },
                    first = activityRow(meeting, toActivities, busy), headings = template.headings)
                return
            }
            // Apologies before it is held: one's own, live; everyone's for those who plan, chair or record its meetings.
            val answersApologies = rights.canPlan || rights.canRecord || rights.isChair
            var myApology by remember(meeting.id) { mutableStateOf<mv.mns.ngo.data.Apology?>(null) }
            var allApologies by remember(meeting.id) { mutableStateOf<List<mv.mns.ngo.data.Apology>?>(null) }
            LaunchedEffect(meeting.id, meeting.held) {
                if (!meeting.held && inGroup) source.watchMyApology(orgId, group.id, meeting.id, rights.myEmail).collect { r -> r.onSuccess { myApology = it } }
            }
            LaunchedEffect(meeting.id, meeting.held, answersApologies) {
                if (!meeting.held && answersApologies) source.watchApologies(orgId, group.id, meeting.id).collect { r -> r.onSuccess { allApologies = it } }
            }
            val excused = mv.mns.ngo.data.Apology.acceptedKeys(allApologies.orEmpty(), emails)
            MeetingView(meeting, group, peopleAt(meeting), rights, busy, notice,
                apologies = Apologies(myApology, inGroup, if (answersApologies) allApologies.orEmpty() else null,
                    onSend = { reason -> act(R.string.apology_sent, { source.sendApology(orgId, group.id, meeting.id, reason, rights.myName, actor) }) {} },
                    onWithdraw = { act(R.string.apology_withdrawn, { source.withdrawApology(orgId, group.id, meeting.id, actor) }) {} },
                    onAnswer = { a, yes -> act(if (yes) R.string.apology_accepted_done else R.string.apology_declined_done,
                        { source.answerApology(orgId, group.id, meeting.id, a.email, yes, actor) }) {} }),
                counted = countedAt(meeting), membersOf = { g -> membersAt(meeting, g) },
                toActivities = toActivities,
                onCommitteeNote = onCommitteeNote?.takeIf { meeting.jointWith.isNotEmpty() }?.let { write -> { write(group.id, meetingName(meeting), meeting.id) } },
                jointGroups = meeting.jointWith.mapNotNull { j -> otherGroups.firstOrNull { it.id == j } }, peopleOf = peopleOf,
                tasks = tasks,
                minutes = { minutesOf(meeting, outside = false) },
                onApprove = { act(R.string.meeting_approved_done, { source.approve(orgId, group, meeting.id, ::outsideOf, actor) }) { closeAll() } },
                onCorrection = { notice = null; correcting = true },
                onChange = if (!meeting.live && ((meeting.held && rights.canRecord) || (!meeting.held && (rights.canRecord || rights.canPlan)))) ({
                    notice = null; form = if (rights.canRecord) FORM_RECORD else FORM_PLAN
                }) else null,
                onStart = if (rights.canStart && !meeting.held && !meeting.live && !meeting.notHeld) ({
                    act(R.string.live_started, { source.changeLive(orgId, group, meeting.id, actor, mv.mns.ngo.data.MeetingsSource.STARTED) { m ->
                        // Accepted apologies are marked already (owner, 2026-12-29).
                        m.copy(live = true, runner = rights.myEmail, runnerName = rights.myName, chair = rights.myChairName, date = today, time = clockNow(),
                            apologies = (m.apologies + excused).distinct())
                    } }) { liveOf = meeting.id }
                }) else null,
                onJoinLive = if (meeting.live) ({ notice = null; liveOf = meeting.id }) else null,
                onCancelMeeting = if (!meeting.held && !meeting.live && !meeting.notHeld && (rights.canPlan || rights.isChair)) ({
                    notice = null; cancelling = true
                }) else null,
                // Its date has passed with no record: record it now, from what was planned.
                onRecordIt = if (meeting.waitingToBeRecorded(today) && rights.canRecord) ({
                    notice = null
                    // Those whose apologies were accepted are under apologies, not present.
                    // Nobody marked present until marked (owner, 2026-12-30: saved unchecked, it said everyone came), as in classes.
                    open = meeting.copy(held = true, present = emptyList(), apologies = (meeting.apologies + excused).distinct())
                    form = FORM_RECORD
                }) else null,
                onRemove = if ((!meeting.held && !meeting.live && (rights.canPlan || rights.canRecord)) ||
                    (meeting.held && meeting.status == Meeting.DRAFT && rights.canRecord)) ({
                    act(R.string.meeting_removed, { source.remove(orgId, group, meeting, actor) }) { open = null; form = null }
                }) else null,
                onBack = { leave() })
            return
        }
        BackHandler(enabled = !busy) { if (isNew) closeAll() else form = null }
        key(meeting.id, form) {
            val planningNew = isNew && form == FORM_PLAN
            // A notice that needs a chair's approval waits for it, new or changed (owner, 2026-12-30: a planner's change
            // to a meeting already out went out unapproved); otherwise it goes out at once. Recording a meeting as held
            // is not a notice and needs none. Until a chair approves a change, everyone sees the meeting as it was.
            val changingNotice = !isNew && !meeting.held && !meeting.live && !meeting.notHeld
            fun needsApproval(edited: Meeting) = group.noticeApproval && !rights.isChair && !edited.held && (planningNew || changingNotice)
            val waitsForChair = group.noticeApproval && !rights.isChair && (planningNew || changingNotice)
            MeetingPage(meeting, group, people, rights, form ?: FORM_RECORD, clashCheck = clashCheck,
                stringResource(when {
                    waitsForChair -> R.string.meeting_send_to_chairs
                    planningNew -> R.string.meeting_announce
                    else -> R.string.access_save_button
                }), busy, notice,
                onSave = { edited ->
                    when {
                        needsApproval(edited) -> act(R.string.meeting_notice_waiting, { source.saveNotice(orgId, group,
                            MeetingNotice(edited.id, MeetingNotice.WAITING, edited, preparedBy = rights.myName), actor) }) { closeAll() }
                        planningNew -> act(R.string.meeting_announced, { source.announce(orgId, group, edited, actor, busyOf(edited)) }) { closeAll() }
                        else -> {
                            val saved = prepared(edited, meeting)
                            act(R.string.meeting_saved, { source.save(orgId, group, saved, isNew, outsideOf(saved), actor,
                                Meeting.numbering(meetings, saved).second, meetings.filter { it.sharedWithEveryone }.map { it.id }.toSet(), busyOf(saved),
                                wasJointWith = meeting.jointWith, wasInvited = meeting.invited.isNotEmpty(), newGuests = newGuests) }) {
                                isNew = false; form = null; open = saved
                            }
                        }
                    }
                },
                onSend = if (rights.noApproval) null else ({ edited ->
                    if (rights.approvers.isEmpty()) notice = Notice(R.string.meeting_no_approvers)
                    else {
                        val saved = prepared(edited, meeting).copy(status = Meeting.FOR_APPROVAL, approvers = rights.approvers,
                            approvalsNeeded = rights.approvalsNeeded, approvals = emptyList())
                        act(R.string.meeting_sent, { source.save(orgId, group, saved, isNew, outsideOf(saved), actor,
                                Meeting.numbering(meetings, saved).second, meetings.filter { it.sharedWithEveryone }.map { it.id }.toSet(), busyOf(saved),
                                wasJointWith = meeting.jointWith, wasInvited = meeting.invited.isNotEmpty(), newGuests = newGuests) }) {
                            isNew = false; form = null; open = saved
                        }
                    }
                }),
                minutesOf = { minutesOf(it, outside = false) },
                onBack = { if (isNew) closeAll() else form = null }, followUpsAreTasks = tasks != null,
                stored = meetings.firstOrNull { it.id == opened.id }, otherGroups = otherGroups, membersOn = { date, marked -> mv.mns.ngo.data.Attendance.membersOn(stints, date, marked, people).size },
                jointPeople = ::jointPeople, invites = invites, committeeEmails = emails.values)
        }
        return
    }

    BackHandler(onBack = onBack)
    val liveNow = meetings.filter { it.live }
    // Over by the clock, not only by the date: what ended earlier today waits to be recorded instead.
    val now = remember(meetings) { java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date()) }
    val coming = meetings.filter { it.comingUp(today, now) && !it.live }.sortedWith(compareBy({ it.date }, { it.time }))
    // Planned, its date passed, and neither recorded nor called off: for those responsible to answer.
    val waiting = meetings.filter { it.waitingToBeRecorded(today, now) }.takeIf { rights.canPlan || rights.isChair || rights.canRecord }.orEmpty()
    val calledOff = meetings.filter { it.notHeld }
    val held = meetings.filter { it.held }
    val openFollowUps = held.flatMap { m -> m.followUps.filter { !it.done }.map { it to m } }
    val openLabel = stringResource(R.string.org_open)
    @Composable
    fun row(m: Meeting): ClassicRow {
        // Counted against who was in it that day, not who is in it now.
        val counted = countedAt(m)
        val present = m.present.count { key -> counted.any { it.first == key } }
        // A past meeting brought in counts everyone it names, some of whom may have left the group since.
        val presentWords = if (m.imported) pluralStringResource(R.plurals.meeting_present_only, m.present.size, m.present.size)
            else stringResource(R.string.meeting_present_count, present, counted.size)
        // In lines (reviewer, 2026-12-27): when; what it was and who came; where its minutes and quorum stand; who it was
        // held with. Minutes approved is said apart from the quorum, so a green sign never reads as "everything valid".
        val quorumWords = if (!m.held || m.imported) null else {
            val committees = listOf(group) + m.jointWith.mapNotNull { j -> otherGroups.firstOrNull { it.id == j } }
            val short = committees.mapNotNull { g ->
                val own = membersAt(m, g)
                val needed = m.neededOf(g.id, g.quorum, own.size)
                if (needed <= 0) null else g to (m.present.count { k -> own.any { it.first == k } } >= needed)
            }
            when {
                short.isEmpty() -> null
                committees.size == 1 -> stringResource(if (short.single().second) R.string.meeting_quorum_met_short else R.string.meeting_quorum_not_met_short)
                short.all { it.second } -> stringResource(R.string.meeting_quorum_met_short)
                else -> stringResource(R.string.meeting_quorum_not_met_for, short.filter { !it.second }.joinToString(", ") { it.first.name })
            }
        }
        val detail = listOf(
            listOf(listOf(Dates.shown(m.date), m.time, m.number).filter { it.isNotBlank() }.joinToString(", ")),
            listOfNotNull(
                stringResource(R.string.meeting_informal).takeIf { !m.official },
                kindName(m.kind).takeIf { m.kind != Meeting.ORDINARY },
                m.place.ifBlank { null },
                if (m.held) presentWords else null,
                if (m.held) pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size) else null),
            listOfNotNull(
                if (m.held) (if (m.approved) stringResource(R.string.meeting_minutes_approved) else approvalWords(m)) else null,
                quorumWords,
                stringResource(R.string.meeting_imported_short).takeIf { m.imported },
                stringResource(R.string.live_now).takeIf { m.live },
                // A change to it waiting for a chair (owner, 2026-12-30: it looked like a second meeting), said on it.
                stringResource(R.string.meeting_change_pending).takeIf { !m.held && notices.any { it.id == m.id && it.state == MeetingNotice.WAITING } },
                notHeldWords(m)),
            listOfNotNull(togetherWords(m).ifBlank { null })
        ).map { sentences(it) }.filter { it.isNotBlank() }.joinToString("\n")
        // Its state at a glance (reviewer, 2026-12-27): approved, still a draft or waiting for approval, live, or called off;
        // the same state is said in its words, so the sign is for the eye only.
        val (sign, colour) = when {
            m.live -> R.drawable.ic_tone_warn to STATE_LIVE
            m.notHeld -> R.drawable.ic_tone_empty to STATE_OFF
            m.held && m.approved -> R.drawable.ic_tone_good to STATE_DONE
            m.held -> R.drawable.ic_tone_wait to STATE_WAITING
            else -> R.drawable.ic_tool_groups to STATE_PLANNED
        }
        // The meeting's own name first; without one, its kind.
        return ClassicRow.Item(m.id, m.title.ifBlank { stringResource(R.string.meeting_heading, group.shownName) },
            detail.ifEmpty { null }, openLabel, sign, colour) { notice = null; isNew = false; form = null; open = m }
    }
    // A shared link (owner, 2026-12-16): the new meeting's form opens once, online, with it as its link.
    var planned by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(planLink, rights.canPlan) {
        if (planLink == null || planned || !rights.canPlan) return@LaunchedEffect
        planned = true
        notice = null; isNew = true; form = FORM_PLAN
        open = Meeting(source.newId(orgId, group.id), today, held = false, audience = group.meetingsAudience, kind = group.meetingKindsNow.first(), link = planLink, where = Meeting.ONLINE)
    }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (rights.canPlan) {
            add(ClassicRow.Action("plan", stringResource(R.string.meeting_plan), ClassicRow.FILLED) {
                notice = null; isNew = true; form = FORM_PLAN
                open = Meeting(source.newId(orgId, group.id), today, held = false, audience = group.meetingsAudience, kind = group.meetingKindsNow.first())
            })
        }
        // A chair who does not plan asks the planners for a meeting.
        if (rights.isChair && !rights.canPlan) {
            add(ClassicRow.Action("ask", stringResource(R.string.meeting_ask), ClassicRow.FILLED) {
                notice = null
                val id = source.newId(orgId, group.id)
                openNotice = MeetingNotice(id, MeetingNotice.ASKED, Meeting(id, "", held = false, audience = group.meetingsAudience, kind = group.meetingKindsNow.first()), askedBy = rights.myName)
                form = FORM_ASK
            })
        }
        if (rights.canRecord) {
            add(ClassicRow.Action("add", stringResource(R.string.meeting_add)) {
                notice = null; isNew = true; form = FORM_RECORD
                open = Meeting(source.newId(orgId, group.id), today, present = emptyList(), audience = group.meetingsAudience, kind = group.meetingKindsNow.first())
            })
        }
        // Those who record its meetings and manage the organisation, and the owner, who sets it up (owner and reviewer,
        // 2026-12-27; the database allows the owner to bring past records in, not to record).
        // Only while importing is on in the group's settings, as members, finance and activities (owner, 2026-12-27).
        val mayImport = (rights.canRecord || ownerImports) && canImport
        if (mayImport && group.meetingsImportOn) {
            add(ClassicRow.Action(IMPORT, stringResource(R.string.meetings_import_action)) { notice = null; importing = IMPORT })
            if (meetings.any { it.imported }) add(ClassicRow.Action(IMPORTS, stringResource(R.string.meetings_imports_action)) { notice = null; importing = IMPORTS })
        }
        // Whoever may import the group's meetings may also export them, as a copy to keep or import again (owner,
        // 2026-11-12); a copy is wanted whether importing is on or not.
        if (mayImport && meetings.any { it.held }) add(ClassicRow.Action("export", stringResource(R.string.meetings_export)) {
            notice = mv.mns.ngo.ui.ShareFile.table(context, MeetingsImport.asFile(meetings) { key -> names[key] ?: key }, "Meetings",
                context.getString(R.string.meetings_export_file, group.name, today))
        })
        quorumWords(group.quorum)?.let { add(ClassicRow.Line("quorum", it)) }
        if (meetings.any { mv.mns.ngo.data.Attendance.counts(it) }) {
            add(ClassicRow.Action(ATTENDANCE, stringResource(R.string.attendance_action)) { notice = null; attendance = true })
        }
        // Notices not yet out: asked for by a chair, or waiting for a chair's approval.
        if (notices.isNotEmpty()) {
            add(ClassicRow.Heading("h-notices", pluralStringResource(R.plurals.meeting_notices_count, notices.size, notices.size)))
            notices.forEach { n ->
                val m = n.meeting
                add(ClassicRow.Item("n-${n.id}", listOfNotNull(m.date.ifBlank { null }?.let { Dates.shown(it) }, m.time.ifBlank { null },
                    m.title.ifBlank { null }).joinToString(", ").ifEmpty { stringResource(R.string.meeting_untitled) },
                    when {
                        n.state == MeetingNotice.ASKED -> stringResource(R.string.meeting_notice_asked_by, n.askedBy)
                        // A change to a meeting already out, never taken for a meeting of its own.
                        meetings.any { it.id == n.id } -> stringResource(R.string.meeting_change_waiting_by, n.preparedBy)
                        else -> stringResource(R.string.meeting_notice_waiting_by, n.preparedBy)
                    } + (if (n.sentAt > 0) ". " + stringResource(R.string.meeting_notice_sent_on, Dates.moment(n.sentAt)) else ""), openLabel) {
                    notice = null; form = null; openNotice = n
                })
            }
        }
        when (val s = state) {
            MeetingsList.Loading -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            is MeetingsList.Problem -> {
                add(ClassicRow.Line("problem", stringResource(s.message), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again)) { state = MeetingsList.Loading; reload++ })
            }
            is MeetingsList.Loaded -> {
                // What waits for this person's approval first.
                val toApprove = held.filter { it.status == Meeting.FOR_APPROVAL && rights.myEmail in it.approvers && rights.myEmail !in it.approvals }
                if (toApprove.isNotEmpty()) {
                    add(ClassicRow.Heading("h-approve", pluralStringResource(R.plurals.meetings_to_approve, toApprove.size, toApprove.size)))
                    toApprove.forEach { add(row(it).let { r -> (r as ClassicRow.Item).copy(id = "a-${it.id}") }) }
                }
                if (liveNow.isNotEmpty()) {
                    add(ClassicRow.Heading("h-live", stringResource(R.string.live_now)))
                    liveNow.forEach { add(row(it)) }
                }
                if (waiting.isNotEmpty()) {
                    add(ClassicRow.Heading("h-waiting", pluralStringResource(R.plurals.meetings_waiting, waiting.size, waiting.size)))
                    waiting.forEach { add(row(it)) }
                }
                if (coming.isNotEmpty()) {
                    add(ClassicRow.Heading("h-coming", pluralStringResource(R.plurals.meetings_coming, coming.size, coming.size)))
                    coming.forEach { add(row(it)) }
                }
                // Tasks given from its meetings and still open: what the next meeting follows up (owner, 2026-12-18).
                val fromMeetings = tasks?.tasks.orEmpty().filter { t -> !t.cancelled && t.source?.meeting?.isNotEmpty() == true &&
                    t.keys.any { t.parts[it]?.status !in setOf(mv.mns.ngo.data.WorkTask.DONE, mv.mns.ngo.data.WorkTask.DECLINED) } }
                if (fromMeetings.isNotEmpty()) {
                    add(ClassicRow.Heading("h-follow-tasks", pluralStringResource(R.plurals.follow_up_tasks, fromMeetings.size, fromMeetings.size)))
                    fromMeetings.sortedBy { it.due.ifEmpty { "9999" } }.forEach { t ->
                        val from = meetings.firstOrNull { it.id == t.source?.meeting }
                        add(ClassicRow.Item("t-${t.id}", t.title, listOfNotNull(
                            from?.let { stringResource(R.string.follow_up_from, Dates.shown(it.date)) },
                            mv.mns.ngo.ui.tasks.taskSummary(t, rights.myEmail, today) { "" }).joinToString(". "), openLabel) { tasks?.onOpen(t.id) })
                    }
                }
                if (openFollowUps.isNotEmpty()) {
                    add(ClassicRow.Heading("h-follow", pluralStringResource(R.plurals.follow_ups_open, openFollowUps.size, openFollowUps.size)))
                    openFollowUps.forEach { (f, m) ->
                        add(ClassicRow.Item("f-${f.id}", followUpWords(f), stringResource(R.string.follow_up_from, Dates.shown(m.date)), openLabel) {
                            notice = null; isNew = false; form = null; open = m
                        })
                    }
                }
                if (joint.isNotEmpty()) {
                    add(ClassicRow.Heading("h-joint", pluralStringResource(R.plurals.meetings_joint_heading, joint.size, joint.size)))
                    joint.forEach { j -> add(jointRow(j, openLabel) { notice = null; jointOpen = j.id }) }
                }
                add(ClassicRow.Heading("count", pluralStringResource(R.plurals.meetings_count, held.size, held.size)))
                if (held.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.meetings_none), tone = ClassicRow.EMPTY))
                held.forEach { add(row(it)) }
                if (calledOff.isNotEmpty()) {
                    add(ClassicRow.Heading("h-off", pluralStringResource(R.plurals.meetings_called_off, calledOff.size, calledOff.size)))
                    calledOff.forEach { add(row(it)) }
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_group), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meetings_heading, group.shownName)) }, rows = rows, focusId = returnTo)
}

/**
 * A meeting's page, the same for everyone who sees it: where it stands, when and where (with a
 * button to join it online, named after the service), the agenda, and once held who came and the
 * decisions; then what this person can do: read the minutes, approve them, ask for a correction,
 * or change the meeting (only those allowed, so nothing changes by a touch).
 */
@Composable
internal fun MeetingView(
    meeting: Meeting,
    group: Group,
    people: List<Pair<String, String>>,
    rights: MeetingRights,
    busy: Boolean,
    notice: Notice?,
    tasks: MeetingTasks?,
    minutes: () -> List<String>,
    onApprove: () -> Unit,
    onCorrection: () -> Unit,
    onChange: (() -> Unit)?,
    onStart: (() -> Unit)?,
    onJoinLive: (() -> Unit)?,
    onCancelMeeting: (() -> Unit)?,
    onRecordIt: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    onBack: () -> Unit,
    /** At a joint meeting: the committees taking part, each with its people, for its own quorum. */
    jointGroups: List<Group> = emptyList(),
    peopleOf: (Group) -> List<Pair<String, String>> = { emptyList() },
    /** Whether it is in Activities already (null until known), and adding it; null: not offered to this person. */
    toActivities: ActivityLink? = null,
    /** At a joint meeting: a note for this committee about it, in its notes, which the other committees never see. */
    onCommitteeNote: (() -> Unit)? = null,
    /** Who counts at it: the members on its day (all committees at a joint meeting), and one committee's. */
    counted: List<Pair<String, String>> = people,
    membersOf: (Group) -> List<Pair<String, String>> = peopleOf,
    /** Apologies for a meeting not yet held: this person's own, and everyone's for those who answer them. */
    apologies: Apologies? = null
) {
    val uriHandler = LocalUriHandler.current
    var apologising by rememberSaveable { mutableStateOf(false) }
    if (apologising && apologies != null) {
        BackHandler { apologising = false }
        ApologyPage(apologies.mine?.reason.orEmpty(), busy, notice, onSend = { apologising = false; apologies.onSend(it) }, onCancel = { apologising = false })
        return
    }
    val together = jointWords(jointGroups)(meeting)
    var reading by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var choosingDecision by remember { mutableStateOf(false) }
    val today = Conditions.today()
    if (choosingDecision && tasks != null) {
        BackHandler { choosingDecision = false }
        // Which decision the task carries out: each said in full, so the right one is chosen by ear.
        ClassicPage(top = { Heading(stringResource(R.string.meeting_task_which_decision)) }, rows = buildList {
            meeting.decisions.forEachIndexed { i, d ->
                add(ClassicRow.Item("d-${d.id}", numbered(i, d.text), null, stringResource(R.string.meeting_task_choose)) {
                    choosingDecision = false; tasks.onGive(meeting, d)
                })
            }
            add(ClassicRow.Action("back", stringResource(R.string.meeting_back)) { choosingDecision = false })
        })
        return
    }
    if (reading) {
        BackHandler { reading = false }
        MinutesPage(stringResource(R.string.meeting_heading, group.shownName), minutes(),
            if (meeting.approved) null else stringResource(R.string.minutes_draft_note), onBack = { reading = false },
            headings = minutesTemplateOf(group.minutesTemplate, group.offerAbstain).headings)
        return
    }
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        // Where its minutes stand, in colour and words: approved minutes say so, and nothing more (the quorum is said apart).
        if (meeting.held && !rights.noApproval) add(ClassicRow.Line("status",
            if (meeting.approved) stringResource(R.string.meeting_minutes_approved) else approvalWords(meeting),
            tone = if (meeting.approved) ClassicRow.GOOD else ClassicRow.WAIT))
        notHeldWords(meeting)?.let { add(ClassicRow.Line("not-held", it)) }
        if (meeting.live) add(ClassicRow.Line("live", liveState(meeting)))
        onJoinLive?.let { add(ClassicRow.Action("join-live", stringResource(R.string.live_join), ClassicRow.FILLED, onClick = it)) }
        // A chair starts a planned meeting here; on its day it is the main thing to do.
        onStart?.let { add(ClassicRow.Action("start", stringResource(R.string.live_start), if (meeting.date == today) ClassicRow.FILLED else ClassicRow.OUTLINED,
            enabled = !busy, onClick = it)) }
        if (meeting.waitingToBeRecorded(today)) add(ClassicRow.Line("waiting", stringResource(R.string.meeting_was_it_held)))
        onRecordIt?.let { add(ClassicRow.Action("record-it", stringResource(R.string.meeting_record_it), ClassicRow.FILLED, enabled = !busy, onClick = it)) }
        add(ClassicRow.Line("when", meetingWhen(meeting)))
        meetingWhere(meeting)?.let { add(ClassicRow.Line("where", it)) }
        if (together.isNotBlank()) add(ClassicRow.Line("together", together))
        // Those invited from outside the committee (owner, 2026-12-30), and how many came once it was held.
        if (meeting.invitedPeople.isNotEmpty()) add(ClassicRow.Line("invited", if (meeting.held)
            stringResource(R.string.meeting_invited_came_count, meeting.invitedPresent.count { it in meeting.invitedPeople }, meeting.invitedPeople.size)
            else pluralStringResource(R.plurals.meeting_invited_count, meeting.invitedPeople.size, meeting.invitedPeople.size)))
        // Join an online meeting from here, on whatever service it is.
        meeting.joinLink?.takeIf { !meeting.held && meeting.whereKind != Meeting.IN_PERSON }?.let { url ->
            add(ClassicRow.Action("join", stringResource(R.string.meeting_join_on, Minutes.serviceOf(url)), ClassicRow.FILLED) {
                runCatching { uriHandler.openUri(url) }
            })
        }
        if (apologies != null && !meeting.held && !meeting.live && !meeting.notHeld) apologyRows(apologies, busy) { apologising = true }.forEach(::add)
        if (meeting.agenda.isNotEmpty()) {
            add(ClassicRow.Heading("h-agenda", stringResource(R.string.meeting_agenda)))
            meeting.agenda.forEachIndexed { index, item -> add(ClassicRow.Line("a$index", Meeting.agendaLine(index, item))) }
        }
        if (meeting.held) {
            // The meeting at a glance (reviewer, 2026-12-27): who came, what was discussed and decided, as figures side by
            // side that stack on a narrow screen or large text; each said with its label.
            val presentValue = if (meeting.imported) meeting.present.size.toString()
                else stringResource(R.string.meeting_fig_of, meeting.present.count { k -> counted.any { it.first == k } }, counted.size)
            add(ClassicRow.Figures("figures", listOf(
                ClassicRow.Figure(stringResource(R.string.meeting_fig_present), presentValue),
                ClassicRow.Figure(stringResource(R.string.meeting_fig_discussed), meeting.discussed.size.toString()),
                ClassicRow.Figure(stringResource(R.string.meeting_fig_decisions), meeting.decisions.size.toString()))))
            // Who it is counted out of, by name (owner, 2026-12-30: "10 out of 12" for a committee of 11, with no way to
            // see who the 12 were): the committee on the meeting's day.
            if (counted.isNotEmpty()) add(ClassicRow.Line("counted", pluralStringResource(R.plurals.meeting_counted_that_day, counted.size,
                counted.size, counted.joinToString(", ") { it.second })))
            // The quorum, each committee its own at a joint meeting (guests never count; agreed with the reviewer,
            // 2026-12-21), counted against its members on the meeting's day; met in green, not met in amber, in words too.
            val committees = if (meeting.imported) emptyList() else listOf(group) + jointGroups
            val quorums = committees.mapNotNull { g ->
                val own = membersOf(g)
                val came = meeting.present.count { k -> own.any { it.first == k } }
                val needed = meeting.neededOf(g.id, g.quorum, own.size)
                quorumLine(came, needed)?.let { line ->
                    Triple(g, if (jointGroups.isEmpty()) line else stringResource(R.string.meeting_joint_group_line, g.shownName,
                        sentences(listOf(stringResource(R.string.meeting_present_count, came, own.size), line))), came >= needed)
                }
            }
            if (quorums.isNotEmpty()) {
                add(ClassicRow.Heading("h-quorum", stringResource(R.string.meeting_quorum_heading)))
                quorums.forEach { (g, line, met) -> add(ClassicRow.Line("q-${g.id}", line, tone = if (met) ClassicRow.GOOD else ClassicRow.WAIT)) }
            }
            // The page's main action, unless approving is waiting for this person (reviewer, 2026-12-27: one primary
            // action, then the others, then what removes).
            val approving = meeting.status == Meeting.FOR_APPROVAL && rights.myEmail in meeting.approvers && rights.myEmail !in meeting.approvals
            add(ClassicRow.Action("minutes", stringResource(R.string.meeting_read_minutes), if (approving) ClassicRow.OUTLINED else ClassicRow.FILLED) { reading = true })
            onCommitteeNote?.let { add(committeeNoteRow(group.name, it)) }
            // Brought in from the old records: said so, with the row as it was written, kept for audits.
            if (meeting.imported) {
                add(ClassicRow.Line("imported", stringResource(R.string.meeting_imported_note, Dates.shown(meeting.importedOn.ifEmpty { meeting.date }))))
                if (meeting.recordedAs.isNotEmpty()) {
                    add(ClassicRow.Heading("h-recorded", stringResource(R.string.meeting_recorded_as)))
                    meeting.recordedAs.forEachIndexed { i, line -> add(ClassicRow.Line("r$i", line)) }
                }
            }
            // Its tasks: what each decision asked of whom, and how each stands now, live (owner, 2026-12-18).
            if (tasks != null && !meeting.imported) {
                val mine = tasks.tasks.filter { it.source?.meeting == meeting.id }
                add(ClassicRow.Heading("h-tasks", pluralStringResource(R.plurals.meeting_tasks, mine.size, mine.size)))
                mine.forEach { t ->
                    add(ClassicRow.Item("t-${t.id}", t.title, mv.mns.ngo.ui.tasks.taskSummary(t, rights.myEmail, today) { "" },
                        stringResource(R.string.org_open)) { tasks.onOpen(t.id) })
                }
                if (tasks.canGive) {
                    if (meeting.decisions.isNotEmpty()) add(ClassicRow.Action("task-decision", stringResource(R.string.meeting_task_from_decision),
                        enabled = !busy) { choosingDecision = true })
                    add(ClassicRow.Action("task-give", stringResource(R.string.meeting_task_give), enabled = !busy) { tasks.onGive(meeting, null) })
                }
            }
            activityRow(meeting, toActivities, busy)?.let { add(it) }
            if (meeting.status == Meeting.FOR_APPROVAL && rights.myEmail in meeting.approvers && rights.myEmail !in meeting.approvals) {
                add(ClassicRow.Action("approve", stringResource(R.string.meeting_approve), ClassicRow.FILLED, enabled = !busy, onClick = onApprove))
            }
            if (meeting.corrections.isNotEmpty()) {
                add(ClassicRow.Heading("h-corrections", pluralStringResource(R.plurals.meeting_corrections_count, meeting.corrections.size, meeting.corrections.size)))
                meeting.corrections.forEach { c ->
                    add(ClassicRow.Line("c-${c.id}", stringResource(R.string.meeting_correction_by, c.by, c.text) +
                        if (c.done) " " + stringResource(R.string.meeting_correction_made) else ""))
                }
            }
            // A correction is asked of minutes sent for approval; a draft is still being written by its recorder.
            if (rights.inGroup && meeting.status == Meeting.FOR_APPROVAL && !rights.noApproval) {
                add(ClassicRow.Action("correct", stringResource(R.string.meeting_correction_ask), enabled = !busy, onClick = onCorrection))
            }
        }
        onChange?.let { add(ClassicRow.Action("change", stringResource(R.string.meeting_change), enabled = !busy, onClick = it)) }
        // A meeting coming up shared as a notice is (owner, 2026-12-31): whose, when, where, its link to join and its
        // agenda, to send by any app (a chat, an email), the link opening Google Meet, Zoom or Teams for those invited.
        if (!meeting.held && !meeting.notHeld) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val text = meetingShareText(meeting, group)
            add(ClassicRow.Action("share", stringResource(R.string.meeting_share)) {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                context.startActivity(android.content.Intent.createChooser(send, null))
            })
        }
        // What ends or removes the meeting, set apart below the rest, quieter.
        if (onCancelMeeting != null || onRemove != null) add(ClassicRow.Divider("d-end"))
        onCancelMeeting?.let {
            add(ClassicRow.Action("cancel-meeting", stringResource(if (meeting.date < today) R.string.meeting_not_held else R.string.meeting_cancel),
                ClassicRow.REMOVES, enabled = !busy, onClick = it))
        }
        // Created by mistake (a notice, or a record still a draft): removed, said in the history.
        onRemove?.let { remove ->
            if (!removing) add(ClassicRow.Action("remove", stringResource(R.string.meeting_remove), ClassicRow.REMOVES, enabled = !busy) { removing = true })
            else {
                add(ClassicRow.Line("remove-confirm", stringResource(R.string.meeting_remove_confirm), error = true, live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.meeting_remove_yes), ClassicRow.DANGER, enabled = !busy) { removing = false; remove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.cancel)) { removing = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(if (meeting.held) R.string.meeting_heading else R.string.meeting_plan_heading, group.name)) }, rows = rows)
}

/** A meeting coming up as words to send: whose, its title, when, where, its link and its agenda, one part a line. */
@Composable
private fun meetingShareText(m: Meeting, group: Group): String = buildList {
    add(stringResource(R.string.invitation_heading, group.shownName))
    add(meetingWhen(m))
    meetingWhere(m)?.let { add(it) }
    m.joinLink?.let { add(it) }
    if (m.agenda.isNotEmpty()) {
        add("")
        add(stringResource(R.string.meeting_agenda))
        m.agenda.forEachIndexed { i, item -> add(Meeting.agendaLine(i, item)) }
    }
}.joinToString("\n")

/** "2026/03. 2 Nov 2026, 20:30 to 21:15. Special meeting. Official." */
@Composable
private fun meetingWhen(m: Meeting): String = listOfNotNull(
    m.number.ifBlank { null },
    listOfNotNull(m.date.ifBlank { null }?.let { Dates.shown(it) },
        m.time.ifBlank { null }?.let { t -> m.endTime.ifBlank { null }?.let { stringResource(R.string.meeting_from_to, t, it) } ?: t }).joinToString(", ").ifEmpty { null },
    m.title.ifBlank { null },
    kindName(m.kind).takeIf { m.kind != Meeting.ORDINARY },
    stringResource(if (m.official) R.string.meeting_official_yes else R.string.meeting_official_no)
).joinToString(". ")

/** "In person: The office", "Online: Google Meet", or both; null when not said. */
@Composable
private fun meetingWhere(m: Meeting): String? {
    val online = m.joinLink?.let { Minutes.serviceOf(it) }
    return listOfNotNull(
        m.place.ifBlank { null }?.let { stringResource(R.string.meeting_where_place_is, it) },
        online?.let { stringResource(R.string.meeting_where_online_is, it) }
    ).joinToString(". ").ifEmpty { null }
}

/**
 * A notice not yet out to the group, for its planners and chairs: asked for by a chair, or waiting
 * for a chair's approval. A chair approves it (it goes out to the group), anyone here may change
 * it, or drop it.
 */
@Composable
private fun NoticeView(
    n: MeetingNotice,
    group: Group,
    rights: MeetingRights,
    busy: Boolean,
    notice: Notice?,
    onApprove: () -> Unit,
    onChange: () -> Unit,
    onDrop: () -> Unit,
    onBack: () -> Unit,
    /** The meeting already out that this notice changes, when it is a change (shown as it is now, then as it will be). */
    current: Meeting? = null
) {
    var dropping by remember { mutableStateOf(false) }
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("state", when {
            n.state == MeetingNotice.ASKED -> stringResource(R.string.meeting_notice_asked_by, n.askedBy)
            current != null -> stringResource(R.string.meeting_change_waiting_by, n.preparedBy)
            else -> stringResource(R.string.meeting_notice_waiting_by, n.preparedBy)
        } + (if (n.sentAt > 0) ". " + stringResource(R.string.meeting_notice_sent_on, Dates.moment(n.sentAt)) else "")))
        // A change: the meeting as everyone sees it now, then as it will be once a chair approves.
        current?.let { c ->
            add(ClassicRow.Heading("h-now", stringResource(R.string.meeting_change_now)))
            add(ClassicRow.Line("now-when", meetingWhen(c)))
            meetingWhere(c)?.let { add(ClassicRow.Line("now-where", it)) }
            if (c.agenda != n.meeting.agenda && c.agenda.isNotEmpty()) c.agenda.forEachIndexed { index, item -> add(ClassicRow.Line("now-a$index", Meeting.agendaLine(index, item))) }
            add(ClassicRow.Heading("h-after", stringResource(R.string.meeting_change_after)))
        }
        add(ClassicRow.Line("when", meetingWhen(n.meeting)))
        meetingWhere(n.meeting)?.let { add(ClassicRow.Line("where", it)) }
        if (n.meeting.agenda.isNotEmpty()) {
            add(ClassicRow.Heading("h-agenda", stringResource(R.string.meeting_agenda)))
            n.meeting.agenda.forEachIndexed { index, item -> add(ClassicRow.Line("a$index", Meeting.agendaLine(index, item))) }
        }
        // A chair approves what a planner prepared; it then goes out to the group.
        if (n.state == MeetingNotice.WAITING && rights.isChair) {
            add(ClassicRow.Action("approve", stringResource(R.string.meeting_notice_approve), ClassicRow.FILLED, enabled = !busy, onClick = onApprove))
        }
        add(ClassicRow.Action("change", stringResource(if (n.state == MeetingNotice.ASKED && rights.canPlan) R.string.meeting_notice_plan
            else R.string.meeting_change), enabled = !busy, onClick = onChange))
        if (!dropping) {
            add(ClassicRow.Action("drop", stringResource(R.string.meeting_notice_drop), enabled = !busy) { dropping = true })
        } else {
            add(ClassicRow.Line("drop-confirm", stringResource(R.string.meeting_notice_drop_confirm), error = true, live = true))
            add(ClassicRow.Action("drop-yes", stringResource(R.string.meeting_notice_drop_yes), ClassicRow.DANGER, enabled = !busy, onClick = onDrop))
            add(ClassicRow.Action("drop-no", stringResource(R.string.cancel)) { dropping = false })
        }
        add(ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meeting_notice_heading, group.shownName)) }, rows = rows)
}

/** "Cancelled: no quorum" before its date, "Not held: ..." after; null when it was not called off. */
@Composable
private fun notHeldWords(m: Meeting): String? = if (!m.notHeld) null else {
    val words = stringResource(if (m.date < Conditions.today()) R.string.meeting_not_held_is else R.string.meeting_cancelled_is)
    if (m.notHeldReason.isBlank()) words else "$words: ${m.notHeldReason}"
}

/**
 * Calling off a planned meeting: cancelled before its date, or "not held" after it, with a short
 * reason (optional). It stays on record, marked, so members know.
 */
@Composable
private fun CancelPage(group: Group, past: Boolean, busy: Boolean, notice: Notice?, onCancelMeeting: (String) -> Unit, onBack: () -> Unit) {
    var reason by rememberSaveable { mutableStateOf("") }
    Page(top = { Heading(stringResource(if (past) R.string.meeting_not_held else R.string.meeting_cancel)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Text(stringResource(if (past) R.string.meeting_not_held_help else R.string.meeting_cancel_help, group.name), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(reason, { reason = it }, stringResource(R.string.meeting_cancel_reason), kind = InputKind.Lines,
                    help = stringResource(R.string.meeting_cancel_reason_help), enabled = !busy)
            }
        }
        Button(onClick = { onCancelMeeting(reason.trim()) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (past) R.string.meeting_not_held_yes else R.string.meeting_cancel_yes))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/** Asking for a correction to a meeting not yet approved, in one's own name. */
@Composable
private fun CorrectionPage(group: Group, busy: Boolean, notice: Notice?, onSend: (String) -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    Page(top = { Heading(stringResource(R.string.meeting_correction_ask)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(text, { text = it }, stringResource(R.string.meeting_correction), kind = InputKind.Lines,
                    help = stringResource(R.string.meeting_correction_help), enabled = !busy)
            }
        }
        Button(onClick = { if (text.isNotBlank()) onSend(text.trim()) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.meeting_correction_send))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/**
 * Apologies for a meeting not yet held (owner, 2026-12-29): [mine] this person's own (null: none sent; [canSend] when
 * they are in the group); [all] everyone's, for those who plan, chair or record its meetings (null: not theirs to see).
 */
internal class Apologies(
    val mine: mv.mns.ngo.data.Apology?,
    val canSend: Boolean,
    val all: List<mv.mns.ngo.data.Apology>?,
    val onSend: (String) -> Unit,
    val onWithdraw: () -> Unit,
    val onAnswer: (mv.mns.ngo.data.Apology, Boolean) -> Unit
)

@Composable
private fun apologyState(a: mv.mns.ngo.data.Apology): String = stringResource(when {
    a.waiting -> R.string.apology_waiting
    a.accepted -> R.string.apology_accepted
    else -> R.string.apology_declined
})

/** One's own apologies and how they stand, then everyone's with Accept and Do not accept for those who answer. */
@Composable
private fun apologyRows(a: Apologies, busy: Boolean, onWrite: () -> Unit): List<ClassicRow> = buildList {
    val mine = a.mine
    when {
        mine != null -> {
            add(ClassicRow.Line("apology-mine", stringResource(R.string.apology_mine, mine.reason, apologyState(mine)),
                tone = when { mine.waiting -> ClassicRow.WAIT; mine.accepted -> ClassicRow.GOOD; else -> ClassicRow.PLAIN }))
            add(ClassicRow.Action("apology-change", stringResource(R.string.apology_change), enabled = !busy, onClick = onWrite))
            add(ClassicRow.Action("apology-withdraw", stringResource(R.string.apology_withdraw), enabled = !busy, onClick = a.onWithdraw))
        }
        a.canSend -> add(ClassicRow.Action("apology-send", stringResource(R.string.apology_send), enabled = !busy, onClick = onWrite))
    }
    val all = a.all ?: return@buildList
    add(ClassicRow.Heading("h-apologies", pluralStringResource(R.plurals.apologies_heading, all.size, all.size)))
    if (all.isEmpty()) add(ClassicRow.Line("apologies-none", stringResource(R.string.apologies_none), tone = ClassicRow.EMPTY))
    all.forEach { x ->
        add(ClassicRow.Line("ap-${x.email}", stringResource(R.string.apology_from, x.name.ifBlank { x.email.substringBefore('@') }, x.reason, apologyState(x)),
            tone = if (x.waiting) ClassicRow.WAIT else ClassicRow.PLAIN))
        if (x.waiting) {
            val who = x.name.ifBlank { x.email.substringBefore('@') }
            add(ClassicRow.Action("ap-yes-${x.email}", stringResource(R.string.apology_accept, who), enabled = !busy) { a.onAnswer(x, true) })
            add(ClassicRow.Action("ap-no-${x.email}", stringResource(R.string.apology_decline, who), enabled = !busy) { a.onAnswer(x, false) })
        }
    }
}

/** Writing why one cannot come; sending again asks again. */
@Composable
private fun ApologyPage(start: String, busy: Boolean, notice: Notice?, onSend: (String) -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(start) }
    Page(top = { Heading(stringResource(R.string.apology_send)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(text, { text = it.take(500) }, stringResource(R.string.apology_reason), kind = InputKind.Lines,
                    help = stringResource(R.string.apology_reason_help), enabled = !busy)
            }
        }
        Button(onClick = { if (text.isNotBlank()) onSend(text.trim()) }, enabled = !busy && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.apology_send_button))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/** What a meeting's form is for: a notice, a chair asking for a meeting, or recording it. */
private const val FORM_PLAN = "plan"
private const val FORM_ASK = "ask"
internal const val FORM_RECORD = "record"
private const val IMPORT = "import"
private const val ATTENDANCE = "attendance"
private const val IMPORTS = "imports"

/** "Chosen between options: Team A 5, Team B 3. 1 abstained. Chosen: Team A." (or a tie), in the app. */
@Composable
internal fun choiceWords(options: List<VoteOption>, abstained: Int): String = listOfNotNull(
    stringResource(R.string.decision_by_choice_words, options.joinToString(", ") { "${it.text} ${it.votes}" }),
    if (abstained > 0) pluralStringResource(R.plurals.decision_abstained_count, abstained, abstained) else null,
    VoteOption.winner(options)?.let { stringResource(R.string.decision_chosen, it.text) } ?: stringResource(R.string.decision_tie)
).joinToString(" ")

/** "By vote: 7 for, 2 against, 1 abstained. Passed." and the like, for a decision on the meeting page. */
@Composable
private fun decisionWords(d: Decision): String = when (d.how) {
    Decision.BY_VOTE -> stringResource(R.string.decision_by_vote_words, d.inFavour, d.against, d.abstained) + " " +
        stringResource(if (d.passed) R.string.decision_passed else R.string.decision_not_passed)
    Decision.BY_CHOICE -> choiceWords(d.options, d.abstained)
    Decision.BY_MOST -> stringResource(R.string.decision_how_most)
    else -> stringResource(R.string.decision_how_all)
} + when {
    d.sharedAlone -> " " + stringResource(R.string.decision_shared_alone)
    !d.shared -> " " + stringResource(R.string.decision_kept)
    else -> ""
}

/**
 * A meeting's form ("Change this meeting"): kind, when and where, the agenda; once held, who was
 * there (late, apologies), who chaired, the decisions and how each was reached, notes and what is
 * to be followed up. [mode]: [FORM_PLAN] a notice (a meeting not yet held), [FORM_ASK] a chair
 * asking the planners for a meeting (everything optional), or [FORM_RECORD] recording it.
 * [saveLabel] says what saving does; [onSend], when given, sends the minutes for approval.
 */
@Composable
internal fun MeetingPage(
    meeting: Meeting,
    group: Group,
    /** The group's own people. */
    groupPeople: List<Pair<String, String>>,
    rights: MeetingRights,
    mode: String,
    /** Who has something else at the time chosen, while planning (null: not checked). */
    clashCheck: ClashCheck? = null,
    saveLabel: String,
    busy: Boolean,
    notice: Notice?,
    onSave: (Meeting) -> Unit,
    onSend: ((Meeting) -> Unit)?,
    /** The minutes of the meeting as it stands on the page, for the group. */
    minutesOf: (Meeting) -> List<String>,
    onBack: () -> Unit,
    /** The organisation has Tasks: follow-ups are given as tasks from the meeting's page, never added here. */
    followUpsAreTasks: Boolean = false,
    /**
     * The meeting as saved now, followed live, when it differs from what the page opened with ("Record it" opens it
     * marked as held); null: [meeting] itself.
     */
    stored: Meeting? = null,
    /** The organisation's other groups, which may take part in a joint meeting, and their people. */
    otherGroups: List<Group> = emptyList(),
    jointPeople: (List<String>) -> List<Pair<String, String>> = { emptyList() },
    /**
     * How many were in the committee on a day, given those marked at the meeting: what its attendance is out of (a past
     * meeting recorded now counts who was in it then, not who is in it now). By default its people now.
     */
    membersOn: (date: String, marked: List<String>) -> Int = { _, _ -> groupPeople.size },
    /** Inviting from outside the committee (People's groups, students, a quiz's participants); null: not offered here. */
    invites: InviteSetup? = null,
    /** The committee's own people's emails, so nobody in it is invited as well. */
    committeeEmails: Collection<String> = emptyList()
) {
    val recording = mode == FORM_RECORD
    // A joint meeting (owner, 2026-12-26): other committees taking part and outside organisations; their people are
    // marked here with the group's own, each person once.
    var jointWith by remember { mutableStateOf(meeting.jointWith) }
    var outsideOrgs by rememberSaveable { mutableStateOf(meeting.outsideOrgs.joinToString("\n")) }
    var movedGuests by remember { mutableStateOf<List<String>>(emptyList()) }
    val people = (groupPeople + jointPeople(jointWith)).distinctBy { it.first }
    // Invited from outside the committee (owner, 2026-12-30): People's groups, the students, a quiz's participants. Kept
    // apart from the committee's attendance, so its quorum, "present of" figure and votes never change.
    var invited by remember { mutableStateOf(meeting.invited) }
    var invitedPeople by remember { mutableStateOf(meeting.invitedPeople) }
    var invitedEmails by remember { mutableStateOf(meeting.invitedEmails) }
    var invitedPresent by remember { mutableStateOf(meeting.invitedPresent) }
    val inviteChoices = invites?.let { rememberInviteChoices(it) }.orEmpty()
    // Who is invited changes only by someone who may invite every group invited (the database agrees); others keep it.
    val changesInvites = invites != null && invited.all { s -> inviteChoices.any { it.source == s } }
    /** Works out who is invited from the groups chosen, each person once and never one already in the meeting's committees. */
    fun refreshInvited() {
        val inCommittee = people.map { it.first }.toSet() + committeeEmails.map { it.lowercase() }.flatMap { listOf(it, "e:$it") }
        val now = mv.mns.ngo.data.MeetingInvites.people(inviteChoices.filter { it.source in invited }.sortedBy { invited.indexOf(it.source) }
            .map { it.people }, inCommittee)
        invitedPeople = now.associate { it.key to it.name }
        invitedEmails = now.mapNotNull { it.email }.distinct()
        invitedPresent = invitedPresent.filter { it in invitedPeople }
    }
    var kind by rememberSaveable { mutableStateOf(meeting.kind) }
    var held by rememberSaveable { mutableStateOf(meeting.held) }
    // A held meeting's record in parts (reviewer, 2026-12-27); planning and asking stay one short form.
    val inParts = held && mode != FORM_ASK
    var part by rememberSaveable { mutableStateOf<String?>(null) }
    var cameFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val partFocus = remember { MEETING_PARTS.associateWith { androidx.compose.ui.focus.FocusRequester() } }
    fun leavePart() { cameFrom = part; part = null }
    LaunchedEffect(part, cameFrom) { if (part == null) cameFrom?.let { from -> runCatching { partFocus.getValue(from).requestFocus() } } }
    var date by rememberSaveable { mutableStateOf(meeting.date) }
    var time by rememberSaveable { mutableStateOf(meeting.time) }
    var endTime by rememberSaveable { mutableStateOf(meeting.endTime) }
    var number by rememberSaveable { mutableStateOf(meeting.number) }
    var title by rememberSaveable { mutableStateOf(meeting.title) }
    var place by rememberSaveable { mutableStateOf(meeting.place) }
    var agenda by rememberSaveable { mutableStateOf(meeting.agenda.joinToString("\n")) }
    // Everyone present by default when a planned meeting is marked as held.
    var present by rememberSaveable { mutableStateOf(meeting.present) }
    var late by rememberSaveable { mutableStateOf(meeting.late) }
    var apologies by rememberSaveable { mutableStateOf(meeting.apologies) }
    var chair by rememberSaveable { mutableStateOf(meeting.chair) }
    var guests by rememberSaveable { mutableStateOf(meeting.guests.joinToString("\n")) }
    var decisions by remember { mutableStateOf(meeting.decisions) }
    var editingDecision by remember { mutableStateOf<Decision?>(null) }
    var discussed by remember { mutableStateOf(meeting.discussed) }
    var editingDiscussed by remember { mutableStateOf<Discussed?>(null) }
    var newFor by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf(meeting.minutes) }
    var closingNote by rememberSaveable { mutableStateOf(meeting.closingNote) }
    var followUps by remember { mutableStateOf(meeting.followUps) }
    var corrections by remember { mutableStateOf(meeting.corrections) }
    var newWhat by rememberSaveable { mutableStateOf("") }
    var newWho by rememberSaveable { mutableStateOf("") }
    var typingWho by rememberSaveable { mutableStateOf(false) }
    var newDue by rememberSaveable { mutableStateOf("") }
    var official by rememberSaveable { mutableStateOf(meeting.official) }
    var link by rememberSaveable { mutableStateOf(meeting.link) }
    var where by rememberSaveable { mutableStateOf(meeting.whereKind) }
    var timeError by remember { mutableStateOf(false) }
    // A held meeting saved with nobody marked present is asked about first (owner, 2026-12-30).
    var presentError by remember { mutableStateOf(false) }
    // A meeting recorded as held is on a day that has come (reviewer, build 306: one dated 8 Jan 2027 was under Home's
    // latest meetings in 2026).
    var dateError by remember { mutableStateOf(false) }
    var audience by rememberSaveable { mutableStateOf(meeting.audience) }
    // Reading the minutes as they will be, without leaving this page (nothing typed is lost).
    var reading by rememberSaveable { mutableStateOf(false) }
    var agendaError by remember { mutableStateOf(false) }
    val agendaFocus = remember { InputFocus() }
    val edit = !busy
    val presentPeople = people.filter { it.first in present }

    /** How many each committee taking part needs present now, out of its people. */
    fun quorumsNow(): Map<String, Int> = (listOf(group to groupPeople) + jointWith.mapNotNull { j -> otherGroups.firstOrNull { it.id == j } }
        .map { g -> g to jointPeople(listOf(g.id)) }).associate { (g, its) -> g.id to g.quorum.needed(its.size) }.filterValues { it > 0 }
    /** The meeting as it stands on this page. */
    fun current() = meeting.copy(kind = kind, held = held, date = date, time = time.trim(), endTime = if (held) endTime.trim() else "",
        number = number.trim(), title = title.trim(), agenda = Meeting.lines(agenda),
        present = if (held) present else emptyList(), late = if (held) late.filter { it in present } else emptyList(),
        apologies = if (held) apologies.filter { it !in present } else emptyList(), chair = if (held) chair else "",
        guests = Meeting.lines(guests), decisions = if (held) decisions else emptyList(),
        discussed = if (held) discussed else emptyList(), minutes = minutes.trim(),
        // A decision taken away takes its link with it: the follow-up then stands on its own.
        closingNote = closingNote.trim(), followUps = followUps.map { f -> if (f.decision.isEmpty() || decisions.any { it.id == f.decision }) f else f.copy(decision = "") }, corrections = corrections,
        official = official, where = where, place = if (where == Meeting.ONLINE) "" else place.trim(),
        link = if (where == Meeting.IN_PERSON) "" else link.trim(), audience = if (official) audience else Meeting.ONLY_GROUP,
        total = if (held) membersOn(date, (present + apologies).distinct()) else 0, jointWith = jointWith, outsideOrgs = Meeting.lines(outsideOrgs),
        // Kept once held; worked out from each committee's quorum on the day it is first recorded as held.
        quorums = if (!held) emptyMap() else meeting.quorums.takeIf { meeting.held && it.isNotEmpty() } ?: quorumsNow(),
        invited = invited, invitedPeople = if (invited.isEmpty()) emptyMap() else invitedPeople,
        invitedEmails = if (invited.isEmpty()) emptyList() else invitedEmails,
        invitedPresent = if (held && invited.isNotEmpty()) invitedPresent.filter { it in invitedPeople } else emptyList())
    /** Puts a saved meeting's values on the page (opening it, or taking in someone else's change). */
    fun load(m: Meeting) {
        kind = m.kind; held = m.held; date = m.date; time = m.time; endTime = m.endTime; number = m.number; title = m.title
        place = m.place; agenda = m.agenda.joinToString("\n")
        present = m.present
        late = m.late; apologies = m.apologies; chair = m.chair; guests = m.guests.joinToString("\n"); decisions = m.decisions
        discussed = m.discussed; minutes = m.minutes; closingNote = m.closingNote; followUps = m.followUps; corrections = m.corrections
        official = m.official; link = m.link; where = m.whereKind; audience = m.audience
        jointWith = m.jointWith; outsideOrgs = m.outsideOrgs.joinToString("\n")
        invited = m.invited; invitedPeople = m.invitedPeople; invitedEmails = m.invitedEmails; invitedPresent = m.invitedPresent
    }
    // Live (LiveForm): a planner or secretary saving this meeting while it is open here reaches this page at once.
    var opened by remember { mutableStateOf(current()) }
    val live = rememberLiveForm(stored ?: meeting, unchangedHere = { current() == opened }) { m ->
        // Taken in as this page would have opened it: still being recorded as held when recording.
        load(if (recording && !m.held) m.copy(held = true, present = emptyList()) else m); opened = current()
    }
    /**
     * Saves (or sends) what is on the page: a meeting is called for a time, and an official one with
     * its agenda; a chair asking may leave everything to the planners.
     */
    fun checked(then: (Meeting) -> Unit) {
        timeError = mode != FORM_ASK && !held && time.isBlank()
        agendaError = mode != FORM_ASK && official && !held && Meeting.lines(agenda).isEmpty()
        presentError = mode != FORM_ASK && held && people.isNotEmpty() && present.isEmpty()
        dateError = mode != FORM_ASK && held && date > mv.mns.ngo.data.Conditions.today()
        when {
            dateError -> Unit
            agendaError -> agendaFocus.request()
            presentError -> Unit
            !timeError -> {
                // Saved with the groups' people as they are now (someone who joined a group since is invited too).
                if (changesInvites && invited.isNotEmpty()) refreshInvited()
                then(current())
            }
        }
    }

    if (reading) {
        val shown = current()
        BackHandler { reading = false }
        MinutesPage(stringResource(R.string.meeting_heading, group.shownName), minutesOf(shown),
            if (shown.approved) null else stringResource(R.string.minutes_draft_note), onBack = { reading = false },
            headings = minutesTemplateOf(group.minutesTemplate, group.offerAbstain).headings)
        return
    }
    editingDiscussed?.let { n ->
        BackHandler { editingDiscussed = null }
        DiscussedPage(n, Meeting.lines(agenda), isNew = discussed.none { it.id == n.id }, canChange = edit, joint = jointWith.isNotEmpty(),
            onDone = { saved ->
                discussed = if (discussed.any { it.id == saved.id }) discussed.map { if (it.id == saved.id) saved else it } else discussed + saved
                editingDiscussed = null
            },
            onRemove = { discussed = discussed.filter { it.id != n.id }; editingDiscussed = null },
            onCancel = { editingDiscussed = null })
        return
    }
    editingDecision?.let { d ->
        BackHandler { editingDecision = null }
        DecisionPage(d, Meeting.lines(agenda), presentPeople.map { it.second }, shareable = official && audience == Meeting.EVERYONE,
            reportYear = if (kind == Meeting.ANNUAL && date.length >= 4) ((date.take(4).toIntOrNull() ?: 1) - 1).toString() else "",
            informal = !official,
            isNew = decisions.none { it.id == d.id }, canChange = edit, abstain = group.offerAbstain,
            onDone = { saved ->
                decisions = if (decisions.any { it.id == saved.id }) decisions.map { if (it.id == saved.id) saved else it } else decisions + saved
                editingDecision = null
            },
            onRemove = { decisions = decisions.filter { it.id != d.id }; editingDecision = null },
            onCancel = { editingDecision = null })
        return
    }

    // A joint meeting is one record the committees taking part all read (the database cannot hide a part of a record),
    // so its notes say who sees them (reviewer, 2026-12-27: "only the group sees" was not true there).
    val notesLabel = if (jointWith.isEmpty()) R.string.meeting_notes else R.string.meeting_notes_joint
    val partName = when (part) {
        PART_DETAILS -> stringResource(R.string.meeting_part_details)
        PART_PEOPLE -> stringResource(R.string.meeting_attendance)
        PART_DISCUSSED -> stringResource(R.string.discussed_heading)
        PART_DECISIONS -> stringResource(R.string.meeting_part_decisions)
        PART_NOTES -> stringResource(notesLabel)
        PART_FOLLOW_UPS -> stringResource(R.string.follow_ups_heading)
        else -> null
    }
    key(part) { Page(top = { Heading(partName?.let { stringResource(R.string.meeting_part_heading, group.shownName, it) } ?: stringResource(when {
        mode == FORM_ASK -> R.string.meeting_ask_heading
        held -> R.string.meeting_heading
        else -> R.string.meeting_plan_heading
    }, group.name)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        live.Shown(busy, Modifier.padding(horizontal = 4.dp))
        if (mode == FORM_ASK) {
            Text(stringResource(R.string.meeting_ask_help), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        }
        if (inParts && part != null) BackHandler { leavePart() }
        if (held && part == null) {
            // Where the record stands, at a glance (reviewer, 2026-12-27: compact summaries of the parts), so one sees
            // what is done before going through the form.
            val presentHere = (groupPeople + jointPeople(jointWith)).map { it.first }.distinct().count { it in present }
            Section {
                Text(stringResource(R.string.meeting_record_so_far, presentHere, discussed.size, decisions.size, followUps.size),
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
            }
            // The record in parts (reviewer, 2026-12-27: a workspace, not one long form): each part its own page, said
            // with what it holds, and the way back lands on it again.
            if (inParts) {
                SectionTitle(stringResource(R.string.meeting_parts_heading))
                Section {
                    val presentCount = (groupPeople + jointPeople(jointWith)).map { it.first }.distinct().count { it in present }
                    val nothingYet = stringResource(R.string.meeting_part_empty)
                    listOf(
                        PART_DETAILS to (stringResource(R.string.meeting_part_details) to listOf(Dates.shown(date), time, place).filter { it.isNotBlank() }.joinToString(", ")),
                        PART_PEOPLE to (stringResource(R.string.meeting_attendance) to stringResource(R.string.meeting_part_people_said, presentCount, apologies.size)),
                        // What each holds in words, not a bare number (reviewer, 2026-12-27): its first items, or nothing yet.
                        PART_DISCUSSED to (stringResource(R.string.discussed_heading) to (partSummary(discussed.map { it.title }) ?: nothingYet)),
                        PART_DECISIONS to (stringResource(R.string.meeting_part_decisions) to (partSummary(decisions.map { it.text }) ?: nothingYet)),
                        PART_NOTES to (stringResource(notesLabel) to stringResource(if (minutes.isBlank() && closingNote.isBlank()) R.string.meeting_part_empty else R.string.meeting_part_written)),
                        PART_FOLLOW_UPS to (stringResource(R.string.follow_ups_heading) to (partSummary(followUps.map { it.what }) ?: nothingYet))
                    ).forEachIndexed { i, (id, words) ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).focusRequester(partFocus.getValue(id))
                                .clickable(onClickLabel = stringResource(R.string.org_open), role = Role.Button) { part = id }
                                .padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(words.first, style = MaterialTheme.typography.titleMedium)
                                if (words.second.isNotBlank()) Text(words.second, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(painterResource(R.drawable.ic_row_open), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { reading = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.meeting_read_minutes))
            }
        }
        if (!inParts || part == PART_DETAILS) {
        Section {
            DropDownChoice(stringResource(R.string.meeting_official), listOf("official" to stringResource(R.string.meeting_official_yes),
                "informal" to stringResource(R.string.meeting_official_no)), if (official) "official" else "informal", edit) {
                official = it == "official"
                agendaError = false
            }
            Text(stringResource(if (official) R.string.meeting_official_yes_help else R.string.meeting_official_no_help),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // Only the kinds the group's meetings may be, asked only when there are several; a record keeps the kind it has.
            val kinds = (group.meetingKindsNow + kind).distinct().let { k -> Meeting.KINDS.filter { it in k } }
            if (kinds.size > 1) {
                DropDownChoice(stringResource(R.string.meeting_kind), kinds.map { it to kindName(it) }, kind, edit) { kind = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            DateChoice(stringResource(R.string.meeting_date), date.ifEmpty { null }, enabled = edit,
                error = if (dateError) stringResource(R.string.error_meeting_held_later) else null) { if (it != null) { date = it; dateError = false } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // Picked on the clock; a meeting is called for a time.
            TimeChoice(stringResource(if (held) R.string.meeting_began else R.string.meeting_time), time.ifBlank { null }, edit,
                error = if (timeError) stringResource(R.string.error_meeting_time) else null) { time = it.orEmpty(); timeError = false }
            if (!held && clashCheck != null && date.isNotEmpty()) ClashLine(clashCheck, date, time, edit) { time = it; timeError = false }
            if (held) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TimeChoice(stringResource(R.string.meeting_ended), endTime.ifBlank { null }, edit) { endTime = it.orEmpty() }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // In person, online or both: only the fields that fit are asked.
            DropDownChoice(stringResource(R.string.meeting_where), listOf(Meeting.IN_PERSON to stringResource(R.string.meeting_where_place),
                Meeting.ONLINE to stringResource(R.string.meeting_where_online), Meeting.BOTH to stringResource(R.string.meeting_where_both)),
                where, edit) { where = it }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (where != Meeting.ONLINE) {
                    TextInput(place, { place = it }, stringResource(R.string.meeting_place), kind = InputKind.Words, enabled = edit)
                }
                if (where != Meeting.IN_PERSON) {
                    TextInput(link, { link = it }, stringResource(R.string.meeting_link), kind = InputKind.Link,
                        help = stringResource(R.string.meeting_link_help), enabled = edit)
                }
                if (official && recording) {
                    TextInput(number, { number = it }, stringResource(R.string.meeting_number),
                        help = stringResource(R.string.meeting_number_help), enabled = edit)
                }
                TextInput(title, { title = it }, stringResource(R.string.meeting_title), kind = InputKind.Words,
                    help = stringResource(R.string.meeting_title_help), enabled = edit)
                TextInput(agenda, { agenda = it; agendaError = false }, stringResource(R.string.meeting_agenda), kind = InputKind.Lines,
                    error = if (agendaError) stringResource(R.string.error_meeting_agenda) else null,
                    help = stringResource(R.string.meeting_lines_help), enabled = edit, focus = agendaFocus)
            }
            if (recording) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.meeting_held), stringResource(R.string.meeting_held_help), held, edit) { held = it }
            }
            // Only an official meeting is shared; the line under the choice says what it does.
            if (official) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.meeting_audience), mv.mns.ngo.ui.access.audienceChoices(), audience, edit) { audience = it }
                Text(if (audience == Meeting.EVERYONE) stringResource(R.string.meeting_audience_everyone_help, group.shownName)
                    else stringResource(R.string.meeting_audience_group_help, group.shownName), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
        // Taking part: where there are other groups, or groups to invite; extra choices appear only when one is added
        // (reviewer, 2026-12-21).
        if (otherGroups.isNotEmpty() || inviteChoices.isNotEmpty() || invited.isNotEmpty()) {
            SectionTitle(stringResource(R.string.meeting_joint_heading))
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (otherGroups.isNotEmpty()) MultiDropDownChoice(stringResource(R.string.meeting_joint_groups), otherGroups.filter { !it.closed }.map { it.id to it.name },
                        jointWith.toSet(), enabled = edit) { picked ->
                        // In the order chosen, up to the most the database checks.
                        val before = jointWith
                        jointWith = (jointWith.filter { it in picked } + picked.filter { it !in jointWith }).take(Meeting.MOST_JOINT)
                        // A committee taken off takes its people's attendance with it (reviewer, 2026-12-27: "Present: 10
                        // chosen" with "11 present" under it), unless they are also in a committee still taking part.
                        val staying = (groupPeople + jointPeople(jointWith)).map { it.first }.toSet()
                        val gone = jointPeople(before.filter { it !in jointWith }).map { it.first }.filter { it !in staying }.toSet()
                        if (gone.isNotEmpty()) { present = present - gone; late = late - gone; apologies = apologies - gone }
                        val added = jointPeople(jointWith.filter { it !in before }).filter { k -> groupPeople.none { it.first == k.first } }
                        if (held && added.isNotEmpty()) {
                            // A meeting recorded before as one committee's, with the other's people typed as guests (owner,
                            // 2026-12-26): those guests become present as that committee's people, and nobody else is
                            // marked. A meeting with no such guests marks the committee present, as the group's own.
                            val (wereGuests, stillGuests) = guestsAmong(Meeting.lines(guests), added)
                            if (wereGuests.isNotEmpty()) {
                                present = (present + wereGuests.map { it.first }).distinct()
                                guests = stillGuests.joinToString("\n")
                                movedGuests = wereGuests.map { it.second }
                            } else present = (present + added.map { it.first }.filter { it !in apologies }).distinct()
                        }
                    }
                    if (movedGuests.isNotEmpty()) StatusText(stringResource(R.string.meeting_joint_guests_moved, movedGuests.joinToString(", ")),
                        isError = false, Modifier, live = true)
                    if (otherGroups.isNotEmpty()) Text(stringResource(R.string.meeting_joint_groups_help, Meeting.MOST_JOINT), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // Groups invited from outside the committees (owner, 2026-12-30), each said with how many it holds.
                    if (inviteChoices.isNotEmpty() || invited.isNotEmpty()) {
                        val options = inviteChoices.map { c ->
                            c.source to pluralStringResource(R.plurals.meeting_invite_option, c.people.size, c.name, c.people.size)
                        } + invited.filter { s -> inviteChoices.none { it.source == s } }.map { it to stringResource(R.string.meeting_invite_unseen) }
                        MultiDropDownChoice(stringResource(R.string.meeting_invite_groups), options, invited.toSet(), enabled = edit && changesInvites) { picked ->
                            invited = (invited.filter { it in picked } + picked.filter { it !in invited }).take(mv.mns.ngo.data.MeetingInvites.MOST_SOURCES)
                            refreshInvited()
                        }
                        Text(when {
                            !changesInvites -> stringResource(R.string.meeting_invite_not_yours)
                            invited.isEmpty() -> stringResource(R.string.meeting_invite_help, mv.mns.ngo.data.MeetingInvites.MOST_SOURCES)
                            else -> pluralStringResource(R.plurals.meeting_invited_now, invitedPeople.size, invitedPeople.size, invitedEmails.size)
                        }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextInput(outsideOrgs, { outsideOrgs = it }, stringResource(R.string.meeting_joint_outside), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_joint_outside_help), enabled = edit)
                }
            }
        }
        }
        if (held) {
            if (part == PART_PEOPLE) {
            SectionTitle(stringResource(R.string.meeting_attendance))
            Section {
                if (people.isEmpty()) {
                    Text(stringResource(R.string.meeting_no_people), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                } else {
                    MultiDropDownChoice(stringResource(R.string.meeting_present), people, present.toSet(), enabled = edit) { picked ->
                        present = people.map { it.first }.filter { it in picked }
                        presentError = false
                    }
                    if (presentError) StatusText(stringResource(R.string.meeting_present_needed), isError = true, Modifier.padding(horizontal = 16.dp))
                    // Counted from the same people the choice shows; at a joint meeting each committee's own quorum
                    // (reviewer, 2026-12-27): one in two committees counts in each, guests in none.
                    val committees = listOf(group to groupPeople) + jointWith.mapNotNull { j -> otherGroups.firstOrNull { it.id == j } }
                        .map { g -> g to jointPeople(listOf(g.id)) }
                    committees.forEach { (g, its) ->
                        val here = its.count { it.first in present }
                        val needed = current().neededOf(g.id, g.quorum, its.size)
                        quorumLine(here, needed)?.let { line ->
                            StatusText(if (committees.size > 1) stringResource(R.string.meeting_joint_group_line, g.shownName, line) else line,
                                isError = here < needed, Modifier.padding(horizontal = 16.dp), live = false)
                        }
                    }
                    if (presentPeople.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        MultiDropDownChoice(stringResource(R.string.meeting_late), presentPeople, late.filter { it in present }.toSet(), enabled = edit) { picked ->
                            late = presentPeople.map { it.first }.filter { it in picked }
                        }
                    }
                    val notPresent = people.filter { it.first !in present }
                    if (notPresent.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        MultiDropDownChoice(stringResource(R.string.meeting_apologies), notPresent, apologies.filter { it !in present }.toSet(), enabled = edit) { picked ->
                            apologies = notPresent.map { it.first }.filter { it in picked }
                        }
                    }
                    // Who chaired: those present who may chair (or anyone present when the group has not said).
                    val chairs = presentPeople.filter { rights.chairKeys.isEmpty() || it.first in rights.chairKeys }.map { (key, name) -> rights.titled(key, name) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropDownChoice(stringResource(R.string.meeting_chair), listOf("" to stringResource(R.string.meeting_chair_none)) +
                        (chairs + listOfNotNull(chair.ifBlank { null })).distinct().map { it to it }, chair, edit) { chair = it }
                }
                // Who came of those invited (owner, 2026-12-30): kept apart, never counted to the quorum and never voting.
                if (invitedPeople.isNotEmpty()) {
                    val list = invitedPeople.entries.sortedBy { it.value.lowercase() }.map { it.key to it.value }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    MultiDropDownChoice(stringResource(R.string.meeting_invited_came), list, invitedPresent.toSet(), enabled = edit) { picked ->
                        invitedPresent = list.map { it.first }.filter { it in picked }
                    }
                    Text(stringResource(R.string.meeting_invited_came_count, invitedPresent.count { it in invitedPeople }, list.size),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                Column(Modifier.padding(16.dp)) {
                    TextInput(guests, { guests = it }, stringResource(R.string.meeting_guests), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_lines_help), enabled = edit)
                }
            }
            }
            if (part == PART_DISCUSSED) {
            // Proceedings in three kinds (reviewer, 2026-12-21): discussed or noted, decisions, follow-ups.
            if (recording || discussed.isNotEmpty()) {
                SectionTitle(pluralStringResource(R.plurals.meeting_discussed_count, discussed.size, discussed.size))
                Section {
                    if (discussed.isEmpty()) {
                        Text(stringResource(R.string.meeting_discussed_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                    }
                    discussed.forEachIndexed { index, n -> key(n.id) {
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .clickable(onClickLabel = stringResource(R.string.org_open), role = Role.Button) { editingDiscussed = n }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            // The words' own numbering kept, not doubled; a long one in ordinary weight (reviewer, 2026-12-27).
                            Text(Meeting.agendaLine(index, n.title), style = if (n.title.length <= 80) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
                            if (n.notes.isNotBlank()) Text(n.notes, style = MaterialTheme.typography.bodyLarge.inOwnDirection(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    } }
                }
                if (recording) {
                    OutlinedButton(onClick = { editingDiscussed = Discussed(Discussed.newId(), "") }, enabled = edit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.discussed_add)) }
                }
            }
            }
            if (part == PART_DECISIONS) {
            // Decisions, each opening its own page: what was decided, and how.
            SectionTitle(pluralStringResource(R.plurals.meeting_decisions_count, decisions.size, decisions.size))
            Section {
                if (decisions.isEmpty()) {
                    Text(stringResource(R.string.meeting_decisions_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                }
                decisions.forEachIndexed { index, d -> key(d.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .clickable(onClickLabel = stringResource(R.string.org_open), role = Role.Button) { editingDecision = d }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(numbered(index, d.text), style = if (d.text.length <= 80) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
                        Text(decisionWords(d), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } }
            }
            if (recording) {
                OutlinedButton(onClick = { editingDecision = Decision(Decision.newId(), "") }, enabled = edit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.decision_add)) }
            }
            }
            if (part == PART_NOTES) {
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(minutes, { minutes = it }, stringResource(notesLabel), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_notes_help), enabled = edit)
                    TextInput(closingNote, { closingNote = it }, stringResource(R.string.meeting_closing_note), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_closing_note_help), enabled = edit)
                }
            }
            }
            if (part == PART_FOLLOW_UPS) {
            // What is to be done after the meeting, followed up until done. With Tasks, as tasks from the meeting's page (one
            // record, owner, 2026-12-18); follow-ups written before stay here as they were.
            if (followUpsAreTasks && followUps.isEmpty()) {
                StatusText(stringResource(R.string.follow_ups_are_tasks), isError = false, Modifier.padding(horizontal = 4.dp), live = false)
            } else {
            SectionTitle(stringResource(R.string.follow_ups_heading))
            Section {
                if (followUps.isEmpty()) {
                    Text(stringResource(R.string.follow_ups_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                }
                followUps.forEachIndexed { index, f -> key(f.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(followUpWords(f, decisions), stringResource(R.string.follow_up_done_help), f.done, edit) { on ->
                        followUps = followUps.map { if (it.id == f.id) it.copy(done = on) else it }
                    }
                    if (edit) {
                        val spoken = stringResource(R.string.follow_up_remove_named, f.what)
                        TextButton(onClick = { followUps = followUps.filter { it.id != f.id } },
                            modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
                            Text(stringResource(R.string.follow_up_remove))
                        }
                    }
                } }
                if (edit && !followUpsAreTasks) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextInput(newWhat, { newWhat = it }, stringResource(R.string.follow_up_what), enabled = edit)
                    }
                    // Who does it: one of the meeting's people, found by typing part of a name (reviewer, 2026-12-27: a
                    // known person, not a spelling), or someone else typed.
                    val known = people.map { it.second }.filter { it.isNotBlank() && !it.contains('@') }.distinct().sorted()
                    val otherWord = stringResource(R.string.follow_up_who_other)
                    val choice = when {
                        newWho.isEmpty() && !typingWho -> ""
                        newWho in known && !typingWho -> newWho
                        else -> WHO_OTHER
                    }
                    DropDownChoice(stringResource(R.string.follow_up_who), listOf("" to stringResource(R.string.follow_up_who_nobody)) +
                        known.map { it to it } + (WHO_OTHER to otherWord), choice, edit, search = true) { v ->
                        typingWho = v == WHO_OTHER
                        newWho = if (v == WHO_OTHER) "" else v
                    }
                    if (choice == WHO_OTHER) Column(Modifier.padding(horizontal = 16.dp)) {
                        TextInput(newWho, { newWho = it }, stringResource(R.string.follow_up_who_typed), kind = InputKind.Words, enabled = edit)
                    }
                    DateChoice(stringResource(R.string.follow_up_due), newDue.ifEmpty { null }, enabled = edit) { newDue = it.orEmpty() }
                    // Linked to the decision it carries out, or on its own (reviewer, 2026-12-21).
                    if (decisions.isNotEmpty()) {
                        DropDownChoice(stringResource(R.string.follow_up_for), listOf("" to stringResource(R.string.follow_up_on_its_own)) +
                            decisions.mapIndexed { i, d -> d.id to numbered(i, d.text) }, newFor.takeIf { id -> decisions.any { it.id == id } }.orEmpty(), edit) { newFor = it }
                    }
                    OutlinedButton(onClick = {
                        if (newWhat.isNotBlank()) {
                            followUps = followUps + FollowUp(FollowUp.newId(), newWhat.trim(), newWho.trim(), newDue,
                                decision = newFor.takeIf { id -> decisions.any { it.id == id } }.orEmpty())
                            newWhat = ""; newWho = ""; newDue = ""; newFor = ""; typingWho = false
                        }
                    }, enabled = edit, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.follow_up_add))
                    }
                }
            }
            }
            // Corrections asked for by the group's people; those who record mark them done.
            }
            if (part == null && corrections.isNotEmpty()) {
                SectionTitle(pluralStringResource(R.plurals.meeting_corrections_count, corrections.size, corrections.size))
                Section {
                    corrections.forEachIndexed { index, c -> key(c.id) {
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CheckRow(stringResource(R.string.meeting_correction_by, c.by, c.text), stringResource(R.string.meeting_correction_done_help),
                            c.done, edit) { on -> corrections = corrections.map { if (it.id == c.id) it.copy(done = on) else it } }
                    } }
                }
            }
        }
        if (presentError) StatusText(stringResource(R.string.meeting_present_needed), isError = true)
        // Said by the button too: the date may be on another part of the page.
        if (dateError) StatusText(stringResource(R.string.error_meeting_held_later), isError = true)
        Button(onClick = { checked(onSave) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(saveLabel)
        }
        if (inParts && part != null) {
            OutlinedButton(onClick = { leavePart() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.meeting_parts_back))
            }
        }
        if (onSend != null && held && meeting.status == Meeting.DRAFT && part == null) {
            OutlinedButton(onClick = { checked(onSend) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.meeting_send))
            }
        }
        if (part == null) OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    } }
}

private const val PART_DETAILS = "details"
private const val PART_PEOPLE = "people"
private const val PART_DISCUSSED = "discussed"
private const val PART_DECISIONS = "decisions"
private const val PART_NOTES = "notes"
/** The colours of a meeting's state in the list: approved, waiting, live, called off, planned. */
private const val STATE_DONE = 0xFF1B6B35.toInt()
private const val STATE_WAITING = 0xFF8A5A00.toInt()
internal const val STATE_LIVE = 0xFFA0154A.toInt()
private const val STATE_OFF = 0xFF5F6368.toInt()
private const val STATE_PLANNED = 0xFF2C5378.toInt()
/** "Someone else" in the follow-up's Who: typed, not chosen. */
private const val WHO_OTHER = "@other"
private const val PART_FOLLOW_UPS = "follow-ups"
private val MEETING_PARTS = listOf(PART_DETAILS, PART_PEOPLE, PART_DISCUSSED, PART_DECISIONS, PART_NOTES, PART_FOLLOW_UPS)

/** A part's first two items in short ("Book the boat; Call the council …"), or null when it has none. */
internal fun partSummary(items: List<String>): String? {
    val shown = items.filter { it.isNotBlank() }
    if (shown.isEmpty()) return null
    fun short(t: String) = t.trim().replace(Regex("\\s+"), " ").let { if (it.length > 60) it.take(57).trimEnd() + "…" else it }
    return shown.take(2).joinToString("; ") { short(it) } + if (shown.size > 2) " …" else ""
}

/** "2. Words", unless the words already begin with their own number ("1." or "1)"). */
internal fun numbered(index: Int, words: String): String =
    if (Regex("^\\s*\\d+[.)]").containsMatchIn(words)) words.trim() else "${index + 1}. ${words.trim()}"

/** Something discussed or noted: a title (from the agenda or written) and notes. Never a decision, never shared. */
/**
 * Of [people] (key, name), those written among [guests] (by name, spaces and capitals aside), and the guests left;
 * for a committee added to a meeting recorded with its people as guests.
 */
internal fun guestsAmong(guests: List<String>, people: List<Pair<String, String>>): Pair<List<Pair<String, String>>, List<String>> {
    fun plain(s: String) = s.trim().replace(Regex("\\s+"), " ").lowercase()
    val were = people.filter { p -> guests.any { plain(it) == plain(p.second) } }
    return were to guests.filter { g -> were.none { plain(it.second) == plain(g) } }
}

@Composable
internal fun DiscussedPage(start: Discussed, agenda: List<String>, isNew: Boolean, canChange: Boolean, joint: Boolean = false,
                           onDone: (Discussed) -> Unit, onRemove: () -> Unit, onCancel: () -> Unit) {
    var n by remember { mutableStateOf(start) }
    var titleError by remember { mutableStateOf(false) }
    val focus = remember { InputFocus() }
    Page(top = { Heading(stringResource(if (isNew) R.string.discussed_add else R.string.discussed_heading)) }) {
        Section {
            if (agenda.isNotEmpty()) {
                DropDownChoice(stringResource(R.string.decision_agenda_item), listOf("-1" to stringResource(R.string.decision_no_item)) +
                    agenda.mapIndexed { index, item -> index.toString() to Meeting.agendaLine(index, item) }, n.agendaItem.toString(), canChange) { chosen ->
                    val item = chosen.toInt()
                    n = n.copy(agendaItem = item, title = n.title.ifBlank { agenda.getOrNull(item).orEmpty() })
                    titleError = false
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(n.title, { n = n.copy(title = it); titleError = false }, stringResource(R.string.discussed_topic),
                    help = stringResource(R.string.discussed_topic_help),
                    error = if (titleError) stringResource(R.string.error_discussed_title) else null, enabled = canChange, focus = focus)
                // The details of what was said: kept in this group's minutes only, never on the notice board.
                TextInput(n.notes, { n = n.copy(notes = it) }, stringResource(R.string.discussed_details), kind = InputKind.Lines,
                    help = stringResource(if (joint) R.string.discussed_details_help_joint else R.string.discussed_details_help), enabled = canChange)
            }
        }
        if (canChange) {
            Button(onClick = {
                if (n.title.isBlank()) { titleError = true; focus.request() } else onDone(n.copy(title = n.title.trim(), notes = n.notes.trim()))
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.decision_done)) }
            if (!isNew) OutlinedButton(onClick = onRemove, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.discussed_remove))
            }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.decision_back))
        }
    }
}

/**
 * One decision: what was decided (picked from the agenda or written), and how: by vote (who
 * proposed and seconded it, from those present, and the count), agreed by everyone, or by most;
 * and, when the meeting is shared, whether this decision is shared or kept within the group for now.
 */
@Composable
internal fun DecisionPage(
    start: Decision,
    agenda: List<String>,
    present: List<String>,
    shareable: Boolean,
    /** The meeting is informal: it is never shared, but this decision may be on its own. */
    informal: Boolean,
    isNew: Boolean,
    canChange: Boolean,
    /** Whether the group's votes offer Abstain (a count already kept is shown anyway). */
    abstain: Boolean,
    onDone: (Decision) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
    /** At an annual general meeting: the year whose annual report a decision may approve (the year before), else "". */
    reportYear: String = ""
) {
    var d by remember { mutableStateOf(start) }
    var textError by remember { mutableStateOf(false) }
    var optionsError by remember { mutableStateOf(false) }
    val showAbstained = abstain || d.abstained > 0
    val focus = remember { InputFocus() }
    fun count(typed: String) = typed.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0
    val who = listOf("" to stringResource(R.string.decision_not_said)) + (present + listOf(d.proposedBy, d.secondedBy) + d.options.map { it.proposedBy }).filter { it.isNotBlank() }
        .distinct().map { it to it }
    Page(top = { Heading(stringResource(if (isNew) R.string.decision_add else R.string.decision_heading)) }) {
        Section {
            if (agenda.isNotEmpty()) {
                DropDownChoice(stringResource(R.string.decision_agenda_item), listOf("-1" to stringResource(R.string.decision_no_item)) +
                    agenda.mapIndexed { index, item -> index.toString() to Meeting.agendaLine(index, item) }, d.agendaItem.toString(), canChange) { chosen ->
                    val item = chosen.toInt()
                    // Picked from the agenda, its words are a start, tidied as needed.
                    d = d.copy(agendaItem = item, text = d.text.ifBlank { agenda.getOrNull(item).orEmpty() })
                    textError = false
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(Modifier.padding(16.dp)) {
                TextInput(d.text, { d = d.copy(text = it); textError = false }, stringResource(R.string.decision_text), kind = InputKind.Lines,
                    error = if (textError) stringResource(R.string.error_decision_text) else null,
                    help = stringResource(R.string.decision_text_help), enabled = canChange, focus = focus)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.decision_how), listOf(Decision.BY_VOTE to stringResource(R.string.decision_how_vote),
                Decision.BY_CHOICE to stringResource(R.string.decision_how_choice),
                Decision.BY_ALL to stringResource(R.string.decision_how_all), Decision.BY_MOST to stringResource(R.string.decision_how_most)),
                d.how, canChange) { how ->
                // Chosen between options: two empty options to fill in, more can be added.
                d = d.copy(how = how, options = if (how == Decision.BY_CHOICE && d.options.isEmpty()) listOf(VoteOption(""), VoteOption("")) else d.options)
                optionsError = false
            }
        }
        if (d.how == Decision.BY_VOTE) {
            SectionTitle(stringResource(R.string.decision_vote_heading))
            Section {
                DropDownChoice(stringResource(R.string.decision_proposed_by), who, d.proposedBy, canChange) { d = d.copy(proposedBy = it) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.decision_seconded_by), who, d.secondedBy, canChange) { d = d.copy(secondedBy = it) }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(d.inFavour.takeIf { it > 0 }?.toString().orEmpty(), { d = d.copy(inFavour = count(it)) },
                        stringResource(R.string.decision_for), kind = InputKind.Number, enabled = canChange)
                    TextInput(d.against.takeIf { it > 0 }?.toString().orEmpty(), { d = d.copy(against = count(it)) },
                        stringResource(R.string.decision_against), kind = InputKind.Number, enabled = canChange)
                    if (showAbstained) TextInput(d.abstained.takeIf { it > 0 }?.toString().orEmpty(), { d = d.copy(abstained = count(it)) },
                        stringResource(R.string.decision_abstained), kind = InputKind.Number, enabled = canChange)
                    StatusText(stringResource(R.string.decision_result, present.size,
                        stringResource(if (d.passed) R.string.decision_passed else R.string.decision_not_passed)), isError = !d.passed)
                }
            }
        }
        if (d.how == Decision.BY_CHOICE) {
            SectionTitle(stringResource(R.string.decision_choice_heading))
            d.options.forEachIndexed { index, option -> key(index) {
                val n = index + 1
                fun changed(o: VoteOption) { d = d.copy(options = d.options.mapIndexed { i, old -> if (i == index) o else old }); optionsError = false }
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextInput(option.text, { changed(option.copy(text = it)) }, stringResource(R.string.decision_option, n),
                            error = if (optionsError && option.text.isBlank()) stringResource(R.string.error_option_text) else null, enabled = canChange)
                        TextInput(option.votes.takeIf { it > 0 }?.toString().orEmpty(), { changed(option.copy(votes = count(it))) },
                            stringResource(R.string.decision_option_votes, n), kind = InputKind.Number, enabled = canChange)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropDownChoice(stringResource(R.string.decision_option_proposed, n), who, option.proposedBy, canChange) { changed(option.copy(proposedBy = it)) }
                    if (canChange && d.options.size > 2) {
                        TextButton(onClick = { d = d.copy(options = d.options.filterIndexed { i, _ -> i != index }) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.decision_option_remove, n)) }
                    }
                }
            } }
            if (canChange) {
                OutlinedButton(onClick = { d = d.copy(options = d.options + VoteOption("")) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.decision_option_add))
                }
            }
            if (showAbstained) {
                Section {
                    Column(Modifier.padding(16.dp)) {
                        TextInput(d.abstained.takeIf { it > 0 }?.toString().orEmpty(), { d = d.copy(abstained = count(it)) },
                            stringResource(R.string.decision_abstained), kind = InputKind.Number, enabled = canChange)
                    }
                }
            }
            StatusText(d.chosen?.let { stringResource(R.string.decision_chosen, it.text) } ?: stringResource(R.string.decision_tie), isError = false,
                Modifier.padding(horizontal = 4.dp))
        }
        if (shareable) {
            Section {
                CheckRow(stringResource(R.string.decision_share), stringResource(R.string.decision_share_help), d.shared, canChange) {
                    d = d.copy(shared = it)
                }
            }
        }
        // The annual report's approval, linked to this decision (reviewer, 2026-12-27).
        if (reportYear.isNotEmpty() || d.approvesReport.isNotEmpty()) {
            val year = d.approvesReport.ifEmpty { reportYear }
            Section {
                CheckRow(stringResource(R.string.decision_approves_report, year), stringResource(R.string.decision_approves_report_help),
                    d.approvesReport.isNotEmpty(), canChange) { d = d.copy(approvesReport = if (it) year else "") }
            }
        }
        if (informal) {
            Section {
                CheckRow(stringResource(R.string.decision_share_alone), stringResource(R.string.decision_share_alone_help), d.sharedAlone, canChange) {
                    d = d.copy(sharedAlone = it)
                }
            }
        }
        if (canChange) {
            Button(onClick = {
                // A choice needs at least two options; empty ones are left out.
                val options = d.options.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
                when {
                    // Emptied: no decision after all (owner, 2026-12-27: a past meeting with no decision must not be
                    // forced to have one). A decision kept before goes; a new one is simply not added.
                    d.text.isBlank() && !isNew -> onRemove()
                    d.text.isBlank() && options.isEmpty() -> onCancel()
                    d.text.isBlank() -> { textError = true; focus.request() }
                    d.how == Decision.BY_CHOICE && options.size < 2 -> optionsError = true
                    else -> onDone(d.copy(text = d.text.trim(), options = if (d.how == Decision.BY_CHOICE) options else emptyList()))
                }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.decision_done)) }
            if (!isNew) {
                OutlinedButton(onClick = onRemove, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.decision_remove))
                }
            }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.decision_back))
        }
    }
}

/**
 * A joint meeting another committee keeps, read as the committee's own meetings are (owner, 2026-12-27): its name
 * first, then when, then who keeps it. The committees sign, as its approval is the keeping committee's to show.
 */
@Composable
internal fun jointRow(j: mv.mns.ngo.data.JointMeeting, openLabel: String, onOpen: () -> Unit): ClassicRow.Item =
    ClassicRow.Item("j-${j.id}", j.title.ifBlank { stringResource(R.string.meeting_heading, j.fromName) },
        sentences(listOf(Dates.shown(j.date), stringResource(R.string.meeting_joint_kept_by, j.fromName))), openLabel,
        R.drawable.ic_tool_groups, STATE_PLANNED, onClick = onOpen)

/**
 * Meeting to activity: once (one link), for every official meeting held, wherever the meeting is read. Offered unless
 * known to be there already (owner, 2026-12-27: it never showed while the check had not answered); adding it twice is
 * refused anyway, as it is added in one step under the meeting's own id.
 */
@Composable
internal fun activityRow(meeting: Meeting, link: ActivityLink?, busy: Boolean): ClassicRow? = when {
    link == null || !meeting.official || !meeting.held || meeting.notHeld -> null
    link.onAdd != null && link.added == true -> ClassicRow.Line("in-activities", stringResource(R.string.meeting_in_activities))
    link.onAdd != null -> ClassicRow.Action("to-activity", stringResource(R.string.meeting_to_activity), enabled = !busy, onClick = link.onAdd)
    link.onSend != null && link.sent == true -> ClassicRow.Line("sent-to-activities", stringResource(R.string.meeting_sent_to_activities), tone = ClassicRow.WAIT)
    link.onSend != null -> ClassicRow.Action("send-to-activities", stringResource(R.string.meeting_send_to_activities), enabled = !busy, onClick = link.onSend)
    else -> null
}

/**
 * What a held meeting offers toward Activities: adding it ([onAdd], for those who record activities; [added] once it is
 * there), or sending it to them ([onSend]; [sent] while this person's request waits). Null values: not known yet.
 */
internal data class ActivityLink(val added: Boolean? = null, val onAdd: (() -> Unit)? = null, val sent: Boolean? = null, val onSend: (() -> Unit)? = null)

/**
 * A group's meetings as those outside it see them: only what it has shared with everyone (when,
 * who came, the decisions), newest first. [startMeeting]: one to open at once (from Home).
 */
@Composable
fun SharedMeetingsArea(
    orgId: String,
    group: Group,
    startMeeting: String?,
    onBack: () -> Unit,
    source: MeetingsSource = MeetingsSource()
) {
    var list by remember { mutableStateOf<List<SharedMeeting>?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(group.id, reload) {
        source.watchShared(orgId, group.id).collect { answer ->
            answer.fold({ list = it; problem = null }, { problem = messageForDatabaseError(it) })
        }
    }
    var pending by remember { mutableStateOf(startMeeting) }
    val fromHome = remember { startMeeting }
    LaunchedEffect(list, pending) {
        val loaded = list ?: return@LaunchedEffect
        pending?.let { id -> if (loaded.any { it.id == id }) open = id }
        pending = null
    }
    list?.firstOrNull { it.id == open }?.let { meeting ->
        // Opened from Home: back to Home at once.
        val close = { if (meeting.id == fromHome) onBack() else { returnTo = meeting.id; open = null } }
        BackHandler(onBack = close)
        SharedMeetingPage(meeting, onBack = close)
        return
    }
    BackHandler(onBack = onBack)
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        add(ClassicRow.Line("intro", stringResource(R.string.meetings_shared_intro, group.shownName)))
        val p = problem
        val loaded = list
        when {
            p != null -> {
                add(ClassicRow.Line("problem", stringResource(p), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again)) { problem = null; reload++ })
            }
            loaded == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            loaded.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.meetings_shared_none), tone = ClassicRow.EMPTY))
            else -> loaded.forEach { m ->
                add(ClassicRow.Item(m.id, listOf(Dates.shown(m.date), m.time, m.title).filter { it.isNotBlank() }.joinToString(", "),
                    sharedDetail(m), openLabel) { open = m.id })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_group), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meetings_heading, group.shownName)) }, rows = rows, focusId = returnTo)
}

/** "7 of 9 present. 3 decisions." */
@Composable
private fun sharedDetail(m: SharedMeeting): String = listOfNotNull(
    kindName(m.kind).takeIf { m.kind != Meeting.ORDINARY },
    m.place.ifBlank { null },
    when {
        m.total >= m.present.size && m.total > 0 -> stringResource(R.string.meeting_present_count, m.present.size, m.total)
        m.present.isNotEmpty() -> pluralStringResource(R.plurals.meeting_present_only, m.present.size, m.present.size)
        else -> null
    },
    if (m.approved) pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size)
    else stringResource(R.string.meeting_minutes_to_follow)
).joinToString(". ")

/**
 * One shared meeting, read only: once approved, its minutes as written for those outside the
 * group; before, when and where and who came, with the decisions and minutes to follow.
 */
@Composable
internal fun SharedMeetingPage(m: SharedMeeting, onBack: () -> Unit) {
    if (m.approved && m.minutes.isNotEmpty()) {
        MinutesPage(stringResource(R.string.meeting_heading, m.groupName), m.minutes, null, onBack)
        return
    }
    val rows = buildList {
        add(ClassicRow.Line("when", listOfNotNull(m.number.ifBlank { null }, Dates.shown(m.date), m.time.ifBlank { null }, kindName(m.kind),
            m.title.ifBlank { null }, m.place.ifBlank { null }).joinToString(". ")))
        // An informal meeting shares a decision alone, not who came.
        if (m.total > 0 || m.present.isNotEmpty()) {
            add(ClassicRow.Heading("h-present", if (m.total >= m.present.size && m.total > 0) stringResource(R.string.meeting_present_count, m.present.size, m.total)
                else pluralStringResource(R.plurals.meeting_present_only, m.present.size, m.present.size)))
            m.present.forEachIndexed { index, name -> add(ClassicRow.Line("p$index", name)) }
        }
        if (m.approved) {
            add(ClassicRow.Heading("h-decisions", pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size)))
            m.decisions.forEachIndexed { index, d -> add(ClassicRow.Line("d$index", stringResource(R.string.meeting_decision_numbered, index + 1, d))) }
        } else {
            add(ClassicRow.Line("later", stringResource(R.string.meeting_minutes_to_follow)))
        }
        add(ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meeting_heading, m.groupName)) }, rows = rows)
}

/**
 * At a joint meeting, a note for this committee alone (owner, 2026-12-27: committee notes are the committee's own
 * already; no second kind of private note): it opens the committee's note writing, for this meeting.
 */
@Composable
internal fun committeeNoteRow(committee: String, onOpen: () -> Unit): ClassicRow = ClassicRow.Item("committee-note",
    stringResource(R.string.meeting_committee_note), stringResource(R.string.meeting_committee_note_who, committee), stringResource(R.string.org_open),
    icon = R.drawable.ic_tool_notes, onClick = onOpen)

/** Meetings whose guests were linked this session (see [MeetingsArea]), so each is tried once. */
internal object GuestsLinked {
    private val done = mutableSetOf<String>()
    @Synchronized fun firstTime(orgId: String, meetingId: String): Boolean = done.add("$orgId|$meetingId")
}
