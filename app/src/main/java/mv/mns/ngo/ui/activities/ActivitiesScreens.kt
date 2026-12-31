package mv.mns.ngo.ui.activities

import mv.mns.ngo.ui.forWords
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.ui.people.Findable
import mv.mns.ngo.ui.people.PersonFindPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.members.shownValue
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityMember
import mv.mns.ngo.data.ActivityFilter
import mv.mns.ngo.data.ActivityRules
import mv.mns.ngo.data.ReachInput
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.FieldInput
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.Countries
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.members.FieldAnswer
import mv.mns.ngo.ui.members.FieldRows
import mv.mns.ngo.ui.members.MoveButtons
import mv.mns.ngo.ui.members.DetailsList
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.ui.members.answersSaver
import mv.mns.ngo.ui.members.asAnswer
import androidx.compose.runtime.mutableStateMapOf
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.readAsOne
import mv.mns.ngo.ui.spoken
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** The activities as loaded from the server. */
sealed interface ActivitiesList {
    data object Loading : ActivitiesList
    data class Loaded(val list: List<Activity>) : ActivitiesList
    data class Problem(val message: Int) : ActivitiesList
}

/** A kind of activity in words: the ready-made ones in the person's language, the organisation's own as written. */
@Composable
fun kindName(kind: String): String = READY_KINDS[kind]?.let { stringResource(it) } ?: kind

/** The ready-made kinds of activity and their words (also read back by the import in every language). */
internal val READY_KINDS = mapOf(
    "@meeting" to R.string.kind_meeting, "@workshop" to R.string.kind_workshop, "@training" to R.string.kind_training,
    "@awareness" to R.string.kind_awareness, "@event" to R.string.kind_event, "@visit" to R.string.kind_visit,
    "@other" to R.string.kind_other
)

@Composable
internal fun involvementName(involvement: String): String = stringResource(
    when (involvement) {
        Activity.ATTENDED -> R.string.involvement_attended
        Activity.TOOK_PART -> R.string.involvement_took_part
        else -> R.string.involvement_held
    }
)

/**
 * An activity's row in a list, from the parts the organisation chose (Set up activities), in its
 * order: the first part that has something leads the row, the rest follow, joined with commas.
 * Commas, not symbols: screen readers say a symbol such as "·" aloud ("middle dot").
 */
@Composable
internal fun summaryLines(a: Activity, settings: ActivitySettings): Pair<String, String> {
    val parts = settings.listParts.mapNotNull { part ->
        when (part) {
            ActivitySettings.PART_TITLE -> a.title.takeIf { it.isNotBlank() }
            ActivitySettings.PART_DATE -> Dates.shown(a.date)
            ActivitySettings.PART_KIND -> kindName(a.kind)
            ActivitySettings.PART_INVOLVEMENT -> involvementName(a.involvement)
            ActivitySettings.PART_PARTNERS -> a.partners.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.activity_with, it.joinToString(", ")) }
            ActivitySettings.PART_PLACE -> a.place.takeIf { it.isNotBlank() }?.let { stringResource(R.string.report_in, it) }
            ActivitySettings.PART_PEOPLE -> (a.members.size + a.guestNames.size).takeIf { it > 0 }?.let { pluralStringResource(R.plurals.activity_people, it, it) }
            ActivitySettings.PART_SERIES -> a.series.takeIf { it.isNotBlank() }?.let { stringResource(R.string.activity_series_part, it) }
            else -> settings.form.field(part)?.let { field -> shownValue(field, a.values[field.id])?.let { "${field.shown}: $it" } }
        }
    }.ifEmpty { listOf(kindName(a.kind)) }
    return parts.first() to parts.drop(1).joinToString(", ")
}

/** The name of a part an activity's row can show (Set up activities). */
@Composable
internal fun listPartName(part: String, settings: ActivitySettings): String = when (part) {
    ActivitySettings.PART_TITLE -> stringResource(R.string.activity_title)
    ActivitySettings.PART_DATE -> stringResource(R.string.activity_date)
    ActivitySettings.PART_KIND -> stringResource(R.string.activity_kind)
    ActivitySettings.PART_INVOLVEMENT -> stringResource(R.string.activity_involvement)
    ActivitySettings.PART_PARTNERS -> stringResource(R.string.activity_partners)
    ActivitySettings.PART_PLACE -> stringResource(R.string.activity_place)
    ActivitySettings.PART_PEOPLE -> stringResource(R.string.activity_people_count)
    ActivitySettings.PART_SERIES -> stringResource(R.string.activity_series)
    else -> settings.form.field(part)?.shown.orEmpty()
}


private fun today(): String = Calendar.getInstance().let { Dates.toStored(it.get(Calendar.YEAR), it.get(Calendar.MONTH), it.get(Calendar.DAY_OF_MONTH)) }

/**
 * The activity log: newest first, grouped by month with counts, and a search. Each activity is a
 * button that opens it. The heading and "Record an activity" stay at the top.
 */
