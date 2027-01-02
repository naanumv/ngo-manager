package mv.mns.ngo.ui.home

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.repeatOnLifecycle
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
import mv.mns.ngo.data.Presence
import mv.mns.ngo.data.PresenceSource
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
import mv.mns.ngo.data.seesRole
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
    /** Signed in from "Register a new organisation" (owner, 2026-11-10): no organisation yet shows the request form. */
    registering: Boolean = false,
    /** Emails this person a link to set or change their password (Menu, Account). */
    onPasswordLink: suspend () -> mv.mns.ngo.auth.AuthResult,
    /** The account is not registered with any organisation: sign it out and say so. */
    onNotRegistered: (email: String) -> Unit,
    activities: ActivitiesSource = ActivitiesSource(),
    self: SelfServiceSource = SelfServiceSource(),
    inbox: InboxSource = InboxSource(self),
    positionsSource: mv.mns.ngo.data.PositionsSource = mv.mns.ngo.data.PositionsSource(),
    groupsSource: mv.mns.ngo.data.GroupsSource = mv.mns.ngo.data.GroupsSource(),
    meetingsSource: mv.mns.ngo.data.MeetingsSource = mv.mns.ngo.data.MeetingsSource(),
    requests: mv.mns.ngo.data.OrgRequestsSource = mv.mns.ngo.data.OrgRequestsSource()
) {
    val context = LocalContext.current
    val prefs = LocalContext.current.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    var state by remember { mutableStateOf<MyOrganisations>(MyOrganisations.Loading) }
    var asking by remember { mutableStateOf(false) }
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
    var myAttendance by rememberSaveable { mutableStateOf(false) }
    // Finding people by skill from the Menu, where the organisation lets every member search (owner, 2026-12-18).
    var skillSearch by rememberSaveable { mutableStateOf(false) }
    var skillsForAll by remember { mutableStateOf(false) }
    // A notice opened from Home's "Notices" (then Back returns to Home).
    var noticeStart by rememberSaveable { mutableStateOf<String?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    // One part of Settings opened from Me or Home (null: all of Settings, as opened from the Menu before an organisation).
    var settingsPart by rememberSaveable { mutableStateOf<String?>(null) }
    // Which of the four main places is open: Home, Tools, Inbox or Me (redesign, 2026-12-20).
    var section by rememberSaveable { mutableStateOf(MainSection.HOME) }
    // A platform-only admin opens straight on the platform, once after sign-in (review, 2026-12-20: no empty list first).
    var platformOpened by rememberSaveable { mutableStateOf(false) }
    // The update notification tapped: Settings opens on App updates.
    val openUpdates by mv.mns.ngo.AppUpdates.openRequested.collectAsState()
    LaunchedEffect(openUpdates) { if (openUpdates) settings = true }
    // The scrolling test (Settings -> Accessibility), while the cause of heavy scrolling is found.
    var features by rememberSaveable { mutableStateOf(false) }
    var lookPage by rememberSaveable { mutableStateOf(false) }
    var certificatesPage by rememberSaveable { mutableStateOf(false) }
    var orgProfilePage by rememberSaveable { mutableStateOf(false) }
    var signaturesPage by rememberSaveable { mutableStateOf(false) }
    // The organisation's settings, opened from Me (redesign stage 2); its pages come back to it.
    var orgSettings by rememberSaveable { mutableStateOf(false) }
    // Organisation settings, Home for everyone (owner, 2026-12-28), and the organisation's default as everyone's Home follows it.
    var orgHomePage by rememberSaveable { mutableStateOf(false) }
    var orgHomeNotice by remember { mutableStateOf<mv.mns.ngo.ui.Notice?>(null) }
    var orgHome by remember { mutableStateOf(mv.mns.ngo.data.OrgHome()) }
    var featureNotice by remember { mutableStateOf<mv.mns.ngo.ui.Notice?>(null) }
    var featureBusy by remember { mutableStateOf(false) }
    var askedNow by remember { mutableStateOf(emptyList<String>()) }
    val featureScope = androidx.compose.runtime.rememberCoroutineScope()
    // "Waiting for you" on Home; null while it is being worked out.
    var waiting by remember { mutableStateOf<List<WaitingItem>?>(null) }
    // A class whose requests to be excused were opened from Home.
    var excusesOf by rememberSaveable { mutableStateOf<String?>(null) }
    // A class opened from Home's "Next term to start".
    var classFromHome by rememberSaveable { mutableStateOf<String?>(null) }
    // What was shared into the app, once its place is chosen: a note (where, title and text), a notice, a class's link.
    var sharedNote by remember { mutableStateOf<Pair<String, mv.mns.ngo.data.Note>?>(null) }
    var sharedNotice by remember { mutableStateOf<mv.mns.ngo.data.BoardNotice?>(null) }
    var sharedLink by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Shared into the app (owner, 2026-12-16): a group post with a notification; a new policy (title, text); a report
    // section (year, section, text); a meeting to plan with the link (group, link).
    var sharedLoud by remember { mutableStateOf(false) }
    var sharedPolicy by remember { mutableStateOf<Pair<String, String>?>(null) }
    var sharedQuiz by remember { mutableStateOf<Pair<String, String>?>(null) }
    var sharedReport by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var sharedMeeting by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Members opened straight at the changes to approve, or My details opened, from "Waiting for you".
    var atRequests by rememberSaveable { mutableStateOf(false) }
    var atApplications by rememberSaveable { mutableStateOf(false) }
    var detailsFromHome by rememberSaveable { mutableStateOf(false) }
    // Finance opened from "Waiting for you": Back returns to that item on Home.
    var financeAtWaiting by rememberSaveable { mutableStateOf(false) }
    // Finance opened at "Your money entries"; [moneySeenBefore]: when they were last looked at before this time.
    var financeAtMine by rememberSaveable { mutableStateOf(false) }
    var moneySeenBefore by rememberSaveable { mutableStateOf(0L) }

    // Live: access given, changed or turned off shows at once (tools appear or go).
    LaunchedEffect(person.email, attempt) {
        state = MyOrganisations.Loading
        source.watch(person.email).collect { result ->
            if (MyOrganisations.notRegistered(result)) {
                // In no organisation: asking for one (now, or a request sent before) stays; anyone else is signed out.
                asking = registering || runCatching { requests.hasMine(person.uid) }.getOrDefault(false)
                if (!asking) { onNotRegistered(person.email); return@collect }
                state = result
                return@collect
            }
            asking = false
            // Organisations already shown stay while the connection comes back for a moment; a lasting problem is
            // said when nothing was shown yet (reviewer, build 306).
            if (result is MyOrganisations.Problem && state is MyOrganisations.Found) return@collect
            state = result
            if (!autoOpenDone && result is MyOrganisations.Found) {
                opened = MyOrganisations.autoOpen(result.list, prefs.getString(LAST_OPENED, null))
                autoOpenDone = true
            }
        }
    }

    val found = state as? MyOrganisations.Found
    // Requests to register an organisation, said on "Your organisations" for platform admins (owner, 2026-12-28).
    var platformWaiting by remember { mutableIntStateOf(0) }
    LaunchedEffect(found?.platformAdmin) {
        if (found?.platformAdmin == true) mv.mns.ngo.data.OrgRequestsSource().watchWaiting().collect { r -> r.getOrNull()?.let { platformWaiting = it.size } }
    }
    val list = found?.list.orEmpty()
    LaunchedEffect(found) {
        if (!platformOpened && found?.platformAdmin == true && list.none { it.status == Membership.Status.Open }) {
            platformOpened = true
            inPlatform = true
        }
    }
    val current: Membership? = list.firstOrNull { it.orgId == opened && it.status == Membership.Status.Open }
    // A class's notification tapped (owner, 2026-12-12): that class opens, once its organisation is the one open.
    val tappedClass by mv.mns.ngo.Notifications.openClass.collectAsState()
    LaunchedEffect(tappedClass, current?.orgId) {
        val (org, classId) = tappedClass ?: return@LaunchedEffect
        if (current?.orgId != org) return@LaunchedEffect
        mv.mns.ngo.Notifications.openClass.value = null
        classFromHome = classId; tool = TOOL_CLASSES
    }
    // A notice's notification tapped (owner, 2026-12-16): that notice opens, as from Home's "Notices".
    val tappedNotice by mv.mns.ngo.Notifications.openNotice.collectAsState()
    LaunchedEffect(tappedNotice, current?.orgId) {
        val (org, noticeId) = tappedNotice ?: return@LaunchedEffect
        if (current?.orgId != org) return@LaunchedEffect
        mv.mns.ngo.Notifications.openNotice.value = null
        noticeStart = noticeId; tool = TOOL_NOTICES
    }
    // A task's notification tapped (owner, 2026-12-18): that task opens in Tasks.
    val tappedTask by mv.mns.ngo.Notifications.openTask.collectAsState()
    var taskStart by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tappedTask, current?.orgId) {
        val (org, taskId) = tappedTask ?: return@LaunchedEffect
        if (current?.orgId != org) return@LaunchedEffect
        mv.mns.ngo.Notifications.openTask.value = null
        taskStart = taskId; tool = TOOL_TASKS
    }
    // Email in lower case, as the access lists and the history use it.
    val actor = Actor(person.uid, person.email.trim().lowercase(Locale.ROOT))
    // "Online" while the app is on the screen, "last seen" from when it leaves it (owner, 2026-12-06).
    current?.let { KeepSayingOnline(it.orgId, actor.email) }
    // Committees and classes follow each person's one record: an email added or access given reaches them there.
    current?.let { mv.mns.ngo.ui.access.PeopleReachedKeeper(it, actor) }
    val leaveTool = { backFromTool = tool; tool = null }
    // While the organisation is open, on any page (owner, 2027-01-01: "Online now" but the message stayed "Sent" until
    // Messages was opened), a new message reaching this phone is marked delivered at once.
    LaunchedEffect(current?.orgId, current?.has(mv.mns.ngo.data.Feature.Messages)) {
        val org = current ?: return@LaunchedEffect
        if (!org.has(mv.mns.ngo.data.Feature.Messages)) return@LaunchedEffect
        val me = actor.email.lowercase()
        val messages = mv.mns.ngo.data.MessagesSource()
        messages.watchMine(org.orgId, me).collect { answer ->
            messages.notDelivered(answer.getOrNull().orEmpty(), me).forEach { c -> messages.markDelivered(org.orgId, c.id, me, actor) }
        }
    }
    // A receipt shared in opens Finance; the tool open before it, to go back to when it is not used.
    var toolBeforeReceipt by rememberSaveable { mutableStateOf<String?>(null) }
    var financeForReceipt by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(current?.orgId) {
        myMember = null
        current?.let { self.watchMyMember(it.orgId, actor.email).collect { answer -> myMember = answer.getOrNull() } }
    }
    val mine = myMember
    // The name on one's own record, shown on Home (owner, 2026-12-30: the Google account's name was shown instead).
    var myRecordName by remember(current?.orgId) { mutableStateOf<String?>(null) }
    LaunchedEffect(current?.orgId, mine) {
        myRecordName = null
        val m = current ?: return@LaunchedEffect
        val id = mine ?: return@LaunchedEffect
        self.watchMyRecord(m.orgId, id).collect { a -> a.getOrNull()?.let { myRecordName = it.first.name } }
    }
    // Members is used and this sign-in is no one in it (an organisation's own account, as BVISM's owner sign-in).
    val notAPerson = mine == null && current?.has(mv.mns.ngo.data.Feature.Members) == true && current.owner
    // This person's position and groups by name, for Home ("Your groups: Report committee").
    var myPosition by remember { mutableStateOf<String?>(null) }
    // The groups this person is in, and those of their meetings coming up (for Home).
    var groupsOfMine by remember { mutableStateOf<List<mv.mns.ngo.data.Group>>(emptyList()) }
    // "You serve on" names committees and teams; a group of all members is not one you serve on.
    val myGroups = groupsOfMine.filter { !it.allMembers }.map { it.name }
    // Their groups' meetings of late and to come, and the newest shared with everyone (for Home).
    var recent by remember { mutableStateOf<List<mv.mns.ngo.data.GroupMeeting>>(emptyList()) }
    var sharedLatest by remember { mutableStateOf<List<mv.mns.ngo.data.SharedMeeting>>(emptyList()) }
    // A group and one of its meetings to open in Committees and teams (from Home).
    var groupsStart by remember { mutableStateOf<Pair<String, String>?>(null) }
    // An activity prepared from a meeting (reviewer, 2026-12-21): Activities opens at its form, and leaving goes back to the meeting.
    var activityDraft by remember { mutableStateOf<Pair<mv.mns.ngo.data.Activity, Pair<String, String>>?>(null) }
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
        recent = emptyList()
        val m = current ?: return@LaunchedEffect
        if (!m.has(mv.mns.ngo.data.Feature.Meetings) || groupsOfMine.isEmpty()) return@LaunchedEffect
        val since = mv.mns.ngo.data.Conditions.daysAgo(RECENT_DAYS)
        kotlinx.coroutines.flow.combine(groupsOfMine.map { meetingsSource.watchRecent(m.orgId, it, since) }) { answers ->
            answers.flatMap { it.getOrNull().orEmpty() }
        }.collect { recent = it }
    }
    // Meetings waiting for this person (owner, 2026-12-30: a notice waiting for the chair showed nowhere): notices a
    // chair is to approve, meetings a chair asked its planners for, and minutes this person is asked to approve.
    var meetingsWaiting by remember { mutableStateOf<List<mv.mns.ngo.data.MeetingWaiting>>(emptyList()) }
    LaunchedEffect(current?.orgId, current?.position, groupsOfMine.map { it.id }) {
        meetingsWaiting = emptyList()
        val m = current ?: return@LaunchedEffect
        if (!m.has(mv.mns.ngo.data.Feature.Meetings) || groupsOfMine.isEmpty()) return@LaunchedEffect
        val me = mv.mns.ngo.data.AccessEntry(actor.email, true, m.owner, emptyList(), position = m.position)
        // Notices not yet out are read only by planners and chairs: a committee where this person is neither answers
        // with a refusal, counted as nothing.
        kotlinx.coroutines.flow.combine(groupsOfMine.map { g -> meetingsSource.watchNotices(m.orgId, g.id) }) { answers ->
            groupsOfMine.zip(answers.toList()).flatMap { (g, a) -> mv.mns.ngo.data.MeetingWaiting.ofNotices(g, a.getOrNull().orEmpty(), g.holds(g.chairs, me)) }
        }.collect { notices -> meetingsWaiting = notices }
    }
    // Meetings of other committees this person is invited to (owner, 2026-12-30): their invitations only, never the records.
    var invitations by remember { mutableStateOf<List<mv.mns.ngo.data.MeetingInvite>>(emptyList()) }
    var openInvite by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(current?.orgId) {
        invitations = emptyList()
        val m = current ?: return@LaunchedEffect
        if (!m.has(mv.mns.ngo.data.Feature.Meetings)) return@LaunchedEffect
        mv.mns.ngo.data.MeetingInvites.watchMine(com.google.firebase.firestore.FirebaseFirestore.getInstance(), m.orgId, actor.email)
            .collect { answer -> answer.getOrNull()?.let { invitations = it } }
    }
    LaunchedEffect(current?.orgId) {
        sharedLatest = emptyList()
        val m = current ?: return@LaunchedEffect
        if (!m.has(mv.mns.ngo.data.Feature.Meetings)) return@LaunchedEffect
        meetingsSource.watchLatestShared(m.orgId, MAX_LATEST.toLong()).collect { answer -> answer.getOrNull()?.let { sharedLatest = it } }
    }
    // The notice board's notices on the board now, for Home's new ones (owner, 2026-11-12).
    var boardNotices by remember { mutableStateOf<List<mv.mns.ngo.data.BoardNotice>>(emptyList()) }
    val myGroupIds = groupsOfMine.map { it.id }
    LaunchedEffect(current?.orgId, myGroupIds) {
        boardNotices = emptyList()
        val m = current ?: return@LaunchedEffect
        if (!m.has(mv.mns.ngo.data.Feature.Notices)) return@LaunchedEffect
        // With the notices of the groups this person is in (owner, 2026-11-17: group notices).
        mv.mns.ngo.data.NoticesSource().watchBoard(m.orgId, myGroupIds).collect { answer -> answer.getOrNull()?.let { boardNotices = it } }
    }
    // Whether real use has started (then test entries can no longer be cleared); read for the owner only.
    var liveSince by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(current?.orgId) {
        orgHome = mv.mns.ngo.data.OrgHome()
        current?.orgId?.let { id -> mv.mns.ngo.data.OrgHomeSource().watch(id).collect { r -> r.getOrNull()?.let { orgHome = it } } }
    }
    var clearingTests by remember { mutableStateOf(false) }
    var deletingRecords by remember { mutableStateOf(false) }
    var testsBusy by remember { mutableStateOf(false) }
    LaunchedEffect(current?.orgId, current?.owner) {
        liveSince = null
        val m = current ?: return@LaunchedEffect
        if (!m.owner) return@LaunchedEffect
        mv.mns.ngo.data.TestEntriesSource().watchLive(m.orgId).collect { answer -> liveSince = answer.getOrNull() }
    }
    // The organisation's roles of people (volunteers, people it serves...): for People on Home and for giving permissions.
    val peopleRoles = current?.let { mv.mns.ngo.ui.people.rememberPeopleRoles(it) }.orEmpty()
    // Whether this person is in any class (teaching, learning, looking after it, through a position or a committee):
    // Classes is theirs then, or with the right to see or manage classes (owner, 2026-12-30: someone in none, with no
    // right, had Classes and found only "no classes").
    var inClasses by remember(current?.orgId) { mutableStateOf(false) }
    // Whether this person keeps anything in Inventory (by their member record): Inventory is theirs then, with only what
    // they keep, or with the right to see or record it (owner, 2026-12-30: someone keeping nothing, with no right, had it).
    var keepsThings by remember(current?.orgId) { mutableStateOf(false) }
    // The version this person opened the organisation with, for those who manage access (owner, 2026-12-30).
    val versionContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(current?.orgId) {
        val m = current ?: return@LaunchedEffect
        mv.mns.ngo.data.InstalledVersionsSource().record(m.orgId, actor.email, mv.mns.ngo.data.InstalledVersion(
            mv.mns.ngo.AppUpdates.installedName(versionContext), mv.mns.ngo.AppUpdates.installedCode(versionContext), mv.mns.ngo.data.Conditions.today()))
    }
    LaunchedEffect(current?.orgId, myMember) {
        keepsThings = false
        val m = current ?: return@LaunchedEffect
        val id = myMember ?: return@LaunchedEffect
        if (!m.has(mv.mns.ngo.data.Feature.Inventory) || m.can(Permission.ViewInventory.id) || m.can(Permission.EditInventory.id)) return@LaunchedEffect
        mv.mns.ngo.data.InventorySource().watchHeld(m.orgId, id).collect { a -> a.getOrNull()?.let { keepsThings = it.isNotEmpty() } }
    }
    LaunchedEffect(current?.orgId, current?.position, groupsOfMine.map { it.id }) {
        val m = current ?: return@LaunchedEffect
        if (!m.has(mv.mns.ngo.data.Feature.Classes)) return@LaunchedEffect
        mv.mns.ngo.data.ClassesSource().watchMine(m.orgId, actor.email.lowercase(), m.position, groupsOfMine.map { it.id })
            .collect { a -> a.getOrNull()?.let { inClasses = it.isNotEmpty() } }
    }
    // A member opened from People, and the person to return to there afterwards.
    var memberFromPeople by remember { mutableStateOf<mv.mns.ngo.data.Person?>(null) }
    var backToPerson by remember { mutableStateOf<String?>(null) }
    // The members' list opened from People, and the row to return to there.
    var membersFromPeople by remember { mutableStateOf<String?>(null) }
    var peopleFocus by remember { mutableStateOf<String?>(null) }
    // The group People's list shows, kept while in People (going to Members and back recreates People).
    var peopleGroup by remember { mutableStateOf<String?>(null) }
    // A class opened from a person's page in People: Back returns to that person.
    var classFromPeople by remember { mutableStateOf<Pair<String, String>?>(null) }
    // A finance contact opened from a person's page in People: Back returns to that person.
    var contactFromPeople by remember { mutableStateOf<Pair<String, String>?>(null) }
    // A linked contact's record opened from Finance (person, contact), and the contact Finance starts at again after.
    var personFromFinance by remember { mutableStateOf<Pair<String, String>?>(null) }
    var financeBackAt by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tool) { if (tool != TOOL_FINANCE) { personFromFinance = null; financeBackAt = null } }
    // A member just added and someone of another group who may be them, opened side by side in People; back from there
    // returns to where the member was added.
    var pairFromMembers by remember { mutableStateOf<Pair<String, String>?>(null) }
    val today = mv.mns.ngo.data.Conditions.today()
    val coming = mv.mns.ngo.data.HomeMeetings.coming(recent, today, MAX_COMING)
    val latest = mv.mns.ngo.data.HomeMeetings.latest(recent, sharedLatest, MAX_LATEST, today)
    val onBoard = boardNotices.filter { it.current(today) }.take(MAX_NOTICES)
    val noticesRead = current?.let { mv.mns.ngo.ui.notices.rememberReads(it.orgId, onBoard, actor.email) }.orEmpty()
    // Not read yet: known not read (while it is being found out, it is not said new).
    val newNotices = onBoard.filter { noticesRead[it.id] == false }
    LaunchedEffect(current?.orgId) {
        skillsForAll = false
        current?.takeIf { it.has(mv.mns.ngo.data.Feature.Members) }?.let { m ->
            mv.mns.ngo.data.SkillsSource().watchOpenToAll(m.orgId).collect { answer -> answer.getOrNull()?.let { skillsForAll = it } }
        }
    }
    val onHome = current != null && tool == null && !menu && !myDetails && !myAttendance && !settings && !skillSearch
    // Live while Home is open: a new suggestion, or an answer to one's own, appears at once.
    LaunchedEffect(current, mine, onHome) {
        if (current != null && onHome) {
            waiting = null
            inbox.watch(current, actor.email, linked = mine != null && current.has(mv.mns.ngo.data.Feature.Members), seen = Seen.since(context, current.orgId, actor.email),
                moneySeen = Seen.moneySince(context, current.orgId, actor.email)).collect { waiting = it }
        }
    }
    // "Send a message" on a person's page (owner, 2026-12-28): who may be written to, read only in the tools that show
    // people's pages, and given to every page there through one place ([mv.mns.ngo.ui.messages.LocalPersonChat]).
    val onPersonPages = current != null && (tool == TOOL_PEOPLE || tool == TOOL_MEMBERS || tool == TOOL_ACCESS)
    val chatReach = if (onPersonPages && current != null) mv.mns.ngo.ui.messages.rememberChatReach(current, actor.email, groupsOfMine) else null
    val personChat = if (current == null || chatReach == null) null else mv.mns.ngo.ui.messages.PersonChat(chatReach) { email, name, back ->
        mv.mns.ngo.ui.messages.MessagesArea(current, actor, person.name?.ifBlank { null } ?: actor.email, groupsOfMine, onBack = back, startChat = email to name)
    }
    // Every place that gives permissions offers each role's own (see LocalPeopleRoles).
    androidx.compose.runtime.CompositionLocalProvider(mv.mns.ngo.ui.access.LocalPeopleRoles provides peopleRoles,
        mv.mns.ngo.ui.messages.LocalPersonChat provides personChat) {
    if (asking) {
        mv.mns.ngo.ui.welcome.OrgRequestArea(person, onSignOut, requests)
    } else if (signaturesPage && current != null) {
        mv.mns.ngo.ui.members.SignaturesArea(current.orgId, person.name ?: person.email, actor, onBack = { signaturesPage = false })
    } else if (openInvite != null && invitations.any { "${it.group}_${it.meeting}" == openInvite }) {
        val inv = invitations.first { "${it.group}_${it.meeting}" == openInvite }
        mv.mns.ngo.ui.meetings.InvitationPage(inv, onBack = { backFromTool = "invite_$openInvite"; openInvite = null })
    } else if (orgProfilePage && current != null) {
        OrgProfileArea(current, actor, onBack = { orgProfilePage = false; backFromTool = "org-profile" })
    } else if (certificatesPage && current != null) {
        mv.mns.ngo.ui.certificates.CertificatesArea(current, actor, mine, onBack = { certificatesPage = false })
    } else if (lookPage && current != null) {
        mv.mns.ngo.ui.documents.LookArea(current, actor, onBack = { lookPage = false })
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
    } else if (clearingTests && current != null && current.owner) {
        BackHandler(enabled = !testsBusy) { clearingTests = false }
        ClearTestsScreen(current, actor, onBusy = { testsBusy = it }, onBack = { clearingTests = false })
    } else if (deletingRecords && current != null && current.owner && liveSince != null) {
        DeleteRecordsScreen(current, actor, onBusy = { testsBusy = it }, onBack = { deletingRecords = false })
    } else if (settings) {
        BackHandler { settings = false; settingsPart = null; backFromTool = ME_SETTINGS }
        SettingsScreen(onBack = { settings = false; settingsPart = null; backFromTool = ME_SETTINGS },
            homeTools = current?.let { m -> toolsFor(m, peopleRoles, inClasses, keepsThings) {} }, orgHome = orgHome, part = settingsPart,
            notifyRoles = current?.let { m -> rememberNotifyRoles(m, list, actor.email, groupsOfMine, mine != null, found?.platformAdmin == true) },
            person = person, onPasswordLink = onPasswordLink,
            messagesIn = current?.takeIf { it.has(mv.mns.ngo.data.Feature.Messages) }?.let { it.orgId to actor })
    } else if (myDetails && current != null && mine != null) {
        // Signatures are for those who sign documents (owner, 2026-12-27): position holders (letters) and those who
        // run or teach classes (report cards).
        val roles = rememberNotifyRoles(current, list, actor.email, groupsOfMine, true, found?.platformAdmin == true)
        MyDetailsArea(self, people, current, actor, mine, signs = !current.position.isNullOrBlank() || roles.teachesOrKeeps, onBack = {
            myDetails = false
            if (detailsFromHome) { detailsFromHome = false; backFromTool = WAITING_DECIDED }
        })
    } else if (skillSearch && current != null) {
        mv.mns.ngo.ui.members.SkillSearchArea(current.orgId, actor, mv.mns.ngo.data.SkillsSource(), onBack = { skillSearch = false })
    } else if (myAttendance && current != null) {
        mv.mns.ngo.ui.meetings.MyAttendanceArea(current, actor.email, person.name?.ifBlank { null } ?: actor.email, mine, onBack = { myAttendance = false })
    } else if (menu) {
        BackHandler { menu = false; backFromMenu = true }
        // The organisations list's Menu: settings, the account and signing out (Me has these inside an organisation).
        MenuScreen(person, onSignOut = onSignOut, onPasswordLink = onPasswordLink, onBack = { menu = false; backFromMenu = true },
            onSettings = { settings = true })
    } else if (current != null && tool == null && SharedContent.waiting != null) {
        // Text, a document or a link shared into the app: where it goes, among the places this person may write.
        SharePlacePage(current, actor, SharedContent.waiting!!, postsInOf(current, actor, groupsOfMine), groupsOfMine,
            onPlace = { place ->
                val s = SharedContent.waiting!!
                SharedContent.done()
                when (place) {
                    is SharePlace.Note -> { sharedNote = place.where to mv.mns.ngo.data.Note("", s.title, s.text); sharedLoud = place.loud; tool = TOOL_NOTES }
                    SharePlace.NewPolicy -> { sharedPolicy = s.title to s.text; tool = TOOL_POLICIES }
                    SharePlace.NewQuiz -> { sharedQuiz = s.title to s.text; tool = TOOL_QUIZZES }
                    is SharePlace.ReportSection -> { sharedReport = Triple(place.year, place.sectionId, s.text); tool = TOOL_REPORTS }
                    is SharePlace.MeetingLink -> { sharedMeeting = place.groupId to (s.link ?: s.text); tool = TOOL_GROUPS }
                    SharePlace.NoticeBoard -> { sharedNotice = mv.mns.ngo.data.BoardNotice("", s.title, s.text); tool = TOOL_NOTICES }
                    is SharePlace.ClassLink -> { sharedLink = place.classId to (s.link ?: s.text); tool = TOOL_CLASSES }
                }
            },
            onCancel = { SharedContent.done() })
    } else if (current != null && tool == TOOL_ACCESS && canSeeAccess(current)) {
        AccessArea(access, current, actor, onBack = leaveTool)
    } else if (current != null && pairFromMembers != null && (tool == TOOL_MEMBERS || tool == TOOL_PEOPLE)) {
        val pair = pairFromMembers!!
        mv.mns.ngo.ui.people.PeopleArea(current, actor, peopleRoles, onBack = { pairFromMembers = null }, startPair = pair)
    } else if (current != null && tool == TOOL_MEMBERS && canSeeMembers(current)) {
        MembersArea(people, current, actor, startAtRequests = atRequests, onSamePerson = { m, o -> pairFromMembers = m to o },
            startWith = if (atApplications) mv.mns.ngo.ui.members.START_APPLICATIONS else null, onBack = {
            when {
                atRequests -> { atRequests = false; backFromTool = WAITING_REQUESTS; tool = null }
                atApplications -> { atApplications = false; backFromTool = WAITING_APPLICATIONS; tool = null }
                else -> leaveTool()
            }
        })
    } else if (current != null && tool == TOOL_PEOPLE && membersFromPeople != null && canSeeMembers(current)) {
        // The new members waiting for approval, opened from People.
        val mode = membersFromPeople
        MembersArea(people, current, actor, startWith = mode, onBack = { membersFromPeople = null; backToPerson = null; peopleFocus = "members-$mode" },
            // Checked in People, then back in People at the new member's page.
            onSamePerson = { m, o -> membersFromPeople = null; backToPerson = m; pairFromMembers = m to o })
    } else if (current != null && tool == TOOL_PEOPLE && memberFromPeople != null && canSeeMembers(current)) {
        // A member opened from their page in People: Back returns to that person there.
        MembersArea(people, current, actor, startAt = memberFromPeople, onBack = {
            backToPerson = memberFromPeople?.id; memberFromPeople = null
        })
    } else if (current != null && tool == TOOL_PEOPLE && classFromPeople != null && current.has(mv.mns.ngo.data.Feature.Classes)) {
        val (personId, classId) = classFromPeople!!
        androidx.compose.runtime.CompositionLocalProvider(mv.mns.ngo.ui.classes.LocalOrgName provides current.name.orEmpty(), mv.mns.ngo.ui.classes.LocalMyName provides (person.name?.ifBlank { null } ?: actor.email)) { mv.mns.ngo.ui.classes.ClassesArea(current, actor, onBack = { backToPerson = personId; classFromPeople = null }, startClass = classId) }
    } else if (current != null && tool == TOOL_PEOPLE && contactFromPeople != null && canSeeFinance(current)) {
        val (personId, contactId) = contactFromPeople!!
        mv.mns.ngo.ui.finance.FinanceArea(current, actor, person.name?.ifBlank { null } ?: actor.email,
            onBack = { backToPerson = personId; contactFromPeople = null }, startContact = contactId,
            // Opened from their page in People: their record is where Back goes.
            onOpenPerson = { _, _ -> backToPerson = personId; contactFromPeople = null })
    } else if (current != null && tool == TOOL_PEOPLE && canSeePeople(current, peopleRoles)) {
        key(backToPerson, peopleFocus) {
            mv.mns.ngo.ui.people.PeopleArea(current, actor, peopleRoles, onBack = { backToPerson = null; peopleFocus = null; peopleGroup = null; leaveTool() },
                onOpenMember = { memberFromPeople = it }, startAt = backToPerson,
                onOpenMembers = { membersFromPeople = it }, startFocus = peopleFocus,
                startGroup = peopleGroup, onGroupChosen = { peopleGroup = it },
                onOpenClass = { personId, classId -> classFromPeople = personId to classId },
                onOpenContact = { personId, contactId -> contactFromPeople = personId to contactId })
        }
    } else if (current != null && tool == TOOL_ACTIVITIES && canSeeActivities(current)) {
        val draft = activityDraft
        key(draft) {
            ActivitiesArea(activities, people, current, actor, startDraft = draft?.first,
                onBack = if (draft != null) ({ activityDraft = null; backFromTool = null; groupsStart = draft.second; tool = TOOL_GROUPS }) else leaveTool)
        }
    } else if (current != null && tool == TOOL_FINANCE && personFromFinance != null && canSeePeople(current, peopleRoles)) {
        // A linked contact's record in People: Back returns to that contact in Finance.
        val (personId, contactId) = personFromFinance!!
        mv.mns.ngo.ui.people.PeopleArea(current, actor, peopleRoles, onBack = { financeBackAt = contactId; personFromFinance = null }, startAt = personId)
    } else if (current != null && tool == TOOL_FINANCE && canSeeFinance(current)) {
        // From Home's "Waiting for approval", Finance opens at the waiting entries, and Back returns to Home.
        key(financeBackAt) {
            mv.mns.ngo.ui.finance.FinanceArea(current, actor, person.name?.ifBlank { null } ?: actor.email, onBack = {
                when {
                    financeForReceipt -> { financeForReceipt = false; tool = toolBeforeReceipt; toolBeforeReceipt = null }
                    financeAtWaiting -> { financeAtWaiting = false; backFromTool = WAITING_FINANCE; tool = null }
                    financeAtMine -> { financeAtMine = false; backFromTool = WAITING_MY_MONEY; tool = null }
                    else -> leaveTool()
                }
            }, startAtWaiting = financeAtWaiting, startAtMine = if (financeAtMine) moneySeenBefore else null,
                onOpenPerson = if (canSeePeople(current, peopleRoles)) ({ p, c -> personFromFinance = p to c }) else null,
                backAtContact = financeBackAt, openedForReceipt = financeForReceipt)
        }
    } else if (current != null && tool == TOOL_GROUPS) {
        // Keyed by where it starts, so opening another meeting from Home starts afresh.
        key(groupsStart, sharedMeeting) { mv.mns.ngo.ui.access.GroupsArea(current, actor, onBack = { groupsStart = null; sharedMeeting = null; leaveTool() },
            start = groupsStart, myName = person.name?.ifBlank { null }, startPlanLink = sharedMeeting,
            onToActivity = if (current.can(Permission.EditActivities.id) && canSeeActivities(current)) ({ g, m, a ->
                activityDraft = a to (g.id to m.id)
                tool = TOOL_ACTIVITIES
            }) else null,
            sendsToActivities = current.has(mv.mns.ngo.data.Feature.Activities) && !current.can(Permission.EditActivities.id)) }
    } else if (current != null && tool == TOOL_REPORTS && current.can(Permission.ViewReports.id)) {
        mv.mns.ngo.ui.reports.AnnualReportArea(current, actor, onBack = { sharedReport = null; leaveTool() }, myName = person.name?.ifBlank { null } ?: actor.email,
            startShared = sharedReport)
    } else if (current != null && tool == TOOL_REPORTS && current.can(Permission.ReadPublishedReports.id)) {
        // Members given only the published reports read those, never the one being written (owner, 2026-12-29).
        mv.mns.ngo.ui.reports.PublishedReportsArea(current.orgId, onBack = { leaveTool() })
    } else if (current != null && tool == TOOL_NOTICES && current.has(mv.mns.ngo.data.Feature.Notices)) {
        // From Home's "Notices", the notice opens first, and Back returns to Home.
        key(noticeStart) {
            mv.mns.ngo.ui.notices.NoticesArea(current.orgId, actor, person.name?.ifBlank { null } ?: actor.email,
                given = mv.mns.ngo.data.NoticeRights(mv.mns.ngo.data.AccessEntry(actor.email, true, current.owner, emptyList(), position = current.position),
                    current.can(Permission.PostNotices.id), mine = groupsOfMine, boardKinds = mv.mns.ngo.data.NoticeKinds.onBoard(current)), startAt = noticeStart, startNotice = sharedNotice,
                onBack = { sharedNotice = null; if (noticeStart != null) { backFromTool = "notice_$noticeStart"; noticeStart = null; tool = null } else leaveTool() })
        }
    } else if (current != null && tool == TOOL_POLICIES && current.has(mv.mns.ngo.data.Feature.Policies)) {
        mv.mns.ngo.ui.policies.PoliciesArea(current.orgId, actor, person.name?.ifBlank { null } ?: actor.email,
            canManage = current.can(Permission.ManagePolicies.id), onBack = { sharedPolicy = null; leaveTool() }, readsDrafts = current.can(Permission.SeePolicyDrafts.id),
            startShared = sharedPolicy,
            makesClassRules = current.can(Permission.MakeClassRules.id) || current.can(Permission.ManageClasses.id),
            makesQuizRules = current.can(Permission.MakeQuizRules.id) || current.can(Permission.ManageQuizzes.id),
            myGroups = groupsOfMine.map { it.id })
    } else if (current != null && tool == TOOL_CLASSES && current.has(mv.mns.ngo.data.Feature.Classes)) {
        androidx.compose.runtime.CompositionLocalProvider(mv.mns.ngo.ui.classes.LocalOrgName provides current.name.orEmpty(),
            mv.mns.ngo.ui.classes.LocalMyName provides (person.name?.ifBlank { null } ?: actor.email)) {
            mv.mns.ngo.ui.classes.ClassesArea(current, actor, onBack = { excusesOf = null; sharedLink = null; classFromHome = null; leaveTool() }, startExcusesOf = excusesOf,
                startClass = sharedLink?.first ?: classFromHome, startLink = sharedLink?.second)
        }
    } else if (current != null && tool == TOOL_TASKS && current.has(mv.mns.ngo.data.Feature.Tasks)) {
        mv.mns.ngo.ui.tasks.TasksArea(current, actor, person.name?.ifBlank { null } ?: actor.email, onBack = { taskStart = null; leaveTool() },
            startTask = taskStart)
    } else if (current != null && tool == TOOL_FEES && current.can(Permission.RecordFees.id)) {
        mv.mns.ngo.ui.fees.FeesArea(current, actor, person.name?.ifBlank { null } ?: actor.email, onBack = { leaveTool() })
    } else if (current != null && tool == TOOL_MESSAGES && current.has(mv.mns.ngo.data.Feature.Messages)) {
        mv.mns.ngo.ui.messages.MessagesArea(current, actor, person.name?.ifBlank { null } ?: actor.email, groupsOfMine, onBack = { leaveTool() })
    } else if (current != null && tool == TOOL_QUIZZES && current.has(mv.mns.ngo.data.Feature.Quizzes)) {
        mv.mns.ngo.ui.quizzes.QuizzesArea(current, actor, person.name?.ifBlank { null } ?: actor.email, onBack = { sharedQuiz = null; leaveTool() },
            startShared = sharedQuiz)
    } else if (current != null && tool == TOOL_INVENTORY && current.has(mv.mns.ngo.data.Feature.Inventory)) {
        mv.mns.ngo.ui.inventory.InventoryArea(current, actor, person.name?.ifBlank { null } ?: actor.email, onBack = { leaveTool() })
    } else if (current != null && tool == TOOL_NOTES && current.has(mv.mns.ngo.data.Feature.Notes)) {
        val myName = person.name?.ifBlank { null } ?: actor.email
        // A group's notes open in its own place, its notices with its quiet posts, as from the group (owner, 2026-12-05).
        // The organisation's name, for a note saved as a Word file or PDF with its letterhead.
        androidx.compose.runtime.CompositionLocalProvider(mv.mns.ngo.ui.classes.LocalOrgName provides current.name.orEmpty()) {
        mv.mns.ngo.ui.notes.NotesArea(current.orgId, actor, myName, groupsOfMine, onBack = { sharedNote = null; sharedLoud = false; leaveTool() }, startWrite = sharedNote,
            postsIn = postsInOf(current, actor, groupsOfMine),
            groupPlace = if (current.has(mv.mns.ngo.data.Feature.Notices)) ({ g, start, back ->
                mv.mns.ngo.ui.notices.NoticesArea(current.orgId, actor, g.people.firstOrNull { it.email == actor.email }?.name ?: myName,
                    given = mv.mns.ngo.data.NoticeRights(mv.mns.ngo.data.AccessEntry(actor.email, true, current.owner, emptyList(), position = current.position),
                        current.can(Permission.PostNotices.id), mine = groupsOfMine, group = g, boardKinds = mv.mns.ngo.data.NoticeKinds.onBoard(current)),
                    // Shared to be posted with a notification: the notice's form, filled in; else a quiet post.
                    quietPosts = true, onBack = back, startQuiet = start.takeIf { !sharedLoud },
                    startNotice = start?.takeIf { sharedLoud }?.let { mv.mns.ngo.data.BoardNotice("", it.title, it.text) })
            }) else null)
        }
    } else if (current != null && tool == TOOL_HISTORY && current.can(Permission.ViewHistory.id)) {
        HistoryArea(history, current.orgId, onBack = leaveTool)
    } else if (inPlatform && found?.platformAdmin == true) {
        PlatformArea(platform, actor, onBack = {
            inPlatform = false
            returnTo = PLATFORM
            attempt++ // a newly registered organisation may include this person
        })
    } else if (orgSettings && orgHomePage && current != null) {
        BackHandler { orgHomePage = false }
        OrgHomePage(toolCatalogue(current, peopleRoles, open = {}).map { it.first }, orgHome, onSave = { home ->
            featureScope.launch {
                orgHomeNotice = when (val r = mv.mns.ngo.data.OrgHomeSource().save(current.orgId, home, actor)) {
                    mv.mns.ngo.data.ActionResult.Done -> mv.mns.ngo.ui.Notice(R.string.org_home_saved, isError = false)
                    is mv.mns.ngo.data.ActionResult.Problem -> mv.mns.ngo.ui.Notice(r.message)
                }
            }
        }, notice = orgHomeNotice, onBack = { orgHomePage = false; orgHomeNotice = null })
    } else if (orgSettings && current != null) {
        BackHandler { orgSettings = false; backFromTool = ME_ORG_SETTINGS }
        // Each page opened here comes back here, to the row it was opened from.
        fun from(row: String, open: () -> Unit) = { backFromTool = row; open() }
        val allowed = orgSettingsFor(current, liveSince)
        OrgSettingsPage(current.name ?: stringResource(R.string.org_unnamed), OrgSettingsActions(
            onProfile = allowed.onProfile?.let { from(OrgSettingsRow.PROFILE) { orgProfilePage = true } },
            onFeatures = allowed.onFeatures?.let { from(OrgSettingsRow.FEATURES) { featureNotice = null; features = true } },
            onLook = allowed.onLook?.let { from(OrgSettingsRow.LOOK) { lookPage = true } },
            onHome = allowed.onHome?.let { from(OrgSettingsRow.HOME) { orgHomePage = true } },
            onAccess = allowed.onAccess?.let { from(OrgSettingsRow.ACCESS) { tool = TOOL_ACCESS } },
            onSignatures = allowed.onSignatures?.let { from(OrgSettingsRow.SIGNATURES) { signaturesPage = true } },
            onHistory = allowed.onHistory?.let { from(OrgSettingsRow.HISTORY) { tool = TOOL_HISTORY } },
            onClearTests = allowed.onClearTests?.let { from(OrgSettingsRow.CLEAR_TESTS) { clearingTests = true } },
            onDeleteRecords = allowed.onDeleteRecords?.let { from(OrgSettingsRow.DELETE_RECORDS) { deletingRecords = true } }),
            onBack = { orgSettings = false; backFromTool = ME_ORG_SETTINGS }, focusId = backFromTool)
    } else if (current != null) {
        LaunchedEffect(current.orgId) { prefs.edit().putString(LAST_OPENED, current.orgId).apply() }
        // A receipt shared into the app goes to Finance, for those who record money (for others it is let go: they cannot record it).
        val shared = mv.mns.ngo.ui.finance.SharedReceipt.waiting
        LaunchedEffect(shared, current.orgId) {
            if (shared != null) {
                if (current.can(Permission.RecordFinance.id)) {
                    // Remembered, so not using the receipt comes back here.
                    if (tool != TOOL_FINANCE) { toolBeforeReceipt = tool; financeForReceipt = true }
                    backFromTool = null; tool = TOOL_FINANCE
                } else mv.mns.ngo.ui.finance.SharedReceipt.done()
            }
        }
        // The list also leads to the Platform area, so platform admins can always get back to it.
        val canSwitch = list.size > 1 || found?.platformAdmin == true
        val backToList = { returnTo = current.orgId; opened = null }
        // Back goes to the list only when there is a list to choose from.
        BackHandler(enabled = canSwitch, onBack = backToList)
        val live = coming.filter { it.meeting.live }.map { c ->
            val m = c.meeting
            HomeLink("live_${m.id}", c.groupName, listOf(
                if (m.date == today) stringResource(R.string.live_started_at, m.time)
                else stringResource(R.string.live_started_on, Dates.shown(m.date), m.time),
                m.title, m.place).filter { it.isNotBlank() }.joinToString(", "), join = m.joinLink) {
                backFromTool = null; groupsStart = c.groupId to m.id; tool = TOOL_GROUPS
            }
        }
        val waitingNow = waiting?.map { item ->
            when (item.kind) {
                WaitingItem.APPLICATIONS -> HomeWaiting(WAITING_APPLICATIONS,
                    pluralStringResource(R.plurals.applications_waiting, item.count, item.count),
                    stringResource(R.string.inbox_requests_detail)) {
                    backFromTool = null; atApplications = true; tool = TOOL_MEMBERS
                }
                WaitingItem.REQUESTS -> HomeWaiting(WAITING_REQUESTS,
                    pluralStringResource(R.plurals.requests_waiting, item.count, item.count),
                    stringResource(R.string.inbox_requests_detail)) {
                    backFromTool = null; atRequests = true; tool = TOOL_MEMBERS
                }
                WaitingItem.MY_MONEY -> HomeWaiting(WAITING_MY_MONEY, stringResource(R.string.finance_mine_heading),
                    item.money?.let { myMoneyWords(it) }.orEmpty(), item.group) {
                    // What was decided is now seen; what is to correct or waiting stays until it is done.
                    moneySeenBefore = Seen.moneySince(context, current.orgId, actor.email)
                    Seen.moneyNow(context, current.orgId, actor.email)
                    backFromTool = null; financeAtMine = true; tool = TOOL_FINANCE
                }
                WaitingItem.SIGNATURES -> HomeWaiting(WAITING_SIGNATURES,
                    pluralStringResource(R.plurals.signatures_waiting, item.count, item.count),
                    stringResource(R.string.signatures_waiting_detail)) {
                    backFromTool = WAITING_SIGNATURES; signaturesPage = true
                }
                WaitingItem.TASKS -> HomeWaiting(WAITING_TASKS,
                    pluralStringResource(R.plurals.tasks_waiting, item.count, item.count),
                    stringResource(R.string.tasks_waiting_detail)) {
                    backFromTool = null; tool = TOOL_TASKS
                }
                WaitingItem.TASKS_DUE -> HomeWaiting(WAITING_TASKS_DUE,
                    pluralStringResource(R.plurals.tasks_due_waiting, item.count, item.count),
                    stringResource(R.string.tasks_due_waiting_detail)) {
                    backFromTool = null; tool = TOOL_TASKS
                }
                WaitingItem.MESSAGES -> HomeWaiting(WAITING_MESSAGES,
                    pluralStringResource(R.plurals.messages_waiting, item.count, item.count),
                    stringResource(R.string.messages_waiting_detail), item.group) {
                    backFromTool = null; tool = TOOL_MESSAGES
                }
                WaitingItem.ACTIVITIES -> HomeWaiting(WAITING_ACTIVITIES,
                    pluralStringResource(R.plurals.activity_requests_waiting, item.count, item.count),
                    stringResource(R.string.activity_requests_waiting_detail)) {
                    backFromTool = null; activityDraft = null; tool = TOOL_ACTIVITIES
                }
                WaitingItem.MY_MONEY_WAITING -> HomeWaiting(WAITING_MY_MONEY_WAITING,
                    pluralStringResource(R.plurals.finance_mine_waiting_others, item.count, item.count),
                    stringResource(R.string.finance_waiting_others_detail), item.group) {
                    backFromTool = null; financeAtMine = true; tool = TOOL_FINANCE
                }
                WaitingItem.TO_PAY -> HomeWaiting(WAITING_TO_PAY,
                    pluralStringResource(R.plurals.finance_requests_to_pay, item.count, item.count),
                    stringResource(R.string.finance_requests_to_pay_detail), item.group) {
                    backFromTool = null; tool = TOOL_FINANCE
                }
                WaitingItem.MY_REQUESTS -> HomeWaiting(WAITING_MY_REQUESTS,
                    pluralStringResource(R.plurals.finance_my_requests_waiting, item.count, item.count),
                    stringResource(R.string.finance_waiting_others_detail), item.group) {
                    backFromTool = null; tool = TOOL_FINANCE
                }
                WaitingItem.FINANCE -> HomeWaiting(WAITING_FINANCE,
                    pluralStringResource(R.plurals.finance_inbox, item.count, item.count),
                    stringResource(R.string.finance_inbox_detail)) {
                    backFromTool = null; financeAtWaiting = true; tool = TOOL_FINANCE
                }
                else -> HomeWaiting(WAITING_DECIDED,
                    pluralStringResource(R.plurals.inbox_decided, item.count, item.count),
                    stringResource(R.string.inbox_decided_detail, item.approved, item.count - item.approved), item.group) {
                    backFromTool = null; detailsFromHome = true; myDetails = true
                }
            }
        }
        // Meetings waiting for this person, with the minutes they are asked to approve (from their committees' recent meetings).
        val meetingsNow = meetingsWaiting + mv.mns.ngo.data.MeetingWaiting.ofMinutes(recent, actor.email)
        val meetingWords = mapOf(mv.mns.ngo.data.MeetingWaiting.NOTICE to stringResource(R.string.meetings_waiting_notice),
            mv.mns.ngo.data.MeetingWaiting.ASKED to stringResource(R.string.meetings_waiting_asked),
            mv.mns.ngo.data.MeetingWaiting.MINUTES to stringResource(R.string.meetings_waiting_minutes))
        val meetingsTitle = pluralStringResource(R.plurals.meetings_waiting_for_you, meetingsNow.size, meetingsNow.size)
        val waitingAll = waitingNow?.let { items ->
            if (meetingsNow.isEmpty()) items else items + HomeWaiting(WAITING_MEETINGS, meetingsTitle,
                meetingsNow.joinToString(". ") { w -> meetingWords.getValue(w.kind).format(w.groupName) }) {
                // The first one opened in its committee's meetings; Back returns here.
                val first = meetingsNow.first()
                backFromTool = null; groupsStart = first.groupId to first.id; tool = TOOL_GROUPS
            }
        }
        val allTools = toolsFor(current, peopleRoles, inClasses, keepsThings) { backFromTool = null; groupsStart = null; tool = it }
        val layoutContext = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(orgHome.savedAt) { HomeLayout.follow(layoutContext, orgHome) }
        val homeView = HomeLayout.view(allTools, orgHome)
        // What Home shows now is seen; a tool given later is then new to this person (only once they arranged Home).
        LaunchedEffect(allTools.map { it.id }, HomeLayout.arrangedByPerson) {
            val ids = allTools.map { it.id }
            if (!HomeLayout.arrangedByPerson || HomeLayout.seen.isEmpty()) HomeLayout.noteSeen(layoutContext, ids)
        }
        // Back from Tools, Inbox or Me goes to Home first, as in most apps; from Home, to the list of organisations.
        BackHandler(enabled = section != MainSection.HOME) { section = MainSection.HOME }
        // The Inbox badge counts what came since the Inbox was last opened (InboxRead): things to do, news and new
        // notices, never what only waits for someone else; opening the Inbox sees them all.
        val noticeMarks = newNotices.map { mv.mns.ngo.data.InboxRead.mark("notice_${it.id}", it.title) }
        val inboxMarks = waitingAll.orEmpty().filter { it.group != WaitingItem.AWAITING }.map { it.mark } + noticeMarks
        var inboxSeen by remember(current.orgId, actor.email) { mutableStateOf(mv.mns.ngo.data.InboxRead.seen(context, current.orgId, actor.email)) }
        var inboxOpened by remember(current.orgId, actor.email) { mutableStateOf(mv.mns.ngo.data.InboxRead.opened(context, current.orgId, actor.email)) }
        LaunchedEffect(section, inboxMarks) {
            if (section == MainSection.INBOX && waitingAll != null) {
                mv.mns.ngo.data.InboxRead.sawAll(context, current.orgId, actor.email, inboxMarks.toSet())
                inboxSeen = inboxMarks.toSet()
            }
        }
        MainFrame(section, onSection = { backFromTool = null; section = it },
            inboxCount = mv.mns.ngo.data.InboxRead.unseen(inboxMarks, inboxSeen)) {
            when (section) {
                MainSection.HOME -> OrganisationHomeScreen(
                    person, current,
                    classesNow = {
                        if (current.has(mv.mns.ngo.data.Feature.Classes))
                            mv.mns.ngo.ui.classes.classesOnNowRows(current.orgId, current.name.orEmpty(), actor,
                                onOpen = { id -> classFromHome = id; tool = TOOL_CLASSES })
                        else emptyList()
                    },
                    classesWaiting = {
                        // An annual report published to members, until opened (owner, 2026-12-29).
                        (if (current.has(mv.mns.ngo.data.Feature.Reports) && (current.can(Permission.ReadPublishedReports.id) || current.can(Permission.ViewReports.id)))
                            mv.mns.ngo.ui.reports.publishedReportRows(current.orgId, onOpen = { tool = TOOL_REPORTS }) else emptyList()) +
                        if (current.has(mv.mns.ngo.data.Feature.Classes)) {
                                // Students waiting to hear whether they are excused, for those who answer (owner, 2026-12-05).
                                mv.mns.ngo.ui.classes.excusesWaitingRows(current.orgId, actor, current.can(Permission.ManageClasses.id),
                                    onOpen = { id -> excusesOf = id; tool = TOOL_CLASSES }) +
                                // A class whose last term has ended, for those who run it (owner, 2026-12-06).
                                mv.mns.ngo.ui.classes.termsToStartRows(current.orgId, actor, current.can(Permission.ManageClasses.id),
                                    onOpen = { id -> classFromHome = id; tool = TOOL_CLASSES })
                        } else emptyList()
                    },
                    // Their own arrangement, or the organisation's Home for everyone (owner, 2026-12-28).
                    tools = homeView.shown,
                    freshTools = homeView.fresh,
                    onAddFresh = { id -> HomeLayout.addFresh(layoutContext, id); backFromTool = id },
                    onDismissFresh = { id -> HomeLayout.dismissFresh(layoutContext, id); backFromTool = "h-tools" },
                    moreTools = homeView.more,
                    onAllTools = { backFromTool = null; section = MainSection.TOOLS },
                    liveNow = live,
                    meetsToday = mv.mns.ngo.data.HomeMeetings.laterToday(coming, today),
                    newNotices = newNotices.size,
                    onInbox = { section = MainSection.INBOX },
                    // Their member record when there is one; otherwise (an organisation's own sign-in, not a person in Members) Me,
                    // which holds this sign-in's details, access and settings (owner, 2026-12-21: it opened nothing).
                    onProfile = if (mine != null && current.has(mv.mns.ngo.data.Feature.Members)) ({ backFromTool = "signed-in"; myDetails = true })
                        else ({ section = MainSection.ME }),
                    focusTool = backFromTool,
                    recordName = myRecordName,
                    linked = mine != null || !current.has(mv.mns.ngo.data.Feature.Members),
                    myPosition = myPosition,
                    myGroups = myGroups,
                    waiting = waitingAll
                )
                MainSection.TOOLS -> ToolsPage(allTools, current.name ?: stringResource(R.string.org_unnamed),
                    onOrgProfile = { backFromTool = "org-profile"; orgProfilePage = true }, focusTool = backFromTool)
                MainSection.INBOX -> InboxPage(waitingAll,
                    opened = inboxOpened,
                    onOpened = { mark ->
                        mv.mns.ngo.data.InboxRead.open(context, current.orgId, actor.email, mark, inboxMarks.toSet())
                        inboxOpened = mv.mns.ngo.data.InboxRead.opened(context, current.orgId, actor.email)
                    },
                    onReadAll = {
                        mv.mns.ngo.data.InboxRead.openAll(context, current.orgId, actor.email, inboxMarks.toSet())
                        inboxOpened = inboxMarks.toSet()
                    },
                    // New notices, not read yet (owner, 2026-11-12: the notice board).
                    notices = newNotices.map { n ->
                        HomeLink("notice_${n.id}", n.title, mv.mns.ngo.ui.notices.aboutWords(n, false)) {
                            backFromTool = null; noticeStart = n.id; tool = TOOL_NOTICES
                        }
                    },
                    liveNow = live,
                    comingUp = coming.filter { !it.meeting.live }.map { c ->
                        val m = c.meeting
                        HomeLink("coming_${m.id}", c.groupName, listOf(Dates.shown(m.date), m.time, m.title, m.place).filter { it.isNotBlank() }.joinToString(", ")) {
                            backFromTool = null; groupsStart = c.groupId to m.id; tool = TOOL_GROUPS
                        }
                    } + invitations.filter { i -> i.comingUp(today) && coming.none { it.meeting.id == i.meeting } }.map { i ->
                        // Invited to another committee's meeting: said so, and opened as its invitation.
                        HomeLink("invite_${i.group}_${i.meeting}", stringResource(R.string.invitation_from, i.groupName),
                            listOf(Dates.shown(i.date), i.time, i.title, i.place).filter { it.isNotBlank() }.joinToString(", "),
                            join = i.link.ifBlank { null }) { openInvite = "${i.group}_${i.meeting}" }
                    },
                    latest = latest.map { l ->
                        HomeLink("latest_${l.meetingId}", l.groupName, listOf(
                            stringResource(R.string.home_latest_met, Dates.shown(l.date)),
                            // Out of a total only when it holds everyone present: an older record may have counted fewer.
                            if (l.total >= l.present && l.total > 0) stringResource(R.string.meeting_present_count, l.present, l.total)
                            else pluralStringResource(R.plurals.meeting_present_only, l.present, l.present),
                            if (l.approved) pluralStringResource(R.plurals.meeting_decisions_count, l.decisions, l.decisions)
                            else stringResource(R.string.meeting_minutes_to_follow)
                        ).joinToString(". ")) { backFromTool = null; groupsStart = l.groupId to l.meetingId; tool = TOOL_GROUPS }
                    },
                    focusId = backFromTool)
                MainSection.ME -> MePage(person, current, MeActions(
                    // My details belongs to Members: only while the organisation has it.
                    onMyDetails = if (mine != null && current.has(mv.mns.ngo.data.Feature.Members)) ({ myDetails = true }) else null,
                    // A sign-in that is not a person in Members (an organisation's own account) has no attendance or
                    // certificates of its own: those are not offered (reviewer, 2026-12-21).
                    onMyAttendance = if (current.has(mv.mns.ngo.data.Feature.Meetings) && !notAPerson) ({ myAttendance = true }) else null,
                    // Every member: their own certificates, and checking one by its number (owner, 2026-12-18).
                    onCertificates = if (!notAPerson) ({ certificatesPage = true }) else null,
                    // Those who see members' details find skills in Members; everyone else here, when the organisation allows it.
                    onSkills = if (skillsForAll && !current.can(Permission.ViewPeople.id) && !current.can(Permission.EditPeople.id)) ({ skillSearch = true }) else null,
                    onSettings = { part -> settingsPart = part; settings = true },
                    onOrgSettings = if (orgSettingsFor(current, liveSince).any) ({ orgSettings = true }) else null,
                    onSwitch = if (canSwitch) backToList else null,
                    onSignOut = onSignOut), focusId = backFromTool)
            }
        }
    } else {
        MyOrganisationsScreen(
            person = person,
            state = state,
            returnTo = returnTo,
            onOpen = { opened = it },
            onPlatform = { inPlatform = true },
            onCheckAgain = { attempt++ },
            onMenu = { backFromMenu = false; menu = true },
            focusMenu = backFromMenu,
            onSettings = { settings = true },
            platformWaiting = platformWaiting
        )
    }
    }
}

