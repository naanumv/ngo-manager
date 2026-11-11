package mv.mns.ngo.ui.meetings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Clashes

/**
 * What planning a meeting checks against (owner, 2026-11-10): the other planned meetings' times ([others]), the
 * group's people's names by key, every group's name by id, and the busy record a date and time would make.
 */
internal class ClashCheck(
    val others: List<Clashes.Busy>,
    val names: Map<String, String>,
    val groupNames: Map<String, String>,
    val busyAt: (date: String, time: String) -> Clashes.Busy?
)

/**
 * One line under the meeting's time: "Everyone is free then", or who has something else then (names when five or
 * fewer, else how many, by meeting). It is read out as it changes, so choosing a time says at once whether it suits.
 * Nothing is blocked. "Find a time that suits everyone" offers the free times on that day nearest the one chosen.
 */
@Composable
internal fun ClashLine(check: ClashCheck, date: String, time: String, enabled: Boolean, onTime: (String) -> Unit) {
    val planned = check.busyAt(date, time) ?: return
    val clashes = Clashes.find(planned, check.others)
    var free by remember(date, time) { mutableStateOf<List<String>?>(null) }
    fun meeting(b: Clashes.Busy) = check.groupNames[b.groupId] ?: ""
    val text = when {
        clashes.isEmpty() -> stringResource(R.string.clash_free)
        clashes.any { it.all } -> {
            val c = clashes.first { it.all }
            stringResource(R.string.clash_everyone, meeting(c.other), c.other.from, c.other.until)
        }
        else -> {
            val people = clashes.flatMap { it.people }.distinct()
            if (people.size <= MOST_NAMED) {
                // Each person once, with the first meeting that takes their time.
                val each = people.map { key ->
                    val o = clashes.first { key in it.people }.other
                    stringResource(R.string.clash_person, check.names[key] ?: "?", meeting(o), o.from, o.until)
                }
                pluralStringResource(R.plurals.clash_named, people.size, each.joinToString("; "))
            } else {
                val each = clashes.map { c -> stringResource(R.string.clash_meeting, meeting(c.other), c.other.from, c.other.until, c.people.size) }
                pluralStringResource(R.plurals.clash_counted, people.size, people.size, each.joinToString("; "))
            }
        }
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge,
            color = if (clashes.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (clashes.isNotEmpty()) {
            OutlinedButton(onClick = { free = Clashes.freeTimes(planned, check.others) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.clash_find)) }
            free?.let { times ->
                if (times.isEmpty()) Text(stringResource(R.string.clash_none_free), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                times.forEach { t ->
                    OutlinedButton(onClick = { onTime(t) }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.clash_take, t))
                    }
                }
            }
        }
    }
}

/** Up to this many people are named; more are counted (owner, 2026-11-10). */
private const val MOST_NAMED = 5