@Composable
fun ActivitiesListScreen(
    state: ActivitiesList,
    canEdit: Boolean,
    /** "Set up kinds of activity", for people with activities.setup. */
    canSetUp: Boolean = canEdit,
    notice: Notice?,
    returnTo: String?,
    onAdd: () -> Unit,
    onOpen: (Activity) -> Unit,
    onKinds: () -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    onReport: (() -> Unit)? = null,
    /** Shown only while the organisation allows importing, to people who may record activities. */
    onImport: (() -> Unit)? = null,
    /** What each row shows, as the organisation chose. */
    settings: ActivitySettings = ActivitySettings(),
    /** Every activity as a file to import again, offered with [onImport] (owner, 2026-11-12). */
    onExport: (() -> Unit)? = null,
    /** How many groups of partner names are written differently (offered to tidy when more than none). */
    partnerGroups: Int = 0,
    onPartners: () -> Unit = {},
    /** How many guest names in past activities are not kept in People yet (offered to bring in when more than none). */
    pastGuests: Int = 0,
    onPastGuests: () -> Unit = {},
    /** Meetings sent from committees, waiting to be added (owner, 2026-12-27), first, for those who record activities. */
    requests: List<mv.mns.ngo.data.ActivityRequest> = emptyList(),
    onRequest: (mv.mns.ngo.data.ActivityRequest) -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Which activities are shown (owner, 2026-11-16): this year unless the person chooses otherwise. Each condition
    // is kept on its own, so the filter survives turning the phone.
    var fYear by rememberSaveable { mutableStateOf(today().take(4)) }
    var fMonth by rememberSaveable { mutableStateOf("") }
    var fKind by rememberSaveable { mutableStateOf("") }
    var fInvolvement by rememberSaveable { mutableStateOf("") }
    var fPartner by rememberSaveable { mutableStateOf("") }
    var fSeries by rememberSaveable { mutableStateOf("") }
    val filter = ActivityFilter(fYear, fMonth, fKind, fInvolvement, fPartner, fSeries)
    var filtering by rememberSaveable { mutableStateOf(false) }
    var backFromFilter by remember { mutableStateOf(false) }
    val hasActivities = (state as? ActivitiesList.Loaded)?.list?.isNotEmpty() == true
    if (filtering && state is ActivitiesList.Loaded) {
        BackHandler { filtering = false; backFromFilter = true }
        ActivityFilterPage(state.list, settings, filter, onFilter = { f ->
            fYear = f.year; fMonth = f.month; fKind = f.kind; fInvolvement = f.involvement; fPartner = f.partner; fSeries = f.series
        }, onDone = { filtering = false; backFromFilter = true })
        return
    }
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        // The other tools in one compact row of small buttons, before the list so they are found without going
        // through every row, but not a column of big buttons above it (reviewer, 2026-12-21: the list was pushed off
        // the screen).
        val tools = listOfNotNull(
            onReport?.takeIf { hasActivities }?.let { ClassicRow.Chip("report", stringResource(R.string.report_heading), R.drawable.ic_tool_reports, it) },
            onImport?.let { ClassicRow.Chip("import", stringResource(R.string.activity_import_heading), R.drawable.ic_action_import, it) },
            onExport?.takeIf { hasActivities }?.let { ClassicRow.Chip("export", stringResource(R.string.activity_export), R.drawable.ic_action_export, it) },
            if (canSetUp) ClassicRow.Chip("setup", stringResource(R.string.activity_setup_heading), R.drawable.ic_action_settings, onKinds) else null)
        if (tools.isNotEmpty()) add(ClassicRow.Chips("tools", tools))
        // Waiting to be added: each opens its activity already filled in, to check and add.
        if (canEdit && requests.isNotEmpty()) {
            add(ClassicRow.Heading("h-requests", pluralStringResource(R.plurals.activity_requests_heading, requests.size, requests.size)))
            requests.forEach { r ->
                add(ClassicRow.Item("r-${r.id}", r.activity.title.ifBlank { r.groupName },
                    stringResource(R.string.activity_request_detail, Dates.shown(r.activity.date), r.requestedBy), openLabel,
                    R.drawable.ic_tone_wait) { onRequest(r) })
            }
        }
        when (state) {
            ActivitiesList.Loading -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            is ActivitiesList.Problem -> {
                add(ClassicRow.Line("problem", stringResource(state.message), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again), ClassicRow.FILLED, onClick = onReload))
            }
            is ActivitiesList.Loaded -> {
                if (state.list.isEmpty()) {
                    add(ClassicRow.Line("none", stringResource(R.string.activities_none), live = true, tone = ClassicRow.EMPTY))
                } else {
                    val now = today()
                    val thisMonth = state.list.count { it.date.take(7) == now.take(7) }
                    val thisYear = state.list.count { it.date.take(4) == now.take(4) }
                    // As two cards (reviewer, 2026-12-27: a compact dashboard before the list).
                    add(ClassicRow.Figures("counts", listOf(ClassicRow.Figure(stringResource(R.string.activities_stat_month), thisMonth.toString()),
                        ClassicRow.Figure(stringResource(R.string.activities_stat_year), thisYear.toString()))))
                    // The filter opens on its own page, like the members filter; it says what it shows, and how many.
                    add(ClassicRow.Action("filter", stringResource(R.string.finance_filter_button, filterWords(filter)), dropDown = true) {
                        filtering = true
                    })
                    val inFilter = filter.apply(state.list)
                    // Said only when the filter leaves some out.
                    if (inFilter.size != state.list.size)
                        add(ClassicRow.Line("showing", pluralStringResource(R.plurals.activities_showing, state.list.size, inFilter.size, state.list.size), live = true))
                    val shown = ActivityRules.sorted(ActivityRules.matching(inFilter, query))
                    if (shown.isEmpty() && query.isBlank()) {
                        add(ClassicRow.Line("none-year", stringResource(R.string.activities_none_match), live = true, tone = ClassicRow.EMPTY))
                    }
                    if (query.isNotBlank()) {
                        add(ClassicRow.Line("found", if (shown.isEmpty()) stringResource(R.string.members_no_match)
                            else stringResource(R.string.members_found, shown.size), live = true))
                    }
                    shown.groupBy { it.date.take(7) }.forEach { (month, inMonth) ->
                        add(ClassicRow.Heading("m-$month", stringResource(R.string.activities_month, monthName(month), inMonth.size)))
                        inMonth.forEach { activity ->
                            val (first, second) = summaryLines(activity, settings)
                            add(ClassicRow.Item(activity.id, first, second, openLabel) { onOpen(activity) })
                        }
                    }
                }
            }
        }
        // Offers to tidy, only while there is something to tidy, after the list: occasional, not in the way of it.
        if (pastGuests > 0) add(ClassicRow.Action("past-guests", pluralStringResource(R.plurals.activity_past_guests_offer, pastGuests, pastGuests),
            ClassicRow.QUIET, onClick = onPastGuests))
        if (partnerGroups > 0) add(ClassicRow.Action("partners", pluralStringResource(R.plurals.partner_names_offer, partnerGroups, partnerGroups),
            ClassicRow.QUIET, onClick = onPartners))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(R.string.activities_heading))
        if (canEdit) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.activities_add))
            }
        }
        if (hasActivities) TextInput(query, { query = it }, stringResource(R.string.activities_search), kind = InputKind.Words)
    }, rows = rows, focusId = if (backFromFilter) "filter" else returnTo, findable = false)
}

