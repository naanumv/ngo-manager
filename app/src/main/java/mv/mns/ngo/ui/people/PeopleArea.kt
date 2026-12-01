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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Everyone
import mv.mns.ngo.data.EveryoneEntry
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

/** Where People is. People and roles are kept by id, so what anyone saves meanwhile shows at once. */
private sealed interface Place {
    data object Everyone : Place
    /** One person: everything they belong to that the reader may see. */
    data class One(val person: String) : Place
    data class PickMember(val role: String) : Place
    /** One person's record in one role (their answers there), from their page. */
    data class InRole(val role: String, val person: String) : Place
    /** Adding ([person] null) or changing; [member]: a member being added to the role, who keeps their id and name. */
    data class Edit(val role: String, val person: String?, val member: mv.mns.ngo.data.Person? = null) : Place
    data object Setup : Place
    data class RoleSetup(val role: String) : Place
    data class Question(val role: String, val field: String?) : Place
}

/**
 * People (owner, 2026-12-01: one person, linked everywhere, seen in one view): everyone the organisation keeps, members
 * and the people of its own roles (volunteers, people it serves, donors...), in one list with a filter, each person
 * once with everything they belong to. Each reader sees the groups they were given; those who set up members name the
 * roles and their questions. Members keep their own register (Members), opened from a member's page here.
 */
