package mv.mns.ngo.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.TextView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import mv.mns.ngo.R

/*
 * Long screens as Android's own ListView instead of a Compose list. The scrolling test (build 81,
 * owner with Jieshuo and TalkBack, 2026-10-25) showed Compose lists barely move after a two-finger
 * swipe passed on by the screen reader (0 to 11 rows, with or without our accessibility extras),
 * while Android's own list moved 133 rows and felt like the apps that scroll well; History proved
 * it (build 82: "like a rocket"). Rule since then: every long screen is a ClassicPage.
 *
 * The same reading rules as the rest of the app: real headings, one item per row (a row's lines
 * read as one), buttons said as buttons, choices as Android's own list, focus back where the
 * person was ([ClassicPage] focusId), the app's text size and colours (high contrast too).
 */

/** One row of a [ClassicPage]. [id] is lasting, so live updates keep the list where it is. */
sealed interface ClassicRow {
    val id: String

    /** A section title, said as a heading. */
    data class Heading(override val id: String, val text: String) : ClassicRow

    /**
     * A line of text. [error]: in the error colour; [live]: said when it appears or changes; [tone]: a colour carrying
     * meaning ([GOOD] money to use, [WARN] money held), always next to words saying the same.
     */
    data class Line(override val id: String, val text: String, val error: Boolean = false, val live: Boolean = false,
                    val tone: Int = PLAIN,
                    /**
                     * What [text] is ("Date", "Paid to"): shown small above it and said before it ("Date: 19 December"),
                     * for a record's facts laid out as label and value (reviewer, 2026-12-21: a paragraph was hard to scan).
                     */
                    val label: String? = null,
                    /**
                     * A paragraph of text to read (a notice, a lesson, a report section): set apart from the next
                     * paragraph by space alone, as a page is, never by a line as a list's rows are (reviewer, 2026-12-31).
                     */
                    val paragraph: Boolean = false) : ClassicRow

    /**
     * An entry: [line], then [detail] (smaller), read as one; [onClick] opens or acts on it. [icon]: a picture at its
     * start (a drawable, 0 for none), for those who see the screen only; the words say what it is.
     */
    data class Item(
        override val id: String,
        val line: String,
        val detail: String? = null,
        val clickLabel: String? = null,
        val icon: Int = 0,
        /** The picture's own colour (as Home's tiles), 0 for the theme's: meaningful colours for tools and settings. */
        val accent: Int = 0,
        /**
         * For a person or a chat, as messaging apps show them: their initials in a coloured circle in place of [icon],
         * a count of new ones at the end ([count], 0 none) and a short time at the top ([time]); pictures only, as the
         * line and detail already say them (reviewer, 2026-12-28: unread and time at a glance).
         */
        val initials: String? = null,
        val count: Int = 0,
        val time: String? = null,
        /** A paragraph of text to read, tapped to change it: spaced as a page, as [Line.paragraph]. */
        val paragraph: Boolean = false,
        val onClick: (() -> Unit)? = null
    ) : ClassicRow

    /**
     * A button. [style]: OUTLINED (most), FILLED (the main one) or DANGER (deleting). [dropDown]:
     * it opens a choice on its own page (the members filter), so it is shown and announced like a
     * drop-down ("Filter: Current members. Drop-down list, collapsed").
     */
    data class Action(
        override val id: String,
        val text: String,
        val style: Int = OUTLINED,
        val enabled: Boolean = true,
        val dropDown: Boolean = false,
        val onClick: () -> Unit
    ) : ClassicRow

    /** Something to tick (a real checkbox for screen readers), with an optional [detail] read with it. */
    data class Toggle(
        override val id: String,
        val text: String,
        val detail: String? = null,
        val checked: Boolean,
        val enabled: Boolean = true,
        val onChange: (Boolean) -> Unit
    ) : ClassicRow

    /** A choice of one from a list, as Android's own list (like DropDownChoice): "Year: 2026". */
    data class Choice(
        override val id: String,
        val label: String,
        val options: List<Pair<String, String>>,
        val selected: String?,
        val onSelect: (String) -> Unit
    ) : ClassicRow

    /**
     * Several choices from a list, as Android's own list with tick boxes, kept when Done is
     * pressed (like MultiDropDownChoice): "Kinds: All", "Kinds: Workshop, Meeting".
     */
    data class MultiChoice(
        override val id: String,
        val label: String,
        val options: List<Pair<String, String>>,
        val selected: Set<String>,
        val onChange: (Set<String>) -> Unit
    ) : ClassicRow

    /**
     * One line of tiles (redesign, 2026-12-20), [columns] wide (see [tileColumns]): a page gives one row per line, so a
     * screen reader moving through the list reaches every tile (owner, 2026-12-20: in one tall row, the last tools were
     * passed by). Each tile is one button, said by its name alone; its picture is silent. The row is only room around them.
     */
    data class Tiles(override val id: String, val tiles: List<Tile>, val columns: Int = tiles.size) : ClassicRow

    /** One tile: [accent] is the tool's colour (a picture's colour only), [icon] its picture. */
    data class Tile(val id: String, val name: String, val icon: Int, val accent: Int,
                    /** Said after the name by screen readers, when given (Home's tools with Display.toolDetails). */
                    val detail: String? = null, val onClick: () -> Unit)

    /**
     * Key figures as cards with large numbers (reviewer, 2026-12-21: Finance's balance and this year's money in and
     * out, presented, not only said): side by side in one line, each one item read "label, value, note". Callers put
     * fewer in a line at large text. [main]: the one figure of the page, on the theme's strong colour.
     */
    data class Figures(override val id: String, val figures: List<Figure>, val main: Boolean = false) : ClassicRow
    data class Figure(val label: String, val value: String, val note: String? = null)

    /**
     * Small buttons that go with the line above them, side by side and wrapping (reviewer, 2026-12-21: each phone
     * number and email in a note took a full-width button): Call, Write, Open. Each is its own button for screen readers,
     * at least 48 dp tall; [Chip.label] is what is seen and said.
     */
    data class Chips(override val id: String, val chips: List<Chip>) : ClassicRow

    /**
     * A thin line between parts of a text, where the text itself has one ("-----", "* * *"): drawn as a line, not
     * an entry with an arrow (reviewer, 2026-12-21), and not a stop for screen readers, since it says nothing.
     */
    data class Divider(override val id: String) : ClassicRow
    data class Chip(val id: String, val label: String, val icon: Int, val onClick: () -> Unit)

    /**
     * A money entry (reviewer, 2026-12-21: entries were dense sentences): who or what it was for, its amount at the end
     * with its sign, its state when not yet counted (in words, never by colour alone), and date, kind and account
     * beneath. Said as one item, [spoken] (the sentence screen reader users know). [direction]: IN, OUT or MOVED.
     * At large text the amount goes under the words instead of beside them.
     */
    data class Money(
        override val id: String,
        val title: String,
        val amount: String,
        val direction: Int,
        val state: String?,
        val details: String,
        val spoken: String,
        val clickLabel: String? = null,
        val onClick: (() -> Unit)? = null
    ) : ClassicRow

    companion object {
        /**
         * [Line.tone]: no meaning colour; money that can be used (green); money held or to look at (amber); still being
         * fetched or done ([WAIT]); nothing here yet ([EMPTY]). The last two only add a sign, so the states of a page
         * (design system, section 7) are seen at a glance; their words say it all.
         */
        const val PLAIN = 0
        const val GOOD = 1
        const val WARN = 2
        const val WAIT = 3
        const val EMPTY = 4
        const val OUTLINED = 0
        const val FILLED = 1
        const val DANGER = 2
        /** A quiet choice beside a main one (Not now): words only, no fill, still a full-size button to touch. */
        const val QUIET = 3
        /** One that removes or ends something, before it is confirmed: no fill, a red edge and red words, apart from the rest. */
        const val REMOVES = 4
        /** Money's direction ([Money]). */
        const val IN = 1
        const val OUT = 2
        const val MOVED = 3
    }
}

/**
 * A page whose [top] (heading and main action, Compose) stays in place, with [rows] below it in
 * Android's own list. [focusId]: the row focus returns to (for example the member just closed);
 * [focusTurn]: changed to move the focus there again to the same row (a tool moved twice in a row).
 *
 * Live lines at the start of [rows] ("Working...", "Saved", an error) are status lines: they are
 * shown in the fixed top, still read out when they change, so saving a setting does not add and
 * remove a row above the list, which would make Android redraw every row.
 */