/** "2026-10" -> "October 2026" in the phone's language. */
private fun monthName(month: String): String = runCatching {
    SimpleDateFormat("LLLL yyyy", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM", Locale.ROOT).parse(month)!!)
}.getOrDefault(month)

/** Everything recorded about one activity, each part read as one line; with Change, Repeat and Remove for editors. */
@Composable
fun ActivityDetailsScreen(
    activity: Activity,
    canEdit: Boolean,
    busy: Boolean,
    notice: Notice?,
    onEdit: () -> Unit,
    onRepeat: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    /** The organisation's own questions, to show their answers. */
    form: MemberForm = MemberForm(emptyList()),
    /** Certificates for those who took part (owner, 2026-12-18), for one who may give them; null otherwise. */
    certificates: String? = null,
    onCertificates: () -> Unit = {},
    /** What was given out or received at it, from Inventory (owner, 2026-12-28), for one who may see Inventory. */
    things: List<String> = emptyList()
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Page(top = { Heading(activity.title.ifBlank { kindName(activity.kind) }) }) {
        if (notice != null) StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        val rows = buildList {
            add(stringResource(R.string.activity_date) to Dates.shown(activity.date))
            add(stringResource(R.string.activity_kind) to kindName(activity.kind))
            add(stringResource(R.string.activity_involvement) to involvementName(activity.involvement))
            if (activity.partners.isNotEmpty()) add(stringResource(R.string.activity_partners) to activity.partners.joinToString(", "))
            if (activity.place.isNotBlank()) add(stringResource(R.string.activity_place) to activity.place)
            if (activity.series.isNotBlank()) add(stringResource(R.string.activity_series) to activity.series)
            if (activity.area.isNotBlank()) add(stringResource(R.string.activity_area_name) to activity.area)
            add(stringResource(R.string.activity_members) to
                (activity.members.map { it.name }.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: stringResource(R.string.member_not_given)))
            if (activity.guestNames.isNotEmpty()) add(stringResource(R.string.activity_guests) to activity.guestNames.joinToString(", "))
            activity.reached?.let { add(stringResource(R.string.activity_reach_heading) to reachedWords(it)) }
            if (activity.notes.isNotBlank()) add(stringResource(R.string.activity_notes) to activity.notes)
            if (things.isNotEmpty()) add(stringResource(R.string.activity_things) to things.joinToString(". "))
        }
        Section {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).readAsOne("$label: $value").padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (activity.values.isNotEmpty()) {
            SectionTitle(stringResource(R.string.activity_more_heading))
            DetailsList(form, activity.values)
        }
        if (canEdit) {
            Button(onClick = onEdit, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.activity_change)) }
            OutlinedButton(onClick = onRepeat, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.activity_repeat)) }
            if (!confirming) {
                OutlinedButton(onClick = { confirming = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.activity_delete))
                }
            } else {
                StatusText(stringResource(R.string.activity_delete_confirm), isError = true, Modifier.padding(horizontal = 4.dp))
                Button(
                    onClick = { confirming = false; onDelete() }, enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text(stringResource(R.string.activity_delete_yes)) }
                OutlinedButton(onClick = { confirming = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.activity_delete_no))
                }
            }
        }
        if (certificates != null) OutlinedButton(onClick = onCertificates, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(certificates)
        }
        if (busy) StatusText(stringResource(R.string.working), isError = false)
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_activities))
        }
    }
}

private const val NEW = "@new"
/** Before a person's id among the guests offered: someone in People, not a typed name. */
private const val PERSON = "@person:"
private const val NONE = ""

/**
 * Recording an activity ([start] id empty) or changing one, mostly by choosing: the date (today),
 * kind, how the organisation was involved, partners and place from names used before, the members
 * who took part (picked from the register), guests, and the series it belongs to, which is
 * suggested from earlier activities of the same kind with the same partner. A title and notes
 * are optional.
 */
