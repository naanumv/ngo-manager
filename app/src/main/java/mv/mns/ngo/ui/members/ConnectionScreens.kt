package mv.mns.ngo.ui.members

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Connection
import mv.mns.ngo.data.ConnectionMatch
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.spoken

/** How a connection went, in words: "Connected. Last checked 2026-12-02 10:05. 2 new." */
@Composable
internal fun connectionStatus(c: Connection): String = listOfNotNull(
    stringResource(when {
        !c.keySet -> R.string.connection_state_no_key
        c.state == "ok" -> R.string.connection_state_ok
        c.state == "refused" -> R.string.connection_state_refused
        c.state == "not_found" -> R.string.connection_state_not_found
        c.state == "unreachable" -> R.string.connection_state_unreachable
        c.state == "shape" -> R.string.connection_state_shape
        c.state == "" -> R.string.connection_state_waiting
        else -> R.string.connection_state_failed
    }),
    c.checkedAt.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.connection_checked_at, it.replace('T', ' ').removeSuffix("Z").take(16)) },
    if (c.state == "ok") androidx.compose.ui.res.pluralStringResource(R.plurals.connection_added, c.added, c.added) else null,
    if (!c.on) stringResource(R.string.connection_off) else null
).joinToString(" ")

/**
 * A connection set up (those who manage the organisation): where to ask, how the source wants its key, and the key
 * itself, typed here once and sent to the helper server, never shown again. Where things are in the source's reply
 * starts as usual and can be changed for a source shaped otherwise.
 */
@Composable
internal fun ConnectionPage(existing: Connection?, newId: String, busy: Boolean, notice: Notice?,
                            onSave: (Connection, String) -> Unit, onCheck: (Connection) -> Unit, onRemove: (Connection) -> Unit,
                            onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(existing?.url.orEmpty()) }
    var query by rememberSaveable { mutableStateOf(existing?.query.orEmpty().entries.joinToString("\n") { "${it.key}=${it.value}" }) }
    var keyIn by rememberSaveable { mutableStateOf(existing?.keyIn ?: Connection.KEY_BEARER) }
    var keyName by rememberSaveable { mutableStateOf(existing?.keyName.orEmpty()) }
    var key by rememberSaveable { mutableStateOf("") }
    var on by rememberSaveable { mutableStateOf(existing?.on ?: true) }
    var paths by rememberSaveable { mutableStateOf((Connection.USUAL_PATHS + existing?.paths.orEmpty()).entries.joinToString("\n") { "${it.key}=${it.value}" }) }
    var showPaths by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    fun pairs(text: String) = text.lines().mapNotNull { line -> line.split('=', limit = 2).takeIf { it.size == 2 }
        ?.let { (k, v) -> k.trim().takeIf { it.isNotEmpty() }?.let { it to v.trim() } } }.toMap()
    val urlProblem = if (!url.trim().startsWith("https://")) R.string.connection_problem_address else null
    val nameProblem = if (name.isBlank()) R.string.connection_problem_name else null
    val keyProblem = if (existing?.keySet != true && key.isBlank()) R.string.connection_problem_key else null
    BackHandler(enabled = !busy, onBack = onBack)
    Page(top = { Heading(existing?.name ?: stringResource(R.string.connection_add)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        if (existing != null) StatusText(connectionStatus(existing), isError = existing.state.isNotEmpty() && existing.state != "ok",
            Modifier.padding(horizontal = 4.dp), live = false)
        Text(stringResource(R.string.connection_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.connection_name), kind = InputKind.Words, enabled = !busy,
                    help = stringResource(R.string.connection_name_help), error = if (checked) nameProblem?.let { stringResource(it) } else null)
                TextInput(url, { url = it }, stringResource(R.string.connection_address), kind = InputKind.Link, enabled = !busy,
                    help = stringResource(R.string.connection_address_help), error = if (checked) urlProblem?.let { stringResource(it) } else null)
                TextInput(query, { query = it }, stringResource(R.string.connection_query), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.connection_query_help))
                DropDownChoice(stringResource(R.string.connection_key_in), listOf(
                    Connection.KEY_BEARER to stringResource(R.string.connection_key_bearer),
                    Connection.KEY_HEADER to stringResource(R.string.connection_key_header),
                    Connection.KEY_QUERY to stringResource(R.string.connection_key_query)), keyIn, !busy) { keyIn = it }
                if (keyIn != Connection.KEY_BEARER) TextInput(keyName, { keyName = it }, stringResource(
                    if (keyIn == Connection.KEY_HEADER) R.string.connection_key_header_name else R.string.connection_key_query_name), enabled = !busy)
                TextInput(key, { key = it }, stringResource(if (existing?.keySet == true) R.string.connection_key_replace else R.string.connection_key),
                    kind = InputKind.Password, enabled = !busy, help = stringResource(R.string.connection_key_help),
                    error = if (checked) keyProblem?.let { stringResource(it) } else null)
            }
            CheckRow(stringResource(R.string.connection_on), stringResource(R.string.connection_on_help), on, !busy) { on = it }
        }
        OutlinedButton(onClick = { showPaths = !showPaths }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (showPaths) R.string.connection_paths_hide else R.string.connection_paths_show))
        }
        if (showPaths) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(paths, { paths = it }, stringResource(R.string.connection_paths), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.connection_paths_help))
            }
        }
        Button(onClick = {
            checked = true
            if (nameProblem == null && urlProblem == null && keyProblem == null) {
                val base = existing ?: Connection(newId, "", "")
                onSave(base.copy(name = name.trim(), url = url.trim(), query = pairs(query), keyIn = keyIn, keyName = keyName.trim(),
                    paths = pairs(paths), on = on), key.trim())
                key = ""
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.connection_save_new else R.string.connection_save))
        }
        if (existing?.keySet == true) OutlinedButton(onClick = { onCheck(existing) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.connection_check_now)) }
        if (existing != null) {
            if (!removing) OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.connection_remove))
            } else {
                StatusText(stringResource(R.string.connection_remove_sure, existing.name), isError = true, Modifier.padding(horizontal = 4.dp))
                Button(onClick = { onRemove(existing) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.connection_remove_yes))
                }
                OutlinedButton(onClick = { removing = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.connection_back))
        }
    }
}

