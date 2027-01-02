package mv.mns.ngo.ui.members

import mv.mns.ngo.ui.rememberLiveForm
import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.ui.shown
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.access.accessSummary
import mv.mns.ngo.data.FieldInput
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MembershipEvent
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.PersonDetails
import mv.mns.ngo.data.PersonInput
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ChoiceButton
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.Countries
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.TimeChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.readAsOne

/** The members register, as loaded from the server. */
sealed interface MembersList {
    data object Loading : MembersList
    data class Loaded(val list: List<Person>) : MembersList
    data class Problem(val message: Int) : MembersList
}

/** A member's private part: not allowed, loading, loaded or a problem. */
sealed interface DetailsState {
    data object NotAllowed : DetailsState
    data object Loading : DetailsState
    data class Loaded(val details: PersonDetails) : DetailsState
    data class Problem(val message: Int) : DetailsState
}

/**
 * The members register: active members, then former members, each heading with its count, and a
 * search by name. Each member is a button that opens their details. [returnTo] is the member just
 * opened, so focus goes back to that row.
 */
@Composable
fun MembersListScreen(
    form: MemberForm,
    state: MembersList,
    canEdit: Boolean,
    canSetUp: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: () -> Unit,
    onOpen: (Person) -> Unit,
    onSetUp: () -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    /** Shown only while the organisation allows importing, to people who may change members. */
    onImport: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    /** Finding people by a skill they listed, for those who see members' details. */
    onSkills: (() -> Unit)? = null,
    /** Checking a member card by number or name (owner, 2026-12-18). */
    onCheck: (() -> Unit)? = null,
    /** Members' own suggestions waiting for approval; null when there are none or this person cannot decide. */
    onRequests: (() -> Unit)? = null,
    waitingCount: Int = 0,
    /** New members waiting for approval, for those who approve them; null: none to show. */
    onApplications: (() -> Unit)? = null,
    applicationsCount: Int = 0,
    /** New members this person added, still waiting for approval. */
    mineWaiting: Int = 0,
    /** "Showing: Current members (23)", opening the filter; null before the list is known. */
    filterLine: String? = null,
    onFilter: (() -> Unit)? = null,
    /** Which members the filter keeps. */
    matches: (Person) -> Boolean = { true },
    /** Giving app access to the members the filter shows, for access managers. */
    onGiveAccess: (() -> Unit)? = null,
    /** Setting one answer (a category, say) for the members the filter shows, for people who may change members. */
    onSetAnswer: (() -> Unit)? = null,
    /** Position by member id, for those who hold one. */
    positions: Map<String, String> = emptyMap(),
    /** Keeps the filter as a group that fills itself from answers, for those who make the groups; null: not offered. */
    onKeepFilter: (() -> Unit)? = null,
    /** Opened in People: its choice of group, to go on to another (owner, 2026-12-12: the real Members, not a copy). */
    groupChoice: ClassicRow.Choice? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Which former members to show: "" all, a reason, or NO_REASON.
    var reasonFilter by rememberSaveable { mutableStateOf("") }
    val openLabel = stringResource(R.string.org_open)
    val loaded = state as? MembersList.Loaded
    val sorted = loaded?.let { PersonInput.sorted(it.list.filter(matches), form.sortBy) }.orEmpty()
    val active = PersonInput.matching(sorted.filter { it.current }, query)
    val former = PersonInput.matching(sorted.filter { !it.current }, query)
    val reasons = (form.allLeaveReasons + former.mapNotNull { it.leftReason }).distinct()
        .map { reason -> reason to former.count { it.leftReason == reason } }.filter { it.second > 0 } +
        listOf(NO_REASON to former.count { it.leftReason == null }).filter { it.second > 0 }
    val shownFormer = if (reasonFilter.isEmpty()) former else former.filter { (it.leftReason ?: NO_REASON) == reasonFilter }
    @Composable
    fun memberRow(person: Person) = ClassicRow.Item(
        id = person.id,
        line = person.name,
        // The fields the organisation shows in the list, in its order: "Island: Hithadhoo; Phone: 777".
        detail = (listOfNotNull(person.leftReason?.takeIf { !person.current }?.let { reasonName(it) }) +
            listParts(form, person, positions[person.id]?.takeIf { person.current && it.isNotBlank() }))
            .joinToString("; ").ifEmpty { null },
        clickLabel = openLabel,
        onClick = { onOpen(person) }
    )
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        groupChoice?.let { add(it) }
        if (onApplications != null) add(ClassicRow.Action("applications",
            pluralStringResource(R.plurals.applications_waiting, applicationsCount, applicationsCount), ClassicRow.FILLED, onClick = onApplications))
        if (mineWaiting > 0) add(ClassicRow.Line("mine-waiting", pluralStringResource(R.plurals.applications_mine_waiting, mineWaiting, mineWaiting)))
        if (onRequests != null) add(ClassicRow.Action("requests", pluralStringResource(R.plurals.requests_waiting, waitingCount, waitingCount),
            ClassicRow.FILLED, onClick = onRequests))
        // Tools come before the list, so they are found without going through every row; as rows with signs under one
        // heading, as on the finance page, not a stack of equal buttons (reviewer, build 305).
        val tools = listOfNotNull(
            if (onExport != null && loaded != null && loaded.list.isNotEmpty()) Triple("export", R.string.export_button to R.drawable.ic_action_export, onExport) else null,
            onImport?.let { Triple("import", R.string.import_heading to R.drawable.ic_action_import, it) },
            onSkills?.let { Triple("skills", R.string.skills_find to R.drawable.ic_search, it) },
            onCheck?.let { Triple("check", R.string.member_check_heading to R.drawable.ic_set_certificate, it) },
            if (canSetUp) Triple("setup", R.string.setup_heading to R.drawable.ic_action_settings, onSetUp) else null)
        if (tools.isNotEmpty()) add(ClassicRow.Heading("h-tools", stringResource(R.string.nav_tools)))
        tools.forEach { (id, look, go) -> add(ClassicRow.Item(id, stringResource(look.first), null, openLabel, icon = look.second, onClick = go)) }
        when (state) {
            MembersList.Loading -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            is MembersList.Problem -> {
                add(ClassicRow.Line("problem", stringResource(state.message), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again), ClassicRow.FILLED, onClick = onReload))
            }
            is MembersList.Loaded -> {
                if (onFilter != null && filterLine != null && state.list.isNotEmpty()) add(ClassicRow.Action("filter", filterLine, dropDown = true, onClick = onFilter))
                if (onKeepFilter != null && state.list.isNotEmpty()) add(ClassicRow.Action("keep-filter", stringResource(R.string.people_keep_filter), onClick = onKeepFilter))
                // What can be done to everyone shown: rows with signs too (each asks before changing anything).
                if (onSetAnswer != null && sorted.isNotEmpty()) add(ClassicRow.Item("set-answer",
                    pluralStringResource(R.plurals.set_answer_open, sorted.size, sorted.size), null, openLabel, icon = R.drawable.ic_action_edit, onClick = onSetAnswer))
                if (onGiveAccess != null && sorted.isNotEmpty()) add(ClassicRow.Item("give-access",
                    pluralStringResource(R.plurals.access_many_button, sorted.size, sorted.size), null, openLabel, icon = R.drawable.ic_tool_access, onClick = onGiveAccess))
                if (sorted.isEmpty()) {
                    add(ClassicRow.Line("none", stringResource(if (state.list.isEmpty()) R.string.members_none else R.string.filter_none_match), live = true, tone = ClassicRow.EMPTY))
                } else if (query.isNotBlank()) {
                    // Said while typing, so a screen reader user hears how many match.
                    add(ClassicRow.Line("found", if (active.isEmpty() && former.isEmpty()) stringResource(R.string.members_no_match)
                        else stringResource(R.string.members_found, active.size + former.size), live = true))
                }
                if (active.isNotEmpty()) {
                    add(ClassicRow.Heading("h-active", stringResource(R.string.members_active_count, active.size)))
                    active.forEach { add(memberRow(it)) }
                }
                if (former.isNotEmpty()) {
                    add(ClassicRow.Heading("h-former", stringResource(R.string.members_former_count, former.size)))
                    // Filtering is offered only when the former members left for more than one reason.
                    if (reasons.size > 1) {
                        add(ClassicRow.Choice("reasons", stringResource(R.string.members_former_show),
                            listOf("" to stringResource(R.string.members_former_all, former.size)) + reasons.map { (reason, count) ->
                                reason to stringResource(R.string.members_former_reason_count,
                                    if (reason == NO_REASON) stringResource(R.string.reason_none) else reasonName(reason), count)
                            },
                            reasonFilter) { reasonFilter = it })
                    }
                    shownFormer.forEach { add(memberRow(it)) }
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(R.string.members_heading))
        if (canEdit) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.members_add))
            }
        }
        if (loaded != null && loaded.list.isNotEmpty()) {
            TextInput(query, { query = it }, stringResource(R.string.members_search), kind = InputKind.Words)
        }
    }, rows = rows, focusId = returnTo, findable = false)
}

