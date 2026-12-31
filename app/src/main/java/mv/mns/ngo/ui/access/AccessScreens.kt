package mv.mns.ngo.ui.access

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.data.Presence
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.PermissionChange
import androidx.compose.ui.res.pluralStringResource
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.AccessInput
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.readAsOne

/** The people with access, as loaded from the server. */
sealed interface AccessList {
    data object Loading : AccessList
    data class Loaded(val list: List<AccessEntry>) : AccessList
    data class Problem(val message: Int) : AccessList
}

/**
 * Everyone who may use the app in this organisation, and a way to add someone. Each person is a
 * button that opens their access; the signed-in person's own row is not, because nobody changes
 * their own access. [returnTo] is the email just edited, so focus goes back to that row.
 */
@Composable
fun AccessListScreen(
    orgName: String,
    myEmail: String,
    state: AccessList,
    notice: Notice?,
    returnTo: String?,
    /** Adding and changing people; null for people who may only see the list. */
    onAdd: (() -> Unit)?,
    onOpen: (AccessEntry) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    positions: List<Position> = emptyList(),
    /** Opens "Who can do what". */
    onWhoCan: (() -> Unit)? = null,
    /** Opens the organisation's positions; only for people who may manage the organisation. */
    onPositions: (() -> Unit)? = null,
    /** Who is also a member (email -> member's name); empty for people who may not see members. */
    members: Map<String, String> = emptyMap(),
    /** The organisation's groups, to say who is in which. */
    groups: List<Group> = emptyList(),
    /** Who has the app open now, and when each last had (by email); [now]: the time it is said against. */
    presence: Map<String, Presence> = emptyMap(),
    now: Long = System.currentTimeMillis(),
    /** Who teaches, and who learns, in a class still running (by email): their own sections. Empty when not known. */
    teachers: Set<String> = emptySet(),
    students: Set<String> = emptySet(),
    /** Each person's installed version, for those who see them (null: not known, or not theirs to see). */
    versionOf: (String) -> mv.mns.ngo.data.InstalledVersion? = { null },
    newestBuild: Long? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    // How many of each section are shown (owner, 2026-12-07: a long list shows a few, then more on asking).
    val shownOf = remember { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
    var focusAfterMore by remember { mutableStateOf<String?>(null) }
    val changeLabel = stringResource(R.string.access_change)
    val loaded = state as? AccessList.Loaded
    // Searched by email, or by the member's name the email belongs to.
    val found = loaded?.list.orEmpty().filter { e ->
        query.isBlank() || e.email.contains(query.trim(), ignoreCase = true) || members[e.email]?.contains(query.trim(), ignoreCase = true) == true
    }
    // Hundreds may have access: grouped so office holders and those who can do more are found first, then teachers
    // and students of the classes, then those who can only sign in, and people whose access is off last. Each A to Z
    // by name (owner, 2026-12-07), each person in the first section that fits them.
    val sections = AccessSections.of(found, members, teachers, students)
    @Composable
    fun row(entry: AccessEntry): ClassicRow {
        val isMe = entry.email == myEmail
        // Rows open only for people who may change access, and never one's own.
        val opens = !isMe && onAdd != null
        val open = if (!opens) null else ({ focusAfterMore = null; onOpen(entry) })
        val name = members[entry.email]
        val detail = buildList {
            // Online or last seen first, right after the name (owner, 2026-12-06: heard only after the whole access list).
            presence[entry.email]?.let { p ->
                if (p.onlineAt(now)) add(stringResource(R.string.access_online))
                else if (p.at > 0) add(stringResource(R.string.access_last_seen, Dates.moment(p.at)))
            }
            if (isMe) add(stringResource(R.string.access_this_is_you))
            if (name != null) add(entry.email)
            positions.firstOrNull { it.id == entry.position }?.let { add(it.name) }
            groups.filter { it.includes(entry) }.takeIf { it.isNotEmpty() }
                ?.let { add(stringResource(R.string.access_in_groups, it.joinToString(", ") { g -> g.name })) }
            // Short, so a long list can be scanned (reviewer, 2026-12-21: one person took half the screen): how many
            // permissions; each one, and where it comes from, on their page. A row that does not open keeps them all.
            add(if (opens && entry.active && !entry.owner && entry.permissions.isNotEmpty())
                pluralStringResource(R.plurals.access_effective_total, entry.permissions.size, entry.permissions.size) else accessSummary(entry))
            versionOf(entry.email)?.let { v ->
                add(stringResource(when (newestBuild?.let { v.build >= it }) { true -> R.string.access_version_newest; false -> R.string.access_version_old
                    null -> R.string.access_version }, v.name, Dates.shown(v.seenOn)).trimEnd('.'))
            }
        }.joinToString(". ")
        return ClassicRow.Item(entry.email, name ?: entry.email, detail, changeLabel, onClick = open)
    }
    val rows = buildList {
        add(ClassicRow.Line("intro", stringResource(if (onAdd != null) R.string.access_intro else R.string.access_intro_view, orgName)))
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        // Tools come before the list, so they are found without going through every row.
        if (onWhoCan != null) add(ClassicRow.Action("whocan", stringResource(R.string.who_can_heading), onClick = onWhoCan))
        if (onPositions != null) add(ClassicRow.Action("positions", stringResource(R.string.positions_heading), onClick = onPositions))
        when (state) {
            AccessList.Loading -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            is AccessList.Problem -> {
                add(ClassicRow.Line("problem", stringResource(state.message), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again), ClassicRow.FILLED, onClick = onReload))
            }
            is AccessList.Loaded -> {
                if (query.isNotBlank()) add(ClassicRow.Line("found",
                    if (found.isEmpty()) stringResource(R.string.members_no_match) else stringResource(R.string.members_found, found.size), live = true))
                sections.forEach { (title, people) ->
                    if (people.isNotEmpty()) {
                        add(ClassicRow.Heading("h-$title", stringResource(R.string.access_group_count, stringResource(title), people.size)))
                        // Searching shows everyone found; otherwise the first few, and more on asking.
                        // Coming back from someone further down, the list is shown as far as them, so focus returns to them.
                        val upTo = people.indexOfFirst { it.email == returnTo } + 1
                        val shown = if (query.isNotBlank()) people.size
                            else maxOf(shownOf[title] ?: AccessSections.FIRST, upTo).coerceAtMost(people.size)
                        people.take(shown).forEach { add(row(it)) }
                        val left = people.size - shown
                        if (left > 0) {
                            val more = minOf(left, AccessSections.MORE)
                            add(ClassicRow.Action("more-$title", stringResource(R.string.access_show_more, more, left)) {
                                // Focus goes to the first person newly shown, so the list is read on from there.
                                focusAfterMore = people[shown].email
                                shownOf[title] = shown + more
                            })
                        }
                    }
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(R.string.access_heading))
        if (onAdd != null) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.access_add))
            }
        }
        if (loaded != null && loaded.list.size > 1) {
            TextInput(query, { query = it }, stringResource(R.string.access_search), kind = InputKind.Words)
        }
    }, rows = rows, focusId = focusAfterMore ?: returnTo, findable = false)
}

