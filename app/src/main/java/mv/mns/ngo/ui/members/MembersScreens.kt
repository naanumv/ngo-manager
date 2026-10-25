package mv.mns.ngo.ui.members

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
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.Countries
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.readAsOne
import java.text.DateFormat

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
    /** Members' own suggestions waiting for approval; null when there are none or this person cannot decide. */
    onRequests: (() -> Unit)? = null,
    waitingCount: Int = 0,
    /** "Showing: Current members (23)", opening the filter; null before the list is known. */
    filterLine: String? = null,
    onFilter: (() -> Unit)? = null,
    /** Which members the filter keeps. */
    matches: (Person) -> Boolean = { true }
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Which former members to show: "" all, a reason, or NO_REASON.
    var reasonFilter by rememberSaveable { mutableStateOf("") }
    Page(top = {
        Heading(stringResource(R.string.members_heading))
        if (canEdit) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.members_add))
            }
        }
    }) {
        if (notice != null) StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        if (onRequests != null) {
            Button(onClick = onRequests, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(pluralStringResource(R.plurals.requests_waiting, waitingCount, waitingCount))
            }
        }
        // Tools come before the list, so they are found without going through every row.
        if (onExport != null && state is MembersList.Loaded && state.list.isNotEmpty()) {
            OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.export_button))
            }
        }
        if (onImport != null) {
            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.import_heading))
            }
        }
        if (canSetUp) {
            OutlinedButton(onClick = onSetUp, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.setup_heading))
            }
        }
        when (state) {
            MembersList.Loading -> StatusText(stringResource(R.string.working), isError = false)
            is MembersList.Problem -> ProblemWithRetry(state.message, onReload)
            is MembersList.Loaded -> {
                if (onFilter != null && filterLine != null && state.list.isNotEmpty()) {
                    OutlinedButton(onClick = onFilter, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(filterLine) }
                }
                val sorted = PersonInput.sorted(state.list.filter(matches), form.sortBy)
                if (sorted.isEmpty()) {
                    StatusText(stringResource(if (state.list.isEmpty()) R.string.members_none else R.string.filter_none_match),
                        isError = false, modifier = Modifier.padding(horizontal = 4.dp))
                } else {
                    TextInput(query, { query = it }, stringResource(R.string.members_search), kind = InputKind.Words)
                    val active = PersonInput.matching(sorted.filter { it.current }, query)
                    val former = PersonInput.matching(sorted.filter { !it.current }, query)
                    if (query.isNotBlank()) {
                        // Spoken while typing, so a screen reader user hears how many match.
                        StatusText(
                            if (active.isEmpty() && former.isEmpty()) stringResource(R.string.members_no_match)
                            else stringResource(R.string.members_found, active.size + former.size),
                            isError = false,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    if (active.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.members_active_count, active.size))
                        PersonRows(form, active, returnTo, onOpen)
                    }
                    if (former.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.members_former_count, former.size))
                        val reasons = (form.allLeaveReasons + former.mapNotNull { it.leftReason }).distinct()
                            .map { reason -> reason to former.count { it.leftReason == reason } }.filter { it.second > 0 } +
                            listOf(NO_REASON to former.count { it.leftReason == null }).filter { it.second > 0 }
                        val shownFormer = if (reasonFilter.isEmpty()) former
                            else former.filter { (it.leftReason ?: NO_REASON) == reasonFilter }
                        // Filtering is offered only when the former members left for more than one reason.
                        if (reasons.size > 1) {
                            Section {
                                RadioChoices(
                                    label = stringResource(R.string.members_former_show),
                                    options = listOf("" to stringResource(R.string.members_former_all, former.size)) +
                                        reasons.map { (reason, count) ->
                                            reason to stringResource(R.string.members_former_reason_count,
                                                if (reason == NO_REASON) stringResource(R.string.reason_none) else reasonName(reason), count)
                                        },
                                    selected = reasonFilter
                                ) { reasonFilter = it }
                            }
                        }
                        PersonRows(form, shownFormer, returnTo, onOpen)
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_home))
        }
    }
}

