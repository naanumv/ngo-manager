package mv.mns.ngo.ui.members

import mv.mns.ngo.ui.shownChoice
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.ImportResult
import mv.mns.ngo.data.ActivitiesSource
import mv.mns.ngo.data.ChangeRequest
import mv.mns.ngo.data.SelfServiceSource
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ApplicationView
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.MemberFilter
import mv.mns.ngo.data.OfficeHoldersSource
import androidx.compose.ui.platform.LocalContext
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.access.AccessArea
import androidx.compose.ui.res.stringResource

/** Where the person is inside Members. */
private sealed interface Place {
    data object List : Place
    data object CheckMember : Place
    data class Details(val person: Person) : Place
    data class Edit(val person: Person?) : Place
    data object SetUp : Place
    data object CardDesign : Place
    data class Field(val field: FormField?) : Place
    data object Import : Place
    data object Requests : Place
    /** New members waiting for approval: the list, one in full, and approving it through the member form. */
    data object Applications : Place
    data class Application(val id: String) : Place
    data class Approve(val id: String) : Place
    /** A connection (a website form) set up, or a new one (null). */
    data class ConnectionSetUp(val connection: mv.mns.ngo.data.Connection?) : Place
    /** Which member question each of a connection's fields fills. */
    data class Match(val connection: mv.mns.ngo.data.Connection) : Place
    /** Giving or changing a member's app access (People with access, opened from their page). */
    data class Access(val person: Person, val email: String) : Place
    /** A private chat with this member, opened from their page; Back returns to it. */
    data class Chat(val person: Person, val email: String, val name: String) : Place
    data object Filter : Place
    data object Export : Place
    /** Finding people by a skill they listed. */
    data object Skills : Place
    data object GiveAccess : Place
    data object SetAnswer : Place
    /** Keeping the list's filter as a group that fills itself from answers. */
    data object KeepFilter : Place
    /** A member's service record and reference letters, with what their page already loaded. */
    data class Service(val person: Person, val registeredOn: String?, val activities: kotlin.collections.List<Activity>) : Place
}

/** A member about to be added who may already be in a group: who they may be, and how adding goes on. */
private class SameCheck(val name: String, val matches: kotlin.collections.List<mv.mns.ngo.data.GroupMatch>, val memberId: String, val success: Int,
                        val add: suspend () -> ActionResult, val after: () -> Unit)

/**
 * The members register: the list, a member's details, adding and changing members, and setting up
 * the form. Loads the form and the list together; each save is said aloud and leads back to where
 * the person came from, with focus on what they worked on.
 */
