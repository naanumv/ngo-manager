package mv.mns.ngo.ui.access

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.ui.people.Findable
import mv.mns.ngo.ui.people.PersonFindPage
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.GroupPosition
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.NoticeAudience
import mv.mns.ngo.data.OfficeHolder
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.rememberLiveForm
import mv.mns.ngo.data.PastPerson
import mv.mns.ngo.data.GroupTerm
import mv.mns.ngo.data.Places
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.UnsavedChangesPage
import mv.mns.ngo.ui.spoken

/** "Set up by Executive committee. 5 people. Temporary, until 31 Dec 2026." for the list of groups. */
@Composable
private fun groupDetail(group: Group, all: List<Group>, count: Int): String = listOfNotNull(
    group.parent?.let { p -> all.firstOrNull { it.id == p } }?.let { stringResource(R.string.group_set_up_by, it.name) },
    pluralStringResource(R.plurals.groups_people, count, count),
    when {
        group.closed -> stringResource(R.string.group_is_closed)
        group.temporary && group.endsOn.isNotEmpty() -> stringResource(R.string.group_temporary_until, Dates.shown(group.endsOn))
        group.temporary -> stringResource(R.string.group_temporary)
        else -> null
    },
    group.purpose.ifBlank { null }
).joinToString(". ")

/**
 * The organisation's groups as a ladder: each after the group that set it up, said with it
 * ("Report committee. Set up by Executive committee"); closed groups last. [returnTo] is the group
 * just worked on, so focus goes back to it. A classic Android list (like Members), so a screen
 * reader always hears the counts as they are, even when they arrive after the list (owner,
 * 2026-10-27: "0 people" was heard while the screen showed 9).
 */
@Composable
fun GroupsScreen(
    groups: List<Group>,
    canAdd: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: () -> Unit,
    onOpen: (Group) -> Unit,
    onBack: () -> Unit,
    /** How many people are in each group (by id): added, and holding its organisation positions. */
    counts: Map<String, Int> = emptyMap(),
    /** Whether this person sets groups up: only then are the words about setting up shown. */
    forManagers: Boolean = true,
    /** The groups this person is in, said as theirs. */
    mine: Set<String> = emptySet()
) {
    val openLabel = stringResource(R.string.org_open)
    val youServe = stringResource(R.string.group_you_serve)
    val rows = buildList {
        if (forManagers) add(ClassicRow.Line("intro", stringResource(R.string.groups_intro)))
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (groups.isEmpty()) {
            add(ClassicRow.Line("none", stringResource(R.string.groups_none), tone = ClassicRow.EMPTY))
        } else {
            val open = groups.count { !it.closed }
            add(ClassicRow.Heading("count", pluralStringResource(R.plurals.groups_count, open, open)))
            Group.inLadderOrder(groups).forEach { (group, _) ->
                add(ClassicRow.Item(group.id, group.shownName, listOfNotNull(youServe.takeIf { group.id in mine },
                    groupDetail(group, groups, counts[group.id] ?: group.people.size)).joinToString(". "), openLabel) { onOpen(group) })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(R.string.groups_heading))
        if (canAdd) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.groups_add))
            }
        }
    }, rows = rows, focusId = returnTo)
}

/** Someone who can be put in a group: from the register and/or with app access. */
data class GroupCandidate(val key: String, val name: String, val memberId: String?, val email: String?,
                          /** What tells them from another of the same name (their member number, or their groups), if anything. */
                          val about: String? = null,
                          /** Someone in People who is not a member (a volunteer, a teacher): the person they are, never a bare name. */
                          val personId: String? = null) {
    val words: String get() = listOfNotNull(name, about, email?.takeIf { it != name }).joinToString(", ")
}

/**
 * A group's set-up form, for those who may change it (or add one): who is in it and in which
 * position, what it is for, which group set it up, how long it lasts, what it can do in the app
 * (never more than the group above), who served before, and who else may see its work.
 * [aboveOptions]: the groups that may set this one up; [topAllowed]: whether it may also be at the
 * top, set up by none (for those who manage the whole organisation); [limit]: what the group
 * above can reach (null at the top). [people]: who can be added; [watchers]: who may be made a monitor.
 * [orgPositions]: the organisation's positions this group may use (not used by another group),
 * and [holders] who holds which: they are in the group by holding it. [allPositions]: every organisation position,
 * whose holders may be made monitors.
 */