@Composable
private fun PersonRows(form: MemberForm, list: List<Person>, returnTo: String?, onOpen: (Person) -> Unit) {
    val returnFocus = remember { FocusRequester() }
    val openLabel = stringResource(R.string.org_open)
    Section {
        list.forEachIndexed { index, person -> key(person.id) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // The fields the organisation shows in the list, in its order: "Island: Hithadhoo; Phone: 777".
            val shown = (listOfNotNull(person.leftReason?.takeIf { !person.current }?.let { reasonName(it) }) +
                form.listFields.mapNotNull { field ->
                    shownValue(field, person.listValues[field.id])?.let { "${field.label}: $it" }
                }).joinToString("; ")
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(if (person.id == returnTo) Modifier.focusRequester(returnFocus) else Modifier)
                    .clickable(onClickLabel = openLabel, role = Role.Button) { onOpen(person) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(person.name, style = MaterialTheme.typography.titleMedium)
                if (shown.isNotEmpty()) {
                    Text(shown, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            }
        }
    }
    LaunchedEffect(returnTo, list) {
        if (returnTo != null && list.any { it.id == returnTo }) runCatching { returnFocus.requestFocus() }
    }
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
    /** Whether the member can use the app; null when this person may not see access. */
    appAccess: AppAccess? = null,
    /** What Back says when the page was opened from somewhere else (People with access). */
    backText: String? = null
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    Page {
        Heading(person.name)
        Text(
            if (person.current) stringResource(R.string.member_status_current)
            else person.leftReason?.let { stringResource(R.string.member_status_former_reason, reasonName(it)) }
                ?: stringResource(R.string.member_status_former),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        if (appAccess != null) AppAccessRow(appAccess, busy)
        if (notice != null) StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        if (canEdit) {
            Button(onClick = onEdit, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.member_edit))
            }
        }
        SectionTitle(stringResource(R.string.member_details_heading))
        when (details) {
            DetailsState.Loading -> StatusText(stringResource(R.string.working), isError = false)
            is DetailsState.Problem -> ProblemWithRetry(details.message, onReload)
            DetailsState.NotAllowed -> {
                DetailRows(form, form.listFields, person.listValues)
                Text(
                    stringResource(R.string.member_private_note),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            is DetailsState.Loaded -> {
                DetailRows(form, form.inUse, details.details.values)
                SectionTitle(stringResource(R.string.member_history_heading))
                HistoryRows(details.details.history)
            }
        }
        if (activities != null) mv.mns.ngo.ui.activities.MemberActivities(activities)
        if (onDelete != null) {
            if (!confirmingDelete) {
                OutlinedButton(onClick = { confirmingDelete = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.member_delete))
                }
            } else {
                // Asked on the page itself (read out at once), with both choices right after it.
                StatusText(stringResource(R.string.member_delete_confirm, person.name), isError = true, Modifier.padding(horizontal = 4.dp))
                Button(
                    onClick = { confirmingDelete = false; onDelete() },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text(stringResource(R.string.member_delete_yes)) }
                OutlinedButton(onClick = { confirmingDelete = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.member_delete_no))
                }
            }
        }
        if (busy) StatusText(stringResource(R.string.working), isError = false)
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(backText ?: stringResource(R.string.back_to_members))
        }
    }
}

/**
 * A member's app access, worked out from People with access by the emails in their record.
 * [email]: the email it is (or would be) given to, null when the record has none; [onOpen]: to
 * give or change it, only for people who may manage access.
 */
class AppAccess(val email: String?, val entry: AccessEntry?, val onOpen: (() -> Unit)?)

