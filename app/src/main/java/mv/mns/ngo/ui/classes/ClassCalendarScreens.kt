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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import mv.mns.ngo.data.CalendarDraft
import mv.mns.ngo.data.CalendarEntry
import mv.mns.ngo.data.CalendarSource
import mv.mns.ngo.data.ClassCalendar
import mv.mns.ngo.data.ClassChange
import mv.mns.ngo.data.ClassSlot
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.ReminderPlan
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.TimeChoice
import mv.mns.ngo.ui.spoken

/** The days of the next week shown, from today. */
private const val DAYS_AHEAD = 7

/**
 * The timetable and calendar of one's classes (owner, 2026-12-03: "manage the weekly timetable and the academic
 * calendar, so that students can track the test days of the classes and everything"), in one list:
 *  - the next 7 days: each day's classes at their weekly times, or the academic calendar's reason there are none;
 *  - coming up: the academic calendar, tests and work due, classes and terms beginning and ending;
 *  - every week: the timetable, day by day.
 * Each sees only their own classes ([classes]: those they teach, learn in, look after or watch); a student sees only
 * the work given to them. Those who manage classes keep the academic calendar here.
 */
@Composable
internal fun CalendarArea(orgId: String, actor: Actor, classes: List<SchoolClass>, students: Set<String>, manages: Boolean, onBack: () -> Unit,
                          source: ClassesSource = ClassesSource(), calendar: CalendarSource = CalendarSource(),
                          /** Opens one class, from its next meeting. */
                          onOpenClass: ((String) -> Unit)? = null) {
    var entries by remember(orgId) { mutableStateOf<List<CalendarEntry>?>(null) }
    var failed by remember(orgId) { mutableStateOf(false) }
    LaunchedEffect(orgId) { calendar.watch(orgId).collect { a -> a.onSuccess { entries = it; failed = false }.onFailure { failed = true } } }
    // Those who manage classes plan in a draft and publish it (owner, 2026-12-06); everyone else reads it as published.
    var draft by remember(orgId) { mutableStateOf<Map<String, CalendarEntry?>>(emptyMap()) }
    if (manages) LaunchedEffect(orgId) { calendar.watchDraft(orgId).collect { a -> a.getOrNull()?.let { draft = it } } }
    val published = entries.orEmpty()
    val planned = if (manages) CalendarDraft.merged(published, draft) else published
    val changes = rememberChanges(orgId, classes, source)
    val (today, now) = rememberClock()
    // Each class's dated work: as given to the student, or every test for those who teach or look after it.
    var work by remember(orgId) { mutableStateOf<Map<String, List<ClassCalendar.Dated>>>(emptyMap()) }
    classes.forEach { c ->
        key(c.id) {
            LaunchedEffect(c.id, c.id in students) {
                if (c.id in students) source.watchMyRecord(orgId, c.id, actor.email).collect { a ->
                    a.getOrNull()?.let { (mine, _) -> work = work + (c.id to mine.work.map { ClassCalendar.Dated(c.id, it.name, it.date, it.dueOn) }) }
                } else source.watchTests(orgId, c.id).collect { a ->
                    a.getOrNull()?.let { tests -> work = work + (c.id to tests.map { ClassCalendar.Dated(c.id, it.name, it.date, it.dueOn) }) }
                }
            }
        }
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    // Month by month, and one day's page (owner, 2026-12-06: "by clicking a day, add to it, or open what is on it").
    var month by rememberSaveable { mutableStateOf<String?>(null) }
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    // A new entry from a day's page starts on that day.
    var newOn by rememberSaveable { mutableStateOf<String?>(null) }
    // Those who plan see the calendar as published, or their draft with what is not published yet (owner, 2026-12-06).
    var showDraft by rememberSaveable { mutableStateOf(false) }
    val shown = if (manages && showDraft) planned else published
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // One to be taken off in the draft still opens from the calendar as published, to be kept or changed.
    val editing = planned.firstOrNull { it.id == open } ?: published.firstOrNull { it.id == open }
    if (manages && (open == NEW_ENTRY || editing != null)) {
        val done = { id: String? -> backFrom = id ?: "add"; open = null }
        EntryPage(editing, classes, busy, notice, startOn = newOn,
            onSave = { e ->
                busy = true; notice = null
                scope.launch {
                    when (val r = calendar.saveDraft(orgId, e, actor)) {
                        ActionResult.Done -> { done("e-${e.id}"); showDraft = true; notice = Notice(R.string.calendar_saved_draft, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onRemove = editing?.let { e -> {
                busy = true; notice = null
                scope.launch {
                    when (val r = calendar.removeDraft(orgId, e, published, actor)) {
                        ActionResult.Done -> { done(null); showDraft = true; notice = Notice(R.string.calendar_removed_draft, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            } },
            onBack = { done(editing?.let { "e-${it.id}" }); notice = null })
        return
    }
    val openWord = stringResource(R.string.org_open)
    val dated = work.values.flatten()
    val testIn = stringResource(R.string.calendar_test_in)
    /** In an exam period, each class's tests on its days (owner, 2026-12-06: the exam timetable inside the calendar). */
    fun testsIn(e: CalendarEntry): String? = if (e.kind != CalendarEntry.EXAMS) null else dated
        .filter { t -> t.date.isNotEmpty() && e.covers(t.date) && e.isFor(t.classId) }.sortedBy { it.date }
        .map { t -> testIn.format(classes.firstOrNull { it.id == t.classId }?.name.orEmpty(), t.name, Dates.shown(t.date)) }
        .takeIf { it.isNotEmpty() }?.joinToString("; ")
    val stateWords = mapOf(CalendarDraft.State.NEW to stringResource(R.string.calendar_state_new),
        CalendarDraft.State.CHANGED to stringResource(R.string.calendar_state_changed))
    /** What publishing will do to an entry, said after it in the draft. */
    fun planNote(e: CalendarEntry): String? = if (!manages || !showDraft) null else CalendarDraft.stateOf(e.id, published, draft)?.let { stateWords[it] }

    val shownDay = day
    if (shownDay != null) {
        DayPage(shownDay, today, ClassCalendar.days(shownDay, 1, classes, shown, changes).first(), classes, dated, manages, notice,
            entryMore = { e -> listOfNotNull(testsIn(e), e.note.ifBlank { null }, planNote(e)).joinToString(". ").ifBlank { null } },
            onOpenEntry = { e -> open = e.id; newOn = null; notice = null },
            onOpenClass = onOpenClass,
            onAdd = { newOn = shownDay; open = NEW_ENTRY; notice = null },
            onBack = { backFrom = if (month != null) "m-$shownDay" else "d-$shownDay"; day = null; notice = null },
            focusId = backFrom)
        return
    }
    val shownMonth = month
    if (shownMonth != null) {
        MonthPage(shownMonth, today, classes, shown, changes, dated,
            onDay = { d -> day = d; notice = null },
            onMonth = { m -> month = m; backFrom = null },
            onBack = { month = null; backFrom = "month" },
            focusId = backFrom)
        return
    }
    BackHandler(onBack = onBack)
    val all = shown
    fun run(action: suspend () -> ActionResult, done: Int) {
        busy = true; notice = null
        scope.launch {
            notice = when (val r = action()) {
                ActionResult.Done -> Notice(done, isError = false)
                is ActionResult.Problem -> Notice(r.message, args = r.args)
            }
            busy = false
        }
    }
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice!!.spoken(), notice!!.isError, live = true))
        }
        if (failed) add(ClassicRow.Line("failed", stringResource(R.string.calendar_failed), error = true))
        if (manages) {
            add(ClassicRow.Action("add", stringResource(R.string.calendar_add), ClassicRow.FILLED, enabled = !busy) { newOn = null; open = NEW_ENTRY; notice = null })
            val waiting = CalendarDraft.count(published, draft)
            if (waiting > 0) {
                add(ClassicRow.Line("draft", pluralStringResource(R.plurals.calendar_draft_waiting, waiting, waiting), tone = ClassicRow.WARN))
                add(ClassicRow.Action("publish", stringResource(R.string.calendar_publish), ClassicRow.FILLED, enabled = !busy) {
                    showDraft = false
                    run({ calendar.publish(orgId, draft, actor) }, R.string.calendar_published)
                })
                add(ClassicRow.Action("discard", stringResource(R.string.calendar_discard), enabled = !busy) {
                    showDraft = false
                    run({ calendar.discard(orgId, draft, actor) }, R.string.calendar_discarded)
                })
                add(ClassicRow.Line("viewing", stringResource(if (showDraft) R.string.calendar_viewing_draft else R.string.calendar_viewing_published)))
                add(ClassicRow.Action("view", stringResource(if (showDraft) R.string.calendar_see_published else R.string.calendar_see_draft), enabled = !busy) {
                    showDraft = !showDraft
                })
                CalendarDraft.removed(published, draft).forEach { e ->
                    add(ClassicRow.Action("keep-${e.id}", stringResource(R.string.calendar_keep, e.title), enabled = !busy) {
                        run({ calendar.keep(orgId, e.id, actor) }, R.string.calendar_kept)
                    })
                }
            }
        }

        // Each class's next meeting, with Join for one online (owner, 2026-12-03: a teacher of several classes, a
        // student in several, each knows when the next one is).
        // What happens goes by the calendar as published, as everyone else sees it and every other page shows (owner,
        // 2026-12-06: the draft here said one thing, the Classes list another); the draft's changes are listed below.
        val next = ClassCalendar.next(today, now, classes, shown, changes)
        if (next.isNotEmpty()) {
            add(ClassicRow.Heading("h-next", stringResource(R.string.calendar_next_classes)))
            addAll(nextRows(next.values.sortedWith(compareBy({ it.date }, { it.meeting.slot.from })), today, now, showClass = true,
                onOpen = onOpenClass?.let { go -> { n: ClassCalendar.Next -> go(n.meeting.cls.id) } }))
        }

        add(ClassicRow.Heading("h-week", stringResource(R.string.calendar_next_days)))
        val days = ClassCalendar.days(today, DAYS_AHEAD, classes, shown, changes).filter { it.meetings.isNotEmpty() || it.entries.isNotEmpty() }
        if (days.isEmpty()) add(ClassicRow.Line("no-days", stringResource(if (classes.none { it.slots.isNotEmpty() }) R.string.calendar_no_timetable
            else R.string.calendar_no_classes_soon)))
        days.forEach { d ->
            val said = d.meetings.map { m -> meetingWords(m, showClass = true) } + d.entries.map { e -> entryWords(e, classes) }
            add(ClassicRow.Item("d-${d.date}", stringResource(R.string.calendar_day_said, dayName(d.date), said.joinToString("; ")), null, openWord) {
                backFrom = null; day = d.date; notice = null
            })
        }
        add(ClassicRow.Action("month", stringResource(R.string.calendar_month_open)) { month = today.take(7); backFrom = null; notice = null })

        add(ClassicRow.Heading("h-soon", stringResource(R.string.calendar_coming_up)))
        val soon = ClassCalendar.upcoming(today, classes, all, work.values.flatten(), changes)
        if (soon.isEmpty()) add(ClassicRow.Line("no-soon", stringResource(R.string.calendar_nothing_soon)))
        soon.forEach { h ->
            val entry = all.firstOrNull { e -> e.from == h.date && e.title == h.title && e.kind == h.kind }
            val line = stringResource(R.string.calendar_day_said, whenWords(h.date, h.until, today), happeningWords(h, entry, classes))
            val more = entry?.let { e -> listOfNotNull(testsIn(e), e.note.ifBlank { null }, planNote(e)) }.orEmpty()
            if (manages && entry != null) add(ClassicRow.Item("e-${entry.id}", line, more.joinToString(". ").ifBlank { null }, openWord) { open = entry.id; notice = null })
            // A test or work due opens its class (owner, 2026-12-06: a test on the calendar opened nothing).
            else if (h.cls != null && onOpenClass != null && (h.kind == ClassCalendar.TEST || h.kind == ClassCalendar.DUE))
                add(ClassicRow.Item("h-${h.kind}-${h.date}-${h.title}-${h.cls.id}", line, null, openWord) { onOpenClass(h.cls.id) })
            else add(ClassicRow.Line("h-${h.kind}-${h.date}-${h.title}-${h.cls?.id}", (listOf(line) + more).joinToString(". ")))
        }

        add(ClassicRow.Heading("h-timetable", stringResource(R.string.calendar_every_week)))
        val week = ClassCalendar.week(classes)
        if (week.isEmpty()) add(ClassicRow.Line("no-timetable", stringResource(R.string.calendar_no_timetable)))
        week.forEach { (day, meetings) ->
            add(ClassicRow.Line("w-$day", stringResource(R.string.calendar_day_said, weekdayName(day),
                meetings.map { m -> meetingWords(m, showClass = true, withDay = false) }.joinToString("; "))))
        }
        // Past entries stay for those who keep the calendar, to correct or remove.
        val past = all.filter { it.until < today }
        if (manages && past.isNotEmpty()) {
            add(ClassicRow.Heading("h-past", stringResource(R.string.calendar_past)))
            past.sortedByDescending { it.from }.forEach { e ->
                add(ClassicRow.Item("e-${e.id}", stringResource(R.string.calendar_day_said, whenWords(e.from, e.until, today), entryWords(e, classes)),
                    listOfNotNull(testsIn(e), e.note.ifBlank { null }, planNote(e)).joinToString(". ").ifBlank { null }, openWord) { open = e.id; notice = null })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.classes_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.calendar_heading)) }, rows = rows, focusId = backFrom)
}

/** What happens on one day, in words: the calendar's entries, the classes that meet, tests and work due. */
@Composable
private fun dayWords(d: ClassCalendar.Day, classes: List<SchoolClass>, dated: List<ClassCalendar.Dated>): List<String> {
    val nameOf = { id: String -> classes.firstOrNull { it.id == id }?.name.orEmpty() }
    return d.entries.map { entryWords(it, classes) } + d.meetings.map { meetingWords(it, showClass = true) } +
        dated.filter { it.date == d.date }.map { stringResource(R.string.calendar_test, it.name, nameOf(it.classId)) } +
        dated.filter { it.dueOn == d.date && it.dueOn != it.date }.map { stringResource(R.string.calendar_due, it.name, nameOf(it.classId)) }
}

/**
 * A month, day by day (owner, 2026-12-06: "navigate through the calendar's dates and click one"): each day with what
 * happens on it, opening that day; the month before and after.
 */
@Composable
private fun MonthPage(month: String, today: String, classes: List<SchoolClass>, entries: List<CalendarEntry>, changes: Map<String, List<ClassChange>>,
                      dated: List<ClassCalendar.Dated>, onDay: (String) -> Unit, onMonth: (String) -> Unit, onBack: () -> Unit, focusId: String?) {
    BackHandler(onBack = onBack)
    val first = "$month-01"
    val next = ClassCalendar.plusDays(first, 32).take(7)
    val before = ClassCalendar.plusDays(first, -1).take(7)
    val count = (0 until 31).count { ClassCalendar.plusDays(first, it).startsWith(month) }
    val openWord = stringResource(R.string.org_open)
    val nothing = stringResource(R.string.calendar_day_nothing)
    val rows = buildList {
        add(ClassicRow.Action("previous", stringResource(R.string.calendar_month_previous)) { onMonth(before) })
        add(ClassicRow.Action("next", stringResource(R.string.calendar_month_next)) { onMonth(next) })
        ClassCalendar.days(first, count, classes, entries, changes).forEach { d ->
            val name = if (d.date == today) stringResource(R.string.calendar_day_today, dayName(d.date)) else dayName(d.date)
            add(ClassicRow.Item("m-${d.date}", name, dayWords(d, classes, dated).joinToString("; ").ifBlank { nothing }, openWord) { onDay(d.date) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.calendar_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(monthName(month)) }, rows = rows, focusId = focusId)
}

/**
 * One day: each calendar entry on it (opened to change or take off, by those who plan), the classes that meet, each
 * test or work due (opening its class), and adding to the calendar from this day (owner, 2026-12-06: "the date will
 * already be filled"). Several things can happen on one day.
 */
@Composable
private fun DayPage(date: String, today: String, d: ClassCalendar.Day, classes: List<SchoolClass>, dated: List<ClassCalendar.Dated>, manages: Boolean,
                    notice: Notice?, entryMore: (CalendarEntry) -> String?, onOpenEntry: (CalendarEntry) -> Unit, onOpenClass: ((String) -> Unit)?,
                    onAdd: () -> Unit, onBack: () -> Unit, focusId: String?) {
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val nameOf = { id: String -> classes.firstOrNull { it.id == id }?.name.orEmpty() }
    val tests = dated.filter { it.date == date }
    val due = dated.filter { it.dueOn == date && it.dueOn != it.date }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        d.entries.forEach { e ->
            if (manages) add(ClassicRow.Item("e-${e.id}", entryWords(e, classes), entryMore(e), openWord) { onOpenEntry(e) })
            else add(ClassicRow.Line("e-${e.id}", listOfNotNull(entryWords(e, classes), entryMore(e)).joinToString(". ")))
        }
        d.meetings.forEachIndexed { i, m -> add(ClassicRow.Line("c-$i-${m.cls.id}", meetingWords(m, showClass = true))) }
        (tests.map { it to stringResource(R.string.calendar_test, it.name, nameOf(it.classId)) } +
            due.map { it to stringResource(R.string.calendar_due, it.name, nameOf(it.classId)) }).forEachIndexed { i, (t, words) ->
            if (onOpenClass != null) add(ClassicRow.Item("t-$i-${t.classId}", words, null, openWord) { onOpenClass(t.classId) })
            else add(ClassicRow.Line("t-$i-${t.classId}", words))
        }
        if (d.entries.isEmpty() && d.meetings.isEmpty() && tests.isEmpty() && due.isEmpty()) add(ClassicRow.Line("nothing", stringResource(R.string.calendar_day_nothing), tone = ClassicRow.EMPTY))
        if (manages) add(ClassicRow.Action("add", stringResource(R.string.calendar_add_on), ClassicRow.FILLED, onClick = onAdd))
        add(ClassicRow.Action("back", stringResource(R.string.calendar_back), onClick = onBack))
    }
    val heading = if (date == today) stringResource(R.string.calendar_day_today, dayName(date)) else dayName(date)
    ClassicPage(top = { ClassHeading(heading) }, rows = rows, focusId = focusId)
}

private const val NEW_ENTRY = "@new"
private const val LASTS_DAY = "day"
private const val LASTS_UNTIL = "until"
private const val LASTS_OPEN = "open"
private const val IN_PERSON = "inPerson"
private const val ONLINE = "online"

/** One entry of the academic calendar: what, when (one day or several), what kind, for which classes, and a note. */
@Composable
private fun EntryPage(existing: CalendarEntry?, classes: List<SchoolClass>, busy: Boolean, notice: Notice?, startOn: String?, onSave: (CalendarEntry) -> Unit,
                      onRemove: (() -> Unit)?, onBack: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: CalendarEntry.NO_CLASSES) }
    var from by rememberSaveable { mutableStateOf(existing?.from ?: startOn ?: Conditions.today()) }
    var to by rememberSaveable { mutableStateOf(existing?.to.orEmpty()) }
    // How long (owner, 2026-12-06): one day, until a day, or until further notice.
    var lasts by rememberSaveable { mutableStateOf(when { existing?.open == true -> LASTS_OPEN; existing?.to.isNullOrEmpty() -> LASTS_DAY; else -> LASTS_UNTIL }) }
    var noClasses by rememberSaveable { mutableStateOf(existing?.noClasses ?: true) }
    var forClasses by remember { mutableStateOf(existing?.classes.orEmpty().toSet()) }
    // Who it is for (owner, 2026-12-20: "registration for next year" is for everyone, not about any class): everyone,
    // or only some classes, whose list then appears.
    var forSome by remember { mutableStateOf(existing?.classes.orEmpty().isNotEmpty()) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val newId = remember { CalendarEntry.newId() }
    BackHandler(enabled = !busy, onBack = onBack)
    val problem = when {
        title.isBlank() -> R.string.calendar_error_title
        lasts == LASTS_UNTIL && to.isEmpty() -> R.string.calendar_error_to_missing
        lasts == LASTS_UNTIL && to < from -> R.string.calendar_error_to
        forSome && classes.none { it.id in forClasses } -> R.string.calendar_error_classes
        else -> null
    }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ClassHeading(existing?.title ?: stringResource(R.string.calendar_add)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.calendar_title), kind = InputKind.Words, enabled = !busy,
                    help = stringResource(R.string.calendar_title_help), error = if (checked && problem == R.string.calendar_error_title) stringResource(problem) else null)
                DropDownChoice(stringResource(R.string.calendar_kind), CalendarEntry.KINDS.map { it to stringResource(kindName(it)) }, kind, !busy) { kind = it }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.calendar_from), from, enabled = !busy) { picked -> picked?.let { from = it } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp)) {
                DropDownChoice(stringResource(R.string.calendar_lasts), listOf(LASTS_DAY to stringResource(R.string.calendar_lasts_day),
                    LASTS_UNTIL to stringResource(R.string.calendar_lasts_until)) +
                    (if (kind == CalendarEntry.NO_CLASSES || kind == CalendarEntry.TERM) listOf(LASTS_OPEN to stringResource(R.string.calendar_lasts_open)) else emptyList()),
                    lasts.takeIf { it != LASTS_OPEN || kind == CalendarEntry.NO_CLASSES || kind == CalendarEntry.TERM } ?: LASTS_UNTIL, !busy) { lasts = it }
                if (lasts == LASTS_OPEN) Text(stringResource(R.string.calendar_lasts_open_help), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (lasts == LASTS_UNTIL) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DateChoice(stringResource(R.string.calendar_to_day), to.ifEmpty { null }, enabled = !busy,
                    error = if (checked && (problem == R.string.calendar_error_to || problem == R.string.calendar_error_to_missing)) stringResource(problem!!) else null) {
                    to = it.orEmpty()
                }
            }
            // An exam period stops the usual classes, each class's exam on its own day (owner, 2026-12-06).
            if (kind == CalendarEntry.EXAMS) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.calendar_exams_no_classes), stringResource(R.string.calendar_exams_no_classes_help), noClasses, !busy) { noClasses = it }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DropDownChoice(stringResource(R.string.calendar_who), listOf(FOR_EVERYONE to stringResource(R.string.calendar_who_everyone),
                    FOR_SOME to stringResource(R.string.calendar_who_some)), if (forSome) FOR_SOME else FOR_EVERYONE, !busy) { forSome = it == FOR_SOME }
                if (forSome) MultiDropDownChoice(stringResource(R.string.calendar_for), classes.filter { !it.finished || it.id in forClasses }.map { it.id to it.name },
                    forClasses, enabled = !busy) { forClasses = it }
                TextInput(note, { note = it }, stringResource(R.string.calendar_note), kind = InputKind.Lines, enabled = !busy)
            }
        }
        if (checked && problem != null) StatusText(stringResource(problem), isError = true, paragraph)
        Button(onClick = {
            checked = true
            val open = lasts == LASTS_OPEN && (kind == CalendarEntry.NO_CLASSES || kind == CalendarEntry.TERM)
            if (problem == null) onSave(CalendarEntry(existing?.id ?: newId, title.trim(), from,
                if (lasts == LASTS_UNTIL) to.takeIf { it > from }.orEmpty() else "", kind,
                if (forSome) classes.map { it.id }.filter { it in forClasses } else emptyList(), note.trim(), open = open,
                noClasses = kind == CalendarEntry.EXAMS && noClasses))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_save)) }
        if (onRemove != null) OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.calendar_remove))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
    if (removing && onRemove != null) ConfirmDialog(
        title = stringResource(R.string.calendar_remove_title, existing?.title.orEmpty()), body = stringResource(R.string.calendar_remove_body),
        yes = stringResource(R.string.calendar_remove), no = stringResource(R.string.cancel),
        onYes = { removing = false; onRemove() }, onDismiss = { removing = false })
}