@Composable
fun GroupPage(
    existing: Group?,
    all: List<Group>,
    aboveOptions: List<Group>,
    topAllowed: Boolean,
    limit: (String?) -> List<String>?,
    people: List<GroupCandidate>,
    watchers: List<Pair<String, String>>,
    busy: Boolean,
    notice: Notice?,
    onSave: (Group) -> Unit,
    onCancel: () -> Unit,
    orgPositions: List<Position> = emptyList(),
    holders: List<OfficeHolder> = emptyList(),
    allPositions: List<Position> = emptyList(),
    today: String = Conditions.today(),
    /** Whether the organisation has Meetings (then how they run is set here). */
    meetingsOn: Boolean = false,
    /** Whether the organisation has the notice board (then who posts the group's notices is set here). */
    noticesOn: Boolean = false,
    /** Whether the organisation has Policies (then who keeps the group's rules is set here). */
    rulesOn: Boolean = false,
    /** Those who held the group's organisation positions before, with dates. */
    positionPast: List<PastPerson> = emptyList(),
    onRemovePositionPast: ((PastPerson) -> Unit)? = null,
    /** The member form and the members register, for choosing which members a group of all members takes (null: not offered). */
    memberForm: mv.mns.ngo.data.MemberForm? = null,
    register: List<mv.mns.ngo.data.Person> = emptyList(),
    /** Told the group this page now starts from, when someone else's change is taken in while it is open. */
    onBase: (Group) -> Unit = {},
    /** The organisation has Tasks (platform set-up): only then is who gives tasks offered (owner, 2026-12-21). */
    tasksOn: Boolean = true,
    /** The organisation has Messages: then its chat and who in it writes to its people are set here (owner, 2026-12-28). */
    messagesOn: Boolean = false
) {
    var draft by remember { mutableStateOf(existing ?: Group(Group.newId(), "", parent = if (topAllowed) null else aboveOptions.firstOrNull()?.id)) }
    // Choosing which members a group of all members takes, by their answers, as the members list is filtered.
    var choosingMembers by remember { mutableStateOf(false) }
    if (choosingMembers && memberForm != null) {
        val today = Conditions.today()
        mv.mns.ngo.ui.members.MemberFilterPage(stringResource(R.string.group_which_members), memberForm, memberForm.listFields,
            mv.mns.ngo.data.MemberFilter(conditions = draft.memberConditions),
            count = { f -> register.count { p -> p.current && f.copy(who = mv.mns.ngo.data.MemberFilter.CURRENT).matches(memberForm, p, p.listValues, today) } },
            choicesFor = { field -> (field.choices + field.choiceGroups.values.flatten()).distinct().map { it to field.shownChoice(it) } },
            onDone = { f -> draft = draft.copy(memberConditions = f.conditions); choosingMembers = false },
            onCancel = { choosingMembers = false })
        return
    }
    // As it was opened: leaving with anything changed asks first, so nothing is lost by going back before Save.
    var startDraft by remember { mutableStateOf(draft) }
    // Live, like every form (LiveForm): someone else's change to this group reaches this page at once.
    val live = rememberLiveForm(existing, unchangedHere = { draft == startDraft }) { g -> draft = g; startDraft = g; onBase(g) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    // Adding people on a page with one search box: members, those with access and everyone in People (owner, 2026-12-06).
    var findingPeople by rememberSaveable { mutableStateOf(false) }
    var backFromFinding by remember { mutableStateOf(false) }
    var lastAdded by remember { mutableStateOf<String?>(null) }
    val addPeopleFocus = remember { FocusRequester() }
    var editingPosition by remember { mutableStateOf<GroupPosition?>(null) }
    var confirmingClose by rememberSaveable { mutableStateOf(false) }
    var confirmingTerm by rememberSaveable { mutableStateOf(false) }
    var newTermName by rememberSaveable { mutableStateOf("") }
    var newTermFrom by rememberSaveable { mutableStateOf("") }
    // Who goes on into the new term, ticked one by one (everyone at first).
    var goOn by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val nameFocus = remember { InputFocus() }
    val reach = limit(draft.parent)
    val limitReason = stringResource(R.string.group_limit_reason)
    var editingTemplate by rememberSaveable { mutableStateOf(false) }
    // The part of the set-up open (null: the short page of parts). A new group starts with its profile.
    var part by rememberSaveable { mutableStateOf(if (existing == null) PART_PROFILE else null) }
    // Coming back from a part, focus returns to it.
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    // Kept apart from the number, so clearing the number while typing does not hide the box.
    var quorumKind by rememberSaveable { mutableStateOf(when {
        draft.quorum.value <= 0 -> ""
        draft.quorum.percent -> "percent"
        else -> "number"
    }) }
    // The places someone holds in the group: its own positions and the organisation's it uses.
    val places = draft.positions.map { it.id to it.name } + orgPositions.filter { it.id in draft.orgPositions }.map { it.id to it.name }
    // For chairs, minute takers and planners: a position held by several is offered whole and by
    // each holder ("Additional board member: Ali"), so one of them can be chosen.
    val allWord = stringResource(R.string.group_place_all)
    // Anyone in the group first, for a group whose people are listed (not one of all members).
    val anyone = if (draft.allMembers) emptyList() else listOf(Places.EVERYONE to stringResource(R.string.group_place_anyone))
    val rolePlaces = anyone + places.flatMap { (id, name) ->
        val holding = (draft.people.filter { it.position == id }.mapNotNull { p -> p.email?.let { it to p.name } } +
            holders.filter { it.positionId == id && id in draft.orgPositions }.map { it.email to it.name }).distinctBy { it.first }
        if (holding.size < 2) listOf(id to name)
        else listOf(id to "$name ($allWord ${holding.size})") + holding.map { (email, person) -> Places.holder(id, email) to "$name: $person" }
    }
    /** [picked] in the list's order; a whole position chosen makes its single holders unneeded. */
    fun rolesOf(picked: Set<String>): List<String> = if (Places.EVERYONE in picked) listOf(Places.EVERYONE)
        else rolePlaces.map { it.first }.filter { it in picked }
            .let { chosen -> chosen.filter { Places.emailOf(it) == null || Places.positionOf(it) !in chosen } }

    if (editingTemplate) {
        BackHandler { editingTemplate = false }
        // The preview uses the group's own people: those added and those in by position.
        val sampleNames = draft.people.map { it.name } + draft.byPosition(holders).map { it.name }
        // Left as the default, it stays the default (and follows the app's language).
        val default = mv.mns.ngo.ui.meetings.defaultMinutesTemplate(draft.offerAbstain)
        mv.mns.ngo.ui.meetings.MinutesTemplateArea(mv.mns.ngo.ui.meetings.minutesTemplateOf(draft.minutesTemplate, draft.offerAbstain),
            draft.name.ifBlank { stringResource(R.string.groups_add) }, sampleNames,
            onDone = { draft = draft.copy(minutesTemplate = it.takeIf { t -> t != default }); editingTemplate = false },
            onDefault = { draft = draft.copy(minutesTemplate = null); editingTemplate = false },
            onCancel = { editingTemplate = false })
        return
    }

    editingPosition?.let { position ->
        BackHandler { editingPosition = null }
        GroupPositionPage(position, draft.positions.filter { it.id != position.id }, reach, limitReason,
            onSave = { saved ->
                draft = draft.copy(positions = if (draft.positions.any { it.id == saved.id }) draft.positions.map { if (it.id == saved.id) saved else it }
                    else draft.positions + saved)
                editingPosition = null
            },
            onRemove = {
                draft = draft.copy(positions = draft.positions.filter { it.id != position.id },
                    people = draft.people.map { if (it.position == position.id) it.copy(position = null) else it }).withoutPlace(position.id)
                editingPosition = null
            },
            onCancel = { editingPosition = null })
        return
    }

    if (findingPeople) {
        val done = { findingPeople = false; lastAdded = null; backFromFinding = true }
        // Not in the group yet: by key, or (someone in People) as the person they are.
        val notIn = people.filter { c -> draft.people.none { it.key == c.key || (c.personId != null && it.personId == c.personId) } }
        PersonFindPage(
            heading = stringResource(R.string.group_add_people),
            all = notIn.map { Findable(it.key, it.name, listOfNotNull(it.about, it.email?.takeIf { e -> e != it.name }).joinToString(", ").ifEmpty { null },
                first = it.memberId != null) },
            firstHeading = stringResource(R.string.group_find_members),
            restHeading = stringResource(R.string.group_find_others),
            elsewhereHeading = stringResource(R.string.find_maybe_elsewhere),
            addNew = R.string.group_find_add_new,
            onPick = { f ->
                notIn.firstOrNull { it.key == f.key }?.let { c ->
                    draft = draft.copy(people = draft.people + GroupPerson(c.key, c.name, c.memberId, c.email, since = today, personId = c.personId))
                    lastAdded = c.name
                }
            },
            // Someone new: a person in People ("In our committees") once the group is saved, never only a name.
            onNew = { name ->
                val key = GroupPerson.keyFor(null, null, name)
                if (draft.people.none { it.key == key }) draft = draft.copy(people = draft.people + GroupPerson(key, name, since = today))
                lastAdded = name
            },
            onCancel = done,
            keepsOpen = true,
            said = lastAdded?.let { stringResource(R.string.group_find_added, it) }
        )
        return
    }
    LaunchedEffect(backFromFinding) { if (backFromFinding) { runCatching { addPeopleFocus.requestFocus() }; backFromFinding = false } }

    fun save() {
        nameError = when {
            draft.name.isBlank() -> R.string.error_group_name
            all.any { it.id != draft.id && it.name.trim().equals(draft.name.trim(), ignoreCase = true) } -> R.string.error_group_exists
            else -> null
        }
        // A name to fix: its part opens, with the field said and focused.
        if (nameError != null) part = PART_PROFILE else onSave(draft.copy(name = draft.name.trim(), purpose = draft.purpose.trim()))
    }
    val edit = !busy

    part?.let { open ->
        val done = { backFrom = open; part = null }
        BackHandler(onBack = done)
        Page(top = { Heading(stringResource(partTitle(open))) }) {
            when (open) {
                PART_PROFILE -> {
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextInput(draft.name, { draft = draft.copy(name = it); nameError = null }, stringResource(R.string.group_name),
                                error = nameError?.let { stringResource(it) }, help = stringResource(R.string.group_name_help), enabled = edit, focus = nameFocus)
                            mv.mns.ngo.ui.OtherNamesInput(draft.names, { draft = draft.copy(names = it) }, enabled = edit)
                            TextInput(draft.purpose, { draft = draft.copy(purpose = it) }, stringResource(R.string.group_description),
                                kind = InputKind.Lines, help = stringResource(R.string.group_description_help), enabled = edit)
                        }
                    }
                    LaunchedEffect(nameError) { if (nameError != null) nameFocus.request() }
                    Section {
                        DropDownChoice(
                            stringResource(R.string.group_above),
                            (if (topAllowed || draft.parent == null) listOf("" to stringResource(R.string.group_above_none)) else emptyList()) +
                                aboveOptions.map { it.id to it.name },
                            draft.parent.orEmpty(),
                            enabled = edit
                        ) { draft = draft.copy(parent = it.ifEmpty { null }) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CheckRow(stringResource(R.string.group_temporary_title), stringResource(R.string.group_temporary_help), draft.temporary, edit) {
                            draft = draft.copy(temporary = it, endsOn = if (it) draft.endsOn else "")
                        }
                        if (draft.temporary) {
                            DateChoice(stringResource(R.string.group_ends_on), draft.endsOn.ifEmpty { null }, enabled = edit) { draft = draft.copy(endsOn = it.orEmpty()) }
                        }
                    }
                    // Everyone in the organisation (a General Assembly), and how many must be present.
                    Section {
                        CheckRow(stringResource(R.string.group_all_members_title), stringResource(R.string.group_all_members_help), draft.allMembers, edit) {
                            draft = draft.copy(allMembers = it)
                        }
                        // Which members (owner, 2026-12-20): every member, or those whose answers match (General members, say).
                        if (draft.allMembers && memberForm != null) {
                            val rule = if (draft.memberConditions.isEmpty()) stringResource(R.string.group_which_members_all)
                                else mv.mns.ngo.ui.members.filterSummary(mv.mns.ngo.data.MemberFilter(conditions = draft.memberConditions), memberForm)
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.group_which_members_now, rule), style = MaterialTheme.typography.bodyLarge)
                                OutlinedButton(onClick = { choosingMembers = true }, enabled = edit, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                    Text(stringResource(R.string.group_which_members_choose))
                                }
                                if (draft.memberConditions.isNotEmpty()) OutlinedButton(onClick = { draft = draft.copy(memberConditions = emptyList()) },
                                    enabled = edit, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                    Text(stringResource(R.string.group_which_members_every))
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DropDownChoice(stringResource(R.string.group_quorum), listOf("" to stringResource(R.string.group_quorum_none),
                            "percent" to stringResource(R.string.group_quorum_percent), "number" to stringResource(R.string.group_quorum_number)),
                            quorumKind, edit) { kind ->
                            quorumKind = kind
                            draft = draft.copy(quorum = when (kind) {
                                "" -> mv.mns.ngo.data.Quorum()
                                "percent" -> mv.mns.ngo.data.Quorum(draft.quorum.value.takeIf { it > 0 } ?: 50, percent = true)
                                else -> mv.mns.ngo.data.Quorum(draft.quorum.value.takeIf { it > 0 } ?: 1, percent = false)
                            })
                        }
                        if (quorumKind.isNotEmpty()) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                TextInput(draft.quorum.value.takeIf { it > 0 }?.toString().orEmpty(), { typed ->
                                    draft = draft.copy(quorum = draft.quorum.copy(value = typed.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0))
                                }, stringResource(if (draft.quorum.percent) R.string.group_quorum_percent_value else R.string.group_quorum_number_value),
                                    kind = InputKind.Number, enabled = edit)
                            }
                        }
                    }
                }
                PART_PEOPLE -> {
                    if (draft.allMembers) {
                        Text(stringResource(R.string.group_all_members_title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                    } else {
                        // Who is in it (added and by position), then those added, each with a drop-down for their
                        // position in the group (or taking them out).
                        val count = draft.people.size + draft.byPosition(holders).size
                        SectionTitle(pluralStringResource(R.plurals.group_people_count, count, count))
                        Section {
                            if (draft.people.isEmpty()) {
                                Text(stringResource(if (count > 0) R.string.group_people_by_position_only else R.string.group_people_empty),
                                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                            }
                            draft.people.sortedBy { it.name.lowercase() }.forEachIndexed { index, person -> key(person.key) {
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                DropDownChoice(
                                    listOfNotNull(person.name, person.email?.takeIf { it != person.name }).joinToString(", "),
                                    listOf("" to stringResource(R.string.group_no_position)) + draft.positions.map { it.id to it.name } +
                                        listOf(REMOVE to stringResource(R.string.group_take_out)),
                                    person.position.orEmpty(),
                                    enabled = edit
                                ) { chosen ->
                                    // Taken out, they are kept among the past people, with their dates.
                                    draft = if (chosen == REMOVE) draft.without(person, today)
                                    else draft.copy(people = draft.people.map { if (it.key == person.key) it.copy(position = chosen.ifEmpty { null }) else it })
                                }
                            } }
                        }
                        Section {
                            OutlinedButton(onClick = { findingPeople = true }, enabled = edit,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(8.dp).focusRequester(addPeopleFocus)) {
                                Text(stringResource(R.string.group_add_people))
                            }
                        }
                    }
                    // The organisation's own positions this group uses: whoever holds one is in the group by it.
                    val usedOrgPositions = orgPositions.filter { it.id in draft.orgPositions }
                    if (orgPositions.isNotEmpty() || usedOrgPositions.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.group_org_positions_heading))
                        Section {
                            MultiDropDownChoice(stringResource(R.string.group_org_positions), orgPositions.map { it.id to it.name },
                                draft.orgPositions.toSet(), enabled = edit) { picked ->
                                val kept = orgPositions.map { it.id }.filter { it in picked }
                                // A position added that usually chairs or plans starts chosen for it (changeable below).
                                val added = orgPositions.filter { it.id in kept && it.id !in draft.orgPositions }
                                draft = (draft.orgPositions - kept.toSet()).fold(draft.copy(orgPositions = kept)) { g, gone -> g.withoutPlace(gone) }
                                draft = draft.copy(positionsLeftOut = draft.positionsLeftOut.filter { it.substringBefore('|') in kept })
                                draft = draft.copy(chairs = draft.chairs + added.filter { it.chairsMeetings }.map { it.id },
                                    planners = draft.planners + added.filter { it.plansMeetings }.map { it.id })
                            }
                            usedOrgPositions.forEach { position -> key(position.id) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                val held = holders.filter { it.positionId == position.id }.distinctBy { it.email }
                                if (held.size > 1) {
                                    // A position held by several: who of them serve here (owner, 2026-12-22), all at first.
                                    MultiDropDownChoice(stringResource(R.string.group_position_holders_in, position.name), held.map { it.email to it.name },
                                        held.map { it.email }.filter { "${position.id}|$it" !in draft.positionsLeftOut }.toSet(), enabled = edit) { picked ->
                                        draft = draft.copy(positionsLeftOut = draft.positionsLeftOut.filter { !it.startsWith("${position.id}|") } +
                                            held.filter { it.email !in picked }.map { "${position.id}|${it.email}" })
                                    }
                                } else {
                                    val names = held.map { it.name }
                                    Text(stringResource(R.string.group_by_position, position.name,
                                        if (names.isEmpty()) stringResource(R.string.group_position_empty) else names.joinToString(", ")),
                                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(16.dp))
                                }
                            } }
                        }
                    }
                    // Positions in the group: each opens its own page (name and what it can do).
                    SectionTitle(stringResource(R.string.group_positions_heading))
                    Section {
                        if (draft.positions.isEmpty()) {
                            Text(stringResource(R.string.group_positions_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                        }
                        draft.positions.forEachIndexed { index, position -> key(position.id) {
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val holding = draft.people.filter { it.position == position.id }.map { it.name }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .clickable(onClickLabel = stringResource(R.string.org_open), role = Role.Button) { editingPosition = position }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(position.name, style = MaterialTheme.typography.titleMedium)
                                Text(listOf(
                                    if (holding.isEmpty()) stringResource(R.string.group_position_empty) else holding.joinToString(", "),
                                    permissionsWords(position.permissions)
                                ).joinToString(". "), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } }
                    }
                    OutlinedButton(onClick = { editingPosition = GroupPosition(GroupPosition.newId(), "") }, enabled = edit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.group_position_add)) }
                }
                PART_APP -> {
                    // In the app: often nothing, as a committee is people; positions may still give something.
                    Text(stringResource(R.string.group_permissions_help), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                    PermissionChecks(draft.permissions, enabled = edit, limit = reach, limitReason = limitReason) {
                        draft = draft.copy(permissions = Permission.withIncluded(it))
                    }
                }
                PART_MEETINGS -> {
                    Section {
                        if (rolePlaces.isEmpty()) {
                            Text(stringResource(R.string.group_meetings_no_places), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                        } else {
                            MultiDropDownChoice(stringResource(R.string.group_planners), rolePlaces, draft.planners.toSet(), enabled = edit) { picked ->
                                draft = draft.copy(planners = rolesOf(picked))
                            }
                            Text(stringResource(R.string.group_planners_help), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MultiDropDownChoice(stringResource(R.string.group_chairs), rolePlaces, draft.chairs.toSet(), enabled = edit) { picked ->
                                draft = draft.copy(chairs = rolesOf(picked))
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MultiDropDownChoice(stringResource(R.string.group_minute_takers), rolePlaces, draft.minuteTakers.toSet(), enabled = edit) { picked ->
                                draft = draft.copy(minuteTakers = rolesOf(picked))
                            }
                            Text(stringResource(R.string.group_recorders_help), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            // In a live meeting the chair calls the names; some groups share that with the minute takers.
                            DropDownChoice(stringResource(R.string.group_live_attendance), listOf(
                                "chair" to stringResource(R.string.group_live_attendance_chair),
                                "both" to stringResource(R.string.group_live_attendance_both)),
                                if (draft.minuteTakersMarkAttendance) "both" else "chair", edit) {
                                draft = draft.copy(minuteTakersMarkAttendance = it == "both")
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            // Abstain: present, voting, taking no side, said openly; on unless a group has no use for it.
                            CheckRow(stringResource(R.string.group_offer_abstain), stringResource(R.string.group_offer_abstain_help),
                                draft.offerAbstain, edit) { draft = draft.copy(offerAbstain = it) }
                            // The kinds of its meetings (reviewer, 2026-12-21): at least one stays ticked; one alone asks nothing.
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(stringResource(R.string.group_meeting_kinds), style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
                            Text(stringResource(R.string.group_meeting_kinds_help), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
                            val meetingKinds = draft.meetingKindsNow
                            Meeting.KINDS.forEach { kind ->
                                CheckRow(mv.mns.ngo.ui.meetings.kindName(kind), null, kind in meetingKinds,
                                    edit && !(meetingKinds.size == 1 && kind in meetingKinds)) { on ->
                                    draft = draft.copy(meetingKinds = Meeting.KINDS.filter { it in (if (on) meetingKinds + kind else meetingKinds - kind) })
                                }
                            }
                            // Import meetings, as the other imports (owner, 2026-12-27): shown only while it is on here.
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            CheckRow(stringResource(R.string.group_meetings_import), stringResource(R.string.group_meetings_import_help),
                                draft.meetingsImportOn, edit) { draft = draft.copy(meetingsImportOn = it) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            // Notices approved by whoever holds a chair place, so a new chair approves with nothing to update.
                            DropDownChoice(stringResource(R.string.group_notice_approval), listOf("no" to stringResource(R.string.group_notice_approval_no),
                                "chairs" to stringResource(R.string.group_notice_approval_chairs)), if (draft.noticeApproval) "chairs" else "no", edit) {
                                draft = draft.copy(noticeApproval = it == "chairs")
                            }
                            Text(stringResource(if (draft.noticeApproval) R.string.group_notice_approval_chairs_help else R.string.group_notice_approval_no_help),
                                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        }
                        if (messagesOn) {
                            // Messages (owner, 2026-12-28): its own chat, and who in it may write to its people privately.
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            CheckRow(stringResource(R.string.group_chat_on), stringResource(R.string.group_chat_on_help), draft.chatOn, edit) { draft = draft.copy(chatOn = it) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropDownChoice(stringResource(R.string.group_messaging), listOf(
                                Group.MESSAGES_OFF to stringResource(R.string.group_messaging_off),
                                Group.MESSAGES_EVERYONE to stringResource(R.string.group_messaging_everyone),
                                Group.MESSAGES_PLACES to stringResource(R.string.group_messaging_chosen)), draft.messaging, edit) { draft = draft.copy(messaging = it) }
                            if (draft.messaging == Group.MESSAGES_PLACES) MultiDropDownChoice(stringResource(R.string.group_messagers_who), rolePlaces,
                                draft.messagers.toSet(), enabled = edit) { picked -> draft = draft.copy(messagers = rolesOf(picked)) }
                            Text(stringResource(R.string.group_messaging_help), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DropDownChoice(stringResource(R.string.group_approval), listOf(Group.MOST to stringResource(R.string.group_approval_most),
                            Group.NO_APPROVAL to stringResource(R.string.group_approval_none)) +
                            places.map { (id, name) -> id to stringResource(R.string.group_approval_by, name) }, draft.approval, edit) {
                            draft = draft.copy(approval = it)
                        }
                        Text(stringResource(when (draft.approval) {
                            Group.MOST -> R.string.group_approval_most_help
                            Group.NO_APPROVAL -> R.string.group_approval_none_help
                            else -> R.string.group_approval_by_help
                        }), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        // Each official meeting starts with this and may choose otherwise; the line under
                        // it says what the choice does.
                        DropDownChoice(stringResource(R.string.group_meetings_audience), audienceChoices(), draft.meetingsAudience, edit) {
                            draft = draft.copy(meetingsAudience = it)
                        }
                        Text(stringResource(if (draft.meetingsAudience == Meeting.EVERYONE) R.string.group_meetings_audience_everyone_help
                            else R.string.group_meetings_audience_group_help, draft.name.ifBlank { stringResource(R.string.group_this) }),
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                    }
                    OutlinedButton(onClick = { editingTemplate = true }, enabled = edit, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(if (draft.minutesTemplate == null) R.string.group_minutes_template_default else R.string.group_minutes_template_own))
                    }
                }
                PART_TASKS -> {
                    // Who gives tasks to its people (owner, 2026-12-18): everyone in it unless it chooses otherwise.
                    Section {
                        DropDownChoice(stringResource(R.string.group_task_givers), listOf(
                            NoticeAudience.EVERYONE_IN to stringResource(R.string.group_task_givers_everyone),
                            NoticeAudience.CHAIRS to stringResource(R.string.group_notice_posters_chairs),
                            NoticeAudience.PLACES to stringResource(R.string.group_notice_posters_places)), draft.taskGivers, edit) {
                            draft = draft.copy(taskGivers = it)
                        }
                        if (draft.taskGivers == NoticeAudience.PLACES) {
                            if (places.isEmpty()) Text(stringResource(R.string.group_meetings_no_places), style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(16.dp))
                            else MultiDropDownChoice(stringResource(R.string.group_task_giver_places), rolePlaces, draft.taskGiverPlaces.toSet(),
                                enabled = edit) { picked -> draft = draft.copy(taskGiverPlaces = rolesOf(picked)) }
                        }
                        Text(stringResource(R.string.group_task_givers_help), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                    }
                }
                PART_NOTICES -> {
                    // Who posts the group's notices, and who they reach unless the one posting chooses otherwise.
                    Section {
                        DropDownChoice(stringResource(R.string.group_notice_posters), listOf(
                            NoticeAudience.CHAIRS to stringResource(R.string.group_notice_posters_chairs),
                            NoticeAudience.EVERYONE_IN to stringResource(R.string.group_notice_posters_everyone),
                            NoticeAudience.PLACES to stringResource(R.string.group_notice_posters_places)), draft.noticePosters, edit) {
                            draft = draft.copy(noticePosters = it)
                        }
                        if (draft.noticePosters == NoticeAudience.PLACES) {
                            if (places.isEmpty()) Text(stringResource(R.string.group_meetings_no_places), style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(16.dp))
                            else MultiDropDownChoice(stringResource(R.string.group_notice_poster_places), rolePlaces, draft.noticePosterPlaces.toSet(),
                                enabled = edit) { picked -> draft = draft.copy(noticePosterPlaces = rolesOf(picked)) }
                        }
                        Text(stringResource(R.string.group_notice_posters_help), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DropDownChoice(stringResource(R.string.group_notices_seen_by), listOf(
                            NoticeAudience.GROUP to stringResource(R.string.notice_audience_group),
                            NoticeAudience.UP to stringResource(R.string.notice_audience_up),
                            NoticeAudience.DOWN to stringResource(R.string.notice_audience_down)), draft.noticesSeenBy, edit) {
                            draft = draft.copy(noticesSeenBy = it)
                        }
                        Text(stringResource(R.string.group_notices_seen_by_help), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CheckRow(stringResource(R.string.group_notices_changed_by_all), stringResource(R.string.group_notices_changed_by_all_help),
                            draft.noticesChangedByAll, edit) { draft = draft.copy(noticesChangedByAll = it) }
                        // The kinds of notice it posts (owner, 2026-12-18): at least one stays ticked.
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(stringResource(R.string.group_notice_kinds), style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
                        val kinds = mv.mns.ngo.data.NoticeKinds.allowed(draft)
                        listOf(mv.mns.ngo.data.NoticeKinds.ANNOUNCEMENT to R.string.notice_kind_announcement,
                            mv.mns.ngo.data.NoticeKinds.FORM to R.string.notice_kind_form,
                            mv.mns.ngo.data.NoticeKinds.CLASSES to R.string.notice_kind_classes).forEach { (kind, words) ->
                            CheckRow(stringResource(words), null, kind in kinds, edit && !(kinds.size == 1 && kind in kinds)) { on ->
                                val picked = if (on) kinds + kind else kinds - kind
                                draft = draft.copy(noticeKinds = if (picked.size == mv.mns.ngo.data.NoticeKinds.ALL.size) emptyList()
                                    else mv.mns.ngo.data.NoticeKinds.ALL.filter { it in picked })
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CheckRow(stringResource(R.string.group_imports_posts), stringResource(R.string.group_imports_posts_help), draft.importsPosts, edit) {
                            draft = draft.copy(importsPosts = it)
                        }
                        if (rulesOn) {
                            // Its rules and procedures are kept by its chairs, or by the positions chosen.
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropDownChoice(stringResource(R.string.group_rule_keepers), listOf(
                                NoticeAudience.CHAIRS to stringResource(R.string.group_notice_posters_chairs),
                                NoticeAudience.PLACES to stringResource(R.string.group_notice_posters_places)), draft.ruleKeepers, edit) {
                                draft = draft.copy(ruleKeepers = it)
                            }
                            if (draft.ruleKeepers == NoticeAudience.PLACES && places.isNotEmpty()) {
                                MultiDropDownChoice(stringResource(R.string.group_rule_keeper_places), rolePlaces, draft.ruleKeeperPlaces.toSet(),
                                    enabled = edit) { picked -> draft = draft.copy(ruleKeeperPlaces = rolesOf(picked)) }
                            }
                            Text(stringResource(R.string.group_rule_keepers_help), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        }
                    }
                }
                PART_PRIVACY -> {
                    // Who else sees the group's work (meetings, decisions, documents, as they come).
                    Section {
                        if (watchers.isNotEmpty()) {
                            MultiDropDownChoice(stringResource(R.string.group_monitors), watchers, draft.monitors.toSet(), enabled = edit) { picked ->
                                draft = draft.copy(monitors = watchers.map { it.first }.filter { it in picked })
                            }
                        }
                        // By position (owner, 2026-11-12): whoever holds it sees the work, and when the holder changes, so
                        // does who sees it, with nobody to update by hand.
                        if (allPositions.isNotEmpty()) {
                            if (watchers.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MultiDropDownChoice(stringResource(R.string.group_monitor_positions), allPositions.map { it.id to it.name },
                                draft.monitorPositions.toSet(), enabled = edit) { picked ->
                                draft = draft.copy(monitorPositions = allPositions.map { it.id }.filter { it in picked })
                            }
                            Text(stringResource(R.string.group_monitor_positions_help), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        }
                        // Only a group set up by another can share with it; a top group has nobody above.
                        if (draft.parent != null) {
                            if (watchers.isNotEmpty() || allPositions.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            CheckRow(stringResource(R.string.group_share_title), stringResource(R.string.group_share_help), draft.shareWithParent, edit) {
                                draft = draft.copy(shareWithParent = it, shareWithAbove = draft.shareWithAbove && it)
                            }
                            // And with every group above (owner, 2026-12-06), for a group with more than one above it.
                            if (draft.shareWithParent && draft.ancestors.size > 1) {
                                CheckRow(stringResource(R.string.group_share_above_title), stringResource(R.string.group_share_above_help), draft.shareWithAbove, edit) {
                                    draft = draft.copy(shareWithAbove = it)
                                }
                            }
                        }
                        if (watchers.isEmpty() && allPositions.isEmpty() && draft.parent == null) {
                            Text(stringResource(R.string.group_privacy_nothing), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                        }
                    }
                }
                PART_TERM -> {
                    // Terms: who served when stays on record (the annual report asks for changes to committees). The
                    // running term said as it really was, by name and first day, moving nobody (owner, 2026-12-06).
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(termWords(draft), style = MaterialTheme.typography.bodyLarge)
                            draft.betweenTermsSince(all)?.let { since ->
                                StatusText(stringResource(R.string.group_between_terms, all.first { it.id == draft.parent }.name, Dates.shown(since)), isError = false)
                            }
                            TextInput(draft.termName, { draft = draft.copy(termName = it) }, stringResource(R.string.group_term_name), kind = InputKind.Words,
                                enabled = edit, help = stringResource(R.string.group_term_name_help))
                        }
                        DateChoice(stringResource(R.string.group_term_started), draft.termStartedOn.ifEmpty { null }, enabled = edit) {
                            draft = draft.copy(termStartedOn = it.orEmpty())
                        }
                        // Terms following the group above's (owner, 2026-12-06), for a group set up by another.
                        draft.parent?.let { p -> all.firstOrNull { it.id == p } }?.let { above ->
                            CheckRow(stringResource(R.string.group_follows_terms, above.name), stringResource(R.string.group_follows_terms_help),
                                draft.followsParentTerms, edit) { draft = draft.copy(followsParentTerms = it) }
                        }
                        Text(stringResource(R.string.group_term_started_help), style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        if (existing != null) Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!confirmingTerm) {
                                OutlinedButton(onClick = { confirmingTerm = true; newTermName = ""; newTermFrom = today; goOn = draft.people.map { it.key } }, enabled = edit,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.group_term_new)) }
                            } else {
                                TextInput(newTermName, { newTermName = it }, stringResource(R.string.group_term_new_name), kind = InputKind.Words,
                                    enabled = edit, help = stringResource(R.string.group_term_name_help))
                                DateChoice(stringResource(R.string.group_term_new_from), newTermFrom, enabled = edit) { it?.let { d -> newTermFrom = d } }
                                Text(stringResource(R.string.group_term_new_help), style = MaterialTheme.typography.bodyLarge)
                                // Who goes on, one by one (owner, 2026-12-06), each said with their position.
                                draft.people.sortedBy { it.name.lowercase() }.forEach { p -> key(p.key) {
                                    mv.mns.ngo.ui.CheckRow(p.name, draft.positions.firstOrNull { it.id == p.position }?.name, p.key in goOn, edit) { on ->
                                        goOn = if (on) goOn + p.key else goOn - p.key
                                    }
                                } }
                                Button(onClick = { confirmingTerm = false; draft = draft.newTerm(newTermFrom, newTermName, goOn.toSet()) }, enabled = edit,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                    Text(pluralStringResource(R.plurals.group_term_start_with, goOn.size, goOn.size))
                                }
                                OutlinedButton(onClick = { confirmingTerm = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                    Text(stringResource(R.string.cancel))
                                }
                            }
                        }
                    }
                    EarlierTerms(draft.terms, edit, onChange = { draft = draft.copy(terms = it.sortedWith(GroupTerm.ORDER)) })
                    PastPeople(draft.past, positionPast, edit, onRemovePositionPast) { gone -> draft = draft.copy(past = draft.past - gone) }
                }
            }
            // Back to the parts; nothing is saved until Save there.
            Button(onClick = done, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.group_part_done))
            }
        }
        return
    }

    // The set-up as a short page of its parts, each saying what it holds, then Save.
    val count = draft.people.size + draft.byPosition(holders).size
    fun placeNames(ids: List<String>) = rolePlaces.filter { it.first in ids }.joinToString(", ") { it.second }
    val changed = draft != startDraft
    val leave: () -> Unit = { if (changed) leaving = true else onCancel() }
    if (leaving) {
        UnsavedChangesPage(draft.name.ifBlank { stringResource(R.string.groups_add) }, busy, notice, heading = { Heading(it) },
            onSave = { leaving = false; save() }, onLeave = onCancel, onStay = { leaving = false })
        return
    }
    BackHandler(enabled = !busy, onBack = leave)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        addAll(live.rows(busy))
        // Said with the button's own word: Add for a new group, Save for one already there (reviewer, 2026-12-21).
        if (changed && live.theirs == null) add(ClassicRow.Line("unsaved",
            if (existing == null) stringResource(R.string.unsaved_new_line, stringResource(R.string.access_add_button)) else stringResource(R.string.unsaved_line)))
        if (draft.closed) add(ClassicRow.Line("closed", stringResource(R.string.group_closed_note)))
        val openLabel = stringResource(R.string.org_open)
        add(ClassicRow.Item(PART_PROFILE, stringResource(R.string.group_part_profile), listOfNotNull(draft.name.ifBlank { null },
            draft.parent?.let { p -> all.firstOrNull { it.id == p } }?.let { stringResource(R.string.group_set_up_by, it.name) },
            stringResource(R.string.group_all_members_title).takeIf { draft.allMembers }).joinToString(". ").ifEmpty { null }, openLabel) {
            part = PART_PROFILE
        })
        add(ClassicRow.Item(PART_PEOPLE, stringResource(R.string.group_part_people),
            if (draft.allMembers) stringResource(R.string.group_all_members_title)
            else pluralStringResource(R.plurals.group_people_count, count, count) + ". " +
                pluralStringResource(R.plurals.group_positions_count, draft.positions.size, draft.positions.size), openLabel) { part = PART_PEOPLE })
        add(ClassicRow.Item(PART_APP, stringResource(R.string.group_part_app), permissionsWords(draft.permissions), openLabel) { part = PART_APP })
        if (meetingsOn) {
            add(ClassicRow.Item(PART_MEETINGS, stringResource(R.string.group_part_meetings), listOfNotNull(
                placeNames(draft.planners).ifBlank { null }?.let { stringResource(R.string.group_part_meetings_planners, it) },
                placeNames(draft.chairs).ifBlank { null }?.let { stringResource(R.string.group_part_meetings_chairs, it) }
            ).joinToString(". ").ifEmpty { null }, openLabel) { part = PART_MEETINGS })
        }
        if (noticesOn || rulesOn) {
            add(ClassicRow.Item(PART_NOTICES, stringResource(R.string.group_part_notices), listOfNotNull(
                stringResource(when (draft.noticePosters) {
                    NoticeAudience.EVERYONE_IN -> R.string.group_notice_posters_everyone
                    NoticeAudience.PLACES -> R.string.group_notice_posters_places
                    else -> R.string.group_notice_posters_chairs
                }),
                stringResource(when (draft.noticesSeenBy) {
                    NoticeAudience.UP -> R.string.notice_audience_up
                    NoticeAudience.DOWN -> R.string.notice_audience_down
                    else -> R.string.notice_audience_group
                })).joinToString(". "), openLabel) { part = PART_NOTICES })
        }
        if (tasksOn) add(ClassicRow.Item(PART_TASKS, stringResource(R.string.group_part_tasks), stringResource(when (draft.taskGivers) {
            NoticeAudience.EVERYONE_IN -> R.string.group_task_givers_everyone
            NoticeAudience.PLACES -> R.string.group_notice_posters_places
            else -> R.string.group_notice_posters_chairs
        }), openLabel) { part = PART_TASKS })
        add(ClassicRow.Item(PART_PRIVACY, stringResource(R.string.group_part_privacy),
            listOfNotNull(pluralStringResource(R.plurals.group_monitors_count, draft.monitors.size, draft.monitors.size),
                draft.monitorPositions.mapNotNull { id -> allPositions.firstOrNull { it.id == id }?.name }.joinToString(", ").ifEmpty { null }
                    ?.let { stringResource(R.string.group_monitor_positions_summary, it) }).joinToString(". "), openLabel) { part = PART_PRIVACY })
        if (existing != null) {
            add(ClassicRow.Item(PART_TERM, stringResource(R.string.group_part_term), termWords(draft), openLabel) { part = PART_TERM })
        }
        if (existing != null && !existing.closed) {
            if (!confirmingClose) {
                add(ClassicRow.Action("close", stringResource(R.string.group_close), enabled = !busy) { confirmingClose = true })
            } else {
                add(ClassicRow.Line("close-confirm", stringResource(R.string.group_close_confirm, existing.name), error = true, live = true))
                add(ClassicRow.Action("close-yes", stringResource(R.string.group_close_yes), ClassicRow.DANGER, enabled = !busy) {
                    confirmingClose = false; onSave(draft.copy(closed = true))
                })
                add(ClassicRow.Action("close-no", stringResource(R.string.position_remove_no), enabled = !busy) { confirmingClose = false })
            }
        } else if (existing != null) {
            add(ClassicRow.Action("reopen", stringResource(R.string.group_reopen), enabled = !busy) { onSave(draft.copy(closed = false)) })
        }
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), enabled = !busy, onClick = leave))
    }
    // Save stays at the top, out of the list, so it is one step away from any part (owner, 2026-12-02).
    ClassicPage(top = {
        Heading(existing?.name ?: stringResource(R.string.groups_add))
        Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
        }
    }, rows = rows, focusId = backFrom)
}

/** The heading of a part of the group set-up. */
private fun partTitle(part: String): Int = when (part) {
    PART_PROFILE -> R.string.group_part_profile
    PART_PEOPLE -> R.string.group_part_people
    PART_APP -> R.string.group_part_app
    PART_MEETINGS -> R.string.group_part_meetings
    PART_PRIVACY -> R.string.group_part_privacy
    PART_NOTICES -> R.string.group_part_notices
    PART_TASKS -> R.string.group_part_tasks
    else -> R.string.group_part_term
}

private const val PART_PROFILE = "profile"
private const val PART_PEOPLE = "people"
private const val PART_APP = "app"
private const val PART_MEETINGS = "meetings"
private const val PART_PRIVACY = "privacy"
private const val PART_NOTICES = "notices"
private const val PART_TASKS = "tasks"
private const val PART_TERM = "term"

/** Who a group's official meetings are shared with: the group only, or everyone in the organisation. */
@Composable
internal fun audienceChoices(): List<Pair<String, String>> = listOf(
    Meeting.ONLY_GROUP to stringResource(R.string.meeting_audience_group),
    Meeting.EVERYONE to stringResource(R.string.meeting_audience_everyone)
)

/** The running term said: its name and first day, or that none is said yet. */
@Composable
private fun termWords(g: Group): String = when {
    g.termStartedOn.isEmpty() && g.termName.isBlank() -> stringResource(R.string.group_term_none)
    g.termStartedOn.isEmpty() -> g.termName
    else -> stringResource(R.string.group_term_since_named, g.termName.ifBlank { stringResource(R.string.group_term_this) }, Dates.shown(g.termStartedOn))
}

/**
 * The group's earlier terms, newest first, each with its days and who served, removable; and one added from the
 * records (owner, 2026-12-06: the history does not begin with the first term kept in the app).
 */
@Composable
private fun EarlierTerms(terms: List<GroupTerm>, edit: Boolean, onChange: (List<GroupTerm>) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var served by rememberSaveable { mutableStateOf("") }
    SectionTitle(stringResource(R.string.group_terms_earlier))
    Section {
        if (terms.isEmpty()) Text(stringResource(R.string.group_terms_earlier_none), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().padding(16.dp))
        terms.forEachIndexed { index, t ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(listOfNotNull(stringResource(R.string.group_term_earlier_line, t.name.ifBlank { stringResource(R.string.group_term_unnamed) },
                    t.from.ifEmpty { null }?.let { Dates.shown(it) } ?: "…", t.to.ifEmpty { null }?.let { Dates.shown(it) } ?: "…"),
                    t.served.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.group_term_served, it.joinToString("; ")) }).joinToString(" "),
                    style = MaterialTheme.typography.bodyLarge)
                if (edit) OutlinedButton(onClick = { onChange(terms.filter { it.id != t.id }) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.group_term_earlier_remove, t.name.ifBlank { stringResource(R.string.group_term_unnamed) }))
                }
            }
        }
        if (edit) Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!adding) OutlinedButton(onClick = { adding = true; name = ""; from = ""; to = ""; served = "" },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.group_term_add_earlier)) }
            else {
                TextInput(name, { name = it }, stringResource(R.string.group_term_earlier_name), kind = InputKind.Words,
                    help = stringResource(R.string.group_term_name_help))
                DateChoice(stringResource(R.string.group_term_earlier_from), from.ifEmpty { null }) { from = it.orEmpty() }
                DateChoice(stringResource(R.string.group_term_earlier_to), to.ifEmpty { null }) { to = it.orEmpty() }
                TextInput(served, { served = it }, stringResource(R.string.group_term_earlier_served), kind = InputKind.Lines)
                Button(onClick = {
                    adding = false
                    onChange(terms + GroupTerm(GroupTerm.newId(), name.trim(), from, to, served.lines().map { it.trim() }.filter { it.isNotEmpty() }))
                }, enabled = name.isNotBlank() || from.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.group_term_earlier_add))
                }
                OutlinedButton(onClick = { adding = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

/**
 * Everyone who served in the group before, newest first, with their position and dates. One added by mistake (a test
 * account, someone added and taken out the same week) can be taken off the list, as they never served and would be
 * counted at meetings in their dates (owner, 2026-12-30); position holders' past is kept by positions.
 */
@Composable
private fun PastPeople(past: List<PastPerson>, positionPast: List<PastPerson>, edit: Boolean, onRemovePosition: ((PastPerson) -> Unit)?,
                       onRemove: (PastPerson) -> Unit) {
    if (past.isEmpty() && positionPast.isEmpty()) return
    val sorted = (past + positionPast).sortedByDescending { it.to }
    SectionTitle(pluralStringResource(R.plurals.group_past_count, sorted.size, sorted.size))
    Section {
        sorted.forEachIndexed { index, person ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(listOfNotNull(person.name, person.position.ifBlank { null },
                stringResource(R.string.group_past_dates, person.from.ifEmpty { null }?.let { Dates.shown(it) } ?: "…", Dates.shown(person.to))
            ).joinToString(", "), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp,
                bottom = if (edit && (person in past || onRemovePosition != null)) 4.dp else 16.dp))
            val remove = when {
                !edit -> null
                person in past -> ({ onRemove(person) })
                else -> onRemovePosition?.let { r -> { r(person) } }
            }
            if (remove != null) TextButton(onClick = remove, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.group_past_remove, person.name))
            }
        }
    }
}

/**
 * A group's page, the same for everyone: what it is for, where it stands, and buttons for its
 * meetings, who is in it, and (for those who may) changing it. Nothing here is changed by a touch,
 * so the set-up form is only reached on purpose. [focusId]: the button to return to.
 */
@Composable
internal fun GroupView(
    group: Group,
    all: List<Group>,
    count: Int,
    mine: Boolean,
    notice: Notice?,
    meetingsOn: Boolean,
    focusId: String?,
    onMeetings: (() -> Unit)?,
    onPeople: () -> Unit,
    /** The group's own notices, and its rules and procedures (for those who see its work). */
    onNotices: (() -> Unit)? = null,
    onRules: (() -> Unit)? = null,
    /** Its tasks (owner, 2026-12-18), for its people and chairs, where the organisation has Tasks. */
    onTasks: (() -> Unit)? = null,
    /** Its chat, where its settings turned it on (owner, 2026-12-28: inside the committee too, not only in Messages). */
    onChat: (() -> Unit)? = null,
    onChange: (() -> Unit)?,
    onBack: () -> Unit,
    /** Its meetings, for a dashboard at the top (those who see its work); null: not shown. */
    meetings: List<Meeting>? = null,
    today: String = Conditions.today()
) {
    val about = listOfNotNull(
        group.purpose.ifBlank { null },
        stringResource(R.string.group_you_serve).takeIf { mine && !group.allMembers },
        group.parent?.let { p -> all.firstOrNull { it.id == p } }?.let { stringResource(R.string.group_set_up_by, it.name) },
        stringResource(R.string.group_is_closed).takeIf { group.closed },
        termWords(group).takeIf { group.termStartedOn.isNotEmpty() || group.termName.isNotBlank() }?.let { if (it.endsWith(".")) it else "$it." },
        group.betweenTermsSince(all)?.let { since -> stringResource(R.string.group_between_terms, all.first { it.id == group.parent }.name, Dates.shown(since)) },
        stringResource(R.string.group_all_members_title).takeIf { group.allMembers },
        quorumWords(group.quorum),
        // Where its meetings go, so everyone knows what they can see and why.
        stringResource(if (group.meetingsAudience == Meeting.EVERYONE) R.string.group_view_shared_everyone
            else R.string.group_view_shared_group).takeIf { meetingsOn }
    )
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp / (mv.mns.ngo.ui.Display.textScale * it.fontScale) >= 340 }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        // A committee dashboard (owner and reviewer, 2026-12-27): its people, this year's meetings and decisions as
        // cards; the next meeting and follow-ups not done under them.
        meetings?.let { list ->
            val year = today.take(4)
            val held = list.filter { it.held && !it.notHeld && it.date.startsWith(year) }
            add(ClassicRow.Heading("h-glance", stringResource(R.string.group_glance)))
            val cards = listOfNotNull(
                ClassicRow.Figure(stringResource(R.string.group_stat_people), count.toString()).takeIf { !group.allMembers },
                ClassicRow.Figure(stringResource(R.string.group_stat_meetings, year), held.size.toString()),
                ClassicRow.Figure(stringResource(R.string.group_stat_decisions, year), held.sumOf { it.decisions.size }.toString()))
            // Side by side where there is room; one above the other at large text.
            cards.chunked(if (wide) 3 else 1).forEachIndexed { i, line -> add(ClassicRow.Figures("glance-$i", line)) }
            list.filter { !it.held && !it.notHeld && it.date >= today }.minByOrNull { it.date + it.time }?.let { next ->
                add(ClassicRow.Line("next", stringResource(R.string.group_next_meeting, listOf(Dates.shown(next.date), next.time).filter { it.isNotBlank() }.joinToString(", "))))
            }
            val open = list.sumOf { m -> m.followUps.count { !it.done } }
            if (open > 0) add(ClassicRow.Line("follow-ups", pluralStringResource(R.plurals.group_follow_ups_open, open, open), tone = ClassicRow.WAIT))
        }
        about.forEachIndexed { index, line -> add(ClassicRow.Line("about$index", line)) }
        // One main action, then the committee's everyday places as rows with their pictures, then its set-up apart
        // (reviewer, 2026-12-27: not a column of equal buttons).
        onMeetings?.let { add(ClassicRow.Action(FOCUS_MEETINGS, stringResource(R.string.group_meetings), ClassicRow.FILLED, onClick = it)) }
        val openWord = stringResource(R.string.org_open)
        val everyday = buildList {
            onNotices?.let { add(ClassicRow.Item(FOCUS_NOTICES, stringResource(R.string.group_notices), stringResource(R.string.group_nav_notices),
                openWord, R.drawable.ic_tool_notices, mv.mns.ngo.ui.home.toolAccent("notices"), onClick = it)) }
            onTasks?.let { add(ClassicRow.Item(FOCUS_TASKS, stringResource(R.string.tasks_heading), stringResource(R.string.group_nav_tasks),
                openWord, R.drawable.ic_tool_tasks, mv.mns.ngo.ui.home.toolAccent("tasks"), onClick = it)) }
            onChat?.let { add(ClassicRow.Item(FOCUS_CHAT, stringResource(R.string.group_chat), stringResource(R.string.group_nav_chat),
                openWord, R.drawable.ic_tool_messages, mv.mns.ngo.ui.home.toolAccent("messages"), onClick = it)) }
            onRules?.let { add(ClassicRow.Item(FOCUS_RULES, stringResource(R.string.group_rules), stringResource(R.string.group_nav_rules),
                openWord, R.drawable.ic_tool_policies, mv.mns.ngo.ui.home.toolAccent("policies"), onClick = it)) }
            // A group of all members lists nobody: everyone is in it.
            if (!group.allMembers) add(ClassicRow.Item(FOCUS_PEOPLE, pluralStringResource(R.plurals.group_who_is_in, count, count), null,
                openWord, R.drawable.ic_tool_people, mv.mns.ngo.ui.home.toolAccent("people"), onClick = onPeople))
        }
        if (everyday.isNotEmpty()) {
            add(ClassicRow.Heading("h-everyday", stringResource(R.string.group_section_everyday)))
            addAll(everyday)
        }
        onChange?.let {
            add(ClassicRow.Heading("h-setup", stringResource(R.string.group_section_setup)))
            add(ClassicRow.Item(FOCUS_CHANGE, stringResource(R.string.group_change), stringResource(R.string.group_nav_change), openWord,
                R.drawable.ic_tool_access, mv.mns.ngo.ui.home.toolAccent("access"), onClick = it))
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_groups), ClassicRow.QUIET, onClick = onBack))
    }
    ClassicPage(top = { Heading(group.shownName) }, rows = rows, focusId = focusId)
}

/** Who is in a group, each with their place in it ("Ali Sameem, Naibu raees"). */
@Composable
internal fun GroupPeoplePage(group: Group, people: List<Pair<String, String?>>, onBack: () -> Unit) {
    val rows = buildList {
        add(ClassicRow.Heading("count", pluralStringResource(R.plurals.group_people_count, people.size, people.size)))
        if (people.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.group_people_none_view), tone = ClassicRow.EMPTY))
        people.forEachIndexed { index, (name, position) -> add(ClassicRow.Line("p$index", listOfNotNull(name, position).joinToString(", "))) }
        add(ClassicRow.Action("back", stringResource(R.string.group_back_to_group), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.group_people_heading, group.shownName)) }, rows = rows)
}

