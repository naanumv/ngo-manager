package mv.mns.ngo.ui.people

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FieldInput
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleRole
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.PersonInput
import mv.mns.ngo.data.RolePeople
import mv.mns.ngo.data.RolePerson
import mv.mns.ngo.data.RolesSource
import mv.mns.ngo.data.editsRole
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.data.seesRole
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.members.FieldAnswer
import mv.mns.ngo.ui.members.FieldEditScreen
import mv.mns.ngo.ui.members.FieldRows
import mv.mns.ngo.ui.members.Heading
import mv.mns.ngo.ui.members.answersSaver
import mv.mns.ngo.ui.members.asAnswer
import mv.mns.ngo.ui.members.detailRows
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.ui.spoken

/** Where People is. Role and person are kept by id, so what anyone saves meanwhile shows at once. */
private sealed interface Place {
    data object Roles : Place
    data class List(val role: String) : Place
    data class PickMember(val role: String) : Place
    data class Person(val role: String, val person: String) : Place
    /** Adding ([person] null) or changing; [member]: a member being added to the role, who keeps their id and name. */
    data class Edit(val role: String, val person: String?, val member: mv.mns.ngo.data.Person? = null) : Place
    data object Setup : Place
    data class RoleSetup(val role: String) : Place
    data class Question(val role: String, val field: String?) : Place
}

/**
 * People in the organisation's own roles (volunteers, people it serves, donors...), apart from its members, who
 * keep their own register in Members (owner, 2026-11-27: one register of people). Each person sees the roles they
 * were given; those who set up members name the roles and their questions here.
 */