@Composable
fun ClassicPage(top: @Composable ColumnScope.() -> Unit, rows: List<ClassicRow>, focusId: String? = null, focusTurn: Int = 0,
                /**
                 * Offers finding a word in the page's words, going from one place to the next. Unsaid (null): offered
                 * on every page with [FIND_FROM] or more lines and entries (reviewer, 2026-12-21: "search everywhere"),
                 * not on short pages where it would only be in the way.
                 */
                findable: Boolean? = null,
                /**
                 * With [findable]: as a word is typed, only what has it stays in the list (owner, 2026-12-21: Home, Me
                 * and settings, lists to choose from rather than pages to read); Done goes to the first.
                 */
                filter: Boolean = false) {
    // Back is at the top of every page, always in the same place (redesign, approved 2026-12-20: "a consistently
    // positioned Back, without scrolling to the bottom"); pages keep giving it as their row "back".
    val back = rows.firstOrNull { it is ClassicRow.Action && it.id == BACK } as ClassicRow.Action?
    val withoutBack = if (back == null) rows else rows.filter { it !== back }
    val status = withoutBack.takeWhile { it is ClassicRow.Line && it.live }.filterIsInstance<ClassicRow.Line>()
    val listRows = if (status.isEmpty()) withoutBack else withoutBack.drop(status.size)
    // A success ("Group saved") is said at once and then leaves the top of the page after a few seconds, instead of
    // taking its space for good (reviewer, 2026-12-21); problems and waiting stay while they are true.
    val passing = status.filter { it.id == NOTICE && !it.error && it.tone != ClassicRow.WAIT }.map { it.text }
    var gone by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(passing) {
        if (passing.isEmpty()) gone = emptySet() else { kotlinx.coroutines.delay(NOTICE_SHOWN_MS); gone = gone + passing }
    }
    // Where the find moved to, and a count changed by each move so a second move to the same row moves again.
    var jump by remember { mutableStateOf<String?>(null) }
    var jumps by remember { mutableIntStateOf(0) }
    var filtering by rememberSaveable { mutableStateOf("") }
    val shown = if (filter && filtering.isNotBlank()) filterRows(listRows, filtering) else listRows
    val canFind = findable ?: (listRows.count { findText(it) != null } >= FIND_FROM)
    CloseKeyboardOnShow()
    // While searching, the page's own top (a heading, a logo) steps aside so the search and its results have the room
    // (reviewer, 2026-12-21: with the keyboard open, a result was squeezed under a large heading). Back stays.
    var searching by rememberSaveable { mutableStateOf(false) }
    PageFrame(top = {
        if (back != null) BackAtTop(back)
        if (!searching) top()
        status.filterNot { it.id == NOTICE && it.text in gone }.forEach { StatusText(it.text, it.error) }
    }, pinned = if (canFind) ({ FindBar(listRows, filter, searching, { searching = it }, onQuery = { filtering = it }) { id -> jump = id; jumps++ } }) else null) { modifier -> ClassicList(shown, jump ?: focusId, modifier, if (jump != null) FIND_TURNS + jumps else focusTurn) }
}

/**
 * How many tiles fit in a line: about 112 dp each at the normal size, growing with the phone's and the app's text size
 * ([scale]); one from 1.75 times the normal size; at most 4.
 */
fun tileColumns(widthDp: Float, scale: Float): Int = if (scale >= 1.75f) 1 else ((widthDp - 24) / (112 * scale)).toInt().coerceIn(1, 4)

/** [tiles] as rows of [columns], one row per line, ids "[id]-0", "[id]-1"... */
fun tileRows(id: String, tiles: List<ClassicRow.Tile>, columns: Int): List<ClassicRow.Tiles> =
    tiles.chunked(columns.coerceAtLeast(1)).mapIndexed { i, line -> ClassicRow.Tiles("$id-$i", line, columns) }

/** The id of a page's Back row, shown at the top of the page. */
const val BACK = "back"

/** A page's Back at its top start: an arrow and its words ("Back to the classes"), one button. */
@Composable
internal fun BackAtTop(back: ClassicRow.Action) {
    androidx.compose.material3.TextButton(onClick = back.onClick, enabled = back.enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_action_back), contentDescription = null)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 8.dp))
            Text(back.text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** [text] with a hidden break chance after each "@", "." and "/" inside a word, so a long address wraps at its parts. */
internal fun breakable(text: String): String = buildString {
    text.forEachIndexed { i, c ->
        append(c)
        if (c in "@./" && i + 1 < text.length && !text[i + 1].isWhitespace()) append('\u200B')
    }
}

/** The id of a page's notice row; a success notice is shown this long (milliseconds), then leaves. */
private const val NOTICE = "notice"
private const val NOTICE_SHOWN_MS = 8000L

/** Pages with at least this many lines and entries offer Find by themselves. */
internal const val FIND_FROM = 12

/** Kept apart from the turns a page gives itself, so a find's move never matches one of them. */
private const val FIND_TURNS = 1_000_000

/** The words of [row] a find looks in: its text, or an entry's line and detail; none for buttons and choices. */
internal fun findText(row: ClassicRow): String? = when (row) {
    is ClassicRow.Tiles -> row.tiles.joinToString(" ") { it.name }
    is ClassicRow.Figures -> row.figures.joinToString(" ") { listOfNotNull(it.label, it.value, it.note).joinToString(" ") }
    is ClassicRow.Money -> row.spoken
    is ClassicRow.Chips -> null
    is ClassicRow.Line -> listOfNotNull(row.label, row.text).joinToString(" ")
    is ClassicRow.Heading -> row.text
    is ClassicRow.Item -> listOfNotNull(row.line, row.detail).joinToString(" ")
    else -> null
}

/**
 * Where [query] is in [rows], in order (case aside); none for an empty query. A tile is found itself, by its own id,
 * so focus goes to that tile and not to its line (owner, 2026-12-21: on Home, focus did not move to the tool found).
 */
internal fun findIn(rows: List<ClassicRow>, query: String): List<String> {
    if (query.isBlank()) return emptyList()
    fun has(text: String?) = text?.contains(query.trim(), ignoreCase = true) == true
    return rows.flatMap { row ->
        if (row is ClassicRow.Tiles) row.tiles.filter { has(it.name) }.map { it.id } else if (has(findText(row))) listOf(row.id) else emptyList()
    }
}

/**
 * Only what has [query]: entries, lines and tiles with it (tiles kept in their lines, as many as found), nothing else;
 * headings and buttons go while filtering, as a phone's settings search does.
 */
internal fun filterRows(rows: List<ClassicRow>, query: String): List<ClassicRow> {
    val found = findIn(rows, query).toSet()
    return rows.mapNotNull { row ->
        when {
            row is ClassicRow.Tiles -> row.tiles.filter { it.id in found }.takeIf { it.isNotEmpty() }?.let { row.copy(tiles = it) }
            row is ClassicRow.Heading -> null
            row.id in found -> row
            else -> null
        }
    }
}

/**
 * Finding a word in a page (owner, 2026-12-13): "Find in this page" opens a box; as a word is typed, how many places
 * have it is said; Next and Previous move to each in turn (the screen reader's focus goes there, and the list scrolls
 * to it), going round at the ends. Kept at the top, so the next one is always one tap away.
 */
@Composable
private fun ColumnScope.FindBar(rows: List<ClassicRow>, filter: Boolean, open: Boolean, onOpen: (Boolean) -> Unit,
                                onQuery: (String) -> Unit, onMove: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableIntStateOf(-1) }
    val view = androidx.compose.ui.platform.LocalView.current
    // The keyboard goes when finding ends or moves to a result (owner, 2026-12-21: it stayed open after closing).
    fun hideKeyboard() {
        (view.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
            .hideSoftInputFromWindow(view.windowToken, 0)
        view.findFocus()?.clearFocus()
    }
    if (!open) {
        // Looks like a search box, as people know it (reviewer, 2026-12-21): a magnifying glass and "Find in this page"
        // in a rounded field. It is a button for screen readers, and pressing it opens the real box in its place.
        val c = MaterialTheme.colorScheme
        androidx.compose.material3.Surface(onClick = { onOpen(true) }, shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            color = c.surfaceContainerHigh, contentColor = c.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .semantics { role = androidx.compose.ui.semantics.Role.Button }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_search), contentDescription = null)
                Text(stringResource(R.string.page_find_open), style = MaterialTheme.typography.bodyLarge)
            }
        }
        return
    }
    val found = findIn(rows, query)
    fun move(step: Int) {
        if (found.isEmpty()) return
        at = if (at < 0) (if (step > 0) 0 else found.lastIndex) else (at + step).mod(found.size)
        hideKeyboard()
        onMove(found[at])
    }
    // Filtering: the list shows what is found as it is typed; the screen reader's focus stays in the box while typing
    // (no jumps), the count is said, and Done goes to the first found.
    TextInput(query, { query = it; at = -1; if (filter) onQuery(it) }, stringResource(R.string.page_find_label), kind = InputKind.Words,
        onDone = { if (filter) { at = -1; move(1) } else move(1) })
    // The count and Close share a line, to keep the search compact.
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
            StatusText(when {
                query.isBlank() -> stringResource(if (filter) R.string.page_filter_help else R.string.page_find_help)
                found.isEmpty() -> stringResource(R.string.page_find_none)
                at in found.indices && !filter -> stringResource(R.string.page_find_at, at + 1, found.size)
                else -> pluralStringResource(R.plurals.page_find_found, found.size, found.size)
            }, isError = false, live = query.isNotBlank())
        }
        androidx.compose.material3.TextButton(onClick = { hideKeyboard(); onOpen(false); query = ""; at = -1; onQuery("") },
            modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.page_find_close))
        }
    }
    if (!filter) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        androidx.compose.material3.OutlinedButton(onClick = { move(-1) }, enabled = found.isNotEmpty(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(R.string.page_find_previous)) }
        androidx.compose.material3.Button(onClick = { move(1) }, enabled = found.isNotEmpty(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(R.string.page_find_next)) }
    }
}

