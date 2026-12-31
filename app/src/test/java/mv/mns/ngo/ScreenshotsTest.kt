package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.AnnualReport
import mv.mns.ngo.data.Quiz
import mv.mns.ngo.data.QuizAnswer
import mv.mns.ngo.data.QuizGiven
import mv.mns.ngo.data.QuizQuestion
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.data.Thing
import mv.mns.ngo.ui.Display
import mv.mns.ngo.ui.inventory.InventoryListPage
import mv.mns.ngo.ui.quizzes.AnswerPage
import mv.mns.ngo.ui.quizzes.QuizFormPage
import mv.mns.ngo.ui.reports.ReportImportPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Date

/**
 * Pictures of the newest screens for the reviewer (2026-12-29): light and dark, English and Dhivehi, and the largest
 * text, written to app/build/shots/screens. Each picture is also a check that the screen draws without failing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenshotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = Date(1_800_000_000_000L)
    private val questions = listOf(QuizQuestion("a", "How many dots in a Braille cell?", QuizQuestion.ONE, listOf("4", "6", "8")),
        QuizQuestion("b", "Which are senses?", QuizQuestion.MANY, listOf("Touch", "Hearing", "Speed"), points = 2))
    private val quiz = Quiz("q", "Braille week", status = Quiz.OPEN, questions = questions, endsAt = Date(now.time + 3 * 3_600_000L))
    private val things = listOf(Thing("l", "Laptop", single = true, serial = "LT-02", counts = mapOf("p1" to 1), names = mapOf("p1" to "Ali Amjad")),
        Thing("c", "White canes", unit = "pieces", counts = mapOf("x:store" to 12, "p2" to 3), names = mapOf("x:store" to "Office store", "p2" to "Aisha")))
    private val report = AnnualReport("2025", listOf(ReportSection("a", "About the association"), ReportSection("b", "Activities of the year")))

    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "quiz-form" to { QuizFormPage(quiz.copy(status = Quiz.DRAFT), emptyMap(), emptyList(), emptyList(), busy = false, notice = null, onSave = { _, _ -> }, onBack = {}) },
        "quiz-answer" to { AnswerPage(quiz, QuizAnswer("me@x.mv", "Me", mapOf("b" to QuizGiven(listOf(0, 1)))), emptyMap(), now, emptyList(),
            busy = false, notice = null, onSend = { _, _, _ -> }, onResults = {}, onBack = {}) },
        "inventory" to { InventoryListPage(things, null, seesAll = true, records = true, problem = null, notice = null, returnTo = null,
            onOpen = {}, onAdd = {}, onImport = null, onBack = {}) },
        "report-from-word" to { ReportImportPage(report, busy = false, notice = null, onPut = {}, onBack = {}) },
        // Build 303 (owner, 2026-12-30): an invitation from another committee, a chat opened at its new messages, quizzes by stage.
        "meeting-invitation" to { mv.mns.ngo.ui.meetings.InvitationPage(mv.mns.ngo.data.MeetingInvite("board", "Executive committee", "m1", "2027-01-08",
            "20:30", "21:30", "Quiz prize-giving", "BVISM hall", "https://meet.google.com/abc-defg-hij", listOf("Welcome", "Prizes", "Closing"),
            held = false, notHeld = false), onBack = {}) },
        "chat-new-messages" to { mv.mns.ngo.ui.messages.ChatPage("Aminath Ali", "Online", listOf(
            mv.mns.ngo.data.ChatMessage("1", "me@x.mv", "Me", "Did the canes arrive?", Date(now.time - 7_200_000)),
            mv.mns.ngo.data.ChatMessage("2", "a@x.mv", "Aminath Ali", "Yes, 12 of them.", Date(now.time - 3_600_000)),
            mv.mns.ngo.data.ChatMessage("3", "a@x.mv", "Aminath Ali", "They are in the office store now.", Date(now.time - 3_000_000))),
            "me@x.mv", group = false, busy = false, notice = null, stateOf = { mv.mns.ngo.data.MessageState.SEEN }, seenBy = { null },
            onSend = { _, _, _ -> }, onBack = {}, readBefore = Date(now.time - 4_000_000)) },
        // Reviewer round of 31 Dec: the history in the shared page (theme colours), a quiz preview's details spaced, Back at its top.
        "activity-history" to { mv.mns.ngo.ui.history.HistoryScreen(mv.mns.ngo.ui.history.HistoryList.Loaded(listOf(
            mv.mns.ngo.data.HistoryEntry(Date(now.time - 600_000), "naanu@gmail.com", "member", "access.added", "sibgatullah@gmail.com", id = "1"),
            mv.mns.ngo.data.HistoryEntry(Date(now.time - 90_000_000), "naanu@gmail.com", "member", "organisation.paused", null, id = "2"))),
            onReload = {}, onBack = {}, nameOf = { mapOf("naanu@gmail.com" to "Mohamed Nahil Salam", "sibgatullah@gmail.com" to "Sibgatullah Ali")[it] }) },
        "quiz-preview" to { mv.mns.ngo.ui.quizzes.AnswerPage(quiz, null, emptyMap(), now, listOf(Triple("id", "ID card number", ""),
            Triple("address", "Address", ""), Triple("phone", "Phone number", "")), false,
            mv.mns.ngo.ui.Notice(R.string.quiz_preview_said, isError = false), onSend = { _, _, _ -> }, onResults = {}, onBack = {}, preview = true) },
        // Reviewer round of 31 Dec (build 304): finance's places as rows with signs, not eight equal buttons.
        "finance-home" to { mv.mns.ngo.ui.finance.FinanceHome(mv.mns.ngo.data.FinanceSettings(listOf(mv.mns.ngo.data.FinanceAccount("main", "Main account"))),
            emptyList(), canRecord = true, canSetUp = true, busy = false, notice = null, returnTo = null, onAccount = {}, onRecord = {}, onEntries = {},
            onSetup = {}, onBack = {}, onBudgets = {}, requests = emptyList(), onAsk = {}, onImport = {}, onImports = {}, onContacts = {}) },
        "quizzes-by-stage" to { mv.mns.ngo.ui.quizzes.QuizListPage(listOf(quiz, quiz.copy(id = "s", title = "Ramazan quiz", opensAt = Date(now.time + 86_400_000))),
            listOf(quiz, quiz.copy(id = "s", title = "Ramazan quiz", opensAt = Date(now.time + 86_400_000)), quiz.copy(id = "d", title = "Eid quiz", status = Quiz.DRAFT),
                quiz.copy(id = "c", title = "Braille day", status = Quiz.CLOSED)), runs = true, now = now, notice = null, returnTo = null,
            onOpen = {}, onAnswer = {}, onMake = {}, onBack = {}) })

    private fun shoot(language: String) {
        var screen by mutableStateOf(screens.first())
        var dark by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        // Each screen made afresh, as when the app opens it.
        compose.setContent { NgoTheme(dark = dark) { androidx.compose.runtime.key(screen.first) { screen.second() } } }
        val folder = File("build/shots/screens").apply { mkdirs() }
        for (shown in screens) for (look in listOf("light", "dark", "large")) {
            dark = look == "dark"
            Display.setTextScale(compose.activity, if (look == "large") Display.TEXT_SCALES.max() else 1f)
            screen = shown
            // Two frames: the change is composed in the first and drawn (lists included) by the second.
            repeat(2) { compose.mainClock.advanceTimeBy(1_000); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
            // The window as drawn, so the lists (Android views inside the page) are in the picture too.
            val root = compose.activity.window.decorView
            val picture = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(picture))
            FileOutputStream(File(folder, "${shown.first}-$language-$look.png")).use { picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        Display.setTextScale(compose.activity, 1f)
    }

    @Test
    fun englishScreens() = shoot("en")

    @Test
    @Config(qualifiers = "dv-w400dp-h860dp-xxhdpi")
    fun dhivehiScreens() = shoot("dv")
}
