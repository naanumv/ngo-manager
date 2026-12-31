package mv.mns.ngo.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * One choice from a short list, as real radio buttons in one group ("Hithadhoo, radio button,
 * selected, 2 of 4"). [label], when given, is a line above the choices, read before them.
 */
@Composable
fun RadioChoices(
    label: String?,
    options: List<Pair<String, String>>,
    selected: String?,
    enabled: Boolean = true,
    error: String? = null,
    onSelect: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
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

/**
 * Dates are stored as "2026-10-20": sortable, and the same in every time zone.
 *
 * Android has no Dhivehi month or day names: in Dhivehi its own formats write "2026 M12 7" (owner, 2026-12-07: "M1,
 * M12, we don't understand"). So in Dhivehi the app writes dates itself, with the names below; in English, Android's.
 */
object Dates {
    private fun stored() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }

    /** The months and the days of the week (Monday first, as weekday_1 to weekday_7), as written in Dhivehi. */
    internal val DV_MONTHS = listOf("ޖެނުއަރީ", "ފެބުރުއަރީ", "މާރިޗު", "އޭޕްރީލް", "މެއި", "ޖޫން", "ޖުލައި", "އޯގަސްޓު",
        "ސެޕްޓެމްބަރު", "އޮކްޓޫބަރު", "ނޮވެމްބަރު", "ޑިސެމްބަރު")
    internal val DV_WEEKDAYS = listOf("ހޯމަ", "އަންގާރަ", "ބުދަ", "ބުރާސްފަތި", "ހުކުރު", "ހޮނިހިރު", "އާދިއްތަ")

    private fun dhivehi() = mv.mns.ngo.Languages.current() == "dv"

    fun toStored(year: Int, month: Int, day: Int): String = "%04d-%02d-%02d".format(Locale.ROOT, year, month + 1, day)

    /** A stored date as people read it in their language, for example "20 Oct 2026" or "20 އޮކްޓޫބަރު 2026". */
    fun shown(value: String): String = shown(value, dhivehi())

    internal fun shown(value: String, dhivehi: Boolean): String = runCatching {
        val date = stored().parse(value)!!
        if (dhivehi) dv(date, withDay = false) else DateFormat.getDateInstance(DateFormat.MEDIUM).format(date)
    }.getOrDefault(value)

    /** A moment ([millis]) as people read it, to the minute: "6 Dec 2026, 07:31". */
    fun moment(millis: Long): String = moment(millis, dhivehi())

    internal fun moment(millis: Long, dhivehi: Boolean): String {
        val date = java.util.Date(millis)
        return if (dhivehi) dv(date, withDay = false) + "، " + SimpleDateFormat("HH:mm", Locale.ROOT).format(date)
            else DateFormat.getDateInstance(DateFormat.MEDIUM).format(date) + ", " + DateFormat.getTimeInstance(DateFormat.SHORT).format(date)
    }

    /** A moment's day alone ([millis]): "6 Dec 2026". */
    fun day(millis: Long): String =
        if (dhivehi()) dv(java.util.Date(millis), withDay = false) else DateFormat.getDateInstance(DateFormat.MEDIUM).format(java.util.Date(millis))

    /** A stored month ("2026-02") as people read it: "February 2026". */
    fun month(value: String): String = month(value, dhivehi())

    internal fun month(value: String, dhivehi: Boolean): String = runCatching {
        val date = SimpleDateFormat("yyyy-MM", Locale.ROOT).apply { isLenient = false }.parse(value)!!
        if (dhivehi) Calendar.getInstance().apply { time = date }.let { "${DV_MONTHS[it.get(Calendar.MONTH)]} ${it.get(Calendar.YEAR)}" }
        else SimpleDateFormat("LLLL yyyy", Locale.getDefault()).format(date)
    }.getOrDefault(value)

    /** A stored date in full, for documents such as minutes: "Monday, 19 January 2026". */
    fun full(value: String): String = full(value, dhivehi())

    internal fun full(value: String, dhivehi: Boolean): String = runCatching {
        val date = stored().parse(value)!!
        if (dhivehi) dv(date, withDay = true) else DateFormat.getDateInstance(DateFormat.FULL).format(date)
    }.getOrDefault(value)

    /** How minutes write a stored date, in the template's [style] (MinutesTemplate.DATE_*). */
    fun inMinutes(style: String): (String) -> String = { value -> inMinutes(value, style, dhivehi()) }

    internal fun inMinutes(value: String, style: String, dhivehi: Boolean): String {
        if (style == mv.mns.ngo.data.MinutesTemplate.DATE_FULL) return full(value, dhivehi)
        return runCatching {
            val c = Calendar.getInstance().apply { time = stored().parse(value)!! }
            val month = if (dhivehi) DV_MONTHS[c.get(Calendar.MONTH)] else SimpleDateFormat("MMMM", Locale.getDefault()).format(c.time)
            val sep = if (style == mv.mns.ngo.data.MinutesTemplate.DATE_DASHES) "-" else " "
            "${c.get(Calendar.DAY_OF_MONTH)}$sep$month$sep${c.get(Calendar.YEAR)}"
        }.getOrDefault(value)
    }

    /** "7 ޑިސެމްބަރު 2026", or with the day of the week first: "ހޯމަ، 7 ޑިސެމްބަރު 2026". */
    private fun dv(date: java.util.Date, withDay: Boolean): String {
        val c = Calendar.getInstance().apply { time = date }
        val day = "${c.get(Calendar.DAY_OF_MONTH)} ${DV_MONTHS[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}"
        // Calendar counts Sunday as 1; the list starts on Monday.
        return if (withDay) DV_WEEKDAYS[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7] + "، " + day else day
    }

    fun calendarOf(value: String?): Calendar = Calendar.getInstance().apply {
        value?.let { runCatching { time = stored().parse(it)!! } }
    }

    /**
     * Opens Android's own date picker at [value] (today when null); [onPicked] gets "2026-10-20". In Dhivehi it opens in
     * English, the one way its months and days have names (owner, 2026-12-07: in English "it's correct"); the app goes
     * back to Dhivehi when it closes.
     */
    fun pick(context: android.content.Context, value: String?, onPicked: (String) -> Unit) {
        val start = calendarOf(value)
        val before = Locale.getDefault()
        val inDhivehi = dhivehi()
        val shownIn = if (!inDhivehi) context else android.view.ContextThemeWrapper(context, context.theme).apply {
            applyOverrideConfiguration(android.content.res.Configuration(context.resources.configuration).apply {
                setLocale(Locale.ENGLISH); setLayoutDirection(Locale.ENGLISH)
            })
        }
        // The picker takes some of its words from the app's language as it is made.
        if (inDhivehi) Locale.setDefault(Locale.ENGLISH)
        DatePickerDialog(shownIn, { _, y, m, d -> onPicked(toStored(y, m, d)) },
            start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH)).apply {
            if (inDhivehi) setOnDismissListener { Locale.setDefault(before) }
        }.show()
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
                    Dates.pick(context, value) { onChange(it) }
                }
                // The problem is part of what the field says, so moving back onto it tells why (independent review, 2026-11-17).
                .clearAndSetSemantics { contentDescription = listOfNotNull("$label: $shown", error).joinToString(". ") }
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

/**
 * A time of day ("18:30"). Typed first, as an hour and minutes (owner, 2026-12-21: the clock is hard for some, and
 * read wrongly in Dhivehi), with AM or PM when the phone uses 12 hours; Android's own clock is one tap away for those
 * who prefer it. Shown and said as the phone shows times ("6:30 PM" or "18:30"); stored as "18:30" whatever the phone.
 * [onChange] gets null when it is cleared.
 */
@Composable
fun TimeChoice(label: String, value: String?, enabled: Boolean = true, error: String? = null, onChange: (String?) -> Unit) {
    val context = LocalContext.current
    val twentyFour = android.text.format.DateFormat.is24HourFormat(context)
    val shown = value?.ifBlank { null }?.let { Times.shown(it, twentyFour) } ?: stringResource(R.string.member_not_given)
    val changeLabel = stringResource(R.string.time_choose)
    val clear = stringResource(R.string.time_clear)
    var typing by remember { mutableStateOf(false) }
    fun clock() {
        val (h, m) = Times.parts(value)
        android.app.TimePickerDialog(context, { _, hour, minute -> onChange(Times.stored(hour, minute)) }, h, m, twentyFour).apply {
            if (!value.isNullOrBlank()) setButton(android.content.DialogInterface.BUTTON_NEUTRAL, clear) { _, _ -> onChange(null) }
        }.show()
    }
    if (typing) TimeTyping(label, value, twentyFour, onDone = { typing = false; onChange(it) }, onClock = { typing = false; clock() },
        onClear = if (value.isNullOrBlank()) null else ({ typing = false; onChange(null) }), onCancel = { typing = false })
    Column(Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = enabled, onClickLabel = changeLabel, role = Role.Button) { typing = true }
                // The problem is part of what the field says, so moving back onto it tells why (independent review, 2026-11-17).
                .clearAndSetSemantics { contentDescription = listOfNotNull("$label: $shown", error).joinToString(". ") }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium,
                color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(shown, style = MaterialTheme.typography.bodyLarge)
        }
        if (error != null) StatusText(error, isError = true, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** Typing a time: the hour, the minutes, and AM or PM on a 12-hour phone; or Android's clock instead. */
@Composable
private fun TimeTyping(label: String, value: String?, twentyFour: Boolean, onDone: (String) -> Unit, onClock: () -> Unit,
                       onClear: (() -> Unit)?, onCancel: () -> Unit) {
    val (h0, m0) = Times.parts(value)
    var hour by remember { mutableStateOf(if (value.isNullOrBlank()) "" else (if (twentyFour) h0 else (h0 + 11) % 12 + 1).toString()) }
    var minute by remember { mutableStateOf(if (value.isNullOrBlank()) "" else "%02d".format(Locale.ROOT, m0)) }
    var pm by remember { mutableStateOf(h0 >= 12) }
    var wrong by remember { mutableStateOf(false) }
    val hourFocus = remember { InputFocus() }
    val minuteFocus = remember { InputFocus() }
    LaunchedEffect(Unit) { hourFocus.request() }
    fun done() {
        val t = Times.typed(hour, minute, if (twentyFour) null else pm)
        if (t == null) wrong = true else onDone(t)
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(hour, { hour = it.filter(Char::isDigit).take(2); wrong = false },
                    stringResource(if (twentyFour) R.string.time_hour_24 else R.string.time_hour_12), kind = InputKind.Number,
                    focus = hourFocus, onNext = { minuteFocus.request() })
                TextInput(minute, { minute = it.filter(Char::isDigit).take(2); wrong = false }, stringResource(R.string.time_minutes),
                    kind = InputKind.Number, focus = minuteFocus, onDone = { if (twentyFour) done() })
                if (!twentyFour) {
                    CheckRow(stringResource(R.string.time_pm), null, pm) { pm = it }
                }
                if (wrong) StatusText(stringResource(if (twentyFour) R.string.time_wrong_24 else R.string.time_wrong_12), isError = true)
                TextButton(onClick = onClock, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.time_use_clock)) }
                onClear?.let { TextButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.time_clear)) } }
            }
        },
        confirmButton = { TextButton(onClick = { done() }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.choice_done)) } },
        dismissButton = { TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Times of day are stored as "18:30" (24 hours), the same whatever the phone shows. */
object Times {
    fun stored(hour: Int, minute: Int): String = "%02d:%02d".format(Locale.ROOT, hour, minute)

    /** A stored time as the phone shows times: "18:30", or "6:30 PM" on a 12-hour phone. */
    fun shown(value: String, twentyFour: Boolean): String {
        val (h, m) = parts(value)
        if (twentyFour) return stored(h, m)
        val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m) }
        return java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
    }

    /**
     * A typed time as stored, or null when it is not a time: [hour] 0 to 23 with [pm] null (24 hours), or 1 to 12 with
     * [pm] saying the afternoon; [minute] 0 to 59, empty meaning on the hour.
     */
    fun typed(hour: String, minute: String, pm: Boolean?): String? {
        val h = hour.trim().toIntOrNull() ?: return null
        val m = minute.trim().ifEmpty { "0" }.toIntOrNull() ?: return null
        if (m !in 0..59) return null
        return if (pm == null) { if (h in 0..23) stored(h, m) else null }
        else if (h in 1..12) stored(h % 12 + (if (pm) 12 else 0), m) else null
    }

    /** The hour and minute of a stored time, or 9:00 when there is none (a usual start). */
    fun parts(value: String?): Pair<Int, Int> {
        val (h, m) = value?.split(':')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == 2 } ?: return 9 to 0
        return if (h in 0..23 && m in 0..59) h to m else 9 to 0
    }
}