@Composable
fun ActivityEditScreen(
    start: Activity?,
    all: List<Activity>,
    settings: ActivitySettings,
    members: List<Person>?,
    busy: Boolean,
    notice: Notice?,
    onSave: (Activity) -> Unit,
    onCancel: () -> Unit,
    /** The member form, so each member in the list shows what the members list shows (tells namesakes apart). */
    memberForm: MemberForm? = null,
    /** Member id -> position, offered first when choosing who took part. */
    officeHolders: Map<String, String> = emptyMap(),
    /** People in roles who are not members (for those given the roles), offered as guests with their roles' names. */
    others: List<Pair<ActivityMember, String>> = emptyList(),
    /** The groups this person may add people to (id to name): a guest typed by name can be kept in People in one. */
    keepIn: List<Pair<String, String>> = emptyList(),
    /** Keeps a typed guest in People in a group, then hands back the person to link as this guest. */
    onKeepGuest: (name: String, group: String, kept: (ActivityMember) -> Unit) -> Unit = { _, _, _ -> },
    /**
     * The group someone new typed as a guest goes into at once (Guests, for whoever records activities); null: they stay
     * a name, as before. Someone with the same name among those offered is asked about first ("Same person?").
     */
    newGuestsInto: String? = null,
    /** Those of [others] in the Guests group: offered first when a guest is chosen. */
    inGuests: Set<String> = emptySet(),
    /** Opened from a meeting sent to Activities: lets it go without adding it (owner, 2026-12-27). */
    onDrop: (() -> Unit)? = null
) {
    val isNew = start == null || start.id.isEmpty()
    var date by rememberSaveable { mutableStateOf(start?.date ?: today()) }
    var kind by rememberSaveable { mutableStateOf(start?.kind.orEmpty()) }
    var involvement by rememberSaveable { mutableStateOf(start?.involvement ?: Activity.HELD) }
    var partners by rememberSaveable { mutableStateOf(start?.partners.orEmpty()) }
    var newPartner by rememberSaveable { mutableStateOf<String?>(null) }
    var place by rememberSaveable { mutableStateOf(start?.place.orEmpty()) }
    var newPlace by rememberSaveable { mutableStateOf(false) }
    var chosenIds by rememberSaveable { mutableStateOf(start?.members?.map { it.id }.orEmpty()) }
    var guests by rememberSaveable { mutableStateOf(start?.guests.orEmpty()) }
    // Guests chosen from People, by id, so their page lists this activity (owner, 2026-12-01: one person, linked everywhere).
    var guestIds by rememberSaveable { mutableStateOf(start?.people?.map { it.id }.orEmpty()) }
    // Guests kept in People from this page, known before the list of People shows them.
    var keptHere by remember { mutableStateOf<List<ActivityMember>>(emptyList()) }
    val knownGuests = (others.map { it.first } + start?.people.orEmpty() + keptHere).distinctBy { it.id }
    // Choosing a guest on a page with a search box (owner, 2026-12-06), focus back on "Add a guest" after.
    var pickingGuest by rememberSaveable { mutableStateOf(false) }
    var backFromGuest by remember { mutableStateOf(false) }
    val guestFocus = remember { FocusRequester() }
    // What the app filled in from earlier activities, said once so nothing changes unnoticed.
    var placeSuggested by remember { mutableStateOf<String?>(null) }
    var titleSuggested by remember { mutableStateOf<String?>(null) }
    var series by rememberSaveable { mutableStateOf(start?.series.orEmpty()) }
    var seriesTouched by rememberSaveable { mutableStateOf(!isNew || !start?.series.isNullOrEmpty()) }
    var newSeries by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf(start?.title.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(start?.notes.orEmpty()) }
    var area by rememberSaveable { mutableStateOf(start?.area.orEmpty()) }
    var areaTouched by rememberSaveable { mutableStateOf(!isNew || !start?.area.isNullOrEmpty()) }
    var newArea by rememberSaveable { mutableStateOf(false) }
    var areaSuggested by remember { mutableStateOf<String?>(null) }
    var kindError by remember { mutableStateOf(false) }
    // People reached, as typed: the total, whether it is an estimate, and each of the organisation's groups.
    val reachGroups = (settings.reachGroups + start?.reached?.parts.orEmpty().map { it.first })
        .distinctBy { it.lowercase() }
    var reachTotal by rememberSaveable { mutableStateOf(start?.reached?.total?.takeIf { it > 0 }?.toString().orEmpty()) }
    var reachEstimate by rememberSaveable { mutableStateOf(start?.reached?.estimate ?: false) }
    var reachParts by rememberSaveable { mutableStateOf(start?.reached?.parts.orEmpty().map { it.first + "\u0000" + it.second }) }
    fun partOf(group: String) = reachParts.firstOrNull { it.substringBefore('\u0000').equals(group, ignoreCase = true) }?.substringAfter('\u0000').orEmpty()
    fun setPart(group: String, typed: String) {
        reachParts = reachParts.filterNot { it.substringBefore('\u0000').equals(group, ignoreCase = true) } + (group + "\u0000" + typed)
    }
    var reachError by remember { mutableStateOf<ReachInput.Read.Problem?>(null) }
    val reachFocus = remember { InputFocus() }
    var counting by rememberSaveable { mutableStateOf(false) }
    var backFromCounting by remember { mutableStateOf(false) }
    val countFocus = remember { FocusRequester() }
    var suggested by remember { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // The organisation's own questions, answered like the member form's.
    val form = settings.form
    val answers = rememberSaveable(saver = answersSaver) {
        mutableStateMapOf<String, Any?>().apply { start?.values?.forEach { (id, value) -> put(id, asAnswer(value)) } }
    }
    val fieldErrors = remember { mutableStateMapOf<String, Int>() }
    val fieldFocus = remember { mutableMapOf<String, InputFocus>() }
    var pickingField by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedField by remember { mutableStateOf<String?>(null) }
    val fieldPickFocus = remember { FocusRequester() }

    fun answer(field: FormField, value: Any?) {
        answers[field.id] = value
        fieldErrors.remove(field.id)
        // A choice the new answer no longer offers (an island of another atoll) is cleared.
        repeat(form.inUse.size) {
            form.inUse.filter { it.choicesFrom != null }.forEach { other ->
                val chosen = answers[other.id] as? String
                if (!chosen.isNullOrEmpty() && chosen !in form.options(other, answers)) answers.remove(other.id)
            }
        }
    }
    var backFromPicking by remember { mutableStateOf(false) }
    val pickFocus = remember { FocusRequester() }

    // A new activity of the same kind with the same partner as an earlier series is most likely
    // the next session of it: chosen for the person, and said, until they choose otherwise.
    LaunchedEffect(kind, partners) {
        if (!seriesTouched) {
            val guess = ActivityRules.suggestedSeries(all, kind, partners)
            series = guess.orEmpty()
            suggested = guess
        }
    }
    // The report area last used with this partner or kind, offered and said, until the person chooses.
    LaunchedEffect(kind, partners) {
        if (settings.askArea && !areaTouched) {
            val guess = ActivityRules.suggestedArea(all, kind, partners)
            area = guess.orEmpty()
            areaSuggested = guess
        }
    }
    // The place last used with this partner, when no place is chosen yet.
    LaunchedEffect(partners) {
        if (isNew && place.isBlank() && partners.isNotEmpty()) {
            ActivityRules.suggestedPlace(all, partners)?.let { place = it; placeSuggested = it }
        }
    }
    // The next session of a series usually has the same title.
    LaunchedEffect(series) {
        if (isNew && title.isBlank() && series.isNotBlank()) {
            ActivityRules.suggestedTitle(all, series)?.let { title = it; titleSuggested = it }
        }
    }

    pickingField?.let { id -> form.field(id) }?.let { field ->
        val options = if (field.type == FieldType.Country) Countries.all() else form.options(field, answers).map { it to field.shownChoice(it) }
        BackHandler { pickedField = field.id; pickingField = null }
        ChoicePage(field.shown, options, answers[field.id] as? String, if (field.required) null else stringResource(R.string.field_not_chosen),
            onPick = { answer(field, it.ifEmpty { null }); pickedField = field.id; pickingField = null },
            onCancel = { pickedField = field.id; pickingField = null })
        return
    }

    if (picking && members != null) {
        BackHandler { picking = false; backFromPicking = true }
        val offered = officeHolders.keys + chosenIds
        MemberPickPage(members, chosenIds, memberForm, officeHolders,
            suggested = ActivityRules.oftenTakePart(all.filter { it.id != start?.id }, kind, partners, offered),
            onDone = { chosenIds = it; picking = false; backFromPicking = true })
        return
    }

    if (pickingGuest) {
        val done = { pickingGuest = false; backFromGuest = true }
        val guestsWord = stringResource(R.string.group_guests)
        val usedBefore = stringResource(R.string.activity_guest_named_before)
        PersonFindPage(
            heading = stringResource(R.string.activity_add_guest),
            // People in People (Guests first), then names used before that are kept nowhere yet.
            all = others.filter { it.first.id !in guestIds }.map { (m, roles) -> Findable(PERSON + m.id, m.name, roles, m.id in inGuests) } +
                settings.guests.filter { g -> guests.none { it.equals(g, ignoreCase = true) } }.map { Findable(it, it, usedBefore) },
            firstHeading = guestsWord,
            restHeading = stringResource(R.string.activity_guest_others),
            elsewhereHeading = stringResource(R.string.find_maybe_elsewhere),
            addNew = R.string.activity_guest_add_new,
            onPick = { f ->
                if (f.key.startsWith(PERSON)) guestIds = guestIds + f.key.removePrefix(PERSON) else guests = guests + f.key
                done()
            },
            onNew = { name ->
                // Someone new goes straight into Guests, linked (one person), when this person records into it.
                val group = newGuestsInto
                if (group == null) guests = guests + name
                else onKeepGuest(name, group) { person -> keptHere = keptHere + person; guestIds = guestIds + person.id }
                done()
            },
            onCancel = done
        )
        return
    }

    fun save() {
        kindError = kind.isEmpty()
        fieldErrors.clear()
        val asked = form.inUse.filter { form.shows(it, answers) }
        asked.forEach { field -> FieldInput.problem(field, answers[field.id])?.let { fieldErrors[field.id] = it } }
        val reachRead = ReachInput.read(reachTotal, reachEstimate, reachGroups.map { it to partOf(it) })
        reachError = reachRead as? ReachInput.Read.Problem
        if (kindError) return
        if (reachError != null) { reachFocus.request(); return }
        if (fieldErrors.isNotEmpty()) {
            asked.firstOrNull { it.id in fieldErrors && it.id in fieldFocus }?.let { fieldFocus[it.id]?.request() }
            return
        }
        val byId = (members.orEmpty().map { ActivityMember(it.id, it.name) } + start?.members.orEmpty()).associateBy { it.id }
        onSave(Activity(
            id = start?.id.orEmpty(),
            date = date,
            kind = kind,
            involvement = involvement,
            title = title.trim(),
            partners = partners,
            place = place.trim(),
            members = chosenIds.mapNotNull { byId[it] },
            guests = guests,
            people = guestIds.mapNotNull { id -> knownGuests.firstOrNull { it.id == id } },
            series = series.trim(),
            notes = notes.trim(),
            area = if (settings.askArea) area.trim() else start?.area.orEmpty(),
            reached = (reachRead as? ReachInput.Read.Fine)?.reached,
            values = asked.associate { it.id to FieldInput.stored(it, answers[it.id]) }.filterValues { it != null }.mapValues { it.value!! },
            fromMeeting = start?.fromMeeting.orEmpty()
        ))
    }

    if (counting) {
        BackHandler { counting = false; backFromCounting = true }
        DoorCounterPage(start = reachTotal.trim().toIntOrNull() ?: 0,
            onUse = { n -> reachTotal = if (n > 0) n.toString() else ""; reachEstimate = false; reachError = null; counting = false; backFromCounting = true },
            onCancel = { counting = false; backFromCounting = true })
        return
    }

    Page(top = { Heading(stringResource(if (isNew) R.string.activities_add else R.string.activity_change)) }) {
        Section {
            DateChoice(stringResource(R.string.activity_date), date, !busy) { date = it ?: today() }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.activity_kind), settings.allKinds.map { it to kindName(it) }, kind, !busy) {
                kind = it; kindError = false
            }
            if (kindError) StatusText(stringResource(R.string.activity_kind_missing), isError = true, Modifier.padding(horizontal = 16.dp))
        }
        Section {
            RadioChoices(stringResource(R.string.activity_involvement), Activity.INVOLVEMENTS.map { it to involvementName(it) }, involvement, !busy) {
                involvement = it
            }
        }

        SectionTitle(stringResource(R.string.activity_partners))
        Section {
            partners.forEachIndexed { index, partner ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(partner, style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { partners = partners - partner }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.activity_remove_named, partner))
                    }
                }
            }
            if (partners.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val known = settings.partners.filter { p -> partners.none { it.equals(p, ignoreCase = true) } }
            DropDownChoice(
                stringResource(R.string.activity_add_partner),
                known.map { it to it } + (NEW to stringResource(R.string.activity_someone_new)),
                null, !busy
            ) { if (it == NEW) newPartner = "" else partners = partners + it }
            if (newPartner != null) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextInput(newPartner.orEmpty(), { newPartner = it }, stringResource(R.string.activity_partner_name), kind = InputKind.Words, enabled = !busy)
                    Button(
                        onClick = { newPartner?.trim()?.takeIf { it.isNotEmpty() }?.let { partners = partners + it }; newPartner = null },
                        enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    ) { Text(stringResource(R.string.activity_add_this_partner)) }
                }
            }
        }

        Section {
            DropDownChoice(
                stringResource(R.string.activity_place),
                listOf(NONE to stringResource(R.string.activity_no_place)) +
                    (settings.places + listOf(place).filter { it.isNotBlank() }).distinct().map { it to it } +
                    (NEW to stringResource(R.string.activity_somewhere_new)),
                place, !busy
            ) { placeSuggested = null; if (it == NEW) { newPlace = true; place = "" } else { newPlace = false; place = it } }
            if (placeSuggested != null) {
                StatusText(stringResource(R.string.activity_place_suggested, placeSuggested.orEmpty()), isError = false, Modifier.padding(horizontal = 16.dp))
            }
            if (newPlace) {
                Column(Modifier.padding(16.dp)) {
                    TextInput(place, { place = it }, stringResource(R.string.activity_place_name), kind = InputKind.Words, enabled = !busy)
                }
            }
        }

        SectionTitle(stringResource(R.string.activity_members))
        Section {
            if (members == null) {
                Text(stringResource(R.string.activity_members_not_allowed), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
            } else {
                val names = members.filter { it.id in chosenIds }.map { it.name }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).focusRequester(pickFocus)
                        .clickable(enabled = !busy, onClickLabel = stringResource(R.string.choice_choose), role = Role.Button) { picking = true }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(pluralStringResource(R.plurals.activity_members_chosen, chosenIds.size, chosenIds.size), style = MaterialTheme.typography.titleMedium)
                    if (names.isNotEmpty()) Text(names.joinToString(", "), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // The next session of a series: start from who came last time, then untick whoever did not come.
                val last = if (chosenIds.isEmpty() && series.isNotBlank()) ActivityRules.lastInSeries(all.filter { it.id != start?.id }, series) else null
                val again = last?.members?.map { it.id }?.filter { id -> members.any { it.id == id } }.orEmpty()
                if (last != null && again.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    TextButton(onClick = { chosenIds = again }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp)) {
                        Text(pluralStringResource(R.plurals.activity_members_like_last, again.size, again.size, Dates.shown(last.date)))
                    }
                }
            }
        }

        // Guests from outside, chosen from names used before like partners.
        SectionTitle(stringResource(R.string.activity_guests))
        Section {
            guests.forEachIndexed { index, guest ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(guest, style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { guests = guests - guest }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.activity_remove_named, guest))
                    }
                    // A person kept nowhere yet: kept in People in a group, then linked as this guest (one person).
                    if (keepIn.isNotEmpty()) DropDownChoice(stringResource(R.string.activity_keep_guest, guest), keepIn, null, !busy) { group ->
                        onKeepGuest(guest, group) { person ->
                            keptHere = keptHere + person
                            guests = guests - guest
                            guestIds = guestIds + person.id
                        }
                    }
                }
            }
            guestIds.mapNotNull { id -> knownGuests.firstOrNull { it.id == id } }.forEachIndexed { index, guest ->
                if (index > 0 || guests.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    // Said with their roles, so a namesake is told apart: "Hassan, Volunteers".
                    Text(others.firstOrNull { it.first.id == guest.id }?.let { "${guest.name}, ${it.second}" } ?: guest.name, style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { guestIds = guestIds - guest.id }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.activity_remove_named, guest.name))
                    }
                }
            }
            if (guests.isNotEmpty() || guestIds.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TextButton(onClick = { pickingGuest = true }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp).focusRequester(guestFocus)) {
                Text(stringResource(R.string.activity_add_guest))
            }
        }

        // People reached: for an audience too large to name (an awareness camp, a council's public meeting).
        SectionTitle(stringResource(R.string.activity_reach_heading))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.activity_reach_intro), style = MaterialTheme.typography.bodyMedium)
                val problem = reachError
                TextInput(reachTotal, { reachTotal = it.filter { c -> c.isDigit() }; reachError = null }, stringResource(R.string.activity_reach_total),
                    kind = InputKind.Number, enabled = !busy, focus = reachFocus,
                    error = problem?.takeIf { it.group.isEmpty() }?.let { stringResource(it.message) },
                    help = if (reachGroups.isEmpty()) null else stringResource(R.string.activity_reach_total_help))
                reachGroups.forEach { group ->
                    TextInput(partOf(group), { setPart(group, it.filter { c -> c.isDigit() }); reachError = null },
                        stringResource(R.string.activity_reach_part, group), kind = InputKind.Number, enabled = !busy,
                        error = problem?.takeIf { it.group == group }?.let { stringResource(it.message) })
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.activity_reach_estimate), stringResource(R.string.activity_reach_estimate_help), reachEstimate, !busy) {
                reachEstimate = it
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TextButton(onClick = { counting = true }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp).focusRequester(countFocus)) {
                Text(stringResource(R.string.activity_reach_count))
            }
        }

        // The organisation's own questions (Set up activities), with every kind of answer and condition.
        val ownFields = form.inUse.filter { form.shows(it, answers) }
        if (ownFields.isNotEmpty()) {
            SectionTitle(stringResource(R.string.activity_more_heading))
            ownFields.forEach { field ->
                Section {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        FieldAnswer(
                            field = field,
                            options = form.options(field, answers),
                            value = answers[field.id],
                            error = fieldErrors[field.id]?.let { stringResource(it) },
                            enabled = !busy,
                            focus = fieldFocus.getOrPut(field.id) { InputFocus() },
                            pickModifier = if (field.id == pickedField) Modifier.focusRequester(fieldPickFocus) else Modifier,
                            onPick = { pickingField = field.id }
                        ) { answer(field, it) }
                    }
                }
            }
        }

        Section {
            DropDownChoice(
                stringResource(R.string.activity_series),
                listOf(NONE to stringResource(R.string.activity_no_series)) +
                    (ActivityRules.seriesNames(all) + listOf(series).filter { it.isNotBlank() }).distinct().map { it to it } +
                    (NEW to stringResource(R.string.activity_new_series)),
                series, !busy
            ) {
                seriesTouched = true
                suggested = null
                if (it == NEW) { newSeries = true; series = "" } else { newSeries = false; series = it }
            }
            if (suggested != null) {
                StatusText(stringResource(R.string.activity_series_suggested, suggested.orEmpty()), isError = false, Modifier.padding(horizontal = 16.dp))
            }
            if (newSeries) {
                Column(Modifier.padding(16.dp)) {
                    TextInput(series, { series = it }, stringResource(R.string.activity_series_name),
                        help = stringResource(R.string.activity_series_help), enabled = !busy)
                }
            }
        }

        // The annual report's area, when the organisation asks it (Set up activities); may be left empty.
        if (settings.askArea) Section {
            val known = (settings.areas + listOf(area)).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
            DropDownChoice(stringResource(R.string.activity_area), listOf(NONE to stringResource(R.string.activity_area_none)) +
                known.map { it to it } + (NEW to stringResource(R.string.activity_area_new)), if (newArea) NEW else area.ifBlank { NONE }, !busy) {
                areaTouched = true
                areaSuggested = null
                when (it) {
                    NEW -> { newArea = true; area = "" }
                    NONE -> { newArea = false; area = "" }
                    else -> { newArea = false; area = it }
                }
            }
            if (areaSuggested != null) StatusText(stringResource(R.string.activity_area_suggested, areaSuggested.orEmpty()), isError = false,
                Modifier.padding(horizontal = 16.dp))
            if (newArea) Column(Modifier.padding(16.dp)) {
                TextInput(area, { area = it }, stringResource(R.string.activity_area_name), help = stringResource(R.string.activity_area_help), enabled = !busy)
            }
        }

        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it; titleSuggested = null }, stringResource(R.string.activity_title), help = stringResource(R.string.activity_optional), enabled = !busy)
                if (titleSuggested != null) {
                    StatusText(stringResource(R.string.activity_title_suggested), isError = false)
                }
                TextInput(notes, { notes = it }, stringResource(R.string.activity_notes), kind = InputKind.Lines,
                    help = stringResource(R.string.activity_optional), enabled = !busy)
            }
        }

        if (kindError || fieldErrors.isNotEmpty()) StatusText(stringResource(R.string.member_check_answers), isError = true)
        Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (isNew) R.string.access_add_button else R.string.access_save_button))
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
        onDrop?.let { drop ->
            TextButton(onClick = drop, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.activity_request_drop))
            }
        }
    }
    LaunchedEffect(backFromPicking) { if (backFromPicking) runCatching { pickFocus.requestFocus() } }
    LaunchedEffect(backFromGuest) { if (backFromGuest) { runCatching { guestFocus.requestFocus() }; backFromGuest = false } }
    LaunchedEffect(pickedField) { if (pickedField != null) runCatching { fieldPickFocus.requestFocus() } }
    LaunchedEffect(backFromCounting) { if (backFromCounting) runCatching { countFocus.requestFocus() } }
}