/**
 * A class's weekly times, set up with the class (owner, 2026-12-03): each its day, from and to, and where; added and
 * taken off one at a time.
 */
@Composable
internal fun SlotsEditor(slots: List<ClassSlot>, enabled: Boolean, onChange: (List<ClassSlot>) -> Unit) {
    val days = ClassSlot.DAYS.map { it.toString() to weekdayName(it) }
    slots.forEachIndexed { i, slot ->
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DropDownChoice(stringResource(R.string.class_slot_day, i + 1), days, slot.day.toString(), enabled) { d ->
                    onChange(slots.mapIndexed { j, s -> if (j == i) s.copy(day = d.toInt()) else s })
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TimeChoice(stringResource(R.string.class_slot_from), slot.from.ifBlank { null }, enabled) { t ->
                onChange(slots.mapIndexed { j, s -> if (j == i) s.copy(from = t.orEmpty()) else s })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TimeChoice(stringResource(R.string.class_slot_to), slot.to.ifBlank { null }, enabled) { t ->
                onChange(slots.mapIndexed { j, s -> if (j == i) s.copy(to = t.orEmpty()) else s })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // In person somewhere, or online by the class's one link (owner, 2026-12-03: not typed again each time).
                DropDownChoice(stringResource(R.string.class_slot_how), listOf(IN_PERSON to stringResource(R.string.class_slot_in_person),
                    ONLINE to stringResource(R.string.class_slot_online)), if (slot.online) ONLINE else IN_PERSON, enabled) { h ->
                    onChange(slots.mapIndexed { j, s -> if (j == i) s.copy(online = h == ONLINE) else s })
                }
                key(i) {
                    if (!slot.online) TextInput(slot.place, { p -> onChange(slots.mapIndexed { j, s -> if (j == i) s.copy(place = p) else s }) },
                        stringResource(R.string.class_slot_place), enabled = enabled, help = stringResource(R.string.class_slot_place_help))
                    // For classes with subjects (other organisations); left empty, nothing is said.
                    TextInput(slot.subject, { t -> onChange(slots.mapIndexed { j, s -> if (j == i) s.copy(subject = t) else s }) },
                        stringResource(R.string.class_slot_subject), kind = InputKind.Words, enabled = enabled, help = stringResource(R.string.class_slot_subject_help))
                }
                OutlinedButton(onClick = { onChange(slots.filterIndexed { j, _ -> j != i }) }, enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_slot_remove, slotWords(slot))) }
            }
        }
    }
    // A new time starts from the last one's (most classes meet at the same hour on several days).
    OutlinedButton(onClick = { onChange(slots + (slots.lastOrNull()?.copy(day = slots.last().day % 7 + 1) ?: ClassSlot(7, "20:00", "21:00"))) },
        enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_slot_add)) }
}