/** Its children side by side, from the start, wrapping onto new lines; [gap] between them both ways. Mirrors for Dhivehi. */
private class FlowLine(context: Context) : ViewGroup(context) {
    var gap = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val room = width - paddingStart - paddingEnd
        var x = 0
        var y = 0
        var lineHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            if (x > 0 && x + child.measuredWidth > room) { x = 0; y += lineHeight + gap; lineHeight = 0 }
            x += child.measuredWidth + gap
            lineHeight = maxOf(lineHeight, child.measuredHeight)
        }
        setMeasuredDimension(width, paddingTop + y + lineHeight + paddingBottom)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val room = (r - l) - paddingStart - paddingEnd
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        var x = 0
        var y = paddingTop
        var lineHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (x > 0 && x + child.measuredWidth > room) { x = 0; y += lineHeight + gap; lineHeight = 0 }
            val left = if (rtl) (r - l) - paddingStart - x - child.measuredWidth else paddingStart + x
            child.layout(left, y, left + child.measuredWidth, y + child.measuredHeight)
            x += child.measuredWidth + gap
            lineHeight = maxOf(lineHeight, child.measuredHeight)
        }
    }
}

/**
 * A line of tiles all as tall as its tallest (reviewer, 2026-12-21: uneven tiles in a line): each is measured for its
 * own words first, then all are given the tallest's height. A filler for missing columns is left as it is, so a short
 * last line keeps its tiles' height (2026-12-20: sizing to the line made them vanish).
 */
/**
 * How many figure cards go in a line: as many as give each card room for its longest word (about 8 dp a letter plus its
 * padding, at the text size in use), then spread evenly: four become two and two, never three and one.
 */
internal fun figuresPerLine(labels: List<String>, screenWidthDp: Int, textScale: Float): Int {
    val count = labels.size
    if (count <= 1) return 1
    val longest = labels.flatMap { it.split(' ') }.maxOfOrNull { it.length } ?: 0
    val card = (maxOf(100, longest * 8 + 44) * textScale.coerceAtLeast(1f))
    val fit = ((screenWidthDp - 32) / card).toInt().coerceIn(1, count)
    val lines = (count + fit - 1) / fit
    return (count + lines - 1) / lines
}

private class EvenLine(context: Context) : android.widget.LinearLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val tiles = (0 until childCount).map { getChildAt(it) }.filter { it is TextView }
        val tallest = tiles.maxOfOrNull { it.measuredHeight } ?: return
        if (tiles.all { it.measuredHeight == tallest }) return
        tiles.forEach { it.minimumHeight = tallest; (it as TextView).minHeight = tallest }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/** Money in, out and moved: green, red and blue, everywhere money is shown (Finance's tiles and entries). */
const val MONEY_IN_COLOUR = 0xFF1B6B35.toInt()
const val MONEY_OUT_COLOUR = 0xFFA0154A.toInt()
const val MONEY_MOVED_COLOUR = 0xFF2C5378.toInt()

/** The colours and sizes a list's rows are drawn with, taken from the app's theme and settings. */
private data class Look(
    val text: Int, val dim: Int, val error: Int, val primary: Int, val onPrimary: Int, val outline: Int,
    val danger: Int, val onDanger: Int, val scale: Float, val change: String, val notChosen: String, val cancel: String,
    val good: Int = text, val warn: Int = text,
    /** Rows of text sit on cards of this colour, grouped between headings (2026-11-17: a neater look). */
    val card: Int = 0, val tonal: Int = 0, val onTonal: Int = primary, val line: Int = outline,
    /** The soft backgrounds of highlights (good, to look at, a problem) and of a quiet danger button. */
    val goodBack: Int = card, val warnBack: Int = card, val errorBack: Int = card, val onErrorBack: Int = error,
    /** High contrast: highlights keep the page's colour, with a stronger edge. */
    val strong: Boolean = false
)

@Composable
fun ClassicList(rows: List<ClassicRow>, focusId: String? = null, modifier: Modifier = Modifier, focusTurn: Int = 0) {
    val c = MaterialTheme.colorScheme
    val look = Look(
        c.onBackground.toArgb(), c.onSurfaceVariant.toArgb(), c.error.toArgb(), c.primary.toArgb(), c.onPrimary.toArgb(),
        c.outline.toArgb(), c.error.toArgb(), c.onError.toArgb(), Display.textScale,
        stringResource(R.string.choice_change), stringResource(R.string.field_not_chosen), stringResource(R.string.cancel),
        mv.mns.ngo.ui.theme.Tones.good().toArgb(), mv.mns.ngo.ui.theme.Tones.warn().toArgb(),
        // Cards lighter than the page in both themes.
        (if (c.background.luminance() < 0.5f) c.surfaceContainerHigh else c.surfaceContainerLowest).toArgb(),
        c.secondaryContainer.toArgb(), c.onSecondaryContainer.toArgb(), c.outlineVariant.toArgb(),
        mv.mns.ngo.ui.theme.Tones.goodBack().toArgb(), mv.mns.ngo.ui.theme.Tones.warnBack().toArgb(),
        c.errorContainer.toArgb(), c.onErrorContainer.toArgb(), Display.highContrast
    )
    val background = c.background.toArgb()
    val divider = c.outlineVariant.toArgb()
    AndroidView(
        // The list is drawn only inside its own place (reviewer, 2026-12-21, on a phone: rows covered the heading, the
        // search box and buttons above or below them). Compose's holders of Android views let a view draw outside its
        // bounds, and a list stretching at its ends (Android 12 and later) or scrolled by a screen reader did so.
        modifier = modifier.clipToBounds(),
        factory = { context ->
            ListView(context).apply {
                // Its holder clips it too, so nothing it draws, a stretch included, reaches the page around it.
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) { (v.parent as? ViewGroup)?.clipChildren = true }
                    override fun onViewDetachedFromWindow(v: View) {}
                })
                accessibilityDelegate = KeepFocusedRow()
                adapter = RowsAdapter()
                // Rows act through their own buttons and clicks: no list-wide selection colour.
                selector = ColorDrawable(android.graphics.Color.TRANSPARENT)
                itemsCanFocus = true
                setPadding(0, 0, 0, (16 * resources.displayMetrics.density).toInt())
                clipToPadding = false
            }
        },
        update = { list ->
            list.setBackgroundColor(background)
            // Rows are set apart by their cards, not by lines across the screen.
            list.divider = ColorDrawable(divider)
            list.dividerHeight = 0
            (list.adapter as RowsAdapter).show(rows, look, list)
            // Focus back on the row the person came from, once per return.
            val target = focusId?.let { "$it|$focusTurn" }
            if (target != null && list.tag != target) {
                // A tile's id is found inside its row of tiles.
                val position = rows.indexOfFirst { it.id == focusId || (it is ClassicRow.Tiles && it.tiles.any { t -> t.id == focusId }) }
                if (position >= 0) {
                    list.tag = target
                    list.setSelection(position)
                    list.post {
                        val row = list.getChildAt(position - list.firstVisiblePosition)
                        // A button row is a holder (only spacing, hidden from screen readers) around its button: the
                        // button takes the focus (independent review, 2026-11-17: focus did not come back to buttons).
                        val target = row?.findViewWithTag<View>("tile:$focusId")
                            ?: if (row is FrameLayout && row.childCount > 0) row.getChildAt(0) else row
                        target?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
                    }
                }
            } else if (focusId == null) list.tag = null
        }
    )
}

