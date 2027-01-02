package mv.mns.ngo.ui.access

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Feature
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OfficeHolder
import mv.mns.ngo.data.OfficeHolders
import mv.mns.ngo.data.OfficeHoldersSource
import mv.mns.ngo.data.PastPerson
import mv.mns.ngo.data.Places
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.PositionsSource
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.meetings.MeetingRights
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.StatusText
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * Who may change [group] (null: a new group) set up by [parent], as the database rules decide:
 * those who manage the organisation change any group; with "Manage groups", people in a group
 * change the groups it set up (never the group itself, one beside it or one above it).
 */
internal fun canChangeGroup(membership: Membership, email: String, group: Group?, parent: String?, all: List<Group>): Boolean {
    if (membership.can(Permission.ManageOrganisation.id)) return true
    if (!membership.can(Permission.ManageGroups.id)) return false
    fun inGroup(id: String?) = id != null && all.firstOrNull { it.id == id }?.emails?.contains(email) == true
    return inGroup(parent) && (group == null || inGroup(group.parent))
}

/**
 * Groups (Home -> Committees and teams): the organisation's committees and teams as a ladder, one
 * group's page (the same for everyone), who is in it, its meetings, and, for those who may, its
 * set-up form. Loads what choosing people needs, as far as this person may see it: the members
 * register, people with access, and which member each email belongs to. [start]: a group and one
 * of its meetings to open at once (from Home).
 */
