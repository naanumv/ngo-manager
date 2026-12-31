package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Match
import mv.mns.ngo.data.Quiz
import mv.mns.ngo.data.QuizAnswer
import mv.mns.ngo.data.QuizGiven
import mv.mns.ngo.data.QuizKey
import mv.mns.ngo.data.QuizMath
import mv.mns.ngo.data.QuizQuestion
import mv.mns.ngo.data.QuizWindow
import mv.mns.ngo.ui.quizzes.AnswerPage
import mv.mns.ngo.ui.quizzes.QuizListPage
import mv.mns.ngo.ui.quizzes.QuizResultsPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Date

/** Quizzes (owner, 2026-12-28): one a day or all at once, three kinds of question, timed results, winners three ways. */
@RunWith(RobolectricTestRunner::class)
class QuizzesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val hour = 3_600_000L
    private val now = Date(1_800_000_000_000L)
    private val q1 = QuizQuestion("a", "How many dots in a Braille cell?", QuizQuestion.ONE, listOf("4", "6", "8"))
    private val q2 = QuizQuestion("b", "Which are senses?", QuizQuestion.MANY, listOf("Touch", "Hearing", "Speed"), points = 2)
    private val q3 = QuizQuestion("c", "Who made Braille?", QuizQuestion.WRITTEN)
    private val keys = mapOf("a" to QuizKey(listOf(1)), "b" to QuizKey(listOf(0, 1)), "c" to QuizKey(texts = listOf("Louis Braille")))
    private val quiz = Quiz("q", "Braille week", status = Quiz.OPEN, questions = listOf(q1, q2, q3))

    @Test
    fun eachKindOfQuestionIsMarkedFairly() {
        assertTrue(QuizMath.right(q1, keys["a"], QuizGiven(listOf(1)), null))
        // All that are right, and nothing else.
        assertTrue(QuizMath.right(q2, keys["b"], QuizGiven(listOf(1, 0)), null))
        assertFalse(QuizMath.right(q2, keys["b"], QuizGiven(listOf(0)), null))
        assertFalse(QuizMath.right(q2, keys["b"], QuizGiven(listOf(0, 1, 2)), null))
        // Written: the same words however written; a small spelling difference waits for a decision.
        assertEquals(Match.RIGHT, QuizMath.match(" louis  BRAILLE.", keys["c"]!!.texts))
        assertEquals(Match.CLOSE, QuizMath.match("Luis Braile", keys["c"]!!.texts))
        assertEquals(Match.DIFFERENT, QuizMath.match("Helen Keller", keys["c"]!!.texts))
        assertFalse(QuizMath.right(q3, keys["c"], QuizGiven(text = "Luis Braile"), null))
        assertTrue(QuizMath.right(q3, keys["c"], QuizGiven(text = "Luis Braile"), marked = true))
    }

    @Test
    fun winnersByPointsAnswersOrDaysInARow() {
        val a = QuizAnswer("a@x.mv", "Aminath", mapOf("a" to QuizGiven(listOf(1), at = Date(3)), "b" to QuizGiven(listOf(0, 1), at = Date(4))))
        val b = QuizAnswer("b@x.mv", "Ali", mapOf("a" to QuizGiven(listOf(0), at = Date(1)), "b" to QuizGiven(listOf(0), at = Date(2)), "c" to QuizGiven(text = "x", at = Date(2))))
        val standings = QuizMath.standings(quiz, quiz.questions, keys, listOf(a, b), emptyMap())
        assertEquals("Aminath", QuizMath.ranking(quiz, standings).first().name)
        assertEquals("Ali", QuizMath.ranking(quiz.copy(winnersBy = Quiz.BY_ANSWERS), standings).first().name)
        assertEquals(3, standings.first { it.name == "Ali" }.streak)
        assertEquals(listOf(2 to 50, 2 to 50, 1 to 0), QuizMath.rightShare(quiz, keys, listOf(a, b), emptyMap()))
    }

    @Test
    fun oneADayOpensEachQuestionOnItsOwnDay() {
        val daily = quiz.copy(schedule = Quiz.DAILY, firstDay = "2026-12-28")
        val w = QuizMath.dailyWindows(daily)
        // The whole day by default, 00:00 to 23:59; the next question on the next day.
        assertEquals(24 * hour - 60_000L, w.getValue("a").to.time - w.getValue("a").from.time)
        assertEquals(24 * hour, w.getValue("b").from.time - w.getValue("a").from.time)
        // Chosen times (owner, 2026-12-28: "every morning 6 o'clock"): 06:00 to 20:00; closing past midnight goes to the next day.
        val morning = QuizMath.dailyWindows(daily.copy(dayOpens = "06:00", dayCloses = "20:00")).getValue("a")
        assertEquals(6 * hour, morning.from.time - w.getValue("a").from.time)
        assertEquals(14 * hour, morning.to.time - morning.from.time)
        val late = QuizMath.dailyWindows(daily.copy(dayOpens = "20:00", dayCloses = "02:00")).getValue("a")
        assertEquals(6 * hour, late.to.time - late.from.time)
        assertNull(QuizMath.problem(daily, keys))
        assertEquals(R.string.quiz_first_day_needed, QuizMath.problem(daily.copy(firstDay = ""), keys))
        assertEquals(R.string.quiz_answer_needed, QuizMath.problem(quiz, keys - "c"))
    }

    @Test
    fun timesDecideWhatIsOpenAndWhatIsShown() {
        val timed = quiz.copy(revealEach = true, windows = mapOf("a" to QuizWindow(Date(now.time - 2 * hour), Date(now.time - hour)),
            "b" to QuizWindow(Date(now.time - hour), Date(now.time + hour))), resultsAt = Date(now.time + 5 * hour))
        assertFalse(timed.openFor(q1, now)); assertTrue(timed.openFor(q2, now))
        assertTrue(timed.revealed(q1, now)); assertFalse(timed.revealed(q2, now))
        assertFalse(timed.resultsOut(now)); assertTrue(timed.resultsOut(Date(now.time + 6 * hour)))
        assertFalse(timed.takesAnswers(Date(now.time + 6 * hour)))
    }

    @Test
    fun answeringOneQuestionAtATime() {
        var sent: Pair<String, QuizGiven>? = null
        compose.setContent { NgoTheme { AnswerPage(quiz, null, emptyMap(), now, emptyList(), busy = false, notice = null,
            onSend = { q, g, _ -> sent = q.id to g }, onResults = {}, onBack = {}) } }
        compose.onNodeWithText("Answered 0 of 3", substring = true).assertExists()
        compose.onNodeWithText("6").performScrollTo().performClick()
        compose.onAllNodes(androidx.compose.ui.test.hasText("Send this answer"))[0].performScrollTo().performClick()
        assertEquals("a" to QuizGiven(listOf(1)), sent)
    }

    /**
     * A preview tried to the end (reviewer, build 304): made-up details fill the fields, an answer "sent" moves on as it
     * would, and only the preview's own handler hears of it (which says nothing was sent; nothing is saved).
     */
    @Test
    fun aPreviewIsTriedThroughWithMadeUpDetails() {
        var details: Map<String, String>? = null
        compose.setContent { NgoTheme { AnswerPage(quiz, null, emptyMap(), now, listOf(Triple("id", "ID card number", "")), busy = false, notice = null,
            onSend = { _, _, d -> details = d }, onResults = {}, onBack = {}, preview = true) } }
        compose.onNodeWithText("Fill in made-up details").performScrollTo().performClick()
        compose.onNodeWithText("6").performScrollTo().performClick()
        compose.onAllNodes(androidx.compose.ui.test.hasText("Send this answer"))[0].performScrollTo().performClick()
        assertEquals(mapOf("id" to "Example ID card number"), details)
        compose.onNodeWithText("Answered 1 of 3", substring = true).assertExists()
    }

    /** A preview asks for no details before an answer can be tried (owner's recording, build 305). */
    @Test
    fun aPreviewIsAnsweredWithoutDetails() {
        var sent = false
        compose.setContent { NgoTheme { AnswerPage(quiz, null, emptyMap(), now, listOf(Triple("id", "ID card number", "")), busy = false, notice = null,
            onSend = { _, _, _ -> sent = true }, onResults = {}, onBack = {}, preview = true) } }
        compose.onNodeWithText("6").performScrollTo().performClick()
        compose.onAllNodes(androidx.compose.ui.test.hasText("Send this answer"))[0].performScrollTo().performClick()
        assertTrue(sent)
    }

    /** What can be answered now comes first, with the time left; answers already given follow (reviewer, 2026-12-28). */
    @Test
    fun theAnswerPageShowsWhatToAnswerNowThenYourAnswers() {
        val closing = quiz.copy(endsAt = Date(now.time + 2 * hour))
        val mine = QuizAnswer("me@x.mv", "Me", mapOf("b" to QuizGiven(listOf(0, 1))))
        compose.setContent { NgoTheme { AnswerPage(closing, mine, emptyMap(), now, emptyList(), busy = false, notice = null,
            onSend = { _, _, _ -> }, onResults = {}, onBack = {}) } }
        // In the order read: the heading to answer now, the questions open, then one's answers.
        val texts = compose.onAllNodes(androidx.compose.ui.test.hasText("", substring = true)).fetchSemanticsNodes()
            .mapNotNull { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.joinToString() }
        assertTrue(texts.toString(), texts.indexOf("To answer now") in 0 until texts.indexOf("Your answers so far"))
        assertTrue(texts.indexOf("Which are senses?") > texts.indexOf("Your answers so far"))
        compose.onAllNodes(androidx.compose.ui.test.hasText("2 hours left"))[0].assertExists()
    }

    @Test
    fun aQuestionWhoseTimeIsUpSaysSo() {
        val ended = quiz.copy(windows = mapOf("a" to QuizWindow(Date(now.time - 2 * hour), Date(now.time - hour))))
        compose.setContent { NgoTheme { AnswerPage(ended, null, emptyMap(), now, emptyList(), busy = false, notice = null,
            onSend = { _, _, _ -> }, onResults = {}, onBack = {}) } }
        compose.onNodeWithText("Time is up for this question.").assertExists()
    }

    @Test
    fun resultsShowMyPlaceTheWinnersAndTheRightAnswers() {
        val closed = quiz.copy(status = Quiz.CLOSED, winners = 1)
        val mine = QuizAnswer("me@x.mv", "Me", mapOf("a" to QuizGiven(listOf(1)), "c" to QuizGiven(text = "Helen Keller")))
        val other = QuizAnswer("o@x.mv", "Hussain", mapOf("a" to QuizGiven(listOf(1)), "b" to QuizGiven(listOf(0, 1))))
        compose.setContent { NgoTheme { QuizResultsPage(closed, keys, listOf(mine, other), emptyMap(), mine, "me@x.mv", now, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), "Winners" in rows && "1. Hussain: 3 points" in rows)
        assertTrue(rows.toString(), rows.any { it.startsWith("3. Who made Braille? The right answer: Louis Braille. You answered Helen Keller.") })
    }

    @Test
    fun theListSaysTodaysQuestionIsWaiting() {
        val daily = quiz.copy(schedule = Quiz.DAILY, windows = mapOf("a" to QuizWindow(Date(now.time - hour), Date(now.time + hour))))
        compose.setContent { NgoTheme { QuizListPage(listOf(daily), emptyList(), runs = false, now = now, notice = null, returnTo = null,
            onOpen = {}, onAnswer = {}, onMake = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertEquals("Open for you", rows.first())
        assertTrue(rows.toString(), rows[1].startsWith("Braille week. Today's question is waiting for you"))
    }

    /** Every state said in the list: set to open later, and on its last day the time left (reviewer, 2026-12-28). */
    @Test
    fun theListSaysWhenAQuizOpensAndTheTimeLeft() {
        val later = quiz.copy(id = "l", title = "Later", opensAt = Date(now.time + 2 * hour))
        val closing = quiz.copy(id = "c", title = "Closing", endsAt = Date(now.time + 3 * hour))
        compose.setContent { NgoTheme { QuizListPage(listOf(later, closing), emptyList(), runs = false, now = now, notice = null, returnTo = null,
            onOpen = {}, onAnswer = {}, onMake = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.startsWith("Later. Answers open on") })
        assertTrue(rows.toString(), rows.any { it.startsWith("Closing. 3 questions") && it.contains("3 hours left") })
    }

    /**
     * Each quiz once (reviewer, build 304): one who runs a quiz and may answer it finds it under "Every quiz" only, said
     * to be open for them; a quiz they answer and do not run stays under "Open for you".
     */
    @Test
    fun aQuizIsListedOnceForThoseWhoRunIt() {
        val runsIt = quiz.copy(id = "r", title = "Braille week", endsAt = Date(now.time + 3 * hour))
        val onlyAnswers = quiz.copy(id = "o", title = "Other committee's quiz", endsAt = Date(now.time + 3 * hour))
        compose.setContent { NgoTheme { QuizListPage(listOf(runsIt, onlyAnswers), listOf(runsIt), runs = true, now = now, notice = null, returnTo = null,
            onOpen = {}, onAnswer = {}, onMake = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertEquals(rows.toString(), 1, rows.count { it.startsWith("Braille week") })
        assertTrue(rows.toString(), rows.any { it.startsWith("Braille week. Open for you. Open for answers") })
        assertEquals(rows.toString(), 1, rows.count { it.startsWith("Other committee's quiz") })
        assertTrue(rows.indexOf("Open for you") < rows.indexOfFirst { it.startsWith("Other committee's quiz") })
    }

    /** Owner, 2026-12-28: questions written in a document, read as a teacher writes them. */
    @Test
    fun questionsAreReadFromADocument() {
        var n = 0
        val r = mv.mns.ngo.data.QuizImport.read("""
            Braille week quiz
            1. Which island is the capital
            of the Maldives?
            a) Addu
            b) Malé *
            c) Fuvahmulah
            Points: 2

            Q2. What does a white cane do? Choose all that are right.
            A. Finds steps *
            B. Tells others the person is blind (right)
            C. Carries bags

            Question 3: Who made the reading system for blind people?
            Answer: Louis Braille
            Answer: Braille

            4. A question with no right option
            a) One
            b) Two
        """.trimIndent()) { "id${++n}" }
        assertEquals(listOf("Which island is the capital of the Maldives?", "What does a white cane do? Choose all that are right.",
            "Who made the reading system for blind people?"), r.questions.map { it.text })
        assertEquals(listOf(QuizQuestion.ONE, QuizQuestion.MANY, QuizQuestion.WRITTEN), r.questions.map { it.kind })
        assertEquals(listOf("Addu", "Malé", "Fuvahmulah"), r.questions[0].options)
        assertEquals(2, r.questions[0].points)
        assertEquals(listOf(1), r.keys.getValue(r.questions[0].id).picks)
        assertEquals(listOf(0, 1), r.keys.getValue(r.questions[1].id).picks)
        assertEquals(listOf("Louis Braille", "Braille"), r.keys.getValue(r.questions[2].id).texts)
        assertEquals(listOf(4 to R.string.quiz_import_no_right), r.problems.map { it.number to it.message })
    }

    /** The same written in Dhivehi: Thaana letters for options, ޖަވާބު and ޕޮއިންޓް. */
    @Test
    fun questionsAreReadFromADhivehiDocument() {
        val r = mv.mns.ngo.data.QuizImport.read("1. ރާއްޖޭގެ ވެރިރަށަކީ؟\nހ) އައްޑޫ\nށ) މާލެ *\nޕޮއިންޓް: 2\n\n2. ބްރެއިލް ހެދީ ކާކު؟\nޖަވާބު: ލުއީ ބްރެއިލް") { java.util.UUID.randomUUID().toString() }
        assertEquals(listOf(QuizQuestion.ONE, QuizQuestion.WRITTEN), r.questions.map { it.kind })
        assertEquals(listOf("އައްޑޫ", "މާލެ"), r.questions[0].options)
        assertEquals(2, r.questions[0].points)
        assertEquals(listOf("ލުއީ ބްރެއިލް"), r.keys.getValue(r.questions[1].id).texts)
    }

    /** Owner, 2026-12-28: all at once, answers may open at a chosen time; the database gets that time for each question. */
    @Test
    fun allAtOnceCanOpenAtATime() {
        val opens = Date(now.time + hour)
        val w = QuizMath.windows(quiz.copy(opensAt = opens, endsAt = null))
        assertEquals(setOf(opens), w.values.map { it.from }.toSet())
        assertEquals(setOf(QuizMath.FAR_AHEAD), w.values.map { it.to }.toSet())
        assertTrue(QuizMath.windows(quiz.copy(opensAt = null)).isEmpty())
        // Before then, nobody it asks reads the questions' words.
        assertEquals(emptyList<String>(), QuizMath.readable(quiz.copy(opensAt = opens, windows = w), now, runs = false))
        assertEquals(quiz.questions.map { it.id }, QuizMath.readable(quiz.copy(opensAt = opens, windows = w), now, runs = true))
    }

    /** A document shared in fills a new quiz; its questions can then be moved, and they go out in that order. */
    @Test
    fun sharedQuestionsFillTheFormAndCanBeMoved() {
        var saved: Quiz? = null
        compose.setContent { NgoTheme { mv.mns.ngo.ui.quizzes.QuizFormPage(null, emptyMap(), emptyList(), emptyList(), busy = false, notice = null,
            onSave = { q, _ -> saved = q }, onBack = {}, sharedText = "1. First?\na) Yes *\nb) No\n\n2. Second?\nAnswer: Two") } }
        compose.onNodeWithText("2 questions read.").assertExists()
        compose.onNodeWithText("Add these 2 questions").performScrollTo().performClick()
        // The overview says what each part holds and what is missing.
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.startsWith("The quiz") && "Not finished" in it })
        compose.tapRow("Questions")
        compose.tapRow("Question 2 of 2. Second?")
        compose.onNodeWithText("Move question 2 up").performScrollTo().performClick()
        compose.onNodeWithText("Done, back to the questions").performScrollTo().performClick()
        compose.onNodeWithText("Moved. It is now question 1 of 2.").assertExists()
        compose.tapRow("Done, back to the quiz")
        compose.tapRow("The quiz")
        compose.type("Title", "Braille week")
        compose.onNodeWithText("Done, back to the quiz").performScrollTo().performClick()
        compose.tapRow("Save")
        assertEquals(listOf("Second?", "First?"), saved!!.questions.map { it.text })
    }

    /** Options each in their own box: the right one ticked, moved and removed, and the right answer follows its option. */
    @Test
    fun optionsAreWrittenInBoxesAndTheRightOneFollowsWhenMoved() {
        var saved: Pair<Quiz, Map<String, QuizKey>>? = null
        compose.setContent { NgoTheme { mv.mns.ngo.ui.quizzes.QuizFormPage(null, emptyMap(), emptyList(), emptyList(), busy = false, notice = null,
            onSave = { q, k -> saved = q to k }, onBack = {}) } }
        compose.tapRow("The quiz")
        compose.type("Title", "Dots")
        compose.onNodeWithText("Done, back to the quiz").performScrollTo().performClick()
        compose.tapRow("Questions")
        compose.tapRow("Question 1 of 1")
        compose.type("The question", "How many dots?")
        compose.type("Option 1", "4")
        compose.type("Option 2", "6")
        compose.onNodeWithText("Add an option").performScrollTo().performClick()
        compose.type("Option 3", "8")
        compose.onNodeWithText("Option 2 is a right answer").performScrollTo().performClick()
        compose.onNodeWithText("Move option 2 up").performScrollTo().performClick()
        compose.onNodeWithText("Remove option 3").performScrollTo().performClick()
        compose.onNodeWithText("Done, back to the questions").performScrollTo().performClick()
        compose.tapRow("Done, back to the quiz")
        compose.tapRow("Save")
        val (q, k) = saved!!
        assertEquals(listOf("6", "4"), q.questions.single().options)
        assertEquals(listOf(0), k.values.single().picks)
        assertNull(QuizMath.problem(q, k))
    }

    @Test
    fun eachQuizIsListedUnderWhereItStands() {
        val now = java.util.Date(1_000_000)
        val later = java.util.Date(2_000_000)
        val stage = { q: mv.mns.ngo.data.Quiz -> mv.mns.ngo.ui.quizzes.QuizStage.of(q, now) }
        val q = mv.mns.ngo.data.Quiz("q", "Ramazan quiz", status = mv.mns.ngo.data.Quiz.OPEN)
        assertEquals(mv.mns.ngo.ui.quizzes.QuizStage.OPEN, stage(q))
        assertEquals(mv.mns.ngo.ui.quizzes.QuizStage.SCHEDULED, stage(q.copy(opensAt = later)))
        assertEquals(mv.mns.ngo.ui.quizzes.QuizStage.DRAFT, stage(q.copy(status = mv.mns.ngo.data.Quiz.DRAFT)))
        assertEquals(mv.mns.ngo.ui.quizzes.QuizStage.ENDED, stage(q.copy(endsAt = java.util.Date(500_000))))
        assertEquals(mv.mns.ngo.ui.quizzes.QuizStage.RESULTS, stage(q.copy(status = mv.mns.ngo.data.Quiz.CLOSED)))
    }
}