@Composable
fun PeopleArea(
    membership: Membership,
    actor: Actor,
    roles: kotlin.collections.List<PeopleRole>,
    onBack: () -> Unit,
    source: RolesSource = RolesSource(),
    people: PeopleSource = PeopleSource()
) {
    val orgId = membership.orgId
    val canSetUp = membership.can(Permission.SetUpMembers.id)
    val canListMembers = membership.can(Permission.ListPeople.id) || membership.can(Permission.ViewPeople.id) || membership.can(Permission.EditPeople.id)
    var place by remember { mutableStateOf<Place>(Place.Roles) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun go(to: Place, focus: String? = null) { notice = null; returnTo = focus; place = to }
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

    // The role open now, its questions and its people, live.
    val roleId = when (val p = place) {
        is Place.List -> p.role
        is Place.PickMember -> p.role
        is Place.Person -> p.role
        is Place.Edit -> p.role
        is Place.RoleSetup -> p.role
        is Place.Question -> p.role
        else -> null
    }
    val role = roles.firstOrNull { it.id == roleId }
    var form by remember(roleId) { mutableStateOf(MemberForm(emptyList())) }
    var list by remember(roleId) { mutableStateOf<kotlin.collections.List<RolePerson>?>(null) }
    var listProblem by remember(roleId) { mutableStateOf<Int?>(null) }
    LaunchedEffect(roleId, reload) { if (roleId != null) source.watchForm(orgId, roleId).collect { a -> a.getOrNull()?.let { form = it } } }
    val readsPeople = role != null && membership.seesRole(role) && place !is Place.RoleSetup && place !is Place.Question
    LaunchedEffect(roleId, readsPeople, reload) {
        if (roleId != null && readsPeople) source.watchPeople(orgId, roleId).collect { a ->
            a.fold({ list = it; listProblem = null }, { listProblem = messageForDatabaseError(it) })
        }
    }
    var members by remember { mutableStateOf<kotlin.collections.List<Person>?>(null) }
    val picking = place is Place.PickMember
    LaunchedEffect(picking) { if (picking && canListMembers) people.watchList(orgId).collect { a -> a.getOrNull()?.let { members = it } } }

    // A role turned off or out of reach while open: back to the roles.
    if (roleId != null && (role == null || (!membership.seesRole(role) && place !is Place.RoleSetup && place !is Place.Question))) {
        LaunchedEffect(roleId) { place = Place.Roles }
        return
    }

    when (val shown = place) {
        Place.Roles -> RolesScreen(roles.filter { it.on && membership.seesRole(it) }, canSetUp, notice, returnTo,
            onOpen = { go(Place.List(it.id)) }, onSetUp = { go(Place.Setup) }, onBack = onBack)

        is Place.List -> {
            BackHandler { go(Place.Roles, shown.role) }
            RoleListScreen(role!!, list, listProblem, membership.editsRole(role), canListMembers, notice, returnTo,
                onAdd = { go(Place.Edit(shown.role, null)) },
                onAddMember = { go(Place.PickMember(shown.role)) },
                onOpen = { go(Place.Person(shown.role, it.id)) },
                onReload = { reload++ },
                onBack = { go(Place.Roles, shown.role) })
        }

        is Place.PickMember -> {
            val back = { go(Place.List(shown.role), "add-member") }
            BackHandler(onBack = back)
            val taken = list.orEmpty().map { it.id }.toSet()
            val choices = PersonInput.sorted(members.orEmpty().filter { it.current && it.id !in taken })
            if (members == null) {
                Page { Heading(stringResource(R.string.roles_add_member, role!!.name)); StatusText(stringResource(R.string.working), isError = false) }
            } else ChoicePage(
                title = stringResource(R.string.roles_add_member, role!!.name),
                options = choices.map { it.id to it.name },
                selected = null,
                noneLabel = null,
                onPick = { id -> choices.firstOrNull { it.id == id }?.let { go(Place.Edit(shown.role, null, member = it)) } },
                onCancel = back
            )
        }

        is Place.Person -> {
            val person = list?.firstOrNull { it.id == shown.person }
            val back = { go(Place.List(shown.role), shown.person) }
            BackHandler(enabled = !busy, onBack = back)
            if (person == null) {
                // Not loaded yet, or removed by someone else meanwhile.
                LaunchedEffect(list) { if (list != null && !busy) { place = Place.List(shown.role); notice = Notice(R.string.removed_elsewhere, isError = false) } }
            } else RolePersonScreen(role!!, form, person, membership.editsRole(role), busy, notice,
                onEdit = { go(Place.Edit(shown.role, person.id)) },
                onDelete = { run(R.string.roles_person_deleted, { source.delete(orgId, role, person, actor) }) { returnTo = null; place = Place.List(shown.role) } },
                onBack = back)
        }

        is Place.Edit -> {
            val existing = shown.person?.let { id -> list?.firstOrNull { it.id == id } }
            // Removed by someone else while being changed: never saved again as someone new.
            if (shown.person != null && existing == null) {
                LaunchedEffect(list) { if (!busy) { place = Place.List(shown.role); notice = Notice(R.string.removed_elsewhere, isError = false) } }
                return
            }
            val back = { if (shown.person != null) go(Place.Person(shown.role, shown.person)) else go(Place.List(shown.role)) }
            BackHandler(enabled = !busy, onBack = back)
            RolePersonEditScreen(role!!, form, existing, shown.member, busy, notice,
                otherNames = list.orEmpty().filter { it.id != shown.person }.map { it.name },
                onSave = { name, current, since, until, answers ->
                    run(if (existing == null) R.string.roles_person_added else R.string.access_saved,
                        { source.save(orgId, role, form, existing, name, current, since, until, answers, actor, memberId = shown.member?.id) }) {
                        // A new person's id is known once the list shows them; back at the list, by name.
                        place = if (existing != null) Place.Person(shown.role, existing.id) else Place.List(shown.role)
                        returnTo = existing?.id ?: shown.member?.id
                    }
                },
                onCancel = back)
        }

        Place.Setup -> {
            BackHandler(enabled = !busy) { go(Place.Roles, "setup") }
            RolesSetupScreen(roles, busy, notice, returnTo,
                onAdd = { name ->
                    val added = PeopleRole(PeopleRole.newId(), name.trim())
                    run(R.string.roles_added, { source.saveRoles(orgId, roles, roles + added, actor) }) { returnTo = added.id; place = Place.RoleSetup(added.id) }
                },
                onOpen = { go(Place.RoleSetup(it.id)) },
                onBack = { go(Place.Roles, "setup") })
        }

        is Place.RoleSetup -> {
            var focusField by remember { mutableStateOf(returnTo) }
            val back = { go(Place.Setup, shown.role) }
            BackHandler(enabled = !busy, onBack = back)
            RoleSetupScreen(role!!, roles, form, busy, notice, focusField,
                onRename = { name -> run(R.string.access_saved, { source.saveRoles(orgId, roles, roles.map { if (it.id == role.id) it.copy(name = name.trim()) else it }, actor) }) {} },
                onOn = { on -> run(if (on) R.string.roles_turned_on else R.string.roles_turned_off,
                    { source.saveRoles(orgId, roles, roles.map { if (it.id == role.id) it.copy(on = on) else it }, actor) }) {} },
                onField = { go(Place.Question(shown.role, it?.id)) },
                onMove = { field, by -> focusField = field.id
                    run(R.string.setup_moved, { source.saveForm(orgId, role, form, form.move(field.id, by), actor) }) {} },
                onBack = back)
        }

        is Place.Question -> {
            val back = { go(Place.RoleSetup(shown.role), shown.field) }
            BackHandler(enabled = !busy, onBack = back)
            FieldEditScreen(
                form = form, existing = shown.field?.let { form.field(it) }, canMoveAnswers = false, busy = busy, notice = notice,
                onSave = { field ->
                    val after = form.withField(field)
                    run(R.string.access_saved, { source.saveForm(orgId, role!!, form, after, actor) }) {
                        returnTo = field.id.takeIf { !field.retired }
                        place = Place.RoleSetup(shown.role)
                    }
                },
                onCancel = back,
                forMembers = false,
                requiredHelp = R.string.field_required_person
            )
        }
    }
}

/** The roles this person may see, each opening its people; set up for those who set up members. */
@Composable
internal fun RolesScreen(
    roles: kotlin.collections.List<PeopleRole>,
    canSetUp: Boolean,
    notice: Notice?,
    returnTo: String?,
    onOpen: (PeopleRole) -> Unit,
    onSetUp: () -> Unit,
    onBack: () -> Unit
) {
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("intro", stringResource(R.string.roles_intro)))
        if (roles.isEmpty()) add(ClassicRow.Line("none", stringResource(if (canSetUp) R.string.roles_none_setup else R.string.roles_none)))
        roles.forEach { add(ClassicRow.Item(it.id, it.name, clickLabel = openLabel) { onOpen(it) }) }
        if (canSetUp) add(ClassicRow.Action("setup", stringResource(R.string.roles_setup_heading), onClick = onSetUp))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.people_heading)) }, rows = rows, focusId = returnTo)
}

