package mv.mns.ngo.ui.inventory

import mv.mns.ngo.ui.forWords
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.ActivitiesSource
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Feature
import mv.mns.ngo.data.InventoryRules
import mv.mns.ngo.data.InventorySource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.SelfServiceSource
import mv.mns.ngo.data.Thing
import mv.mns.ngo.data.ThingMove
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** Where one is in Inventory. */
private sealed interface Place {
    data object List : Place
    data class Thing(val id: String) : Place
    /** A thing being added ("") or changed. */
    data class Edit(val id: String) : Place
    data class Move(val id: String, val kind: String) : Place
    /** Bringing in earlier records from a spreadsheet. */
    data object Import : Place
    /** Inventory settings: whether bringing in earlier records is offered. */
    data object Settings : Place
    /** The keepers' names not linked to People, and one of them being linked ([key]: "" for the list). */
    data class Link(val key: String = "") : Place
}

/**
 * Inventory (owner, 2026-12-28): what the organisation has, who holds how many, and every movement. Those who may see
 * it see everything; those who may record it record anything; any member holding some sees what they hold and gives
 * out, passes on or loses only that (choice A), without either right.
 */
@Composable
fun InventoryArea(
    membership: Membership,
    actor: Actor,
    myName: String,
    onBack: () -> Unit,
    source: InventorySource = InventorySource(),
    people: PeopleSource = PeopleSource()
) {
    val orgId = membership.orgId
    val seesAll = membership.can(Permission.ViewInventory.id)
    val records = membership.can(Permission.EditInventory.id)
    // Bringing in earlier records: for those who record, where those who run the organisation turned it on.
    val runsOrg = membership.can(Permission.ManageOrganisation.id)
    var importOn by remember { mutableStateOf(false) }
    LaunchedEffect(orgId) { source.watchImportOn(orgId).collect { r -> r.getOrNull()?.let { importOn = it } } }
    val withActivities = membership.has(Feature.Activities) && membership.can(Permission.ViewActivities.id)
    var myKey by remember { mutableStateOf<String?>(null) }
    var things by remember { mutableStateOf<List<Thing>?>(null) }
    var persons by remember { mutableStateOf<List<Person>?>(null) }
    var activities by remember { mutableStateOf<List<Activity>>(emptyList()) }
    var problem by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(orgId) { SelfServiceSource().watchMyMember(orgId, actor.email).collect { r -> r.getOrNull().let { myKey = it } } }
    LaunchedEffect(orgId, seesAll, myKey) {
        val flow = if (seesAll) source.watchAll(orgId) else myKey?.let { source.watchHeld(orgId, it) }
        if (flow == null) things = emptyList() else flow.collect { r -> r.fold({ things = it; problem = null }, { problem = mv.mns.ngo.data.messageForDatabaseError(it) }) }
    }
    LaunchedEffect(orgId) { if (membership.can(Permission.ListPeople.id)) people.watchList(orgId).collect { r -> r.getOrNull()?.let { persons = it.filter { p -> p.current } } } }
    LaunchedEffect(orgId, withActivities) { if (withActivities) ActivitiesSource().watchList(orgId).collect { r -> r.getOrNull()?.let { activities = it.sortedByDescending { a -> a.date } } } }

    var place by remember { mutableStateOf<Place>(Place.List) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    fun go(to: Place) { notice = null; place = to }
    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit = {}) {
        busy = true
        notice = null
        scope.launch {
            when (val r = action()) {
                ActionResult.Done -> { then(); notice = Notice(success, isError = false) }
                is ActionResult.Problem -> notice = Notice(r.message)
            }
            busy = false
        }
    }
    // Members' names as their records have them now, else as kept with the thing.
    val nameOf = { t: Thing, key: String -> persons?.firstOrNull { it.id == key }?.name ?: t.names[key] ?: key.removePrefix(Thing.OTHER) }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            val unlinked = if (records && persons != null) InventoryRules.unlinked(things.orEmpty()) else emptyList()
            InventoryListPage(things, myKey, seesAll, records, problem, notice, returnTo,
                nameOf = nameOf,
                unlinked = unlinked.size,
                onLink = { returnTo = LINK; go(Place.Link()) },
                onOpen = { id -> returnTo = id; go(Place.Thing(id)) },
                onAdd = { returnTo = ADD; go(Place.Edit("")) },
                onImport = if (importOn) ({ returnTo = IMPORT; go(Place.Import) }) else null,
                onBack = onBack,
                onSettings = if (runsOrg) ({ returnTo = SETTINGS; go(Place.Settings) }) else null)
        }
        is Place.Thing -> {
            BackHandler { returnTo = shown.id; go(Place.List) }
            val thing = things?.firstOrNull { it.id == shown.id }
            if (thing == null) { if (things != null) LaunchedEffect(Unit) { go(Place.List) }; return }
            var moves by remember(shown.id) { mutableStateOf<List<ThingMove>?>(null) }
            LaunchedEffect(shown.id, seesAll, myKey) {
                val holder = if (seesAll) null else myKey ?: return@LaunchedEffect
                source.watchMoves(orgId, shown.id, holder).collect { r -> r.getOrNull()?.let { moves = it } }
            }
            ThingPage(thing, moves, myKey, records, { nameOf(thing, it) }, busy, notice, returnTo,
                onMove = { kind -> returnTo = kind; go(Place.Move(thing.id, kind)) },
                onChange = { returnTo = CHANGE; go(Place.Edit(thing.id)) },
                onBack = { returnTo = shown.id; go(Place.List) })
        }
        is Place.Edit -> {
            val before = things?.firstOrNull { it.id == shown.id }
            val back = { if (before == null) go(Place.List) else go(Place.Thing(before.id)) }
            BackHandler { back() }
            ThingFormPage(before, myKey, myName, persons, Conditions.today(), busy, notice, nameOf = { key -> before?.let { nameOf(it, key) } ?: key },
                onSave = { t, start ->
                    run(R.string.inventory_saved, { if (before == null) source.add(orgId, t, start, actor)
                        else source.save(orgId, t, actor, splitBySize = before.sizes.isEmpty() && t.sizes.isNotEmpty() && before.total > 0) },
                        then = { if (before == null) { returnTo = ADD; place = Place.List } else place = Place.Thing(before.id) })
                },
                onBack = back)
        }
        Place.Settings -> {
            val back = { returnTo = SETTINGS; go(Place.List) }
            BackHandler(enabled = !busy) { back() }
            InventorySettingsPage(importOn, busy, notice, onImportOn = { on -> run(R.string.inventory_settings_saved, { source.saveImportOn(orgId, on, actor) }) {} },
                onBack = back)
        }
        is Place.Link -> {
            val unlinked = InventoryRules.unlinked(things.orEmpty())
            val chosen = unlinked.firstOrNull { it.first == shown.key }
            if (chosen == null) {
                val back = { returnTo = LINK; go(Place.List) }
                BackHandler(enabled = !busy) { back() }
                LinkNamesPage(unlinked, things.orEmpty(), notice, returnTo, onOpen = { key -> returnTo = key; go(Place.Link(key)) }, onBack = back)
            } else {
                val back = { returnTo = chosen.first; go(Place.Link()) }
                BackHandler(enabled = !busy) { back() }
                LinkOnePage(chosen.second, things.orEmpty().filter { chosen.first in it.counts }.map { it.name }, persons.orEmpty(), busy, notice,
                    onLink = { person ->
                        busy = true; notice = null
                        scope.launch {
                            when (val r = source.link(orgId, things.orEmpty(), chosen.first, chosen.second, person.id, person.name, actor)) {
                                ActionResult.Done -> { notice = Notice(R.string.inventory_linked_said, isError = false, args = listOf(chosen.second, person.name)); returnTo = LINK; place = Place.Link() }
                                is ActionResult.Problem -> notice = Notice(r.message)
                            }
                            busy = false
                        }
                    }, onBack = back)
            }
        }
        Place.Import -> {
            val back = { returnTo = IMPORT; go(Place.List) }
            BackHandler(enabled = !busy) { back() }
            var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            InventoryImportPage(things.orEmpty(), persons.orEmpty(), myKey, myName, Conditions.today(), busy, progress, notice,
                onImport = { ready ->
                    busy = true
                    notice = null
                    scope.launch {
                        var done = 0
                        var failed: ActionResult.Problem? = null
                        for (r in ready) {
                            progress = done + 1 to ready.size
                            when (val result = source.add(orgId, r.thing, r.moves, actor)) {
                                ActionResult.Done -> done++
                                is ActionResult.Problem -> { failed = result; break }
                            }
                        }
                        progress = null
                        busy = false
                        // What was brought in stays; a refusal says which thing stopped it, the rest can be checked again.
                        notice = failed?.let { Notice(it.message) } ?: Notice(R.string.inventory_imported_all, isError = false)
                        if (failed == null) { returnTo = IMPORT; place = Place.List }
                    }
                },
                onBack = back)
        }
        is Place.Move -> {
            BackHandler { go(Place.Thing(shown.id)) }
            val thing = things?.firstOrNull { it.id == shown.id } ?: return
            MovePage(thing, shown.kind, myKey, myName, records, persons, activities, { nameOf(thing, it) }, Conditions.today(), busy, notice,
                onSave = { move -> run(R.string.inventory_recorded, { source.record(orgId, move, actor) }, then = { returnTo = shown.kind; place = Place.Thing(thing.id) }) },
                onBack = { go(Place.Thing(shown.id)) })
        }
    }
}

