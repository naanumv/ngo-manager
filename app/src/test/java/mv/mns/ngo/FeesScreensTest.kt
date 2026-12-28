package mv.mns.ngo

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Fee
import mv.mns.ngo.data.FeeMath
import mv.mns.ngo.data.FeePayment
import mv.mns.ngo.data.FeeSettings
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.fees.FeeEditPage
import mv.mns.ngo.ui.fees.FeesListPage
import mv.mns.ngo.ui.fees.MemberFeesPage
import mv.mns.ngo.ui.fees.RecordPaymentPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Fees' screens (owner, 2026-12-19): who is behind first, a member's fee card with Record a payment, recording that
 * works out the periods and the amount, and setting a fee up. Each screen is also saved as a picture
 * (build/test-screens) to be looked at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class FeesScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val fee = Fee("f1", "Membership fee", 10000, Fee.MONTHLY, "2027-01-01")
    private val settings = FeeSettings("MVR", listOf(fee))
    private val aishath = Person("p1", "Aishath Ali", joinedOn = "2026-05-01")
    private val ahmed = Person("p2", "Ahmed Naseem", joinedOn = "2026-05-01")
    private val paid = FeePayment("a1", "p2", "Ahmed Naseem", "f1", "2027-01-01", 6, 60000, "2027-01-03", recordedByName = "Treasurer")

    private fun tap(words: String) = compose.onNode(hasText(words) and hasClickAction()).also { runCatching { it.performScrollTo() } }.performClick()

    private fun picture(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bitmap)) }
        File("build/test-screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun theList_saysWhoIsBehindAndByHowMuch_first() {
        compose.setContent { NgoTheme { FeesListPage(settings, listOf(aishath, ahmed), listOf(paid), { "" }, "2027-03-15", null, null,
            setsUp = true, returnTo = null, onOpen = {}, onSetup = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), "1 member is behind, owing 300.00 MVR in all." in rows)
        assertTrue(rows.toString(), rows.any { it.startsWith("Aishath Ali") && "Behind by 3 months: 300.00 MVR" in it })
        // Ahmed paid ahead: not among those behind.
        assertTrue(rows.none { it.startsWith("Ahmed Naseem") })
        picture("fees-list")
    }

    @Test
    fun aMembersCard_showsTheirStandingAndPayments() {
        var recorded: String? = null
        compose.setContent { NgoTheme { MemberFeesPage(ahmed, settings, listOf(paid), "", "2027-03-15", null, busy = false, returnTo = null,
            onRecord = { recorded = it }, onCancel = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(compose.classicHeading("Membership fee"))
        assertTrue(rows.toString(), rows.any { it.startsWith("100.00 MVR a month. Paid up to") })
        assertTrue(rows.toString(), rows.any { it.startsWith("600.00 MVR on") && "6 months" in it })
        picture("fees-member")
        compose.tapRow("Record a payment: Membership fee")
        assertEquals("f1", recorded)
    }

    @Test
    fun recording_worksOutThePeriodsAndTheAmount() {
        val standing = FeeMath.standing(fee, emptyList(), aishath.joinedOn, "", "2027-03-15")
        var saved: FeePayment? = null
        compose.setContent { NgoTheme { RecordPaymentPage(aishath, fee, "MVR", standing, "2027-03-15", null, busy = false, notice = null,
            onSave = { p, _ -> saved = p }, onBack = {}) } }
        compose.onNode(hasText(": 300.00 MVR.", substring = true)).assertExists()
        picture("fees-record")
        compose.type("How many months it pays for", "4")
        compose.onNode(hasText(": 400.00 MVR.", substring = true)).assertExists()
        tap("Record the payment")
        assertEquals(4, saved!!.periods)
        assertEquals(40000L, saved!!.amount)
        assertEquals("2027-01-01", saved!!.from)
    }

    @Test
    fun aNewFee_needsANameAndAnAmount() {
        var saved: Fee? = null
        compose.setContent { NgoTheme { FeeEditPage(null, null, "2027-01-01", busy = false, notice = null, onSave = { saved = it }, onBack = {}) } }
        picture("fees-new")
        tap("Save the fee")
        assertTrue(saved == null)
        compose.onNode(hasText("Give the fee a name.")).assertExists()
        compose.type("Name of the fee", "Class fee")
        compose.type("Amount each time", "25.50")
        tap("Every week")
        tap("Save the fee")
        assertEquals(Fee("", "Class fee", 2550, Fee.WEEKLY, "2027-01-01"), saved)
    }

    @org.junit.Test
    fun aMembersFeePaymentHasAReceiptAsAPdf() {
        // Owner, 2026-12-28: "my receipts", kept or shared from one's own fee card.
        val pdf = mv.mns.ngo.ui.fees.feeReceiptPdf("Receipt", listOf("Receipt number: AB12CD34", "Received from: Aminath Ali", "Amount: 100.00 MVR"),
            mv.mns.ngo.data.OrgLook(), "BVISM")
        org.junit.Assert.assertEquals("%PDF", String(pdf.copyOfRange(0, 4)))
    }
}
