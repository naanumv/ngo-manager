package mv.mns.ngo.ui

import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView

/**
 * A long list as Android's own ListView instead of a Compose list. The scrolling test (build 81,
 * owner with Jieshuo and TalkBack, 2026-10-25) showed Compose lists barely move after a two-finger
 * swipe passed on by the screen reader (0 to 11 rows, with or without our accessibility extras),
 * while Android's own list moved 133 rows and felt like the apps that scroll well. Tried first on
 * History; the other long lists follow once it is proven.
 *
 * Each row is one item for screen readers: [line] first, then [detail] (smaller, dimmer), as one
 * text, the way readAsOne reads Compose rows. Rows keep their [id], so a live update keeps the
 * list where it is. Text follows the app's text size (Settings) and its colours, including high
 * contrast.
 */
@Composable
fun <T> ClassicList(items: List<T>, id: (T) -> String, line: (T) -> String, detail: (T) -> String?, modifier: Modifier = Modifier) {
    val text = MaterialTheme.colorScheme.onSurface.toArgb()
    val dim = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val background = MaterialTheme.colorScheme.background.toArgb()
    val divider = MaterialTheme.colorScheme.outlineVariant.toArgb()
    val scale = Display.textScale
    AndroidView(
        modifier = modifier,
        factory = { context ->
            ListView(context).apply {
                adapter = RowsAdapter<T>()
                // Rows are read, not opened: no tap feedback, no selection colour.
                selector = ColorDrawable(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = true
            }
        },
        update = { list ->
            list.setBackgroundColor(background)
            list.divider = ColorDrawable(divider)
            list.dividerHeight = 1
            @Suppress("UNCHECKED_CAST")
            (list.adapter as RowsAdapter<T>).show(items, id, line, detail, text, dim, scale)
        }
    )
}

private class RowsAdapter<T> : BaseAdapter() {
    private var items: List<T> = emptyList()
    private var id: (T) -> String = { it.toString() }
    private var line: (T) -> String = { it.toString() }
    private var detail: (T) -> String? = { null }
    private var text = 0
    private var dim = 0
    private var scale = 1f

    fun show(items: List<T>, id: (T) -> String, line: (T) -> String, detail: (T) -> String?, text: Int, dim: Int, scale: Float) {
        this.items = items; this.id = id; this.line = line; this.detail = detail
        this.text = text; this.dim = dim; this.scale = scale
        notifyDataSetChanged()
    }

    override fun getCount() = items.size
    override fun getItem(position: Int): T = items[position]
    // Stable ids: the list stays on the same entry when a live update adds one above it.
    override fun hasStableIds() = true
    override fun getItemId(position: Int): Long = id(items[position]).hashCode().toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView as? TextView ?: TextView(parent.context).apply {
            val density = resources.displayMetrics.density
            setPadding((16 * density).toInt(), (10 * density).toInt(), (16 * density).toInt(), (10 * density).toInt())
            minHeight = (56 * density).toInt()
            typeface = Typeface.DEFAULT
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        val item = items[position]
        val first = line(item)
        val second = detail(item)
        view.text = SpannableStringBuilder(first).apply {
            if (!second.isNullOrBlank()) {
                append("\n")
                val start = length
                append(second)
                setSpan(RelativeSizeSpan(0.875f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(dim), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        // Read as one: the entry, then when (the same order as before).
        view.contentDescription = listOfNotNull(first, second?.takeIf { it.isNotBlank() }).joinToString(". ")
        view.setTextColor(text)
        // Body text (16) times the app's own text size, on top of the phone's (sp).
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        return view
    }
}
