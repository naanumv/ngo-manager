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
import mv.mns.ngo.data.CertificateSettings
import mv.mns.ngo.data.CertificateWords
import mv.mns.ngo.data.Certificates
import mv.mns.ngo.data.CertificatesSource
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
 * Certificates (owner, 2026-12-18): numbered, checked by their number however it is typed; their words from each
 * kind's standard words with blanks filled for each person; each kind its own permission; kept as given and only ever
 * cancelled with a reason.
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
        val c = Certificate("2026-3", "2026/3", Certificates.PLACE, "This is to certify that", "p1", "Aishath Ali", "a@x.mv", "Certificate of Achievement",
            "has won first place in the Quran competition.", "2026-12-18", Certificates.FROM_ACTIVITY, "a1", "Quran competition",
            listOf("President" to "Ahmed"), DocDesign(mv.mns.ngo.data.Looks.MODERN), "v1")
        assertEquals(c, CertificatesSource.read(c.id, CertificatesSource.write(c)))
        assertFalse(CertificatesSource.write(c)["cancelled"] as Boolean)
    }

    @Test
    fun theWordsFillTheirBlanks_andLeaveOutAPartWhoseBlankIsEmpty() {
        val t = "has successfully completed {about}[, held {dates}][, with grade {grade}]."
        assertEquals("has successfully completed the Braille class, held March - June 2026, with grade A.",
            CertificateWords.fill(t, mapOf("about" to "the Braille class", "dates" to "March - June 2026", "grade" to "A")))
        assertEquals("has successfully completed the Braille class.", CertificateWords.fill(t, mapOf("about" to "the Braille class")))
        assertEquals("in appreciation of valuable contribution to the walk.",
            CertificateWords.fill("in appreciation of valuable contribution[ as {role}] to {about}.", mapOf("about" to "the walk", "role" to " ")))
    }

    @Test
    fun eachKindIsItsOwnPermission() {
        assertEquals("certificates.place", Certificates.permissionFor(Certificates.PLACE))
        assertEquals(listOf(Certificates.TOOK_PART, Certificates.PLACE),
            Certificates.kindsGiven { it in setOf("certificates.tookPart", "certificates.place") })
    }

    @Test
    fun givingFillsTheStandardWords_eachPersonsOwnGradeShown_andTheGiverMayChangeThem() {
        var given: List<Any>? = null
        compose.setContent { NgoTheme { GiveCertificatePage("Aishath Ali", listOf(Certificates.COURSE), CertificateSettings(), listOf("Braille class"),
            busy = false, notice = null, onGive = { k, o, t, w, v -> given = listOf(k, o, t, w, v) }, onBack = {},
            start = mapOf("about" to "the Braille class"), first = mapOf("grade" to "A")) } }
        assertEquals("Certificate of Completion", compose.field("Title").text.toString())
        compose.onNodeWithText("It will read: This is to certify that [name] has successfully completed the Braille class, with grade A.").assertExists()
        compose.type("When", "March - June 2026")
        tap("Give the certificate")
        val g = given!!
        assertEquals(Certificates.COURSE, g[0])
        assertEquals("This is to certify that", g[1])
        assertEquals("has successfully completed {about}[, held {dates}][, with grade {grade}].", g[3])
        assertEquals("March - June 2026", (g[4] as Map<*, *>)["dates"])
    }

    @Test
    fun theOrganisationsOwnWordsAreUsed_whenItHasWrittenThem() {
        compose.setContent { NgoTheme { GiveCertificatePage("Ali", listOf(Certificates.TOOK_PART), CertificateSettings(
            templates = mapOf(Certificates.TOOK_PART to "for joining {about}.")), emptyList(), busy = false, notice = null,
            onGive = { _, _, _, _, _ -> }, onBack = {}, start = mapOf("about" to "the walk")) } }
        compose.onNodeWithText("It will read: This is to certify that [name] for joining the walk.").assertExists()
    }

    private val c = Certificate("2026-1", "2026/1", Certificates.TOOK_PART, "This is to certify that", "p1", "Aishath Ali", "",
        "Certificate of Participation", "has taken part in the Braille workshop.", "2026-12-18")

    @Test
    fun cancellingAsksWhy() {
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
    fun aCancelledOneSaysSo_andCannotBeCancelledAgain() {
        compose.setContent { NgoTheme { CertificatePage(c.copy(cancelled = true, cancelReason = "Wrong person"), OrgLook(), "BVISM", canCancel = true,
            busy = false, notice = null, onCancel = {}, onBack = {}) } }
        compose.onNodeWithText("Cancelled: Wrong person").assertExists()
        compose.onNode(hasText("Share as PDF") and hasClickAction()).assertExists()
        compose.onNode(hasText("Cancel this certificate")).assertDoesNotExist()
    }
}