/**
 * Counting people at the door (owner, 2026-11-16: an audience of 200 cannot be ticked one by one): one big button adds
 * one, with a short vibration, and the number is said each time, so a volunteer who cannot see the screen counts as
 * well as anyone. "Use this number" puts it in People reached.
 */
@Composable
private fun DoorCounterPage(start: Int, onUse: (Int) -> Unit, onCancel: () -> Unit) {
    var n by rememberSaveable { mutableStateOf(start) }
    val view = androidx.compose.ui.platform.LocalView.current
    fun buzz() { view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP) }
    val counted = pluralStringResource(R.plurals.activity_count_now, n, n)
    val addWords = stringResource(R.string.activity_count_add)
    Page(top = { Heading(stringResource(R.string.activity_count_heading)) }) {
        Text(stringResource(R.string.activity_count_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        // The number, said whenever it changes.
        Text(counted, style = MaterialTheme.typography.displayMedium, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite })
        Button(onClick = { n += 1; buzz() }, modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp)
            .semantics { contentDescription = "$addWords. $counted" }) {
            Text(stringResource(R.string.activity_count_add), style = MaterialTheme.typography.headlineMedium)
        }
        OutlinedButton(onClick = { if (n > 0) { n -= 1; buzz() } }, enabled = n > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.activity_count_take_off))
        }
        Button(onClick = { onUse(n) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(R.plurals.activity_count_use, n, n))
        }
        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * Choosing who took part, in the order people are usually picked: those already chosen, office
 * holders, up to three who often take part in activities like this one, then everyone else A to
 * Z (former members last). Typing searches everyone. Each row says what tells namesakes apart.
 */
