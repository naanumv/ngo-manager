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
    val node = onNode(androidx.compose.ui.test.hasText(label) and androidx.compose.ui.test.hasClickAction())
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