/** "Sunday", "Monday", ... (1 Monday to 7 Sunday). */
@Composable
internal fun weekdayName(day: Int): String = stringResource(when (day) {
    1 -> R.string.weekday_1
    2 -> R.string.weekday_2
    3 -> R.string.weekday_3
    4 -> R.string.weekday_4
    5 -> R.string.weekday_5
    6 -> R.string.weekday_6
    else -> R.string.weekday_7
})

/** "Sunday, 6 Dec 2026". */
@Composable
internal fun dayName(date: String): String = stringResource(R.string.calendar_weekday_date, weekdayName(ClassCalendar.weekday(date)), Dates.shown(date))

/** "20:00 to 21:00", or the start alone. */
@Composable
private fun timeSpan(slot: ClassSlot): String? = when {
    slot.from.isNotEmpty() && slot.to.isNotEmpty() -> stringResource(R.string.class_time_span, slot.from, slot.to)
    else -> slot.from.ifEmpty { null }
}

/** "Sunday, 20:00 to 21:00, Arabic grammar, Online". */
@Composable
internal fun slotWords(slot: ClassSlot): String = (listOf(weekdayName(slot.day)) + whereWords(slot)).joinToString(", ")

/** "20:00 to 21:00", what is taught, and "Online" or the place. */
@Composable
private fun whereWords(slot: ClassSlot): List<String> = listOfNotNull(timeSpan(slot), slot.subject.ifBlank { null },
    if (slot.online) stringResource(R.string.class_slot_online) else slot.place.ifBlank { null })