/** "App access: Can: ..." (or none yet), and Give / Change app access for access managers. */
@Composable
private fun AppAccessRow(access: AppAccess, busy: Boolean) {
    val entry = access.entry
    Text(
        when {
            entry != null -> stringResource(R.string.member_access_has, accessSummary(entry))
            access.email == null -> stringResource(R.string.member_access_needs_email)
            else -> stringResource(R.string.member_access_none)
        },
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
    )
    if (access.onOpen != null) {
        OutlinedButton(onClick = access.onOpen, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (entry != null) R.string.member_access_change else R.string.member_access_give))
        }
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
                        } else Modifier.readAsOne("${field.label}: $shown")
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(field.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(shown, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun HistoryRows(history: List<MembershipEvent>) {
    if (history.isEmpty()) {
        Text(stringResource(R.string.member_history_none), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp))
        return
    }
    val format = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    Section {
        history.forEachIndexed { index, event ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val date = event.at?.let { format.format(it) }.orEmpty()
            val sentence = when (event.change) {
                "joined" -> stringResource(R.string.member_event_joined, date, event.byEmail)
                "rejoined" -> stringResource(R.string.member_event_rejoined, date, event.byEmail)
                "imported" -> stringResource(R.string.member_event_imported, date, event.byEmail)
                "left" -> event.reason?.let { stringResource(R.string.member_event_left_reason, date, event.byEmail, reasonName(it)) }
                    ?: stringResource(R.string.member_event_left, date, event.byEmail)
                else -> event.requestedBy?.let { stringResource(R.string.member_event_changed_request, date, event.byEmail, it) }
                    ?: stringResource(R.string.member_event_changed, date, event.byEmail)
            }
            Text(
                sentence,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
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
    selfService: Boolean = false
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var current by rememberSaveable { mutableStateOf(existing?.current ?: true) }
    var leftReason by rememberSaveable { mutableStateOf(existing?.leftReason.orEmpty()) }
    var reasonError by remember { mutableStateOf(false) }
    val answers = rememberSaveable(saver = answersSaver) {
        mutableStateMapOf<String, Any?>().apply { existingValues.forEach { (id, value) -> put(id, asAnswer(value)) } }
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
        val options = if (field.type == FieldType.Country) Countries.all() else form.options(field, answers).map { it to it }
        BackHandler { pickedFrom = field.id; picking = null }
        ChoicePage(
            title = field.label,
            options = options,
            selected = answers[field.id] as? String,
            noneLabel = if (field.required) null else stringResource(R.string.field_not_chosen),
            onPick = { answer(field, it.ifEmpty { null }); pickedFrom = field.id; picking = null },
            onCancel = { pickedFrom = field.id; picking = null }
        )
        return
    }

    Page {
        Heading(if (selfService) stringResource(R.string.my_details_heading) else existing?.name ?: stringResource(R.string.members_add))
        if (selfService) {
            Text(stringResource(R.string.my_details_intro), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it; nameError = null }, stringResource(R.string.member_name),
                    kind = InputKind.Words, error = nameError?.let { stringResource(it) }, enabled = !busy, focus = nameFocus)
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
                }
            }
        }
        summary?.let { StatusText(it.spoken(), it.isError, modifier = Modifier.padding(horizontal = 4.dp)) }
        Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(when {
                selfService -> R.string.my_details_send
                existing == null -> R.string.access_add_button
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
 * The right way to answer each kind of field. [options] are the choices offered now; up to
 * [FormField.SHORT_LIST] are radio buttons, longer lists and countries open their own page ([onPick]).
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
    val label = if (field.required) stringResource(R.string.field_required_label, field.label) else field.label
    when {
        field.type == FieldType.Date -> DateChoice(label, value as? String, enabled, error) { onChange(it) }
        field.type == FieldType.YesNo -> CheckRow(label, null, value == true, enabled) { onChange(it) }
        field.type == FieldType.Country || (field.type == FieldType.Choice && options.size > FormField.SHORT_LIST) ->
            ChoiceButton(label, shownValue(field, value) ?: stringResource(R.string.member_not_given), enabled, error, pickModifier, onPick)
        field.type == FieldType.Choice -> {
            val notChosen = if (field.required) emptyList() else listOf("" to stringResource(R.string.field_not_chosen))
            RadioChoices(label, notChosen + options.map { it to it }, (value as? String).orEmpty(), enabled, error) { onChange(it) }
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
    is String -> value.takeIf { it.isNotBlank() }?.let {
        when (field.type) {
            FieldType.Date -> Dates.shown(it)
            FieldType.Country -> Countries.name(it)
            // The organisation's own words for the link ("Open ID card") instead of a long address.
            FieldType.Link -> field.linkText.ifBlank { stringResource(R.string.member_open_link) }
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