/**
 * One member's details. Everyone who may see the list sees the list fields; the private fields
 * and the membership history only with "See member details". Editors get an Edit button.
 */
@Composable
fun MemberDetailsScreen(
    form: MemberForm,
    person: Person,
    details: DetailsState,
    canEdit: Boolean,
    notice: Notice?,
    onEdit: () -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    /** Only for people allowed to delete records added by mistake. */
    onDelete: (() -> Unit)? = null,
    busy: Boolean = false,
    /** The activities this member took part in; null when this person may not see activities. */
    activities: List<mv.mns.ngo.data.Activity>? = null,
    /** How activities are shown in lists (Set up activities). */
    activitySettings: mv.mns.ngo.data.ActivitySettings = mv.mns.ngo.data.ActivitySettings(),
    /** Money paid to or received from this member (entry id, its sentence); null when this person may not see finance. */
    money: List<Pair<String, String>>? = null,
    /** The money in one line ("Paid to them: 3,000.00 MVR. Received from them: 500.00 MVR."), shown before the entries. */
    moneySummary: String? = null,
    /** Their attendance at meetings, group by group; null when this person sees none of it. */
    attendance: List<mv.mns.ngo.ui.meetings.GroupAttendance>? = null,
    /** Whether the member can use the app; null when this person may not see access. */
    appAccess: AppAccess? = null,
    /** Their answers to People's questions asked of members (the form, the questions, the answers); null: none. */
    peopleAnswers: Triple<MemberForm, List<mv.mns.ngo.data.FormField>, Map<String, Any>>? = null,
    /** What Back says when the page was opened from somewhere else (People with access). */
    backText: String? = null,
    /** Opens the member's service record and reference letters, for those who may see member details. */
    onService: (() -> Unit)? = null,
    /** Their photo (owner, 2026-12-18), shown under their name; null: none. */
    photo: ByteArray? = null,
    /** Opens a private chat with them, when this person may start one (owner, 2026-12-28); null: not offered. */
    onMessage: (() -> Unit)? = null,
    /** Why they cannot be written to from here, when that is so (they do not use the app...); null: nothing to say. */
    messageNote: String? = null
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    // Long lists start closed, each with its summary (owner, 2026-11-11: "before opening the section, the summary"),
    // or open when the person chose so in Settings.
    var showActivities by rememberSaveable { mutableStateOf(mv.mns.ngo.ui.Display.sectionsOpen) }
    var showMoney by rememberSaveable { mutableStateOf(mv.mns.ngo.ui.Display.sectionsOpen) }
    var showAttendance by rememberSaveable { mutableStateOf(mv.mns.ngo.ui.Display.sectionsOpen) }
    var showAccess by rememberSaveable { mutableStateOf(false) }
    var attendanceYear by rememberSaveable { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current
    val rows = buildList {
        // Who they are first, as an identity card (reviewer, build 306): their standing and dates in one line, then what
        // they may do in the app in a few words (the whole list a tap away), then what can be done here, together.
        add(ClassicRow.Line("status", listOfNotNull(
            if (person.current) stringResource(R.string.member_status_current)
            else person.leftReason?.let { stringResource(R.string.member_status_former_reason, reasonName(it)) }
                ?: stringResource(R.string.member_status_former),
            // The built-in dates, said with the status (owner, 2026-11-03).
            person.joinedOn.ifEmpty { null }?.let { stringResource(R.string.member_joined_on_is, Dates.shown(it)) },
            person.leftOn.ifEmpty { null }?.takeIf { !person.current }?.let { stringResource(R.string.member_left_on_is, Dates.shown(it)) }
        ).joinToString(" ")))
        if (appAccess != null) addAll(appAccessRows(appAccess, showAccess) { showAccess = it })
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        val actions = buildList {
            // At the top of their page, as on a profile in Telegram (owner, 2026-12-28: "put somewhere inside", not seen).
            onMessage?.let { add(ClassicRow.Action("message", stringResource(R.string.person_send_message), ClassicRow.FILLED, onClick = it)) }
            if (canEdit) add(ClassicRow.Action("edit", stringResource(R.string.member_edit), if (onMessage == null) ClassicRow.FILLED else ClassicRow.OUTLINED, onClick = onEdit))
            if (onService != null) add(ClassicRow.Action("service", stringResource(R.string.service_open), onClick = onService))
            appAccess?.onOpen?.let { open -> add(ClassicRow.Action("access-open",
                stringResource(if (appAccess.entry != null) R.string.member_access_change else R.string.member_access_give), enabled = !busy, onClick = open)) }
        }
        messageNote?.let { add(ClassicRow.Line("message-note", it)) }
        addAll(actions)
        add(ClassicRow.Heading("h-details", stringResource(R.string.member_details_heading)))
        when (details) {
            DetailsState.Loading -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            is DetailsState.Problem -> {
                add(ClassicRow.Line("problem", stringResource(details.message), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again), ClassicRow.FILLED, onClick = onReload))
            }
            DetailsState.NotAllowed -> {
                addAll(detailRows(form, form.listFields, person.listValues) { link -> runCatching { uriHandler.openUri(link) } })
                add(ClassicRow.Line("private", stringResource(R.string.member_private_note)))
            }
            is DetailsState.Loaded -> {
                addAll(detailRows(form, form.inUse, details.details.values) { link -> runCatching { uriHandler.openUri(link) } })
                // Asked of members in People (and maybe of other groups): kept once for the person, filled in in People.
                peopleAnswers?.let { (pForm, asked, values) ->
                    addAll(detailRows(pForm, asked.filter { pForm.shows(it, values) }, values) { link -> runCatching { uriHandler.openUri(link) } })
                    add(ClassicRow.Line("people-answers", stringResource(R.string.member_people_answers_note)))
                }
                add(ClassicRow.Heading("h-history", stringResource(R.string.member_history_heading)))
                addAll(historyRows(details.details.history))
            }
        }
        if (attendance != null) addAll(mv.mns.ngo.ui.meetings.attendanceRows(stringResource(R.string.attendance_member_heading), attendance,
            attendanceYear, { attendanceYear = it }, showAttendance, { showAttendance = it }))
        if (activities != null) addAll(mv.mns.ngo.ui.activities.memberActivityRows(activities, activitySettings, showActivities) { showActivities = it })
        // Paid to them or received from them (a contact linked to their record); said only when there is some.
        if (!money.isNullOrEmpty()) {
            add(ClassicRow.Heading("h-money", pluralStringResource(R.plurals.member_money_heading, money.size, money.size)))
            moneySummary?.let { add(ClassicRow.Line("money-summary", it)) }
            add(ClassicRow.Action("money-show", stringResource(if (showMoney) R.string.section_hide_entries else R.string.section_show_entries)) {
                showMoney = !showMoney
            })
            if (showMoney) money.forEach { (id, words) -> add(ClassicRow.Line("money-$id", words)) }
        }
        if (onDelete != null) {
            if (!confirmingDelete) {
                add(ClassicRow.Action("delete", stringResource(R.string.member_delete), enabled = !busy) { confirmingDelete = true })
            } else {
                // Asked on the page itself (read out at once), with both choices right after it.
                add(ClassicRow.Line("delete-confirm", stringResource(R.string.member_delete_confirm, person.name), error = true, live = true))
                add(ClassicRow.Action("delete-yes", stringResource(R.string.member_delete_yes), ClassicRow.DANGER, enabled = !busy) {
                    confirmingDelete = false; onDelete()
                })
                add(ClassicRow.Action("delete-no", stringResource(R.string.member_delete_no), enabled = !busy) { confirmingDelete = false })
            }
        }
        if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        add(ClassicRow.Action("back", backText ?: stringResource(R.string.back_to_members), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = {
        Heading(person.name)
        if (photo != null) Avatar(photo, person.name, 144.dp, description = stringResource(R.string.photo_of, person.name),
            modifier = Modifier.padding(4.dp))
    }, rows = rows)
}

/**
 * A member's app access, worked out from People with access by the emails in their record.
 * [email]: the email it is (or would be) given to, null when the record has none; [onOpen]: to
 * give or change it, only for people who may manage access.
 */
class AppAccess(val email: String?, val entry: AccessEntry?,
                /** Their position's name, said with their access. */
                val positionName: String? = null,
                val onOpen: (() -> Unit)?)

/**
 * Their app access in a few words ("App access: Treasurer, 9 permissions"), with the whole list a tap away (reviewer,
 * build 306: a long list of permissions filled the top of the page). Giving or changing it is with the page's actions.
 */
@Composable
private fun appAccessRows(access: AppAccess, shown: Boolean, onShow: (Boolean) -> Unit): List<ClassicRow> = buildList {
    val entry = access.entry
    val count = entry?.permissions?.count { Permission.byId(it) != null } ?: 0
    add(ClassicRow.Line("access", when {
        entry == null && access.email == null -> stringResource(R.string.member_access_needs_email)
        entry == null -> stringResource(R.string.member_access_none)
        !entry.active -> stringResource(R.string.member_access_has, stringResource(R.string.access_off))
        entry.owner -> stringResource(R.string.member_access_has, stringResource(R.string.role_owner))
        else -> stringResource(R.string.member_access_has, listOfNotNull(access.positionName,
            if (count == 0) stringResource(R.string.access_no_permissions) else pluralStringResource(R.plurals.member_access_count, count, count)).joinToString(", "))
    }))
    if (entry != null && entry.active && !entry.owner && count > 0) {
        add(ClassicRow.Action("access-show", stringResource(if (shown) R.string.member_access_hide else R.string.member_access_show)) { onShow(!shown) })
        if (shown) add(ClassicRow.Line("access-all", accessSummary(entry)))
    }
}

/**
 * Each answer as one row ("Island: Hithadhoo"). Fields not asked for this member (their condition
 * is not met) are left out unless an answer was recorded earlier. A link opens when pressed, a phone
 * number starts a call and an email address a new message ([open] gets the address to open).
 */
@Composable
internal fun detailRows(form: MemberForm, candidates: List<FormField>, values: Map<String, Any>, open: (String) -> Unit): List<ClassicRow> {
    val fields = candidates.filter { values[it.id] != null || form.shows(it, values) }
    val openLabel = stringResource(R.string.member_open_link)
    val callLabel = stringResource(R.string.member_call)
    val emailLabel = stringResource(R.string.member_send_email)
    return fields.map { field ->
        val shown = shownValue(field, values[field.id]) ?: stringResource(R.string.member_not_given)
        // Links open; phone numbers start a call and emails a new message, in the phone's own apps.
        val text = (values[field.id] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val (link, actionLabel) = when (field.type) {
            FieldType.Link -> text to openLabel
            FieldType.Phone -> text?.let { "tel:" + it.filter { c -> c.isDigit() || c == '+' } } to callLabel
            FieldType.Email -> text?.let { "mailto:$it" } to emailLabel
            else -> null to openLabel
        }
        ClassicRow.Item("f-" + field.id, "${field.shown}: $shown", clickLabel = actionLabel.takeIf { link != null },
            onClick = link?.let { { open(it) } })
    }
}

/**
 * Each answer as one line ("Island: Hithadhoo"). Fields not asked for this member (their condition
 * is not met) are left out unless an answer was recorded earlier. A link opens when pressed, a phone
 * number starts a call and an email address a new message.
 */
@Composable
private fun DetailRows(form: MemberForm, candidates: List<FormField>, values: Map<String, Any>) {
    val fields = candidates.filter { values[it.id] != null || form.shows(it, values) }
    if (fields.isEmpty()) return
    val uriHandler = LocalUriHandler.current
    val openLabel = stringResource(R.string.member_open_link)
    val callLabel = stringResource(R.string.member_call)
    val emailLabel = stringResource(R.string.member_send_email)
    Section {
        fields.forEachIndexed { index, field ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val shown = shownValue(field, values[field.id]) ?: stringResource(R.string.member_not_given)
            // Links open; phone numbers start a call and emails a new message, in the phone's own apps.
            val text = (values[field.id] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val (link, actionLabel) = when (field.type) {
                FieldType.Link -> text to openLabel
                FieldType.Phone -> text?.let { "tel:" + it.filter { c -> c.isDigit() || c == '+' } } to callLabel
                FieldType.Email -> text?.let { "mailto:$it" } to emailLabel
                else -> null to openLabel
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    // A link is a button (read as one item by every screen reader); other rows read as one line.
                    .then(
                        if (link != null) Modifier.clickable(onClickLabel = actionLabel, role = Role.Button) {
                            runCatching { uriHandler.openUri(link) }
                        } else Modifier.readAsOne("${field.shown}: $shown")
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(field.shown, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(shown, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun historyRows(history: List<MembershipEvent>): List<ClassicRow> {
    if (history.isEmpty()) return listOf(ClassicRow.Line("history-none", stringResource(R.string.member_history_none), tone = ClassicRow.EMPTY))
    return history.mapIndexed { index, event ->
        val date = event.at?.let { mv.mns.ngo.ui.Dates.day(it.time) }.orEmpty()
        val sentence = when (event.change) {
            "joined" -> stringResource(R.string.member_event_joined, date, event.byEmail)
            "rejoined" -> stringResource(R.string.member_event_rejoined, date, event.byEmail)
            "imported" -> stringResource(R.string.member_event_imported, date, event.byEmail)
            "entered" -> stringResource(R.string.member_event_entered, date, event.byEmail)
            "left" -> event.reason?.let { stringResource(R.string.member_event_left_reason, date, event.byEmail, reasonName(it)) }
                ?: stringResource(R.string.member_event_left, date, event.byEmail)
            else -> event.requestedBy?.let { stringResource(R.string.member_event_changed_request, date, event.byEmail, it) }
                ?: stringResource(R.string.member_event_changed, date, event.byEmail)
        }
        ClassicRow.Item("e-$index", sentence)
    }
}

/**
 * Adding a member ([existing] null) or changing one. The full name is always asked first; then the
 * organisation's own fields, in its order, each with the right kind of answer. A field whose
 * condition is not met is not asked. Long lists and countries are chosen on their own page, and
 * focus comes back to the field afterwards. Mistakes are explained at each answer, and focus goes
 * to the first text answer that needs fixing. [otherNames]: the other members, so adding someone
 * twice by mistake is noticed.
 */
@Composable
fun MemberEditScreen(
    form: MemberForm,
    existing: Person?,
    existingValues: Map<String, Any>,
    busy: Boolean,
    notice: Notice?,
    otherNames: List<String> = emptyList(),
    onSave: (name: String, current: Boolean, answers: Map<String, Any?>, leftReason: String?) -> Unit,
    onCancel: () -> Unit,
    /** A member changing their own details: no "Active member", and the changes go for approval. */
    selfService: Boolean = false,
    /**
     * The built-in dates (owner, 2026-11-03): when they joined (a new member's is today, changeable; a member
     * from before gets their real date) and, for a former member, when they left. Asked when [onDates] is given.
     */
    joinedOn: String = "",
    leftOn: String = "",
    onDates: ((joinedOn: String, leftOn: String) -> Unit)? = null,
    /** Their name in other languages, kept by the caller with the rest (null: not asked, as in a member's own changes). */
    names: Map<String, String> = emptyMap(),
    onNames: ((Map<String, String>) -> Unit)? = null,
    /** A new member's name to start from (an application being approved). */
    startName: String = "",
    /** The heading and the add button's words, when not the usual ones (approving an application). */
    title: String? = null,
    addLabel: Int? = null,
    /** The member and their answers as saved now, followed live; someone else's change reaches this form at once. */
    storedNow: Pair<Person, Map<String, Any?>>? = null
) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: startName) }
    var current by rememberSaveable { mutableStateOf(existing?.current ?: true) }
    var leftReason by rememberSaveable { mutableStateOf(existing?.leftReason.orEmpty()) }
    var reasonError by remember { mutableStateOf(false) }
    val answers = rememberSaveable(saver = answersSaver) {
        mutableStateMapOf<String, Any?>().apply { existingValues.forEach { (id, value) -> put(id, asAnswer(value)) } }
    }
    // Live (LiveForm): what is on the page, and the member as saved when the page started from it.
    fun onPage() = listOf(name, current, leftReason, answers.toMap())
    var startedWith by remember { mutableStateOf(onPage()) }
    val live = rememberLiveForm(storedNow, unchangedHere = { onPage() == startedWith }) { (p, values) ->
        name = p.name; current = p.current; leftReason = p.leftReason.orEmpty()
        answers.clear(); values.forEach { (id, value) -> value?.let { answers[id] = asAnswer(it) } }
        startedWith = onPage()
    }
    var nameError by remember { mutableStateOf<Int?>(null) }
    val errors = remember { mutableStateMapOf<String, Int>() }
    val nameFocus = remember { InputFocus() }
    val focuses = remember { mutableMapOf<String, InputFocus>() }
    var summary by remember { mutableStateOf<Notice?>(null) }
    // The name the person confirmed is not a duplicate by pressing Add again.
    var confirmedName by rememberSaveable { mutableStateOf<String?>(null) }
    // A problem the server found with one answer (an ID card number another member has): shown at
    // that answer, with focus moved there, until the answer is changed.
    var answerProblem by remember(notice) { mutableStateOf(notice?.takeIf { it.field != null }) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedFrom by remember { mutableStateOf<String?>(null) }
    val pickFocus = remember { FocusRequester() }

    fun answer(field: FormField, value: Any?) {
        answers[field.id] = value
        errors.remove(field.id)
        if (answerProblem?.field == field.id) answerProblem = null
        // A choice that the new answer no longer offers (an island of another atoll) is cleared.
        repeat(form.inUse.size) {
            form.inUse.filter { it.choicesFrom != null }.forEach { other ->
                val chosen = answers[other.id] as? String
                if (chosen != null && chosen.isNotEmpty() && chosen !in form.options(other, answers)) answers.remove(other.id)
            }
        }
    }

    fun save() {
        nameError = PersonInput.nameProblem(name)
        errors.clear()
        val asked = form.inUse.filter { form.shows(it, answers) }
        asked.forEach { field -> FieldInput.problem(field, answers[field.id])?.let { errors[field.id] = it } }
        reasonError = !current && leftReason.isEmpty()
        val sameName = name.trim().takeIf { !it.equals(existing?.name, ignoreCase = true) }
            ?.let { typed -> otherNames.firstOrNull { it.trim().equals(typed, ignoreCase = true) } }
        when {
            nameError != null -> nameFocus.request()
            errors.isNotEmpty() || reasonError -> {
                summary = Notice(R.string.member_check_answers)
                asked.firstOrNull { it.id in errors && it.id in focuses }?.let { focuses[it.id]?.request() }
            }
            sameName != null && confirmedName != name.trim() -> {
                confirmedName = name.trim()
                summary = Notice(if (existing == null) R.string.member_same_name_add else R.string.member_same_name_save, args = listOf(sameName))
            }
            else -> { summary = null; onSave(name, current, answers.toMap(), leftReason.takeIf { !current && it.isNotEmpty() }) }
        }
    }

    picking?.let { id -> form.field(id) }?.let { field ->
        val options = if (field.type == FieldType.Country) Countries.all() else form.options(field, answers).map { it to field.shownChoice(it) }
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
        Heading(title ?: if (selfService) stringResource(R.string.my_details_heading) else existing?.name ?: stringResource(R.string.members_add))
        if (selfService) {
            Text(stringResource(R.string.my_details_intro), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it; nameError = null }, stringResource(R.string.member_name),
                    kind = InputKind.Words, error = nameError?.let { stringResource(it) }, enabled = !busy, focus = nameFocus)
                onNames?.let { mv.mns.ngo.ui.OtherNamesInput(names, it, enabled = !busy) }
            }
        }
        if (onDates != null) {
            Section {
                DateChoice(stringResource(R.string.member_joined_on), joinedOn.ifEmpty { null }, !busy) { onDates(it.orEmpty(), leftOn) }
            }
        }
        form.inUse.filter { form.shows(it, answers) }.forEach { field ->
            Section {
                Column(Modifier.padding(vertical = 8.dp)) {
                    FieldAnswer(
                        field = field,
                        options = form.options(field, answers),
                        value = answers[field.id],
                        error = errors[field.id]?.let { stringResource(it) }
                            ?: answerProblem?.takeIf { it.field == field.id }?.spoken(),
                        enabled = !busy,
                        focus = focuses.getOrPut(field.id) { InputFocus() },
                        pickModifier = if (field.id == pickedFrom) Modifier.focusRequester(pickFocus) else Modifier,
                        onPick = { picking = field.id }
                    ) { answer(field, it) }
                }
            }
        }
        if (existing != null && !selfService) {
            Section {
                CheckRow(
                    title = stringResource(R.string.member_current_title),
                    description = stringResource(R.string.member_current_description),
                    checked = current,
                    enabled = !busy
                ) { current = it; reasonError = false }
                // Why they left, from a fixed list, so the members list can be filtered reliably.
                if (!current) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    RadioChoices(
                        label = stringResource(R.string.member_left_reason),
                        options = form.allLeaveReasons.map { it to reasonName(it) },
                        selected = leftReason,
                        enabled = !busy,
                        error = if (reasonError) stringResource(R.string.member_left_reason_missing) else null
                    ) { leftReason = it; reasonError = false }
                    if (onDates != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DateChoice(stringResource(R.string.member_left_on), leftOn.ifEmpty { null }, !busy) { onDates(joinedOn, it.orEmpty()) }
                    }
                }
            }
        }
        summary?.let { StatusText(it.spoken(), it.isError, modifier = Modifier.padding(horizontal = 4.dp)) }
        live.Shown(busy, Modifier.padding(horizontal = 4.dp))
        Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(when {
                selfService -> R.string.my_details_send
                existing == null -> addLabel ?: R.string.access_add_button
                else -> R.string.access_save_button
            }))
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            // The problem itself is read at its answer; here only that something needs checking.
            notice?.field != null -> StatusText(stringResource(R.string.member_check_answers), isError = true)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
    LaunchedEffect(notice) {
        notice?.field?.let { focuses[it]?.request() }
    }
    // Back from the choice page: focus returns to the field that was being chosen.
    LaunchedEffect(pickedFrom) {
        if (pickedFrom != null) runCatching { pickFocus.requestFocus() }
    }
}

/**
 * The answers a member's row shows, in the list's order ("Island: Hithadhoo"). A member who holds
 * a [position] is said by it (owner, 2026-10-26: a president is "President", not "General
 * member"): in place of the category when the list shows it, otherwise first.
 */
@Composable
internal fun listParts(form: MemberForm, person: Person, position: String?): List<String> {
    val category = form.categories?.id
    val parts = form.listFields.mapNotNull { field ->
        if (position != null && field.id == category) position
        else shownValue(field, person.listValues[field.id])?.let { "${field.shown}: $it" }
    }
    return if (position != null && form.listFields.none { it.id == category }) listOf(position) + parts else parts
}

/**
 * The right way to answer each kind of field. [options] are the choices offered now; up to
 * [FormField.SHORT_LIST] are radio buttons, longer lists and countries open their own page ([onPick]),
 * unless the question is set to show its choices as a drop-down or always on a page ([FormField.showAs]).
 */
@Composable
internal fun FieldAnswer(
    field: FormField,
    options: List<String>,
    value: Any?,
    error: String?,
    enabled: Boolean,
    focus: InputFocus,
    pickModifier: Modifier,
    onPick: () -> Unit,
    onChange: (Any?) -> Unit
) {
    val label = if (field.required) stringResource(R.string.field_required_label, field.shown) else field.shown
    when {
        field.type == FieldType.Date -> DateChoice(label, value as? String, enabled, error) { onChange(it) }
        field.type == FieldType.Time -> TimeChoice(label, value as? String, enabled, error) { onChange(it) }
        // Several choices: Android's own list with tick boxes; the words chosen are kept.
        field.type == FieldType.Choices -> Column {
            mv.mns.ngo.ui.MultiDropDownChoice(label, options.map { it to field.shownChoice(it) }, (value as? List<*>).orEmpty().filterIsInstance<String>().toSet(), enabled) {
                onChange(ArrayList(options.filter { o -> o in it }))
            }
            error?.let { StatusText(it, isError = true, Modifier.padding(horizontal = 16.dp)) }
        }
        field.type == FieldType.YesNo -> CheckRow(label, null, value == true, enabled) { onChange(it) }
        field.type == FieldType.Choice && field.showAs == FormField.SHOW_DROPDOWN -> {
            val notChosen = if (field.required) emptyList() else listOf("" to stringResource(R.string.field_not_chosen))
            DropDownChoice(label, notChosen + options.map { it to field.shownChoice(it) }, (value as? String).orEmpty(), enabled, error = error) { onChange(it) }
        }
        field.type == FieldType.Country || (field.type == FieldType.Choice &&
            (field.showAs == FormField.SHOW_PAGE || options.size > FormField.SHORT_LIST)) ->
            ChoiceButton(label, shownValue(field, value) ?: stringResource(R.string.member_not_given), enabled, error, pickModifier, onClick = onPick)
        field.type == FieldType.Choice -> {
            val notChosen = if (field.required) emptyList() else listOf("" to stringResource(R.string.field_not_chosen))
            RadioChoices(label, notChosen + options.map { it to field.shownChoice(it) }, (value as? String).orEmpty(), enabled, error) { onChange(it) }
        }
        else -> Column(Modifier.padding(horizontal = 16.dp)) {
            TextInput(
                value = (value as? String).orEmpty(),
                onValueChange = { onChange(it) },
                label = label,
                kind = when (field.type) {
                    FieldType.Phone -> InputKind.Phone
                    FieldType.Email -> InputKind.Email
                    FieldType.Number -> InputKind.Number
                    FieldType.Link -> InputKind.Link
                    else -> InputKind.Text
                },
                error = error,
                help = if (field.type == FieldType.Link) stringResource(R.string.field_link_help) else null,
                enabled = enabled,
                focus = focus
            )
        }
    }
}

/** A stored answer as the form edits it: numbers and text as text, yes/no as true or false. */
internal fun asAnswer(value: Any): Any? = when (value) {
    is Boolean -> value
    is List<*> -> ArrayList(value.filterIsInstance<String>())
    is Number -> numberText(value)
    else -> value.toString()
}

private fun numberText(value: Number): String =
    value.toDouble().let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }

/** An answer as people read it, or null when there is none. Countries are stored by code and named in the phone's language. */
@Composable
fun shownValue(field: FormField, value: Any?): String? = when (value) {
    null -> null
    is Boolean -> stringResource(if (value) R.string.yes else R.string.no)
    is Number -> numberText(value)
    is List<*> -> value.filterIsInstance<String>().takeIf { it.isNotEmpty() }?.joinToString(", ") { field.shownChoice(it) }
    is String -> value.takeIf { it.isNotBlank() }?.let {
        when (field.type) {
            FieldType.Date -> Dates.shown(it)
            FieldType.Country -> Countries.name(it)
            // The organisation's own words for the link ("Open ID card") instead of a long address.
            FieldType.Link -> field.linkText.ifBlank { stringResource(R.string.member_open_link) }
            FieldType.Choice -> field.shownChoice(it)
            else -> it
        }
    }
    else -> value.toString()
}

// Answers survive turning the phone: text and yes/no are stored as they are.
internal val answersSaver = mapSaver(
    save = { map: SnapshotStateMap<String, Any?> -> map.filterValues { it != null }.mapValues { it.value!! } },
    restore = { saved -> mutableStateMapOf<String, Any?>().apply { putAll(saved) } }
)

@Composable
internal fun ProblemWithRetry(message: Int, onReload: () -> Unit) {
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusText(stringResource(message), isError = true)
            Button(onClick = onReload, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.check_again))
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

/** A reason for leaving in words: the ready-made ones in the person's language, the organisation's own as written. */
@Composable
fun reasonName(reason: String): String = when (reason) {
    "@resigned" -> stringResource(R.string.reason_resigned)
    "@removed" -> stringResource(R.string.reason_removed)
    "@suspended" -> stringResource(R.string.reason_suspended)
    "@died" -> stringResource(R.string.reason_died)
    else -> reason
}

/** The filter value for former members recorded without a reason (before reasons existed). */
private const val NO_REASON = "@none"

/** All of one member's answers, one line each, as on their details page. */
@Composable
internal fun DetailsList(form: MemberForm, values: Map<String, Any>) = DetailRows(form, form.inUse, values)

/**
 * Giving app access to many members at once (the ones the members list shows, with its filter):
 * says how many have an email in their record and how many already have access, then gives the
 * rest access with no permissions, so they can sign in and see their own details.
 */
@Composable
fun GiveAccessScreen(shown: Int, withEmail: Int, already: Int, busy: Boolean, notice: Notice?, onGive: () -> Unit, onBack: () -> Unit) {
    val toGive = withEmail - already
    val rows = buildList {
        add(ClassicRow.Line("summary", stringResource(R.string.access_many_summary, shown, withEmail, already)))
        add(ClassicRow.Line("what", stringResource(R.string.access_many_what)))
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        if (toGive > 0) add(ClassicRow.Action("give", pluralStringResource(R.plurals.access_many_give, toGive, toGive), ClassicRow.FILLED,
            enabled = !busy, onClick = onGive))
        else add(ClassicRow.Line("nothing", stringResource(R.string.access_many_nothing), tone = ClassicRow.EMPTY))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_members), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.access_many_heading)) }, rows = rows)
}