private const val TOOL_MEMBERS = "members"
private const val TOOL_PEOPLE = "people"
private const val TOOL_ACCESS = "access"
private const val TOOL_ACTIVITIES = "activities"
private const val TOOL_FINANCE = "finance"
private const val TOOL_HISTORY = "history"
private const val TOOL_REPORTS = "reports"
private const val TOOL_GROUPS = "groups"
private const val TOOL_NOTICES = "notices"
private const val TOOL_POLICIES = "policies"

/**
 * The groups of [mine] this person posts in, quietly or with a notification: as each group's "Who can post" says when the
 * organisation has notices (owner, 2026-12-13), else every group of theirs. The database rules hold the same.
 */
private fun postsInOf(m: Membership, actor: Actor, mine: List<mv.mns.ngo.data.Group>): List<mv.mns.ngo.data.Group> {
    if (!m.has(mv.mns.ngo.data.Feature.Notices)) return mine
    val me = mv.mns.ngo.data.AccessEntry(actor.email, true, m.owner, emptyList(), position = m.position)
    return mine.filter { it.postsNotices(me) }
}
private const val TOOL_NOTES = "notes"
private const val TOOL_TASKS = "tasks"
private const val TOOL_FEES = "fees"
private const val TOOL_INVENTORY = "inventory"
private const val TOOL_QUIZZES = "quizzes"
private const val TOOL_MESSAGES = "messages"
private const val TOOL_CLASSES = "classes"
// Home says at most this many new notices; the board has them all.
private const val MAX_NOTICES = 5
// Home lists the next few meetings and the latest held; the rest are in each group's meetings.
private const val MAX_COMING = 5
private const val MAX_LATEST = 5
// How far back Home looks in this person's own groups for meetings held.
private const val RECENT_DAYS = 60
private const val WAITING_REQUESTS = HomeWaiting.PREFIX + WaitingItem.REQUESTS
private const val WAITING_TASKS = HomeWaiting.PREFIX + WaitingItem.TASKS
private const val WAITING_SIGNATURES = HomeWaiting.PREFIX + WaitingItem.SIGNATURES
private const val WAITING_TASKS_DUE = HomeWaiting.PREFIX + WaitingItem.TASKS_DUE
private const val WAITING_APPLICATIONS = HomeWaiting.PREFIX + WaitingItem.APPLICATIONS
private const val WAITING_DECIDED = HomeWaiting.PREFIX + WaitingItem.DECIDED
private const val WAITING_FINANCE = HomeWaiting.PREFIX + WaitingItem.FINANCE
private const val WAITING_ACTIVITIES = HomeWaiting.PREFIX + WaitingItem.ACTIVITIES
private const val WAITING_MEETINGS = HomeWaiting.PREFIX + "meetings"
private const val WAITING_MESSAGES = HomeWaiting.PREFIX + WaitingItem.MESSAGES
private const val WAITING_MY_MONEY = HomeWaiting.PREFIX + WaitingItem.MY_MONEY
private const val WAITING_MY_MONEY_WAITING = HomeWaiting.PREFIX + WaitingItem.MY_MONEY_WAITING
private const val WAITING_TO_PAY = HomeWaiting.PREFIX + WaitingItem.TO_PAY
private const val WAITING_MY_REQUESTS = HomeWaiting.PREFIX + WaitingItem.MY_REQUESTS