/** A meeting in words: the class (when several are listed), its time, what is taught, where; a moved or extra one says so. */
@Composable
internal fun meetingWords(m: ClassCalendar.Meeting, showClass: Boolean, withDay: Boolean = false): String = (listOfNotNull(
    if (showClass) m.cls.name else null, if (withDay) weekdayName(m.slot.day) else null) + whereWords(m.slot) + listOfNotNull(
    when (m.change?.kind) {
        ClassChange.MOVED -> stringResource(R.string.class_change_moved_here, Dates.shown(m.change?.date.orEmpty()))
        ClassChange.EXTRA -> stringResource(R.string.class_change_extra_said)
        else -> null
    })).joinToString(", ")

/** A day changed, in words: "Arabic class batch 2: Tuesday, 8 Dec cancelled: study break". */
@Composable
internal fun changeWords(ch: ClassChange, className: String): String {
    val reason = ch.reason.ifBlank { null }
    val what = when (ch.kind) {
        ClassChange.CANCELLED -> stringResource(R.string.class_change_cancelled_said, dayName(ch.date))
        ClassChange.MOVED -> stringResource(R.string.class_change_moved_said, dayName(ch.date), dayName(ch.toDate),
            timeSpan(ClassSlot(0, ch.from, ch.to)).orEmpty())
        else -> stringResource(R.string.class_change_extra_on, dayName(ch.date), timeSpan(ClassSlot(0, ch.from, ch.to)).orEmpty())
    }
    return listOfNotNull(className.ifBlank { null }, what, reason).joinToString(": ")
}

