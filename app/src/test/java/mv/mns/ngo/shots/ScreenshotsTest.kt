package mv.mns.ngo.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.classicList
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.home.HomeTool
import mv.mns.ngo.ui.home.HomeWaiting
import mv.mns.ngo.ui.home.MainFrame
import mv.mns.ngo.ui.home.MainSection
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Pictures of the built screens for the reviewer, written to build/screenshots (they check nothing). One example
 * organisation throughout: 2 payments waiting for approval, the same on Home, Inbox and Finance. The waiting line uses
 * the app's own texts, so it is in Dhivehi on the Dhivehi pictures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ScreenshotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val person = SignedInPerson("aminath@bvism.mv", "Aminath Ali", emailConfirmed = true)
    private val bvism = Membership("org_bvism", "BVISM", owner = true, status = Membership.Status.Open)
    private val tools = listOf("members" to R.string.members_heading, "groups" to R.string.groups_heading, "classes" to R.string.classes_heading,
        "finance" to R.string.finance_heading, "activities" to R.string.activities_heading, "notices" to R.string.notices_heading,
        "tasks" to R.string.tasks_heading, "reports" to R.string.reports_heading, "access" to R.string.access_heading, "history" to R.string.history_heading)
        .map { (id, title) -> HomeTool(id, title, R.string.people_entry_detail) {} }

    // One example organisation: two bank accounts, money in and out this year, two payments waiting.
    private val bank = FinanceAccount("bml", "BML current", bank = "BML", opening = 12_000_000, openingDate = "2026-01-01")
    private val cash = FinanceAccount("cash", "Cash box", cash = true, opening = 100_000, openingDate = "2026-01-01")
    private val entries = listOf(
        FinanceEntry("e1", FinanceEntry.IN, "2026-12-14", "bml", listOf(EntryLine(4_500_000, "@grant")), contactName = "Ministry of Social Affairs"),
        FinanceEntry("e2", FinanceEntry.OUT, "2026-12-16", "bml", listOf(EntryLine(2_230_000, "@supplies", "Awareness camps")), contactName = "Island Print"),
        FinanceEntry("e3", FinanceEntry.OUT, "2026-12-19", "bml", listOf(EntryLine(150_000, "@meals", "Awareness camps")), status = FinanceEntry.WAITING, contactName = "Ever Fresh"),
        FinanceEntry("e4", FinanceEntry.OUT, "2026-12-20", "cash", listOf(EntryLine(60_000, "@travel")), status = FinanceEntry.WAITING, contactName = "Addu Taxi"))

    @androidx.compose.runtime.Composable
    private fun waiting() = listOf(HomeWaiting("waiting_finance", pluralStringResource(R.plurals.finance_inbox, 2, 2), stringResource(R.string.finance_inbox_detail)) {})

    /** An example logo (the organisation's own is used in the app): a round seal with its initial. */
    private val logo: Bitmap = Bitmap.createBitmap(132, 132, Bitmap.Config.ARGB_8888).apply {
        val c = Canvas(this)
        c.drawCircle(66f, 66f, 64f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F4AA8.toInt() })
        c.drawCircle(66f, 66f, 52f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFC94A.toInt(); style = Paint.Style.STROKE; strokeWidth = 6f })
        c.drawText("B", 66f, 88f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 64f; textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD })
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bmp)) }
        File("build/screenshots").apply { mkdirs() }.resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The page's list moved down to [row] (the first row whose words start so), as a person scrolling would. */
    private fun scrollTo(row: String) {
        val list = compose.classicList()
        val at = (0 until list.adapter.count).first { mv.mns.ngo.ui.findText(list.adapter.getItem(it) as mv.mns.ngo.ui.ClassicRow)?.startsWith(row) == true }
        compose.runOnUiThread { list.setSelection(at) }
    }

    private fun notificationsDone(done: Boolean) = RuntimeEnvironment.getApplication().getSharedPreferences("notifications", 0).edit().putBoolean("offer_done", done).commit()

    private fun home(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) {
        MainFrame(MainSection.HOME, {}, inboxCount = 2) {
            mv.mns.ngo.ui.home.OrganisationHomeScreen(person, bvism, tools = tools, waiting = waiting(), onProfile = {}, logoGiven = logo)
        } } }

    @Test fun a01_home() { notificationsDone(true); home(); shot("01 Home") }
    @Test fun a02_homeNotificationsOffer() { notificationsDone(false); home(); shot("02 Home, the notifications offer (compact)") }
    @Test fun a03_homeDark() { notificationsDone(true); home(dark = true); shot("03 Home, dark") }
    @Test @Config(qualifiers = "dv-w390dp-h844dp-xxhdpi") fun a04_homeDhivehi() { notificationsDone(true); home(); shot("04 Home, Dhivehi") }
    @Test fun a05_homeLargest() { notificationsDone(true); RuntimeEnvironment.setFontScale(2f); home(); shot("05 Home, text at 200 percent") }
    @Test fun a06_homeLargestTools() { notificationsDone(true); RuntimeEnvironment.setFontScale(2f); home(); scrollTo("Members"); shot("06 Home, text at 200 percent, scrolled to the tools") }

    private fun tools(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) { MainFrame(MainSection.TOOLS, {}, inboxCount = 2) {
        mv.mns.ngo.ui.home.ToolsPage(tools, "BVISM", onOrgProfile = {}) } } }
    @Test fun a07_tools() { tools(); shot("07 Tools") }
    @Test fun a08_toolsDark() { tools(dark = true); shot("08 Tools, dark") }

    private fun me() = compose.setContent { NgoTheme { MainFrame(MainSection.ME, {}, inboxCount = 2) {
        mv.mns.ngo.ui.home.MePage(person, bvism, mv.mns.ngo.ui.home.MeActions(onMyDetails = {}, onCertificates = {}, onOrgSettings = {}, onSwitch = {})) } } }
    @Test fun a09_me() { me(); shot("09 Me") }
    @Test fun a10_meSettings() { me(); scrollTo("Appearance"); shot("10 Me, its settings") }
    @Test @Config(qualifiers = "dv-w390dp-h844dp-xxhdpi") fun a11_meDhivehiLarge() { RuntimeEnvironment.setFontScale(1.5f); me(); shot("11 Me, Dhivehi, text at 150 percent") }

    @Test fun a12_orgSettings() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.OrgSettingsPage("BVISM", mv.mns.ngo.ui.home.OrgSettingsActions(onProfile = {}, onFeatures = {}, onLook = {},
            onAccess = {}, onSignatures = {}, onHistory = {}, onClearTests = {}), onBack = {}) } }
        shot("12 Organisation settings")
    }

    private fun finance(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) {
        mv.mns.ngo.ui.finance.FinanceHome(FinanceSettings(listOf(bank, cash)), entries, true, true, false, null, null, {}, {}, {}, {}, {}) } }
    @Test fun a13_finance() { finance(); shot("13 Finance") }
    @Test fun a14_financeScrolled() { finance(); scrollTo("Accounts"); shot("14 Finance, scrolled: accounts and newest entries") }
    @Test fun a15_financeDark() { finance(dark = true); shot("15 Finance, dark") }
    @Test fun a16_financeLargest() { RuntimeEnvironment.setFontScale(2f); finance(); shot("16 Finance, text at 200 percent") }
    @Test @Config(qualifiers = "dv-w390dp-h844dp-xxhdpi") fun a17_financeDhivehi() { finance(); shot("17 Finance, Dhivehi") }

    @Test fun a18_access() {
        val treasurer = mv.mns.ngo.data.Position("p1", "Treasurer", listOf(Permission.ViewFinance.id, Permission.RecordFinance.id))
        val entry = mv.mns.ngo.data.AccessEntry("ali@bvism.mv", true, false, Permission.withIncluded(listOf(
            Permission.ViewFinance.id, Permission.RecordFinance.id, Permission.ViewHistory.id)), position = "p1", extras = listOf(Permission.ViewHistory.id))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.access.AccessEditScreen(entry, listOf(entry), iAmOwner = true, busy = false, notice = null,
            onSave = {}, onCancel = {}, positions = listOf(treasurer)) } }
        shot("18 A person's access")
    }

    @Test fun a19_inbox() {
        compose.setContent { NgoTheme { MainFrame(MainSection.INBOX, {}, inboxCount = 2) {
            mv.mns.ngo.ui.home.InboxPage(waiting(), emptyList(), emptyList(), emptyList(), emptyList()) } } }
        shot("19 Inbox")
    }
}
