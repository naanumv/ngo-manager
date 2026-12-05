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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.ClassCalendar
import mv.mns.ngo.data.ClassJoins
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.spoken

/**
 * Joining this class into another from a day (owner, 2026-12-03: the Hifz batches, divided for numbers, combined again
 * when few came): which class, from which day, and what it does, said before anything changes. Those who manage classes
 * do it; the history of both stays.
 */
@Composable
internal fun JoinPage(orgId: String, c: SchoolClass, others: List<SchoolClass>, busy: Boolean, notice: Notice?, source: ClassesSource,
                      onJoin: (into: SchoolClass, on: String) -> Unit, onBack: () -> Unit) {
    val choices = others.filter { it.id != c.id && !it.finished && it.joinedInto == null }
    var target by rememberSaveable(c.id) { mutableStateOf(choices.singleOrNull()?.id) }
    var on by rememberSaveable(c.id) { mutableStateOf(Conditions.today()) }
    var asking by rememberSaveable(c.id) { mutableStateOf(false) }
    // The class joined into, with its students (to say who is there already).
    var roster by remember(target) { mutableStateOf<List<ClassPerson>?>(null) }
    LaunchedEffect(target) { target?.let { id -> source.watchRoster(orgId, id).collect { a -> a.getOrNull()?.let { roster = it } } } }
    val into = choices.firstOrNull { it.id == target }?.let { t -> roster?.let { t.copy(students = it) } }
    val preview = into?.let { ClassJoins.combine(it, c, on).first }
    BackHandler(enabled = !busy, onBack = onBack)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    // The class this is opened from is the one that ends (owner, 2026-12-05: nearly joined the wrong way round): said
    // in the heading, and both named on the button.
    Page(top = { ClassHeading(stringResource(R.string.class_join_heading, c.name)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Text(stringResource(R.string.class_join_into_help, c.name), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        if (choices.isEmpty()) StatusText(stringResource(R.string.class_join_into_none), isError = false, paragraph)
        else Section {
            Column(Modifier.padding(16.dp)) {
                DropDownChoice(stringResource(R.string.class_join_into_which), choices.map { it.id to it.name }, target, !busy) { target = it }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.class_join_into_from), on, enabled = !busy) { picked -> picked?.let { on = it } }
        }
        if (into != null && preview != null) {
            val coming = preview.students.size - into.students.size
            val there = c.students.count { it.leftOn.isEmpty() || it.leftOn >= on } - coming
            Text(stringResource(R.string.class_join_into_said, c.name, into.name, Dates.shown(on), coming, there),
                style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            Text(stringResource(R.string.class_join_ends, c.name, Dates.shown(ClassCalendar.plusDays(on, -1)), into.name),
                style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        } else if (target != null) StatusText(stringResource(R.string.working), isError = false, paragraph)
        Button(onClick = { asking = true }, enabled = !busy && into != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(into?.let { stringResource(R.string.class_join_button, c.name, it.name) } ?: stringResource(R.string.class_join_into))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
    if (asking && into != null) ConfirmDialog(
        title = stringResource(R.string.class_join_into_ask, c.name, into.name), body = stringResource(R.string.class_join_into_ask_body, Dates.shown(on)),
        yes = stringResource(R.string.class_join_into), no = stringResource(R.string.cancel),
        onYes = { asking = false; onJoin(into, on) }, onDismiss = { asking = false })
}
