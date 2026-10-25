package mv.mns.ngo.ui

import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.AbsListView
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import mv.mns.ngo.R
import kotlin.math.abs

/*
 * Scrolling test (owner, 2026-10-25): scrolling feels sticky and heavy with Jieshuo and TalkBack,
 * and History built only near the screen did not help. Rather than guess again, the same long
 * list is built four ways, so the owner feels which one scrolls like the apps that scroll well,
 * and each list reports what really arrived: a finger swipe (screen readers pass two-finger
 * swipes through as a finger) or a screen reader's scroll action, how fast the finger moved, the
 * speed the app measured from it (it decides how far a fling goes), and how many rows moved.
 * The real screens change only once this shows the cause. Not translated: a test for the owner.
 */

private const val ROWS = 300
private val rows = (1..ROWS).map { "Row $it. bvism2010@gmail.com changed the record of Member $it. 20 Oct 2026, 10:05." }

/** What happened while scrolling one list. Speeds are in dp a second, as the finger saw them. */
private class Stats {
    var swipes by mutableIntStateOf(0)
    var fingerSpeed by mutableIntStateOf(0)
    var measuredSpeed by mutableIntStateOf(0)
    var swipeRows by mutableIntStateOf(0)
    var readerScrolls by mutableIntStateOf(0)
    var readerRows by mutableIntStateOf(0)

    // Bookkeeping, not shown.
    var down = false
    var lastFingerAt = 0L
    var gestureStartRow = 0
    var readerStartRow = 0
    var lastMoveAt = 0L

    fun reset() { swipes = 0; fingerSpeed = 0; measuredSpeed = 0; swipeRows = 0; readerScrolls = 0; readerRows = 0 }

    /** The list moved to [row] at [now]: after a swipe (still flinging), or with no finger: a screen reader's scroll. */
    fun moved(row: Int, now: Long) {
        if (!down && now - lastFingerAt > 1500) {
            if (now - lastMoveAt > 400) { readerScrolls++; readerStartRow = row }
            readerRows = abs(row - readerStartRow)
        } else {
            swipeRows = abs(row - gestureStartRow)
        }
        lastMoveAt = now
    }
}

@Composable
fun ScrollTestScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var way by rememberSaveable { mutableStateOf("now") }
    val stats = remember(way) { Stats() }
    // Not a Page: Page scrolls as a whole, and here each list must scroll by itself below the top part.
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(stringResource(R.string.scroll_test_heading), style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() })
            DropDownChoice(
                stringResource(R.string.scroll_test_way),
                listOf(
                    "now" to stringResource(R.string.scroll_test_now),
                    "plain" to stringResource(R.string.scroll_test_plain),
                    "lazy" to stringResource(R.string.scroll_test_lazy),
                    "classic" to stringResource(R.string.scroll_test_classic)
                ),
                way
            ) { way = it }
            // Read on demand (not announced): saying it on every move would interrupt the scrolling.
            Text(
                stringResource(R.string.scroll_test_result, stats.swipes, stats.fingerSpeed, stats.measuredSpeed, stats.swipeRows,
                    stats.readerScrolls, stats.readerRows),
                style = MaterialTheme.typography.bodyLarge
            )
            OutlinedButton(onClick = { stats.reset() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.scroll_test_reset))
            }
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.settings_close))
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (way) {
                "classic" -> ClassicList(stats)
                "lazy" -> LazyRows(stats)
                else -> ColumnRows(stats, asNow = way == "now")
            }
        }
    }
}

/** Watches the finger without taking it: swipes still reach the list exactly as before. */
private fun Modifier.watchFinger(stats: Stats, currentRow: () -> Int): Modifier = pointerInput(stats) {
    awaitPointerEventScope {
        val tracker = VelocityTracker()
        var startY = 0f
        var startAt = 0L
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull() ?: continue
            when (event.type) {
                PointerEventType.Press -> {
                    stats.down = true
                    stats.gestureStartRow = currentRow()
                    tracker.resetTracking()
                    startY = change.position.y
                    startAt = change.uptimeMillis
                    tracker.addPosition(change.uptimeMillis, change.position)
                }
                PointerEventType.Move -> tracker.addPosition(change.uptimeMillis, change.position)
                PointerEventType.Release -> {
                    tracker.addPosition(change.uptimeMillis, change.position)
                    stats.down = false
                    stats.lastFingerAt = android.os.SystemClock.uptimeMillis()
                    val millis = (change.uptimeMillis - startAt).coerceAtLeast(1)
                    val travelled = abs(change.position.y - startY)
                    // Only real swipes count, not taps.
                    if (travelled > 24.dp.toPx()) {
                        stats.swipes++
                        stats.fingerSpeed = (travelled / millis * 1000 / density).toInt()
                        stats.measuredSpeed = (abs(tracker.calculateVelocity().y) / density).toInt()
                    }
                }
            }
        }
    }
}

