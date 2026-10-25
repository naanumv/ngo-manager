package mv.mns.ngo.ui.members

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
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.ImportResult
import mv.mns.ngo.data.ActivitiesSource
import mv.mns.ngo.data.ChangeRequest
import mv.mns.ngo.data.SelfServiceSource
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.MemberExport
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice

/** Where the person is inside Members. */
private sealed interface Place {
    data object List : Place
    data class Details(val person: Person) : Place
    data class Edit(val person: Person?) : Place
    data object SetUp : Place
    data class Field(val field: FormField?) : Place
    data object Import : Place
    data object Requests : Place
}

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
    self: SelfServiceSource = SelfServiceSource(),
    /** Opened from "Waiting for you" on Home: straight at the changes to approve; Back returns Home. */
    startAtRequests: Boolean = false
) {
    var waitingCount by remember { mutableIntStateOf(0) }
    var requests by remember { mutableStateOf<List<Triple<ChangeRequest, Person, Map<String, Any>>>?>(null) }
    val canSeeActivities = membership.can(Permission.ViewActivities.id) || membership.can(Permission.EditActivities.id)
    var memberActivities by remember { mutableStateOf<List<Activity>?>(null) }
    val canEdit = membership.can(Permission.EditPeople.id)
    val canSeeDetails = canEdit || membership.can(Permission.ViewPeople.id)
    val canSetUp = membership.can(Permission.SetUpMembers.id)
    val canDelete = membership.can(Permission.DeletePeople.id)
    val orgId = membership.orgId

    var form by remember { mutableStateOf(MemberForm.starter) }
    var state by remember { mutableStateOf<MembersList>(MembersList.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    var place by remember { mutableStateOf<Place>(if (startAtRequests && membership.can(Permission.EditPeople.id)) Place.Requests else Place.List) }
    var details by remember { mutableStateOf<DetailsState>(DetailsState.Loading) }
    var detailsReload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var focusField by remember { mutableStateOf<String?>(null) }
    var importResult by remember { mutableStateOf<ImportResult?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val exportName = context.getString(R.string.export_file_name, membership.name ?: "members")
    // Export: the register as a CSV file (opens in Excel and Google Sheets), saved where the person
    // chooses. Its columns match import, so a column can be filled in and the file imported back.
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val list = (state as? MembersList.Loaded)?.list.orEmpty()
        busy = true
        notice = null
        scope.launch {
            val rows = if (canSeeDetails) source.everyoneWithAnswers(orgId, list) else Result.success(list.map { it to it.listValues })
            notice = rows.fold(
                onSuccess = { members ->
                    val fields = if (canSeeDetails) form.inUse else form.listFields
                    val text = MemberExport.csv(fields, members, context.getString(R.string.member_name), context.getString(R.string.member_current_title))
                    runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray(Charsets.UTF_8)) } }
                        .fold({ Notice(R.string.export_done, isError = false, args = listOf(members.size.toString())) }, { Notice(R.string.export_failed) })
                },
                onFailure = { Notice(messageForDatabaseError(it)) }
            )
            busy = false
        }
    }

    LaunchedEffect(reload) {
        val loadedForm = source.form(orgId)
        val loadedList = source.list(orgId)
        loadedForm.getOrNull()?.let { form = it }
        state = loadedList.fold(
            onSuccess = { MembersList.Loaded(it) },
            onFailure = { MembersList.Problem(messageForDatabaseError(it)) }
        )
        if (canEdit) {
            waitingCount = self.waiting(orgId).getOrNull()?.size ?: 0
            // Members saved before members could see their own details get linked once.
            if (membership.can(Permission.ManageOrganisation.id)) {
                loadedList.getOrNull()?.let { source.linkExistingOnce(orgId, form, it, actor) }
            }
        }
        if (place == Place.Requests) {
            val list = loadedList.getOrNull().orEmpty()
            requests = self.waiting(orgId).getOrNull().orEmpty().mapNotNull { request ->
                val person = list.firstOrNull { it.id == request.member } ?: return@mapNotNull null
                Triple(request, person, source.details(orgId, person).getOrNull()?.values.orEmpty())
            }
        }
        // A member open on screen shows their newly saved values.
        (place as? Place.Details)?.let { open -> loadedList.getOrNull()?.firstOrNull { it.id == open.person.id }?.let { place = Place.Details(it) } }
    }

    val shown = place
    LaunchedEffect((shown as? Place.Details)?.person?.id, detailsReload) {
        val person = (shown as? Place.Details)?.person ?: return@LaunchedEffect
        memberActivities = null
        details = if (!canSeeDetails) DetailsState.NotAllowed else DetailsState.Loading
        if (canSeeActivities) memberActivities = activitiesSource.forMember(orgId, person.id).getOrNull()
        if (canSeeDetails) {
            details = source.details(orgId, person).fold(
                onSuccess = { DetailsState.Loaded(it) },
                onFailure = { DetailsState.Problem(messageForDatabaseError(it)) }
            )
        }
    }

    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then(); reload++ }
                is ActionResult.Problem -> notice = Notice(result.message, args = result.args, field = result.field)
            }
            busy = false
        }
    }

    fun go(to: Place) { notice = null; place = to }

    when (shown) {
        Place.List -> {
            BackHandler(onBack = onBack)
            MembersListScreen(
                form = form, state = state, canEdit = canEdit, canSetUp = canSetUp, notice = notice, returnTo = returnTo,
                onAdd = { go(Place.Edit(null)) },
                onImport = if (canEdit && form.importOn) ({ importResult = null; go(Place.Import) }) else null,
                onExport = { exportFile.launch(exportName) },
                onRequests = if (canEdit && waitingCount > 0) ({ requests = null; go(Place.Requests); reload++ }) else null,
                waitingCount = waitingCount,
                onOpen = { returnTo = it.id; go(Place.Details(it)) },
                onSetUp = { focusField = null; go(Place.SetUp) },
                onReload = { state = MembersList.Loading; reload++ },
                onBack = onBack
            )
        }
        is Place.Details -> {
            BackHandler { go(Place.List) }
            MemberDetailsScreen(
                form = form, person = shown.person, details = details, canEdit = canEdit, notice = notice,
                onEdit = { go(Place.Edit(shown.person)) },
                onReload = { detailsReload++ },
                onBack = { go(Place.List) },
                onDelete = if (canDelete) ({
                    run(R.string.member_deleted, { source.delete(orgId, shown.person, actor) }) {
                        returnTo = null
                        place = Place.List
                    }
                }) else null,
                busy = busy,
                activities = memberActivities
            )
        }
        is Place.Edit -> {
            val back = { if (shown.person == null) go(Place.List) else go(Place.Details(shown.person)) }
            BackHandler(enabled = !busy, onBack = back)
            val everyone = (state as? MembersList.Loaded)?.list.orEmpty()
            val beforeAnswers = (details as? DetailsState.Loaded)?.details?.values?.takeIf { shown.person != null }
                ?: shown.person?.listValues.orEmpty()
            MemberEditScreen(
                form = form,
                existing = shown.person,
                existingValues = beforeAnswers,
                busy = busy, notice = notice,
                otherNames = if (form.nameCheck) everyone.filter { it.id != shown.person?.id }.map { it.name } else emptyList(),
                onSave = { name, current, answers, leftReason ->
                    run(
                        if (shown.person == null) R.string.member_added else R.string.access_saved,
                        { source.save(orgId, form, shown.person, beforeAnswers, name, current, answers, everyone, actor, leftReason) }
                    ) {
                        if (shown.person == null) place = Place.List
                        else {
                            place = Place.Details(shown.person.copy(name = name.trim(), current = current, leftReason = leftReason.takeIf { !current }))
                            detailsReload++
                        }
                    }
                },
                onCancel = back
            )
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
                onReasons = { reasons ->
                    val after = form.copy(leaveReasons = reasons)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onNameCheck = { on ->
                    val after = form.copy(nameCheck = on)
                    run(R.string.access_saved, { source.saveForm(orgId, form, after, actor) }) { form = after }
                },
                onBack = { go(Place.List) }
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
                        reload++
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
                        reload++
                    }
                }
            )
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
                onCancel = back
            )
        }
    }
}
