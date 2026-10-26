package mv.mns.ngo.ui.home

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.data.InboxSource
import mv.mns.ngo.data.Seen
import mv.mns.ngo.data.WaitingItem
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.MyOrganisations
import mv.mns.ngo.data.MyOrganisationsSource
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Permission
import mv.mns.ngo.R
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.data.HistorySource
import mv.mns.ngo.data.ActivitiesSource
import mv.mns.ngo.data.SelfServiceSource
import mv.mns.ngo.ui.members.MyDetailsArea
import mv.mns.ngo.ui.activities.ActivitiesArea
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.ui.access.AccessArea
import mv.mns.ngo.ui.history.HistoryArea
import mv.mns.ngo.ui.members.MembersArea
import mv.mns.ngo.data.PlatformSource
import mv.mns.ngo.ui.platform.PlatformArea
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Everything after sign-in: finds the person's organisations, opens one straight away when the
 * choice is obvious (fewer steps), otherwise lets them choose.
 */
@Composable
fun SignedInArea(
    person: SignedInPerson,
    source: MyOrganisationsSource,
    platform: PlatformSource,
    access: AccessSource,
    people: PeopleSource,
    history: HistorySource,
    onSignOut: () -> Unit,
    /** The account is not registered with any organisation: sign it out and say so. */
    onNotRegistered: (email: String) -> Unit,
    activities: ActivitiesSource = ActivitiesSource(),
    self: SelfServiceSource = SelfServiceSource(),
    inbox: InboxSource = InboxSource(self),
    positionsSource: mv.mns.ngo.data.PositionsSource = mv.mns.ngo.data.PositionsSource(),
    groupsSource: mv.mns.ngo.data.GroupsSource = mv.mns.ngo.data.GroupsSource(),
    meetingsSource: mv.mns.ngo.data.MeetingsSource = mv.mns.ngo.data.MeetingsSource()
) {
    val context = LocalContext.current
    val prefs = LocalContext.current.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    var state by remember { mutableStateOf<MyOrganisations>(MyOrganisations.Loading) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var inPlatform by rememberSaveable { mutableStateOf(false) }
    // The tool open inside the organisation (TOOL_MEMBERS, TOOL_ACCESS, TOOL_HISTORY), or null for Home.
    var tool by rememberSaveable { mutableStateOf<String?>(null) }
    var backFromTool by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    // Opening an organisation without asking happens once, right after sign-in; after that the
    // person is where they chose to be (for example the list, after "Switch organisation").
    var autoOpenDone by rememberSaveable { mutableStateOf(false) }
    // Kept across the screen being rebuilt, so choosing a language leaves the person in the menu.
    var menu by rememberSaveable { mutableStateOf(false) }
    var backFromMenu by remember { mutableStateOf(false) }
    // The member record linked to this person's email in the open organisation, for "My details".
    var myMember by remember { mutableStateOf<String?>(null) }
    var myDetails by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    // The scrolling test (Settings -> Accessibility), while the cause of heavy scrolling is found.
    var scrollTest by rememberSaveable { mutableStateOf(false) }
    var features by rememberSaveable { mutableStateOf(false) }
    var featureNotice by remember { mutableStateOf<mv.mns.ngo.ui.Notice?>(null) }
    var featureBusy by remember { mutableStateOf(false) }
    var askedNow by remember { mutableStateOf(emptyList<String>()) }
    val featureScope = androidx.compose.runtime.rememberCoroutineScope()
    // "Waiting for you" on Home; null while it is being worked out.
    var waiting by remember { mutableStateOf<List<WaitingItem>?>(null) }
    // Members opened straight at the changes to approve, or My details opened, from "Waiting for you".
    var atRequests by rememberSaveable { mutableStateOf(false) }
    var detailsFromHome by rememberSaveable { mutableStateOf(false) }

    // Live: access given, changed or turned off shows at once (tools appear or go).
    LaunchedEffect(person.email, attempt) {
        state = MyOrganisations.Loading
        source.watch(person.email).collect { result ->
            if (MyOrganisations.notRegistered(result)) { onNotRegistered(person.email); return@collect }
            state = result
            if (!autoOpenDone && result is MyOrganisations.Found) {
                opened = MyOrganisations.autoOpen(result.list, prefs.getString(LAST_OPENED, null))
                autoOpenDone = true
            }
        }
    }

    val found = state as? MyOrganisations.Found
    val list = found?.list.orEmpty()
    val current: Membership? = list.firstOrNull { it.orgId == opened && it.status == Membership.Status.Open }
    // Email in lower case, as the access lists and the history use it.
    val actor = Actor(person.uid, person.email.trim().lowercase(Locale.ROOT))
    val leaveTool = { backFromTool = tool; tool = null }
    LaunchedEffect(current?.orgId) {
        myMember = null
        current?.let { self.watchMyMember(it.orgId, actor.email).collect { answer -> myMember = answer.getOrNull() } }
    }
    val mine = myMember
    // This person's position and groups by name, for Home ("Your groups: Report committee").
    var myPosition by remember { mutableStateOf<String?>(null) }
    // The groups this person is in, and those of their meetings coming up (for Home).
    var groupsOfMine by remember { mutableStateOf<List<mv.mns.ngo.data.Group>>(emptyList()) }
    // "You serve on" names committees and teams; a group of all members is not one you serve on.
    val myGroups = groupsOfMine.filter { !it.allMembers }.map { it.name }
    var coming by remember { mutableStateOf<List<mv.mns.ngo.data.ComingMeeting>>(emptyList()) }
    LaunchedEffect(current?.orgId, current?.position) {
        myPosition = null
        val position = current?.position ?: return@LaunchedEffect
        positionsSource.watchList(current.orgId).collect { answer -> answer.getOrNull()?.let { all -> myPosition = all.firstOrNull { it.id == position }?.name } }
    }
    LaunchedEffect(current?.orgId, current?.position) {
        groupsOfMine = emptyList()
        current?.let { m ->
            val me = mv.mns.ngo.data.AccessEntry(actor.email, true, m.owner, emptyList(), position = m.position)
            groupsSource.watchMine(m.orgId, me).collect { answer -> answer.getOrNull()?.let { groupsOfMine = it } }
        }
    }
    LaunchedEffect(current?.orgId, groupsOfMine.map { it.id }) {
        coming = emptyList()
        val m = current ?: return@LaunchedEffect
        if (!m.has(mv.mns.ngo.data.Feature.Meetings) || groupsOfMine.isEmpty()) return@LaunchedEffect
        val today = mv.mns.ngo.data.Conditions.today()
        kotlinx.coroutines.flow.combine(groupsOfMine.map { meetingsSource.watchComing(m.orgId, it, today) }) { answers ->
            answers.flatMap { it.getOrNull().orEmpty() }
        }.collect { all -> coming = all.sortedWith(compareBy({ it.meeting.date }, { it.meeting.time })).take(MAX_COMING) }
    }
    val onHome = current != null && tool == null && !menu && !myDetails && !settings
    // Live while Home is open: a new suggestion, or an answer to one's own, appears at once.
    LaunchedEffect(current, mine, onHome) {
        if (current != null && onHome) {
            waiting = null
            inbox.watch(current, actor.email, linked = mine != null && current.has(mv.mns.ngo.data.Feature.Members), seen = Seen.since(context, current.orgId)).collect { waiting = it }
        }
    }
    if (scrollTest) {
        mv.mns.ngo.ui.ScrollTestScreen(onBack = { scrollTest = false })
    } else if (features && current != null) {
        BackHandler(enabled = !featureBusy) { features = false }
        FeaturesScreen(current, current.askedFor + askedNow, featureBusy, featureNotice,
            onAsk = { feature ->
                featureBusy = true
                featureNotice = null
                featureScope.launch {
                    when (val result = source.askFor(current.orgId, feature, actor)) {
                        mv.mns.ngo.data.ActionResult.Done -> { askedNow = askedNow + feature.id; featureNotice = mv.mns.ngo.ui.Notice(R.string.features_asked_done, isError = false) }
                        is mv.mns.ngo.data.ActionResult.Problem -> featureNotice = mv.mns.ngo.ui.Notice(result.message)
                    }
                    featureBusy = false
                }
            },
            onBack = { features = false })
    } else if (settings) {
        BackHandler { settings = false }
        SettingsScreen(onBack = { settings = false }, onScrollTest = { scrollTest = true })
    } else if (myDetails && current != null && mine != null) {
        MyDetailsArea(self, people, current, actor, mine, onBack = {
            myDetails = false
            if (detailsFromHome) { detailsFromHome = false; backFromTool = WAITING_DECIDED }
        })
    } else if (menu) {
        BackHandler { menu = false; backFromMenu = true }
        MenuScreen(person, onSignOut = onSignOut, onBack = { menu = false; backFromMenu = true }, membership = current,
            // My details belongs to Members: only while the organisation has it.
            onMyDetails = if (mine != null && current?.has(mv.mns.ngo.data.Feature.Members) == true) ({ myDetails = true }) else null,
            onSettings = { settings = true },
            onFeatures = if (current?.can(Permission.ManageOrganisation.id) == true) ({ featureNotice = null; features = true }) else null)
    } else if (current != null && tool == TOOL_ACCESS && canSeeAccess(current)) {
        AccessArea(access, current, actor, onBack = leaveTool)
    } else if (current != null && tool == TOOL_MEMBERS && canSeeMembers(current)) {
        MembersArea(people, current, actor, startAtRequests = atRequests, onBack = {
            if (atRequests) { atRequests = false; backFromTool = WAITING_REQUESTS; tool = null } else leaveTool()
        })
    } else if (current != null && tool == TOOL_ACTIVITIES && canSeeActivities(current)) {
        ActivitiesArea(activities, people, current, actor, onBack = leaveTool)
    } else if (current != null && tool == TOOL_GROUPS && (canSeeGroups(current) || groupsOfMine.isNotEmpty())) {
        mv.mns.ngo.ui.access.GroupsArea(current, actor, onBack = leaveTool)
    } else if (current != null && tool == TOOL_HISTORY && current.can(Permission.ViewHistory.id)) {
        HistoryArea(history, current.orgId, onBack = leaveTool)
    } else if (inPlatform && found?.platformAdmin == true) {
        PlatformArea(platform, actor, onBack = {
            inPlatform = false
            returnTo = PLATFORM
            attempt++ // a newly registered organisation may include this person
        })
    } else if (current != null) {
        LaunchedEffect(current.orgId) { prefs.edit().putString(LAST_OPENED, current.orgId).apply() }
        // The list also leads to the Platform area, so platform admins can always get back to it.
        val canSwitch = list.size > 1 || found?.platformAdmin == true
        val backToList = { returnTo = current.orgId; opened = null }
        // Back goes to the list only when there is a list to choose from.
        BackHandler(enabled = canSwitch, onBack = backToList)
        OrganisationHomeScreen(
            person, current,
            onSwitch = if (canSwitch) backToList else null,
            onMenu = { backFromMenu = false; menu = true },
            focusMenu = backFromMenu,
            tools = toolsFor(current, inGroups = groupsOfMine.isNotEmpty()) { backFromTool = null; tool = it },
            comingUp = coming.map { c ->
                val m = c.meeting
                c.groupName to listOf(Dates.shown(m.date), m.time, m.title, m.place).filter { it.isNotBlank() }.joinToString(", ")
            },
            onComingUp = { backFromTool = null; tool = TOOL_GROUPS },
            focusTool = backFromTool,
            myPosition = myPosition,
            myGroups = myGroups,
            waiting = waiting?.map { item ->
                when (item.kind) {
                    WaitingItem.REQUESTS -> HomeWaiting(WAITING_REQUESTS,
                        pluralStringResource(R.plurals.requests_waiting, item.count, item.count),
                        stringResource(R.string.inbox_requests_detail)) {
                        backFromTool = null; atRequests = true; tool = TOOL_MEMBERS
                    }
                    else -> HomeWaiting(WAITING_DECIDED,
                        pluralStringResource(R.plurals.inbox_decided, item.count, item.count),
                        stringResource(R.string.inbox_decided_detail, item.approved, item.count - item.approved)) {
                        backFromTool = null; detailsFromHome = true; myDetails = true
                    }
                }
            }
        )
    } else {
        MyOrganisationsScreen(
            person = person,
            state = state,
            returnTo = returnTo,
            onOpen = { opened = it },
            onPlatform = { inPlatform = true },
            onCheckAgain = { attempt++ },
            onMenu = { backFromMenu = false; menu = true },
            focusMenu = backFromMenu
        )
    }
}

private const val TOOL_MEMBERS = "members"
private const val TOOL_ACCESS = "access"
private const val TOOL_ACTIVITIES = "activities"
private const val TOOL_HISTORY = "history"
private const val TOOL_GROUPS = "groups"
// Home lists the next few meetings; the rest are in each group's meetings.
private const val MAX_COMING = 5
private const val WAITING_REQUESTS = HomeWaiting.PREFIX + WaitingItem.REQUESTS
private const val WAITING_DECIDED = HomeWaiting.PREFIX + WaitingItem.DECIDED

private fun canSeeActivities(m: Membership) = m.can(Permission.ViewActivities.id) || m.can(Permission.EditActivities.id)

private fun canSeeAccess(m: Membership) = m.can(Permission.ManageAccess.id) || m.can(Permission.ViewAccess.id)

private fun canSeeGroups(m: Membership) = canSeeAccess(m) || m.can(Permission.ManageGroups.id) || m.can(Permission.ManageOrganisation.id)

private fun canSeeMembers(m: Membership) =
    m.can(Permission.ListPeople.id) || m.can(Permission.ViewPeople.id) || m.can(Permission.EditPeople.id)

/** The tools this person may use, in the order they appear on Home. */
private fun toolsFor(m: Membership, inGroups: Boolean, open: (String) -> Unit): List<HomeTool> = buildList {
    if (canSeeMembers(m)) add(HomeTool(TOOL_MEMBERS, R.string.members_heading, R.string.members_entry_detail) { open(TOOL_MEMBERS) })
    if (canSeeActivities(m)) add(HomeTool(TOOL_ACTIVITIES, R.string.activities_heading, R.string.activities_entry_detail) { open(TOOL_ACTIVITIES) })
    if (canSeeAccess(m)) add(HomeTool(TOOL_ACCESS, R.string.access_heading, R.string.access_entry_detail) { open(TOOL_ACCESS) })
    // Everyone in a group reaches its page (and its meetings), even without other tools.
    if (canSeeGroups(m) || inGroups) add(HomeTool(TOOL_GROUPS, R.string.groups_heading, R.string.groups_entry_detail) { open(TOOL_GROUPS) })
    if (m.can(Permission.ViewHistory.id)) add(HomeTool(TOOL_HISTORY, R.string.history_heading, R.string.history_entry_detail) { open(TOOL_HISTORY) })
}

private const val PREFS = "home"
// Only the organisation's id, so the app reopens it next time; nothing about its members.
private const val LAST_OPENED = "last_opened_org"