@Composable
private fun MemberPickPage(
    members: List<Person>,
    chosen: List<String>,
    form: MemberForm?,
    officeHolders: Map<String, String>,
    suggested: List<String>,
    onDone: (List<String>) -> Unit
) {
    var picked by rememberSaveable { mutableStateOf(chosen) }
    var query by rememberSaveable { mutableStateOf("") }
    val byName = compareByDescending<Person> { it.current }.thenBy { it.name.lowercase() }
    // The groups are worked out once, when the page opens: ticking someone never moves them, so
    // focus stays where it is.
    val groups = remember(members) {
        val chosenFirst = members.filter { it.id in chosen }.sortedWith(byName)
        val holders = members.filter { it.id in officeHolders && it.id !in chosen }.sortedWith(byName)
        val often = suggested.mapNotNull { id -> members.firstOrNull { it.id == id && it.current } }
        val shown = (chosenFirst + holders + often).map { it.id }.toSet()
        listOf(chosenFirst, holders, often, members.filter { it.id !in shown }.sortedWith(byName))
    }
    Page(top = {
        Heading(stringResource(R.string.activity_choose_members))
        Button(onClick = { onDone(picked) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(R.plurals.activity_members_done, picked.size, picked.size))
        }
    }) {
        TextInput(query, { query = it }, stringResource(R.string.members_search), kind = InputKind.Words)

        @Composable
        fun Rows(list: List<Person>) {
            if (list.isEmpty()) return
            Section {
                list.forEachIndexed { index, person -> key(person.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(person.name, memberDetail(person, form, officeHolders[person.id]), person.id in picked) { on ->
                        picked = if (on) picked + person.id else picked - person.id
                    }
                } }
            }
        }

        if (query.isNotBlank()) {
            // By name, or by member number when the organisation keeps one.
            val number = form?.memberNumber
            val q = query.trim()
            val found = members.filter { p ->
                p.name.contains(q, ignoreCase = true) ||
                    (number != null && mv.mns.ngo.data.FormField.answerText(p.listValues[number.id])?.trim()?.equals(q, ignoreCase = true) == true)
            }.sortedWith(byName)
            StatusText(if (found.isEmpty()) stringResource(R.string.members_no_match) else stringResource(R.string.members_found, found.size),
                isError = false, Modifier.padding(horizontal = 4.dp))
            Rows(found)
        } else {
            val (chosenFirst, holders, often, rest) = groups
            if (chosenFirst.isNotEmpty()) { SectionTitle(stringResource(R.string.pick_chosen, chosenFirst.size)); Rows(chosenFirst) }
            if (holders.isNotEmpty()) { SectionTitle(stringResource(R.string.pick_office_holders)); Rows(holders) }
            if (often.isNotEmpty()) { SectionTitle(stringResource(R.string.pick_often)); Rows(often) }
            if (rest.isNotEmpty()) {
                // "Everyone else" only when groups above it took some members out.
                SectionTitle(stringResource(if (rest.size == members.size) R.string.pick_all else R.string.pick_everyone_else))
                Rows(rest)
            }
        }
    }
}

