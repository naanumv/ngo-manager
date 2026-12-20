package mv.mns.ngo.shots

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.Membership
import mv.mns.ngo.ui.home.HomeTool
import mv.mns.ngo.ui.theme.NgoTheme
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pictures of the built screens for the reviewer (not a check): written to build/screenshots. Run on its own. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ScreenshotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File("build/screenshots").apply { mkdirs() }.resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val person = SignedInPerson("aminath@bvism.mv", "Aminath Ali", emailConfirmed = true)
    private val bvism = Membership("org_bvism", "BVISM", owner = true, status = Membership.Status.Open)
    private val tools = listOf(
        HomeTool("members", mv.mns.ngo.R.string.members_heading, mv.mns.ngo.R.string.people_entry_detail) {},
        HomeTool("groups", mv.mns.ngo.R.string.groups_heading, mv.mns.ngo.R.string.groups_entry_detail) {},
        HomeTool("classes", mv.mns.ngo.R.string.classes_heading, mv.mns.ngo.R.string.classes_entry_detail) {},
        HomeTool("finance", mv.mns.ngo.R.string.finance_heading, mv.mns.ngo.R.string.finance_entry_detail) {},
        HomeTool("activities", mv.mns.ngo.R.string.activities_heading, mv.mns.ngo.R.string.activities_entry_detail) {},
        HomeTool("notices", mv.mns.ngo.R.string.notices_heading, mv.mns.ngo.R.string.notices_entry_detail) {},
        HomeTool("tasks", mv.mns.ngo.R.string.tasks_heading, mv.mns.ngo.R.string.tasks_entry_detail) {},
        HomeTool("reports", mv.mns.ngo.R.string.reports_heading, mv.mns.ngo.R.string.reports_entry_detail) {},
        HomeTool("access", mv.mns.ngo.R.string.access_heading, mv.mns.ngo.R.string.access_entry_detail) {},
        HomeTool("history", mv.mns.ngo.R.string.history_heading, mv.mns.ngo.R.string.history_entry_detail) {})
    private val waiting = listOf(mv.mns.ngo.ui.home.HomeWaiting("waiting_finance", "2 payments waiting for your approval", "MVR 2,100 in all") {})

    private fun home(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) {
        mv.mns.ngo.ui.home.MainFrame(mv.mns.ngo.ui.home.MainSection.HOME, {}, inboxCount = 2) {
            mv.mns.ngo.ui.home.OrganisationHomeScreen(person, bvism, tools = tools, waiting = waiting)
        } } }

    @Test fun a01_home() { home(); shot("01 Home") }
    @Test fun a02_homeDark() { home(dark = true); shot("02 Home, dark") }
    @Test @Config(qualifiers = "dv-w390dp-h844dp-xxhdpi") fun a03_homeDhivehi() { home(); shot("03 Home, Dhivehi") }
    @Test fun a04_homeLargestText() { org.robolectric.RuntimeEnvironment.setFontScale(2f); home(); shot("04 Home, text at 200 percent") }

    @Test fun a05_tools() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.MainFrame(mv.mns.ngo.ui.home.MainSection.TOOLS, {}, inboxCount = 2) {
            mv.mns.ngo.ui.home.ToolsPage(tools, "BVISM", onOrgProfile = {}) } } }
        shot("05 Tools")
    }

    @Test fun a06_me() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.MainFrame(mv.mns.ngo.ui.home.MainSection.ME, {}, inboxCount = 2) {
            mv.mns.ngo.ui.home.MePage(person, bvism, mv.mns.ngo.ui.home.MeActions(onMyDetails = {}, onCertificates = {}, onOrgSettings = {}, onSwitch = {})) } } }
        shot("06 Me")
    }

    @Test fun a07_orgSettings() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.OrgSettingsPage("BVISM", mv.mns.ngo.ui.home.OrgSettingsActions(onProfile = {}, onFeatures = {}, onLook = {},
            onAccess = {}, onSignatures = {}, onHistory = {}, onClearTests = {}), onBack = {}) } }
        shot("07 Organisation settings")
    }

    @Test fun a08_finance() {
        val bank = mv.mns.ngo.data.FinanceAccount("bml", "BML current", bank = "BML", opening = 12_000_000, openingDate = "2026-01-01")
        val cash = mv.mns.ngo.data.FinanceAccount("cash", "Cash box", cash = true, opening = 50_000, openingDate = "2026-01-01")
        val e = listOf(
            mv.mns.ngo.data.FinanceEntry("e1", mv.mns.ngo.data.FinanceEntry.IN, "2026-12-19", "bml", listOf(mv.mns.ngo.data.EntryLine(4_500_000))),
            mv.mns.ngo.data.FinanceEntry("e2", mv.mns.ngo.data.FinanceEntry.OUT, "2026-12-20", "bml", listOf(mv.mns.ngo.data.EntryLine(2_230_000))),
            mv.mns.ngo.data.FinanceEntry("e3", mv.mns.ngo.data.FinanceEntry.OUT, "2026-12-20", "bml", listOf(mv.mns.ngo.data.EntryLine(210_000)), status = mv.mns.ngo.data.FinanceEntry.WAITING))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.finance.FinanceHome(mv.mns.ngo.data.FinanceSettings(listOf(bank, cash)), e, true, true, false, null, null,
            {}, {}, {}, {}, {}) } }
        shot("08 Finance")
    }

    @Test fun a09_access() {
        val treasurer = mv.mns.ngo.data.Position("p1", "Treasurer", listOf(mv.mns.ngo.data.Permission.ViewFinance.id, mv.mns.ngo.data.Permission.RecordFinance.id))
        val entry = mv.mns.ngo.data.AccessEntry("ali@bvism.mv", true, false, mv.mns.ngo.data.Permission.withIncluded(listOf(
            mv.mns.ngo.data.Permission.ViewFinance.id, mv.mns.ngo.data.Permission.RecordFinance.id, mv.mns.ngo.data.Permission.ViewHistory.id)),
            position = "p1", extras = listOf(mv.mns.ngo.data.Permission.ViewHistory.id))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.access.AccessEditScreen(entry, listOf(entry), iAmOwner = true, busy = false, notice = null,
            onSave = {}, onCancel = {}, positions = listOf(treasurer)) } }
        compose.onNodeWithText("permissions in all", substring = true).performScrollTo()
        shot("09 A person's access")
    }

    @Test fun a10_inbox() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.MainFrame(mv.mns.ngo.ui.home.MainSection.INBOX, {}, inboxCount = 2) {
            mv.mns.ngo.ui.home.InboxPage(waiting, emptyList(), emptyList(), emptyList(), emptyList()) } } }
        shot("10 Inbox")
    }
}