/** Every country, by its two-letter code, named in the phone's language by Android itself. */
object Countries {
    fun all(): List<Pair<String, String>> =
        Locale.getISOCountries().map { it to name(it) }.sortedBy { it.second.lowercase() }

    fun name(code: String): String = Locale("", code).getDisplayCountry(Locale.getDefault()).ifBlank { code }
}

/**
 * A choice made on its own page (long lists, countries): one button that says the field and the
 * current answer ("Island (required): Hithadhoo. Choose") and opens [ChoicePage].
 */
@Composable
fun ChoiceButton(
    label: String,
    shown: String,
    enabled: Boolean,
    error: String?,
    modifier: Modifier = Modifier,
    dropDown: Boolean = false,
    onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                // A drop-down is announced as one ("drop-down list, collapsed, double tap to change"),
                // so a screen reader user knows it opens a list (the owner found "collapsed" clearest,
                // 2026-10-26); a choice made on its own page stays a button.
                .then(if (dropDown && enabled) Modifier.semantics { expand { onClick(); true } } else Modifier)
                .clickable(
                    enabled = enabled,
                    onClickLabel = stringResource(if (dropDown) R.string.choice_change else R.string.choice_choose),
                    role = if (dropDown) Role.DropdownList else Role.Button,
                    onClick = onClick
                )
                // Said as one, "Field: choice", like the classic lists' drop-downs (the activity
                // report), so the choice is always heard with the field (owner, 2026-10-27).
                // The problem is part of what the field says, so moving back onto it tells why (independent review, 2026-11-17).
                .clearAndSetSemantics { contentDescription = listOfNotNull("$label: $shown", error).joinToString(". ") }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(shown, style = MaterialTheme.typography.bodyLarge)
            }
            // The usual drop-down arrow, for people who see the screen; screen readers hear the role.
            if (dropDown) Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_expand), contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        }
        if (error != null) StatusText(error, isError = true, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/**
 * Choosing from a long list on its own page: a search box that narrows the list as you type and
 * says how many match, then the choices as radio buttons. [noneLabel] adds a "not chosen" option.
 * [onAddTyped]: what was typed may be added as a new choice ("Add “Guitar”"), when [canAdd] says so.
 */
@Composable
fun ChoicePage(
    title: String,
    options: List<Pair<String, String>>,
    selected: String?,
    noneLabel: String?,
    onPick: (String) -> Unit,
    onCancel: () -> Unit,
    canAdd: (String) -> Boolean = { false },
    onAddTyped: ((String) -> Unit)? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    Page {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
        )
        TextInput(query, { query = it }, stringResource(R.string.choice_search), kind = InputKind.Words)
        val shown = options.filter { query.isBlank() || it.second.contains(query.trim(), ignoreCase = true) }
        if (query.isNotBlank()) {
            StatusText(
                if (shown.isEmpty()) stringResource(R.string.choice_no_match) else stringResource(R.string.members_found, shown.size),
                isError = false,
                modifier = Modifier.padding(horizontal = 4.dp),
                live = false
            )
        }
        if (onAddTyped != null && canAdd(query)) {
            Button(onClick = { onAddTyped(query.trim()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.choice_add_typed, query.trim().replace(Regex("\\s+"), " ")))
            }
        }
        val all = (if (noneLabel != null && query.isBlank()) listOf("" to noneLabel) else emptyList()) + shown
        if (all.isNotEmpty()) {
            Section {
                // The page heading already says what is being chosen.
                RadioChoices(label = null, options = all, selected = selected.orEmpty(), onSelect = onPick)
            }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/**
 * A drop-down: one button that says the field and the current choice ("Position: Treasurer.
 * Choose") and opens Android's own list of choices, which every screen reader reads as a list of
 * radio buttons. Used where a list of choices would make the page long (positions, language).
 * [options] are (value, words); the words may carry a language for the screen reader's voice.
 */
@Composable
fun DropDownChoice(
    label: String,
    options: List<Pair<String, CharSequence>>,
    selected: String?,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    error: String? = null,
    /** A long list chosen by searching: its own page with a search box (owner, 2026-12-12: the surahs, by number or name). */
    search: Boolean = false,
    onSelect: (String) -> Unit
) {
    val context = LocalContext.current
    val cancel = stringResource(R.string.cancel)
    val shown = options.firstOrNull { it.first == selected }?.second?.toString() ?: stringResource(R.string.field_not_chosen)
    var searching by rememberSaveable { mutableStateOf(false) }
    if (searching) SearchOneChoice(label, options, selected, onPick = { v -> searching = false; if (v != selected) onSelect(v) },
        onCancel = { searching = false })
    ChoiceButton(label, shown, enabled, error = error, modifier = modifier, dropDown = true) {
        if (search) { searching = true; return@ChoiceButton }
        Dialogs.builder(context)
            .setTitle(label)
            .setSingleChoiceItems(options.map { it.second }.toTypedArray(), options.indexOfFirst { it.first == selected }) { dialog, which ->
                dialog.dismiss()
                if (options[which].first != selected) onSelect(options[which].first)
            }
            .setNegativeButton(cancel, null)
            .show()
            .listView?.accessibilityDelegate = KeepFocusedRow()
    }
}

/**
 * A drop-down with several choices: one button that says the field and what is chosen
 * ("Kinds: All", "Kinds: Workshop, Meeting") and opens Android's own list with tick boxes, kept
 * only when Done is pressed. Used instead of a long list of tick boxes on the page.
 */
@Composable
fun MultiDropDownChoice(
    label: String,
    options: List<Pair<String, String>>,
    selected: Set<String>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onChange: (Set<String>) -> Unit
) {
    val context = LocalContext.current
    val cancel = stringResource(R.string.cancel)
    val done = stringResource(R.string.choice_done)
    val chosen = options.filter { it.first in selected }
    // What is chosen, by name while few (owner, 2026-12-01: "All" for the only position offered read as "everyone");
    // "All" only for a longer list wholly chosen.
    val shown = when {
        chosen.isEmpty() -> stringResource(R.string.choice_none)
        chosen.size <= 3 -> chosen.joinToString(", ") { it.second }
        chosen.size == options.size -> stringResource(R.string.choice_all)
        else -> pluralStringResource(R.plurals.choice_some, chosen.size, chosen.size)
    }
    // A long list (owner, 2026-12-03: "a live search... otherwise I have to scroll through the full member list"):
    // its own page, with a search box that narrows it as you type.
    var searching by rememberSaveable { mutableStateOf(false) }
    if (searching) SearchMultiChoice(label, options, selected, onDone = { now -> searching = false; if (now != selected) onChange(now) },
        onCancel = { searching = false })
    ChoiceButton(label, shown, enabled, error = null, modifier = modifier, dropDown = true) {
        if (options.size > SEARCH_FROM) { searching = true; return@ChoiceButton }
        val ticked = BooleanArray(options.size) { options[it].first in selected }
        Dialogs.builder(context)
            .setTitle(label)
            .setMultiChoiceItems(options.map { it.second }.toTypedArray(), ticked) { _, which, on -> ticked[which] = on }
            .setPositiveButton(done) { _, _ ->
                val now = options.filterIndexed { i, _ -> ticked[i] }.map { it.first }.toSet()
                if (now != selected) onChange(now)
            }
            .setNegativeButton(cancel, null)
            .show()
            .listView?.accessibilityDelegate = KeepFocusedRow()
    }
}

/**
 * Choosing one from a long list by searching: a search box that narrows the list as you type part of a choice (a
 * number or a name) and says how many match; choosing one closes it. Cancel leaves it as it was.
 */
@Composable
private fun SearchOneChoice(title: String, options: List<Pair<String, CharSequence>>, selected: String?,
                            onPick: (String) -> Unit, onCancel: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    androidx.compose.ui.window.Dialog(onDismissRequest = onCancel,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Page(top = {
            Text(title, style = MaterialTheme.typography.headlineMedium.forWords(title), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
            TextInput(query, { query = it }, stringResource(R.string.choice_search), kind = InputKind.Words)
        }) {
            val shown = options.filter { query.isBlank() || it.second.contains(query.trim(), ignoreCase = true) }
            StatusText(
                when {
                    query.isBlank() -> stringResource(R.string.members_found, options.size)
                    shown.isEmpty() -> stringResource(R.string.choice_no_match)
                    else -> stringResource(R.string.members_found, shown.size)
                },
                isError = false, modifier = Modifier.padding(horizontal = 4.dp), live = query.isNotBlank()
            )
            if (shown.isNotEmpty()) Section {
                shown.forEachIndexed { i, (id, words) ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // One item each, read with whether it is the one chosen (Android's own lists read so too).
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(selected = id == selected, role = Role.RadioButton) { onPick(id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        androidx.compose.material3.RadioButton(selected = id == selected, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(words.toString(), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

/** From how many choices a list gets a search box. */
private const val SEARCH_FROM = 8

/**
 * Ticking several from a long list (people, most often): a search box that narrows the list as you type part of a name
 * and says how many match; each one ticked or not; what is ticked stays ticked while searching for the next. Done keeps
 * it, Cancel leaves it as it was. Over the page it was opened from, which keeps its place.
 */
@Composable
private fun SearchMultiChoice(title: String, options: List<Pair<String, String>>, selected: Set<String>,
                              onDone: (Set<String>) -> Unit, onCancel: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var ticked by rememberSaveable { mutableStateOf(selected.toList()) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onCancel,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Page(top = {
            Text(title, style = MaterialTheme.typography.headlineMedium.forWords(title), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
            androidx.compose.material3.Button(onClick = { onDone(ticked.toSet()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(pluralStringResource(R.plurals.choice_done_count, ticked.size, ticked.size))
            }
            // Kept at the top with Done (owner, 2026-12-03): reached from anywhere in the list, without scrolling back up.
            TextInput(query, { query = it }, stringResource(R.string.choice_search), kind = InputKind.Words)
        }) {
            val shown = options.filter { query.isBlank() || it.second.contains(query.trim(), ignoreCase = true) }
            StatusText(
                when {
                    query.isBlank() -> pluralStringResource(R.plurals.choice_ticked_of, options.size, ticked.size, options.size)
                    shown.isEmpty() -> stringResource(R.string.choice_no_match)
                    else -> stringResource(R.string.members_found, shown.size)
                },
                isError = false, modifier = Modifier.padding(horizontal = 4.dp), live = query.isNotBlank()
            )
            if (shown.isNotEmpty()) Section {
                shown.forEachIndexed { i, (id, words) ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(words, null, id in ticked) { on -> ticked = if (on) ticked + id else ticked - id }
                }
            }
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}