/** "2 to correct. Since you last looked: 3 approved, 1 rejected. 4 waiting for approval." Only the parts not zero, most urgent first. */
@Composable
private fun myMoneyWords(m: mv.mns.ngo.data.MyMoney): String {
    val approved = m.decided.count { it.status == mv.mns.ngo.data.FinanceEntry.APPROVED }
    val rejected = m.decided.size - approved
    return listOfNotNull(
        m.toCorrect.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.finance_mine_to_correct, it, it) },
        if (m.decided.isEmpty()) null else stringResource(R.string.finance_mine_decided, listOfNotNull(
            approved.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.finance_mine_approved, it, it) },
            rejected.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.finance_mine_rejected, it, it) }
        ).joinToString(", "))
    ).joinToString(" ")
}

private fun canSeeActivities(m: Membership) = m.can(Permission.ViewActivities.id) || m.can(Permission.EditActivities.id)

// Someone who may only ask for money uses Finance for their own requests; someone given summaries, for those.
private fun canSeeFinance(m: Membership) = m.can(Permission.ViewFinance.id) || m.can(Permission.AskForMoney.id) ||
    m.can(Permission.ViewFinanceSummaries.id)

/**
 * What [m] may change in the organisation's settings (each non-null when allowed), the same permissions as before the
 * redesign: the organisation's own pages for those who run it, access and signatures for those who manage access,
 * history for those who see it, and clearing or deleting records only for the owner (clearing until real use starts).
 */
