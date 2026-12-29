package mv.mns.ngo

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

// Test helpers for the app's text fields (Android EditText inside the screens).

/** The text field whose name for screen readers (its hint) is [name], possibly followed by help. */
fun AndroidComposeTestRule<*, out ComponentActivity>.field(name: String): EditText {
    waitForIdle()
    return findFields(activity.window.decorView).firstOrNull { val hint = it.hint?.toString(); hint == name || hint?.startsWith("$name. ") == true }
        ?: error("No field named \"$name\". Fields: " + findFields(activity.window.decorView).map { it.hint })
}

/** Types into the field named [name], as a person would. */
fun AndroidComposeTestRule<*, out ComponentActivity>.type(name: String, text: String) {
    val target = field(name)
    runOnUiThread { target.setText(text) }
    waitForIdle()
}

/** What a screen reader is told about the field: its name, its error, whether it hides its text. */
fun EditText.forScreenReaders() = createAccessibilityNodeInfo()

private fun findFields(view: View): List<EditText> = when (view) {
    is EditText -> listOf(view)
    is ViewGroup -> (0 until view.childCount).flatMap { findFields(view.getChildAt(it)) }
    else -> emptyList()
}

/**
 * Opens the drop-down named [label] and chooses [item] in Android's list, as a person would
 * (null: closes the list). Returns the words the list offered, to check them.
 */
fun androidx.compose.ui.test.junit4.ComposeTestRule.chooseFromDropDown(label: String, item: String?): List<String> {
    val node = onNode(dropDownNamed(label))
    // Drop-downs in a page's fixed top part are not inside the scrolling part.
    runCatching { node.performScrollTo() }
    node.performClick()
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.AlertDialog
    val list = dialog.listView
    val words = (0 until list.adapter.count).map { list.adapter.getItem(it).toString() }
    if (item != null) {
        val index = words.indexOf(item)
        check(index >= 0) { "No \"$item\" in $words" }
        list.performItemClick(list.adapter.getView(index, null, list), index, index.toLong())
    } else dialog.dismiss()
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    waitForIdle()
    return words
}

/**
 * Opens the drop-down with tick boxes named [label], ticks or unticks [items] as a person would,
 * and presses Done. Returns the words the list offered.
 */
fun androidx.compose.ui.test.junit4.ComposeTestRule.tickInDropDown(label: String, vararg items: String): List<String> {
    val node = onNode(dropDownNamed(label))
    runCatching { node.performScrollTo() }
    node.performClick()
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.AlertDialog
    val list = dialog.listView
    val words = (0 until list.adapter.count).map { list.adapter.getItem(it).toString() }
    items.forEach { item ->
        val index = words.indexOf(item)
        check(index >= 0) { "No \"$item\" in $words" }
        list.performItemClick(list.adapter.getView(index, null, list), index, index.toLong())
    }
    dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    waitForIdle()
    return words
}

// Helpers for screens whose rows are Android's own list (ui/ClassicList.kt).

/** The page's list of rows (Android's ListView). */
fun AndroidComposeTestRule<*, out ComponentActivity>.classicList(): android.widget.ListView {
    waitForIdle()
    fun find(v: View): android.widget.ListView? = when (v) {
        is android.widget.ListView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
        else -> null
    }
    return find(activity.window.decorView) ?: error("No list on the screen")
}

/** Each row as a screen reader says it (a row's lines read as one; a button by its words), in order. */
fun AndroidComposeTestRule<*, out ComponentActivity>.classicRows(): List<String> {
    val list = classicList()
    return (0 until list.adapter.count).map { readRow(list.adapter.getView(it, null, list)) }
}

/** The tiles of a row of tiles (each a button said by its name). */
internal fun tilesIn(view: View): List<android.widget.TextView> = when {
    view is android.widget.TextView && (view.tag as? String)?.startsWith("tile:") == true -> listOf(view)
    view is ViewGroup -> (0 until view.childCount).flatMap { tilesIn(view.getChildAt(it)) }
    else -> emptyList()
}

