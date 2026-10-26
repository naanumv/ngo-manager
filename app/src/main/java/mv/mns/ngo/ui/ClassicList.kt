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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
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

    /** A line of text. [error]: in the error colour; [live]: said when it appears or changes. */
    data class Line(override val id: String, val text: String, val error: Boolean = false, val live: Boolean = false) : ClassicRow

    /** An entry: [line], then [detail] (smaller), read as one; [onClick] opens or acts on it. */
    data class Item(
        override val id: String,
        val line: String,
        val detail: String? = null,
        val clickLabel: String? = null,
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

    companion object {
        const val OUTLINED = 0
        const val FILLED = 1
        const val DANGER = 2
    }
}

/**
 * A page whose [top] (heading and main action, Compose) stays in place, with [rows] below it in
 * Android's own list. [focusId]: the row focus returns to (for example the member just closed).
 */
@Composable
fun ClassicPage(top: @Composable ColumnScope.() -> Unit, rows: List<ClassicRow>, focusId: String? = null) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(), content = top)
        }
        ClassicList(rows, focusId, Modifier.fillMaxWidth().weight(1f))
    }
}

/** The colours and sizes a list's rows are drawn with, taken from the app's theme and settings. */
private data class Look(
    val text: Int, val dim: Int, val error: Int, val primary: Int, val onPrimary: Int, val outline: Int,
    val danger: Int, val onDanger: Int, val scale: Float, val change: String, val notChosen: String, val cancel: String
)