private fun orgSettingsFor(m: Membership, liveSince: Any?): OrgSettingsActions {
    val yes = {}
    val runs = m.can(Permission.ManageOrganisation.id)
    return OrgSettingsActions(
        onProfile = yes.takeIf { runs },
        onFeatures = yes.takeIf { runs },
        onLook = yes.takeIf { runs },
        onHome = yes.takeIf { runs },
        onAccess = yes.takeIf { canSeeAccess(m) },
        onSignatures = yes.takeIf { m.can(Permission.ManageAccess.id) || runs },
        onHistory = yes.takeIf { m.can(Permission.ViewHistory.id) },
        onClearTests = yes.takeIf { m.owner && liveSince == null },
        onDeleteRecords = yes.takeIf { m.owner && liveSince != null })
}

private fun canSeeAccess(m: Membership) = m.can(Permission.ManageAccess.id) || m.can(Permission.ViewAccess.id)

private fun canSeeMembers(m: Membership) =
    m.can(Permission.ListPeople.id) || m.can(Permission.ViewPeople.id) || m.can(Permission.EditPeople.id)

/**
 * People, the one place for everyone the organisation keeps (owner, 2026-12-01): for whoever sees members, was given
 * a role in use, or sets up members (who make the roles).
 */
private fun canSeePeople(m: Membership, roles: List<mv.mns.ngo.data.PeopleRole>) =
    canSeeMembers(m) || m.can(Permission.SetUpMembers.id) || roles.any { it.on && m.seesRole(it) }

