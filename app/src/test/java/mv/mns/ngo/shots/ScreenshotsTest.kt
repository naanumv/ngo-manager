package mv.mns.ngo.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.classicList
import mv.mns.ngo.type
import mv.mns.ngo.tapRow
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.home.HomeTool
import mv.mns.ngo.ui.home.HomeWaiting
import mv.mns.ngo.ui.home.MainFrame
import mv.mns.ngo.ui.home.MainSection
import mv.mns.ngo.ui.theme.NgoTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.BoardNotice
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
    // The app's own tools with their own titles and descriptions (as SignedInArea lists them).
    private val tools = listOf(
        Triple("people", R.string.people_heading, R.string.people_entry_detail),
        Triple("groups", R.string.groups_heading, R.string.groups_entry_detail),
        Triple("classes", R.string.classes_heading, R.string.classes_entry_detail),
        Triple("finance", R.string.finance_heading, R.string.finance_entry_detail),
        Triple("activities", R.string.activities_heading, R.string.activities_entry_detail),
        Triple("notices", R.string.notices_heading, R.string.notices_entry_detail),
        Triple("tasks", R.string.tasks_heading, R.string.tasks_entry_detail),
        Triple("reports", R.string.reports_heading, R.string.reports_entry_detail),
        Triple("access", R.string.access_heading, R.string.access_entry_detail),
        Triple("history", R.string.history_heading, R.string.history_entry_detail))
        .map { (id, title, detail) -> HomeTool(id, title, detail) {} }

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
    @Test fun a06_homeLargestTools() { notificationsDone(true); RuntimeEnvironment.setFontScale(2f); home(); scrollTo("People"); shot("06 Home, text at 200 percent, scrolled to the tools") }

    private fun tools(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) { MainFrame(MainSection.TOOLS, {}, inboxCount = 2) {
        mv.mns.ngo.ui.home.ToolsPage(tools, "BVISM", onOrgProfile = {}) } } }
    @Test fun a07_tools() { tools(); shot("07 Tools") }
    @Test fun a08_toolsDark() { tools(dark = true); shot("08 Tools, dark") }

    private fun me() = compose.setContent { NgoTheme { MainFrame(MainSection.ME, {}, inboxCount = 2) {
        mv.mns.ngo.ui.home.MePage(person, bvism, mv.mns.ngo.ui.home.MeActions(onMyDetails = {}, onCertificates = {}, onOrgSettings = {}, onSwitch = {})) } } }
    @Test fun a09_me() { me(); shot("09 Me") }
    @Test fun a10_meSettings() { compose.setContent { NgoTheme { mv.mns.ngo.ui.home.SettingsSectionsPage(withHome = true, withPrivacy = true, returnTo = null, onOpen = {}, onBack = {}) } }; shot("10 Settings, its sections") }
    @Test @Config(qualifiers = "dv-w390dp-h844dp-xxhdpi") fun a11_meDhivehiLarge() { RuntimeEnvironment.setFontScale(1.5f); me(); shot("11 Me, Dhivehi, text at 150 percent") }

    @Test fun a12_orgSettings() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.OrgSettingsPage("BVISM", mv.mns.ngo.ui.home.OrgSettingsActions(onProfile = {}, onFeatures = {}, onLook = {},
            onAccess = {}, onSignatures = {}, onHistory = {}, onClearTests = {}), onBack = {}) } }
        shot("12 Organisation settings")
    }

    private fun finance(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) {
        mv.mns.ngo.ui.finance.FinanceHome(FinanceSettings(listOf(bank, cash)), entries, true, true, false, null, null, {}, {}, {}, {}, {}) } }
    @Test fun a13_finance() { finance(); shot("13 Finance") }
    @Test fun a14_financeScrolled() { finance(); scrollTo("Newest"); shot("14 Finance, scrolled: the newest entries") }
    @Test fun a14b_financeEntriesLargest() { RuntimeEnvironment.setFontScale(2f); finance(); scrollTo("Newest"); shot("14b Finance, the newest entries at 200 percent") }
    @Test fun a14c_financeEntriesDark() { finance(dark = true); scrollTo("Newest"); shot("14c Finance, the newest entries, dark") }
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

    private val treasurer = mv.mns.ngo.data.Position("p1", "Treasurer", listOf(Permission.ViewFinance.id, Permission.RecordFinance.id))
    private val ali = mv.mns.ngo.data.AccessEntry("ali@bvism.mv", true, false, Permission.withIncluded(listOf(
        Permission.ViewFinance.id, Permission.RecordFinance.id, Permission.ViewHistory.id)), position = "p1", extras = listOf(Permission.ViewHistory.id), version = "h1")

    @Test fun a20_accessLargest() {
        RuntimeEnvironment.setFontScale(2f)
        compose.setContent { NgoTheme { mv.mns.ngo.ui.access.AccessEditScreen(ali, listOf(ali), iAmOwner = true, busy = false, notice = null,
            onSave = {}, onCancel = {}, positions = listOf(treasurer)) } }
        shot("20 A person's access (a form), text at 200 percent")
    }

    @Test fun a21_accessChangedMeanwhile() {
        // Someone else took the history away while this page was open: said, and what saving would do is worked out against theirs.
        val theirs = ali.copy(permissions = Permission.withIncluded(listOf(Permission.ViewFinance.id, Permission.RecordFinance.id)), extras = emptyList(), version = "h2")
        compose.setContent { NgoTheme { mv.mns.ngo.ui.access.AccessEditScreen(ali, listOf(theirs), iAmOwner = true, busy = false,
            notice = mv.mns.ngo.ui.Notice(R.string.access_changed_elsewhere, isError = false), onSave = {}, onCancel = {}, positions = listOf(treasurer), stored = theirs) } }
        shot("21 Changed by someone else while open: the warning, at the top")
        compose.onNodeWithText("Saving gives", substring = true).performScrollTo()
        shot("21b Changed by someone else while open: what saving would give, against their version")
    }

    @Test fun a22_accessConflict() {
        // Saved anyway: nothing is replaced; the page opens again with their version and says so.
        val theirs = ali.copy(permissions = Permission.withIncluded(listOf(Permission.ViewFinance.id, Permission.RecordFinance.id)), extras = emptyList(), version = "h2")
        compose.setContent { NgoTheme { mv.mns.ngo.ui.access.AccessEditScreen(theirs, listOf(theirs), iAmOwner = true, busy = false,
            notice = mv.mns.ngo.ui.Notice(R.string.access_conflict), onSave = {}, onCancel = {}, positions = listOf(treasurer)) } }
        shot("22 Saved anyway: not saved, their version shown")
    }

    @Test fun a23_dialogLargest() {
        RuntimeEnvironment.setFontScale(2f)
        compose.setContent { NgoTheme { mv.mns.ngo.ui.ConfirmDialog(LocalContext.current.getString(R.string.platform_admin_remove_title, "ali@bvism.mv"),
            LocalContext.current.getString(R.string.platform_admin_remove_body), LocalContext.current.getString(R.string.platform_admin_remove),
            LocalContext.current.getString(R.string.cancel), {}, {}) } }
        compose.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val view = dialog.window!!.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bmp)) }
        File("build/screenshots").apply { mkdirs() }.resolve("23 A confirmation dialog, text at 200 percent.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun entry(e: FinanceEntry, dark: Boolean = false, canApprove: Boolean = false) = compose.setContent { NgoTheme(dark = dark) {
        mv.mns.ngo.ui.finance.EntryPage(e.copy(approvedBy = if (e.status == FinanceEntry.APPROVED) listOf("Mohamed Nahil") else emptyList(),
            reference = if (e.id == "e2") "INV-2026-114" else "", recordedByName = "Aminath Ali"),
            FinanceSettings(listOf(bank, cash)), entries, busy = false, notice = null, canApprove = canApprove, whyNotMe = null,
            canChange = e.status == FinanceEntry.WAITING, canRemove = false, onApprove = {}, onNotApprove = {}, onReject = {}, onChange = {},
            onRefund = null, onRemove = {}, onBack = {})
    } }
    @Test fun a24_entryApproved() { entry(entries[1]); shot("24 An entry's details, approved") }
    @Test fun a25_entryWaiting() { entry(entries[2], canApprove = true); shot("25 An entry's details, waiting, for the approver") }
    @Test fun a26_entryDark() { entry(entries[1], dark = true); shot("26 An entry's details, dark") }
    @Test @Config(qualifiers = "dv-w390dp-h844dp-xxhdpi") fun a27_entryDhivehi() { entry(entries[1]); shot("27 An entry's details, Dhivehi") }
    @Test fun a28_entryLargest() { RuntimeEnvironment.setFontScale(2f); entry(entries[1]); shot("28 An entry's details, text at 200 percent") }

    @Test fun a29_noteContacts() {
        val line = "For the camp, call Aminath at 7553755 or write to camps@example.mv."
        compose.setContent { NgoTheme { mv.mns.ngo.ui.ClassicPage(top = { androidx.compose.material3.Text("Camp contacts", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall) },
            rows = listOf(ClassicRow.Line("l", line)) + mv.mns.ngo.ui.tapRows("t", line) {}) } }
        shot("29 A note's phone number and email as small buttons")
    }

    @Test fun a19_inbox() {
        compose.setContent { NgoTheme { MainFrame(MainSection.INBOX, {}, inboxCount = 2) {
            mv.mns.ngo.ui.home.InboxPage(waiting(), emptyList(), emptyList(), emptyList(), emptyList()) } } }
        shot("19 Inbox")
    }

    /** A notice's response form: the member's details, a class to join, questions of each kind, a file. */
    private fun respondForm(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) {
        val form = MemberForm(listOf(
            FormField("why", "Why do you want to join?", FieldType.Text, required = true),
            FormField("size", "T-shirt size", FieldType.Choice, choices = listOf("S", "M", "L", "XL")),
            FormField("day", "Which day suits you?", FieldType.Date)))
        mv.mns.ngo.ui.notices.NoticeRespondPage(BoardNotice("n1", "Braille course: sign up", "x"),
            mv.mns.ngo.data.Responding(fromRecord = listOf("phone"), questions = form.fields, files = 1, filesAsk = "Your ID card"),
            MemberForm(listOf(FormField("phone", "Phone", FieldType.Phone, inList = true))), mapOf("phone" to "7771234"), hasRecord = true,
            mine = null, busy = false, notice = null, onSend = { _, _, _ -> }, onCancel = {})
    } }

    @Test @org.robolectric.annotation.Config(qualifiers = "w411dp-h2400dp") fun r01_respond() { respondForm(); shot("40 A notice's response form") }

    /**
     * Dhivehi at three sizes and three line spacings, the same paragraph each time, for the reviewer to choose from
     * (review of 262: equal sizes do not give equal reading comfort in Thaana).
     */
    @Test @Config(qualifiers = "dv-w390dp-h844dp-xxhdpi") fun t01_dhivehiTypography() {
        val words = compose.activity.getString(R.string.member_card_design_about)
        val d = compose.activity.resources.displayMetrics
        val sizes = listOf(16f, 18f, 20f); val spacings = listOf(1.0f, 1.2f, 1.4f)
        val column = (320 * d.density).toInt(); val pad = (16 * d.density).toInt()
        val layouts = spacings.map { sp -> sizes.map { size ->
            val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size * d.scaledDensity; color = android.graphics.Color.BLACK }
            val label = "${size.toInt()} sp, ${"%.1f".format(java.util.Locale.ROOT, sp)}"
            label to android.text.StaticLayout.Builder.obtain(words, 0, words.length, paint, column)
                .setLineSpacing(0f, sp).setTextDirection(android.text.TextDirectionHeuristics.RTL).build()
        } }
        val rowHeights = layouts.map { row -> row.maxOf { it.second.height } + pad * 3 }
        val bmp = Bitmap.createBitmap((column + pad * 2) * sizes.size, rowHeights.sum(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(android.graphics.Color.WHITE)
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12 * d.scaledDensity; color = android.graphics.Color.DKGRAY }
        var y = 0
        layouts.forEachIndexed { r, row ->
            row.forEachIndexed { col, (label, layout) ->
                val x = col * (column + pad * 2) + pad
                c.drawText(label, x.toFloat(), (y + pad).toFloat(), labelPaint)
                c.save(); c.translate(x.toFloat(), (y + pad * 2).toFloat()); layout.draw(c); c.restore()
            }
            y += rowHeights[r]
        }
        File("build/screenshots").apply { mkdirs() }.resolve("50 Dhivehi text, three sizes and three line spacings.png").outputStream()
            .use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The member card designer: eight answers chosen, band down the side, the "fits" line under the sample. */
    @Test fun m01_cardDesigner() {
        val fields = listOf(FormField("no", "Member number", FieldType.Text), FormField("island", "Island", FieldType.Text, inList = true),
            FormField("atoll", "Atoll", FieldType.Text, inList = true), FormField("phone", "Phone", FieldType.Phone, inList = true),
            FormField("health", "Health", FieldType.Text, sensitive = true))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.members.MemberCardDesignPage("Blind and Visually Impaired Society of Maldives",
            MemberForm(fields, numberField = "no", card = mv.mns.ngo.data.MemberCardDesign(title = "Membership card",
                fields = listOf("island", "atoll", "phone"), layout = mv.mns.ngo.data.MemberCardDesign.SIDE, back = "If found, please return to the office.")),
            mv.mns.ngo.data.OrgLook(), busy = false, notice = null, onSave = {}, onBack = {}) } }
        shot("41 Member card designer, band down the side")
    }

    /** The organisation's profile with its name in the other language and its short name. */
    @Test fun p01_profileNames() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.OrgProfilePage("Blind and Visually Impaired Society of Maldives",
            mv.mns.ngo.data.OrgProfile(names = mapOf("en" to "Blind and Visually Impaired Society of Maldives", "dv" to "ބީވިސަމް"),
                shortName = "BVISM", mission = "Equal access to education, information and community life."),
            null, canChange = true, notice = null, onChange = {}, onBack = {}) } }
        shot("42 Organisation profile, names in each language and a short name")
    }

    /** A committee open for changes when someone else saves it: said at once, their version one tap away. */
    @Test fun g01_groupChangedWhileOpen() {
        val exec = mv.mns.ngo.data.Group("exec", "Executive committee")
        var stored by androidx.compose.runtime.mutableStateOf(exec)
        compose.setContent { NgoTheme { mv.mns.ngo.ui.access.GroupPage(existing = stored, all = listOf(stored), aboveOptions = emptyList(),
            topAllowed = true, limit = { null }, people = emptyList(), watchers = emptyList(), busy = false, notice = null,
            onSave = {}, onCancel = {}) } }
        compose.tapRow("Group profile")
        compose.type("What it is for (optional)", "Runs the society")
        compose.onNode(androidx.compose.ui.test.hasText("Done") and androidx.compose.ui.test.hasClickAction()).performScrollTo().performClick()
        stored = exec.copy(name = "Executive board")
        shot("43 A committee changed by someone else while open: said at once")
    }

    // Build 285 (owner, 2026-12-28): Your organisations, Home for everyone, and Inventory's sizes, form and import.
    private val shirts = mv.mns.ngo.data.Thing("s1", "T-shirts 2025", unit = "pieces", sizes = listOf("Small", "Medium", "Large", "Extra Large"),
        counts = mapOf("p1" to 62, "x:office-store" to 27), names = mapOf("p1" to "Saddam Hussain", "x:office-store" to "Office store"),
        bySize = mapOf("p1" to mapOf("Small" to 14, "Medium" to 24, "Large" to 24), "x:office-store" to mapOf("Extra Large" to 27)),
        note = "Bought for fundraising")
    @Test fun n01_yourOrganisations() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.MyOrganisationsScreen(person, mv.mns.ngo.data.MyOrganisations.Found(listOf(bvism,
            bvism.copy(orgId = "club", name = "Para Sport Club", owner = false), bvism.copy(orgId = "old", name = "Old Group", status = Membership.Status.Paused)),
            platformAdmin = true), null, {}, {}, {}, {}, onSettings = {}, platformWaiting = 1) } }
        shot("60 Your organisations, a platform admin")
    }
    @Test fun n02_homeNewForYou() {
        compose.setContent { NgoTheme { MainFrame(MainSection.HOME, {}, inboxCount = 0) {
            mv.mns.ngo.ui.home.OrganisationHomeScreen(person, bvism, tools = tools.take(4), freshTools = listOf(HomeTool("inventory", R.string.inventory_heading, R.string.inventory_entry_detail) {}),
                moreTools = 6, onAllTools = {}, onProfile = {}, logoGiven = logo)
        } } }
        shot("61 Home, a new tool offered, and all tools")
    }
    @Test fun n03_homeForEveryone() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.OrgHomePage(tools, mv.mns.ngo.data.OrgHome(order = listOf("notices", "groups", "activities"), shown = 6), {}, null, {}) } }
        shot("62 Organisation settings, Home for everyone")
    }
    @Test fun n04_inventoryThingSizes() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.inventory.ThingPage(shirts, emptyList(), myKey = "p1", records = true, nameOf = { shirts.names[it] ?: it },
            busy = false, notice = null, returnTo = null, onMove = {}, onChange = {}, onBack = {}) } }
        shot("63 Inventory, a thing with sizes")
    }
    @Test @org.robolectric.annotation.Config(qualifiers = "w411dp-h2000dp") fun n05_inventoryAdd() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.inventory.ThingFormPage(null, "p1", "Saddam Hussain", listOf(mv.mns.ngo.data.Person("p1", "Saddam Hussain")),
            "2026-12-28", false, null, { _, _ -> }, {}) } }
        compose.type("What it is", "Caps")
        compose.type("Sizes or kinds", "Red\nBlue")
        compose.type("How many Red", "10")
        shot("64 Inventory, adding a thing with sizes")
    }
    @Test @org.robolectric.annotation.Config(qualifiers = "w411dp-h2400dp") fun n06_inventoryImport() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.inventory.InventoryImportPage(emptyList(), listOf(mv.mns.ngo.data.Person("p1", "Saddam Hussain")), "p1",
            "Saddam Hussain", "2026-12-28", false, null, null, {}, {}) } }
        shot("65 Inventory, bringing in earlier records")
    }

    @Test fun n07_quizzes() {
        val now = java.util.Date()
        val daily = mv.mns.ngo.data.Quiz("q1", "Ramadan daily quiz", status = mv.mns.ngo.data.Quiz.OPEN, schedule = mv.mns.ngo.data.Quiz.DAILY,
            questions = List(30) { mv.mns.ngo.data.QuizQuestion("k$it", "Question ${it + 1}", options = listOf("A", "B")) })
        val done = mv.mns.ngo.data.Quiz("q2", "White cane day quiz", status = mv.mns.ngo.data.Quiz.CLOSED)
        compose.setContent { NgoTheme { mv.mns.ngo.ui.quizzes.QuizListPage(listOf(daily, done), listOf(daily, done), runs = true, now = now, notice = null,
            returnTo = null, onOpen = {}, onAnswer = {}, onMake = {}, onBack = {}) } }
        shot("66 Quizzes")
    }
    @Test fun n08_messages() {
        val now = java.util.Date()
        val e = listOf(
            mv.mns.ngo.ui.messages.ChatEntry("g-edu", "Education committee", true, now, "a@x.mv", "Aminath", "Where are you all?", 2),
            mv.mns.ngo.ui.messages.ChatEntry("a__b", "Saddam Hussain", false, now, "saddam@x.mv", "Saddam", "The camp starts at 9", 1, lastSeen = now),
            mv.mns.ngo.ui.messages.ChatEntry("a__c", "Ali Amjad", false, java.util.Date(now.time - 86_400_000L), "me@x.mv", "Aminath", "Thank you", 0,
                online = true, state = mv.mns.ngo.data.MessageState.SEEN))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.messages.MessagesListPage(e, "me@x.mv", canStart = true, managesOrg = true, notice = null,
            returnTo = null, onOpen = {}, onNew = {}, onSettings = {}, onBack = {}) } }
        shot("67 Messages")
    }
    @Test fun n08c_report_section_read() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.reports.SectionReadPage("7. What the society did this year",
            "Awareness trips (2026):\nThree large awareness trips went to different parts of the country this year.\n\nThe first trip:\nThinadhoo, Fuvahmulah and Addu City, 28 July to 3 August.",
            onPrevious = {}, onNext = {}, onBack = {}) } }
        shot("67c Report section, read as a notice")
    }

    @Test fun n08b_messages_none() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.messages.MessagesListPage(emptyList(), "me@x.mv", canStart = true, managesOrg = true, notice = null,
            returnTo = null, onOpen = {}, onNew = {}, onSettings = {}, onBack = {}) } }
        shot("67b Messages, none yet")
    }
    @Test fun n09_chat() {
        val now = java.util.Date()
        val msgs = listOf(mv.mns.ngo.data.ChatMessage("1", "a@x.mv", "Aminath", "Salaam everyone. The camp is on Friday, call 7654321 for transport.", now),
            mv.mns.ngo.data.ChatMessage("2", "me@x.mv", "Me", "Thank you, I will come.", now, replyTo = "1", replyName = "Aminath", replyText = "Salaam everyone. The camp is on Friday"),
            mv.mns.ngo.data.ChatMessage("3", "s@x.mv", "Saddam", "Me too", now))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.messages.ChatPage("Education committee", "8 people", msgs, "me@x.mv", group = true, busy = false, notice = null,
            stateOf = { null }, seenBy = { m -> if (m.id == "2") listOf(mv.mns.ngo.data.ChatRead("a@x.mv", "Aminath", now)) else emptyList() },
            onSend = { _, _, _ -> }, onBack = {}) } }
        shot("68 A committee chat")
    }
}
