package mv.mns.ngo.ui

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * What a field is for; decides the keyboard, autofill and whether the text is hidden. [Lines] takes
 * several lines, for example a pasted list; Enter starts a new line.
 */
enum class InputKind { Text, Words, Email, Phone, Number, Link, Password, Lines }

/** Lets a screen move focus into a field, for example to the first one with a mistake. */
class InputFocus {
    internal var view: EditText? = null

    /** Where the cursor is in the field, or null when there is no field yet. */
    fun cursor(): Int? = view?.selectionStart?.takeIf { it >= 0 }

    /** The field's text as it is now (it may be ahead of the screen's copy while a change is being made). */
    fun text(): String? = view?.text?.toString()

    /**
     * Puts [text] in place of [from]..[to] in the field itself, as typing does, and the cursor right
     * after it. Replacing the whole text instead made screen readers start reading from the
     * beginning again (owner, 2026-10-27). False when there is no field yet.
     */
    fun insert(from: Int, to: Int, text: String): Boolean {
        val field = view ?: return false
        val editable = field.text ?: return false
        val start = from.coerceIn(0, editable.length)
        editable.replace(start, to.coerceIn(start, editable.length), text)
        field.setSelection((start + text.length).coerceAtMost(editable.length))
        return true
    }

    fun request(showKeyboard: Boolean = false) {
        val field = view ?: return
        field.requestFocus()
        // Screen readers follow accessibility focus, so it is moved to the field as well.
        field.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        if (showKeyboard) {
            field.context.getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0)
        }
    }
}

/**
 * A one-line text field that every screen reader names, not only TalkBack.
 *
 * Why Android's own EditText and not Compose's text field: Compose's field has no real "hint" for
 * screen readers. TalkBack copes with what Compose provides, but other screen readers such as
 * Jieshuo read it as an unnamed "edit box" (tested on a phone, 2026-10-19). Android's EditText with
 * a hint is what every screen reader has supported for years, so it is used here, styled to match
 * the rest of the app. The hint holds the label and any help (drawn invisibly inside the field;
 * the visible label and help are around it; the label is read on its own once the field holds text, when the hint
 * is no longer read), and the error is reported as the field's error.
 * Separate help text next to the field was read in the wrong place by Jieshuo, so it is not used.
 *
 * [onNext]: the keyboard shows "Next" and calls it; without it the keyboard shows "Done" and calls
 * [onDone]. [below] is drawn under the field, for example a "Show password" button.
 */
@Composable
fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    kind: InputKind = InputKind.Text,
    error: String? = null,
    help: String? = null,
    enabled: Boolean = true,
    showSecret: Boolean = false,
    focus: InputFocus? = null,
    onNext: (() -> Unit)? = null,
    onDone: () -> Unit = {},
    below: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val look = FieldLook(
        text = colors.onSurface.toArgb(),
        fill = colors.surface.toArgb(),
        outline = colors.outline.toArgb(),
        focused = colors.primary.toArgb(),
        error = colors.error.toArgb()
    )
    // The listeners are made once with the view; they read the latest values from here.
    val latest = remember { Latest() }
    latest.value = value
    // What screen readers hear as the field's name: the label, then the help if there is one.
    val spoken = if (help != null) "$label. $help" else label
    latest.label = spoken
    latest.error = error
    latest.onValueChange = onValueChange
    latest.onNext = onNext
    latest.onDone = onDone
    latest.look = look

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Seen on screen. An empty field's question is its hint, so screen readers hear it once, with the field; but
        // a hint is not read once the field holds text (owner, 2026-12-03: a field with 10 in it said only "10"), so
        // then the question is read here, just before the field, as its own stop.
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (error != null) colors.error else colors.onSurface,
            modifier = Modifier.padding(horizontal = 4.dp).then(if (value.isEmpty()) Modifier.clearAndSetSemantics {} else Modifier)
        )
        AndroidView(
            factory = { context -> newField(context, latest) },
            update = { field ->
                focus?.view = field
                // The help goes into the hint, so every screen reader hears it once, with its field.
                field.hint = spoken
                if (field.text.toString() != value) {
                    field.setText(value)
                    field.setSelection(value.length)
                }
                val type = inputTypeFor(kind, showSecret)
                if (field.inputType != type) {
                    // Set before the type: the type decides whether the field may wrap lines. A long text grows with its
                    // words, so the page scrolls past it (owner, 2026-12-16: a 12-line box scrolled inside itself, and
                    // changing a long post seemed stuck on its words).
                    field.maxLines = if (kind == InputKind.Lines) Int.MAX_VALUE else 1
                    field.inputType = type
                    // A password type switches to a fixed-width font; keep the normal one.
                    field.typeface = Typeface.DEFAULT
                    field.setSelection(field.text.length)
                }
                field.imeOptions = if (onNext != null) EditorInfo.IME_ACTION_NEXT else EditorInfo.IME_ACTION_DONE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    when (kind) {
                        InputKind.Email -> field.setAutofillHints(View.AUTOFILL_HINT_EMAIL_ADDRESS)
                        InputKind.Password -> field.setAutofillHints(View.AUTOFILL_HINT_PASSWORD)
                        InputKind.Phone -> field.setAutofillHints(View.AUTOFILL_HINT_PHONE)
                        else -> field.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                    }
                }
                field.isEnabled = enabled
                field.alpha = if (enabled) 1f else 0.6f
                field.setTextColor(look.text)
                // Android's own field follows the phone's text size; the app's own size is added here.
                val size = 16f * Display.textScale
                if (field.textSize != TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, field.resources.displayMetrics)) {
                    field.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
                }
                field.background = look.background(field, error != null)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        )
        when {
            // Read out when it appears, by any screen reader; the field also carries it as its error.
            error != null -> StatusText(error, isError = true, modifier = Modifier.padding(horizontal = 4.dp))
            // Only for the eyes: screen readers hear it from the field's hint.
            help != null -> Text(
                help,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp).clearAndSetSemantics {}
            )
        }
        below?.invoke()
    }
}