/**
 * The tools this person may use, in the order they appear on Home (owner, 2026-12-05): the notice board and notes,
 * then the committees and teams people go to most, activities, People, classes, finance, the annual report, policies,
 * and the administration last. Someone who arranged Home keeps their own order (Settings, Arrange Home).
 */
private fun toolsFor(m: Membership, roles: List<mv.mns.ngo.data.PeopleRole>, inClasses: Boolean, keepsThings: Boolean,
                     open: (String) -> Unit): List<HomeTool> =
    toolCatalogue(m, roles, open, inClasses, keepsThings).filter { it.second }.map { it.first }

/**
 * Every tool the organisation has on, each with whether this person may use it (owner, 2026-12-28: Home for everyone is
 * arranged from all of them, and each person sees only theirs). With no [roles], People counts as anyone's who sees members.
 */
private fun toolCatalogue(m: Membership, roles: List<mv.mns.ngo.data.PeopleRole> = emptyList(), open: (String) -> Unit,
                          inClasses: Boolean = false, keepsThings: Boolean = false): List<Pair<HomeTool, Boolean>> = buildList {
    // A tool one may use is always listed, so who sees what stays exactly as each tool decides.
    fun tool(id: String, title: Int, detail: Int, on: Boolean, mayUse: Boolean) { if (on || mayUse) add(HomeTool(id, title, detail) { open(id) } to mayUse) }
    tool(TOOL_NOTICES, R.string.notices_heading, R.string.notices_entry_detail, m.has(mv.mns.ngo.data.Feature.Notices), m.has(mv.mns.ngo.data.Feature.Notices))
    tool(TOOL_NOTES, R.string.notes_heading, R.string.notes_entry_detail, m.has(mv.mns.ngo.data.Feature.Notes), m.has(mv.mns.ngo.data.Feature.Notes))
    tool(TOOL_TASKS, R.string.tasks_heading, R.string.tasks_entry_detail, m.has(mv.mns.ngo.data.Feature.Tasks), m.has(mv.mns.ngo.data.Feature.Tasks))
    // Everyone sees the organisation's committees and teams, who is in them, and what they share.
    tool(TOOL_GROUPS, R.string.groups_heading, R.string.groups_entry_detail, true, true)
    tool(TOOL_ACTIVITIES, R.string.activities_heading, R.string.activities_entry_detail, m.has(mv.mns.ngo.data.Feature.Activities), canSeeActivities(m))
    tool(TOOL_PEOPLE, R.string.people_heading, R.string.people_entry_detail, m.has(mv.mns.ngo.data.Feature.Members), canSeePeople(m, roles))
    // Classes: those in a class in any way, and those who may see or manage classes (owner, 2026-12-30).
    tool(TOOL_CLASSES, R.string.classes_heading, R.string.classes_entry_detail, m.has(mv.mns.ngo.data.Feature.Classes),
        m.has(mv.mns.ngo.data.Feature.Classes) && (inClasses || m.can(Permission.ManageClasses.id) || m.can(Permission.ViewClasses.id)))
    tool(TOOL_FINANCE, R.string.finance_heading, R.string.finance_entry_detail, m.has(mv.mns.ngo.data.Feature.Finance), canSeeFinance(m))
    // Fees: those who record payments (each member sees their own fee card in My details).
    tool(TOOL_FEES, R.string.fees_heading, R.string.fees_entry_detail, m.has(mv.mns.ngo.data.Feature.Fees), m.can(Permission.RecordFees.id))
    // Inventory, Quizzes and Messages: everyone where they are on, since anyone may hold things, be asked or write (owner, 2026-12-28).
    // Inventory: those who may see or record it, and those who keep something (only theirs) (owner, 2026-12-30).
    tool(TOOL_INVENTORY, R.string.inventory_heading, R.string.inventory_entry_detail, m.has(mv.mns.ngo.data.Feature.Inventory),
        m.has(mv.mns.ngo.data.Feature.Inventory) && (keepsThings || m.can(Permission.ViewInventory.id) || m.can(Permission.EditInventory.id)))
    tool(TOOL_QUIZZES, R.string.quizzes_heading, R.string.quizzes_entry_detail, m.has(mv.mns.ngo.data.Feature.Quizzes), m.has(mv.mns.ngo.data.Feature.Quizzes))
    tool(TOOL_MESSAGES, R.string.messages_heading, R.string.messages_entry_detail, m.has(mv.mns.ngo.data.Feature.Messages), m.has(mv.mns.ngo.data.Feature.Messages))
    tool(TOOL_REPORTS, R.string.reports_heading, R.string.reports_entry_detail, m.has(mv.mns.ngo.data.Feature.Reports), m.can(Permission.ViewReports.id) || m.can(Permission.ReadPublishedReports.id))
    tool(TOOL_POLICIES, R.string.policies_heading, R.string.policies_entry_detail, m.has(mv.mns.ngo.data.Feature.Policies), m.has(mv.mns.ngo.data.Feature.Policies))
    tool(TOOL_ACCESS, R.string.access_heading, R.string.access_entry_detail, true, canSeeAccess(m))
    tool(TOOL_HISTORY, R.string.history_heading, R.string.history_entry_detail, true, m.can(Permission.ViewHistory.id))
}