/** People with access in their sections, each A to Z by name; pure, so it is tested. */
object AccessSections {
    /** Shown in each section at first, and how many more each "Show more" adds. */
    const val FIRST = 6
    const val MORE = 15

    fun of(found: List<AccessEntry>, members: Map<String, String>, teachers: Set<String>, students: Set<String>): List<Pair<Int, List<AccessEntry>>> {
        val byName = found.sortedBy { (members[it.email] ?: it.email).lowercase() }
        val placed = mutableSetOf<String>()
        fun take(title: Int, fits: (AccessEntry) -> Boolean) = title to byName.filter { it.email !in placed && fits(it) }.also { placed += it.map { e -> e.email } }
        return listOf(
            take(R.string.access_group_off) { !it.active },
            take(R.string.access_group_owners) { it.owner },
            take(R.string.access_group_positions) { it.position != null },
            take(R.string.access_group_permissions) { it.permissions.isNotEmpty() },
            take(R.string.access_group_teachers) { it.email in teachers },
            take(R.string.access_group_students) { it.email in students },
            take(R.string.access_group_sign_in_only) { true }
        ).let { all -> all.drop(1) + all.first() }
    }
}

@Composable
internal fun accessSummary(entry: AccessEntry): String {
    if (!entry.active) return stringResource(R.string.access_off)
    if (entry.owner) return stringResource(R.string.role_owner)
    val names = entry.permissions.mapNotNull { Permission.byId(it) }.map { stringResource(it.title) }
    return if (names.isEmpty()) stringResource(R.string.access_no_permissions)
    else stringResource(R.string.access_can, names.joinToString(", "))
}

