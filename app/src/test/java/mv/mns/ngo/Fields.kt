package mv.mns.ngo

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule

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