private class Latest {
    var value = ""
    var label = ""
    var error: String? = null
    var onValueChange: (String) -> Unit = {}
    var onNext: (() -> Unit)? = null
    var onDone: () -> Unit = {}
    var look: FieldLook? = null
}

private class FieldLook(val text: Int, val fill: Int, val outline: Int, val focused: Int, val error: Int) {
    fun background(field: View, hasError: Boolean): GradientDrawable {
        val dp = field.resources.displayMetrics.density
        return GradientDrawable().apply {
            cornerRadius = 8 * dp
            setColor(fill)
            when {
                hasError -> setStroke((2 * dp).toInt(), error)
                field.isFocused -> setStroke((2 * dp).toInt(), focused)
                // High contrast: a thicker outline, so the field is easy to find.
                else -> setStroke(((if (Display.highContrast) 2 else 1) * dp).toInt(), outline)
            }
        }
    }
}

private fun inputTypeFor(kind: InputKind, showSecret: Boolean): Int = when (kind) {
    InputKind.Phone -> InputType.TYPE_CLASS_PHONE
    InputKind.Number -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
    else -> InputType.TYPE_CLASS_TEXT or when (kind) {
        InputKind.Words -> InputType.TYPE_TEXT_FLAG_CAP_WORDS
        InputKind.Email -> InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        InputKind.Link -> InputType.TYPE_TEXT_VARIATION_URI
        InputKind.Lines -> InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        InputKind.Password ->
            if (showSecret) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD
        else -> InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
}

private fun newField(context: Context, latest: Latest): EditText = EditText(context).apply {
    // The screen keeps the text (so it survives rotation); the view must not restore an old copy.
    isSaveEnabled = false
    maxLines = 1
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f) // follows the phone's font size
    val dp = resources.displayMetrics.density
    setPadding((16 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
    // The hint is the field's name for screen readers; the visible label is drawn above instead.
    setHintTextColor(AndroidColor.TRANSPARENT)
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            val text = s?.toString().orEmpty()
            if (text != latest.value) latest.onValueChange(text)
        }
    })
    setOnEditorActionListener { _, actionId, _ ->
        when (actionId) {
            EditorInfo.IME_ACTION_NEXT -> { latest.onNext?.invoke(); true }
            EditorInfo.IME_ACTION_DONE -> { latest.onDone(); true }
            else -> false
        }
    }
    setOnFocusChangeListener { view, _ -> latest.look?.let { view.background = it.background(view, latest.error != null) } }
    accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) info.hintText = latest.label
            info.isContentInvalid = latest.error != null
            info.error = latest.error
        }
    }
}