/**
 * Each next meeting as a line ("Next: Tuesday, 8 Dec, 17:45 to 18:45, Online"; "On now until 18:45") and, when it is
 * online and has a link, "Join the class on Zoom".
 */
@Composable
internal fun nextRows(next: List<ClassCalendar.Next>, today: String, now: String, showClass: Boolean,
                      /** A student's next class opens asking to be excused from it (owner, 2026-12-05); null: said only. */
                      onAskExcuse: ((ClassCalendar.Next) -> Unit)? = null,
                      /** Opens the class (owner, 2026-12-05: from the list and the calendar, one connected picture). */
                      onOpen: ((ClassCalendar.Next) -> Unit)? = null): List<ClassicRow> {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    return buildList {
        next.forEach { n ->
            val m = n.meeting
            // A meeting over is never the next one, so one begun today is on now.
            val onNow = n.date == today && m.slot.from.isNotEmpty() && m.slot.from <= now
            val whenSaid = if (onNow) stringResource(R.string.class_on_now_until, m.slot.to.ifBlank { m.slot.from })
                else stringResource(R.string.class_next_on, if (n.date == today) stringResource(R.string.calendar_today) else dayName(n.date))
            val said = listOfNotNull(if (showClass) m.cls.name else null, whenSaid, meetingWords(m, showClass = false)).joinToString(", ")
            if (onAskExcuse != null && !onNow) add(ClassicRow.Item("next-${m.cls.id}", said, stringResource(R.string.class_next_ask_excuse),
                stringResource(R.string.class_excuse_ask)) { onAskExcuse(n) })
            else if (onOpen != null) add(ClassicRow.Item("next-${m.cls.id}", said, null, stringResource(R.string.class_open_class)) { onOpen(n) })
            else add(ClassicRow.Line("next-${m.cls.id}", said, tone = if (onNow) ClassicRow.GOOD else ClassicRow.PLAIN))
            m.joinLink?.let { url ->
                add(ClassicRow.Action("join-${m.cls.id}", if (showClass) stringResource(R.string.class_join_named, m.cls.name, mv.mns.ngo.data.Minutes.serviceOf(url))
                    else stringResource(R.string.class_join, mv.mns.ngo.data.Minutes.serviceOf(url)), if (onNow) ClassicRow.FILLED else ClassicRow.OUTLINED) {
                    runCatching { uriHandler.openUri(url) }
                })
            }
        }
    }
}

