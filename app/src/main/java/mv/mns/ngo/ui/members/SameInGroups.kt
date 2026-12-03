package mv.mns.ngo.ui.members

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import mv.mns.ngo.R
import mv.mns.ngo.data.GroupMatch
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle

/**
 * Before a member is added (owner, 2026-12-03): people already in other groups who may be them. Shown over the
 * member form, so nothing typed there is lost. Choosing one adds the member and opens the two side by side, each to
 * open and check before joining; "a different person" adds them as they are; Back returns to the form.
 */
@Composable
fun SameInGroupsDialog(name: String, matches: List<GroupMatch>, busy: Boolean, onCheck: (GroupMatch) -> Unit, onDifferent: () -> Unit, onBack: () -> Unit) {
    Dialog(onDismissRequest = { if (!busy) onBack() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Page(top = { Heading(stringResource(R.string.same_in_groups_heading)) }) {
                Text(stringResource(R.string.same_in_groups_intro, name.trim()), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 4.dp))
                SectionTitle(stringResource(R.string.same_in_groups_who))
                Section {
                    matches.forEach { m ->
                        val why = m.question?.let { stringResource(R.string.same_in_groups_same_answer, it) } ?: stringResource(R.string.same_in_groups_name)
                        OutlinedButton(onClick = { onCheck(m) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(8.dp)) {
                            Text(stringResource(R.string.same_in_groups_match, m.name, m.groups.joinToString(", "), why))
                        }
                    }
                }
                Button(onClick = onDifferent, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.same_in_groups_different, name.trim()))
                }
                OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.same_in_groups_back))
                }
            }
        }
    }
}
