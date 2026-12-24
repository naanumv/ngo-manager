package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Note
import mv.mns.ngo.data.NotesSource
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.ui.notes.NoteOpen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoteParagraphTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aParagraphOpensToBeChanged() {
        val app = FirebaseApp.initializeApp(compose.activity, FirebaseOptions.Builder().setApplicationId("1:1:android:1").setProjectId("t").setApiKey("k").build(), "notes-test")
        val source = NotesSource(FirebaseFirestore.getInstance(app))
        val note = Note("n1", "Plan", "First paragraph here, call 7771234.\n\n---\n\nSecond paragraph here.\n\nThird one with https://bvism.mv and a@b.mv", author = "me@x.mv")
        compose.setContent { NgoTheme { NoteOpen("org", Actor("u", "me@x.mv"), "Me", note, emptyList(), source, startNotice = mv.mns.ngo.ui.Notice(R.string.note_saved, isError = false), onRemoved = {}, onBack = {}) } }
        compose.tapRow("Second paragraph here.")
        assertTrue(compose.activity.window.decorView.let { findText(it) })
    }

    private fun findText(v: android.view.View): Boolean = when (v) {
        is android.widget.EditText -> v.text.toString() == "Second paragraph here."
        is android.view.ViewGroup -> (0 until v.childCount).any { findText(v.getChildAt(it)) }
        else -> false
    }
}
