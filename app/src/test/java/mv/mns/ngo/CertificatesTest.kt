package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Certificate
import mv.mns.ngo.data.CertificatesSource
import mv.mns.ngo.data.Certificates
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.certificates.CertificatePage
import mv.mns.ngo.ui.certificates.GiveCertificatePage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Certificates (owner, 2026-12-18): numbered, checked by their number however it is typed, filled in from what they
 * are for, kept as given and only ever cancelled with a reason.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CertificatesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun tap(words: String) = compose.onNode(hasText(words) and hasClickAction()).also { runCatching { it.performScrollTo() } }.performClick()

    @Test
    fun aNumberIsReadHoweverItIsTyped_andKeptAsOneRecord() {
        assertEquals("2026/14", Certificates.numberTyped(" 2026 / 14 "))
        assertEquals("2026/14", Certificates.numberTyped("2026-014"))
        assertNull(Certificates.numberTyped("14"))
        assertNull(Certificates.numberTyped("twenty"))
        assertEquals("2026-14", Certificates.idOf("2026/14"))
    }

    @Test
    fun aCertificateIsReadBackAsWritten() {
        val c = Certificate("2026-3", "2026/3", Certificates.PLACE, "p1", "Aishath Ali", "a@x.mv", "Certificate of Achievement",
            "for winning first place in the Quran competition", "2026-12-18", Certificates.FROM_ACTIVITY, "a1", "Quran competition",
            listOf("President" to "Ahmed"), DocDesign(mv.mns.ngo.data.Looks.MODERN), "v1")
        assertEquals(c, CertificatesSource.read(c.id, CertificatesSource.write(c)))
        assertFalse(CertificatesSource.write(c)["cancelled"] as Boolean)
    }

    @Test
    fun givingFillsTheTitleAndWordsFromWhatItIsFor_andTheGiverMayChangeThem() {
        var given: Triple<String, String, String>? = null
        compose.setContent { NgoTheme { GiveCertificatePage("Aishath Ali", listOf("Braille workshop", "Treasurer"), busy = false, notice = null,
            onGive = { k, t, w -> given = Triple(k, t, w) }, onBack = {}, startKind = Certificates.COURSE, startAbout = "Braille class") } }
        assertEquals("Certificate of Completion", compose.field("Title").text.toString())
        assertEquals("for completing Braille class", compose.field("The words under the name").text.toString())
        compose.type("The words under the name", "for completing the Braille class with distinction")
        tap("Give the certificate")
        assertEquals(Triple(Certificates.COURSE, "Certificate of Completion", "for completing the Braille class with distinction"), given)
    }

    private val c = Certificate("2026-1", "2026/1", Certificates.TOOK_PART, "p1", "Aishath Ali", "", "Certificate of Participation",
        "for taking part in the Braille workshop", "2026-12-18")

    @Test
    fun cancellingAsksWhy_andIsNotOfferedToOthers() {
        var reason: String? = null
        compose.setContent { NgoTheme { CertificatePage(c, OrgLook(), "BVISM", canCancel = true, busy = false, notice = null,
            onCancel = { reason = it }, onBack = {}) } }
        tap("Cancel this certificate")
        compose.onNode(hasText("Cancel it") and hasClickAction()).assertIsNotEnabled()
        compose.type("Why it is cancelled", "Given to the wrong person")
        tap("Cancel it")
        assertEquals("Given to the wrong person", reason)
    }

    @Test
    fun theGivenOneIsSharedAndCheckedAsItWas_andACancelledOneSaysSo() {
        compose.setContent { NgoTheme { CertificatePage(c.copy(cancelled = true, cancelReason = "Wrong person"), OrgLook(), "BVISM", canCancel = true,
            busy = false, notice = null, onCancel = {}, onBack = {}) } }
        compose.onNodeWithText("Cancelled: Wrong person").assertExists()
        compose.onNode(hasText("Share as PDF") and hasClickAction()).assertExists()
        compose.onNode(hasText("Cancel this certificate")).assertDoesNotExist()
    }
}