/** One role's people: current first, then those who stopped, with a search; adding for those who may. */
@Composable
internal fun RoleListScreen(
    role: PeopleRole,
    list: kotlin.collections.List<RolePerson>?,
    problem: Int?,
    canEdit: Boolean,
    canListMembers: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: () -> Unit,
    onAddMember: () -> Unit,
    onOpen: (RolePerson) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val openLabel = stringResource(R.string.org_open)
    val memberWord = stringResource(R.string.roles_also_member)
    val sorted = RolePeople.matching(RolePeople.sorted(list.orEmpty()), query)
    val current = sorted.filter { it.current }
    val former = sorted.filter { !it.current }
    @Composable
    fun row(person: RolePerson) = ClassicRow.Item(person.id, person.name,
        detail = listOfNotNull(memberWord.takeIf { person.member },
            person.until.takeIf { !person.current && it.isNotEmpty() }?.let { stringResource(R.string.roles_until, Dates.shown(it)) })
            .joinToString("; ").ifEmpty { null },
        clickLabel = openLabel) { onOpen(person) }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (canEdit && canListMembers) add(ClassicRow.Action("add-member", stringResource(R.string.roles_add_member, role.name), onClick = onAddMember))
        when {
            problem != null -> {
                add(ClassicRow.Line("problem", stringResource(problem), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again), ClassicRow.FILLED, onClick = onReload))
            }
            list == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true))
            list.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.roles_people_none, role.name), live = true))
            else -> {
                if (query.isNotBlank()) add(ClassicRow.Line("found", if (sorted.isEmpty()) stringResource(R.string.members_no_match)
                    else stringResource(R.string.members_found, sorted.size), live = true))
                if (current.isNotEmpty()) {
                    add(ClassicRow.Heading("h-current", stringResource(R.string.roles_current_count, current.size)))
                    current.forEach { add(row(it)) }
                }
                if (former.isNotEmpty()) {
                    add(ClassicRow.Heading("h-former", stringResource(R.string.roles_former_count, former.size)))
                    former.forEach { add(row(it)) }
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.roles_back), onClick = onBack))
    }
    ClassicPage(top = {
        Heading(role.name)
        if (canEdit) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.roles_add_person))
            }
        }
        if (!list.isNullOrEmpty()) TextInput(query, { query = it }, stringResource(R.string.members_search), kind = InputKind.Words)
    }, rows = rows, focusId = returnTo)
}