/**
 * What tells a member apart in a list: their position, the answers the organisation shows in its
 * members list (Set up members; nothing fixed in the code) and "Former member". Null when there is
 * nothing more than the name.
 */
@Composable
internal fun memberDetail(person: Person, form: MemberForm?, position: String?): String? = buildList {
    if (!position.isNullOrBlank()) add(position)
    form?.listFields?.forEach { field -> shownValue(field, person.listValues[field.id])?.let { add(it) } }
    if (!person.current) add(stringResource(R.string.member_status_former))
}.joinToString(", ").ifEmpty { null }

/**
 * Setting up activities (activities.setup): the organisation's own kinds of activity, its own
 * questions on the activity form (the same field builder as the member form, asked after the core
 * parts the reports rely on), and whether importing activities is offered.
 */
@Composable
fun ActivitySetupScreen(
    settings: ActivitySettings,
    busy: Boolean,
    notice: Notice?,
    focusField: String?,
    onKinds: (List<String>) -> Unit,
    onField: (FormField?) -> Unit,
    onMove: (FormField, Int) -> Unit,
    onImportOn: (Boolean) -> Unit,
    onBack: () -> Unit,
    /** What each activity shows in the activities list, and in what order. */
    onListParts: (List<String>) -> Unit = {},
    /** Whether "Report area" is asked when recording. */
    onAskArea: (Boolean) -> Unit = {},
    /** The groups "People reached" is counted in. */
    onReachGroups: (List<String>) -> Unit = {}
) {
    var own by rememberSaveable(settings.kinds) { mutableStateOf(settings.kinds.joinToString("\n")) }
    var groups by rememberSaveable(settings.reachGroups) { mutableStateOf(settings.reachGroups.joinToString("\n")) }
    Page(top = { Heading(stringResource(R.string.activity_setup_heading)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        SectionTitle(stringResource(R.string.activity_kinds_heading))
        Text(stringResource(R.string.activity_kinds_ready, ActivitySettings.READY_KINDS.map { kindName(it) }.joinToString(", ")),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        TextInput(own, { own = it }, stringResource(R.string.activity_kinds_own), kind = InputKind.Lines,
            help = stringResource(R.string.activity_kinds_own_help), enabled = !busy)
        OutlinedButton(onClick = { onKinds(own.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.activity_kinds_save)) }

        SectionTitle(stringResource(R.string.activity_questions_heading))
        Text(stringResource(R.string.activity_questions_intro), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp))
        if (settings.form.inUse.isNotEmpty()) {
            FieldRows(settings.form, busy, focusField, onField, onMove, forMembers = false)
        }
        Button(onClick = { onField(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.activity_add_question))
        }

        SectionTitle(stringResource(R.string.activity_list_heading))
        Text(stringResource(R.string.activity_list_help), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp))
        ListPartRows(settings, busy, onListParts)

        SectionTitle(stringResource(R.string.activity_area_setup_heading))
        Section {
            CheckRow(stringResource(R.string.activity_area_ask), stringResource(R.string.activity_area_ask_help), settings.askArea, !busy, onChange = onAskArea)
        }

        // People reached: an audience counted as a number, by the organisation's own groups if it keeps them.
        SectionTitle(stringResource(R.string.activity_reach_setup_heading))
        Text(stringResource(R.string.activity_reach_setup_intro), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp))
        TextInput(groups, { groups = it }, stringResource(R.string.activity_reach_groups), kind = InputKind.Lines,
            help = stringResource(R.string.activity_reach_groups_help), enabled = !busy)
        OutlinedButton(onClick = { onReachGroups(groups.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }) },
            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.activity_reach_groups_save)) }

        SectionTitle(stringResource(R.string.activity_import_heading))
        Section {
            CheckRow(stringResource(R.string.activity_import_title), stringResource(R.string.activity_import_description),
                settings.importOn, !busy, onChange = onImportOn)
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_activities))
        }
    }
}