/** Today's date and the time now ("17:50"), updated each minute while shown, so "on now" comes and goes by itself. */
@Composable
internal fun rememberClock(): Pair<String, String> {
    fun read() = Conditions.today() to java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date())
    var clock by remember { mutableStateOf(read()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L - System.currentTimeMillis() % 60_000L)
            clock = read()
        }
    }
    return clock
}

/** The academic calendar, live (empty until read, or when it cannot be). */
@Composable
internal fun rememberEntries(orgId: String, calendar: CalendarSource = CalendarSource()): List<CalendarEntry> {
    var entries by remember(orgId) { mutableStateOf<List<CalendarEntry>>(emptyList()) }
    LaunchedEffect(orgId) { calendar.watch(orgId).collect { a -> a.getOrNull()?.let { entries = it } } }
    return entries
}

/** Each class's days changed, live, by class id. */
@Composable
internal fun rememberChanges(orgId: String, classes: List<SchoolClass>, source: ClassesSource): Map<String, List<ClassChange>> {
    var changes by remember(orgId) { mutableStateOf<Map<String, List<ClassChange>>>(emptyMap()) }
    classes.forEach { c ->
        key(c.id) {
            LaunchedEffect(c.id) { source.watchChanges(orgId, c.id).collect { a -> a.getOrNull()?.let { changes = changes + (c.id to it) } } }
        }
    }
    return changes
}

/** A class's week ("Sunday, 20:00 to 21:00; Tuesday, 20:00 to 21:00"), with anything more said about it; null without either. */
@Composable
internal fun timetableWords(c: SchoolClass): String? =
    (ClassSlot.sorted(c.slots).map { slotWords(it) } + listOfNotNull(c.schedule.ifBlank { null })).joinToString("; ").ifBlank { null }