/** One person in a role: whether they are still in it and since when, the role's answers, and changing them. */
@Composable
internal fun RolePersonScreen(
    role: PeopleRole,
    form: MemberForm,
    person: RolePerson,
    canEdit: Boolean,
    busy: Boolean,
    notice: Notice?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit
) {
    var confirming by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("status", when {
            person.current && person.since.isNotEmpty() -> stringResource(R.string.roles_status_since, role.name, Dates.shown(person.since))
            person.current -> stringResource(R.string.roles_status_current, role.name)
            person.until.isNotEmpty() -> stringResource(R.string.roles_status_until, role.name, Dates.shown(person.until))
            else -> stringResource(R.string.roles_status_former, role.name)
        }))
        if (person.member) add(ClassicRow.Line("member", stringResource(R.string.roles_member_line)))
        val asked = form.inUse
        if (asked.isNotEmpty()) {
            add(ClassicRow.Heading("h-answers", stringResource(R.string.roles_answers_heading)))
            addAll(detailRows(form, asked, person.values) { runCatching { uriHandler.openUri(it) } })
        }
        if (canEdit) {
            add(ClassicRow.Action("edit", stringResource(R.string.roles_change), ClassicRow.FILLED, enabled = !busy, onClick = onEdit))
            add(ClassicRow.Action("delete", stringResource(R.string.roles_delete), ClassicRow.DANGER, enabled = !busy) { confirming = true })
        }
        add(ClassicRow.Action("back", stringResource(R.string.roles_back_to, role.name), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = { Heading(person.name) }, rows = rows)
    if (confirming) ConfirmDialog(
        title = stringResource(R.string.roles_delete_title, person.name, role.name),
        body = stringResource(R.string.roles_delete_body, role.name),
        yes = stringResource(R.string.roles_delete_yes),
        no = stringResource(R.string.cancel),
        onYes = { confirming = false; onDelete() },
        onDismiss = { confirming = false })
}

/**
 * Adding a person to a role or changing them: the name (a member's comes from Members and is changed there), when
 * they started, whether they are still in the role and until when, and the role's own questions.
 */
