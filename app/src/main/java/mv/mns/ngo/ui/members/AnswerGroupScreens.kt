package mv.mns.ngo.ui.members

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AnswerGroup
import mv.mns.ngo.data.MemberFilter
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * Keeping a filter as a group that fills itself from answers (owner, 2026-12-02): the filter in words, and a name.
 * The same name again over the same group changes that group's rule.
 */
@Composable
fun KeepAnswerGroupScreen(baseName: String, rule: String, busy: Boolean, notice: Notice?, onKeep: (String) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Page(top = { Heading(stringResource(R.string.people_keep_filter)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Text(stringResource(R.string.people_keep_filter_intro, baseName, rule), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.people_by_answers_name), kind = InputKind.Words, enabled = !busy,
                    help = stringResource(R.string.people_by_answers_name_help))
            }
        }
        Button(onClick = { onKeep(name) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.people_keep_filter_button))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/**
 * One group by answers, set up directly (owner, 2026-12-02: "link the questions to the groups"): its name, whom it is
 * taken from (everyone in any group, members, or one group), and which answers bring people in; saving it, or
 * removing it (nobody's record changes: the group only shows people).
 */
@Composable
fun AnswerGroupSetupScreen(
    group: AnswerGroup,
    kept: Boolean,
    bases: List<Pair<String, String>>,
    rule: String,
    count: Int?,
    busy: Boolean,
    notice: Notice?,
    /** Where its people are shown: a group of its own (""), or a group people are also added to by hand. */
    into: List<Pair<String, String>> = emptyList(),
    /** The group it brings people into, when it does: then it is that group's rule, with no name of its own. */
    intoName: String? = null,
    onChange: (AnswerGroup) -> Unit,
    onRule: (AnswerGroup) -> Unit,
    onSave: (AnswerGroup) -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit
) {
    var removing by rememberSaveable { mutableStateOf(false) }
    val intoGroup = intoName.takeIf { group.into.isNotEmpty() }
    Page(top = { Heading(intoGroup?.let { stringResource(R.string.people_by_answers_into_heading, it) } ?: group.name.ifBlank { stringResource(R.string.people_by_answers_add) }) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Text(intoGroup?.let { stringResource(R.string.people_by_answers_into_intro, it) } ?: stringResource(R.string.people_by_answers_intro),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (intoGroup == null) TextInput(group.name, { onChange(group.copy(name = it)) }, stringResource(R.string.people_by_answers_name), kind = InputKind.Words,
                    enabled = !busy, help = stringResource(R.string.people_by_answers_name_help))
                // Another circle asks other questions: its answers are chosen again.
                DropDownChoice(stringResource(R.string.people_by_answers_from), bases, group.base, !busy) { base ->
                    if (base != group.base) onChange(group.copy(base = base, filter = MemberFilter()))
                }
                if (into.size > 1) DropDownChoice(stringResource(R.string.people_by_answers_into), into, group.into, !busy) { onChange(group.copy(into = it)) }
            }
        }
        OutlinedButton(onClick = { onRule(group) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (group.filter.conditions.isEmpty()) stringResource(R.string.people_by_answers_choose_rule)
                 else stringResource(R.string.people_by_answers_rule_now, rule))
        }
        if (count != null) Text(pluralStringResource(R.plurals.people_by_answers_now, count, count), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp))
        Button(onClick = { onSave(group) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.access_save_button))
        }
        if (kept) OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (intoGroup != null) R.string.people_by_answers_remove_rule else R.string.people_by_answers_remove))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.roles_back))
        }
    }
    if (removing) ConfirmDialog(
        title = stringResource(R.string.people_by_answers_remove_title, intoGroup?.let { stringResource(R.string.people_by_answers_into_heading, it) } ?: group.name),
        body = stringResource(R.string.people_by_answers_remove_body),
        yes = stringResource(R.string.people_by_answers_remove),
        no = stringResource(R.string.cancel),
        onYes = { removing = false; onRemove() },
        onDismiss = { removing = false })
}