/**
 * Adding a person ([existing] is null) or changing someone's access. Only owners can make someone
 * an owner or change an owner. Owners can do everything, so the permission list is hidden for them.
 */
@Composable
fun AccessEditScreen(
    existing: AccessEntry?,
    everyone: List<AccessEntry>,
    iAmOwner: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (AccessEntry) -> Unit,
    onCancel: () -> Unit,
    positions: List<Position> = emptyList(),
    /** A new entry's email already filled in (Give app access, from a member's page). */
    startEmail: String = "",
    /** The member this email belongs to, if any, and a way to open their record. */
    memberName: String? = null,
    onOpenMember: (() -> Unit)? = null,
    /** What Back says when this was opened from a member's page. */
    backText: String? = null,
    groups: List<Group> = emptyList(),
    /** This person's access as stored now (live): what saving changes is said against it, even if someone else
     *  changed it after this page opened (reviewer, 2026-12-21). */
    stored: AccessEntry? = existing,
    /**
     * For an email added by mistake (a wrong or made-up address): move its access to the right
     * email, or remove it completely. Null where not allowed (owners, oneself, without Manage access).
     */
    onCorrect: ((String) -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    /** The version of the app they last opened the organisation with (null: not known, or not shown to this person). */
    installed: mv.mns.ngo.data.InstalledVersion? = null,
    /** Whether their version is the newest released, when known (null: not known). */
    upToDate: Boolean? = null,
    /** Whether this person sees others' versions (those who manage access). */
    showsVersion: Boolean = false
) {
    var position by rememberSaveable { mutableStateOf(existing?.position.orEmpty()) }
    // Said once a position has ticked its permissions, so nobody is surprised by the change.
    var positionApplied by remember { mutableStateOf<String?>(null) }
    var email by rememberSaveable { mutableStateOf(existing?.email ?: startEmail) }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var owner by rememberSaveable { mutableStateOf(existing?.owner ?: false) }
    var active by rememberSaveable { mutableStateOf(existing?.active ?: true) }
    // Only the permissions given personally are chosen here; the position's come with it.
    var extras by rememberSaveable { mutableStateOf(existing?.personal(positions, groups).orEmpty()) }
    val fromPosition = positions.firstOrNull { it.id == position }
    // Groups are changed in Groups; here they are said, with what they give.
    val myEmail = existing?.email.orEmpty()
    // As this person would be saved: their groups follow the position chosen here too.
    val asChosen = AccessEntry(myEmail, active, owner, emptyList(), position = position.ifEmpty { null })
    val fromGroups = groups.filter { it.permissionsOf(asChosen).isNotEmpty() }
    // Each permission the position or a group gives, with where it comes from (said on its tick box).
    val given = linkedMapOf<String, String>()
    fromPosition?.let { p -> val why = stringResource(R.string.access_from_position, p.name); p.permissions.forEach { given.getOrPut(it) { why } } }
    fromGroups.forEach { g -> val why = stringResource(R.string.access_from_group, g.shownName); g.permissionsOf(asChosen).forEach { given.getOrPut(it) { why } } }
    val chosen = (given.keys + extras).distinct()
    val emailFocus = remember { InputFocus() }
    // Someone who is not an owner may look at an owner's entry but not change it (the rules agree).
    val locked = existing?.owner == true && !iAmOwner

    fun save() {
        if (existing == null) {
            emailError = AccessInput.emailProblem(email, everyone)
            if (emailError != null) { emailFocus.request(); return }
        }
        onSave(AccessEntry(email = existing?.email ?: AccessInput.cleanEmail(email), active = active, owner = owner,
            permissions = emptyList(), position = position.ifEmpty { null }).withRoles(positions, groups, extras))
    }

    // A change by someone else (warning, or a save stopped by it) is said at the top, under the heading: the page opens
    // again with their version, so it is the first thing seen and heard.
    val atTop = notice?.text in SAID_AT_TOP
    Page {
        Heading(
            if (existing == null) stringResource(R.string.access_add)
            else stringResource(R.string.access_change_for, existing.email)
        )
        if (atTop && !busy) StatusText(notice!!.spoken(), notice.isError)
        // Which version they have (owner, 2026-12-30), and whether it is the newest, so an old one is seen at once.
        if (existing != null && showsVersion) Text(installed?.let { v ->
            stringResource(when (upToDate) { true -> R.string.access_version_newest; false -> R.string.access_version_old; null -> R.string.access_version },
                v.name, mv.mns.ngo.ui.Dates.shown(v.seenOn))
        } ?: stringResource(R.string.access_version_unknown), style = MaterialTheme.typography.bodyLarge,
            color = if (upToDate == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        if (memberName != null) {
            if (onOpenMember != null) {
                OutlinedButton(onClick = onOpenMember, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.access_open_member, memberName))
                }
            } else {
                Text(stringResource(R.string.access_member_named, memberName), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        if (existing == null) {
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(
                        value = email,
                        onValueChange = { email = it; emailError = null },
                        label = stringResource(R.string.access_email_label),
                        kind = InputKind.Email,
                        error = emailError?.let { stringResource(it) },
                        help = stringResource(R.string.access_email_help),
                        enabled = !busy,
                        focus = emailFocus
                    )
                }
            }
        }

        if (locked) {
            Text(
                stringResource(R.string.access_owner_locked),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        } else {
            if (existing != null) {
                SectionTitle(stringResource(R.string.access_status_heading))
                Section {
                    CheckRow(
                        title = stringResource(R.string.access_active_title),
                        description = stringResource(R.string.access_active_description),
                        checked = active,
                        enabled = !busy
                    ) { active = it }
                }
            }
            if (iAmOwner) {
                SectionTitle(stringResource(R.string.access_owner_heading))
                Section {
                    CheckRow(
                        title = stringResource(R.string.access_owner_title),
                        description = stringResource(R.string.access_owner_description),
                        checked = owner,
                        enabled = !busy
                    ) { owner = it }
                }
            }
            if (positions.isNotEmpty()) {
                Section {
                    DropDownChoice(
                        label = stringResource(R.string.access_position_heading),
                        options = listOf("" to stringResource(R.string.access_no_position)) + positions.map { it.id to it.name },
                        selected = position,
                        enabled = !busy
                    ) { id ->
                        position = id
                        // What the new position already gives is no longer needed as a personal extra.
                        positions.firstOrNull { it.id == id }?.let { p -> extras = extras - p.permissions.toSet(); positionApplied = p.name }
                    }
                }
                if (positionApplied != null && !owner) {
                    StatusText(stringResource(R.string.access_position_applied, positionApplied.orEmpty()), isError = false,
                        Modifier.padding(horizontal = 4.dp))
                }
            }
            val inGroups = groups.filter { myEmail.isNotEmpty() && it.includes(asChosen) }
            if (inGroups.isNotEmpty()) {
                Text(stringResource(R.string.access_in_groups_change, inGroups.joinToString(", ") { it.name }),
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            }
            if (!owner) {
                SectionTitle(stringResource(R.string.access_permissions_heading))
                // What this person can do in all, and where each part comes from (redesign stage 4: direct, inherited
                // and effective access).
                // The position's are taken first, so the rest of what is given comes from groups.
                val fromThePosition = fromPosition?.permissions?.distinct()?.size ?: 0
                Text(effectiveWords(chosen.size, fromThePosition, given.size - fromThePosition, (extras - given.keys).size),
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                PermissionChecks(chosen, enabled = !busy, locked = given) { now ->
                    extras = now - given.keys
                }
            }
            // Before saving, what saving changes (an existing entry): said, so nothing changes by surprise.
            if (existing != null && !owner && !existing.owner) {
                val change = PermissionChange.of((stored ?: existing).permissions, AccessEntry(existing.email, active, false, emptyList(),
                    position = position.ifEmpty { null }).withRoles(positions, groups, extras).permissions)
                changeWords(change)?.let { StatusText(it, isError = false, Modifier.padding(horizontal = 4.dp)) }
            }
            Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
            }
            if (existing != null && onCorrect != null && onRemove != null) {
                AddedByMistake(existing, everyone, groups.filter { g -> g.people.any { it.email == existing.email } }, busy, onCorrect, onRemove)
            }
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null && !atTop -> StatusText(notice.spoken(), notice.isError)
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(backText ?: stringResource(R.string.back_to_people))
        }
    }
}

/**
 * An email added by mistake: corrected (its access moves to the right email) or removed
 * completely. Not while it is added by hand to a group ([inGroups]): it is taken out there first,
 * so no group is left holding an email that has gone.
 */
@Composable
private fun AddedByMistake(
    entry: AccessEntry,
    everyone: List<AccessEntry>,
    inGroups: List<Group>,
    busy: Boolean,
    onCorrect: (String) -> Unit,
    onRemove: () -> Unit
) {
    var correcting by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var correct by rememberSaveable { mutableStateOf("") }
    var correctError by remember { mutableStateOf<Int?>(null) }
    val focus = remember { InputFocus() }
    SectionTitle(stringResource(R.string.access_mistake_heading))
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (inGroups.isNotEmpty()) {
                Text(stringResource(R.string.access_mistake_in_groups, inGroups.joinToString(", ") { it.name }),
                    style = MaterialTheme.typography.bodyLarge)
                return@Column
            }
            Text(stringResource(R.string.access_mistake_help), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                correcting -> {
                    TextInput(correct, { correct = it; correctError = null }, stringResource(R.string.access_correct_label),
                        kind = InputKind.Email, error = correctError?.let { stringResource(it) }, enabled = !busy, focus = focus)
                    Button(onClick = {
                        correctError = AccessInput.emailProblem(correct, everyone)
                        if (correctError != null) focus.request() else onCorrect(AccessInput.cleanEmail(correct))
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.access_correct_button))
                    }
                    OutlinedButton(onClick = { correcting = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.cancel))
                    }
                }
                removing -> {
                    StatusText(stringResource(R.string.access_remove_confirm, entry.email), isError = true)
                    Button(onClick = onRemove, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.access_remove_yes))
                    }
                    OutlinedButton(onClick = { removing = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.access_remove_no))
                    }
                }
                else -> {
                    OutlinedButton(onClick = { correcting = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.access_correct))
                    }
                    OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.access_remove))
                    }
                }
            }
        }
    }
}