/** Rows in one scrolling column: [asNow] as our screens are built (rounded group, each row read as one), or plain lines. */
@Composable
private fun ColumnRows(stats: Stats, asNow: Boolean) {
    val state = rememberScrollState()
    var rowHeight by remember { mutableIntStateOf(1) }
    fun row() = state.value / rowHeight.coerceAtLeast(1)
    LaunchedEffect(state) { snapshotFlow { row() }.collect { stats.moved(it, android.os.SystemClock.uptimeMillis()) } }
    Column(
        Modifier.fillMaxSize().watchFinger(stats) { row() }.verticalScroll(state).padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        if (asNow) {
            Section {
                rows.forEachIndexed { index, text ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .then(if (index == 0) Modifier.onSizeChanged { rowHeight = it.height } else Modifier)
                            .readAsOne(text).padding(horizontal = 16.dp, vertical = 10.dp)
                    ) { Text(text, style = MaterialTheme.typography.bodyLarge) }
                }
            }
        } else {
            rows.forEachIndexed { index, text ->
                Text(
                    text, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp)
                        .then(if (index == 0) Modifier.onSizeChanged { rowHeight = it.height } else Modifier)
                )
            }
        }
    }
}

/** Only the rows near the screen are built (as History since build 74). */
@Composable
private fun LazyRows(stats: Stats) {
    val state: LazyListState = rememberLazyListState()
    LaunchedEffect(state) { snapshotFlow { state.firstVisibleItemIndex }.collect { stats.moved(it, android.os.SystemClock.uptimeMillis()) } }
    androidx.compose.foundation.lazy.LazyColumn(
        state = state,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        modifier = Modifier.fillMaxSize().watchFinger(stats) { state.firstVisibleItemIndex }
    ) {
        rowsInSection(rows, key = { index, _ -> "r$index" }) { text ->
            Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).readAsOne(text).padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/**
 * Android's own list (ListView), as most classic Android apps scroll: its own fling physics and
 * accessibility. It reports screen reader scroll actions exactly, as they arrive.
 */
@Composable
private fun ClassicList(stats: Stats) {
    val textColor = MaterialTheme.colorScheme.onBackground
    val density = LocalDensity.current.density
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            ListView(context).apply {
                adapter = object : ArrayAdapter<String>(context, android.R.layout.simple_list_item_1, rows) {
                    override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                        (super.getView(position, convertView, parent) as TextView).apply {
                            setTextColor(android.graphics.Color.argb((textColor.alpha * 255).toInt(), (textColor.red * 255).toInt(),
                                (textColor.green * 255).toInt(), (textColor.blue * 255).toInt()))
                        }
                }
                setOnScrollListener(object : AbsListView.OnScrollListener {
                    override fun onScrollStateChanged(view: AbsListView, scrollState: Int) = Unit
                    override fun onScroll(view: AbsListView, first: Int, visible: Int, total: Int) =
                        stats.moved(first, android.os.SystemClock.uptimeMillis())
                })
                var tracker: android.view.VelocityTracker? = null
                var startY = 0f
                var startAt = 0L
                setOnTouchListener { _, e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            stats.down = true
                            stats.gestureStartRow = firstVisiblePosition
                            tracker = android.view.VelocityTracker.obtain().also { it.addMovement(e) }
                            startY = e.y; startAt = e.eventTime
                        }
                        MotionEvent.ACTION_MOVE -> tracker?.addMovement(e)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            tracker?.addMovement(e)
                            stats.down = false
                            stats.lastFingerAt = android.os.SystemClock.uptimeMillis()
                            val travelled = abs(e.y - startY)
                            if (travelled > 24 * density) {
                                stats.swipes++
                                stats.fingerSpeed = (travelled / (e.eventTime - startAt).coerceAtLeast(1) * 1000 / density).toInt()
                                tracker?.computeCurrentVelocity(1000)
                                stats.measuredSpeed = (abs(tracker?.yVelocity ?: 0f) / density).toInt()
                            }
                            tracker?.recycle(); tracker = null
                        }
                    }
                    false // the list still scrolls as always
                }
                accessibilityDelegate = object : View.AccessibilityDelegate() {
                    override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean {
                        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                            stats.lastFingerAt = 0 // so the move is counted as the screen reader's
                        }
                        return super.performAccessibilityAction(host, action, args)
                    }
                }
            }
        }
    )
}

/**
 * Rows that look like one [Section] (rounded group with dividers), each built only when near the
 * screen. [key] gives each row a lasting identity, so a live update never moves focus to another
 * row.
 */
private fun <T> LazyListScope.rowsInSection(items: List<T>, key: (Int, T) -> String, row: @Composable ColumnScope.(T) -> Unit) {
    itemsIndexed(items, key = { index, item -> key(index, item) }) { index, item ->
        val first = index == 0
        val last = index == items.lastIndex
        val shape = RoundedCornerShape(
            topStart = if (first) 20.dp else 0.dp, topEnd = if (first) 20.dp else 0.dp,
            bottomStart = if (last) 20.dp else 0.dp, bottomEnd = if (last) 20.dp else 0.dp
        )
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth()
                    .padding(bottom = if (last) 12.dp else 0.dp)
                    .clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest, shape)
            ) {
                if (!first) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(item)
            }
        }
    }
}