private class RowsAdapter : BaseAdapter() {
    private var rows: List<ClassicRow> = emptyList()
    private var byId: Map<String, ClassicRow> = emptyMap()
    private var look: Look? = null

    /**
     * Shows [new]. When the rows are the same ones in the same places (a tick, a changed count),
     * only the visible rows whose words or state changed are drawn again; the others are left
     * alone, so focus stays put and nothing is announced again (owner, build 114: ticking a
     * setting felt like the page was rebuilt, because every row was redrawn). Rows added, removed
     * or moved, or a new text size, redraw the list, which stays on the same row (stable ids).
     */
    fun show(new: List<ClassicRow>, look: Look, list: ListView) {
        val old = rows
        // A row becoming a highlight, or no longer one, changes its neighbours' cards too: all are drawn again.
        val sameRows = look == this.look && old.size == new.size &&
            old.indices.all { old[it].id == new[it].id && viewType(old[it]) == viewType(new[it]) && isHighlight(old[it]) == isHighlight(new[it]) }
        rows = new
        byId = new.associateBy { it.id }
        if (!sameRows) {
            this.look = look
            notifyDataSetChanged()
            return
        }
        for (i in 0 until list.childCount) {
            val position = list.firstVisiblePosition + i
            if (position in new.indices && shown(old[position]) != shown(new[position])) getView(position, list.getChildAt(i), list)
        }
    }

    /** What a row shows and how it behaves, without its actions (which are new on every redraw). */
    private fun shown(row: ClassicRow): Any = when (row) {
        is ClassicRow.Heading, is ClassicRow.Line -> row
        is ClassicRow.Item -> listOf(row.line, row.detail, row.clickLabel, row.icon, row.onClick != null, row.initials, row.count, row.time)
        is ClassicRow.Action -> listOf(row.text, row.style, row.enabled, row.dropDown)
        is ClassicRow.Toggle -> listOf(row.text, row.detail, row.checked, row.enabled)
        is ClassicRow.Choice -> listOf(row.label, row.options, row.selected)
        is ClassicRow.MultiChoice -> listOf(row.label, row.options, row.selected)
        is ClassicRow.Tiles -> listOf(row.columns, row.tiles.map { listOf(it.id, it.name, it.icon, it.accent, it.detail) })
        is ClassicRow.Figures -> row
        is ClassicRow.Money -> listOf(row.title, row.amount, row.direction, row.state, row.details, row.spoken, row.onClick != null)
        is ClassicRow.Chips -> row.chips.map { listOf(it.id, it.label, it.icon) }
        is ClassicRow.Divider -> row
    }

    /**
     * The newest version of a row. Taps always act on it, because a row left undrawn still holds
     * the listener of an earlier version, whose action may hold earlier values.
     */
    private inline fun <reified T : ClassicRow> current(id: String): T? = byId[id] as? T

    override fun getCount() = rows.size
    override fun getItem(position: Int) = rows[position]
    // Stable ids: the list stays on the same row when a live update adds one above it.
    override fun hasStableIds() = true
    override fun getItemId(position: Int): Long = rows[position].id.hashCode().toLong()
    override fun getViewTypeCount() = 11
    override fun getItemViewType(position: Int) = viewType(rows[position])

