package mv.mns.ngo.ui.activities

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
import mv.mns.ngo.data.ActivitiesSource
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityRules
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OfficeHoldersSource
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice
import java.util.Calendar
import mv.mns.ngo.ui.Dates

/** Where the person is inside Activities. */
private sealed interface Place {
    data object List : Place
    data class Details(val activity: Activity) : Place
    /** Certificates for those who took part in [activity] and have none of that kind from it yet. */
    data class Certificates(val activity: Activity) : Place
    /** [request]: opened from a meeting sent to Activities, which goes once it is added or let go. */
    data class Edit(val start: Activity?, val request: mv.mns.ngo.data.ActivityRequest? = null) : Place
    data object Setup : Place
    data object Import : Place
    data class Field(val field: mv.mns.ngo.data.FormField?) : Place
    data object Report : Place
    data object Export : Place
    data object Partners : Place
    /** "Bring in past guests": guest names typed before, kept in People in Guests and linked. */
    data object PastGuests : Place
}

/**
 * The activity log: the list, one activity, recording or changing one, and the organisation's
 * kinds. Members are loaded too (when this person may see the members list) so the people who
 * took part are chosen from the register.
 */
@Composable
fun ActivitiesArea(
    source: ActivitiesSource,
    people: PeopleSource,
    membership: Membership,
    actor: Actor,
    onBack: () -> Unit,
    holdersSource: OfficeHoldersSource = OfficeHoldersSource(),
    /** A new activity prepared elsewhere (from a meeting): its form opens first, and leaving it goes back there. */
    startDraft: Activity? = null
) {
    val orgId = membership.orgId
    val canEdit = membership.can(Permission.EditActivities.id)
    val canSetUp = membership.can(Permission.SetUpActivities.id)
    val canListMembers = listOf(Permission.ListPeople, Permission.ViewPeople, Permission.EditPeople).any { membership.can(it.id) }
    var state by remember { mutableStateOf<ActivitiesList>(ActivitiesList.Loading) }
    var settings by remember { mutableStateOf(ActivitySettings()) }
    var members by remember { mutableStateOf<List<Person>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var place by remember { mutableStateOf<Place>(startDraft?.let { Place.Edit(it) } ?: Place.List) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var focusField by remember { mutableStateOf<String?>(null) }
    var importResult by remember { mutableStateOf<mv.mns.ngo.data.ImportResult?>(null) }
    val scope = rememberCoroutineScope()
    // Certificates for those who took part (owner, 2026-12-18): the kinds this person may give.
    val certificateKinds = mv.mns.ngo.data.Certificates.kindsGiven { membership.can(it) }.filter { it != mv.mns.ngo.data.Certificates.COURSE }
    val certificatesSource = remember { mv.mns.ngo.data.CertificatesSource() }
    var certificatesGiven by remember { mutableStateOf<List<mv.mns.ngo.data.Certificate>>(emptyList()) }

    // Live (data/Live.kt): what anyone saves shows here at once; Try again ([reload]) watches afresh.
    LaunchedEffect(reload) { source.watchSettings(orgId).collect { answer -> answer.getOrNull()?.let { settings = it } } }
    LaunchedEffect(reload) { if (canListMembers) people.watchList(orgId).collect { answer -> answer.getOrNull()?.let { members = it } } }
    var memberForm by remember { mutableStateOf<mv.mns.ngo.data.MemberForm?>(null) }
    var officeHolders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(reload) { if (canListMembers) people.watchForm(orgId).collect { answer -> answer.getOrNull()?.let { memberForm = it } } }
    LaunchedEffect(reload) { if (canListMembers) holdersSource.watch(orgId).collect { answer -> answer.getOrNull()?.let { officeHolders = it } } }
    // People in roles who are not members, offered as guests so their page lists the activity (owner, 2026-12-01).
    val others = mv.mns.ngo.ui.people.rememberOthersInPeople(membership, members.orEmpty().map { it.id }.toSet(), reload)
    // The groups this person may add people to, so a guest typed by name can be kept in People.
    val rolesSource = remember { mv.mns.ngo.data.RolesSource() }
    val allRoles = mv.mns.ngo.ui.people.rememberPeopleRoles(membership, reload)
    // Guests for whoever records activities, and any group they were given to add people to.
    val keepIn = allRoles.filter { it.on && (membership.can(it.editPermission) || mv.mns.ngo.data.BuiltInGroups.recordsInto(membership, it.id)) }
    LaunchedEffect(reload) {
        source.watchList(orgId).collect { answer ->
            state = answer.fold(
                onSuccess = { ActivitiesList.Loaded(it) },
                onFailure = { ActivitiesList.Problem(messageForDatabaseError(it)) }
            )
            // An activity open on screen shows what was just saved, by anyone.
            (place as? Place.Details)?.let { open ->
                answer.getOrNull()?.firstOrNull { it.id == open.activity.id }?.let { place = Place.Details(it) }
            }
        }
    }

    // Meetings sent from committees, waiting to be added (owner, 2026-12-27), for those who record activities.
    var requests by remember { mutableStateOf<List<mv.mns.ngo.data.ActivityRequest>>(emptyList()) }
    LaunchedEffect(reload, canEdit) { if (canEdit) source.watchRequests(orgId).collect { answer -> answer.getOrNull()?.let { requests = it } } }
    val all = (state as? ActivitiesList.Loaded)?.list.orEmpty()
    val context = androidx.compose.ui.platform.LocalContext.current

    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }

    fun go(to: Place) { notice = null; place = to }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            ActivitiesListScreen(
                state = state, canEdit = canEdit, canSetUp = canSetUp, notice = notice, returnTo = returnTo,
                onAdd = { go(Place.Edit(null)) },
                onOpen = { returnTo = it.id; go(Place.Details(it)) },
                onKinds = { focusField = null; go(Place.Setup) },
                onReload = { state = ActivitiesList.Loading; reload++ },
                onBack = onBack,
                onReport = if (membership.can(Permission.ReportActivities.id)) ({ go(Place.Report) }) else null,
                onImport = if (canEdit && settings.importOn) ({ importResult = null; go(Place.Import) }) else null,
                settings = settings,
                // Anyone who may record or report activities exports them, as they choose (owner, 2026-11-16).
                onExport = if (canEdit || membership.can(Permission.ReportActivities.id)) ({ go(Place.Export) }) else null,
                // Partner names written differently, for those who record activities: shown together, the person chooses.
                partnerGroups = if (canEdit) mv.mns.ngo.data.PartnerNames.alike(all, settings.partnersApart).size else 0,
                onPartners = { returnTo = "partners"; go(Place.Partners) },
                pastGuests = if (canEdit && keepIn.any { it.id == mv.mns.ngo.data.BuiltInGroups.GUESTS }) mv.mns.ngo.data.PastGuests.of(all).size else 0,
                onPastGuests = { returnTo = "past-guests"; go(Place.PastGuests) },
                requests = requests,
                onRequest = { r -> returnTo = null; go(Place.Edit(r.activity, r)) }
            )
        }
        is Place.Details -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            // Those who took part, members and others in People (never a typed name), without a certificate from it yet.
            val takers = (shown.activity.members.map { it.id to it.name } + shown.activity.people.map { it.id to it.name }).distinctBy { it.first }
            val without = takers.filter { (id, _) -> certificatesGiven.none { it.fromId == shown.activity.id && it.personKey == id && !it.cancelled } }
            LaunchedEffect(shown.activity.id, certificateKinds) {
                certificatesGiven = emptyList()
                if (mv.mns.ngo.data.Certificates.TOOK_PART in certificateKinds) certificatesSource.watchFrom(orgId, mv.mns.ngo.data.Certificates.FROM_ACTIVITY, shown.activity.id,
                    mv.mns.ngo.data.Certificates.TOOK_PART).collect { a -> a.getOrNull()?.let { certificatesGiven = it } }
            }
            // What Inventory recorded at this activity: the same movements, read here, not copied (owner, 2026-12-28).
            var things by remember(shown.activity.id) { mutableStateOf<List<mv.mns.ngo.data.ThingMove>>(emptyList()) }
            if (membership.has(mv.mns.ngo.data.Feature.Inventory) && membership.can(Permission.ViewInventory.id)) LaunchedEffect(shown.activity.id) {
                mv.mns.ngo.data.InventorySource().watchAtActivity(orgId, shown.activity.id).collect { r -> r.getOrNull()?.let { things = it } }
            }
            ActivityDetailsScreen(
                things = things.map { m -> androidx.compose.ui.res.stringResource(if (m.kind == mv.mns.ngo.data.ThingMove.RECEIVED) R.string.activity_thing_received else R.string.activity_thing_given,
                    m.itemName, m.count) },
                certificates = if (certificateKinds.isNotEmpty() && without.isNotEmpty())
                    androidx.compose.ui.res.pluralStringResource(R.plurals.activity_certificates_give, without.size, without.size) else null,
                onCertificates = { go(Place.Certificates(shown.activity)) },
                activity = shown.activity, canEdit = canEdit, busy = busy, notice = notice,
                onEdit = { go(Place.Edit(shown.activity)) },
                onRepeat = {
                    val now = Calendar.getInstance()
                    go(Place.Edit(ActivityRules.repeat(shown.activity, Dates.toStored(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)))))
                },
                onDelete = { run(R.string.activity_deleted, { source.delete(orgId, shown.activity, actor) }) { returnTo = null; place = Place.List } },
                onBack = { go(Place.List) },
                form = settings.form
            )
        }
        is Place.Certificates -> {
            val a = shown.activity
            val takers = (a.members.map { it.id to it.name } + a.people.map { it.id to it.name }).distinctBy { it.first }
                .filter { (id, _) -> certificatesGiven.none { it.fromId == a.id && it.personKey == id && !it.cancelled } }
            val giving = mv.mns.ngo.ui.certificates.rememberCertificateGiving(orgId)
            val orgLook = mv.mns.ngo.ui.documents.rememberOrgLook(orgId)
            val what = a.title.ifBlank { kindName(a.kind) }
            mv.mns.ngo.ui.certificates.GiveCertificatePage(takers.singleOrNull()?.second ?: androidx.compose.ui.res.pluralStringResource(
                R.plurals.activity_people_count, takers.size, takers.size), certificateKinds, giving.settings, listOf(what), busy, notice,
                preview = takers.firstOrNull()?.let { mv.mns.ngo.ui.certificates.CertificatePreview(orgLook, membership.name.orEmpty(), it.second, giving.signers, giving.images) },
                onGive = { kind, opening, title, words, values ->
                    busy = true; notice = null
                    scope.launch {
                        mv.mns.ngo.ui.certificates.giveCertificates(certificatesSource, mv.mns.ngo.data.LookSource(), orgId, orgLook,
                            takers.map { (id, name) -> mv.mns.ngo.data.CertificateFor(id, name) }, kind, opening, title,
                            { mv.mns.ngo.data.CertificateWords.fill(words, values) }, giving.signers, giving.settings, actor,
                            mv.mns.ngo.data.Certificates.FROM_ACTIVITY, a.id, what, giving.signerEmails).fold(
                            onSuccess = { made -> notice = Notice(R.string.certificates_given_count, isError = false, args = listOf(made.size.toString()))
                                place = Place.Details(a) },
                            onFailure = { notice = Notice(messageForDatabaseError(it)) })
                        busy = false
                    }
                },
                onBack = { go(Place.Details(a)) }, startKind = mv.mns.ngo.data.Certificates.TOOK_PART,
                start = mapOf(mv.mns.ngo.data.CertificateWords.ABOUT to what, mv.mns.ngo.data.CertificateWords.DATES to Dates.shown(a.date),
                    mv.mns.ngo.data.CertificateWords.VENUE to a.place))
        }
        is Place.Edit -> {
            val existing = shown.start?.takeIf { it.id.isNotEmpty() }
            val back = { if (existing != null) go(Place.Details(existing)) else if (shown.start != null && shown.start == startDraft) onBack() else go(Place.List) }
            BackHandler(enabled = !busy, onBack = back)
            // Someone else saved this activity while it is being changed here: say so, and keep
            // what was typed (saving puts this version in place of theirs).
            val stored = existing?.let { e -> all.firstOrNull { it.id == e.id } }
            val atStart = remember(shown) { stored }
            val changedElsewhere = !busy && existing != null && stored != atStart
            ActivityEditScreen(
                start = shown.start, all = all, settings = settings, members = members, busy = busy,
                notice = notice ?: if (changedElsewhere) Notice(R.string.changed_elsewhere, isError = false) else null,
                onSave = { activity ->
                    run(if (existing == null) R.string.activity_added else R.string.access_saved, { source.save(orgId, activity, settings, actor) }) {
                        settings = settings.remembering(activity)
                        // Prepared from a meeting: back to the meeting, which then says it is in Activities.
                        if (existing == null && shown.start != null && shown.start == startDraft) onBack()
                        else place = if (existing != null) Place.Details(activity) else Place.List
                    }
                },
                onCancel = back,
                onDrop = shown.request?.let { r -> { run(R.string.activity_request_dropped, { source.dropRequest(orgId, r, actor) }) { place = Place.List } } },
                memberForm = memberForm,
                officeHolders = officeHolders,
                others = others.values.filter { it.current }.map { mv.mns.ngo.data.ActivityMember(it.id, it.name) to it.roles },
                keepIn = keepIn.map { it.id to it.name },
                // Someone new typed as a guest goes straight into Guests, linked (one step, the recorder's own permission).
                newGuestsInto = keepIn.firstOrNull { it.id == mv.mns.ngo.data.BuiltInGroups.GUESTS }?.id,
                inGuests = others.values.filter { mv.mns.ngo.data.BuiltInGroups.GUESTS in it.roleIds }.map { it.id }.toSet(),
                onKeepGuest = { name, group, kept ->
                    keepIn.firstOrNull { it.id == group }?.let { role ->
                        val id = rolesSource.newId(orgId)
                        run(R.string.activity_guest_kept, {
                            rolesSource.save(orgId, role, null, id, name, true, mv.mns.ngo.data.Conditions.today(), "", actor)
                        }) { kept(mv.mns.ngo.data.ActivityMember(id, name)) }
                    }
                }
            )
        }
        Place.Report -> {
            BackHandler { go(Place.List) }
            ReportScreen(all, settings.allKinds, membership.name.orEmpty(), onBack = { go(Place.List) })
        }
        Place.PastGuests -> {
            val back = { go(Place.List) }
            BackHandler(enabled = !busy, onBack = back)
            PastGuestsPage(all, busy, notice,
                onKeep = { names -> run(R.string.activity_past_guests_done, { source.keepPastGuests(orgId, names, all, actor) }) { place = Place.List } },
                onBack = back)
        }
        Place.Partners -> {
            val back = { go(Place.List) }
            BackHandler(enabled = !busy, onBack = back)
            PartnerNamesPage(mv.mns.ngo.data.PartnerNames.alike(all, settings.partnersApart), busy, notice,
                onUse = { from, to -> run(R.string.partner_names_done, { source.renamePartner(orgId, from, to, all, settings, actor) }) {} },
                onApart = { names -> run(R.string.partner_names_kept_apart, {
                    source.keepPartnersApart(orgId, mv.mns.ngo.data.PartnerNames.key(names.first()), settings, actor) }) {} },
                onBack = back)
        }
        Place.Export -> {
            val back = { go(Place.List) }
            BackHandler(onBack = back)
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            ActivityExportPage(all, settings, busy, notice, onExport = { rows, format ->
                val count = rows.size - 1
                val name = context.getString(R.string.activity_export_name, mv.mns.ngo.data.Conditions.today())
                notice = when (format) {
                    ExportFormat.EXCEL -> mv.mns.ngo.ui.ShareFile.table(context, rows, "Activities", "$name.xlsx")
                    ExportFormat.CSV -> mv.mns.ngo.ui.ShareFile.share(context, mv.mns.ngo.data.ExportTable.csv(rows).toByteArray(Charsets.UTF_8), "$name.csv", "text/csv")
                    ExportFormat.TEXT -> {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(mv.mns.ngo.data.ExportTable.text(rows)))
                        Notice(R.string.activity_export_copied, isError = false, args = listOf(count.toString()))
                    }
                }
            }, onBack = back)
        }
        Place.Import -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            ActivityImportScreen(settings, members.orEmpty(), busy, importResult,
                onImport = { rows ->
                    busy = true
                    importResult = null
                    scope.launch {
                        importResult = source.importActivities(orgId, rows, settings, actor, keepGuests = keepIn.any { it.id == mv.mns.ngo.data.BuiltInGroups.GUESTS })
                        busy = false
                    }
                },
                onBack = { go(Place.List) }, memberForm = memberForm,
                existing = (state as? ActivitiesList.Loaded)?.list,
                people = others.values.filter { it.current }.map { mv.mns.ngo.data.ActivityMember(it.id, it.name) to it.roles })
        }
        Place.Setup -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            fun saveSetup(after: ActivitySettings, success: Int = R.string.access_saved, then: () -> Unit = {}) =
                run(success, { source.saveSetup(orgId, settings, after, actor) }) { settings = after; then() }
            ActivitySetupScreen(
                settings = settings, busy = busy, notice = notice, focusField = focusField,
                onKinds = { kinds -> saveSetup(settings.copy(kinds = kinds)) },
                onField = { go(Place.Field(it)) },
                onMove = { field, by -> focusField = field.id; saveSetup(settings.copy(form = settings.form.move(field.id, by)), R.string.setup_moved) },
                onImportOn = { on -> saveSetup(settings.copy(importOn = on)) },
                onListParts = { parts -> saveSetup(settings.copy(listParts = parts)) },
                onAskArea = { on -> saveSetup(settings.copy(askArea = on)) },
                onReachGroups = { list -> saveSetup(settings.copy(reachGroups = list)) },
                onBack = { go(Place.List) }
            )
        }
        is Place.Field -> {
            val back = { focusField = shown.field?.id; go(Place.Setup) }
            BackHandler(enabled = !busy, onBack = back)
            mv.mns.ngo.ui.members.FieldEditScreen(
                form = settings.form, existing = shown.field, canMoveAnswers = false, busy = busy, notice = notice,
                onSave = { field ->
                    val after = settings.copy(form = settings.form.withField(field))
                    run(R.string.access_saved, { source.saveSetup(orgId, settings, after, actor) }) {
                        settings = after
                        focusField = field.id.takeIf { !field.retired }
                        place = Place.Setup
                    }
                },
                onCancel = back,
                forMembers = false
            )
        }
    }
}