/**
 * What a class's timetable comes to (owner, 2026-12-05: class managers plan the year from it): a week; each month and
 * the whole time from its first to its last day, after the academic calendar's breaks and its days changed; and how
 * that stands against the least classes and hours. Empty without times.
 */
@Composable
internal fun plannedLines(c: SchoolClass, entries: List<CalendarEntry>, changes: List<ClassChange>): List<String> {
    val slots = c.slots.filter { it.from.isNotEmpty() }
    if (slots.isEmpty()) return emptyList()
    // "1 hour", "1.5 hours", "2 hours" (reviewer, 2026-12-21: "1 hours" was said).
    @Composable fun hours(minutes: Int): String = hoursSaid(Math.round(minutes / 6.0) / 10.0)
    val weekMinutes = slots.sumOf { ClassCalendar.minutes(it) ?: 0 }
    val lines = mutableListOf(pluralStringResource(R.plurals.class_planned_week_h, slots.size, slots.size, hours(weekMinutes)))
    if (c.startsOn.isEmpty() || c.endsOn.isEmpty() || c.endsOn < c.startsOn) {
        lines += stringResource(R.string.class_planned_no_dates)
        return lines
    }
    val whole = ClassCalendar.planned(c, c.startsOn, c.endsOn, entries, changes)
    lines += pluralStringResource(R.plurals.class_planned_whole_h, whole.count, Dates.shown(c.startsOn), Dates.shown(c.endsOn), whole.count, hours(whole.minutes))
    // Each month (up to a year), from its first day in the class's time to its last.
    var month = c.startsOn.take(7)
    var shown = 0
    while (month <= c.endsOn.take(7) && shown < 12) {
        val from = maxOf("$month-01", c.startsOn)
        val next = ClassCalendar.plusDays("$month-28", 4).take(7)
        val to = minOf(ClassCalendar.plusDays("$next-01", -1), c.endsOn)
        val p = ClassCalendar.planned(c, from, to, entries, changes)
        lines += pluralStringResource(R.plurals.class_planned_month_h, p.count, monthName(month), p.count, hours(p.minutes))
        month = next; shown++
    }
    if (c.leastClasses > 0 && whole.count < c.leastClasses) lines += stringResource(R.string.class_planned_short_classes, c.leastClasses - whole.count, c.leastClasses)
    if (c.leastHours > 0 && whole.minutes < c.leastHours * 60) lines += stringResource(R.string.class_planned_short_h, hours(c.leastHours * 60 - whole.minutes), hoursSaid(c.leastHours.toDouble()))
    return lines
}

/** "November 2026". */
private fun monthName(month: String): String = runCatching {
    java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()).format(java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT).parse(month)!!)
}.getOrDefault(month)

/** "Today", or the day (to the last day, for several). */
@Composable
private fun whenWords(from: String, until: String, today: String): String = when {
    until == CalendarEntry.OPEN_END && from <= today -> stringResource(R.string.calendar_now_open)
    until == CalendarEntry.OPEN_END -> stringResource(R.string.calendar_from_open, dayName(from))
    from <= today && until >= today && until != from -> stringResource(R.string.calendar_until, Dates.shown(until))
    from == today -> stringResource(R.string.calendar_today)
    until != from -> stringResource(R.string.calendar_from_to, dayName(from), dayName(until))
    else -> dayName(from)
}

/** "National Day. No classes", for some classes "Exams: Arabic batch 1, Hifz batch 2". */
@Composable
private fun entryWords(e: CalendarEntry, classes: List<SchoolClass>): String = listOfNotNull(
    e.title, stringResource(kindName(e.kind)).takeIf { e.kind != CalendarEntry.EVENT },
    e.classes.mapNotNull { id -> classes.firstOrNull { it.id == id }?.name }.joinToString(", ").ifBlank { null }
).joinToString(". ")

/** What is coming up, in words: "Class test 2, Arabic batch 1", "Due: Homework 3, Arabic batch 1". */
@Composable
private fun happeningWords(h: ClassCalendar.Happening, entry: CalendarEntry?, classes: List<SchoolClass>): String {
    if (entry != null) return entryWords(entry, classes)
    val className = h.cls?.name.orEmpty()
    h.change?.let { return changeWords(it, className) }
    return when (h.kind) {
        ClassCalendar.TEST -> stringResource(R.string.calendar_test, h.title, className)
        ClassCalendar.DUE -> stringResource(R.string.calendar_due, h.title, className)
        ClassCalendar.CLASS_STARTS -> stringResource(R.string.calendar_class_starts, className)
        ClassCalendar.CLASS_ENDS -> stringResource(R.string.calendar_class_ends, className)
        ClassCalendar.TERM_STARTS -> stringResource(R.string.calendar_term_starts, h.title, className)
        else -> stringResource(R.string.calendar_term_ends, h.title, className)
    }
}

private fun kindName(kind: String): Int = when (kind) {
    CalendarEntry.TERM -> R.string.calendar_kind_term
    CalendarEntry.NO_CLASSES -> R.string.calendar_kind_no_classes
    CalendarEntry.EXAMS -> R.string.calendar_kind_exams
    else -> R.string.calendar_kind_event
}

/**
 * On Home, for a class's teachers and those who look after it (owner, 2026-12-05: "when they open the app, they cannot
 * see it from the home"): each class with students waiting for an answer to be excused, opening its requests. Home's
 * rows (Home is Android's own list, so TalkBack scrolls it as every long screen); none while nothing waits.
 */