@Composable
fun PeopleArea(
    membership: Membership,
    actor: Actor,
    roles: kotlin.collections.List<PeopleRole>,
    onBack: () -> Unit,
    /** Opens a member's own page in Members; back from there returns here, to that person ([startAt]). */
    onOpenMember: (Person) -> Unit = {},
    startAt: String? = null,
    /** Opens the members' own list and tools (add, find, filters, import, export, set up); back returns here. */
    onOpenMembers: () -> Unit = {},
    /** The row to return to when coming back here ("members-list"). */
    startFocus: String? = null,
    source: RolesSource = RolesSource(),
    people: PeopleSource = PeopleSource()
) {
    val orgId = membership.orgId
    val canSetUp = membership.can(Permission.SetUpMembers.id)
    val canListMembers = membership.can(Permission.ListPeople.id) || membership.can(Permission.ViewPeople.id) || membership.can(Permission.EditPeople.id)
    var place by remember { mutableStateOf<Place>(if (startAt != null) Place.One(startAt) else Place.Everyone) }
    // Back from a member's page in Members: focus on their membership line.
    var returnTo by remember { mutableStateOf(if (startAt != null) "member" else startFocus) }
    // Which group the list shows; kept while in People.
    var group by rememberSaveable { mutableStateOf(Everyone.ALL) }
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

    // Everyone the reader may see, live: the members (with the right to see them) and each role in use they were given.
    val visible = roles.filter { it.on && membership.seesRole(it) }
    var members by remember { mutableStateOf<kotlin.collections.List<Person>?>(if (canListMembers) null else emptyList()) }
    var rolePeople by remember { mutableStateOf<Map<String, kotlin.collections.List<RolePerson>>?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(reload) {
        if (canListMembers) people.watchList(orgId).collect { a -> a.fold({ members = it }, { problem = messageForDatabaseError(it) }) }
    }
    LaunchedEffect(visible.map { it.id }, reload) {
        if (visible.isEmpty()) { rolePeople = emptyMap(); return@LaunchedEffect }
        kotlinx.coroutines.flow.combine(visible.map { role -> source.watchPeople(orgId, role.id) }) { answers -> answers.toList() }.collect { answers ->
            answers.firstOrNull { it.isFailure }?.exceptionOrNull()?.let { problem = messageForDatabaseError(it) }
            if (answers.all { it.isSuccess }) { problem = null; rolePeople = visible.map { it.id }.zip(answers.map { it.getOrThrow() }).toMap() }
        }
    }
    // Finance contacts, for those who see finance: one linked to someone joins them; the others are listed as they are.
    val canSeeFinance = membership.can(Permission.ViewFinance.id)
    val canSeeActivities = membership.can(Permission.ViewActivities.id) || membership.can(Permission.EditActivities.id)
    var contacts by remember { mutableStateOf<kotlin.collections.List<mv.mns.ngo.data.Contact>?>(if (canSeeFinance) null else emptyList()) }
    LaunchedEffect(reload) {
        if (canSeeFinance) mv.mns.ngo.data.FinanceSource().watchContacts(orgId).collect { a -> a.fold({ contacts = it }, { problem = messageForDatabaseError(it) }) }
    }
    val everyone = if (members != null && rolePeople != null && contacts != null) Everyone.merge(members!!, rolePeople!!, visible, contacts!!) else null

    // The role open now (adding, changing, setting up) and its questions, live.
    val roleId = when (val p = place) {
        is Place.PickMember -> p.role
        is Place.InRole -> p.role
        is Place.Edit -> p.role
        is Place.RoleSetup -> p.role
        is Place.Question -> p.role
        else -> null
    }
    val role = roles.firstOrNull { it.id == roleId }
    var form by remember(roleId) { mutableStateOf(MemberForm(emptyList())) }
    LaunchedEffect(roleId, reload) { if (roleId != null) source.watchForm(orgId, roleId).collect { a -> a.getOrNull()?.let { form = it } } }
    val settingUp = place is Place.RoleSetup || place is Place.Question

    // A role turned off or out of reach while open: back to everyone.
    if (roleId != null && (role == null || (!settingUp && !membership.seesRole(role)))) {
        LaunchedEffect(roleId) { place = Place.Everyone }
        return
    }
    // A group no longer offered (a role turned off, members no longer seen) shows everyone.
    val shownGroup = when {
        group == Everyone.MEMBERS -> if (canListMembers) group else Everyone.ALL
        group == Everyone.CONTACTS -> if (canSeeFinance) group else Everyone.ALL
        group == Everyone.ALL || visible.any { it.id == group } -> group
        else -> Everyone.ALL
    }
    val groupRole = visible.firstOrNull { it.id == shownGroup }

    when (val shown = place) {
        Place.Everyone -> EveryoneScreen(
            everyone, problem, visible, canListMembers, shownGroup, onGroup = { group = it }, canSeeFinance = canSeeFinance,
            canSetUp = canSetUp, notice = notice, returnTo = returnTo,
            onAdd = groupRole?.takeIf { membership.editsRole(it) }?.let { r -> { go(Place.Edit(r.id, null)) } },
            onAddMember = groupRole?.takeIf { membership.editsRole(it) && canListMembers }?.let { r -> { go(Place.PickMember(r.id)) } },
            onOpen = { go(Place.One(it.id)) },
            onOpenMembers = onOpenMembers.takeIf { canListMembers },
            onSetUp = { go(Place.Setup) },
            onReload = { problem = null; reload++ },
            onBack = onBack)

        is Place.One -> {
            val entry = everyone?.firstOrNull { it.id == shown.person }
            val back = { go(Place.Everyone, shown.person) }
            BackHandler(enabled = !busy, onBack = back)
            if (entry == null) {
                // Not loaded yet, or removed by someone else meanwhile.
                LaunchedEffect(everyone) { if (everyone != null && !busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
            } else PersonScreen(entry, notice, returnTo,
                money = personMoney(orgId, entry, canSeeFinance),
                classes = personClasses(orgId, entry, membership.can(Permission.ViewClasses.id) || membership.can(Permission.ManageClasses.id)),
                activities = personActivities(orgId, entry, canSeeActivities),
                onOpenMember = { entry.member?.let(onOpenMember) },
                onOpenRole = { r -> go(Place.InRole(r.id, entry.id)) },
                onBack = back)
        }

        is Place.PickMember -> {
            val back = { go(Place.Everyone, "add-member") }
            BackHandler(onBack = back)
            val taken = rolePeople?.get(shown.role).orEmpty().map { it.id }.toSet()
            val choices = PersonInput.sorted(members.orEmpty().filter { it.current && it.id !in taken })
            ChoicePage(
                title = stringResource(R.string.roles_add_member, role!!.name),
                options = choices.map { it.id to it.name },
                selected = null,
                noneLabel = null,
                onPick = { id -> choices.firstOrNull { it.id == id }?.let { go(Place.Edit(shown.role, null, member = it)) } },
                onCancel = back
            )
        }

        is Place.InRole -> {
            val person = rolePeople?.get(shown.role)?.firstOrNull { it.id == shown.person }
            val back = { go(Place.One(shown.person), shown.role) }
            BackHandler(enabled = !busy, onBack = back)
            if (person == null) {
                LaunchedEffect(rolePeople) { if (rolePeople != null && !busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
            } else RolePersonScreen(role!!, form, person, membership.editsRole(role), busy, notice,
                onEdit = { go(Place.Edit(shown.role, person.id)) },
                onDelete = { run(R.string.roles_person_deleted, { source.delete(orgId, role, person, actor) }) { returnTo = null; place = Place.Everyone } },
                onBack = back)
        }

        is Place.Edit -> {
            val existing = shown.person?.let { id -> rolePeople?.get(shown.role)?.firstOrNull { it.id == id } }
            // Removed by someone else while being changed: never saved again as someone new.
            if (shown.person != null && existing == null) {
                LaunchedEffect(rolePeople) { if (!busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
                return
            }
            val back = { if (shown.person != null) go(Place.InRole(shown.role, shown.person)) else go(Place.Everyone) }
            BackHandler(enabled = !busy, onBack = back)
            RolePersonEditScreen(role!!, form, existing, shown.member, busy, notice,
                otherNames = rolePeople?.get(shown.role).orEmpty().filter { it.id != shown.person }.map { it.name },
                elsewhere = everyone.orEmpty().filter { e -> !e.contactOnly && e.roles.none { it.first.id == shown.role } }
                    .map { e -> SameCandidate(e.id, e.name, groupWords(e), e.member != null) },
                onSave = { name, current, since, until, answers, same ->
                    val sameId = shown.member?.id ?: same?.id
                    run(if (existing == null) R.string.roles_person_added else R.string.access_saved,
                        { source.save(orgId, role, form, existing, name, current, since, until, answers, actor,
                            samePerson = sameId, isMember = shown.member != null || same?.member == true) }) {
                        place = if (existing != null) Place.InRole(shown.role, existing.id) else Place.Everyone
                        returnTo = existing?.id ?: sameId
                    }
                },
                onCancel = back)
        }

        Place.Setup -> {
            BackHandler(enabled = !busy) { go(Place.Everyone, "setup") }
            RolesSetupScreen(roles, busy, notice, returnTo,
                onAdd = { name ->
                    val added = PeopleRole(PeopleRole.newId(), name.trim())
                    run(R.string.roles_added, { source.saveRoles(orgId, roles, roles + added, actor) }) { returnTo = added.id; place = Place.RoleSetup(added.id) }
                },
                onOpen = { go(Place.RoleSetup(it.id)) },
                onBack = { go(Place.Everyone, "setup") })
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

/**
 * Everyone the organisation keeps that this person may see, each once, with a filter (Everyone, Members, each role)
 * and a search: who is in the group now first, then who left or stopped. Adding is offered while a role is chosen.
 */
@Composable
internal fun EveryoneScreen(
    everyone: kotlin.collections.List<EveryoneEntry>?,
    problem: Int?,
    roles: kotlin.collections.List<PeopleRole>,
    canListMembers: Boolean,
    group: String,
    onGroup: (String) -> Unit,
    canSeeFinance: Boolean = false,
    canSetUp: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: (() -> Unit)?,
    onAddMember: (() -> Unit)?,
    onOpen: (EveryoneEntry) -> Unit,
    /** The members' own list and tools, for those who see members; null: not offered. */
    onOpenMembers: (() -> Unit)? = null,
    onSetUp: () -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val openLabel = stringResource(R.string.org_open)
    val role = roles.firstOrNull { it.id == group }
    val inGroup = everyone.orEmpty().filter { it.inGroup(group) }
    val found = Everyone.matching(inGroup, query)
    val now = found.filter { it.currentIn(group) }
    val before = found.filter { !it.currentIn(group) }
    @Composable
    fun row(entry: EveryoneEntry) = ClassicRow.Item(entry.id, entry.name, detail = groupWords(entry).ifEmpty { null },
        clickLabel = openLabel) { onOpen(entry) }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        when {
            problem != null -> {
                add(ClassicRow.Line("problem", stringResource(problem), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again), ClassicRow.FILLED, onClick = onReload))
            }
            everyone == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true))
            else -> {
                // The groups offered, each with how many are in it now.
                val all = everyone
                val options = buildList {
                    add(Everyone.ALL to stringResource(R.string.people_all_count, all.count { it.currentIn(Everyone.ALL) }))
                    if (canListMembers) add(Everyone.MEMBERS to stringResource(R.string.people_members_count, all.count { it.currentIn(Everyone.MEMBERS) }))
                    roles.forEach { r -> add(r.id to stringResource(R.string.people_role_count, r.name, all.count { it.currentIn(r.id) })) }
                    if (canSeeFinance) add(Everyone.CONTACTS to stringResource(R.string.people_contacts_count, all.count { it.inGroup(Everyone.CONTACTS) }))
                }
                if (options.size > 1) add(ClassicRow.Choice("group", stringResource(R.string.people_show), options, group, onGroup))
                // Members keep their own tools (adding, filters, import, export, set up), one step away.
                if (onOpenMembers != null && (group == Everyone.ALL || group == Everyone.MEMBERS))
                    add(ClassicRow.Action("members-list", stringResource(R.string.people_members_list), onClick = onOpenMembers))
                if (onAdd != null && role != null) add(ClassicRow.Action("add", stringResource(R.string.roles_add_person_to, role.name), onClick = onAdd))
                if (onAddMember != null && role != null) add(ClassicRow.Action("add-member", stringResource(R.string.roles_add_member, role.name), onClick = onAddMember))
                when {
                    inGroup.isEmpty() -> add(ClassicRow.Line("none", when {
                        role != null -> stringResource(R.string.roles_people_none, role.name)
                        roles.isEmpty() && canSetUp -> stringResource(R.string.roles_none_setup)
                        else -> stringResource(R.string.people_none)
                    }))
                    query.isNotBlank() -> add(ClassicRow.Line("found", if (found.isEmpty()) stringResource(R.string.members_no_match)
                        else stringResource(R.string.members_found, found.size), live = true))
                }
                if (now.isNotEmpty()) {
                    add(ClassicRow.Heading("h-now", stringResource(R.string.roles_current_count, now.size)))
                    now.forEach { add(row(it)) }
                }
                if (before.isNotEmpty()) {
                    add(ClassicRow.Heading("h-before", stringResource(R.string.roles_former_count, before.size)))
                    before.forEach { add(row(it)) }
                }
            }
        }
        if (canSetUp) add(ClassicRow.Action("setup", stringResource(R.string.roles_setup_heading), onClick = onSetUp))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(R.string.people_heading))
        if (!everyone.isNullOrEmpty()) TextInput(query, { query = it }, stringResource(R.string.members_search), kind = InputKind.Words)
    }, rows = rows, focusId = returnTo)
}

/**
 * One person in one view: everything they belong to that this person may see (their membership, each role), each
 * opening its own details. Finance, activities and classes join here as they are linked to the same person.
 */
@Composable
internal fun PersonScreen(
    entry: EveryoneEntry,
    notice: Notice?,
    returnTo: String?,
    /** Their money in words (a summary, then each entry), for those who see finance; null: not shown. */
    money: PersonMoney? = null,
    /** The activities they took part in, for those who see activities; null: not shown. */
    activities: PersonActivities? = null,
    /** The classes they teach (true) or learn in, for those who see classes; null: not shown. */
    classes: kotlin.collections.List<Pair<mv.mns.ngo.data.SchoolClass, Boolean>>? = null,
    onOpenMember: () -> Unit,
    onOpenRole: (PeopleRole) -> Unit,
    onBack: () -> Unit
) {
    var showActivities by rememberSaveable(entry.id) { mutableStateOf(false) }
    var showMoney by rememberSaveable(entry.id) { mutableStateOf(false) }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Heading("h-belongs", stringResource(R.string.people_belongs_heading)))
        entry.member?.let { m ->
            add(ClassicRow.Item("member", when {
                m.current && m.joinedOn.isNotEmpty() -> stringResource(R.string.people_member_since, Dates.shown(m.joinedOn))
                m.current -> stringResource(R.string.people_member)
                m.leftOn.isNotEmpty() -> stringResource(R.string.people_member_left, Dates.shown(m.leftOn))
                else -> stringResource(R.string.people_former_member)
            }, clickLabel = stringResource(R.string.people_open_members), onClick = onOpenMember))
        }
        entry.roles.forEach { (role, person) ->
            add(ClassicRow.Item(role.id, when {
                person.current && person.since.isNotEmpty() -> stringResource(R.string.roles_status_since, role.name, Dates.shown(person.since))
                person.current -> stringResource(R.string.roles_status_current, role.name)
                person.until.isNotEmpty() -> stringResource(R.string.roles_status_until, role.name, Dates.shown(person.until))
                else -> stringResource(R.string.roles_status_former, role.name)
            }, clickLabel = stringResource(R.string.org_open)) { onOpenRole(role) })
        }
        entry.contacts.forEach { c ->
            add(ClassicRow.Line("contact-" + c.id, stringResource(R.string.people_contact_line, c.described)))
        }
        // What they took part in and their money, each a count and a summary first, the list opened with one button.
        if (!classes.isNullOrEmpty()) {
            add(ClassicRow.Heading("h-classes", pluralStringResource(R.plurals.people_classes, classes.size, classes.size)))
            classes.forEach { (c, teaches) ->
                add(ClassicRow.Line("class-" + c.id, stringResource(if (teaches) R.string.people_class_teaches else R.string.people_class_learns, c.name)))
            }
        }
        if (activities != null) addAll(mv.mns.ngo.ui.activities.memberActivityRows(activities.list, activities.settings, showActivities) { showActivities = it })
        if (money != null && money.entries.isNotEmpty()) {
            add(ClassicRow.Heading("h-money", pluralStringResource(R.plurals.member_money_heading, money.entries.size, money.entries.size)))
            money.summary?.let { add(ClassicRow.Line("money-summary", it)) }
            add(ClassicRow.Action("money-show", stringResource(if (showMoney) R.string.section_hide_entries else R.string.section_show_entries)) {
                showMoney = !showMoney
            })
            if (showMoney) money.entries.forEach { (id, words) -> add(ClassicRow.Line("money-$id", words)) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.roles_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(entry.name) }, rows = rows, focusId = returnTo)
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
        add(ClassicRow.Action("back", stringResource(R.string.roles_back_to, person.name), enabled = !busy, onClick = onBack))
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
    onSave: (name: String, current: Boolean, since: String, until: String, answers: Map<String, Any?>, same: SameCandidate?) -> Unit,
    onCancel: () -> Unit,
    /** Everyone else in the register this person may see (members, other roles): someone new with one of their names is asked "Same person?". */
    elsewhere: kotlin.collections.List<SameCandidate> = emptyList()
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
    // Someone new with the name of someone already in the register: asked whether they are the same person, never joined by itself.
    var asking by remember { mutableStateOf<kotlin.collections.List<SameCandidate>>(emptyList()) }
    var someoneElse by rememberSaveable { mutableStateOf<String?>(null) }
    val askFocus = remember { FocusRequester() }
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
            existing == null && !fromMembers && someoneElse != SamePeople.simple(name) &&
                SamePeople.named(elsewhere, name).also { asking = it }.isNotEmpty() -> summary = null
            else -> { summary = null; asking = emptyList(); onSave(name, current, since, until, answers.toMap(), null) }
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
        if (asking.isNotEmpty()) {
            // Same person? Each one found with that name, said with what they belong to; or someone else.
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusText(stringResource(R.string.people_same_question, name.trim()), isError = false,
                        modifier = Modifier.focusRequester(askFocus))
                    asking.forEach { c ->
                        Button(onClick = { asking = emptyList(); onSave(c.name, current, since, until, answers.toMap(), c) }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.people_same_yes, c.described))
                        }
                    }
                    OutlinedButton(onClick = { someoneElse = SamePeople.simple(name); asking = emptyList(); save() }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.people_same_no))
                    }
                }
            }
            LaunchedEffect(asking) { runCatching { askFocus.requestFocus() } }
        }
        Button(onClick = { save() }, enabled = !busy && asking.isEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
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

/** A person's money as their page says it: the summary line, and each entry's words by id. */
internal data class PersonMoney(val summary: String?, val entries: kotlin.collections.List<Pair<String, String>>)

/** The activities a person took part in, and how the organisation shows activities in lists. */
internal data class PersonActivities(val list: kotlin.collections.List<mv.mns.ngo.data.Activity>, val settings: mv.mns.ngo.data.ActivitySettings)

/**
 * The money paid to or received from [entry], live: through the finance contacts linked to them, or the contact itself
 * when it is linked to no one. Approved entries only, as on a member's page. Null while loading or when not seen.
 */
@Composable
private fun personMoney(orgId: String, entry: EveryoneEntry, canSee: Boolean): PersonMoney? {
    if (!canSee || entry.contacts.isEmpty()) return null
    val finance = remember { mv.mns.ngo.data.FinanceSource() }
    var entries by remember(entry.id) { mutableStateOf<kotlin.collections.List<mv.mns.ngo.data.FinanceEntry>?>(null) }
    var settings by remember { mutableStateOf<mv.mns.ngo.data.FinanceSettings?>(null) }
    LaunchedEffect(entry.id) {
        val flow = if (entry.contactOnly) finance.watchForContact(orgId, entry.contacts.first().id) else finance.watchForPerson(orgId, entry.id)
        flow.collect { entries = it.getOrNull() }
    }
    LaunchedEffect(orgId) { finance.watchSettings(orgId).collect { a -> a.getOrNull()?.let { settings = it } } }
    val s = settings ?: return null
    val list = entries ?: return null
    return PersonMoney(mv.mns.ngo.ui.finance.moneySummary(list, s), list.map { e -> e.id to mv.mns.ngo.ui.finance.entryForMember(e, s, entry.member) })
}

/** The activities [entry] took part in, live, for those who see activities: as a member, or as a guest chosen from People. */
@Composable
private fun personActivities(orgId: String, entry: EveryoneEntry, canSee: Boolean): PersonActivities? {
    if (!canSee || entry.contactOnly) return null
    val source = remember { mv.mns.ngo.data.ActivitiesSource() }
    var list by remember(entry.id) { mutableStateOf<kotlin.collections.List<mv.mns.ngo.data.Activity>?>(null) }
    var settings by remember { mutableStateOf(mv.mns.ngo.data.ActivitySettings()) }
    LaunchedEffect(entry.id) { source.watchForPerson(orgId, entry.id).collect { list = it.getOrNull() } }
    LaunchedEffect(orgId) { source.watchSettings(orgId).collect { a -> a.getOrNull()?.let { settings = it } } }
    return list?.let { PersonActivities(it, settings) }
}

/** The classes [entry] teaches or learns in, read once when their page opens, for those who see classes. */
@Composable
private fun personClasses(orgId: String, entry: EveryoneEntry, canSee: Boolean): kotlin.collections.List<Pair<mv.mns.ngo.data.SchoolClass, Boolean>>? {
    if (!canSee || entry.contactOnly) return null
    var found by remember(entry.id) { mutableStateOf<kotlin.collections.List<Pair<mv.mns.ngo.data.SchoolClass, Boolean>>?>(null) }
    LaunchedEffect(entry.id) {
        // A member is in classes by their member key; someone in People by their person key.
        val keys = setOf(mv.mns.ngo.data.ClassPerson.keyFor(entry.id, null, ""), mv.mns.ngo.data.ClassPerson.keyForPerson(entry.id))
        found = mv.mns.ngo.data.ClassesSource().classesOf(orgId, keys).getOrNull()
    }
    return found
}

/** What someone belongs to, as far as this person may see: "Member; Volunteers until 30 Jun 2026; Finance contact". */
@Composable
internal fun groupWords(entry: EveryoneEntry): String = (listOfNotNull(entry.member?.let {
    stringResource(if (it.current) R.string.people_member else R.string.people_former_member)
}) + entry.roles.map { (r, p) ->
    when {
        p.current -> r.name
        p.until.isNotEmpty() -> stringResource(R.string.people_role_until, r.name, Dates.shown(p.until))
        else -> stringResource(R.string.people_role_stopped, r.name)
    }
} + listOfNotNull(stringResource(R.string.people_contact).takeIf { entry.contacts.isNotEmpty() })).joinToString("; ")

/** Someone already in the register, offered when someone new has their name: their id, name, what they belong to, and whether a member. */
data class SameCandidate(val id: String, val name: String, val belongs: String, val member: Boolean) {
    /** "Aminath Ali (Member; Volunteers)". */
    val described: String get() = if (belongs.isEmpty()) name else "$name ($belongs)"
}

object SamePeople {
    /** A name as compared: case, spaces around and between words aside. */
    fun simple(name: String): String = name.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")

    /** Those in [elsewhere] with [name]; nobody for an empty name. */
    fun named(elsewhere: kotlin.collections.List<SameCandidate>, name: String): kotlin.collections.List<SameCandidate> =
        simple(name).takeIf { it.isNotEmpty() }?.let { n -> elsewhere.filter { simple(it.name) == n } }.orEmpty()
}