@Composable
fun ClassicList(rows: List<ClassicRow>, focusId: String? = null, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val look = Look(
        c.onBackground.toArgb(), c.onSurfaceVariant.toArgb(), c.error.toArgb(), c.primary.toArgb(), c.onPrimary.toArgb(),
        c.outline.toArgb(), c.error.toArgb(), c.onError.toArgb(), Display.textScale,
        stringResource(R.string.choice_change), stringResource(R.string.field_not_chosen), stringResource(R.string.cancel)
    )
    val background = c.background.toArgb()
    val divider = c.outlineVariant.toArgb()
    AndroidView(
        modifier = modifier,
        factory = { context ->
            ListView(context).apply {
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
            list.divider = ColorDrawable(divider)
            list.dividerHeight = 1
            (list.adapter as RowsAdapter).show(rows, look)
            // Focus back on the row the person came from, once per return.
            if (focusId != null && list.tag != focusId) {
                val position = rows.indexOfFirst { it.id == focusId }
                if (position >= 0) {
                    list.tag = focusId
                    list.setSelection(position)
                    list.post {
                        list.getChildAt(position - list.firstVisiblePosition)
                            ?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
                    }
                }
            } else if (focusId == null) list.tag = null
        }
    )
}

private class RowsAdapter : BaseAdapter() {
    private var rows: List<ClassicRow> = emptyList()
    private var look: Look? = null

    fun show(rows: List<ClassicRow>, look: Look) {
        this.rows = rows
        this.look = look
        notifyDataSetChanged()
    }

    override fun getCount() = rows.size
    override fun getItem(position: Int) = rows[position]
    // Stable ids: the list stays on the same row when a live update adds one above it.
    override fun hasStableIds() = true
    override fun getItemId(position: Int): Long = rows[position].id.hashCode().toLong()
    override fun getViewTypeCount() = 6
    override fun getItemViewType(position: Int) = when (rows[position]) {
        is ClassicRow.Heading -> 0
        is ClassicRow.Line -> 1
        is ClassicRow.Item -> 2
        is ClassicRow.Action -> if ((rows[position] as ClassicRow.Action).dropDown) 4 else 3
        is ClassicRow.Choice, is ClassicRow.MultiChoice -> 4
        is ClassicRow.Toggle -> 5
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val look = look!!
        val context = parent.context
        return when (val row = rows[position]) {
            is ClassicRow.Heading -> (convertView as? TextView ?: textView(context).also {
                it.typeface = Typeface.DEFAULT_BOLD
                ViewCompat.setAccessibilityHeading(it, true)
            }).apply {
                text = row.text
                setTextColor(look.primary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * look.scale)
                pad(this, top = 16, bottom = 6)
            }
            is ClassicRow.Line -> (convertView as? TextView ?: textView(context)).apply {
                text = row.text
                setTextColor(if (row.error) look.error else look.dim)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
                ViewCompat.setAccessibilityLiveRegion(this,
                    if (row.live) ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE else ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE)
                pad(this, top = 10, bottom = 10)
            }
            is ClassicRow.Item -> (convertView as? TextView ?: textView(context)).apply {
                text = SpannableStringBuilder(row.line).apply {
                    if (!row.detail.isNullOrBlank()) {
                        append("\n")
                        val start = length
                        append(row.detail)
                        setSpan(RelativeSizeSpan(0.875f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(ForegroundColorSpan(look.dim), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                // Read as one: the entry, then its detail.
                contentDescription = listOfNotNull(row.line, row.detail?.takeIf { it.isNotBlank() }).joinToString(". ")
                setTextColor(look.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
                minHeight = dp(this, 56)
                pad(this, top = 10, bottom = 10)
                val click = row.onClick
                if (click != null) {
                    setOnClickListener { click() }
                    ViewCompat.replaceAccessibilityAction(this, androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                        row.clickLabel, null)
                    setBackgroundResource(rippleBackground(context))
                } else {
                    setOnClickListener(null)
                    isClickable = false
                    background = null
                }
            }
            is ClassicRow.Action -> if (row.dropDown) dropDown(convertView, context, look, row.text).apply {
                isEnabled = row.enabled
                setOnClickListener { row.onClick() }
            }.parent as View else holder(convertView, context).also { (it.getChildAt(0) as Button).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
                text = row.text
                isEnabled = row.enabled
                setOnClickListener { row.onClick() }
                style(this, row.style, look)
            } }
            is ClassicRow.Toggle -> (convertView as? android.widget.CheckBox ?: android.widget.CheckBox(context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }).apply {
                // Cleared first: setting the state of a reused row must not call the previous row's action.
                setOnCheckedChangeListener(null)
                text = SpannableStringBuilder(row.text).apply {
                    if (!row.detail.isNullOrBlank()) {
                        append("\n")
                        val start = length
                        append(row.detail)
                        setSpan(RelativeSizeSpan(0.875f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(ForegroundColorSpan(look.dim), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                isChecked = row.checked
                isEnabled = row.enabled
                alpha = if (row.enabled) 1f else 0.6f
                setTextColor(look.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * look.scale)
                buttonTintList = android.content.res.ColorStateList.valueOf(look.primary)
                minHeight = dp(this, 56)
                val d = resources.displayMetrics.density
                setPadding((12 * d).toInt(), (10 * d).toInt(), (20 * d).toInt(), (10 * d).toInt())
                setOnCheckedChangeListener { _, on -> row.onChange(on) }
            }
            is ClassicRow.Choice -> dropDown(convertView, context, look,
                "${row.label}: ${row.options.firstOrNull { it.first == row.selected }?.second ?: look.notChosen}").apply {
                setOnClickListener {
                    val names = row.options.map { it.second }.toTypedArray()
                    android.app.AlertDialog.Builder(context)
                        .setTitle(row.label)
                        .setSingleChoiceItems(names, row.options.indexOfFirst { it.first == row.selected }) { dialog, which ->
                            dialog.dismiss()
                            row.onSelect(row.options[which].first)
                        }
                        .setNegativeButton(look.cancel, null)
                        .show()
                }
            }.parent as View
            is ClassicRow.MultiChoice -> dropDown(convertView, context, look, "${row.label}: ${chosenText(context, row)}").apply {
                setOnClickListener {
                    val ticked = BooleanArray(row.options.size) { row.options[it].first in row.selected }
                    android.app.AlertDialog.Builder(context)
                        .setTitle(row.label)
                        .setMultiChoiceItems(row.options.map { it.second }.toTypedArray(), ticked) { _, which, on -> ticked[which] = on }
                        .setPositiveButton(context.getString(R.string.choice_done)) { _, _ ->
                            val now = row.options.filterIndexed { i, _ -> ticked[i] }.map { it.first }.toSet()
                            if (now != row.selected) row.onChange(now)
                        }
                        .setNegativeButton(look.cancel, null)
                        .show()
                }
            }.parent as View
        }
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
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, android.R.drawable.arrow_down_float, 0)
            compoundDrawableTintList = android.content.res.ColorStateList.valueOf(look.primary)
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
                gravity = Gravity.CENTER
                stateListAnimator = null
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            })
        }

    private fun style(button: Button, style: Int, look: Look) {
        val d = button.resources.displayMetrics.density
        val (fill, stroke, text) = when (style) {
            ClassicRow.FILLED -> Triple(look.primary, look.primary, look.onPrimary)
            ClassicRow.DANGER -> Triple(look.danger, look.danger, look.onDanger)
            else -> Triple(android.graphics.Color.TRANSPARENT, look.outline, look.primary)
        }
        button.background = GradientDrawable().apply {
            cornerRadius = 26 * d
            setColor(fill)
            setStroke((1.5f * d).toInt().coerceAtLeast(1), stroke)
        }
        button.setTextColor(text)
        button.alpha = if (button.isEnabled) 1f else 0.5f
    }

    private fun pad(view: TextView, top: Int, bottom: Int) {
        val d = view.resources.displayMetrics.density
        view.setPadding((20 * d).toInt(), (top * d).toInt(), (20 * d).toInt(), (bottom * d).toInt())
    }

    private fun dp(view: View, value: Int) = (value * view.resources.displayMetrics.density).toInt()

    private fun rippleBackground(context: Context): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
        return value.resourceId
    }
}
