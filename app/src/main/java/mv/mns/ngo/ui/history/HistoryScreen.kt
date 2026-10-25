package mv.mns.ngo.ui.history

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.ui.members.reasonName
import mv.mns.ngo.data.HistoryEntry
import mv.mns.ngo.data.HistorySource
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.LazyPage
import mv.mns.ngo.ui.block
import mv.mns.ngo.ui.rowsInSection
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.readAsOne
import java.text.DateFormat

/** The activity history, as loaded from the server. */
sealed interface HistoryList {
    data object Loading : HistoryList
    data class Loaded(val list: List<HistoryEntry>) : HistoryList
    data class Problem(val message: Int) : HistoryList
}

/** Loads the history and shows it. */
@Composable
fun HistoryArea(source: HistorySource, orgId: String, onBack: () -> Unit) {
    var state by remember { mutableStateOf<HistoryList>(HistoryList.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        source.watchRecent(orgId).collect { answer ->
            state = answer.fold(
                onSuccess = { HistoryList.Loaded(it) },
                onFailure = { HistoryList.Problem(messageForDatabaseError(it)) }
            )
        }
    }
    BackHandler(onBack = onBack)
    HistoryScreen(state, onReload = { state = HistoryList.Loading; reload++ }, onBack = onBack)
}

/**
 * Every change made in the app, newest first, each as one plain sentence with its date and time:
 * "20 Oct 2026, 10:05. bvism2010@gmail.com gave access to naanu@gmail.com."
 */
@Composable
fun HistoryScreen(state: HistoryList, onReload: () -> Unit, onBack: () -> Unit) {
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    // A long list: only the entries near the screen are built (LazyPage), so scrolling stays quick.
    LazyPage {
        block {
            Text(
                stringResource(R.string.history_heading),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
            )
        }
        block {
            Text(
                stringResource(R.string.history_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        when (state) {
            HistoryList.Loading -> block { StatusText(stringResource(R.string.working), isError = false) }
            is HistoryList.Problem -> block {
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatusText(stringResource(state.message), isError = true)
                        Button(onClick = onReload, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.check_again))
                        }
                    }
                }
            }
            is HistoryList.Loaded ->
                if (state.list.isEmpty()) {
                    block { StatusText(stringResource(R.string.history_none), isError = false) }
                } else {
                    rowsInSection(state.list, key = { index, entry -> entry.id.ifEmpty { "row$index" } }) { entry ->
                        val sentence = historySentence(entry)
                        val time = entry.at?.let { format.format(it) }.orEmpty()
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                // Who did what first, then when: the date is the least important part to hear.
                                .readAsOne(sentence, time)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(sentence, style = MaterialTheme.typography.bodyLarge)
                            Text(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
        }
        block {
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.back_to_home))
            }
        }
    }
}

/** One part of what changed (see HistoryEntry.details), in words. */
@Composable
private fun detailName(detail: String): String = when {
    detail == "@name" -> stringResource(R.string.member_name)
    detail == "@reasons" -> stringResource(R.string.history_detail_reasons)
    detail == "@kinds" -> stringResource(R.string.history_detail_kinds)
    detail.startsWith("@request:") -> stringResource(R.string.history_detail_request, detail.removePrefix("@request:"))
    detail.startsWith("@reason:") -> stringResource(R.string.history_detail_reason, reasonName(detail.removePrefix("@reason:")))
    detail == "@order" -> stringResource(R.string.history_detail_order)
    detail == "@sort" -> stringResource(R.string.history_detail_sort)
    detail == "@import:on" -> stringResource(R.string.history_detail_import_on)
    detail == "@import:off" -> stringResource(R.string.history_detail_import_off)
    detail == "@name:on" -> stringResource(R.string.history_detail_name_check_on)
    detail == "@name:off" -> stringResource(R.string.history_detail_name_check_off)
    detail.startsWith("+") -> stringResource(R.string.history_detail_added, detail.drop(1))
    detail.startsWith("-") -> stringResource(R.string.history_detail_retired, detail.drop(1))
    else -> stringResource(R.string.history_detail_changed, detail)
}

/** One history entry as a plain sentence. Unknown actions still say who did what. */
@Composable
fun historySentence(entry: HistoryEntry): String {
    val who = if (entry.role == "platform") stringResource(R.string.history_platform, entry.byEmail) else entry.byEmail
    val about = entry.about.orEmpty()
    return when (entry.action) {
        "organisation.registered" -> stringResource(R.string.history_registered, who, about)
        "organisation.paused" -> stringResource(R.string.history_paused, who)
        "organisation.resumed" -> stringResource(R.string.history_resumed, who)
        "access.added" -> stringResource(R.string.history_access_added, who, about)
        "access.changed" -> stringResource(R.string.history_access_changed, who, about)
        "member.added", "member.joined" -> stringResource(R.string.history_member_added, who, about)
        "member.changed" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_member_changed, who, about)
            else stringResource(R.string.history_member_changed_what, who, about, entry.details.map { detailName(it) }.joinToString(", "))
        "member.left" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_member_left, who, about)
            else stringResource(R.string.history_member_left_what, who, about, entry.details.map { reasonName(it.removePrefix("@reason:")) }.joinToString(", "))
        "member.deleted" -> stringResource(R.string.history_member_deleted, who, about)
        "member.request_rejected" -> stringResource(R.string.history_request_rejected, who, about,
            entry.details.firstOrNull()?.removePrefix("@request:").orEmpty())
        "position.saved" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_position_saved, who, about)
            else stringResource(R.string.history_position_saved_applied, who, about, entry.details.joinToString(", "))
        "position.removed" -> stringResource(R.string.history_position_removed, who, about)
        "activity.added" -> stringResource(R.string.history_activity_added, who, about)
        "activity.changed" -> stringResource(R.string.history_activity_changed, who, about)
        "activity.deleted" -> stringResource(R.string.history_activity_deleted, who, about)
        "activity.kinds" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_activity_kinds, who)
            else stringResource(R.string.history_activity_setup_what, who, entry.details.map { detailName(it) }.joinToString("; "))
        "activities.imported" -> stringResource(R.string.history_activities_imported, who, about)
        "members.exported" -> stringResource(R.string.history_members_exported, who, about, entry.details.joinToString(", "))
        "member.rejoined" -> stringResource(R.string.history_member_rejoined, who, about)
        "form.changed" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_form_changed, who)
            else stringResource(R.string.history_form_changed_what, who, entry.details.map { detailName(it) }.joinToString("; "))
        "members.imported" -> stringResource(R.string.history_members_imported, who, about)
        else -> stringResource(R.string.history_other, who, entry.action)
    }
}