@Composable
fun GroupsArea(
    membership: Membership,
    actor: Actor,
    onBack: () -> Unit,
    start: Pair<String, String>? = null,
    /** A link shared into the app, to plan a meeting with in this group (group, link; owner, 2026-12-16). */
    startPlanLink: Pair<String, String>? = null,
    /** How this person is named (their member record), for those reading their notices and confirmations. */
    myName: String? = null,
    /** For those who record activities: a held meeting becomes an activity draft (group, meeting). */
    onToActivity: ((Group, mv.mns.ngo.data.Meeting, mv.mns.ngo.data.Activity) -> Unit)? = null,
    /** Activities is on but this person cannot record activities: meetings are sent there instead (owner, 2026-12-27). */
    sendsToActivities: Boolean = false,
    source: GroupsSource = GroupsSource(),
    access: AccessSource = AccessSource(),
    people: PeopleSource = PeopleSource(),
    positionsSource: PositionsSource = PositionsSource(),
    holdersSource: OfficeHoldersSource = OfficeHoldersSource()
) {
    val orgId = membership.orgId
    val canSeeAccess = membership.can(Permission.ViewAccess.id) || membership.can(Permission.ManageAccess.id)
    val canListMembers = membership.can(Permission.ListPeople.id)
    var groups by remember { mutableStateOf<List<Group>?>(null) }
    var everyone by remember { mutableStateOf<List<AccessEntry>>(emptyList()) }
    var register by remember { mutableStateOf<List<Person>>(emptyList()) }
    var links by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var positions by remember { mutableStateOf<List<Position>>(emptyList()) }
    // Who holds which position, now and before: readable by everyone in the organisation, so a
    // member sees who is in a committee by their position (People with access is not theirs to read).
    var holders by remember { mutableStateOf(OfficeHolders()) }
    // The group open (or [NEW]), and what of it is shown: its page, or [INSIDE_MEETINGS],
    // [INSIDE_PEOPLE] or [INSIDE_CHANGE] (the set-up form).
    var open by rememberSaveable { mutableStateOf(start?.first ?: startPlanLink?.first) }
    var inside by rememberSaveable { mutableStateOf(if (start != null || startPlanLink != null) INSIDE_MEETINGS else null) }
    // A note for this committee about a joint meeting, being written from the meeting.
    var meetingNote by remember { mutableStateOf<mv.mns.ngo.data.Note?>(null) }
    var startMeeting by rememberSaveable { mutableStateOf(start?.second) }
    // Coming back, focus returns to what was used: a group on the list, or a button of the group's page.
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var groupFocus by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(orgId) { source.watchList(orgId).collect { answer -> answer.getOrNull()?.let { groups = it } } }
    // People from outside added by name before are made people once (owner, 2026-12-03: never a bare name).
    val groupIds = groups?.map { it.id }
    LaunchedEffect(groupIds) {
        val all = groups
        if (all != null && membership.can(Permission.ManageOrganisation.id)) {
            source.keepOutsideNames(orgId, all, actor)
            source.keepApproversFlat(orgId, all, actor)
        }
    }
    LaunchedEffect(orgId) { if (canSeeAccess) access.watchList(orgId).collect { answer -> answer.getOrNull()?.let { everyone = it } } }
    LaunchedEffect(orgId) { if (canListMembers) people.watchList(orgId).collect { answer -> answer.getOrNull()?.let { register = it } } }
    // Members told apart by their member number where they are chosen (owner, 2026-12-03: two of the same name).
    var memberForm by remember { mutableStateOf<mv.mns.ngo.data.MemberForm?>(null) }
    LaunchedEffect(orgId) { if (canListMembers) people.watchForm(orgId).collect { answer -> answer.getOrNull()?.let { memberForm = it } } }
    val apart = mv.mns.ngo.ui.people.rememberMembersApart(orgId, register.filter { it.current }, memberForm)
    // Everyone in People this person may see who is not a member (volunteers, teachers...), offered when people are added
    // to a group, so the same person is linked, never typed again (owner, 2026-12-06).
    val inPeople = mv.mns.ngo.ui.people.rememberOthersInPeople(membership, register.map { it.id }.toSet())
    LaunchedEffect(orgId) { if (canSeeAccess) people.watchLinks(orgId).collect { answer -> answer.getOrNull()?.let { links = it } } }
    LaunchedEffect(orgId) { positionsSource.watchList(orgId).collect { answer -> answer.getOrNull()?.let { positions = it } } }
    LaunchedEffect(orgId) { holdersSource.watchAll(orgId).collect { answer -> answer.getOrNull()?.let { holders = it } } }
    // This person's own member record, so their attendance in a group of all members is found (owner, 2026-11-11).
    var myMember by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(orgId) { mv.mns.ngo.data.SelfServiceSource().watchMyMember(orgId, actor.email).collect { answer -> myMember = answer.getOrNull() } }

    val all = groups
    if (all == null) {
        BackHandler(onBack = onBack)
        Page { StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp)) }
        return
    }
    fun byPosition(g: Group) = g.byPosition(holders.now)
    /** Everyone in [g] with their place in it: by organisation position first, then those added. */
    fun whoIsIn(g: Group): List<Pair<String, String?>> =
        byPosition(g).map { h -> h.name to (positions.firstOrNull { it.id == h.positionId }?.name ?: h.position) } +
            g.people.sortedBy { it.name.lowercase() }.map { p -> p.name to g.positions.firstOrNull { it.id == p.position }?.name }
    fun countOf(g: Group) = if (g.allMembers) register.count { it.current && g.takesMember(it, memberForm) } else whoIsIn(g).size

    val group = all.firstOrNull { it.id == open }
    // A group not found (from Home, a meeting of a group since removed): the list is shown.
    LaunchedEffect(open, group == null) { if (open != null && open != NEW && group == null) { open = null; inside = null } }
    // This person as the groups see them: by email, and by their organisation position.
    val me = AccessEntry(actor.email, true, membership.owner, membership.permissions, position = membership.position)
    val meetingsOn = membership.has(Feature.Meetings)

    // A task opened or given from one of the committee's meetings: Back returns to the meeting.
    var meetingTask by remember { mutableStateOf<String?>(null) }
    var meetingDraft by remember { mutableStateOf<mv.mns.ngo.data.WorkTask?>(null) }
    var committeeTasks by remember { mutableStateOf<List<mv.mns.ngo.data.WorkTask>>(emptyList()) }
    val tasksOn = membership.has(Feature.Tasks) && group != null && (group.includes(me) || group.holds(group.chairs, me))
    LaunchedEffect(group?.id, tasksOn) {
        committeeTasks = emptyList()
        if (tasksOn && group != null) mv.mns.ngo.data.TasksSource().watchGroup(orgId, group.id).collect { a -> a.getOrNull()?.let { committeeTasks = it } }
    }
    if (group != null && inside == INSIDE_MEETINGS && (meetingTask != null || meetingDraft != null)) {
        mv.mns.ngo.ui.tasks.TasksArea(membership, actor, myName ?: actor.email, onBack = { meetingTask = null; meetingDraft = null },
            startTask = meetingTask, forGroup = group, startDraft = meetingDraft)
        return
    }
    // Its chat, for its people and chairs, where Messages is on and the committee turned its chat on (owner, 2026-12-28).
    val chatHere = membership.has(Feature.Messages) && group != null && group.chatOn && (group.includes(me) || group.holds(group.chairs, me))
    if (group != null && inside == INSIDE_CHAT && chatHere) {
        mv.mns.ngo.ui.messages.MessagesArea(membership, actor, myName ?: actor.email, listOf(group),
            onBack = { inside = null; groupFocus = FOCUS_CHAT }, startWith = group.id)
        return
    }
    if (group != null && inside == INSIDE_TASKS) {
        mv.mns.ngo.ui.tasks.TasksArea(membership, actor, myName ?: actor.email, onBack = { inside = null; groupFocus = FOCUS_TASKS }, forGroup = group)
        return
    }
    if (group != null && inside == INSIDE_MEETINGS) {
        // Opened from Home (a meeting there): Back from its meeting returns to Home, not through the groups.
        val back = if (start != null && startMeeting != null) onBack else ({ inside = null; startMeeting = null; groupFocus = FOCUS_MEETINGS })
        if (group.seesWork(me, all)) {
            val holding = byPosition(group)
            val rights = meetingRights(group, holding, membership, actor.email, me)
            // Any group's people as its meetings take them (a joint meeting marks those of the committees taking part).
            fun peopleOf(g: Group): List<Pair<String, String>> =
                if (g.allMembers) register.filter { it.current && g.takesMember(it, memberForm) }.sortedBy { it.name.lowercase() }
                    .map { GroupPerson.keyFor(it.id, null, it.name) to it.name }
                else g.people.map { it.key to it.name } + byPosition(g).map { h -> GroupPerson.keyFor(h.memberId, h.email, h.name) to h.name }
            fun emailsOf(g: Group): Map<String, String> = (g.people.mapNotNull { p -> p.email?.let { p.key to it } } +
                byPosition(g).map { h -> GroupPerson.keyFor(h.memberId, h.email, h.name) to h.email }).toMap()
            mv.mns.ngo.ui.meetings.MeetingsArea(
                orgId = orgId,
                group = group,
                // A group of all members takes attendance from the members register (for those who may list it).
                people = if (group.allMembers) register.filter { it.current && group.takesMember(it, memberForm) }.sortedBy { it.name.lowercase() }
                        .map { GroupPerson.keyFor(it.id, null, it.name) to it.name }
                    else group.people.map { it.key to it.name } +
                        holding.map { h -> GroupPerson.keyFor(h.memberId, h.email, h.name) to h.name },
                rights = rights,
                // Who uses the app among those who can be marked present, so those present can vote.
                emails = (group.people.mapNotNull { p -> p.email?.let { p.key to it } } +
                    holding.map { h -> GroupPerson.keyFor(h.memberId, h.email, h.name) to h.email } +
                    if (group.allMembers) links.entries.filter { (_, member) -> register.firstOrNull { it.id == member }?.let { group.takesMember(it, memberForm) } != false }
                        .map { (email, member) -> GroupPerson.keyFor(member, null, "") to email } else emptyList()).toMap(),
                actor = actor,
                startMeeting = startMeeting,
                planLink = startPlanLink?.takeIf { it.first == group.id }?.second,
                canImport = membership.can(mv.mns.ngo.data.Permission.ManageOrganisation.id),
                ownerImports = membership.owner,
                inGroup = group.includes(me),
                // A joint meeting's note for this committee: written in its notes, for that meeting (owner, 2026-12-27).
                onCommitteeNote = if (membership.has(Feature.Notices) && membership.has(Feature.Notes) && group.includes(me)) ({ keeper, name, id ->
                    meetingNote = mv.mns.ngo.data.Note(mv.mns.ngo.data.Note.newId(), "", "", groupId = group.id,
                        meetingGroup = keeper, meetingId = id, meetingName = name)
                    inside = INSIDE_NOTICES
                }) else null,
                myName = membership.name.orEmpty(),
                otherGroups = all.filter { it.id != group.id && !it.closed },
                stints = mv.mns.ngo.data.Attendance.stintsOf(group, holders, register.takeIf { canListMembers }, memberForm),
                stintsFor = { g -> mv.mns.ngo.data.Attendance.stintsOf(g, holders, register.takeIf { canListMembers }, memberForm) },
                myKeys = mv.mns.ngo.data.Attendance.myKeys(group, holders, actor.email, myMember),
                seesAllAttendance = mv.mns.ngo.ui.meetings.seesAllAttendance(rights, membership),
                tasks = if (!tasksOn) null else mv.mns.ngo.ui.meetings.MeetingTasks(committeeTasks, mv.mns.ngo.data.TaskMath.givesIn(group, me),
                    onGive = { m, d ->
                        meetingDraft = mv.mns.ngo.data.WorkTask("", d?.text?.trim()?.take(200).orEmpty(), group = group.id,
                            source = mv.mns.ngo.data.TaskSource(group.id, m.id, d?.id.orEmpty()))
                    },
                    onOpen = { meetingTask = it }),
                peopleOf = ::peopleOf,
                emailsOf = ::emailsOf,
                // Inviting People's groups, students and a quiz's participants (owner, 2026-12-30): any group in People for a
                // committee at the top, otherwise as this person's own permissions allow.
                // Guests linked to who they are (owner, 2026-12-30): the members and People's groups this person sees.
                knownPeople = register.map { it.id to it.name } + inPeople.values.map { it.id to it.name },
                invites = mv.mns.ngo.ui.meetings.InviteSetup(membership, atTop = group.parent == null,
                    emailOfMember = links.entries.associate { (email, member) -> member to email }),
                onToActivity = onToActivity?.let { go -> { m: mv.mns.ngo.data.Meeting, a: mv.mns.ngo.data.Activity -> go(group, m, a) } },
                sendsToActivities = sendsToActivities,
                onBack = back
            )
        } else {
            // Outside the group: only what it has shared with everyone.
            mv.mns.ngo.ui.meetings.SharedMeetingsArea(orgId, group, startMeeting, onBack = back)
        }
        return
    }
    if (group != null && inside == INSIDE_NOTICES && membership.has(Feature.Notices)) {
        // The group's own notices (owner, 2026-11-17), for whoever sees its work; who may post is the group's choice.
        mv.mns.ngo.ui.notices.NoticesArea(orgId, actor,
            group.people.firstOrNull { it.email == actor.email }?.name ?: holders.now.firstOrNull { it.email == actor.email }?.name ?: myName ?: actor.email,
            given = mv.mns.ngo.data.NoticeRights(me, membership.can(Permission.PostNotices.id), mine = all.filter { it.includes(me) }, all = all, group = group,
                boardKinds = mv.mns.ngo.data.NoticeKinds.onBoard(membership)),
            quietPosts = membership.has(Feature.Notes), startQuiet = meetingNote,
            onBack = {
                // Written from a meeting: back to that meeting, where it was asked for.
                val from = meetingNote
                if (from != null) { startMeeting = from.meetingId.takeIf { from.meetingGroup == group.id }; inside = INSIDE_MEETINGS }
                else { inside = null; groupFocus = FOCUS_NOTICES }
                meetingNote = null
            })
        return
    }
    if (group != null && inside == INSIDE_RULES && membership.has(Feature.Policies)) {
        // The group's own rules and procedures (owner, 2026-11-17), kept by those the group chooses.
        mv.mns.ngo.ui.policies.PoliciesArea(orgId, actor,
            group.people.firstOrNull { it.email == actor.email }?.name ?: holders.now.firstOrNull { it.email == actor.email }?.name ?: myName ?: actor.email,
            canManage = false, onBack = { inside = null; groupFocus = FOCUS_RULES }, group = group, me = me, groups = all,
            makesClassRules = membership.can(mv.mns.ngo.data.Permission.MakeClassRules.id) || membership.can(mv.mns.ngo.data.Permission.ManageClasses.id))
        return
    }
    if (group != null && inside == INSIDE_PEOPLE) {
        val back = { inside = null; groupFocus = FOCUS_PEOPLE }
        BackHandler(onBack = back)
        GroupPeoplePage(group, whoIsIn(group), onBack = back)
        return
    }
    val canChange = canChangeGroup(membership, actor.email, group, group?.parent, all)
    if (open == NEW || (group != null && inside == INSIDE_CHANGE && canChange)) {
        val cancel = {
            notice = null
            if (group == null) open = null else { inside = null; groupFocus = FOCUS_CHANGE }
        }
        BackHandler(enabled = !busy, onBack = cancel)
        val emailOf = links.entries.associate { (email, member) -> member to email }
        // Current members from the register (with their email when they use the app), then
        // people with access who are not in the register.
        val fromRegister = register.filter { it.current }.map { p -> GroupCandidate(GroupPerson.keyFor(p.id, null, p.name), p.name, p.id, emailOf[p.id], apart[p.id]) }
        val fromAccess = everyone.filter { it.active && it.email !in emailOf.values }
            .map { e -> GroupCandidate(GroupPerson.keyFor(null, e.email, e.email), e.email, null, e.email) }
        val fromPeople = inPeople.values.filter { it.current }.map { o -> GroupCandidate("p:" + o.id, o.name, null, null, o.roles, personId = o.id) }
        val candidates = (fromRegister + fromAccess + fromPeople).sortedBy { it.name.lowercase() }
        val names = register.associate { it.id to it.name }
        val topAllowed = membership.can(Permission.ManageOrganisation.id)
        val below = group?.let { Group.withBelow(it.id, all) }.orEmpty()
        val above = all.filter { !it.closed && it.id !in below && (topAllowed || actor.email in it.emails) }
        // Keyed by the group, so opening another group starts from that group's own record.
        key(open) {
        // The group as this page opened: saving checks nobody changed it meanwhile (reviewer, 2026-12-21).
        var openedAs by remember { mutableStateOf(group) }
        GroupPage(
            existing = group,
            all = all,
            aboveOptions = above,
            topAllowed = topAllowed,
            // Those who manage the organisation give any group anything, wherever it sits: the group above oversees,
            // it need not do the work (owner, 2026-12-02: an education committee under the executive runs the
            // classes). Someone managing groups only inside a group gives no more than the group above can do, or
            // than this group could already.
            limit = { parent -> if (topAllowed) null else parent?.let { p -> all.firstOrNull { it.id == p }?.reach(positions) }
                ?.let { it + group?.reach(positions).orEmpty() } },
            people = candidates,
            memberForm = memberForm.takeIf { canListMembers },
            register = register,
            onBase = { openedAs = it },
            tasksOn = membership.has(Feature.Tasks),
            messagesOn = membership.has(Feature.Messages),
            watchers = everyone.filter { it.active }.map { e -> e.email to (links[e.email]?.let { names[it] }?.let { n -> "$n, ${e.email}" } ?: e.email) },
            busy = busy,
            notice = notice,
            onSave = { saved ->
                busy = true
                notice = null
                scope.launch {
                    when (val result = source.save(orgId, saved, all, everyone, positions, actor, membership.can(Permission.ManageAccess.id), opened = openedAs)) {
                        ActionResult.Done -> {
                            notice = Notice(if (saved.closed && group?.closed != true) R.string.group_closed else R.string.group_saved, isError = false)
                            // Back on the group's own page, where the notice is said.
                            open = saved.id
                            inside = null
                            groupFocus = null
                        }
                        is ActionResult.Problem -> notice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onCancel = cancel,
            // Every position may give seats in any number of groups (owner, 2026-12-21: the treasurer sits in another
            // committee because they are the treasurer).
            orgPositions = positions,
            allPositions = positions,
            // As a value, not a function, so the form is redrawn when the holders arrive.
            holders = holders.now,
            meetingsOn = meetingsOn,
            noticesOn = membership.has(Feature.Notices),
            rulesOn = membership.has(Feature.Policies),
            positionPast = group?.let { g ->
                holders.past.filter { it.positionId in g.orgPositions }
                    .map { PastPerson(it.name, it.memberId, it.email, it.position, it.from, it.to) }
            }.orEmpty(),
            // A past holder added by mistake, taken off at once by those who manage access (the positions' own list).
            onRemovePositionPast = if (!membership.can(Permission.ManageAccess.id)) null else ({ p ->
                holders.past.firstOrNull { it.name == p.name && it.email == p.email && it.from == p.from && it.to == p.to && it.position == p.position }?.let { gone ->
                    busy = true
                    scope.launch {
                        notice = when (val r = holdersSource.removePast(orgId, gone, actor)) {
                            ActionResult.Done -> Notice(R.string.group_past_removed, isError = false)
                            is ActionResult.Problem -> Notice(r.message)
                        }
                        busy = false
                    }
                }
            })
        ) }
        return
    }
    if (group != null) {
        val back = { returnTo = group.id; open = null; inside = null; notice = null; groupFocus = null }
        BackHandler(onBack = back)
        // Its meetings for the dashboard, only for those who see its work (the database lets them read them all).
        var glance by remember(group.id) { mutableStateOf<List<mv.mns.ngo.data.Meeting>?>(null) }
        if (meetingsOn && group.seesWork(me, all)) LaunchedEffect(group.id) {
            mv.mns.ngo.data.MeetingsSource().watchList(orgId, group.id).collect { a -> a.getOrNull()?.let { glance = it } }
        }
        GroupView(
            meetings = glance,
            group = group,
            all = all,
            count = countOf(group),
            mine = group.includes(me),
            notice = notice,
            meetingsOn = meetingsOn,
            focusId = groupFocus,
            onMeetings = if (meetingsOn) ({ notice = null; inside = INSIDE_MEETINGS }) else null,
            onNotices = if (membership.has(Feature.Notices) && group.seesWork(me, all)) ({ notice = null; inside = INSIDE_NOTICES }) else null,
            onRules = if (membership.has(Feature.Policies) && group.seesWork(me, all)) ({ notice = null; inside = INSIDE_RULES }) else null,
            onTasks = if (membership.has(Feature.Tasks) && (group.includes(me) || group.holds(group.chairs, me))) ({ notice = null; inside = INSIDE_TASKS }) else null,
            onChat = if (chatHere) ({ notice = null; inside = INSIDE_CHAT }) else null,
            onPeople = { notice = null; inside = INSIDE_PEOPLE },
            onChange = if (canChange) ({ notice = null; inside = INSIDE_CHANGE }) else null,
            onBack = back
        )
        return
    }
    BackHandler(onBack = onBack)
    GroupsScreen(
        groups = all,
        canAdd = membership.can(Permission.ManageOrganisation.id) ||
            (membership.can(Permission.ManageGroups.id) && all.any { !it.closed && actor.email in it.emails }),
        notice = notice,
        returnTo = returnTo,
        onAdd = { notice = null; open = NEW },
        onOpen = { notice = null; groupFocus = null; open = it.id },
        onBack = onBack,
        counts = all.associate { it.id to countOf(it) },
        // The set-up words are for those who set groups up; members just find their groups.
        forManagers = canSeeGroupsSetup(membership),
        mine = all.filter { it.includes(me) }.map { it.id }.toSet()
    )
}

/**
 * What [email] may do with [group]'s meetings: record them (in it with "Record meetings", or
 * holding a place that chairs or takes the minutes), approve them (as the group's set-up says:
 * most of its people with app access, or the holders of one place), ask for corrections (in it).
 * [holding]: those in it by organisation position. Mirrors the database rules.
 */
internal fun meetingRights(group: Group, holding: List<OfficeHolder>, membership: Membership, email: String, me: AccessEntry): MeetingRights {
    fun keysOf(places: List<String>) = (group.people.filter { Places.fills(places, it.position, it.email) }.map { it.key } +
        holding.filter { Places.fills(places, it.positionId, it.email) }.map { GroupPerson.keyFor(it.memberId, it.email, it.name) }).toSet()
    fun emailsOf(places: List<String>) =
        (group.placeEmails(places) + holding.filter { Places.fills(places, it.positionId, it.email) }.map { it.email }).distinct()
    /** Whether this person holds one of [places] in the group (by a group position, or an organisation position it uses). */
    fun holds(places: List<String>) = membership.has(Feature.Meetings) &&
        (email in emailsOf(places) || (membership.position in group.orgPositions && Places.fills(places, membership.position, email)))
    val records = (membership.can(Permission.RecordMeetings.id) && group.includes(me)) || holds(group.chairs + group.minuteTakers)
    val everyone = (group.emails + holding.map { it.email }).distinct()
    val approvers = when (group.approval) {
        Group.NO_APPROVAL -> emptyList()
        Group.MOST -> everyone
        else -> emailsOf(listOf(group.approval))
    }
    val myName = group.people.firstOrNull { it.email == email }?.name ?: holding.firstOrNull { it.email == email }?.name ?: email
    // My position here, written with my name when I chair (owner, 2026-12-29).
    val myTitle = group.people.firstOrNull { it.email == email }?.let { p -> group.positions.firstOrNull { it.id == p.position }?.name }
        ?: holding.firstOrNull { it.email == email }?.position.orEmpty()
    return MeetingRights(
        canRecord = records,
        // Its planners plan; with none chosen, those who record plan too (as before planners existed).
        canPlan = if (group.planners.isEmpty()) records else holds(group.planners),
        isChair = holds(group.chairs),
        isMinuteTaker = holds(group.minuteTakers),
        canStart = if (group.chairs.isEmpty()) records else holds(group.chairs),
        inGroup = group.includes(me),
        chairKeys = keysOf(group.chairs),
        titles = group.people.mapNotNull { p -> group.positions.firstOrNull { it.id == p.position }?.let { p.key to it.name } }.toMap() +
            holding.associate { GroupPerson.keyFor(it.memberId, it.email, it.name) to it.position },
        approvers = approvers,
        // Most: more than half of those who can approve; a place: any one of its holders.
        approvalsNeeded = if (group.approval == Group.MOST) approvers.size / 2 + 1 else 1,
        noApproval = group.approval == Group.NO_APPROVAL,
        myEmail = email,
        myName = myName,
        myTitle = myTitle
    )
}

/** Whether this person sets groups up (and so sees the words about doing it). */
internal fun canSeeGroupsSetup(m: Membership) = m.can(Permission.ManageOrganisation.id) || m.can(Permission.ManageGroups.id)

/** [GroupsArea]'s marker for a group being added. */
private const val NEW = "@new"
private const val INSIDE_MEETINGS = "meetings"
private const val INSIDE_PEOPLE = "people"
private const val INSIDE_NOTICES = "notices"
private const val INSIDE_RULES = "rules"
private const val INSIDE_TASKS = "tasks"
private const val INSIDE_CHAT = "chat"
private const val INSIDE_CHANGE = "change"