@Composable
fun MembersArea(
    source: PeopleSource,
    membership: Membership,
    actor: Actor,
    onBack: () -> Unit,
    activitiesSource: ActivitiesSource = ActivitiesSource(),
    financeSource: mv.mns.ngo.data.FinanceSource = mv.mns.ngo.data.FinanceSource(),
    self: SelfServiceSource = SelfServiceSource(),
    skillsSource: mv.mns.ngo.data.SkillsSource = mv.mns.ngo.data.SkillsSource(),
    photosSource: mv.mns.ngo.data.PhotosSource = mv.mns.ngo.data.PhotosSource(),
    /** Opened from "Waiting for you" on Home: straight at the changes to approve; Back returns Home. */
    startAtRequests: Boolean = false,
    /** Opened at one member's page (from their access entry); Back returns there. */
    startAt: Person? = null,
    /** Opened from People with access: the member's app access is said, but not opened again from here. */
    fromAccess: Boolean = false,
    access: AccessSource = AccessSource(),
    /** Opened from People at the new members waiting for approval ([START_APPLICATIONS]): back from it returns there. */
    startWith: String? = null,
    holdersSource: OfficeHoldersSource = OfficeHoldersSource(),
    /**
     * Opens a member just added side by side with someone of another group who may be them, in People (owner,
     * 2026-12-03); null where that cannot be opened: then a new member is not looked for in other groups.
     */
    onSamePerson: ((member: String, other: String) -> Unit)? = null,
    /** Opened in People with Members shown: People's choice of group, on the list (see [MembersListScreen]). */
    groupChoice: mv.mns.ngo.ui.ClassicRow.Choice? = null
) {
    // Messaging someone from their page, the same wherever this area is opened from ([mv.mns.ngo.ui.messages.PersonChat]).
    val personChat = mv.mns.ngo.ui.messages.LocalPersonChat.current
    var waiting by remember { mutableStateOf<List<ChangeRequest>>(emptyList()) }
    val waitingCount = waiting.size
    var formReady by remember { mutableStateOf(false) }
    var requests by remember { mutableStateOf<List<Triple<ChangeRequest, Person, Map<String, Any>>>?>(null) }
    val canSeeActivities = membership.can(Permission.ViewActivities.id) || membership.can(Permission.EditActivities.id)
    var memberActivities by remember { mutableStateOf<List<Activity>?>(null) }
    // Money paid to or received from the member open, for those who see finance (null: not shown).
    val canSeeFinance = membership.can(Permission.ViewFinance.id)
    var memberMoney by remember { mutableStateOf<List<mv.mns.ngo.data.FinanceEntry>?>(null) }
    var financeSettings by remember { mutableStateOf<mv.mns.ngo.data.FinanceSettings?>(null) }
    val canEdit = membership.can(Permission.EditPeople.id)
    val canSeeDetails = canEdit || membership.can(Permission.ViewPeople.id)
    val canSetUp = membership.can(Permission.SetUpMembers.id)
    val canDelete = membership.can(Permission.DeletePeople.id)
    val orgId = membership.orgId
    // New members waiting for approval (owner, 2026-12-02): those who approve see them with the changes to approve;
    // whoever asked sees their own still waiting.
    val canApprove = membership.can(Permission.ApproveMembers.id)
    val applicationsSource = remember { mv.mns.ngo.data.ApplicationsSource() }
    var applications by remember { mutableStateOf<List<mv.mns.ngo.data.Application>>(emptyList()) }
    var myApplications by remember { mutableStateOf<List<mv.mns.ngo.data.Application>>(emptyList()) }
    LaunchedEffect(orgId, canApprove) { if (canApprove) applicationsSource.watchWaiting(orgId).collect { a -> a.getOrNull()?.let { applications = it } } }
    // Groups by answers, kept from the list's filter by those who set up members (shown in People).
    val answerGroupsSource = remember { mv.mns.ngo.data.AnswerGroupsSource() }
    var answerGroups by remember { mutableStateOf<List<mv.mns.ngo.data.AnswerGroup>>(emptyList()) }
    LaunchedEffect(orgId, canSetUp) { if (canSetUp) answerGroupsSource.watch(orgId).collect { a -> a.getOrNull()?.let { answerGroups = it } } }
    // The one last opened, so focus returns to it in the list.
    var lastApplication by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(orgId, canEdit) { if (canEdit && !canApprove) applicationsSource.watchMine(orgId, actor.email).collect { a -> a.getOrNull()?.let { myApplications = it } } }
    // Connections (a website form): set up by those who manage the organisation, matched by those who set up members.
    val canConnect = membership.can(Permission.ManageOrganisation.id)
    val connectionsSource = remember { mv.mns.ngo.data.ConnectionsSource() }
    var connections by remember { mutableStateOf<List<mv.mns.ngo.data.Connection>>(emptyList()) }
    LaunchedEffect(orgId, canApprove, canSetUp, canConnect) {
        if (canApprove || canSetUp || canConnect || canEdit) connectionsSource.watchAll(orgId).collect { a -> a.getOrNull()?.let { connections = it } }
    }
    // Opening Members asks each website form for anything new (the helper asks at most once a minute), so those who
    // approve find applications here without waiting for the schedule.
    val connectionIds = connections.filter { it.on && it.keySet }.map { it.id }
    LaunchedEffect(orgId, connectionIds) { if (canApprove) connectionIds.forEach { connectionsSource.checkNow(orgId, it) } }

    var form by remember { mutableStateOf(MemberForm.starter) }
    var state by remember { mutableStateOf<MembersList>(MembersList.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    var place by remember {
        mutableStateOf<Place>(when {
            startAt != null -> Place.Details(startAt)
            startAtRequests && membership.can(Permission.EditPeople.id) -> Place.Requests
            startWith == START_APPLICATIONS && canApprove -> Place.Applications
            else -> Place.List
        })
    }
    // App access on a member's page: for people who may see member details and see or manage access.
    val canSeeAccess = canSeeDetails && (membership.can(Permission.ViewAccess.id) || membership.can(Permission.ManageAccess.id))
    val canManageAccess = canSeeAccess && membership.can(Permission.ManageAccess.id) && !fromAccess
    var accessList by remember { mutableStateOf<List<AccessEntry>?>(null) }
    var links by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var details by remember { mutableStateOf<DetailsState>(DetailsState.Loading) }
    var detailsReload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var focusField by remember { mutableStateOf<String?>(null) }
    var importResult by remember { mutableStateOf<ImportResult?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Which members the list shows (Current members by default, owner 2026-10-25); kept while in Members.
    var listFilter by remember { mutableStateOf(MemberFilter()) }
    // Members' private answers, watched live only while a filter or an export needs answers kept outside the list.
    var privateAnswers by remember { mutableStateOf<Map<String, Map<String, Any>>?>(null) }
    val exporter = rememberExporter()

    // Live (data/Live.kt): the form, the register and the changes waiting are watched, so what
    // anyone saves shows here at once. Try again ([reload]) watches afresh.
    LaunchedEffect(reload) { source.watchForm(orgId).collect { answer -> answer.getOrNull()?.let { form = it; formReady = true } } }
    // Who holds a position, so the list says a member by their position (President) before their category.
    var officeHolders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(reload) { holdersSource.watch(orgId).collect { answer -> answer.getOrNull()?.let { officeHolders = it } } }
    LaunchedEffect(reload) {
        source.watchList(orgId).collect { answer ->
            state = answer.fold(
                onSuccess = { MembersList.Loaded(it) },
                onFailure = { MembersList.Problem(messageForDatabaseError(it)) }
            )
            val list = answer.getOrNull() ?: return@collect
            // A member open on screen shows what was just saved, by anyone; one removed by someone
            // else is left, with a word why (not while this person's own removal is under way).
            (place as? Place.Details)?.let { open ->
                val now = list.firstOrNull { it.id == open.person.id }
                if (now != null) place = Place.Details(now)
                else if (!busy) { place = Place.List; notice = Notice(R.string.removed_elsewhere, isError = false) }
            }
        }
    }
    val listNow = (state as? MembersList.Loaded)?.list
    val needAnswers = canSeeDetails && (place == Place.Export || place == Place.Filter || place == Place.SetAnswer || listFilter.needsDetails(form))
    // Restarted only when who is listed changes (not when an answer does: the listeners bring that).
    val listIds = remember(listNow) { listNow?.map { it.id } }
    LaunchedEffect(needAnswers, listIds) {
        if (needAnswers && listIds != null) source.watchAnswers(orgId, listIds).collect { a -> a.getOrNull()?.let { privateAnswers = it } }
    }
    // Every member with all their answers, as both parts are now.
    val answers = remember(listNow, privateAnswers) { privateAnswers?.let { p -> listNow.orEmpty().map { it to (it.listValues + p[it.id].orEmpty()) } } }
    val answersById = remember(answers) { answers?.associate { it.first.id to it.second } }
    val today = remember { Conditions.today() }
    // Members' answers as far as this person may see them: all of them, or the list part only.
    fun answersOf(person: Person): Map<String, Any>? =
        if (!canSeeDetails) person.listValues else answersById?.get(person.id) ?: person.listValues.takeIf { !listFilter.needsDetails(form) }
    // Who the list's filter shows, worked out once each time the list, the answers or the filter change.
    val shownIds = remember(listNow, answersById, listFilter, form, canSeeDetails) {
        listNow?.filter { p -> answersOf(p)?.let { listFilter.matches(form, p, it, today) } ?: false }?.map { it.id }?.toSet()
    }
    fun choicesFor(field: FormField): List<Pair<String, String>> = when (field.type) {
        FieldType.Country -> (answers?.map { it.second } ?: listNow.orEmpty().map { it.listValues })
            .mapNotNull { it[field.id] as? String }.distinct().map { it to mv.mns.ngo.ui.Countries.name(it) }.sortedBy { it.second }
        else -> (field.choices + field.choiceGroups.values.flatten()).distinct().map { it to field.shownChoice(it) }
    }
    // How activities are shown in lists (Set up activities), for the member's activities.
    var activitySettings by remember { mutableStateOf(mv.mns.ngo.data.ActivitySettings()) }
    LaunchedEffect(reload) { if (canSeeActivities) activitiesSource.watchSettings(orgId).collect { a -> a.getOrNull()?.let { activitySettings = it } } }
    LaunchedEffect(reload) { if (canSeeAccess) access.watchList(orgId).collect { answer -> answer.getOrNull()?.let { accessList = it } } }
    LaunchedEffect(reload) { if (canSeeAccess) source.watchLinks(orgId).collect { answer -> answer.getOrNull()?.let { links = it } } }
    LaunchedEffect(reload) { if (canEdit) self.watchWaiting(orgId).collect { answer -> answer.getOrNull()?.let { waiting = it } } }
    val loaded = state is MembersList.Loaded
    // Members saved before members could see their own details get linked once.
    LaunchedEffect(formReady, loaded) {
        val list = (state as? MembersList.Loaded)?.list
        if (formReady && list != null && membership.can(Permission.ManageOrganisation.id)) source.linkExistingOnce(orgId, form, list, actor)
    }
    val atRequests = place == Place.Requests
    // Each request with the member's answers as they are now, live.
    LaunchedEffect(atRequests, waiting, loaded) {
        if (!atRequests || !loaded) return@LaunchedEffect
        source.watchAnswers(orgId, waiting.map { it.member }).collect { a ->
            val list = (state as? MembersList.Loaded)?.list.orEmpty()
            a.getOrNull()?.let { now ->
                requests = waiting.mapNotNull { request ->
                    val person = list.firstOrNull { it.id == request.member } ?: return@mapNotNull null
                    Triple(request, person, person.listValues + now[request.member].orEmpty())
                }
            }
        }
    }

    val shown = place
    // The open member's photo, where the organisation has photos (seen by whoever sees the list).
    var memberPhoto by remember { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect((shown as? Place.Details)?.person?.id, form.photos) {
        memberPhoto = null
        val id = (shown as? Place.Details)?.person?.id ?: return@LaunchedEffect
        if (form.photos) photosSource.watch(orgId, id).collect { answer -> memberPhoto = answer.getOrNull() }
    }
    LaunchedEffect((shown as? Place.Details)?.person?.id, detailsReload) {
        val id = (shown as? Place.Details)?.person?.id ?: return@LaunchedEffect
        memberActivities = null
        memberMoney = null
        details = if (!canSeeDetails) DetailsState.NotAllowed else DetailsState.Loading
        coroutineScope {
            if (canSeeActivities) launch { activitiesSource.watchForMember(orgId, id).collect { memberActivities = it.getOrNull() } }
            if (canSeeFinance) {
                launch { financeSource.watchForMember(orgId, id).collect { memberMoney = it.getOrNull() } }
                launch { financeSource.watchSettings(orgId).collect { answer -> answer.getOrNull()?.let { financeSettings = it } } }
            }
            if (canSeeDetails) launch {
                source.watchDetails(orgId, id).collect { answer ->
                    details = answer.fold(
                        onSuccess = { DetailsState.Loaded(it) },
                        onFailure = { DetailsState.Problem(messageForDatabaseError(it)) }
                    )
                }
            }
        }
    }
    // The private answers with the member's list answers, both as they are now.
    fun withListPart(person: Person?, state: DetailsState): DetailsState =
        if (person != null && state is DetailsState.Loaded) DetailsState.Loaded(state.details.copy(values = person.listValues + state.details.values)) else state

    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(result.message, args = result.args, field = result.field)
            }
            busy = false
        }
    }

    // A new member is looked for in every group first (owner, 2026-12-03): the same answer to a question with the
    // duplicate check, or a name written alike. Found: asked over the form, which keeps what was typed.
    val peopleRoles = mv.mns.ngo.ui.people.rememberPeopleRoles(membership)
    var sameIn by remember { mutableStateOf<SameCheck?>(null) }
    fun addChecked(name: String, answers: Map<String, Any?>, memberId: String, success: Int, add: suspend () -> ActionResult, after: () -> Unit) {
        if (onSamePerson == null) { run(success, add, after); return }
        busy = true
        notice = null
        scope.launch {
            val found = mv.mns.ngo.data.SamePerson.find(orgId, membership, peopleRoles, form, name, answers)
            busy = false
            if (found.isEmpty()) run(success, add, after) else sameIn = SameCheck(name, found, memberId, success, add, after)
        }
    }
    @Composable
    fun SameInGroupsAsked() {
        val check = sameIn ?: return
        SameInGroupsDialog(check.name, check.matches, busy,
            onCheck = { m -> run(check.success, check.add) { sameIn = null; check.after(); onSamePerson?.invoke(check.memberId, m.id) } },
            onDifferent = {
                run(check.success, {
                    val added = check.add()
                    // Names written alike are not offered again as one person in People; nothing to undo if this fails.
                    if (added == ActionResult.Done) check.matches.filter { it.question == null }.forEach { m ->
                        mv.mns.ngo.data.PeopleJoin().sayApart(orgId, mv.mns.ngo.data.EveryoneEntry(check.memberId, null, emptyList()),
                            mv.mns.ngo.data.EveryoneEntry(m.id, null, emptyList()), actor)
                    }
                    added
                }) { sameIn = null; check.after() }
            },
            onBack = { sameIn = null })
    }

    // Opened from People at one tool (adding, setting up): its way back is People, never a second list.
    fun go(to: Place) { notice = null; if (to == Place.List && startWith == START_APPLICATIONS) onBack() else place = to }

    /** An application as matched now, through its connection when it came from a website form. */
    fun applicationView(a: mv.mns.ngo.data.Application) = ApplicationView.of(a, connections.firstOrNull { it.id == a.connection }, form)

    when (shown) {
        Place.List -> {
            BackHandler(onBack = onBack)
            MembersListScreen(
                form = form, state = state, canEdit = canEdit, canSetUp = canSetUp, notice = notice, returnTo = returnTo,
                onAdd = { go(Place.Edit(null)) },
                // While new members need approval, only those who approve them import (the database refuses others).
                onImport = if (canEdit && form.importOn && (!form.approval || canApprove)) ({ importResult = null; go(Place.Import) }) else null,
                // Member data leaving the app: for people who may add and change members (owner, 2026-10-25).
                onExport = if (canEdit) ({ exporter.notice = null; go(Place.Export) }) else null,
                onSkills = if (canSeeDetails) ({ go(Place.Skills) }) else null,
                onCheck = if (state is MembersList.Loaded) ({ go(Place.CheckMember) }) else null,
                onRequests = if (canEdit && waitingCount > 0) ({ requests = null; go(Place.Requests) }) else null,
                waitingCount = waitingCount,
                onApplications = if (canApprove && applications.isNotEmpty()) ({ go(Place.Applications) }) else null,
                applicationsCount = applications.size,
                mineWaiting = myApplications.size,
                onOpen = { returnTo = it.id; go(Place.Details(it)) },
                onSetUp = { focusField = null; go(Place.SetUp) },
                onReload = { state = MembersList.Loading; reload++ },
                onBack = onBack,
                filterLine = listNow?.let { list ->
                    stringResource(R.string.filter_showing, filterSummary(listFilter, form), shownIds?.size ?: list.size)
                },
                onFilter = { go(Place.Filter) },
                matches = { p -> shownIds?.contains(p.id) ?: false },
                onGiveAccess = if (canManageAccess) ({ go(Place.GiveAccess) }) else null,
                onSetAnswer = if (canEdit) ({ importResult = null; go(Place.SetAnswer) }) else null,
                positions = officeHolders,
                onKeepFilter = if (canSetUp && listFilter.conditions.isNotEmpty()) ({ go(Place.KeepFilter) }) else null,
                groupChoice = groupChoice
            )
        }
        Place.KeepFilter -> {
            val back = { returnTo = "keep-filter"; go(Place.List) }
            BackHandler(enabled = !busy, onBack = back)
            KeepAnswerGroupScreen(stringResource(R.string.members_heading), filterSummary(listFilter, form), busy, notice,
                onKeep = { name ->
                    // The same name again over members changes that group's rule; otherwise it is a new one.
                    val same = answerGroups.firstOrNull { it.base == mv.mns.ngo.data.Everyone.MEMBERS && it.name.trim().equals(name.trim(), ignoreCase = true) }
                    mv.mns.ngo.data.AnswerGroup.nameProblem(name, answerGroups.filter { it.id != same?.id }, emptyList(), null)
                        ?.let { notice = Notice(it) }
                        ?: run(R.string.people_kept_filter, {
                            answerGroupsSource.keep(orgId, answerGroups, mv.mns.ngo.data.AnswerGroup(same?.id ?: mv.mns.ngo.data.AnswerGroup.newId(),
                                name.trim(), mv.mns.ngo.data.Everyone.MEMBERS, listFilter), actor)
                        }) { returnTo = "keep-filter"; place = Place.List }
                },
                onCancel = back)
        }
        Place.SetAnswer -> {
            SetAnswerScreen(
                form = form,
                members = answers?.filter { shownIds?.contains(it.first.id) == true },
                busy = busy,
                result = importResult,
                onApply = { updates ->
                    busy = true
                    importResult = null
                    scope.launch {
                        importResult = source.applyUpdates(orgId, form, updates, listNow.orEmpty(), actor)
                        busy = false
                    }
                },
                onBack = { go(Place.List) }
            )
        }
        Place.GiveAccess -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            // The members the list shows, their emails (from their records), and who already has access.
            val shownMembers = listNow.orEmpty().filter { shownIds?.contains(it.id) == true }
            val ids = shownMembers.map { it.id }.toSet()
            val emails = links.filterValues { it in ids }
            val withEmail = emails.values.toSet().size
            val haveAccess = accessList.orEmpty().map { it.email }.toSet()
            // One email per member: the first in the record (members rarely have several).
            val firstEmails = emails.entries.groupBy { it.value }.mapValues { (_, e) -> e.map { it.key }.sorted() }
            val already = firstEmails.count { (_, list) -> list.any { it in haveAccess } }
            GiveAccessScreen(shownMembers.size, withEmail, already, busy, notice,
                onGive = {
                    val toAdd = firstEmails.values.filter { list -> list.none { it in haveAccess } }.map { it.first() }
                    run(R.string.access_many_done, { access.addMany(orgId, toAdd, haveAccess, actor) }) {}
                },
                onBack = { go(Place.List) })
        }
        Place.Filter -> {
            val fields = if (canSeeDetails) form.inUse else form.listFields
            MemberFilterPage(
                stringResource(R.string.filter_heading), form, fields, listFilter,
                count = { f ->
                    val list = listNow ?: return@MemberFilterPage null
                    if (canSeeDetails && f.needsDetails(form) && answers == null) null
                    else list.count { p -> f.matches(form, p, (if (canSeeDetails) answersById?.get(p.id) else null) ?: p.listValues, today) }
                },
                choicesFor = ::choicesFor,
                onDone = { listFilter = it; go(Place.List) },
                onCancel = { go(Place.List) }
            )
        }
        Place.CheckMember -> {
            CheckMemberPage(membership.name.orEmpty(), (state as? MembersList.Loaded)?.list.orEmpty(), form,
                onBack = { returnTo = "check"; go(Place.List) })
        }
        Place.Skills -> {
            SkillSearchArea(membership.orgId, actor, skillsSource, onBack = { returnTo = "skills"; go(Place.List) },
                onOpenPerson = { id -> (state as? MembersList.Loaded)?.list?.firstOrNull { it.id == id }?.let { returnTo = it.id; go(Place.Details(it)) } },
                canOpenToAll = canSetUp)
        }
        Place.Export -> {
            val nameForFile = context.getString(R.string.export_file_name, membership.name ?: "members")
            ExportScreen(
                form = form,
                everyone = answers,
                listFilter = listFilter,
                start = remember { exporter.start(orgId) },
                quick = remember(exporter.notice) { exporter.quick(orgId) },
                busy = busy,
                notice = exporter.notice,
                choicesFor = ::choicesFor,
                onExport = { choice, rows, share ->
                    scope.launch { source.recordExport(orgId, actor, rows.size - 1, rows.first()) }
                    exporter.export(orgId, choice, rows, share, nameForFile, membership.name ?: "Members")
                },
                onSaveQuick = { name, choice -> exporter.saveQuick(orgId, name, choice) },
                onBack = { go(Place.List) }
            )
        }
        is Place.Details -> {
            val leave = { if (startAt != null) onBack() else go(Place.List) }
            BackHandler(onBack = leave)
            // Their answers to People's questions asked of members (kept once per person), sensitive ones for those who may.
            val peopleQuestions = remember { mv.mns.ngo.data.PeopleQuestionsSource() }
            var peopleForm by remember { mutableStateOf(MemberForm(emptyList())) }
            var shared by remember(shown.person.id) { mutableStateOf<Map<String, Any>>(emptyMap()) }
            var sharedSensitive by remember(shown.person.id) { mutableStateOf<Map<String, Any>>(emptyMap()) }
            val seesSensitive = membership.can(Permission.SensitivePeople.id)
            LaunchedEffect(Unit) { peopleQuestions.watchForm(orgId).collect { a -> a.getOrNull()?.let { peopleForm = it } } }
            LaunchedEffect(shown.person.id, canSeeDetails) {
                if (canSeeDetails) peopleQuestions.watch(orgId, shown.person.id).collect { a -> shared = a.getOrNull()?.values.orEmpty() }
            }
            LaunchedEffect(shown.person.id, seesSensitive) {
                if (seesSensitive) peopleQuestions.watchSensitive(orgId, shown.person.id).collect { a -> sharedSensitive = a.getOrNull()?.first.orEmpty() }
            }
            val sharedAsked = mv.mns.ngo.data.PeopleAnswers.askedFor(peopleForm, listOf(mv.mns.ngo.data.Everyone.MEMBERS))
                .filter { !it.sensitive || seesSensitive }
            val emails = links.filterValues { it == shown.person.id }.keys.sorted()
            val entry = accessList?.firstOrNull { it.email in emails }
            val appAccess = if (!canSeeAccess || accessList == null) null else AppAccess(
                email = entry?.email ?: emails.firstOrNull(),
                entry = entry,
                onOpen = if (canManageAccess) (entry?.email ?: emails.firstOrNull())?.let { email -> { go(Place.Access(shown.person, email)) } } else null,
                positionName = officeHolders[shown.person.id]
            )
            MemberDetailsScreen(
                form = form, person = shown.person, details = withListPart(shown.person, details), canEdit = canEdit, notice = notice,
                onEdit = { go(Place.Edit(shown.person)) },
                onReload = { detailsReload++ },
                onBack = leave,
                onDelete = if (canDelete) ({
                    run(R.string.member_deleted, { source.delete(orgId, shown.person, actor) }) {
                        returnTo = null
                        if (startAt != null) onBack() else place = Place.List
                    }
                }) else null,
                busy = busy,
                activities = memberActivities,
                activitySettings = activitySettings,
                money = financeSettings?.let { fs -> memberMoney?.map { e -> e.id to mv.mns.ngo.ui.finance.entryForMember(e, fs, shown.person) } },
                moneySummary = financeSettings?.let { fs -> memberMoney?.let { mv.mns.ngo.ui.finance.moneySummary(it, fs) } },
                // Their attendance in the groups whose whole attendance this person sees (owner, 2026-11-11); none: not shown.
                attendance = if (!membership.has(mv.mns.ngo.data.Feature.Meetings)) null
                    else mv.mns.ngo.ui.meetings.rememberAttendance(membership, actor.email, shown.person.name, null, shown.person.id, shown.person,
                        leadingOnly = true)?.takeIf { it.isNotEmpty() },
                appAccess = appAccess,
                peopleAnswers = if (canSeeDetails && sharedAsked.isNotEmpty()) Triple(peopleForm, sharedAsked, shared + sharedSensitive) else null,
                backText = if (fromAccess) stringResource(R.string.back_to_people) else null,
                photo = memberPhoto,
                onMessage = (personChat?.offer(listOf(shown.person.id)) as? mv.mns.ngo.ui.messages.ChatReach.Offer.Write)
                    ?.let { w -> { go(Place.Chat(shown.person, w.email, w.name)) } },
                messageNote = mv.mns.ngo.ui.messages.offerNote(personChat?.offer(listOf(shown.person.id)), shown.person.name),
                onService = if (canSeeDetails) ({
                    // When they joined: the built-in date, else when the register first had them (the first "joined",
                    // "imported" or "entered" in their membership history).
                    val first = (details as? DetailsState.Loaded)?.details?.history
                        ?.filter { it.change in setOf("joined", "imported", "entered") }?.mapNotNull { it.at }?.minOrNull()
                    val registeredOn = shown.person.joinedOn.ifEmpty { null }
                        ?: first?.let { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(it) }
                    go(Place.Service(shown.person, registeredOn, memberActivities.orEmpty()))
                }) else null
            )
        }
        is Place.Service -> {
            ServiceArea(membership, actor, shown.person, shown.registeredOn, shown.activities, onBack = { go(Place.Details(shown.person)) })
        }
        is Place.Chat -> {
            val open = personChat?.open ?: return
            open(shown.email, shown.name) { go(Place.Details(shown.person)) }
        }
        is Place.Access -> {
            AccessArea(access, membership, actor, onBack = { go(Place.Details(shown.person)) }, people = source,
                startEmail = shown.email, backText = stringResource(R.string.back_to_member, shown.person.name))
        }
        is Place.Edit -> {
            val back = { if (shown.person == null) go(Place.List) else go(Place.Details(shown.person)) }
            BackHandler(enabled = !busy, onBack = back)
            val everyone = (state as? MembersList.Loaded)?.list.orEmpty()
            // The answers as they are now, and as they were when changing began (kept for
            // saving, so what is being typed is never replaced by someone else's change).
            val stored = shown.person?.let { p -> everyone.firstOrNull { it.id == p.id } ?: p }
            val answersNow = (withListPart(stored, details) as? DetailsState.Loaded)?.details?.values ?: stored?.listValues.orEmpty()
            var atStart by remember(shown) { mutableStateOf<Map<String, Any>?>(null) }
            if (atStart == null && (shown.person == null || details is DetailsState.Loaded || !canSeeDetails)) atStart = answersNow
            val beforeAnswers = atStart ?: answersNow
            // The built-in dates: a new member joins today unless changed; leaving is today when first marked as former.
            val today = mv.mns.ngo.data.Conditions.today()
            var joinedOn by remember(shown) { mutableStateOf(shown.person?.joinedOn ?: today) }
            var names by remember(shown) { mutableStateOf(shown.person?.names.orEmpty()) }
            var leftOn by remember(shown) { mutableStateOf(shown.person?.leftOn?.ifEmpty { null } ?: today) }
            MemberEditScreen(
                form = form,
                existing = shown.person,
                existingValues = beforeAnswers,
                busy = busy,
                notice = notice,
                // The member as saved now, once their details are read: the form follows it live (LiveForm).
                storedNow = stored?.takeIf { atStart != null }?.let { it to answersNow },
                otherNames = if (form.nameCheck) everyone.filter { it.id != shown.person?.id }.map { it.name } else emptyList(),
                onSave = { name, current, answers, leftReason ->
                    // New members need approval and this person does not approve them: sent as an application.
                    if (shown.person == null && form.approval && !canApprove) run(R.string.applications_sent, {
                        applicationsSource.send(orgId, name, source.storedAnswers(form, answers), joinedOn, actor)
                    }) { place = Place.List }
                    else if (shown.person == null) {
                        val newId = source.newId(orgId)
                        addChecked(name, answers, newId, R.string.member_added,
                            { source.save(orgId, form, null, beforeAnswers, name, current, answers, everyone, actor, leftReason,
                                joinedOn = joinedOn, leftOn = if (current) "" else leftOn, newId = newId, names = names) }) { place = Place.List }
                    }
                    else run(
                        R.string.access_saved,
                        { source.save(orgId, form, shown.person, beforeAnswers, name, current, answers, everyone, actor, leftReason,
                            joinedOn = joinedOn, leftOn = if (current) "" else leftOn, names = names) }
                    ) {
                        place = Place.Details(shown.person.copy(name = name.trim(), current = current, leftReason = leftReason.takeIf { !current },
                            joinedOn = joinedOn, leftOn = if (current) "" else leftOn, names = mv.mns.ngo.data.OtherNames.write(names)))
                    }
                },
                onCancel = back,
                joinedOn = joinedOn, leftOn = leftOn,
                onDates = { j, l -> joinedOn = j; leftOn = l },
                names = names, onNames = { names = it }
            )
            SameInGroupsAsked()
        }
        Place.CardDesign -> {
            MemberCardDesignPage(membership.name.orEmpty(), form, mv.mns.ngo.ui.documents.rememberOrgLook(orgId), busy, notice,
                onSave = { card ->
                    val after = form.copy(card = card)
                    run(R.string.member_card_saved, { source.saveForm(orgId, form, after, actor) }) { form = after; go(Place.SetUp) }
                },
                onBack = { go(Place.SetUp) })
        }
        Place.SetUp -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            MembersSetupScreen(
                form = form, busy = busy, notice = notice, focusField = focusField,
                onField = { go(Place.Field(it)) },
                onMove = { field, by ->
                    focusField = field.id
                    val after = form.move(field.id, by)
                    run(R.string.setup_moved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onSortBy = { sortBy ->
                    val after = form.copy(sortBy = sortBy)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onImportOn = { on ->
                    val after = form.copy(importOn = on)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                connections = connections,
                canConnect = canConnect,
                onConnection = { go(Place.ConnectionSetUp(it)) },
                onMatch = { go(Place.Match(it)) },
                onApproval = { on ->
                    val after = form.copy(approval = on)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onPhotos = { on ->
                    val after = form.copy(photos = on)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onPhotoApproval = { on ->
                    val after = form.copy(photoApproval = on)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onPhotoRules = { rules ->
                    val after = form.copy(photoRules = rules)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onReasons = { reasons ->
                    val after = form.copy(leaveReasons = reasons)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onNameCheck = { on ->
                    val after = form.copy(nameCheck = on)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onBack = { go(Place.List) },
                onCreateCategories = { names ->
                    val field = FormField(FormField.newId(), context.getString(R.string.categories_field_label), FieldType.Choice,
                        inList = true, choices = names)
                    val after = form.withField(field).copy(categoryField = field.id)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onCardDesign = { go(Place.CardDesign) },
                onCategoryField = { id ->
                    val after = form.copy(categoryField = id)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onListOrder = { order ->
                    val after = form.copy(listOrder = order)
                    run(R.string.setup_moved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onNumberField = { number ->
                    val after = form.copy(numberField = number)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                }
            )
        }
        Place.Import -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            ImportScreen(
                form = form,
                everyone = (state as? MembersList.Loaded)?.list.orEmpty(),
                busy = busy,
                result = importResult,
                onImport = { rows ->
                    busy = true
                    importResult = null
                    scope.launch {
                        importResult = source.importMembers(orgId, form, rows, (state as? MembersList.Loaded)?.list.orEmpty(), actor)
                        busy = false
                    }
                },
                onCheckRegister = { found ->
                    source.checkAgainstRegister(orgId, form, found, (state as? MembersList.Loaded)?.list.orEmpty())
                },
                onBack = { go(Place.List) },
                loadAnswers = { source.everyoneWithAnswers(orgId, (state as? MembersList.Loaded)?.list.orEmpty()) },
                onUpdate = { updates ->
                    busy = true
                    importResult = null
                    scope.launch {
                        importResult = source.applyUpdates(orgId, form, updates, (state as? MembersList.Loaded)?.list.orEmpty(), actor)
                        busy = false
                    }
                }
            )
        }
        Place.Applications -> {
            val back = { if (startWith == START_APPLICATIONS) onBack() else go(Place.List) }
            BackHandler(enabled = !busy, onBack = back)
            mv.mns.ngo.ui.SeenHere(mv.mns.ngo.Notifications.applicationsTopic(orgId))
            ApplicationsScreen(applications.map { it to applicationView(it) }, notice, returnTo = lastApplication,
                onOpen = { a -> lastApplication = a.id; go(Place.Application(a.id)) }, onBack = back)
        }
        is Place.Application -> {
            val back = { go(Place.Applications) }
            BackHandler(enabled = !busy, onBack = back)
            val a = applications.firstOrNull { it.id == shown.id }
            if (a == null) {
                // Decided meanwhile (here or by someone else): back to the list.
                LaunchedEffect(applications) { if (!busy) place = Place.Applications }
            } else {
                val view = applicationView(a)
                ApplicationScreen(form, a, view, ApplicationView.maybeMembers(view, form, (state as? MembersList.Loaded)?.list.orEmpty()),
                    busy, notice,
                    onApprove = { go(Place.Approve(a.id)) },
                    onReject = { reason -> run(R.string.applications_rejected, { applicationsSource.reject(orgId, a, reason, actor) }) { place = Place.Applications } },
                    onBack = back)
            }
        }
        is Place.Approve -> {
            val back = { go(Place.Application(shown.id)) }
            BackHandler(enabled = !busy, onBack = back)
            val a = applications.firstOrNull { it.id == shown.id }
            if (a == null) LaunchedEffect(applications) { if (!busy) place = Place.Applications }
            else {
                val view = applicationView(a)
                val everyone = (state as? MembersList.Loaded)?.list.orEmpty()
                // Joined when they asked (the form's date), changeable here like any new member's.
                var joinedOn by remember(shown) { mutableStateOf(a.joinedOn.ifEmpty { a.receivedOn.ifEmpty { mv.mns.ngo.data.Conditions.today() } }) }
                MemberEditScreen(
                    form = form, existing = null, existingValues = view.values, busy = busy, notice = notice,
                    otherNames = if (form.nameCheck) everyone.map { it.name } else emptyList(),
                    onSave = { name, _, answers, _ ->
                        // An approved application keeps its id as the member's.
                        addChecked(name, answers, a.id, R.string.applications_approved, {
                            applicationsSource.approve(orgId, a, source, form, everyone, actor, name = name, values = answers, joinedOn = joinedOn)
                        }) { place = Place.Applications }
                    },
                    onCancel = back,
                    startName = view.name,
                    title = stringResource(R.string.applications_approve_heading, view.name.ifBlank { stringResource(R.string.applications_no_name) }),
                    addLabel = R.string.applications_approve_add,
                    joinedOn = joinedOn, onDates = { j, _ -> joinedOn = j })
                SameInGroupsAsked()
            }
        }
        is Place.ConnectionSetUp -> {
            val back = { go(Place.SetUp) }
            val live = shown.connection?.let { c -> connections.firstOrNull { it.id == c.id } } ?: shown.connection
            val newId = remember(shown) { connectionsSource.newId(orgId) }
            ConnectionPage(live, newId, busy, notice,
                onSave = { c, key ->
                    // A new key, or a change in what is asked, is checked at once, so the page says how the source answered.
                    val checks = key.isEmpty() && live?.keySet == true && !live.asksLike(c)
                    run(when { key.isNotEmpty() -> R.string.connection_saved_key; checks -> R.string.connection_saved_checked
                               else -> R.string.access_saved }, {
                        val saved = connectionsSource.save(orgId, c, isNew = live == null, actor)
                        when {
                            saved !is ActionResult.Done -> saved
                            key.isNotEmpty() -> connectionsSource.sendKey(orgId, c, key, actor)
                            checks -> connectionsSource.checkNow(orgId, c.id)
                            else -> saved
                        }
                    }) { place = Place.ConnectionSetUp(c) }
                },
                onCheck = { c -> run(R.string.connection_checked, { connectionsSource.checkNow(orgId, c.id) }) {} },
                onRemove = { c -> run(R.string.connection_removed, { connectionsSource.remove(orgId, c, actor) }) { place = Place.SetUp } },
                onBack = back)
        }
        is Place.Match -> {
            val live = connections.firstOrNull { it.id == shown.connection.id } ?: shown.connection
            MatchPage(live, form, busy, notice,
                onSave = { mapping -> run(R.string.access_saved, { connectionsSource.saveMapping(orgId, live.id, mapping, actor) }) { place = Place.SetUp } },
                onBack = { go(Place.SetUp) })
        }
        Place.Requests -> {
            val back = { if (startAtRequests) onBack() else go(Place.List) }
            BackHandler(enabled = !busy, onBack = back)
            RequestsScreen(form, requests, busy, notice,
                onDecide = { (request, person, before), approve ->
                    run(if (approve) R.string.requests_approved else R.string.requests_rejected, {
                        self.decide(orgId, request, approve, source, form, person, before, (state as? MembersList.Loaded)?.list.orEmpty(), actor)
                    }) {}
                },
                fromHome = startAtRequests,
                onBack = back)
        }
        is Place.Field -> {
            val back = { focusField = shown.field?.id; go(Place.SetUp) }
            BackHandler(enabled = !busy, onBack = back)
            FieldEditScreen(
                form = form,
                existing = shown.field,
                canMoveAnswers = canEdit,
                busy = busy, notice = notice,
                onSave = { field ->
                    val after = form.withField(field)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) {
                        form = after
                        focusField = field.id.takeIf { !field.retired }
                        place = Place.SetUp
                    }
                },
                onCancel = back,
                // The organisation's other groups it may also be asked of (owner, 2026-12-03).
                alsoGroups = peopleRoles.filter { it.on }.map { it.id to it.name }
            )
        }
    }
}

/**
 * Where Members opens (see MembersArea's startWith): at the new members waiting for approval, from People's top or Home
 * (owner, 2026-12-02: they were one step too deep). Its way back leaves Members: there is no list behind it to return to.
 */
const val START_APPLICATIONS = "applications"
