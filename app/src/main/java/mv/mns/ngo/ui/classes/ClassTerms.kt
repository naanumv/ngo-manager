package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassTerm
import mv.mns.ngo.data.ClassTerms
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * A class's terms (owner, 2026-12-03: classes that go on year after year, or in two or three semesters; a course
 * that ends has none): the list, the one counted now said; each changed on its own page; the next one begun with its
 * name and dates, the plan carried over, and each student ticked as going on (those not ticked leave the day before it
 * begins, their history kept). Set up by those who look after the class.
 */
@Composable
internal fun TermsArea(c: SchoolClass, now: ClassTerm?, busy: Boolean, notice: Notice?,
                       onSave: (List<ClassTerm>, List<ClassPerson>?) -> Unit, onBack: () -> Unit,
                       /** The academic calendar's terms this class can take ([ClassTerms.fromCalendar]). */
                       fromCalendar: List<ClassTerm> = emptyList()) {
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    val done = { b: String? -> backFrom = b; open = null }
    // The next term taken from the calendar: its name and days filled in; who goes on is still asked.
    val calendarNext = fromCalendar.firstOrNull { "cal:" + it.id == open }
    when {
        open == NEXT || calendarNext != null -> {
            val key = open
            NextTermPage(c, busy, notice, start = calendarNext, onSave = { terms, students -> onSave(terms, students); done(key) }, onBack = { done(key) })
            return
        }
    }
    when (open) {
        null -> Unit
        else -> {
            val term = c.terms.firstOrNull { it.id == open }
            // Removed meanwhile (by someone else): back to the list.
            if (term == null && open != FIRST) { androidx.compose.runtime.LaunchedEffect(Unit) { done(null) }; return }
            TermPage(c, term, busy, notice, onSave = { t ->
                onSave(if (term == null) listOf(t) else c.terms.map { if (it.id == t.id) t else it }.sortedBy { it.from }, null); done(t.id)
            }, onRemove = if (term != null && c.terms.size > 1) ({ onSave(c.terms.filter { it.id != term.id }, null); done(null) }) else null,
                onBack = { done(open) })
            return
        }
    }
    BackHandler(enabled = !busy, onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(if (c.terms.isEmpty()) R.string.class_terms_none else R.string.class_terms_intro)))
        // The academic calendar's terms (owner, 2026-12-06): the first taken as it is; a later one begun as the next term.
        fromCalendar.forEach { t ->
            val dates = datesWords(t).orEmpty()
            if (c.terms.isEmpty()) add(ClassicRow.Action("cal:" + t.id, stringResource(R.string.class_terms_take_calendar, t.name, dates), ClassicRow.FILLED,
                enabled = !busy) { onSave(listOf(t.copy(id = ClassTerm.newId())), null) })
            else add(ClassicRow.Action("cal:" + t.id, stringResource(R.string.class_terms_start_calendar, t.name, dates), ClassicRow.FILLED,
                enabled = !busy) { open = "cal:" + t.id })
        }
        if (c.terms.isEmpty()) add(ClassicRow.Action(FIRST, stringResource(R.string.class_terms_first), ClassicRow.FILLED, enabled = !busy) { open = FIRST })
        c.terms.reversed().forEach { t ->
            add(ClassicRow.Item(t.id, t.name, listOfNotNull(datesWords(t), if (t.id == now?.id) stringResource(R.string.class_term_counted_now) else null)
                .joinToString(". "), openWord) { open = t.id })
        }
        if (c.terms.isNotEmpty()) add(ClassicRow.Action(NEXT, stringResource(R.string.class_terms_next), ClassicRow.FILLED, enabled = !busy) { open = NEXT })
        add(ClassicRow.Action("back", stringResource(R.string.class_back), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_terms_heading, c.name)) }, rows = rows, focusId = backFrom)
}

@Composable
private fun datesWords(t: ClassTerm): String? = when {
    t.from.isNotEmpty() && t.to.isNotEmpty() -> stringResource(R.string.class_term_dates, Dates.shown(t.from), Dates.shown(t.to))
    t.from.isNotEmpty() -> stringResource(R.string.class_term_from, Dates.shown(t.from))
    else -> null
}