/**
 * The parts an activity's row can show: the ticked ones first, in their order (each with Move up
 * and Move down, never dragging), then the others. At least one stays ticked.
 */
@Composable
private fun ListPartRows(settings: ActivitySettings, busy: Boolean, onChange: (List<String>) -> Unit) {
    val all = ActivitySettings.LIST_PARTS + settings.form.inUse.map { it.id }
    val shown = settings.listParts.filter { it in all }
    val order = shown + all.filter { it !in shown }
    Section {
        order.forEachIndexed { index, part -> key(part) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val name = listPartName(part, settings)
            CheckRow(name, null, part in shown, enabled = !busy && !(part in shown && shown.size == 1)) { on ->
                onChange(if (on) shown + part else shown - part)
            }
            val at = shown.indexOf(part)
            if (at >= 0) {
                MoveButtons(name, canUp = at > 0, canDown = at < shown.lastIndex, enabled = !busy) { by ->
                    onChange(shown.toMutableList().apply { add(at + by, removeAt(at)) })
                }
            }
        } }
    }
}

@Composable
internal fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/**
 * The activities one member took part in, newest first, each read as one line
 * ("12 Oct 2026, Workshop: We held it, with Elections Commission"), as rows of the member's page.
 */
@Composable
internal fun memberActivityRows(activities: List<Activity>, settings: ActivitySettings, shown: Boolean = true,
                                onShow: (Boolean) -> Unit = {}): List<ClassicRow> = buildList {
    add(ClassicRow.Heading("h-activities", pluralStringResource(R.plurals.member_activities, activities.size, activities.size)))
    if (activities.isEmpty()) add(ClassicRow.Line("activities-none", stringResource(R.string.member_activities_none), tone = ClassicRow.EMPTY))
    // A long list starts closed under its count (owner, 2026-11-11), opened with one button.
    else add(ClassicRow.Action("activities-show", stringResource(if (shown) R.string.section_hide_activities else R.string.section_show_activities)) {
        onShow(!shown)
    })
    if (shown) ActivityRules.sorted(activities).forEach { activity ->
        val (first, second) = summaryLines(activity, settings)
        add(ClassicRow.Item("a-" + activity.id, first, second))
    }
}

/** "About 220: Women 120, Men 100." People reached in words, counted or estimated. */
@Composable
internal fun reachedWords(r: mv.mns.ngo.data.Reached): String {
    val number = if (r.estimate) stringResource(R.string.activity_reach_about, r.people) else r.people.toString()
    return if (r.parts.isEmpty()) number else number + ": " + r.parts.joinToString(", ") { (g, n) -> "$g $n" }
}

/**
 * "Bring in past guests" (owner, 2026-12-01): every guest name typed in past activities, with how many activities name
 * them, each ticked to keep in People (in Guests) and link to those activities. Untick a name that is not one person.
 */
@Composable
internal fun PastGuestsPage(all: List<Activity>, busy: Boolean, notice: Notice?, onKeep: (List<String>) -> Unit, onBack: () -> Unit) {
    val names = mv.mns.ngo.data.PastGuests.of(all)
    var ticked by rememberSaveable { mutableStateOf(names.map { it.first }) }
    val chosen = names.map { it.first }.filter { it in ticked }
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.activity_past_guests_intro)))
        names.forEach { (name, count) ->
            add(ClassicRow.Toggle("g-$name", name, pluralStringResource(R.plurals.activity_past_guests_count, count, count), name in ticked, !busy) { on ->
                ticked = if (on) ticked + name else ticked - name
            })
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_activities), enabled = !busy, onClick = onBack))
    }
    // The button stays at the top, out of the list: after checking a long list it is one step away (owner, 2026-12-01).
    ClassicPage(top = {
        Heading(stringResource(R.string.activity_past_guests_heading))
        Button(onClick = { onKeep(chosen) }, enabled = !busy && chosen.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(R.plurals.activity_past_guests_keep, chosen.size, chosen.size))
        }
    }, rows = rows)
}
