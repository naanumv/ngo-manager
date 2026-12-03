package mv.mns.ngo.ui.people

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Everyone
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.members.FieldRows
import mv.mns.ngo.ui.members.Heading
import mv.mns.ngo.ui.spoken

/** One person's answers as their page shows them: the questions asked of their groups, what is kept, what is missing. */
internal data class PersonDetails(
    val form: MemberForm,
    val asked: List<FormField>,
    val values: Map<String, Any>,
    /** When they agreed to their sensitive details being kept; "" when not recorded or not seen. */
    val agreedOn: String,
    /** How many required answers are still missing. */
    val missing: Int
)

/**
 * Every question about people on one screen (owner, 2026-12-01): each says whom it is asked of, the list can be
 * shown for one group, and a new question is asked of the group shown. Members' own questions (in the members list,
 * filters and reports) are listed with them while members are shown.
 */
@Composable
internal fun QuestionsScreen(
    form: MemberForm,
    /** Members' own questions (settings/memberForm); null while loading. */
    memberForm: MemberForm?,
    /** The groups (id to name): members, then each role in use. */
    groups: List<Pair<String, String>>,
    group: String,
    busy: Boolean,
    notice: Notice?,
    focusField: String?,
    onGroup: (String) -> Unit,
    onField: (FormField?, Boolean) -> Unit,
    onMove: (FormField, Int) -> Unit,
    onMoveMember: (FormField, Int) -> Unit,
    onBack: () -> Unit
) {
    val names = groups.toMap()
    val groupName = names[group]
    Page {
        Heading(stringResource(R.string.people_questions_heading))
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, modifier = Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Text(stringResource(R.string.people_questions_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        DropDownChoice(stringResource(R.string.people_questions_for),
            listOf(Everyone.ALL to stringResource(R.string.people_questions_all)) + groups, group, !busy, onSelect = onGroup)
        // Members' own questions, while members are shown.
        if (memberForm != null && (group == Everyone.ALL || group == Everyone.MEMBERS) && memberForm.inUse.isNotEmpty()) {
            SectionTitle(stringResource(R.string.people_questions_members_own))
            FieldRows(memberForm, busy, focusField, { onField(it, true) }, onMoveMember,
                extra = { f -> stringResource(R.string.field_asked_of_said, (listOf(names[Everyone.MEMBERS]) + f.askedOf.map { names[it] }).filterNotNull().joinToString(", ")) })
        }
        // Members' own questions also asked of the group shown: the same question, opened where it is set up.
        val sharedHere = memberForm?.inUse.orEmpty().filter { group != Everyone.ALL && group != Everyone.MEMBERS && group in it.askedOf }
        if (memberForm != null && sharedHere.isNotEmpty()) {
            SectionTitle(stringResource(R.string.people_questions_members_here, groupName.orEmpty()))
            FieldRows(memberForm, busy, focusField, { onField(it, true) }, onMoveMember, only = { it in sharedHere },
                extra = { f -> stringResource(if (group in f.requiredOf) R.string.field_required_here else R.string.field_not_required_here) })
        }
        val shown = form.inUse.filter { group == Everyone.ALL || group in it.askedOf }
        SectionTitle(if (groupName != null) stringResource(R.string.people_questions_of, groupName) else stringResource(R.string.people_questions_groups))
        // The name is every person's first answer, in every group (owner, 2026-12-02: it was nowhere to be seen here).
        Text(stringResource(R.string.people_name_always), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        if (shown.isEmpty()) Text(stringResource(if (groupName != null) R.string.people_questions_none_of else R.string.people_questions_none, groupName.orEmpty()),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        else FieldRows(form, busy, focusField, { onField(it, false) }, onMove, forMembers = false,
            only = { group == Everyone.ALL || group in it.askedOf },
            extra = { f ->
                listOfNotNull(
                    stringResource(R.string.people_question_asked_of, f.askedOf.mapNotNull { names[it] }.joinToString(", ").ifEmpty { "—" }),
                    stringResource(R.string.people_question_sensitive).takeIf { f.sensitive }
                ).joinToString(" ")
            })
        Button(onClick = { onField(null, false) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (groupName != null) stringResource(R.string.people_question_add_for, groupName) else stringResource(R.string.setup_add_field))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.roles_back_to_setup))
        }
    }
}
