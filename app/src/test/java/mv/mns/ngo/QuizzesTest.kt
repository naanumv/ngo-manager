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
}
