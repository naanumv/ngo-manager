package mv.mns.ngo.ui.access

import androidx.compose.runtime.key
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OfficeHoldersSource
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.PositionsSource
import mv.mns.ngo.data.SignInList
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice

/** Where the person is inside "People with access". */
private sealed interface Place {
    data object List : Place
    data class Edit(val entry: AccessEntry?) : Place
    data object Positions : Place
    data class PositionEdit(val position: Position?) : Place
    data object WhoCan : Place
    data class WhoHas(val permission: Permission) : Place
    /** A member's record, opened from their access entry. */
    data class Member(val person: Person, val entry: AccessEntry) : Place
}

/**
 * "People with access": the list, adding or changing someone, and the organisation's positions.
 * Each save is said aloud and leads back to the list, with focus on what was worked on.
 */
@Composable
fun AccessArea(
    source: AccessSource,
    membership: Membership,
    actor: Actor,
    onBack: () -> Unit,
    positionsSource: PositionsSource = PositionsSource(),
    people: PeopleSource = PeopleSource(),
    /**
     * Opened from a member's page (their app access): straight at their entry, or at adding them
     * with [startEmail] filled in; leaving it goes back to the member, as [backText] says.
     */
    startEmail: String? = null,
    backText: String? = null,
    officeHolders: OfficeHoldersSource = OfficeHoldersSource(),
    groupsSource: GroupsSource = GroupsSource(),
    signInList: SignInList = SignInList()
) {
    var state by remember { mutableStateOf<AccessList>(AccessList.Loading) }
    var positions by remember { mutableStateOf<List<Position>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var place by remember { mutableStateOf<Place>(Place.List) }
    var started by remember { mutableStateOf(startEmail == null) }
    // Who is also a member: for people who may see members, and not when this was opened from a
    // member's page (that member is where they came from).
    val canSeeMembers = startEmail == null && (membership.can(Permission.ViewPeople.id) || membership.can(Permission.EditPeople.id))
    var registered by remember { mutableStateOf<List<Person>>(emptyList()) }
    var links by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var returnToPosition by remember { mutableStateOf<String?>(null) }
    var returnToPermission by remember { mutableStateOf<String?>(null) }
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val canManagePositions = membership.can(Permission.ManageOrganisation.id)
    // People with only "See who has access" get the list without anything to change.
    val canManage = membership.can(Permission.ManageAccess.id)

    // Live (data/Live.kt): a change made by another manager shows here at once.
    var positionsKnown by remember { mutableStateOf(false) }
    LaunchedEffect(reload) { positionsSource.watchList(membership.orgId).collect { answer -> answer.getOrNull()?.let { positions = it; positionsKnown = true } } }
    LaunchedEffect(reload) { groupsSource.watchList(membership.orgId).collect { answer -> answer.getOrNull()?.let { groups = it } } }
    LaunchedEffect(reload) {
        source.watchList(membership.orgId).collect { answer ->
            state = answer.fold(
                onSuccess = { AccessList.Loaded(it) },
                onFailure = { AccessList.Problem(messageForDatabaseError(it)) }
            )
        }
    }

    LaunchedEffect(reload) { if (canSeeMembers) people.watchList(membership.orgId).collect { answer -> answer.getOrNull()?.let { registered = it } } }
    LaunchedEffect(reload) { if (canSeeMembers) people.watchLinks(membership.orgId).collect { answer -> answer.getOrNull()?.let { links = it } } }
    // Office holders (which member holds which position) follow every change made here.
    var holders by remember { mutableStateOf<mv.mns.ngo.data.OfficeHolders?>(null) }
    var holdersKnown by remember { mutableStateOf(false) }
    LaunchedEffect(reload) {
        if (canManage) officeHolders.watchAll(membership.orgId).collect { answer -> holders = answer.getOrNull(); holdersKnown = true }
    }
    val listNow = (state as? AccessList.Loaded)?.list
    LaunchedEffect(listNow, positions, holdersKnown, positionsKnown, registered, links) {
        if (canManage && holdersKnown && positionsKnown && listNow != null) {
            val names = listNow.mapNotNull { e -> links[e.email]?.let { id -> registered.firstOrNull { it.id == id }?.name }?.let { e.email to it } }.toMap()
            officeHolders.keepUpToDate(membership.orgId, listNow, positions, names, holders, actor)
        }
    }
    // Once per phone and organisation: everyone given access before the sign-in list existed is
    // added to it, so turning refusing on never locks out someone already using the app. Done once
    // more after 2026-12-18, so entries that still name the organisation no longer do (see SignInList).
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(listNow != null) {
        val prefs = context.getSharedPreferences("sign_in_list", android.content.Context.MODE_PRIVATE)
        val done = membership.orgId + ":unnamed"
        if (canManage && listNow != null && !prefs.getBoolean(done, false)) {
            runCatching { signInList.sync(membership.orgId, listNow.map { it.email }) }
                .onSuccess { prefs.edit().putBoolean(done, true).apply() }
        }
    }
    // Online now, or last seen (owner, 2026-12-06), with a clock so "online" ends when someone stops being heard from.
    var presence by remember { mutableStateOf<Map<String, mv.mns.ngo.data.Presence>>(emptyMap()) }
    LaunchedEffect(membership.orgId) { mv.mns.ngo.data.PresenceSource().watchAll(membership.orgId).collect { a -> a.getOrNull()?.let { presence = it } } }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); now = System.currentTimeMillis() } }
    // Teachers and students of the classes still running, for their own sections (owner, 2026-12-07); only for those
    // who may see the classes, otherwise they are among those who can sign in.
    val seesClasses = membership.has(mv.mns.ngo.data.Feature.Classes) &&
        (membership.can(Permission.ViewClasses.id) || membership.can(Permission.ManageClasses.id))
    var running by remember { mutableStateOf<List<mv.mns.ngo.data.SchoolClass>>(emptyList()) }
    var learners by remember { mutableStateOf<Set<String>>(emptySet()) }
    val classesSource = remember { mv.mns.ngo.data.ClassesSource() }
    LaunchedEffect(reload, seesClasses) {
        if (seesClasses) classesSource.watchAll(membership.orgId).collect { a -> a.getOrNull()?.let { all -> running = all.filter { !it.finished } } }
    }
    val runningIds = running.map { it.id }
    LaunchedEffect(runningIds) {
        if (runningIds.isEmpty()) { learners = emptySet(); return@LaunchedEffect }
        kotlinx.coroutines.flow.combine(runningIds.map { classesSource.watchRoster(membership.orgId, it) }) { rosters ->
            rosters.flatMap { r -> r.getOrNull().orEmpty().filter { it.leftOn.isEmpty() }.mapNotNull { it.email } }.toSet()
        }.collect { learners = it }
    }
    val teaching = running.flatMap { it.teacherEmails }.toSet()
    fun memberOf(email: String): Person? = links[email]?.let { id -> registered.firstOrNull { it.id == id } }

    val everyone = (state as? AccessList.Loaded)?.list.orEmpty()
    // From a member's page: open their entry, or adding them, once the list is known.
    LaunchedEffect(state is AccessList.Loaded) {
        if (!started && state is AccessList.Loaded) {
            place = Place.Edit(everyone.firstOrNull { it.email == startEmail })
            started = true
        }
    }

    // A save stopped because someone else changed the same thing meanwhile: the page opens again with what is stored
    // now, the problem said, so their change is seen before anything replaces it (reviewer, 2026-12-21).
    var reviewAgain by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then() }
                is ActionResult.Problem -> {
                    if (result.message == R.string.access_conflict) reviewAgain?.invoke()
                    notice = Notice(result.message)
                }
            }
            busy = false
        }
    }

    fun go(to: Place) { notice = null; place = to }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            // Each person's version on their row, for all who see the list (owner, 2026-12-31: view-only rows do not open).
            val seesAllVersions = membership.can(mv.mns.ngo.data.Permission.ViewAccess.id) || membership.can(mv.mns.ngo.data.Permission.ManageAccess.id)
            var versions by remember { mutableStateOf<Map<String, mv.mns.ngo.data.InstalledVersion>>(emptyMap()) }
            LaunchedEffect(seesAllVersions) {
                if (seesAllVersions) mv.mns.ngo.data.InstalledVersionsSource().watchAll(membership.orgId).collect { a -> a.getOrNull()?.let { versions = it } }
            }
            val newestBuild = mv.mns.ngo.AppUpdates.lastKnown(androidx.compose.ui.platform.LocalContext.current)?.versionCode
            AccessListScreen(
                versionOf = { email -> versions[email.lowercase()] },
                newestBuild = newestBuild,
                orgName = membership.name.orEmpty(),
                myEmail = actor.email,
                state = state,
                notice = notice,
                returnTo = returnTo,
                onAdd = if (canManage) ({ go(Place.Edit(null)) }) else null,
                onOpen = { go(Place.Edit(it)) },
                onReload = { state = AccessList.Loading; reload++ },
                onBack = onBack,
                positions = positions,
                onPositions = if (canManagePositions && canManage) ({ returnToPosition = null; go(Place.Positions) }) else null,
                onWhoCan = { returnToPermission = null; go(Place.WhoCan) },
                members = everyone.mapNotNull { e -> memberOf(e.email)?.let { e.email to it.name } }.toMap(),
                groups = groups,
                presence = presence,
                now = now,
                teachers = teaching,
                students = learners
            )
        }
        Place.WhoCan -> {
            BackHandler { go(Place.List) }
            WhoCanScreen(everyone, returnToPermission, onOpen = { go(Place.WhoHas(it)) }, onBack = { go(Place.List) })
        }
        is Place.WhoHas -> {
            val back = { returnToPermission = shown.permission.id; go(Place.WhoCan) }
            BackHandler(enabled = !busy, onBack = back)
            PermissionPeopleScreen(
                permission = shown.permission,
                everyone = everyone,
                positions = positions,
                myEmail = actor.email,
                canChange = canManage,
                busy = busy,
                notice = notice,
                onChange = { entry -> run(R.string.access_saved, { source.save(membership.orgId, entry, isNew = false, actor) }) {} },
                onBack = back,
                members = everyone.mapNotNull { e -> memberOf(e.email)?.let { e.email to it.name } }.toMap(),
                groups = groups
            )
        }
        is Place.Edit -> {
            val close = { if (startEmail != null) onBack() else { returnTo = shown.entry?.email; go(Place.List) } }
            BackHandler(enabled = !busy, onBack = close)
            // Someone else changed this person's access meanwhile: said, and what was chosen here is kept.
            val stored = shown.entry?.let { e -> everyone.firstOrNull { it.email == e.email } }
            val atStart = remember(shown) { stored }
            val changedElsewhere = !busy && shown.entry != null && stored != atStart
            reviewAgain = { place = Place.Edit(everyone.firstOrNull { it.email == shown.entry?.email } ?: shown.entry) }
            // Their installed version, live, for everyone who sees People with access (owner, 2026-12-30: "those who can
            // see people with access"); compared with the newest released.
            val seesVersions = membership.can(mv.mns.ngo.data.Permission.ViewAccess.id) || membership.can(mv.mns.ngo.data.Permission.ManageAccess.id)
            var installed by remember(shown.entry?.email) { mutableStateOf<mv.mns.ngo.data.InstalledVersion?>(null) }
            LaunchedEffect(shown.entry?.email) {
                val e = shown.entry?.email ?: return@LaunchedEffect
                if (!seesVersions && !e.equals(actor.email, true)) return@LaunchedEffect
                mv.mns.ngo.data.InstalledVersionsSource().watch(membership.orgId, e).collect { a -> a.getOrNull().let { installed = it } }
            }
            val newest = mv.mns.ngo.AppUpdates.lastKnown(androidx.compose.ui.platform.LocalContext.current)?.versionCode
            key(shown) { AccessEditScreen(
                installed = installed,
                showsVersion = seesVersions || shown.entry?.email?.equals(actor.email, true) == true,
                upToDate = installed?.let { v -> newest?.let { v.build >= it } },
                existing = shown.entry,
                stored = stored,
                everyone = everyone,
                iAmOwner = membership.owner,
                busy = busy,
                notice = notice ?: if (changedElsewhere) Notice(R.string.access_changed_elsewhere, isError = false) else null,
                onSave = { entry ->
                    run(if (shown.entry == null) R.string.access_added else R.string.access_saved,
                        // Saved only if what is stored is still what this page was opened with.
                        { source.save(membership.orgId, entry, isNew = shown.entry == null, actor, expected = shown.entry?.version) }) {
                        // Back to the list, which says what happened and puts focus on that person.
                        returnTo = entry.email
                        if (startEmail != null) onBack() else place = Place.List
                    }
                },
                onCancel = close,
                positions = positions,
                startEmail = startEmail.orEmpty(),
                memberName = shown.entry?.let { memberOf(it.email) }?.name,
                onOpenMember = shown.entry?.let { entry -> memberOf(entry.email)?.let { person -> { go(Place.Member(person, entry)) } } },
                backText = backText,
                groups = groups,
                onCorrect = shown.entry?.takeIf { canManage && !it.owner && it.email != actor.email }?.let { entry ->
                    { correct: String ->
                        run(R.string.access_corrected, { source.correct(membership.orgId, entry, correct, actor) }) {
                            returnTo = correct
                            if (startEmail != null) onBack() else place = Place.List
                        }
                    }
                },
                onRemove = shown.entry?.takeIf { canManage && !it.owner && it.email != actor.email }?.let { entry ->
                    {
                        run(R.string.access_removed, { source.remove(membership.orgId, entry.email, actor) }) {
                            returnTo = null
                            if (startEmail != null) onBack() else place = Place.List
                        }
                    }
                }
            ) }
        }
        is Place.Member -> {
            mv.mns.ngo.ui.members.MembersArea(people, membership, actor, startAt = shown.person, fromAccess = true,
                onBack = { go(Place.Edit(everyone.firstOrNull { it.email == shown.entry.email } ?: shown.entry)) })
        }
        Place.Positions -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            PositionsScreen(
                positions = positions,
                peopleIn = { position -> everyone.count { it.position == position.id } },
                busy = busy,
                notice = notice,
                returnTo = returnToPosition,
                onAdd = { go(Place.PositionEdit(null)) },
                onOpen = { go(Place.PositionEdit(it)) },
                onBack = { go(Place.List) }
            )
        }
        is Place.PositionEdit -> {
            val close = { returnToPosition = shown.position?.id; go(Place.Positions) }
            BackHandler(enabled = !busy, onBack = close)
            // As for a person: changed by someone else meanwhile is said, and what saving changes is said against now.
            val storedPosition = shown.position?.let { p -> positions.firstOrNull { it.id == p.id } }
            val positionAtStart = remember(shown) { storedPosition }
            reviewAgain = { place = Place.PositionEdit(shown.position?.let { p -> positions.firstOrNull { it.id == p.id } } ?: shown.position) }
            key(shown) { PositionEditScreen(
                existing = shown.position,
                stored = storedPosition,
                others = positions.filter { it.id != shown.position?.id },
                peopleInIt = everyone.count { shown.position != null && it.position == shown.position.id && !it.owner && it.email != actor.email },
                busy = busy,
                notice = notice ?: if (!busy && shown.position != null && storedPosition != positionAtStart) Notice(R.string.access_changed_elsewhere, isError = false) else null,
                onSave = { position ->
                    val after = if (positions.any { it.id == position.id }) positions.map { if (it.id == position.id) position else it }
                        else positions + position
                    run(R.string.access_saved, {
                        positionsSource.save(membership.orgId, positions, after, everyone, actor, position.name, groups = groups, expected = shown.position)
                    }) {
                        positions = after
                        returnToPosition = position.id
                        place = Place.Positions
                    }
                },
                onRemove = {
                    val position = shown.position ?: return@PositionEditScreen
                    val after = positions.filter { it.id != position.id }
                    run(R.string.position_removed, {
                        positionsSource.save(membership.orgId, positions, after, everyone, actor, position.name, removed = true, groups = groups,
                            expected = shown.position)
                    }) {
                        positions = after
                        returnToPosition = null
                        place = Place.Positions
                    }
                },
                onCancel = close,
                // Worked out as the save does it (Roles.updates).
                changesFor = { p -> mv.mns.ngo.data.PermissionChange.forPeople(p, positions, everyone, groups, actor.email) }
            ) }
        }
    }
}