@Composable
fun excusesWaitingRows(orgId: String, actor: Actor, manages: Boolean, onOpen: (String) -> Unit,
                       source: ClassesSource = ClassesSource()): List<ClassicRow> {
    var classes by remember(orgId) { mutableStateOf<List<SchoolClass>>(emptyList()) }
    LaunchedEffect(orgId, actor.email, manages) {
        (if (manages) source.watchAll(orgId) else source.watchTeachOrLearn(orgId, actor.email)).collect { a ->
            a.getOrNull()?.let { list -> classes = list.filter { !it.finished && (manages || actor.email in it.teacherEmails || actor.email in it.keepers) } }
        }
    }
    var waiting by remember(orgId) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    classes.forEach { c ->
        key(c.id) {
            LaunchedEffect(c.id) {
                source.watchExcuses(orgId, c.id).collect { a -> a.getOrNull()?.let { l -> waiting = waiting + (c.id to l.count { it.answerable(manages || actor.email in c.keepers) }) } }
            }
        }
    }
    val shown = classes.filter { (waiting[it.id] ?: 0) > 0 }
    if (shown.isEmpty()) return emptyList()
    val open = stringResource(R.string.org_open)
    // Under Home's "Needs you today", with what else waits (owner, 2026-12-28): each line says what it is.
    val lines = shown.map { c -> val n = waiting[c.id] ?: 0; c to pluralStringResource(R.plurals.class_excuses_home_line, n, c.name, n) }
    return lines.map { (c, line) -> ClassicRow.Item("excuses-${c.id}", line, clickLabel = open, icon = R.drawable.ic_tool_classes) { onOpen(c.id) } }
}

/**
 * On Home (owner, 2026-12-06: a reminder to start the next term): each class this person runs (Manage classes, or as
 * its teacher or one who looks after it, never one they learn in) whose last term has ended with no next term begun,
 * so its timetable shows no classes. Opening one opens the class, where the next term is started.
 */
@Composable
fun termsToStartRows(orgId: String, actor: Actor, manages: Boolean, onOpen: (String) -> Unit, source: ClassesSource = ClassesSource()): List<ClassicRow> {
    var classes by remember(orgId) { mutableStateOf<List<SchoolClass>>(emptyList()) }
    LaunchedEffect(orgId, actor.email, manages) {
        (if (manages) source.watchAll(orgId) else source.watchTeachOrLearn(orgId, actor.email)).collect { a -> a.getOrNull()?.let { classes = it } }
    }
    val (today, _) = rememberClock()
    val due = ClassCalendar.termsToStart(classes, actor.email, manages, today)
    if (due.isEmpty()) return emptyList()
    val open = stringResource(R.string.org_open)
    return due.map { c -> ClassicRow.Item("term-${c.id}", stringResource(R.string.class_terms_home_line, c.name,
        mv.mns.ngo.ui.Dates.shown(c.terms.last().to)), clickLabel = open, icon = R.drawable.ic_tool_classes) { onOpen(c.id) } }
}

/**
 * On Home, at the top (owner, 2026-12-03): each class of one's own (taught or learnt in) on now, by its timetable or the
 * day as changed: until when, and "Join the class" when it is online with a link, else where it is held. It comes and
 * goes by itself with the time. Also keeps the phone's class reminders up to date, so it is always drawn on Home.
 */
@Composable
fun classesOnNowRows(orgId: String, orgName: String, actor: Actor, source: ClassesSource = ClassesSource(),
                     /** Opens the class (its marking for a teacher); Home gives it, with its own "On now" heading. */
                     onOpen: ((String) -> Unit)? = null): List<ClassicRow> {
    val context = androidx.compose.ui.platform.LocalContext.current
    var classes by remember(orgId) { mutableStateOf<List<SchoolClass>?>(null) }
    LaunchedEffect(orgId, actor.email) { source.watchTeachOrLearn(orgId, actor.email).collect { a -> a.getOrNull()?.let { classes = it } } }
    val mine = classes ?: return emptyList()
    val changes = rememberChanges(orgId, mine, source)
    val entries = rememberEntries(orgId)
    val (today, now) = rememberClock()
    // The phone keeps its coming classes, so their reminders come on time even without internet (owner, 2026-12-03).
    val meets = remember(mine, entries, changes, today) { ReminderPlan.meets(orgId, orgName, today, mv.mns.ngo.ClassReminders.DAYS, mine, entries, changes) }
    LaunchedEffect(meets) { mv.mns.ngo.ClassReminders.update(context, orgId, meets) }
    val on = if (mine.isEmpty()) emptyList() else ClassCalendar.onNow(today, now, mine, entries, changes)
    if (on.isEmpty()) return emptyList()
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val heading = stringResource(R.string.class_on_now_heading)
    val shown = on.map { m ->
        Triple(m, listOfNotNull(stringResource(R.string.class_on_now_until, m.slot.to.ifBlank { "?" }), meetingWords(m, showClass = false)).joinToString(", "),
            m.joinLink?.let { stringResource(R.string.class_join, mv.mns.ngo.data.Minutes.serviceOf(it)) })
    }
    val openLabel = stringResource(R.string.org_open)
    return buildList {
        if (onOpen == null) add(ClassicRow.Heading("h-on-now", heading))
        shown.forEach { (m, detail, join) ->
            add(ClassicRow.Item("on-${m.cls.id}", m.cls.name, detail, openLabel.takeIf { onOpen != null }, R.drawable.ic_tool_classes,
                onClick = onOpen?.let { go -> { go(m.cls.id) } }))
            val url = m.joinLink
            if (join != null && url != null) add(ClassicRow.Action("join-${m.cls.id}", join, ClassicRow.FILLED) { runCatching { uriHandler.openUri(url) } })
        }
    }
}

/** Who a calendar entry is for: everyone, or only some classes. */
private const val FOR_EVERYONE = "everyone"
private const val FOR_SOME = "some"

/** A number of hours in words: "1 hour", "1.5 hours". */
@Composable
internal fun hoursSaid(hours: Double): String =
    pluralStringResource(R.plurals.class_hours, if (hours == 1.0) 1 else 2, mv.mns.ngo.data.ClassResults.mark(hours))