private const val ADD = "add"
private const val IMPORT = "import"
private const val SETTINGS = "settings"
private const val LINK = "link"
private const val CHANGE = "change"
private const val SOMEONE_ELSE = "@else"
private const val TOGETHER = "together"
private const val ALONE = "alone"
private const val NO_ACTIVITY = "@none"

/** "15 pieces", "15", or "1 laptop" said as the thing is counted. */
@Composable
internal fun countSaid(thing: Thing, n: Int): String =
    if (thing.unit.isBlank()) n.toString() else stringResource(R.string.inventory_count_unit, n, thing.unit)

@Composable
internal fun InventoryHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

@Composable
internal fun InventoryListPage(
    things: List<Thing>?, myKey: String?, seesAll: Boolean, records: Boolean, problem: Int?, notice: Notice?, returnTo: String?,
    onOpen: (String) -> Unit, onAdd: () -> Unit, onImport: (() -> Unit)?, onBack: () -> Unit, onSettings: (() -> Unit)? = null,
    nameOf: (Thing, String) -> String = { t, key -> t.names[key] ?: key.removePrefix(Thing.OTHER) },
    /** How many keepers are written names not linked to People yet (those who record are offered to link them). */
    unlinked: Int = 0, onLink: () -> Unit = {}
) {
    val open = stringResource(R.string.org_open)
    val mine = myKey?.let { InventoryRules.heldBy(things.orEmpty(), it) }.orEmpty()
    var show by rememberSaveable { mutableStateOf(InventoryRules.SHOW_ALL) }
    val showChoices = listOf(InventoryRules.SHOW_ALL to stringResource(R.string.inventory_show_all), InventoryRules.SHOW_SINGLE to stringResource(R.string.inventory_show_single),
        InventoryRules.SHOW_COUNTED to stringResource(R.string.inventory_show_counted), InventoryRules.SHOW_PEOPLE to stringResource(R.string.inventory_show_people),
        InventoryRules.SHOW_PLACES to stringResource(R.string.inventory_show_places))
    ClassicPage(top = { InventoryHeading(stringResource(R.string.inventory_heading)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        problem?.let { add(ClassicRow.Line("problem", stringResource(it), error = true, live = true)) }
        if (records) {
            add(ClassicRow.Action(ADD, stringResource(R.string.inventory_add), ClassicRow.FILLED, onClick = onAdd))
            onImport?.let { add(ClassicRow.Action(IMPORT, stringResource(R.string.inventory_import), ClassicRow.OUTLINED, onClick = it)) }
            if (unlinked > 0) add(ClassicRow.Item(LINK, stringResource(R.string.inventory_link_names),
                pluralStringResource(R.plurals.inventory_link_names_count, unlinked, unlinked), open, R.drawable.ic_tool_inventory, INVENTORY_COLOUR, onClick = onLink))
        }
        when {
            things == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            else -> {
                if (seesAll && things.isNotEmpty()) add(ClassicRow.Figures("figures", listOf(
                    // Each figure says what it counts (reviewer, 2026-12-28: "11 things" and "Kept by 8" were unclear).
                    ClassicRow.Figure(stringResource(R.string.inventory_fig_kinds), things.size.toString()),
                    ClassicRow.Figure(stringResource(R.string.inventory_fig_units), things.sumOf { it.total }.toString()),
                    ClassicRow.Figure(stringResource(R.string.inventory_fig_people), things.flatMap { it.counts.keys }.distinct().count { !it.startsWith(Thing.OTHER) }.toString()),
                    ClassicRow.Figure(stringResource(R.string.inventory_fig_places), things.flatMap { it.counts.keys }.distinct().count { it.startsWith(Thing.OTHER) }.toString()))))
                // What one holds oneself, first: what one may give out.
                if (mine.isNotEmpty()) {
                    add(ClassicRow.Heading("h-mine", stringResource(R.string.inventory_you_hold)))
                    mine.forEach { (t, n) -> add(ClassicRow.Item("mine-${t.id}", t.name, countSaid(t, n), open, R.drawable.ic_tool_inventory, INVENTORY_COLOUR) { onOpen(t.id) }) }
                }
                if (seesAll) {
                    add(ClassicRow.Heading("h-all", pluralStringResource(R.plurals.inventory_all_things, things.size, things.size)))
                    if (things.isEmpty()) add(ClassicRow.Line("none", stringResource(if (records) R.string.inventory_none_add else R.string.inventory_none), tone = ClassicRow.EMPTY))
                    // Narrowed to one kind (reviewer, 2026-12-28): those kept one by one, those counted, by people, in places.
                    if (things.size > 1) add(ClassicRow.Choice("show", stringResource(R.string.inventory_show), showChoices, show) { show = it })
                    val shown = things.filter { t -> InventoryRules.shows(t, show) }
                    if (things.isNotEmpty() && shown.isEmpty()) add(ClassicRow.Line("none-shown", stringResource(R.string.inventory_none_shown), tone = ClassicRow.EMPTY))
                    shown.forEach { t ->
                        add(ClassicRow.Item(t.id, t.name, thingDetail(t) { key -> nameOf(t, key) }, open, R.drawable.ic_tool_inventory, INVENTORY_COLOUR) { onOpen(t.id) })
                    }
                } else if (mine.isEmpty()) add(ClassicRow.Line("none-held", stringResource(R.string.inventory_you_hold_none), tone = ClassicRow.EMPTY))
            }
        }
        onSettings?.let { add(ClassicRow.Action(SETTINGS, stringResource(R.string.inventory_settings), ClassicRow.QUIET, onClick = it)) }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/**
 * "160, kept by BVISM Distribution Team", "5, kept by Saddam, Ali Amjad and Fatimah Ibrahim" (owner, 2026-12-28: names,
 * not "kept by 3"); past three keepers, the two who keep most and how many more. A single thing: its number and who has it.
 */
@Composable
internal fun thingDetail(t: Thing, nameOf: (String) -> String): String = when {
    t.total == 0 -> stringResource(R.string.inventory_none_left)
    t.single -> listOf(t.serial, stringResource(R.string.inventory_single_with, nameOf(t.counts.keys.first()))).filter { it.isNotBlank() }.joinToString(". ")
    else -> stringResource(R.string.inventory_kept_by_names, countSaid(t, t.total), namesSaid(t.counts.entries.sortedByDescending { it.value }.map { nameOf(it.key) }))
}

/** "A", "A and B", "A, B and C", or "A, B and 4 more". */
@Composable
internal fun namesSaid(names: List<String>): String = when {
    names.size <= 1 -> names.firstOrNull().orEmpty()
    names.size <= 3 -> stringResource(R.string.inventory_names_and, names.dropLast(1).joinToString(", "), names.last())
    else -> pluralStringResource(R.plurals.inventory_names_more, names.size - 2, names.take(2).joinToString(", "), names.size - 2)
}

/** The keepers written by name (places, teams, or people not found in People when brought in), to link to People. */
@Composable
internal fun LinkNamesPage(unlinked: List<Pair<String, String>>, things: List<Thing>, notice: Notice?, returnTo: String?,
                           onOpen: (String) -> Unit, onBack: () -> Unit) {
    val open = stringResource(R.string.org_open)
    ClassicPage(top = { InventoryHeading(stringResource(R.string.inventory_link_names)) }, rows = buildList {
        add(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.inventory_back), onClick = onBack))
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        add(ClassicRow.Line("help", stringResource(R.string.inventory_link_names_help)))
        if (unlinked.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.inventory_link_none), tone = ClassicRow.EMPTY))
        unlinked.forEach { (key, name) ->
            val keeps = things.filter { key in it.counts }.map { it.name }
            add(ClassicRow.Item(key, name, stringResource(R.string.inventory_link_keeps, keeps.joinToString(", ")), open,
                R.drawable.ic_tool_inventory, INVENTORY_COLOUR) { onOpen(key) })
        }
    }, focusId = returnTo)
}