private fun readRow(view: View): String = when {
    tilesIn(view).isNotEmpty() -> tilesIn(view).joinToString(", ") { it.text.toString() }
    // A row said as one item (a money entry): what screen readers say.
    view is ViewGroup && view.contentDescription != null -> view.contentDescription.toString()
    // The first words in it (figures come in lines of cards: the first card's).
    view is ViewGroup -> firstText(view)?.text?.toString().orEmpty()
    else -> readText(view)
}

private fun firstText(view: View): android.widget.TextView? = when (view) {
    is android.widget.TextView -> view
    is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { firstText(view.getChildAt(it)) }
    else -> null
}

private fun readText(view: View): String = when (view) {
    is android.widget.TextView -> (view.contentDescription ?: view.text).toString()
    else -> ""
}

/** Whether the row said as [text] is a heading. */
fun AndroidComposeTestRule<*, out ComponentActivity>.classicHeading(text: String): Boolean {
    val list = classicList()
    return (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }
        .any { readRow(it) == text && androidx.core.view.ViewCompat.isAccessibilityHeading(it) }
}

/** Presses the row (or its button) said as [text], or starting with it. */
fun AndroidComposeTestRule<*, out ComponentActivity>.tapRow(text: String) {
    val list = classicList()
    val views = (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }
    // A tile is pressed by its own name.
    views.flatMap { tilesIn(it) }.firstOrNull { it.text.toString() == text }?.let { tile ->
        runOnUiThread { tile.performClick() }
        waitForIdle()
        return
    }
    val view = views.firstOrNull { readRow(it) == text } ?: views.firstOrNull { readRow(it).startsWith(text) }
    if (view == null) {
        // Back is at the top of the page, outside the list (redesign, 2026-12-20).
        runCatching { onNode(androidx.compose.ui.test.hasText(text) and androidx.compose.ui.test.hasClickAction()).performClick() }
            .getOrElse { error("No row \"$text\". Rows: " + classicRows()) }
        waitForIdle()
        return
    }
    // A button's holder passes the press to its button; a row that is pressed itself (a money entry) takes it.
    runOnUiThread { (if (view is ViewGroup && !view.hasOnClickListeners()) view.getChildAt(0) else view).performClick() }
    waitForIdle()
}

/** Opens the choice row starting with [label] and chooses [item] in Android's list. */
fun AndroidComposeTestRule<*, out ComponentActivity>.chooseFromRow(label: String, item: String) {
    tapRow(label)
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.AlertDialog
    val list = dialog.listView
    val words = (0 until list.adapter.count).map { list.adapter.getItem(it).toString() }
    val index = words.indexOf(item)
    check(index >= 0) { "No \"$item\" in $words" }
    list.performItemClick(list.adapter.getView(index, null, list), index, index.toLong())
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    waitForIdle()
}

/** The tick box row whose words start with [text]. */
fun AndroidComposeTestRule<*, out ComponentActivity>.classicCheckBox(text: String): android.widget.CheckBox {
    val list = classicList()
    return (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }
        .filterIsInstance<android.widget.CheckBox>().firstOrNull { it.text.startsWith(text) }
        ?: error("No tick box \"$text\". Rows: " + classicRows())
}

/** The row (not a button) whose words start with [text]. */
fun AndroidComposeTestRule<*, out ComponentActivity>.classicItem(text: String): View {
    val list = classicList()
    return (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }
        .firstOrNull { it !is ViewGroup && readRow(it).startsWith(text) } ?: error("No row \"$text\". Rows: " + classicRows())
}

/** A drop-down said as one, "Field: choice" (see ChoiceButton). */
fun dropDownNamed(label: String) = androidx.compose.ui.test.SemanticsMatcher("drop-down \"$label\"") { node ->
    node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }
        ?.any { it.startsWith("$label: ") } == true
} and androidx.compose.ui.test.hasClickAction()