@Composable
internal fun RolePersonEditScreen(
    role: PeopleRole,
    form: MemberForm,
    existing: RolePerson?,
    member: Person?,
    busy: Boolean,
    notice: Notice?,
    otherNames: kotlin.collections.List<String>,
    onSave: (name: String, current: Boolean, since: String, until: String, answers: Map<String, Any?>) -> Unit,
    onCancel: () -> Unit
) {
    val fromMembers = member != null || existing?.member == true
    var name by rememberSaveable { mutableStateOf(existing?.name ?: member?.name.orEmpty()) }
    var current by rememberSaveable { mutableStateOf(existing?.current ?: true) }
    var since by rememberSaveable { mutableStateOf(existing?.since ?: Conditions.today()) }
    var until by rememberSaveable { mutableStateOf(existing?.until.orEmpty()) }
    val answers = rememberSaveable(saver = answersSaver) {
        mutableStateMapOf<String, Any?>().apply { existing?.values?.forEach { (id, value) -> put(id, asAnswer(value)) } }
    }
    var nameError by remember { mutableStateOf<Int?>(null) }
    val errors = remember { mutableStateMapOf<String, Int>() }
    val nameFocus = remember { InputFocus() }
    val focuses = remember { mutableMapOf<String, InputFocus>() }
    var summary by remember { mutableStateOf<Notice?>(null) }
    var confirmedName by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedFrom by remember { mutableStateOf<String?>(null) }
    val pickFocus = remember { FocusRequester() }

    fun answer(field: FormField, value: Any?) {
        answers[field.id] = value
        errors.remove(field.id)
        // A choice the new answer no longer offers (an island of another atoll) is cleared.
        form.inUse.filter { it.choicesFrom != null }.forEach { other ->
            val chosen = answers[other.id] as? String
            if (!chosen.isNullOrEmpty() && chosen !in form.options(other, answers)) answers.remove(other.id)
        }
    }

    fun save() {
        nameError = PersonInput.nameProblem(name)
        errors.clear()
        val asked = form.inUse.filter { form.shows(it, answers) }
        asked.forEach { field -> FieldInput.problem(field, answers[field.id])?.let { errors[field.id] = it } }
        // The same name as someone already in this role is asked once (two people may share a name).
        val sameName = name.trim().takeIf { !fromMembers && !it.equals(existing?.name, ignoreCase = true) }
            ?.let { typed -> otherNames.firstOrNull { it.trim().equals(typed, ignoreCase = true) } }
        when {
            nameError != null -> nameFocus.request()
            errors.isNotEmpty() -> {
                summary = Notice(R.string.member_check_answers)
                asked.firstOrNull { it.id in errors }?.let { focuses[it.id]?.request() }
            }
            sameName != null && confirmedName != name.trim() -> {
                confirmedName = name.trim()
                summary = Notice(if (existing == null) R.string.member_same_name_add else R.string.member_same_name_save, args = listOf(sameName))
            }
            else -> { summary = null; onSave(name, current, since, until, answers.toMap()) }
        }
    }

    picking?.let { id -> form.field(id) }?.let { field ->
        val options = if (field.type == FieldType.Country) mv.mns.ngo.ui.Countries.all() else form.options(field, answers).map { it to field.shownChoice(it) }
        BackHandler { pickedFrom = field.id; picking = null }
        ChoicePage(
            title = field.shown,
            options = options,
            selected = answers[field.id] as? String,
            noneLabel = if (field.required) null else stringResource(R.string.field_not_chosen),
            onPick = { answer(field, it.ifEmpty { null }); pickedFrom = field.id; picking = null },
            onCancel = { pickedFrom = field.id; picking = null }
        )
        return
    }

    Page {
        Heading(existing?.name ?: member?.name ?: stringResource(R.string.roles_add_person_to, role.name))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (fromMembers) Text(stringResource(R.string.roles_name_from_members, name), style = MaterialTheme.typography.bodyLarge)
                else TextInput(name, { name = it; nameError = null }, stringResource(R.string.member_name),
                    kind = InputKind.Words, error = nameError?.let { stringResource(it) }, enabled = !busy, focus = nameFocus)
            }
        }
        Section { DateChoice(stringResource(R.string.roles_since, role.name), since.ifEmpty { null }, !busy) { since = it.orEmpty() } }
        form.inUse.filter { form.shows(it, answers) }.forEach { field ->
            Section {
                Column(Modifier.padding(vertical = 8.dp)) {
                    FieldAnswer(
                        field = field,
                        options = form.options(field, answers),
                        value = answers[field.id],
                        error = errors[field.id]?.let { stringResource(it) },
                        enabled = !busy,
                        focus = focuses.getOrPut(field.id) { InputFocus() },
                        pickModifier = if (field.id == pickedFrom) Modifier.focusRequester(pickFocus) else Modifier,
                        onPick = { picking = field.id }
                    ) { answer(field, it) }
                }
            }
        }
        if (existing != null) {
            Section {
                CheckRow(stringResource(R.string.roles_current_title, role.name), stringResource(R.string.roles_current_description), current, !busy) {
                    current = it
                    if (!it && until.isEmpty()) until = Conditions.today()
                }
                if (!current) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DateChoice(stringResource(R.string.roles_until_label), until.ifEmpty { null }, !busy) { until = it.orEmpty() }
                }
            }
        }
        summary?.let { StatusText(it.spoken(), it.isError, modifier = Modifier.padding(horizontal = 4.dp)) }
        Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
    // Back from a choice page: focus returns to the question being answered.
    LaunchedEffect(pickedFrom) { if (pickedFrom != null) runCatching { pickFocus.requestFocus() } }
}