/** Who a written keeper is: one person in People, chosen from everyone there (members, guests, students...). */
@Composable
internal fun LinkOnePage(name: String, keeps: List<String>, persons: List<Person>, busy: Boolean, notice: Notice?, onLink: (Person) -> Unit, onBack: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var tried by remember { mutableStateOf(false) }
    Page(top = { InventoryHeading(stringResource(R.string.inventory_link_who, name)) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        Text(stringResource(R.string.inventory_link_one_help, name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        DropDownChoice(stringResource(R.string.inventory_link_person), InventoryRules.personChoices(persons), chosen,
            error = if (tried && chosen == null) stringResource(R.string.inventory_link_person_needed) else null,
            search = persons.size > SEARCH_FROM) { chosen = it }
        // What linking does, said before it is done (reviewer, 2026-12-28), with the person chosen.
        persons.firstOrNull { it.id == chosen }?.let { p ->
            StatusText(stringResource(R.string.inventory_link_confirm, p.name, keeps.joinToString(", ")), isError = false, Modifier.padding(horizontal = 4.dp))
        }
        Button(onClick = { tried = true; persons.firstOrNull { it.id == chosen }?.let(onLink) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.inventory_link_button)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.inventory_link_keep_place))
        }
    }
}

@Composable
internal fun ThingPage(
    thing: Thing, moves: List<ThingMove>?, myKey: String?, records: Boolean, nameOf: (String) -> String, busy: Boolean, notice: Notice?,
    returnTo: String?, onMove: (String) -> Unit, onChange: () -> Unit, onBack: () -> Unit
) {
    val held = myKey?.let { thing.counts[it] } ?: 0
    ClassicPage(top = { InventoryHeading(thing.name) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        add(ClassicRow.Figures("figures", listOfNotNull(
            ClassicRow.Figure(stringResource(R.string.inventory_fig_in_all), thing.total.toString()),
            ClassicRow.Figure(stringResource(R.string.inventory_fig_holders), thing.counts.size.toString()),
            if (held > 0) ClassicRow.Figure(stringResource(R.string.inventory_fig_yours), held.toString()) else null)))
        listOf(thing.serial.takeIf { it.isNotBlank() }?.let { stringResource(R.string.inventory_serial_said, it) },
            thing.sizes.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.inventory_by_size, sizesSaid(thing.sizeTotals())) }, thing.note.ifBlank { null })
            .filterNotNull().forEachIndexed { i, line -> add(ClassicRow.Line("about-$i", line)) }
        // What one can do: those who record, everything; a holder, with what they hold.
        if (records) add(ClassicRow.Action(ThingMove.RECEIVED, stringResource(R.string.inventory_receive), ClassicRow.FILLED, enabled = !busy) { onMove(ThingMove.RECEIVED) })
        if (records || held > 0) {
            val holders = if (records) thing.counts.isNotEmpty() else true
            if (holders) {
                // One main action, then the everyday one, then the rest lighter, the loss last and marked as taking away
                // (reviewer, 2026-12-30: several full-width buttons of equal weight).
                add(ClassicRow.Action(ThingMove.GIVEN, stringResource(R.string.inventory_give), if (records) ClassicRow.OUTLINED else ClassicRow.FILLED, enabled = !busy) { onMove(ThingMove.GIVEN) })
                add(ClassicRow.Action(ThingMove.PASSED, stringResource(R.string.inventory_pass), ClassicRow.QUIET, enabled = !busy) { onMove(ThingMove.PASSED) })
                add(ClassicRow.Action(ThingMove.LOST, stringResource(R.string.inventory_lose), ClassicRow.REMOVES, enabled = !busy) { onMove(ThingMove.LOST) })
            }
        }
        add(ClassicRow.Heading("h-holders", stringResource(R.string.inventory_holders)))
        if (thing.counts.isEmpty()) add(ClassicRow.Line("no-holders", stringResource(R.string.inventory_none_left), tone = ClassicRow.EMPTY))
        thing.counts.entries.sortedByDescending { it.value }.forEach { (key, n) ->
            val split = thing.bySize[key]?.let { held -> thing.sizes.mapNotNull { s -> held[s]?.let { s to it } } }.orEmpty()
            add(ClassicRow.Item("holder-$key", stringResource(R.string.inventory_holder_line, nameOf(key), countSaid(thing, n)),
                if (split.isEmpty()) null else sizesSaid(split)))
        }
        add(ClassicRow.Heading("h-moves", stringResource(if (records || myKey == null) R.string.inventory_moves else R.string.inventory_moves_yours)))
        when {
            moves == null -> add(ClassicRow.Line("moves-working", stringResource(R.string.working), tone = ClassicRow.WAIT))
            moves.isEmpty() -> add(ClassicRow.Line("no-moves", stringResource(R.string.inventory_no_moves), tone = ClassicRow.EMPTY))
            else -> moves.forEach { m -> add(ClassicRow.Item("move-${m.id}", moveSaid(thing, m), moveDetail(m))) }
        }
        if (records) {
            add(ClassicRow.Action(ThingMove.COUNTED, stringResource(R.string.inventory_count_right), ClassicRow.QUIET, enabled = !busy && thing.counts.isNotEmpty()) { onMove(ThingMove.COUNTED) })
            add(ClassicRow.Action(CHANGE, stringResource(R.string.inventory_change), ClassicRow.QUIET, enabled = !busy, onClick = onChange))
        }
        add(ClassicRow.Action("back", stringResource(R.string.inventory_back), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/** A movement in one sentence: "Received 50 pieces into Ali's keeping", "Ali gave out 5 pieces to Hussain". */
@Composable
internal fun moveSaid(thing: Thing, m: ThingMove): String {
    val n = countSaid(thing, m.count).let { if (m.size.isEmpty()) it else stringResource(R.string.inventory_count_of_size, it, m.size) }
    return when (m.kind) {
        ThingMove.RECEIVED -> stringResource(R.string.inventory_move_received, n, m.toName)
        ThingMove.GIVEN -> if (m.recipientName.isNotBlank()) stringResource(R.string.inventory_move_given_to, m.fromName, n, m.recipientName)
            else stringResource(R.string.inventory_move_given, m.fromName, n)
        ThingMove.PASSED -> stringResource(R.string.inventory_move_passed, m.fromName, n, m.toName)
        ThingMove.LOST -> stringResource(R.string.inventory_move_lost, m.fromName, n)
        else -> stringResource(R.string.inventory_move_counted, m.fromName, n)
    }
}

/** Inventory settings (those who run the organisation): whether "Bring in earlier records" is offered. */
@Composable
internal fun InventorySettingsPage(importOn: Boolean, busy: Boolean, notice: Notice?, onImportOn: (Boolean) -> Unit, onBack: () -> Unit) {
    ClassicPage(top = { InventoryHeading(stringResource(R.string.inventory_settings)) }, rows = buildList {
        add(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.inventory_back), onClick = onBack))
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        add(ClassicRow.Toggle("import", stringResource(R.string.inventory_import), stringResource(R.string.inventory_import_on_help), importOn, enabled = !busy) { onImportOn(it) })
    })
}

/** "Small: 14, Medium: 24", sizes with none left out. */
@Composable
internal fun sizesSaid(counts: List<Pair<String, Int>>): String =
    counts.filter { it.second > 0 }.map { (s, n) -> stringResource(R.string.inventory_holder_line, s, n.toString()) }.joinToString(", ")

/** When, at which activity, from where, the note, and who recorded it. */
@Composable
private fun moveDetail(m: ThingMove): String = listOfNotNull(
    Dates.shown(m.date),
    m.activityName.ifBlank { null }?.let { stringResource(R.string.inventory_at_activity, it) },
    m.source.ifBlank { null }?.let { stringResource(R.string.inventory_from_source, it) },
    m.note.ifBlank { null },
    m.byName.ifBlank { null }?.let { stringResource(R.string.inventory_recorded_by, it) }
).joinToString(". ")

/**
 * Adding a thing or changing it. Added, it can start with what the organisation has now (owner, 2026-12-28: how many,
 * of each size, kept by whom), saved as received today so its history adds up; left empty, it is recorded later.
 */
@Composable
internal fun ThingFormPage(
    before: Thing?, myKey: String?, myName: String, persons: List<Person>?, today: String, busy: Boolean, notice: Notice?,
    onSave: (Thing, List<ThingMove>) -> Unit, onBack: () -> Unit, nameOf: (String) -> String = { it.removePrefix(Thing.OTHER) }
) {
    var name by rememberSaveable { mutableStateOf(before?.name.orEmpty()) }
    var single by rememberSaveable { mutableStateOf(before?.single ?: false) }
    var unit by rememberSaveable { mutableStateOf(before?.unit.orEmpty()) }
    var serial by rememberSaveable { mutableStateOf(before?.serial.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(before?.note.orEmpty()) }
    var sizesText by rememberSaveable { mutableStateOf(before?.sizes.orEmpty().joinToString("\n")) }
    // What it starts with, when added: one number, or one for each size; and who keeps them.
    var countText by rememberSaveable { mutableStateOf("") }
    var sizeCounts by rememberSaveable { mutableStateOf(mapOf<String, String>()) }
    var haveIt by rememberSaveable { mutableStateOf(true) }
    var keeper by rememberSaveable { mutableStateOf(myKey.orEmpty()) }
    var keeperTyped by rememberSaveable { mutableStateOf("") }
    var sourceText by rememberSaveable { mutableStateOf("") }
    // Sizes given to what is already counted: how many of each size each keeper has ("keeper|size" to the number written).
    var splitText by rememberSaveable { mutableStateOf(mapOf<String, String>()) }
    var tried by remember { mutableStateOf(false) }
    val nameOk = name.isNotBlank() && name.length <= 120
    // A thing already held by more than one cannot become one kept one by one.
    val singleLocked = before != null && before.total > 1
    val sizes = if (single) emptyList() else InventoryRules.sizesOf(sizesText)
    val splitting = before != null && before.sizes.isEmpty() && before.total > 0 && sizes.isNotEmpty()
    val changed = (before ?: Thing("", "")).copy(name = name.trim(), single = single, unit = if (single) "" else unit.trim(),
        serial = if (single) serial.trim() else "", note = note.trim(), sizes = sizes,
        bySize = if (splitting) before!!.counts.keys.associateWith { h -> sizes.associateWith { sz -> splitText["$h|$sz"]?.toIntOrNull() ?: 0 } } else (before?.bySize ?: emptyMap()))
    val sizesWrong = InventoryRules.sizesProblem(before, changed)
    // The split is said wrong only once Save is tried: while typing, the numbers are not all written yet.
    val sizesShownWrong = sizesWrong?.takeIf { it != R.string.inventory_sizes_split_wrong || tried }
    // Sorted, two of the same name told apart (reviewer), and found by searching when the list is long.
    val memberChoices = persons?.let { InventoryRules.personChoices(it) } ?: listOfNotNull(myKey?.let { it to myName })
    val keeperKey = if (keeper == SOMEONE_ELSE) Thing.otherKey(keeperTyped) else keeper
    val keeperName = if (keeper == SOMEONE_ELSE) keeperTyped.trim() else memberChoices.firstOrNull { it.first == keeper }?.second.orEmpty()
    // The first movements: received today, one for each size with a number (or the one number, or the one item).
    val start: List<ThingMove> = if (before != null) emptyList() else {
        val parts = when {
            single -> if (haveIt) listOf("" to 1) else emptyList()
            sizes.isEmpty() -> listOf("" to (countText.toIntOrNull() ?: 0))
            else -> sizes.map { it to (sizeCounts[it]?.toIntOrNull() ?: 0) }
        }.filter { it.second > 0 }
        parts.map { (size, n) -> ThingMove(id = "", item = "", itemName = name.trim(), kind = ThingMove.RECEIVED, count = n, date = today,
            to = keeperKey, toName = keeperName, source = sourceText.trim(), byName = myName, size = size) }
    }
    val keeperWrong = start.isNotEmpty() && (keeperKey.isBlank() || (keeper == SOMEONE_ELSE && keeperTyped.isBlank()))
    Page(top = { InventoryHeading(stringResource(if (before == null) R.string.inventory_add else R.string.inventory_change)) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        TextInput(name, { name = it.take(120) }, stringResource(R.string.inventory_name), help = stringResource(R.string.inventory_name_help),
            error = if (tried && !nameOk) stringResource(R.string.inventory_name_needed) else null)
        RadioChoices(stringResource(R.string.inventory_kept_how), listOf(
            TOGETHER to stringResource(R.string.inventory_kept_together),
            ALONE to stringResource(R.string.inventory_kept_alone)), if (single) ALONE else TOGETHER, enabled = !singleLocked) { single = it == ALONE }
        // Why it cannot change (owner, 2026-12-28: "it is unavailable"), and what to do instead.
        if (singleLocked) Text(stringResource(R.string.inventory_kept_locked), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        if (single) TextInput(serial, { serial = it.take(80) }, stringResource(R.string.inventory_serial), help = stringResource(R.string.inventory_serial_help))
        else {
            TextInput(sizesText, { sizesText = it.take(2400) }, stringResource(R.string.inventory_sizes), kind = InputKind.Lines,
                help = stringResource(R.string.inventory_sizes_help),
                error = sizesShownWrong?.let { stringResource(it) })
            if (splitting) {
                SectionTitle(stringResource(R.string.inventory_split_heading))
                Text(stringResource(R.string.inventory_split_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                before!!.counts.forEach { (holder, n) ->
                    Text(stringResource(R.string.inventory_holder_line, nameOf(holder), countSaid(before, n)), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 4.dp))
                    sizes.forEach { sz ->
                        TextInput(splitText["$holder|$sz"].orEmpty(), { v -> splitText = splitText + ("$holder|$sz" to v.filter(Char::isDigit).take(7)) },
                            stringResource(R.string.inventory_split_field, sz, nameOf(holder)), kind = InputKind.Number)
                    }
                }
            }
            TextInput(unit, { unit = it.take(40) }, stringResource(R.string.inventory_unit), help = stringResource(R.string.inventory_unit_help))
        }
        TextInput(note, { note = it.take(2000) }, stringResource(R.string.inventory_note), help = stringResource(R.string.inventory_note_help), kind = InputKind.Lines)
        if (before == null) {
            SectionTitle(stringResource(R.string.inventory_have_now))
            Text(stringResource(R.string.inventory_have_now_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            when {
                single -> CheckRow(stringResource(R.string.inventory_have_it), null, haveIt) { haveIt = it }
                sizes.isEmpty() -> TextInput(countText, { countText = it.filter(Char::isDigit).take(7) }, stringResource(R.string.inventory_how_many), kind = InputKind.Number)
                else -> sizes.forEach { size ->
                    TextInput(sizeCounts[size].orEmpty(), { v -> sizeCounts = sizeCounts + (size to v.filter(Char::isDigit).take(7)) },
                        stringResource(R.string.inventory_how_many_size, size), kind = InputKind.Number)
                }
            }
            if (start.isNotEmpty()) {
                DropDownChoice(stringResource(R.string.inventory_kept_by_who), memberChoices + (SOMEONE_ELSE to stringResource(R.string.inventory_someone_else)),
                    keeper.ifEmpty { null }, error = if (tried && keeperWrong) stringResource(R.string.inventory_holder_needed) else null,
                    search = memberChoices.size > SEARCH_FROM) { keeper = it }
                if (keeper == SOMEONE_ELSE) TextInput(keeperTyped, { keeperTyped = it.take(120) }, stringResource(R.string.inventory_place_or_person),
                    help = stringResource(R.string.inventory_place_or_person_help))
                TextInput(sourceText, { sourceText = it.take(200) }, stringResource(R.string.inventory_source), help = stringResource(R.string.inventory_source_help))
            }
        }
        Button(onClick = {
            tried = true
            if (nameOk && sizesWrong == null && !keeperWrong) onSave(changed, start)
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (before == null) R.string.access_add_button else R.string.access_save_button))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * Recording one movement of [thing]: how many, from which holder (one's own for a holder), to whom, at which activity,
 * from where, when, and a note. The numbers are checked against what is held before it is saved.
 */
@Composable
internal fun MovePage(
    thing: Thing, kind: String, myKey: String?, myName: String, records: Boolean, persons: List<Person>?, activities: List<Activity>,
    nameOf: (String) -> String, today: String, busy: Boolean, notice: Notice?, onSave: (ThingMove) -> Unit, onBack: () -> Unit
) {
    val holders = thing.counts.keys.sortedBy { nameOf(it).lowercase() }
    // A holder records out of their own; those who record choose (oneself first when one holds some).
    var from by rememberSaveable { mutableStateOf(if (!records || myKey in thing.counts) myKey.orEmpty() else holders.firstOrNull().orEmpty()) }
    var countText by rememberSaveable { mutableStateOf(if (thing.single) "1" else "") }
    var size by rememberSaveable { mutableStateOf(if (thing.sizes.size == 1) thing.sizes.first() else "") }
    var to by rememberSaveable { mutableStateOf("") }
    var toTyped by rememberSaveable { mutableStateOf("") }
    var recipient by rememberSaveable { mutableStateOf("") }
    var recipientTyped by rememberSaveable { mutableStateOf("") }
    var activity by rememberSaveable { mutableStateOf(NO_ACTIVITY) }
    var sourceText by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(today) }
    var note by rememberSaveable { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    // A loss is asked once more before it is recorded (reviewer, 2026-12-30): it takes things off the count.
    var confirming by remember { mutableStateOf(false) }
    // Members to choose from (where one may list them), else the thing's holders; anyone else is typed.
    val memberChoices = (persons?.let { InventoryRules.personChoices(it) } ?: holders.filterNot { it.startsWith(Thing.OTHER) }.map { it to nameOf(it) })
    val someoneElse = SOMEONE_ELSE to stringResource(R.string.inventory_someone_else)
    val toKey = if (to == SOMEONE_ELSE) Thing.otherKey(toTyped) else to
    val toName = if (to == SOMEONE_ELSE) toTyped.trim() else memberChoices.firstOrNull { it.first == to }?.second.orEmpty()
    val chosenActivity = activities.firstOrNull { it.id == activity }
    val move = ThingMove(id = "", item = thing.id, itemName = thing.name, kind = kind, count = countText.trim().toIntOrNull() ?: -1, date = date,
        from = if (kind == ThingMove.RECEIVED) "" else from, fromName = if (kind == ThingMove.RECEIVED) "" else (if (from == myKey) myName else nameOf(from)),
        to = if (kind in listOf(ThingMove.RECEIVED, ThingMove.PASSED)) toKey else "", toName = if (kind in listOf(ThingMove.RECEIVED, ThingMove.PASSED)) toName else "",
        recipient = if (kind == ThingMove.GIVEN && recipient != SOMEONE_ELSE) recipient else "",
        recipientName = if (kind != ThingMove.GIVEN) "" else if (recipient == SOMEONE_ELSE) recipientTyped.trim() else memberChoices.firstOrNull { it.first == recipient }?.second.orEmpty(),
        source = if (kind == ThingMove.RECEIVED) sourceText.trim() else "",
        activity = chosenActivity?.id.orEmpty(), activityName = chosenActivity?.let { it.title.ifBlank { Dates.shown(it.date) } }.orEmpty(),
        note = note.trim(), byName = myName, size = size)
    val wrong = InventoryRules.problem(thing, move) ?: if ((to == SOMEONE_ELSE && toTyped.isBlank())) R.string.inventory_holder_needed else null
    Page(top = { InventoryHeading(stringResource(when (kind) {
        ThingMove.RECEIVED -> R.string.inventory_receive
        ThingMove.GIVEN -> R.string.inventory_give
        ThingMove.PASSED -> R.string.inventory_pass
        ThingMove.LOST -> R.string.inventory_lose
        else -> R.string.inventory_count_right
    }) + ": " + thing.name) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        if (kind != ThingMove.RECEIVED) {
            if (records) DropDownChoice(stringResource(R.string.inventory_from_holder), holders.map { it to stringResource(R.string.inventory_holder_line, nameOf(it), countSaid(thing, thing.counts[it] ?: 0)) }, from) { from = it }
            else Text(stringResource(R.string.inventory_you_hold_count, countSaid(thing, thing.counts[from] ?: 0)), style = MaterialTheme.typography.bodyLarge)
        }
        if (thing.sizes.isNotEmpty()) {
            // Out of a holder, each size with how many they keep of it; received, every size.
            val held = { s: String -> if (kind == ThingMove.RECEIVED) null else thing.heldOf(from, s) }
            DropDownChoice(stringResource(R.string.inventory_which_size), thing.sizes.map { s ->
                s to (held(s)?.let { stringResource(R.string.inventory_holder_line, s, countSaid(thing, it)) } ?: s) }, size.ifEmpty { null }) { size = it }
        }
        if (!thing.single || kind == ThingMove.COUNTED) TextInput(countText, { countText = it.filter(Char::isDigit).take(7) },
            stringResource(if (kind == ThingMove.COUNTED) R.string.inventory_count_now else R.string.inventory_how_many), kind = InputKind.Number)
        if (kind == ThingMove.RECEIVED || kind == ThingMove.PASSED) {
            DropDownChoice(stringResource(if (kind == ThingMove.RECEIVED) R.string.inventory_kept_by_who else R.string.inventory_passed_to),
                memberChoices.filterNot { it.first == from && kind == ThingMove.PASSED } + someoneElse, to.ifEmpty { null },
                search = memberChoices.size > SEARCH_FROM) { to = it }
            if (to == SOMEONE_ELSE) TextInput(toTyped, { toTyped = it.take(120) }, stringResource(R.string.inventory_place_or_person), help = stringResource(R.string.inventory_place_or_person_help))
        }
        if (kind == ThingMove.RECEIVED) TextInput(sourceText, { sourceText = it.take(200) }, stringResource(R.string.inventory_source), help = stringResource(R.string.inventory_source_help))
        if (kind == ThingMove.GIVEN) {
            DropDownChoice(stringResource(R.string.inventory_given_to), listOf("" to stringResource(R.string.inventory_given_to_not_said)) + memberChoices + someoneElse, recipient,
                search = memberChoices.size > SEARCH_FROM) { recipient = it }
            if (recipient == SOMEONE_ELSE) TextInput(recipientTyped, { recipientTyped = it.take(120) }, stringResource(R.string.inventory_recipient_name))
        }
        if ((kind == ThingMove.GIVEN || kind == ThingMove.RECEIVED) && activities.isNotEmpty())
            DropDownChoice(stringResource(R.string.inventory_activity), listOf(NO_ACTIVITY to stringResource(R.string.inventory_activity_none)) +
                activities.take(60).map { it.id to listOf(it.title.ifBlank { null }, Dates.shown(it.date)).filterNotNull().joinToString(", ") }, activity) { activity = it }
        DateChoice(stringResource(R.string.inventory_date), date) { date = it ?: today }
        TextInput(note, { note = it.take(2000) }, stringResource(R.string.inventory_note), kind = InputKind.Lines)
        if (tried && wrong != null) StatusText(stringResource(wrong), isError = true)
        if (confirming && wrong == null) {
            StatusText(pluralStringResource(R.plurals.inventory_lose_ask, move.count, countSaid(thing, move.count)), isError = false)
            Button(onClick = { confirming = false; onSave(move) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
                Text(stringResource(R.string.inventory_lose_yes))
            }
            OutlinedButton(onClick = { confirming = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_send_not_yet)) }
        } else {
            Button(onClick = { tried = true; if (wrong == null) { if (kind == ThingMove.LOST) confirming = true else onSave(move) } }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.inventory_save_move))
            }
            OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
        }
    }
}

/** Inventory's own colour, as its tile on Home. */
private const val INVENTORY_COLOUR = 0xFF8A5A00.toInt()

/** A list of people longer than this is chosen by searching (reviewer: searchable person selection). */
private const val SEARCH_FROM = 8
