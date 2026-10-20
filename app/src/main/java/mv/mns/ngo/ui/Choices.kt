package mv.mns.ngo.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * One choice from a short list, as real radio buttons in one group ("Hithadhoo, radio button,
 * selected, 2 of 4"). [label] is a heading-like line above the choices; it is read before them.
 */
@Composable
fun RadioChoices(
    label: String,
    options: List<Pair<String, String>>,
    selected: String?,
    enabled: Boolean = true,
    error: String? = null,
    onSelect: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        Column(Modifier.selectableGroup()) {
            options.forEachIndexed { index, (value, text) ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(selected = value == selected, enabled = enabled, role = Role.RadioButton) { onSelect(value) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    RadioButton(selected = value == selected, onClick = null, enabled = enabled)
                    Spacer(Modifier.width(16.dp))
                    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
        if (error != null) StatusText(error, isError = true, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** Dates are stored as "2026-10-20": sortable, and the same in every time zone. */
object Dates {
    private fun stored() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }

    fun toStored(year: Int, month: Int, day: Int): String = "%04d-%02d-%02d".format(Locale.ROOT, year, month + 1, day)

    /** A stored date as people read it in their language, for example "20 Oct 2026". */
    fun shown(value: String): String = runCatching {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(stored().parse(value)!!)
    }.getOrDefault(value)

    fun calendarOf(value: String?): Calendar = Calendar.getInstance().apply {
        value?.let { runCatching { time = stored().parse(it)!! } }
    }
}

/**
 * A date answer: one button that says the field and its date ("Date of birth: 20 Oct 2026. Change")
 * and opens Android's own date picker, which every screen reader supports. A set date can be cleared.
 */
@Composable
fun DateChoice(label: String, value: String?, enabled: Boolean = true, error: String? = null, onChange: (String?) -> Unit) {
    val context = LocalContext.current
    val shown = value?.let { Dates.shown(it) } ?: stringResource(R.string.member_not_given)
    val changeLabel = stringResource(R.string.date_choose)
    Column(Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = enabled, onClickLabel = changeLabel, role = Role.Button) {
                    val start = Dates.calendarOf(value)
                    DatePickerDialog(context, { _, y, m, d -> onChange(Dates.toStored(y, m, d)) },
                        start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH)).show()
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium,
                color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(shown, style = MaterialTheme.typography.bodyLarge)
        }
        if (value != null) {
            TextButton(
                onClick = { onChange(null) },
                enabled = enabled,
                modifier = Modifier.padding(horizontal = 4.dp).heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.date_clear, label)) }
        }
        if (error != null) StatusText(error, isError = true, modifier = Modifier.padding(horizontal = 16.dp))
    }
}
