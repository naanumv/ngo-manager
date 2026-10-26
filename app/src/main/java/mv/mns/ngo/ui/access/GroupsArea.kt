package mv.mns.ngo.ui.access

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import mv.mns.ngo.data.OfficeHolders
import mv.mns.ngo.data.OfficeHoldersSource
import mv.mns.ngo.data.PastPerson
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.PositionsSource
import mv.mns.ngo.ui.Notice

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
 * Groups (Home -> Groups): the organisation's committees and teams as a ladder, and one group's
 * page. Loads what choosing people needs, as far as this person may see it: the members register,
 * people with access, and which member each email belongs to.
 */
@Composable
fun GroupsArea(
    membership: Membership,
    actor: Actor,
    onBack: () -> Unit,
    source: GroupsSource = GroupsSource(),
    access: AccessSource = AccessSource(),
    people: PeopleSource = PeopleSource(),
    positionsSource: PositionsSource = PositionsSource(),
    holdersSource: OfficeHoldersSource = OfficeHoldersSource()
) {
    val orgId = membership.orgId
    val canSeeAccess = membership.can(Permission.ViewAccess.id) || membership.can(Permission.ManageAccess.id)
    val canListMembers = membership.can(Permission.ListPeople.id)
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    var everyone by remember { mutableStateOf<List<AccessEntry>>(emptyList()) }
    var register by remember { mutableStateOf<List<Person>>(emptyList()) }
    var links by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var positions by remember { mutableStateOf<List<Position>>(emptyList()) }
    // Who holds which position, now and before: readable by everyone in the organisation, so a
    // member sees who is in a committee by their position (People with access is not theirs to read).
    var holders by remember { mutableStateOf(OfficeHolders()) }
    var open by remember { mutableStateOf<String?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(orgId) { source.watchList(orgId).collect { answer -> answer.getOrNull()?.let { groups = it } } }
    LaunchedEffect(orgId) { if (canSeeAccess) access.watchList(orgId).collect { answer -> answer.getOrNull()?.let { everyone = it } } }
    LaunchedEffect(orgId) { if (canListMembers) people.watchList(orgId).collect { answer -> answer.getOrNull()?.let { register = it } } }
    LaunchedEffect(orgId) { if (canSeeAccess) people.watchLinks(orgId).collect { answer -> answer.getOrNull()?.let { links = it } } }
    LaunchedEffect(orgId) { positionsSource.watchList(orgId).collect { answer -> answer.getOrNull()?.let { positions = it } } }
    LaunchedEffect(orgId) { holdersSource.watchAll(orgId).collect { answer -> answer.getOrNull()?.let { holders = it } } }
    /** Those in [g] by holding one of its organisation positions (and not also added by hand). */
    fun byPosition(g: Group) = holders.now.filter { it.positionId in g.orgPositions && it.email !in g.emails }

    val group = groups.firstOrNull { it.id == open }
    // This person as the groups see them: by email, and by their organisation position.
    val me = AccessEntry(actor.email, true, membership.owner, emptyList(), position = membership.position)
    var meetingsOf by remember { mutableStateOf<String?>(null) }
    val meetingsGroup = groups.firstOrNull { it.id == meetingsOf }
    if (meetingsGroup != null) {
        mv.mns.ngo.ui.meetings.MeetingsArea(
            orgId = orgId,
            group = meetingsGroup,
            // A group of all members takes attendance from the members register (for those who may list it).
            people = if (meetingsGroup.allMembers) register.filter { it.current }.sortedBy { it.name.lowercase() }
                    .map { GroupPerson.keyFor(it.id, null, it.name) to it.name }
                else meetingsGroup.people.map { it.key to it.name } +
                    byPosition(meetingsGroup).map { h -> GroupPerson.keyFor(h.memberId, h.email, h.name) to h.name },
            canRecord = membership.can(Permission.RecordMeetings.id) && meetingsGroup.includes(me),
            actor = actor,
            onBack = { meetingsOf = null }
        )
        return
    }
    if (open != null) {
        val close = { returnTo = open; open = null; notice = null }
        BackHandler(enabled = !busy, onBack = close)
        val emailOf = links.entries.associate { (email, member) -> member to email }
        // Current members from the register (with their email when they use the app), then
        // people with access who are not in the register.
        val fromRegister = register.filter { it.current }.map { p -> GroupCandidate(GroupPerson.keyFor(p.id, null, p.name), p.name, p.id, emailOf[p.id]) }
        val fromAccess = everyone.filter { it.active && it.email !in emailOf.values }
            .map { e -> GroupCandidate(GroupPerson.keyFor(null, e.email, e.email), e.email, null, e.email) }
        val candidates = (fromRegister + fromAccess).sortedBy { it.name.lowercase() }
        val names = register.associate { it.id to it.name }
        val topAllowed = membership.can(Permission.ManageOrganisation.id)
        val below = group?.let { Group.withBelow(it.id, groups) }.orEmpty()
        val above = groups.filter { !it.closed && it.id !in below && (topAllowed || actor.email in it.emails) }
        // Keyed by the group, so opening another group starts from that group's own record.
        key(open) { GroupPage(
            existing = group,
            all = groups,
            aboveOptions = above,
            topAllowed = topAllowed,
            limit = { parent -> parent?.let { p -> groups.firstOrNull { it.id == p }?.reach(positions) } },
            people = candidates,
            watchers = everyone.filter { it.active }.map { e -> e.email to (links[e.email]?.let { names[it] }?.let { n -> "$n, ${e.email}" } ?: e.email) },
            canChange = canChangeGroup(membership, actor.email, group, group?.parent ?: above.firstOrNull()?.id, groups) ||
                (group == null && topAllowed),
            busy = busy,
            notice = notice,
            onSave = { saved ->
                busy = true
                notice = null
                scope.launch {
                    when (val result = source.save(orgId, saved, groups, everyone, positions, actor, membership.can(Permission.ManageAccess.id))) {
                        ActionResult.Done -> {
                            notice = Notice(if (saved.closed && group?.closed != true) R.string.group_closed else R.string.group_saved, isError = false)
                            returnTo = saved.id
                            open = null
                        }
                        is ActionResult.Problem -> notice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onCancel = close,
            orgPositions = positions.filter { p -> groups.none { it.id != group?.id && p.id in it.orgPositions } },
            holdersOf = { id -> holders.now.filter { it.positionId == id }.map { it.name } },
            positionPast = group?.let { g ->
                holders.past.filter { it.positionId in g.orgPositions }
                    .map { PastPerson(it.name, it.memberId, it.email, it.position, it.from, it.to) }
            }.orEmpty(),
            onMeetings = group?.takeIf { membership.has(Feature.Meetings) && it.seesWork(me, groups) }?.let { g -> { meetingsOf = g.id } }
        ) }
        return
    }
    BackHandler(onBack = onBack)
    GroupsScreen(
        groups = groups,
        canAdd = membership.can(Permission.ManageOrganisation.id) ||
            (membership.can(Permission.ManageGroups.id) && groups.any { !it.closed && actor.email in it.emails }),
        notice = notice,
        returnTo = returnTo,
        onAdd = { notice = null; open = NEW },
        onOpen = { notice = null; open = it.id },
        onBack = onBack,
        countOf = { g -> if (g.allMembers) register.count { it.current } else g.people.size + byPosition(g).size },
        // The set-up words are for those who set groups up; members just find their groups.
        forManagers = canSeeGroupsSetup(membership),
        mine = groups.filter { it.includes(me) }.map { it.id }.toSet()
    )
}

/** Whether this person sets groups up (and so sees the words about doing it). */
internal fun canSeeGroupsSetup(m: Membership) = m.can(Permission.ManageOrganisation.id) || m.can(Permission.ManageGroups.id)

/** [GroupsArea]'s marker for a group being added. */
private const val NEW = "@new"