/** Home opens [orgId] next time it starts (a tapped notification about that organisation). */
fun openOnStart(context: Context, orgId: String) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(LAST_OPENED, orgId).apply()
}

private const val PREFS = "home"
// Only the organisation's id, so the app reopens it next time; nothing about its members.
private const val LAST_OPENED = "last_opened_org"

/**
 * While the app is on the screen (started, not in the background), says this person is online in [orgId], again every
 * [Presence.BEAT]; when it leaves the screen or is closed, says they have left, so "last seen" is that moment.
 */
@Composable
private fun KeepSayingOnline(orgId: String, email: String, source: PresenceSource = remember { PresenceSource() }) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(orgId, email, owner) {
        owner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            try {
                while (true) {
                    source.say(orgId, email, online = true)
                    kotlinx.coroutines.delay(Presence.BEAT)
                }
            } finally {
                // Left the screen: said even as this stops, so the moment is right.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { source.say(orgId, email, online = false) }
            }
        }
    }
}

/**
 * What may reach this person, for the notification choices (owner, 2026-12-26), as the helper server decides who hears:
 * from what they may do in each organisation of theirs, the groups they record, plan or chair meetings in, and their
 * classes in the one open ([m]). Classes are read only while the choices are open.
 */
@Composable
private fun rememberNotifyRoles(m: Membership, all: List<Membership>, email: String, groups: List<mv.mns.ngo.data.Group>,
                                isMember: Boolean, platformAdmin: Boolean): mv.mns.ngo.data.NotifyRules.Roles {
    val open = all.filter { it.status == Membership.Status.Open }.ifEmpty { listOf(m) }
    fun anyCan(p: mv.mns.ngo.data.Permission) = open.any { it.can(p.id) }
    val me = mv.mns.ngo.data.AccessEntry(email, true, m.owner, emptyList(), position = m.position)
    var classes by remember(m.orgId) { mutableStateOf<List<mv.mns.ngo.data.SchoolClass>>(emptyList()) }
    if (m.has(mv.mns.ngo.data.Feature.Classes)) {
        val source = remember { mv.mns.ngo.data.ClassesSource() }
        LaunchedEffect(m.orgId, groups.map { it.id }) {
            source.watchMine(m.orgId, email, m.position, groups.map { it.id }).collect { a -> a.getOrNull()?.let { classes = it } }
        }
    }
    val roles = classes.map { mv.mns.ngo.ui.classes.roleIn(it, m, me, groups) }
    val keeps = m.can(mv.mns.ngo.data.Permission.ManageClasses.id) && m.has(mv.mns.ngo.data.Feature.Classes)
    return mv.mns.ngo.data.NotifyRules.Roles(
        approvesMoney = anyCan(mv.mns.ngo.data.Permission.ApproveFinance),
        recordsOrAsksMoney = anyCan(mv.mns.ngo.data.Permission.RecordFinance) || anyCan(mv.mns.ngo.data.Permission.AskForMoney),
        recordsMeetings = anyCan(mv.mns.ngo.data.Permission.RecordMeetings) || groups.any { it.holds(it.chairs + it.planners + it.minuteTakers, me) },
        memberOrApprover = isMember || anyCan(mv.mns.ngo.data.Permission.EditPeople) || anyCan(mv.mns.ngo.data.Permission.ApproveMembers),
        platformAdmin = platformAdmin,
        tasksOn = open.any { it.has(mv.mns.ngo.data.Feature.Tasks) },
        inGroups = groups.isNotEmpty(),
        studies = roles.any { it == mv.mns.ngo.ui.classes.ClassRole.STUDENT },
        teachesOrKeeps = keeps || roles.any { it == mv.mns.ngo.ui.classes.ClassRole.MANAGER || it == mv.mns.ngo.ui.classes.ClassRole.TEACHER },
        marksOrKeeps = keeps || roles.any { it == mv.mns.ngo.ui.classes.ClassRole.MANAGER || it == mv.mns.ngo.ui.classes.ClassRole.TEACHER ||
            it == mv.mns.ngo.ui.classes.ClassRole.MARKER })
}