/** The group page's buttons, so focus returns to the one used. */
internal const val FOCUS_MEETINGS = "g-meetings"
internal const val FOCUS_PEOPLE = "g-people"
internal const val FOCUS_NOTICES = "g-notices"
internal const val FOCUS_RULES = "g-rules"
internal const val FOCUS_TASKS = "g-tasks"
internal const val FOCUS_CHAT = "g-chat"
internal const val FOCUS_CHANGE = "g-change"

/** "Quorum: half of the members (50%)" or "Quorum: 7 people"; null when none is set. */
@Composable
internal fun quorumWords(quorum: mv.mns.ngo.data.Quorum): String? = when {
    quorum.value <= 0 -> null
    quorum.percent -> stringResource(R.string.group_quorum_is_percent, quorum.value)
    else -> pluralStringResource(R.plurals.group_quorum_is_number, quorum.value, quorum.value)
}

/** "Can: See members, Make activity reports", or "Nothing extra in the app". */
@Composable
private fun permissionsWords(ids: List<String>): String {
    val names = ids.mapNotNull { Permission.byId(it) }.map { stringResource(it.title) }
    return if (names.isEmpty()) stringResource(R.string.groups_no_permissions) else stringResource(R.string.access_can, names.joinToString(", "))
}

/** A position inside a group: its name and what it can do in the app, within what the group above reaches. */
@Composable
private fun GroupPositionPage(
    position: GroupPosition,
    others: List<GroupPosition>,
    limit: List<String>?,
    limitReason: String,
    onSave: (GroupPosition) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(position.name) }
    var names by remember { mutableStateOf(position.names) }
    var chosen by rememberSaveable { mutableStateOf(position.permissions) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    val focus = remember { InputFocus() }
    Page {
        Heading(position.name.ifBlank { stringResource(R.string.group_position_add) })
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(name, { name = it; nameError = null }, stringResource(R.string.position_name),
                    error = nameError?.let { stringResource(it) }, help = stringResource(R.string.group_position_name_help),
                    focus = focus)
                mv.mns.ngo.ui.OtherNamesInput(names, { names = it })
            }
        }
        SectionTitle(stringResource(R.string.position_permissions_heading))
        PermissionChecks(chosen, enabled = true, limit = limit, limitReason = limitReason) { chosen = it }
        Button(onClick = {
            nameError = when {
                name.isBlank() -> R.string.error_position_name
                others.any { it.name.trim().equals(name.trim(), ignoreCase = true) } -> R.string.error_position_exists
                else -> null
            }
            if (nameError != null) focus.request() else onSave(position.copy(name = name.trim().replace(Regex("\\s+"), " "), names = names, permissions = Permission.withIncluded(chosen)))
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.group_position_done)) }
        if (position.name.isNotBlank()) {
            OutlinedButton(onClick = onRemove, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.group_position_remove))
            }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.group_back_to_group))
        }
    }
}

private const val REMOVE = "@remove"
