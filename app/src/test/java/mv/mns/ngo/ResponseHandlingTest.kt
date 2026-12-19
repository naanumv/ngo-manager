package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.NoticeResponse
import mv.mns.ngo.data.Responding
import mv.mns.ngo.data.ResponseHandling
import mv.mns.ngo.ui.notices.ResponsePage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A response followed up as at an office (owner, 2026-12-18): where it stands, who handles it, and taking it on. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ResponseHandlingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val one = NoticeResponse("aishath@x.mv", "Aishath Ali", emptyList(), emptyMap(), "2026-12-19")

    @Test
    fun aResponseSaysWhereItStands_andCanBeTakenOn() {
        var taken = false
        var status: String? = null
        compose.setContent { NgoTheme { ResponsePage(one, Responding(), null, onOpenFile = {}, onBack = {},
            handling = ResponseHandling(ResponseHandling.HANDLING, "mariyam@x.mv", "Mariyam"), myEmail = "me@x.mv",
            onStatus = { status = it }, onTake = { taken = true }) } }
        val rows = compose.classicRows()
        assertTrue(compose.classicHeading("Where it stands"))
        assertTrue(rows.toString(), "Being handled by Mariyam." in rows)
        compose.tapRow("I will handle it")
        assertTrue(taken)
        compose.chooseFromRow("Status", "Done")
        assertEquals(ResponseHandling.DONE, status)
    }

    @Test
    fun theOneHandlingItIsNotOfferedToTakeItAgain() {
        compose.setContent { NgoTheme { ResponsePage(one, Responding(), null, onOpenFile = {}, onBack = {},
            handling = ResponseHandling(ResponseHandling.HANDLING, "me@x.mv", "Me"), myEmail = "me@x.mv", onStatus = {}, onTake = {}) } }
        assertTrue(compose.classicRows().none { it == "I will handle it" })
    }
}
