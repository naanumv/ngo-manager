package mv.mns.ngo.ui.inventory

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
            InventoryListPage(things, myKey, seesAll, records, problem, notice, returnTo,
                onOpen = { id -> returnTo = id; go(Place.Thing(id)) },
                onAdd = { returnTo = ADD; go(Place.Edit("")) },
                onBack = onBack)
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
            ThingFormPage(before, busy, notice,
                onSave = { t ->
                    run(R.string.inventory_saved, { source.save(orgId, t, actor) }, then = { if (before == null) { returnTo = ADD; place = Place.List } else place = Place.Thing(before.id) })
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
private const val CHANGE = "change"
private const val SOMEONE_ELSE = "@else"
private const val NO_ACTIVITY = "@none"

/** "15 pieces", "15", or "1 laptop" said as the thing is counted. */
@Composable
internal fun countSaid(thing: Thing, n: Int): String =
    if (thing.unit.isBlank()) n.toString() else stringResource(R.string.inventory_count_unit, n, thing.unit)

@Composable
private fun InventoryHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

@Composable
internal fun InventoryListPage(
    things: List<Thing>?, myKey: String?, seesAll: Boolean, records: Boolean, problem: Int?, notice: Notice?, returnTo: String?,
    onOpen: (String) -> Unit, onAdd: () -> Unit, onBack: () -> Unit
) {
    val open = stringResource(R.string.org_open)
    val mine = myKey?.let { InventoryRules.heldBy(things.orEmpty(), it) }.orEmpty()
    ClassicPage(top = { InventoryHeading(stringResource(R.string.inventory_heading)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        problem?.let { add(ClassicRow.Line("problem", stringResource(it), error = true, live = true)) }
        if (records) add(ClassicRow.Action(ADD, stringResource(R.string.inventory_add), ClassicRow.FILLED, onClick = onAdd))
        when {
            things == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            else -> {
                if (seesAll && things.isNotEmpty()) add(ClassicRow.Figures("figures", listOf(
                    ClassicRow.Figure(stringResource(R.string.inventory_fig_things), things.size.toString()),
                    ClassicRow.Figure(stringResource(R.string.inventory_fig_holders), things.flatMap { it.counts.keys }.distinct().size.toString()))))
                // What one holds oneself, first: what one may give out.
                if (mine.isNotEmpty()) {
                    add(ClassicRow.Heading("h-mine", stringResource(R.string.inventory_you_hold)))
                    mine.forEach { (t, n) -> add(ClassicRow.Item("mine-${t.id}", t.name, countSaid(t, n), open, R.drawable.ic_tool_inventory, INVENTORY_COLOUR) { onOpen(t.id) }) }
                }
                if (seesAll) {
                    add(ClassicRow.Heading("h-all", pluralStringResource(R.plurals.inventory_all_things, things.size, things.size)))
                    if (things.isEmpty()) add(ClassicRow.Line("none", stringResource(if (records) R.string.inventory_none_add else R.string.inventory_none), tone = ClassicRow.EMPTY))
                    things.forEach { t ->
                        add(ClassicRow.Item(t.id, t.name, thingDetail(t), open, R.drawable.ic_tool_inventory, INVENTORY_COLOUR) { onOpen(t.id) })
                    }
                } else if (mine.isEmpty()) add(ClassicRow.Line("none-held", stringResource(R.string.inventory_you_hold_none), tone = ClassicRow.EMPTY))
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.menu_close), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/** "45 pieces, kept by 3", or a single thing's number and who has it. */
@Composable
private fun thingDetail(t: Thing): String = when {
    t.total == 0 -> stringResource(R.string.inventory_none_left)
    t.single -> listOf(t.serial, stringResource(R.string.inventory_single_with, t.names[t.counts.keys.first()] ?: "")).filter { it.isNotBlank() }.joinToString(". ")
    else -> pluralStringResource(R.plurals.inventory_kept_by, t.counts.size, countSaid(t, t.total), t.counts.size)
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
        listOf(thing.serial.takeIf { it.isNotBlank() }?.let { stringResource(R.string.inventory_serial_said, it) }, thing.note.ifBlank { null })
            .filterNotNull().forEachIndexed { i, line -> add(ClassicRow.Line("about-$i", line)) }
        // What one can do: those who record, everything; a holder, with what they hold.
        if (records) add(ClassicRow.Action(ThingMove.RECEIVED, stringResource(R.string.inventory_receive), ClassicRow.FILLED, enabled = !busy) { onMove(ThingMove.RECEIVED) })
        if (records || held > 0) {
            val holders = if (records) thing.counts.isNotEmpty() else true
            if (holders) {
                add(ClassicRow.Action(ThingMove.GIVEN, stringResource(R.string.inventory_give), if (records) ClassicRow.OUTLINED else ClassicRow.FILLED, enabled = !busy) { onMove(ThingMove.GIVEN) })
                add(ClassicRow.Action(ThingMove.PASSED, stringResource(R.string.inventory_pass), enabled = !busy) { onMove(ThingMove.PASSED) })
                add(ClassicRow.Action(ThingMove.LOST, stringResource(R.string.inventory_lose), enabled = !busy) { onMove(ThingMove.LOST) })
            }
        }
        add(ClassicRow.Heading("h-holders", stringResource(R.string.inventory_holders)))
        if (thing.counts.isEmpty()) add(ClassicRow.Line("no-holders", stringResource(R.string.inventory_none_left), tone = ClassicRow.EMPTY))
        thing.counts.entries.sortedByDescending { it.value }.forEach { (key, n) ->
            add(ClassicRow.Line("holder-$key", stringResource(R.string.inventory_holder_line, nameOf(key), countSaid(thing, n))))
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
    val n = countSaid(thing, m.count)
    return when (m.kind) {
        ThingMove.RECEIVED -> stringResource(R.string.inventory_move_received, n, m.toName)
        ThingMove.GIVEN -> if (m.recipientName.isNotBlank()) stringResource(R.string.inventory_move_given_to, m.fromName, n, m.recipientName)
            else stringResource(R.string.inventory_move_given, m.fromName, n)
        ThingMove.PASSED -> stringResource(R.string.inventory_move_passed, m.fromName, n, m.toName)
        ThingMove.LOST -> stringResource(R.string.inventory_move_lost, m.fromName, n)
        else -> stringResource(R.string.inventory_move_counted, m.fromName, n)
    }
}

/** When, at which activity, from where, the note, and who recorded it. */
@Composable
private fun moveDetail(m: ThingMove): String = listOfNotNull(
    Dates.shown(m.date),
    m.activityName.ifBlank { null }?.let { stringResource(R.string.inventory_at_activity, it) },
    m.source.ifBlank { null }?.let { stringResource(R.string.inventory_from_source, it) },
    m.note.ifBlank { null },
    m.byName.ifBlank { null }?.let { stringResource(R.string.inventory_recorded_by, it) }
).joinToString(". ")

@Composable
internal fun ThingFormPage(before: Thing?, busy: Boolean, notice: Notice?, onSave: (Thing) -> Unit, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(before?.name.orEmpty()) }
    var single by rememberSaveable { mutableStateOf(before?.single ?: false) }
    var unit by rememberSaveable { mutableStateOf(before?.unit.orEmpty()) }
    var serial by rememberSaveable { mutableStateOf(before?.serial.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(before?.note.orEmpty()) }
    var tried by remember { mutableStateOf(false) }
    val nameOk = name.isNotBlank() && name.length <= 120
    // A thing already held by more than one cannot become one kept one by one.
    val singleLocked = before != null && before.total > 1
    Page(top = { InventoryHeading(stringResource(if (before == null) R.string.inventory_add else R.string.inventory_change)) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        TextInput(name, { name = it.take(120) }, stringResource(R.string.inventory_name), help = stringResource(R.string.inventory_name_help),
            error = if (tried && !nameOk) stringResource(R.string.inventory_name_needed) else null)
        CheckRow(stringResource(R.string.inventory_single), stringResource(R.string.inventory_single_help), single, enabled = !singleLocked) { single = it }
        if (single) TextInput(serial, { serial = it.take(80) }, stringResource(R.string.inventory_serial), help = stringResource(R.string.inventory_serial_help))
        else TextInput(unit, { unit = it.take(40) }, stringResource(R.string.inventory_unit), help = stringResource(R.string.inventory_unit_help))
        TextInput(note, { note = it.take(2000) }, stringResource(R.string.inventory_note), help = stringResource(R.string.inventory_note_help), kind = InputKind.Lines)
        Button(onClick = {
            tried = true
            if (nameOk) onSave((before ?: Thing("", "")).copy(name = name.trim(), single = single, unit = if (single) "" else unit.trim(),
                serial = if (single) serial.trim() else "", note = note.trim()))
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
    var to by rememberSaveable { mutableStateOf("") }
    var toTyped by rememberSaveable { mutableStateOf("") }
    var recipient by rememberSaveable { mutableStateOf("") }
    var recipientTyped by rememberSaveable { mutableStateOf("") }
    var activity by rememberSaveable { mutableStateOf(NO_ACTIVITY) }
    var sourceText by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(today) }
    var note by rememberSaveable { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    // Members to choose from (where one may list them), else the thing's holders; anyone else is typed.
    val memberChoices = (persons?.map { it.id to it.name } ?: holders.filterNot { it.startsWith(Thing.OTHER) }.map { it to nameOf(it) })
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
        note = note.trim(), byName = myName)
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
        if (!thing.single || kind == ThingMove.COUNTED) TextInput(countText, { countText = it.filter(Char::isDigit).take(7) },
            stringResource(if (kind == ThingMove.COUNTED) R.string.inventory_count_now else R.string.inventory_how_many), kind = InputKind.Number)
        if (kind == ThingMove.RECEIVED || kind == ThingMove.PASSED) {
            DropDownChoice(stringResource(if (kind == ThingMove.RECEIVED) R.string.inventory_kept_by_who else R.string.inventory_passed_to),
                memberChoices.filterNot { it.first == from && kind == ThingMove.PASSED } + someoneElse, to.ifEmpty { null }) { to = it }
            if (to == SOMEONE_ELSE) TextInput(toTyped, { toTyped = it.take(120) }, stringResource(R.string.inventory_place_or_person), help = stringResource(R.string.inventory_place_or_person_help))
        }
        if (kind == ThingMove.RECEIVED) TextInput(sourceText, { sourceText = it.take(200) }, stringResource(R.string.inventory_source), help = stringResource(R.string.inventory_source_help))
        if (kind == ThingMove.GIVEN) {
            DropDownChoice(stringResource(R.string.inventory_given_to), listOf("" to stringResource(R.string.inventory_given_to_not_said)) + memberChoices + someoneElse, recipient) { recipient = it }
            if (recipient == SOMEONE_ELSE) TextInput(recipientTyped, { recipientTyped = it.take(120) }, stringResource(R.string.inventory_recipient_name))
        }
        if ((kind == ThingMove.GIVEN || kind == ThingMove.RECEIVED) && activities.isNotEmpty())
            DropDownChoice(stringResource(R.string.inventory_activity), listOf(NO_ACTIVITY to stringResource(R.string.inventory_activity_none)) +
                activities.take(60).map { it.id to listOf(it.title.ifBlank { null }, Dates.shown(it.date)).filterNotNull().joinToString(", ") }, activity) { activity = it }
        DateChoice(stringResource(R.string.inventory_date), date) { date = it ?: today }
        TextInput(note, { note = it.take(2000) }, stringResource(R.string.inventory_note), kind = InputKind.Lines)
        if (tried && wrong != null) StatusText(stringResource(wrong), isError = true)
        Button(onClick = { tried = true; if (wrong == null) onSave(move) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.inventory_save_move))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** Inventory's own colour, as its tile on Home. */
private const val INVENTORY_COLOUR = 0xFF8A5A00.toInt()