/** The organisation's roles, each opening its own set up, and adding a role. Roles are turned off, never removed. */
@Composable
internal fun RolesSetupScreen(
    roles: kotlin.collections.List<PeopleRole>,
    busy: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: (String) -> Unit,
    onOpen: (PeopleRole) -> Unit,
    onBack: () -> Unit
) {
    var newName by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<Int?>(null) }
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.roles_setup_intro)))
        if (roles.isNotEmpty()) add(ClassicRow.Heading("h-roles", stringResource(R.string.roles_list_heading)))
        roles.forEach { add(ClassicRow.Item(it.id, it.name, stringResource(if (it.on) R.string.roles_in_use else R.string.roles_off), openLabel) { onOpen(it) }) }
        add(ClassicRow.Action("back", stringResource(R.string.roles_back), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(R.string.roles_setup_heading))
        TextInput(newName, { newName = it; nameError = null }, stringResource(R.string.roles_new_name), kind = InputKind.Words,
            help = stringResource(R.string.roles_new_name_help), error = nameError?.let { stringResource(it) }, enabled = !busy)
        Button(onClick = {
            nameError = PeopleRole.nameProblem(newName, roles, null)
            if (nameError == null) { onAdd(newName); newName = "" }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.roles_add)) }
    }, rows = rows, focusId = returnTo)
}

/** One role's set up: its name, whether it is in use, who may see its people, and its own questions. */
@Composable
internal fun RoleSetupScreen(
    role: PeopleRole,
    roles: kotlin.collections.List<PeopleRole>,
    form: MemberForm,
    busy: Boolean,
    notice: Notice?,
    focusField: String?,
    onRename: (String) -> Unit,
    onOn: (Boolean) -> Unit,
    onField: (FormField?) -> Unit,
    onMove: (FormField, Int) -> Unit,
    onBack: () -> Unit
) {
    var name by rememberSaveable(role.id) { mutableStateOf(role.name) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    Page {
        Heading(stringResource(R.string.roles_setup_one, role.name))
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, modifier = Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        TextInput(name, { name = it; nameError = null }, stringResource(R.string.roles_name), kind = InputKind.Words,
            error = nameError?.let { stringResource(it) }, enabled = !busy)
        OutlinedButton(onClick = {
            nameError = PeopleRole.nameProblem(name, roles, role.id)
            if (nameError == null && name.trim() != role.name) onRename(name)
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.roles_rename)) }
        Section {
            CheckRow(stringResource(R.string.roles_on_title), stringResource(R.string.roles_on_description), role.on, !busy, onChange = onOn)
        }
        SectionTitle(stringResource(R.string.roles_who_heading))
        Text(stringResource(R.string.roles_who_intro, role.name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        SectionTitle(stringResource(R.string.roles_questions_heading))
        Text(stringResource(if (form.inUse.isEmpty()) R.string.roles_questions_none else R.string.roles_questions_intro),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        if (form.inUse.isNotEmpty()) FieldRows(form, busy, focusField, { onField(it) }, onMove, forMembers = false)
        Button(onClick = { onField(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.setup_add_field))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.roles_back_to_setup))
        }
    }
}
