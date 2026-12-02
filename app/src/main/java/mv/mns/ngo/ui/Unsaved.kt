package mv.mns.ngo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R

/**
 * Asked when leaving a set-up with changes not saved (owner, 2026-12-02: a committee's positions and a class were
 * set up, then lost by going back before Save). Save them, leave without them, or stay; the phone's back stays.
 */
@Composable
fun UnsavedChangesPage(what: String, busy: Boolean, notice: Notice?, heading: @Composable (String) -> Unit,
                       onSave: () -> Unit, onLeave: () -> Unit, onStay: () -> Unit) {
    BackHandler(enabled = !busy, onBack = onStay)
    val title = stringResource(R.string.unsaved_heading)
    ClassicPage(top = { heading(title) }, rows = listOfNotNull(
        notice?.let { ClassicRow.Line("notice", it.spoken(), it.isError, live = true) },
        ClassicRow.Line("said", stringResource(R.string.unsaved_said, what), live = true),
        ClassicRow.Action("save", stringResource(R.string.unsaved_save), ClassicRow.FILLED, enabled = !busy, onClick = onSave),
        ClassicRow.Action("leave", stringResource(R.string.unsaved_leave), ClassicRow.DANGER, enabled = !busy, onClick = onLeave),
        ClassicRow.Action("stay", stringResource(R.string.unsaved_stay), enabled = !busy, onClick = onStay)
    ))
}