/**
 * Which member question each field the source sends fills (those who set up members): one choice per field, the name,
 * a question, or not used; fields not matched yet start from a guess by their name and are said first.
 */
@Composable
internal fun MatchPage(connection: Connection, form: MemberForm, busy: Boolean, notice: Notice?,
                       onSave: (Map<String, String>) -> Unit, onBack: () -> Unit) {
    var mapping by rememberSaveable(connection.id) {
        mutableStateOf(connection.fieldsSeen.associateWith { f -> connection.mapping[f] ?: ConnectionMatch.guess(f, form).orEmpty() })
    }
    val options = listOf("" to stringResource(R.string.connection_match_none), Connection.NAME to stringResource(R.string.member_name)) +
        form.inUse.map { it.id to it.shown } + listOf(Connection.NOT_USED to stringResource(R.string.connection_match_not_used))
    BackHandler(enabled = !busy, onBack = onBack)
    Page(top = { Heading(stringResource(R.string.connection_match_heading, connection.name)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Text(stringResource(if (connection.fieldsSeen.isEmpty()) R.string.connection_match_nothing_yet else R.string.connection_match_intro),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        // Not matched yet first, then those matched, each in the order the source sent them.
        val fields = connection.fieldsSeen.sortedBy { if (connection.mapping[it] == null) 0 else 1 }
        if (fields.isNotEmpty()) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                fields.forEach { f ->
                    DropDownChoice(f, options, mapping[f].orEmpty(), !busy) { mapping = mapping + (f to it) }
                }
            }
        }
        if (fields.isNotEmpty()) Button(onClick = { onSave(mapping.filterValues { it.isNotEmpty() }) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.connection_match_save)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.connection_back))
        }
    }
}
