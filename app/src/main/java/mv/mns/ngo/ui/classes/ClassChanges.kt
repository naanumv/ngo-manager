package mv.mns.ngo.ui.classes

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ClassCalendar
import mv.mns.ngo.data.ClassChange
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ClassTerm
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.TimeChoice
import mv.mns.ngo.ui.spoken

/**
 * A class's days changed (owner, 2026-12-03: "the teacher may cancel the class and take it in another day ... we can
 * know how many classes have been cancelled and how many retaken"): the term's count, and by whom; how far the term has
 * got towards the least classes or hours the class must hold; each day cancelled, moved or added, coming first. Its
 * teachers and those who look after it change a day; anyone who sees the class reads them.
 */
@Composable
internal fun ChangesArea(orgId: String, c: SchoolClass, changes: List<ClassChange>?, term: ClassTerm?, termSessions: List<ClassSession>?,
                         canChange: Boolean, actor: Actor, source: ClassesSource, onBack: () -> Unit) {
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val editing = changes?.firstOrNull { it.id == open }
    val newKind = open?.removePrefix(NEW)?.takeIf { open?.startsWith(NEW) == true }
    if (canChange && (editing != null || newKind != null)) {
        val done = { id: String? -> backFrom = id; open = null }
        ChangePage(c, editing, newKind ?: editing!!.kind, busy, notice,
            onSave = { ch ->
                busy = true; notice = null
                // Kept with who did it: the teacher's name as the class knows it, else their email.
                val by = c.teachers.firstOrNull { it.email == actor.email }?.name ?: actor.email
                scope.launch {
                    when (val r = source.saveChange(orgId, c, ch.copy(by = by, byEmail = actor.email), actor)) {
                        ActionResult.Done -> { done("c-${ch.id}"); notice = Notice(R.string.class_change_saved, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onRemove = editing?.let { ch -> {
                busy = true; notice = null
                scope.launch {
                    when (val r = source.removeChange(orgId, c, ch, actor)) {
                        ActionResult.Done -> { done(null); notice = Notice(R.string.class_change_removed, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            } },
            onBack = { done(editing?.let { "c-${it.id}" } ?: "add-${newKind}"); notice = null })
        return
    }
    BackHandler(onBack = onBack)
    val today = Conditions.today()
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (changes == null) add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        val list = changes.orEmpty()
        // The term's count (all of the class's days when it has no terms), then each person who changed days.
        val counted = ClassCalendar.changed(list, term?.from.orEmpty(), term?.to.orEmpty())
        add(ClassicRow.Line("count", stringResource(R.string.class_changes_count, counted.cancelled, counted.moved, counted.extra)))
        if (counted.byWho.size > 0) counted.byWho.forEach { (who, n) ->
            add(ClassicRow.Line("by-$who", stringResource(R.string.class_changes_by, who, n.first, n.second, n.third)))
        }
        // How far the term has got towards what the class must hold.
        termSessions?.let { held ->
            if (c.leastClasses > 0) add(ClassicRow.Line("least-classes", stringResource(R.string.class_least_classes_said, held.size, c.leastClasses),
                tone = if (held.size >= c.leastClasses) ClassicRow.GOOD else ClassicRow.PLAIN))
            if (c.leastHours > 0) {
                val (hours, known) = ClassCalendar.hoursHeld(c, held, list)
                add(ClassicRow.Line("least-hours", listOfNotNull(stringResource(R.string.class_least_hours_said, mv.mns.ngo.data.ClassResults.mark(hours), c.leastHours),
                    if (known < held.size) pluralStringResource(R.plurals.class_least_hours_unknown, held.size - known, held.size - known) else null).joinToString(" "),
                    tone = if (hours >= c.leastHours) ClassicRow.GOOD else ClassicRow.PLAIN))
            }
        }
        if (canChange && !c.finished) {
            add(ClassicRow.Action("add-${ClassChange.CANCELLED}", stringResource(R.string.class_change_cancel)) { open = NEW + ClassChange.CANCELLED; notice = null })
            add(ClassicRow.Action("add-${ClassChange.MOVED}", stringResource(R.string.class_change_move)) { open = NEW + ClassChange.MOVED; notice = null })
            add(ClassicRow.Action("add-${ClassChange.EXTRA}", stringResource(R.string.class_change_extra)) { open = NEW + ClassChange.EXTRA; notice = null })
        }
        val (coming, past) = list.partition { maxOf(it.date, it.heldOn.orEmpty()) >= today }
        listOf(R.string.class_changes_coming to coming.sortedBy { minOf(it.date, it.heldOn ?: it.date) },
            R.string.class_changes_past to past.sortedByDescending { it.date }).forEach { (title, items) ->
            if (items.isEmpty()) return@forEach
            add(ClassicRow.Heading("h-$title", stringResource(title)))
            items.forEach { ch ->
                add(ClassicRow.Item("c-${ch.id}", changeWords(ch, ""), stringResource(R.string.class_change_by, ch.by.ifBlank { ch.byEmail }),
                    if (canChange) openWord else null, onClick = if (canChange) ({ open = ch.id; notice = null }) else null))
            }
        }
        if (list.isEmpty() && changes != null) add(ClassicRow.Line("none", stringResource(R.string.class_changes_none), tone = ClassicRow.EMPTY))
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_changes_heading, c.name)) }, rows = rows, focusId = backFrom)
}

private const val NEW = "@new:"

/**
 * One day changed: the day cancelled, moved (to which day and time) or added; in person or online (its own link, or the
 * class's); and why. Taken back here if the class is held as usual after all.
 */
@Composable
private fun ChangePage(c: SchoolClass, existing: ClassChange?, kind: String, busy: Boolean, notice: Notice?, onSave: (ClassChange) -> Unit,
                       onRemove: (() -> Unit)?, onBack: () -> Unit) {
    val today = Conditions.today()
    // A cancelled or moved day starts from the class's next usual day; an extra one from today.
    val usualNext = remember(c.id) { ClassCalendar.next(today, "00:00", listOf(c), emptyList(), emptyMap())[c.id]?.date ?: today }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: if (kind == ClassChange.EXTRA) today else usualNext) }
    var toDate by rememberSaveable { mutableStateOf(existing?.toDate.orEmpty()) }
    val usual = c.slots.firstOrNull { it.day == ClassCalendar.weekday(date) } ?: c.slots.firstOrNull()
    var from by rememberSaveable { mutableStateOf(existing?.from ?: usual?.from.orEmpty()) }
    var to by rememberSaveable { mutableStateOf(existing?.to ?: usual?.to.orEmpty()) }
    var online by rememberSaveable { mutableStateOf(existing?.online ?: usual?.online ?: false) }
    var place by rememberSaveable { mutableStateOf(existing?.place ?: usual?.place.orEmpty()) }
    var link by rememberSaveable { mutableStateOf(existing?.link.orEmpty()) }
    var reason by rememberSaveable { mutableStateOf(existing?.reason.orEmpty()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val newId = remember { ClassChange.newId() }
    BackHandler(enabled = !busy, onBack = onBack)
    val held = kind != ClassChange.CANCELLED
    val linkOk = link.isBlank() || link.trim().let { it.startsWith("https://", true) || it.startsWith("http://", true) }
    val problem = when {
        date.isEmpty() -> R.string.class_change_error_day
        kind == ClassChange.MOVED && (toDate.isEmpty() || toDate == date) -> R.string.class_change_error_to_day
        held && from.isEmpty() -> R.string.class_change_error_time
        held && to.isNotEmpty() && to <= from -> R.string.class_change_error_end
        !linkOk -> R.string.class_online_link_error
        else -> null
    }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ClassHeading(stringResource(when (kind) {
        ClassChange.CANCELLED -> R.string.class_change_cancel
        ClassChange.MOVED -> R.string.class_change_move
        else -> R.string.class_change_extra
    })) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Section {
            DateChoice(stringResource(if (kind == ClassChange.EXTRA) R.string.class_change_day_extra else R.string.class_change_day), date, enabled = !busy) {
                picked -> picked?.let { date = it }
            }
            if (kind == ClassChange.MOVED) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DateChoice(stringResource(R.string.class_change_to_day), toDate.ifEmpty { null }, enabled = !busy) { toDate = it.orEmpty() }
            }
            if (held) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TimeChoice(stringResource(R.string.class_slot_from), from.ifBlank { null }, !busy) { from = it.orEmpty() }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TimeChoice(stringResource(R.string.class_slot_to), to.ifBlank { null }, !busy) { to = it.orEmpty() }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DropDownChoice(stringResource(R.string.class_slot_how), listOf("place" to stringResource(R.string.class_slot_in_person),
                        "online" to stringResource(R.string.class_slot_online)), if (online) "online" else "place", !busy) { online = it == "online" }
                    if (online) TextInput(link, { link = it }, stringResource(R.string.class_change_link), kind = InputKind.Link, enabled = !busy,
                        help = stringResource(if (c.joinLink != null) R.string.class_change_link_help else R.string.class_change_link_needed),
                        error = if (checked && !linkOk) stringResource(R.string.class_online_link_error) else null)
                    else TextInput(place, { place = it }, stringResource(R.string.class_slot_place), enabled = !busy,
                        help = stringResource(R.string.class_slot_place_help))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp)) {
                TextInput(reason, { reason = it }, stringResource(R.string.class_change_reason), enabled = !busy,
                    help = stringResource(R.string.class_change_reason_help))
            }
        }
        Text(stringResource(R.string.class_change_told), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        if (checked && problem != null) StatusText(stringResource(problem), isError = true, paragraph)
        Button(onClick = {
            checked = true
            if (problem == null) onSave(ClassChange(existing?.id ?: newId, kind, date, if (kind == ClassChange.MOVED) toDate else "",
                if (held) from else "", if (held) to else "", held && online, if (held && !online) place.trim() else "",
                if (held && online) link.trim() else "", reason.trim()))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_save)) }
        if (onRemove != null) OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_change_take_back))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
    if (removing && onRemove != null) ConfirmDialog(
        title = stringResource(R.string.class_change_take_back), body = stringResource(R.string.class_change_take_back_body),
        yes = stringResource(R.string.class_change_take_back), no = stringResource(R.string.cancel),
        onYes = { removing = false; onRemove() }, onDismiss = { removing = false })
}