/** One term: its name and days; removed only when another is left (its sessions and work stay with the class). */
@Composable
private fun TermPage(c: SchoolClass, term: ClassTerm?, busy: Boolean, notice: Notice?, onSave: (ClassTerm) -> Unit, onRemove: (() -> Unit)?,
                     onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(term?.name ?: c.startsOn.take(4)) }
    var from by rememberSaveable { mutableStateOf(term?.from ?: c.startsOn) }
    var to by rememberSaveable { mutableStateOf(term?.to ?: "") }
    var checked by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onBack)
    val problem = termProblem(name, from, to)
    Page(top = { ClassHeading(term?.name?.ifBlank { null } ?: stringResource(R.string.class_terms_first)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        if (term == null) Text(stringResource(R.string.class_terms_first_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        TermFields(name, from, to, !busy, { name = it }, { from = it }, { to = it })
        if (checked && problem != null) StatusText(stringResource(problem), isError = true, Modifier.padding(horizontal = 4.dp))
        Button(onClick = { checked = true; if (problem == null) onSave((term ?: ClassTerm(ClassTerm.newId(), "", "", "")).copy(name = name.trim(), from = from, to = to)) },
            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.access_save_button)) }
        if (onRemove != null) OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_term_remove))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
    if (removing && onRemove != null) ConfirmDialog(
        title = stringResource(R.string.class_term_remove_title, term?.name.orEmpty()),
        body = stringResource(R.string.class_term_remove_body),
        yes = stringResource(R.string.class_term_remove), no = stringResource(R.string.cancel),
        onYes = { removing = false; onRemove() }, onDismiss = { removing = false })
}

/**
 * The next term begun: its name and days; the plan carried over (changed later under "How it is assessed" while it is
 * shown); each student ticked as going on. Those not ticked leave the day before it begins, kept in the class's history.
 */
@Composable
private fun NextTermPage(c: SchoolClass, busy: Boolean, notice: Notice?, onSave: (List<ClassTerm>, List<ClassPerson>) -> Unit, onBack: () -> Unit,
                         /** Taken from the academic calendar: its name and days filled in. */
                         start: ClassTerm? = null) {
    val last = c.terms.lastOrNull()
    var name by rememberSaveable { mutableStateOf(start?.name.orEmpty()) }
    var from by rememberSaveable { mutableStateOf(start?.from ?: Conditions.today()) }
    var to by rememberSaveable { mutableStateOf(start?.to.orEmpty()) }
    val stillIn = c.students.filter { it.leftOn.isEmpty() }
    var goingOn by remember { mutableStateOf(stillIn.map { it.key }.toSet()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onBack)
    val problem = termProblem(name, from, to) ?: if (last != null && last.from.isNotEmpty() && from <= last.from) R.string.class_term_error_after else null
    Page(top = { ClassHeading(stringResource(R.string.class_terms_next)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Text(stringResource(R.string.class_terms_next_help, last?.name.orEmpty()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        TermFields(name, from, to, !busy, { name = it }, { from = it }, { to = it })
        if (stillIn.isNotEmpty()) {
            SectionTitle(stringResource(R.string.class_terms_going_on))
            Section {
                stillIn.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(p.name, null, p.key in goingOn, !busy) { on -> goingOn = if (on) goingOn + p.key else goingOn - p.key }
                }
            }
        }
        if (checked && problem != null) StatusText(stringResource(problem), isError = true, Modifier.padding(horizontal = 4.dp))
        Button(onClick = {
            checked = true
            if (problem == null) {
                val before = ClassTerms.dayBefore(from)
                val terms = ClassTerms.withNext(c, ClassTerm(ClassTerm.newId(), name.trim(), from, to), before)
                // Those not going on leave the day before; their attendance and marks stay with the class.
                onSave(terms, c.students.map { p -> if (p.leftOn.isEmpty() && p.key !in goingOn) p.copy(leftOn = before) else p })
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_terms_next_start)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun TermFields(name: String, from: String, to: String, enabled: Boolean, onName: (String) -> Unit, onFrom: (String) -> Unit, onTo: (String) -> Unit) {
    Section {
        Column(Modifier.padding(16.dp)) {
            TextInput(name, onName, stringResource(R.string.class_term_name), kind = InputKind.Words, enabled = enabled,
                help = stringResource(R.string.class_term_name_help))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DateChoice(stringResource(R.string.class_term_starts), from.ifEmpty { null }, enabled = enabled) { onFrom(it.orEmpty()) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DateChoice(stringResource(R.string.class_term_ends), to.ifEmpty { null }, enabled = enabled) { onTo(it.orEmpty()) }
    }
}

private fun termProblem(name: String, from: String, to: String): Int? = when {
    name.isBlank() -> R.string.class_term_error_name
    from.isEmpty() -> R.string.class_term_error_from
    to.isNotEmpty() && to < from -> R.string.class_term_error_to
    else -> null
}

private const val FIRST = "@first"
private const val NEXT = "@next"
