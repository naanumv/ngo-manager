package mv.mns.ngo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R

/**
 * Keeps a form live while it is filled in (owner, 2026-12-21: "every screen need to be live", as an edited WhatsApp
 * message changes in the open chat). A form starts from a saved record; when someone else saves that record while the
 * form is open:
 * - nothing changed here yet: their version is taken in at once, as if the form had just been opened;
 * - something changed here: [theirs] holds their version, said at once, and [takeTheirs] starts again from it. What
 *   was typed is never thrown away without the person choosing so; the save's own check stays as the last safety.
 *
 * [base] is the record the form now starts from, for the save to check that nobody changed it meanwhile.
 */
class LiveForm<T> internal constructor(first: T?, private val takeIn: (T) -> Unit) {
    var base: T? by mutableStateOf(first)
        private set
    /** Someone else's saved version, when this form has changes of its own. */
    var theirs: T? by mutableStateOf(null)
        private set

    internal fun stored(now: T?, unchangedHere: Boolean) {
        if (now == null || now == base) { theirs = null; return }
        if (unchangedHere) take(now) else theirs = now
    }

    private fun take(record: T) { takeIn(record); base = record; theirs = null }

    /** Starts the form again from their version. */
    fun takeTheirs() { theirs?.let { take(it) } }

    /** What the form says when someone else changed the record: a line said at once and the button to take theirs. */
    @Composable
    fun rows(busy: Boolean): List<ClassicRow> = if (theirs == null) emptyList() else listOf(
        ClassicRow.Line("live-theirs", stringResource(R.string.live_changed_meanwhile), error = true, live = true),
        ClassicRow.Action("live-take", stringResource(R.string.live_take_theirs), enabled = !busy) { takeTheirs() })

    /** The same for a form drawn as a page of fields. */
    @Composable
    fun Shown(busy: Boolean, modifier: Modifier = Modifier) {
        if (theirs == null) return
        Column(modifier) {
            StatusText(stringResource(R.string.live_changed_meanwhile), isError = true)
            OutlinedButton(onClick = { takeTheirs() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.live_take_theirs))
            }
        }
    }
}

/**
 * A [LiveForm] for a form that starts from [stored], the record as saved now (followed live by the page's caller).
 * [unchangedHere] says whether the person has changed nothing yet; [takeIn] puts a record's values into the form.
 */
@Composable
fun <T> rememberLiveForm(stored: T?, unchangedHere: () -> Boolean, takeIn: (T) -> Unit): LiveForm<T> {
    val form = remember { LiveForm(stored, takeIn) }
    LaunchedEffect(stored) { form.stored(stored, unchangedHere()) }
    return form
}