@Composable
internal fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
    )
}

/** "7 permissions in all: 5 from the position, 1 from committees and teams, 1 given personally." Parts not zero only. */
@Composable
internal fun effectiveWords(total: Int, position: Int, groups: Int, personal: Int): String {
    val parts = listOfNotNull(
        stringResource(R.string.access_effective_position, position).takeIf { position > 0 },
        stringResource(R.string.access_effective_groups, groups).takeIf { groups > 0 },
        stringResource(R.string.access_effective_personal, personal).takeIf { personal > 0 })
    val all = pluralStringResource(R.plurals.access_effective_total, total, total)
    return if (parts.isEmpty()) "$all." else stringResource(R.string.access_effective, all, parts.joinToString(", "))
}

/** "Saving gives 2 permissions. Saving takes away 1 permission." Null when saving changes no permission. */
@Composable
internal fun changeWords(change: PermissionChange.Counts): String? = if (change.none) null else listOfNotNull(
    pluralStringResource(R.plurals.access_save_gives, change.given, change.given).takeIf { change.given > 0 },
    pluralStringResource(R.plurals.access_save_takes, change.taken, change.taken).takeIf { change.taken > 0 }
).joinToString(" ")

/** Notices about someone else's change: said at the top of a person's or a position's page. */
internal val SAID_AT_TOP = setOf(R.string.access_changed_elsewhere, R.string.access_conflict)