    private fun viewType(row: ClassicRow) = when (row) {
        is ClassicRow.Heading -> 0
        is ClassicRow.Line -> 1
        is ClassicRow.Item -> 2
        is ClassicRow.Action -> if (row.dropDown) 4 else 3
        is ClassicRow.Choice, is ClassicRow.MultiChoice -> 4
        is ClassicRow.Toggle -> 5
        is ClassicRow.Tiles -> 6
        is ClassicRow.Figures -> 7
        is ClassicRow.Money -> 8
        is ClassicRow.Chips -> 9
        is ClassicRow.Divider -> 10
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val look = look!!
        val context = parent.context
        return when (val row = rows[position]) {
            is ClassicRow.Heading -> (convertView as? TextView ?: textView(context).also {
                it.typeface = Typeface.DEFAULT_BOLD
                ViewCompat.setAccessibilityHeading(it, true)
            }).apply {
                same(this, row.text, look)
                setTextColor(look.primary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * look.scale)
                pad(this, top = 22, bottom = 8)
                background = null
                // A short bar of the page's colour before each heading, so sections are seen at a glance (2026-12-12
                // design pass); as tall as the words, at any text size. A picture only.
                val round = dp(this, 2).toFloat(); val wide = dp(this, 4); val tall = (textSize * 1.1f).toInt()
                val bar = GradientDrawable().apply {
                    cornerRadius = round
                    setColor(look.primary)
                    setBounds(0, 0, wide, tall)
                }
                setCompoundDrawablesRelative(bar, null, null, null)
                compoundDrawablePadding = dp(this, 10)
            }
            is ClassicRow.Line -> (convertView as? TextView ?: textView(context)).apply {
                same(this, row.label?.let { label -> SpannableStringBuilder(label).apply {
                    setSpan(RelativeSizeSpan(0.8125f), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(ForegroundColorSpan(look.dim), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    append("\n")
                    append(row.text)
                } } ?: row.text, look)
                // A label and its value are said as one: "Date: 19 December".
                contentDescription = row.label?.let { "$it: ${row.text}" }
                // What a highlight means is in its words; its colour and sign only help those who see it.
                val (color, sign) = when {
                    row.error -> look.onErrorBack to R.drawable.ic_tone_error
                    row.tone == ClassicRow.GOOD -> look.good to R.drawable.ic_tone_good
                    row.tone == ClassicRow.WARN -> look.warn to R.drawable.ic_tone_warn
                    row.tone == ClassicRow.WAIT -> look.text to R.drawable.ic_tone_wait
                    row.tone == ClassicRow.EMPTY -> look.text to R.drawable.ic_tone_empty
                    // Body text in full colour (2026-11-17 review: grey made notices and policies look unimportant).
                    else -> look.text to 0
                }
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
                ViewCompat.setAccessibilityLiveRegion(this,
                    if (row.live) ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE else ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE)
                // The waiting and empty signs in the page's colour and dimmed, so they read as a state and not a warning.
                val signColour = if (row.error) color else when (row.tone) { ClassicRow.WAIT -> look.primary; ClassicRow.EMPTY -> look.dim; else -> color }
                setCompoundDrawablesRelative(if (sign != 0) picture(this, sign, signColour, 22) else null, null, null, null)
                compoundDrawablePadding = dp(this, 12)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                card(this, position, look, clickable = false, top = 12, bottom = 12)
            }
            is ClassicRow.Item -> (convertView as? TextView ?: textView(context)).apply {
                same(this, look, SpannableStringBuilder(row.line).apply {
                    // The entry's name a little stronger than its detail; bold while something in it is new. A paragraph
                    // to read stays in the reading weight (reviewer, build 304: a notice's paragraphs, tapped by those who
                    // may change them, looked like a settings list).
                    if (!row.paragraph) setSpan(android.text.style.TypefaceSpan("sans-serif-medium"), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (row.count > 0) setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    row.time?.takeIf { it.isNotBlank() }?.let { t ->
                        append("  ·  ")
                        val start = length
                        append(t)
                        setSpan(RelativeSizeSpan(0.8f), start - 5, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(ForegroundColorSpan(if (row.count > 0) look.primary else look.dim), start - 5, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    if (!row.detail.isNullOrBlank()) {
                        append("\n")
                        val start = length
                        append(row.detail)
                        setSpan(RelativeSizeSpan(0.875f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(ForegroundColorSpan(look.dim), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                })
                // Read as one: the entry, then its detail.
                contentDescription = listOfNotNull(row.line, row.detail?.takeIf { it.isNotBlank() }).joinToString(". ")
                setTextColor(look.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
                minHeight = dp(this, 56)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                val picture = row.initials?.let { initialsBadge(this, it, look) } ?: if (row.icon != 0) iconBadge(this, row.icon, look, row.accent) else null
                if (row.onClick != null) {
                    val id = row.id
                    setOnClickListener { current<ClassicRow.Item>(id)?.onClick?.invoke() }
                    ViewCompat.replaceAccessibilityAction(this, androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                        row.clickLabel, null)
                    // An arrow for those who see that it opens (a picture only; screen readers say the click label). A
                    // paragraph opens to be changed, not to another page: no arrow, the page reads as a page; its
                    // click label ("Change this paragraph") still says it can be tapped.
                    val arrow = if (row.count > 0) countBadge(this, row.count, look) else if (row.paragraph) null
                        else androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_row_open)!!.mutate().apply {
                            setTint(look.dim)
                            setBounds(0, 0, intrinsicWidth, intrinsicHeight)
                        }
                    setCompoundDrawablesRelative(picture, null, arrow, null)
                } else {
                    setOnClickListener(null)
                    isClickable = false
                    setCompoundDrawablesRelative(picture, null, null, null)
                }
                // No compoundDrawableTintList here: setting even null re-tints the pictures and loses their colours
                // (they were drawn black, in the dark theme too; reviewer, 2026-12-21).
                compoundDrawablePadding = dp(this, if (picture != null) 14 else 8)
                card(this, position, look, clickable = row.onClick != null, top = 12, bottom = 12)
            }
            is ClassicRow.Action -> if (row.dropDown) dropDown(convertView, context, look, row.text).apply {
                isEnabled = row.enabled
                val id = row.id
                setOnClickListener { current<ClassicRow.Action>(id)?.onClick?.invoke() }
            }.parent as View else holder(convertView, context).also { (it.getChildAt(0) as Button).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
                text = row.text
                isEnabled = row.enabled
                val id = row.id
                setOnClickListener { current<ClassicRow.Action>(id)?.onClick?.invoke() }
                style(this, row.style, look)
                // The usual actions carry their sign (back, add, change...), the same on every screen; a picture only.
                val sign = actionSign(row.id)
                setCompoundDrawablesRelative(if (sign != 0) picture(this, sign, currentTextColor, 20) else null, null, null, null)
                compoundDrawablePadding = dp(this, 8)
            } }
            is ClassicRow.Toggle -> (convertView as? android.widget.CheckBox ?: android.widget.CheckBox(context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                // The box is drawn at the row's edge: moved inside its card.
                androidx.core.widget.CompoundButtonCompat.getButtonDrawable(this)?.let { box ->
                    buttonDrawable = android.graphics.drawable.InsetDrawable(box, (24 * resources.displayMetrics.density).toInt(), 0, 0, 0)
                }
            }).apply {
                // Cleared first: setting the state of a reused row must not call the previous row's action.
                setOnCheckedChangeListener(null)
                same(this, look, SpannableStringBuilder(row.text).apply {
                    if (!row.detail.isNullOrBlank()) {
                        append("\n")
                        val start = length
                        append(row.detail)
                        setSpan(RelativeSizeSpan(0.875f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(ForegroundColorSpan(look.dim), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                })
                isChecked = row.checked
                isEnabled = row.enabled
                alpha = if (row.enabled) 1f else 0.6f
                setTextColor(look.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
                buttonTintList = android.content.res.ColorStateList.valueOf(look.primary)
                minHeight = dp(this, 56)
                card(this, position, look, clickable = false, top = 10, bottom = 10, start = 8)
                val id = row.id
                setOnCheckedChangeListener { _, on -> current<ClassicRow.Toggle>(id)?.onChange(on) }
            }
            is ClassicRow.Choice -> dropDown(convertView, context, look,
                "${row.label}: ${row.options.firstOrNull { it.first == row.selected }?.second ?: look.notChosen}").apply {
                val id = row.id
                setOnClickListener {
                    val row = current<ClassicRow.Choice>(id) ?: return@setOnClickListener
                    val names = row.options.map { it.second }.toTypedArray()
                    Dialogs.builder(context)
                        .setTitle(row.label)
                        .setSingleChoiceItems(names, row.options.indexOfFirst { it.first == row.selected }) { dialog, which ->
                            dialog.dismiss()
                            row.onSelect(row.options[which].first)
                        }
                        .setNegativeButton(look.cancel, null)
                        .show()
                        .listView?.accessibilityDelegate = KeepFocusedRow()
                }
            }.parent as View
            is ClassicRow.Tiles -> tiles(convertView, parent, row, look)
            is ClassicRow.Figures -> figures(convertView, parent, row, look)
            is ClassicRow.Money -> money(convertView, parent, row, look, position)
            is ClassicRow.Chips -> chips(convertView, parent, row, look)
            is ClassicRow.Divider -> (convertView ?: View(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }).apply {
                layoutParams = android.widget.AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(this, 25))
                // The line in the middle of the row's height, across the text's width.
                val inset = dp(this, 24); val thin = dp(this, 1)
                background = android.graphics.drawable.InsetDrawable(GradientDrawable().apply {
                    setColor(look.dim); setSize(1, thin)
                }, inset, dp(this, 12), inset, dp(this, 12))
                isEnabled = false
            }
            is ClassicRow.MultiChoice -> dropDown(convertView, context, look, "${row.label}: ${chosenText(context, row)}").apply {
                val id = row.id
                setOnClickListener {
                    val row = current<ClassicRow.MultiChoice>(id) ?: return@setOnClickListener
                    val ticked = BooleanArray(row.options.size) { row.options[it].first in row.selected }
                    Dialogs.builder(context)
                        .setTitle(row.label)
                        .setMultiChoiceItems(row.options.map { it.second }.toTypedArray(), ticked) { _, which, on -> ticked[which] = on }
                        .setPositiveButton(context.getString(R.string.choice_done)) { _, _ ->
                            val now = row.options.filterIndexed { i, _ -> ticked[i] }.map { it.first }.toSet()
                            if (now != row.selected) row.onChange(now)
                        }
                        .setNegativeButton(look.cancel, null)
                        .show()
                        .listView?.accessibilityDelegate = KeepFocusedRow()
                }
            }.parent as View
        }
    }

    /** Small buttons side by side, wrapping to the next line when the screen or the text is too narrow for them. */
    private fun chips(convertView: View?, parent: ViewGroup, row: ClassicRow.Chips, look: Look): View {
        val context = parent.context
        val d = context.resources.displayMetrics.density
        val key = listOf(row.chips.map { listOf(it.id, it.label, it.icon) }, look)
        val flow = convertView as? FlowLine ?: FlowLine(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            gap = (8 * d).toInt()
            setPaddingRelative((24 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
        }
        if (flow.tag == key) return flow
        flow.tag = key
        flow.removeAllViews()
        row.chips.forEach { chip ->
            flow.addView(TextView(context).apply {
                // Found by the focus coming back, as a tile is.
                tag = "tile:${chip.id}"
                // A long email or link may break after "@", "." and "/" instead of anywhere (reviewer, 2026-12-21);
                // screen readers get the words as they are.
                text = breakable(chip.label)
                contentDescription = chip.label
                setTextColor(if (look.strong) look.text else look.primary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * look.scale)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER_VERTICAL
                minHeight = (48 * d).toInt()
                setPaddingRelative((12 * d).toInt(), (6 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
                val glyph = androidx.core.content.ContextCompat.getDrawable(context, chip.icon)!!.mutate().apply {
                    setTint(if (look.strong) look.text else look.primary)
                    val size = (18 * d * look.scale.coerceIn(1f, 1.5f)).toInt()
                    setBounds(0, 0, size, size)
                }
                setCompoundDrawablesRelative(glyph, null, null, null)
                compoundDrawablePadding = (8 * d).toInt()
                background = GradientDrawable().apply {
                    cornerRadius = 12 * d
                    setColor(look.card)
                    setStroke((if (look.strong) 2 * d else 1 * d).toInt().coerceAtLeast(1), if (look.strong) look.text else look.outline)
                }
                isFocusable = true
                isClickable = true
                ViewCompat.setAccessibilityDelegate(this, object : androidx.core.view.AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = android.widget.Button::class.java.name
                    }
                })
                val id = chip.id
                setOnClickListener { (rows.filterIsInstance<ClassicRow.Chips>().flatMap { it.chips }.firstOrNull { it.id == id } ?: chip).onClick() }
            }, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return flow
    }

    /**
     * A money entry: its picture, who or what it was for (bold) with its state and details beneath, and the amount at
     * the end; one item for screen readers, said as [ClassicRow.Money.spoken]. At large text, the amount is a line of
     * its own under the words, so nothing is squeezed.
     */
    private fun money(convertView: View?, parent: ViewGroup, row: ClassicRow.Money, look: Look, position: Int): View {
        val context = parent.context
        val d = context.resources.displayMetrics.density
        val box = convertView as? android.widget.LinearLayout ?: android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            minimumHeight = (64 * d).toInt()
            addView(TextView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; textAlignment = View.TEXT_ALIGNMENT_VIEW_START },
                android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; textAlignment = View.TEXT_ALIGNMENT_VIEW_END },
                android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val words = box.getChildAt(0) as TextView
        val amountView = box.getChildAt(1) as TextView
        val dark = android.graphics.Color.luminance(look.card) < 0.5f
        val (accent, icon, sign) = when (row.direction) {
            ClassicRow.IN -> Triple(MONEY_IN_COLOUR, R.drawable.ic_money_in, "+")
            ClassicRow.OUT -> Triple(MONEY_OUT_COLOUR, R.drawable.ic_money_out, "\u2212")
            else -> Triple(MONEY_MOVED_COLOUR, R.drawable.ic_money_transfer, "")
        }
        // Not yet counted (waiting, sent back...): the amount quieter and the state in words, so it is never taken for
        // money already in or out.
        val counted = row.state == null
        val amountColour = when {
            look.strong -> look.text
            !counted -> look.dim
            row.direction == ClassicRow.IN -> if (dark) androidx.core.graphics.ColorUtils.blendARGB(accent, android.graphics.Color.WHITE, 0.55f) else accent
            else -> look.text
        }
        val amount = sign + row.amount
        val large = look.scale * context.resources.configuration.fontScale >= 1.5f
        words.text = android.text.SpannableStringBuilder().apply {
            append(row.title, android.text.style.StyleSpan(android.graphics.Typeface.BOLD), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            row.state?.let { st ->
                append("\n")
                append(st, android.text.style.ForegroundColorSpan(if (look.strong) look.text else look.warn), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            append("\n")
            append(row.details, android.text.style.ForegroundColorSpan(look.dim), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (large) {
                append("\n")
                append(amount, android.text.style.ForegroundColorSpan(amountColour), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        words.setTextColor(look.text)
        words.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * look.scale)
        words.setLineSpacing(3 * d, 1f)
        words.setCompoundDrawablesRelative(iconBadge(words, icon, look, accent), null, null, null)
        words.compoundDrawablePadding = dp(words, 14)
        amountView.visibility = if (large) View.GONE else View.VISIBLE
        amountView.text = amount
        amountView.setTextColor(amountColour)
        amountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
        amountView.setTypeface(android.graphics.Typeface.DEFAULT, if (counted) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        amountView.setPaddingRelative(dp(amountView, 12), 0, 0, 0)
        // One item: the sentence, and what a tap does.
        box.contentDescription = row.spoken
        box.isFocusable = true
        val id = row.id
        if (row.onClick != null) {
            box.setOnClickListener { current<ClassicRow.Money>(id)?.onClick?.invoke() }
            ViewCompat.replaceAccessibilityAction(box, androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                row.clickLabel, null)
        } else { box.setOnClickListener(null); box.isClickable = false }
        card(box, position, look, clickable = row.onClick != null, top = 12, bottom = 12, start = 20)
        return box
    }

    /**
     * Key figures in cards, side by side, all as tall as the tallest; built afresh only when they change. As many in a
     * line as fit whole words (reviewer and screenshots, 2026-12-29: four across at 400 dp broke "keeping" mid-word),
     * spread evenly over the lines (four become two and two, never three and one); at large text, one under another.
     */
    private fun figures(convertView: View?, parent: ViewGroup, row: ClassicRow.Figures, look: Look): View {
        val context = parent.context
        val d = context.resources.displayMetrics.density
        val key = listOf(row, look)
        val config = context.resources.configuration
        val perLine = figuresPerLine(row.figures.map { it.label }, config.screenWidthDp, look.scale * config.fontScale)
        val block = convertView as? android.widget.LinearLayout ?: android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
        }
        if (block.tag == listOf(key, perLine)) return block
        block.tag = listOf(key, perLine)
        block.removeAllViews()
        balancedLines(row.figures, perLine).forEach { part ->
        val line = EvenLine(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        block.addView(line, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        part.forEach { f ->
            val (back, words, dim) = when {
                look.strong -> Triple(look.card, look.text, look.text)
                row.main -> Triple(look.primary, look.onPrimary, look.onPrimary)
                else -> Triple(look.card, look.text, look.dim)
            }
            // Label small, the value large and bold, the note small: one text, read in that order.
            val text = android.text.SpannableStringBuilder().apply {
                append(f.label, android.text.style.ForegroundColorSpan(dim), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                append("\n")
                val start = length
                append(f.value)
                setSpan(android.text.style.RelativeSizeSpan(if (row.main) 1.75f else 1.4f), start, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                f.note?.let { n ->
                    append("\n")
                    append(n, android.text.style.ForegroundColorSpan(dim), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            line.addView(TextView(context).apply {
                this.text = text
                setTextColor(words)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * look.scale)
                setLineSpacing(4 * d, 1f)
                setPadding((18 * d).toInt(), (16 * d).toInt(), (18 * d).toInt(), (16 * d).toInt())
                // One item for screen readers; the line breaks become pauses (", ").
                contentDescription = listOfNotNull(f.label, f.value, f.note).joinToString(", ")
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                isFocusable = true
                background = GradientDrawable().apply {
                    cornerRadius = 20 * d
                    setColor(back)
                    setStroke(if (look.strong) (2 * d).toInt() else (1 * d).toInt().coerceAtLeast(1), if (look.strong) look.text else if (row.main) back else look.line)
                }
            }, android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
            })
        }
        }
        return block
    }

    /** One line of tiles. Built afresh only when its tiles or columns change, so a tile in focus is not announced again. */
    private fun tiles(convertView: View?, parent: ViewGroup, row: ClassicRow.Tiles, look: Look): View {
        val context = parent.context
        val d = context.resources.displayMetrics.density
        val columns = row.columns.coerceAtLeast(1)
        val key = listOf(row.tiles.map { listOf(it.id, it.name, it.icon, it.accent) }, columns, look)
        val box = convertView as? android.widget.LinearLayout ?: android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            // Only room around the tiles; each tile is its own item.
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
        }
        if (box.tag == key) return box
        box.tag = key
        box.removeAllViews()
        val dark = android.graphics.Color.luminance(look.card) < 0.5f
        row.tiles.chunked(columns).forEach { line ->
            val lineView = EvenLine(context).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            // Each tile as tall as its own words need (owner, 2026-12-20: tiles sized to the line's height vanished from
            // a line not full, the last tools on Home); their common least height keeps a line even.
            line.forEach { tile -> lineView.addView(tileView(context, tile, look, dark, columns == 1),
                android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                }) }
            // The last line keeps the tiles' width: empty room fills the missing columns.
            repeat(columns - line.size) { lineView.addView(View(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO },
                android.widget.LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins((4 * d).toInt(), 0, (4 * d).toInt(), 0) }) }
            box.addView(lineView)
        }
        return box
    }

    /** One tile: its picture on a soft square of the tool's colour, its name under it (beside it in one column). */
    private fun tileView(context: Context, tile: ClassicRow.Tile, look: Look, dark: Boolean, wide: Boolean): TextView =
        TextView(context).apply {
            val d = resources.displayMetrics.density
            tag = "tile:${tile.id}"
            text = tile.name
            contentDescription = tile.detail?.let { "${tile.name}, $it" } ?: tile.name
            setTextColor(look.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * look.scale)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            // From the top in a line of tiles (reviewer, 2026-12-27): pictures level across a line even when one name takes
            // two lines; the line's common height keeps the tiles even, and no name is cut.
            gravity = if (wide) Gravity.CENTER_VERTICAL or Gravity.START else Gravity.TOP or Gravity.CENTER_HORIZONTAL
            minHeight = (if (wide) 64 * d else 100 * d).toInt()
            setPadding((10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt(), (12 * d).toInt())
            isFocusable = true
            isClickable = true
            // The newest version of the tile acts (tiles are not rebuilt when only their actions are new).
            setOnClickListener { (rows.filterIsInstance<ClassicRow.Tiles>().flatMap { it.tiles }.firstOrNull { it.id == tile.id } ?: tile).onClick() }
            ViewCompat.setAccessibilityDelegate(this, object : androidx.core.view.AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            })
            // The tool's colour, softened for the square; brighter in the dark theme; plain in high contrast.
            val glyphColor = when {
                look.strong -> look.text
                dark -> androidx.core.graphics.ColorUtils.blendARGB(tile.accent, android.graphics.Color.WHITE, 0.55f)
                else -> tile.accent
            }
            val squareColor = if (look.strong) look.card else androidx.core.graphics.ColorUtils.setAlphaComponent(tile.accent, if (dark) 0x55 else 0x22)
            val size = (44 * d * look.scale.coerceIn(1f, 1.5f)).toInt()
            val square = GradientDrawable().apply { cornerRadius = 14 * d; setColor(squareColor)
                if (look.strong) setStroke((2 * d).toInt(), look.text) }
            val glyph = androidx.core.content.ContextCompat.getDrawable(context, tile.icon)!!.mutate().apply { setTint(glyphColor) }
            val badge = android.graphics.drawable.LayerDrawable(arrayOf(square, glyph)).apply {
                val inset = size / 4
                setLayerInset(1, inset, inset, inset, inset)
                setBounds(0, 0, size, size)
            }
            if (wide) setCompoundDrawablesRelative(badge, null, null, null) else setCompoundDrawablesRelative(null, badge, null, null)
            compoundDrawablePadding = (10 * d).toInt()
            val shape = GradientDrawable().apply {
                cornerRadius = 18 * d
                setColor(look.card)
                setStroke(if (look.strong) (2 * d).toInt() else (1 * d).toInt().coerceAtLeast(1), if (look.strong) look.text else look.line)
            }
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(look.primary and 0x00FFFFFF or 0x22000000), shape, null)
        }

    /** What a choice of several says it has: All, None, up to three names, or how many. */
    private fun chosenText(context: Context, row: ClassicRow.MultiChoice): String {
        val chosen = row.options.filter { it.first in row.selected }
        return when {
            row.options.isNotEmpty() && chosen.size == row.options.size -> context.getString(R.string.choice_all)
            chosen.isEmpty() -> context.getString(R.string.choice_none)
            chosen.size <= 3 -> chosen.joinToString(", ") { it.second }
            else -> context.resources.getQuantityString(R.plurals.choice_some, chosen.size, chosen.size)
        }
    }

    /**
     * The button of a drop-down row, saying the field and its choice ("Year: 2026"), with the usual
     * arrow for people who see the screen, announced as a drop-down ("drop-down list, double tap to
     * change") so it is clear that it opens a list.
     */
    private fun dropDown(convertView: View?, context: Context, look: Look, words: String): Button =
        (holder(convertView, context).getChildAt(0) as Button).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
            text = words
            isEnabled = true
            style(this, ClassicRow.OUTLINED, look)
            // The usual sign of a list that opens, in the words' colour (2026-12-12: Android's old triangle looked out of place).
            setCompoundDrawablesRelative(null, null, picture(this, R.drawable.ic_expand, look.onTonal, 24), null)
            compoundDrawablePadding = dp(this, 8)
            ViewCompat.setAccessibilityDelegate(this, object : androidx.core.view.AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.Spinner"
                    info.addAction(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                        AccessibilityNodeInfo.ACTION_CLICK, look.change))
                }
            })
        }

    private fun textView(context: Context) = TextView(context).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        // Aligned to the page's reading side, whatever its words' letters (2026-12-21: in Dhivehi, a name in English
        // letters sat on the left under a label on the right).
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    /** A button inside a padded holder (the row), reused when the row is reused. */
    private fun holder(convertView: View?, context: Context): FrameLayout =
        convertView as? FrameLayout ?: FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            // The holder is only spacing; the button inside is the one item.
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            val d = resources.displayMetrics.density
            setPadding((16 * d).toInt(), (6 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
            addView(Button(context).apply {
                isAllCaps = false
                minHeight = (52 * d).toInt()
                // Room inside the rounded edge for a sign at the start or a drop-down's at the end.
                setPaddingRelative((20 * d).toInt(), (10 * d).toInt(), (20 * d).toInt(), (10 * d).toInt())
                gravity = Gravity.CENTER
                stateListAnimator = null
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            })
        }

    private fun style(button: Button, style: Int, look: Look) {
        val d = button.resources.displayMetrics.density
        val (fill, stroke, text) = when (style) {
            ClassicRow.FILLED -> Triple(look.primary, look.primary, look.onPrimary)
            // Calm, not alarming: the soft red of problems, with a red edge and dark red words (2026-12-12 design pass).
            ClassicRow.DANGER -> Triple(look.errorBack, look.danger, look.onErrorBack)
            ClassicRow.QUIET -> Triple(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT, look.primary)
            ClassicRow.REMOVES -> Triple(android.graphics.Color.TRANSPARENT, look.danger, look.danger)
            // Other actions are quiet (tonal), so the one main action of a page stands out (2026-11-17 review).
            else -> Triple(look.tonal, look.tonal, look.onTonal)
        }
        button.background = GradientDrawable().apply {
            cornerRadius = 26 * d
            setColor(fill)
            setStroke((1.5f * d).toInt().coerceAtLeast(1), stroke)
        }
        button.setTextColor(text)
        button.alpha = if (button.isEnabled) 1f else 0.5f
    }

    /**
     * Sets the words only when they or the look (colours, text size) differ, so an unchanged row is
     * not announced again. The look the words were drawn with is kept on the row.
     */
    private fun same(view: TextView, words: CharSequence, look: Look) {
        if (view.text?.toString() != words.toString() || view.tag != look) {
            view.text = words
            view.tag = look
        }
    }

    private fun same(view: TextView, look: Look, words: CharSequence) = same(view, words, look)

    private fun pad(view: TextView, top: Int, bottom: Int) {
        val d = view.resources.displayMetrics.density
        view.setPadding((28 * d).toInt(), (top * d).toInt(), (28 * d).toInt(), (bottom * d).toInt())
    }

    /** Rows of text, grouped on a card between headings and buttons. */
    private fun isCard(row: ClassicRow) = row is ClassicRow.Line || row is ClassicRow.Item || row is ClassicRow.Toggle || row is ClassicRow.Money

    /** A highlight (good, to look at, a problem): on a card of its own, never grouped with the rows around it. */
    private fun isHighlight(row: ClassicRow) = row is ClassicRow.Line && (row.error || row.tone != ClassicRow.PLAIN)

    /** Whether [a] and [b], one after the other, share a card. */
    private fun together(a: ClassicRow, b: ClassicRow) = isCard(a) && isCard(b) && !isHighlight(a) && !isHighlight(b)

    /**
     * Draws [view] as part of a rounded card (2026-11-17 review: the screens looked like a long settings list): rounded
     * at the top of a group and at its bottom, a thin line between rows of one card, and a ripple when [clickable].
     * Only a background and padding: nothing new is read or focused.
     */
    private fun card(view: View, position: Int, look: Look, clickable: Boolean, top: Int, bottom: Int, start: Int = 28) {
        val d = view.resources.displayMetrics.density
        val row = rows[position]
        val first = position == 0 || !together(rows[position - 1], row)
        val last = position == rows.lastIndex || !together(row, rows[position + 1])
        // A highlight's own soft colour and edge (in high contrast, the page's colour and a stronger edge). Waiting and
        // nothing-yet are states, not warnings (reviewer, 2026-12-30: an empty chats list looked like a problem in amber):
        // a plain card of their own, their sign and words saying it.
        val (fill, edge) = (row as? ClassicRow.Line)?.takeIf { isHighlight(it) }?.let { l -> when {
            l.error -> look.errorBack to look.onErrorBack
            l.tone == ClassicRow.GOOD -> look.goodBack to look.good
            l.tone == ClassicRow.WARN -> look.warnBack to look.warn
            else -> look.card to null
        } } ?: (look.card to null)
        val side = (12 * d).toInt()
        val gapTop = if (first) (6 * d).toInt() else 0
        val gapBottom = if (last) (6 * d).toInt() else 0
        val r = 18 * d
        fun shape(color: Int) = GradientDrawable().apply {
            cornerRadii = floatArrayOf(if (first) r else 0f, if (first) r else 0f, if (first) r else 0f, if (first) r else 0f,
                if (last) r else 0f, if (last) r else 0f, if (last) r else 0f, if (last) r else 0f)
            setColor(color)
        }
        val layers = mutableListOf<android.graphics.drawable.Drawable>(shape(fill).apply {
            if (edge != null) setStroke(dp(view, if (look.strong) 2 else 1), edge)
        })
        // Paragraphs one after another read as a page: no line between them.
        fun isParagraph(r: ClassicRow) = (r as? ClassicRow.Line)?.paragraph == true || (r as? ClassicRow.Item)?.paragraph == true
        val ruled = !last && !(isParagraph(row) && isParagraph(rows[position + 1]))
        val drawn = android.graphics.drawable.LayerDrawable(layers.toTypedArray().let { base ->
            if (!ruled) base else base + GradientDrawable().apply { setColor(look.line) }
        })
        if (ruled) {
            drawn.setLayerGravity(1, Gravity.BOTTOM)
            drawn.setLayerHeight(1, 1)
            drawn.setLayerInsetStart(1, (16 * d).toInt())
            drawn.setLayerInsetEnd(1, (16 * d).toInt())
        }
        val inset = android.graphics.drawable.InsetDrawable(drawn, side, gapTop, side, gapBottom)
        view.background = if (clickable) android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(look.primary and 0x00FFFFFF or 0x22000000), inset,
            android.graphics.drawable.InsetDrawable(shape(android.graphics.Color.WHITE), side, gapTop, side, gapBottom)) else inset
        view.setPaddingRelative((start * d).toInt(), (top * d).toInt() + gapTop, (28 * d).toInt(), (bottom * d).toInt() + gapBottom)
    }

    private fun dp(view: View, value: Int) = (value * view.resources.displayMetrics.density).toInt()

    /** [icon] in [color], [size] dp, growing with the app's text size up to half again: a picture beside words. */
    private fun picture(view: TextView, icon: Int, color: Int, size: Int): android.graphics.drawable.Drawable {
        val px = (dp(view, size) * (look?.scale ?: 1f).coerceIn(1f, 1.5f)).toInt()
        return androidx.core.content.ContextCompat.getDrawable(view.context, icon)!!.mutate().apply {
            setTint(color)
            setBounds(0, 0, px, px)
        }
    }

    /**
     * The sign of the usual actions, by the id every screen gives them ("back", "add", "change"...), so the same action
     * looks the same everywhere (2026-12-12 design pass); 0 for none.
     */
    private fun actionSign(id: String): Int = when (id) {
        "back" -> R.drawable.ic_action_back
        "add", "new" -> R.drawable.ic_action_add
        "remove", "remove-yes" -> R.drawable.ic_action_delete
        "change", "write" -> R.drawable.ic_action_edit
        "share" -> R.drawable.ic_action_share
        "save", "done", "approve" -> R.drawable.ic_action_done
        "retry" -> R.drawable.ic_action_retry
        "export" -> R.drawable.ic_action_export
        "import" -> R.drawable.ic_action_import
        "setup", "manage" -> R.drawable.ic_action_settings
        else -> 0
    }

    /**
     * An item's picture in a soft circle, as Home's tools (2026-11-17 review: text-only cards looked plain). It grows
     * with the app's text size, up to half again, so very large text keeps room for the words.
     */
    private fun iconBadge(view: TextView, icon: Int, look: Look, accent: Int = 0): android.graphics.drawable.Drawable {
        val size = (dp(view, 44) * look.scale.coerceIn(1f, 1.5f)).toInt()
        val (glyphColor, circleColor) = badgeColours(look, accent)
        val glyph = androidx.core.content.ContextCompat.getDrawable(view.context, icon)!!.mutate().apply { setTint(glyphColor) }
        val circle = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(circleColor)
            if (look.strong && accent != 0) setStroke(dp(view, 2), look.text) }
        return android.graphics.drawable.LayerDrawable(arrayOf(circle, glyph)).apply {
            val inset = size / 4
            setLayerInset(1, inset, inset, inset, inset)
            setBounds(0, 0, size, size)
        }
    }

    /**
     * A person's initials in a circle of a colour of their own (the same name, the same colour every time), as messaging
     * apps show people without a photo.
     */
    private fun initialsBadge(view: TextView, initials: String, look: Look): android.graphics.drawable.Drawable {
        val size = (dp(view, 44) * look.scale.coerceIn(1f, 1.5f)).toInt()
        val hue = (initials.hashCode().mod(360)).toFloat()
        val dark = android.graphics.Color.luminance(look.card) < 0.5f
        val fill = when {
            look.strong -> look.card
            dark -> android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.45f))
            else -> android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.22f, 0.96f))
        }
        val ink = when {
            look.strong -> look.text
            dark -> android.graphics.Color.WHITE
            else -> android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.85f, 0.42f))
        }
        return TextCircle(initials.take(2).uppercase(), fill, ink, if (look.strong) look.text else 0, dp(view, 2).toFloat(), size * 0.36f, size)
    }

    /** How many are new, in a small pill of the main colour at the row's end. */
    private fun countBadge(view: TextView, count: Int, look: Look): android.graphics.drawable.Drawable {
        val text = if (count > 99) "99+" else count.toString()
        val height = (dp(view, 24) * look.scale.coerceIn(1f, 1.5f)).toInt()
        val width = maxOf(height, (height * (0.45f + 0.32f * text.length)).toInt())
        return TextCircle(text, look.primary, look.onPrimary, 0, 0f, height * 0.58f, height, width)
    }

    /** Text centred in a round shape: initials and counts drawn as pictures (screen readers read the row's words). */
    private class TextCircle(private val text: String, fill: Int, ink: Int, edge: Int, edgeWidth: Float, textSize: Float,
                             private val h: Int, private val w: Int = h) : android.graphics.drawable.Drawable() {
        private val back = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill }
        private val line = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = edge; style = android.graphics.Paint.Style.STROKE; strokeWidth = edgeWidth }
        private val pen = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; this.textSize = textSize; textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) }
        private val hasEdge = edge != 0 && edgeWidth > 0
        init { setBounds(0, 0, w, h) }
        override fun draw(canvas: android.graphics.Canvas) {
            val r = android.graphics.RectF(bounds)
            canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, back)
            if (hasEdge) canvas.drawRoundRect(r.apply { inset(line.strokeWidth / 2, line.strokeWidth / 2) }, r.height() / 2, r.height() / 2, line)
            canvas.drawText(text, bounds.exactCenterX(), bounds.exactCenterY() - (pen.descent() + pen.ascent()) / 2, pen)
        }
        override fun getIntrinsicWidth() = w
        override fun getIntrinsicHeight() = h
        override fun setAlpha(alpha: Int) { back.alpha = alpha; pen.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java", ReplaceWith("PixelFormat.TRANSLUCENT", "android.graphics.PixelFormat"))
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    /**
     * A picture's colour and its circle's: the theme's soft pair, or [accent] as Home's tiles have it (softened behind,
     * brighter in the dark theme, plain in high contrast), so each tool and setting is told apart by more than words.
     */
    private fun badgeColours(look: Look, accent: Int): Pair<Int, Int> {
        if (accent == 0) return look.onTonal to look.tonal
        val dark = android.graphics.Color.luminance(look.card) < 0.5f
        return when {
            look.strong -> look.text to look.card
            dark -> androidx.core.graphics.ColorUtils.blendARGB(accent, android.graphics.Color.WHITE, 0.55f) to
                androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0x55)
            else -> accent to androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0x22)
        }
    }


}

/**
 * Keeps the row a screen reader is on for that row while the list scrolls (owner, 2026-12-05: scrolling back with
 * TalkBack sometimes landed on or read a button instead of moving on, on Home and in long drop-down lists). The cause:
 * Android's list reuses a row that scrolls out of sight to draw another one coming in; the screen reader's focus stays
 * on the reused row, which now shows other words, so it reads them out (often a button) and its place in the list is
 * lost. A row marked as in use ("transient state") is kept aside and not reused, so the focus stays with its own item.
 * Set on our lists and on the drop-downs' lists; only the one focused row is ever kept.
 */
internal class KeepFocusedRow : View.AccessibilityDelegate() {
    private var held: View? = null

    override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: android.view.accessibility.AccessibilityEvent): Boolean {
        when (event.eventType) {
            android.view.accessibility.AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED -> if (held !== child) {
                // The row left before may be out of the list now, so its "cleared" never arrives: let it go here.
                release()
                held = child
                child.setHasTransientState(true)
            }
            android.view.accessibility.AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED -> if (held === child) release()
        }
        return super.onRequestSendAccessibilityEvent(host, child, event)
    }

    private fun release() {
        held?.setHasTransientState(false)
        held = null
    }
}

/**
 * [items] in lines of at most [most], as even as can be, each line filling the width (reviewer, 2026-12-31: a third
 * figure took half a line, the other half empty): four in lines of three are two and two, three in lines of two are
 * two, then one across the whole width.
 */
internal fun <T> balancedLines(items: List<T>, most: Int): List<List<T>> {
    if (items.isEmpty()) return emptyList()
    val lines = (items.size + most - 1) / most
    val base = items.size / lines
    val extra = items.size % lines
    var at = 0
    return (0 until lines).map { i -> val n = base + if (i < extra) 1 else 0; items.subList(at, at + n).also { at += n } }
}
