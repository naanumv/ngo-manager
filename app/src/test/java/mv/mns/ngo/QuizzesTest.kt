package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Quiz
import mv.mns.ngo.data.QuizAnswer
import mv.mns.ngo.data.QuizMath
import mv.mns.ngo.data.QuizQuestion
import mv.mns.ngo.data.QuizResult
import mv.mns.ngo.ui.quizzes.AnswerPage
import mv.mns.ngo.ui.quizzes.QuizListPage
import mv.mns.ngo.ui.quizzes.QuizResultPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Date

/** Quizzes (owner, 2026-12-28): scores, winners, statistics, and answering once. */
@RunWith(RobolectricTestRunner::class)
class QuizzesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val quiz = Quiz("q1", "Braille week quiz", status = Quiz.OPEN, winners = 2, questions = listOf(
        QuizQuestion("How many dots in a Braille cell?", listOf("4", "6", "8")),
        QuizQuestion("Who made Braille?", listOf("Louis Braille", "Helen Keller"), points = 2)))
    private val key = listOf(1, 0)

    @Test
    fun scoresWinnersAndHowEachQuestionWent() {
        val a = QuizAnswer("a@x.mv", "Aminath", listOf(1, 0), Date(2000))
        val b = QuizAnswer("b@x.mv", "Ali", listOf(1, 1), Date(1000))
        val c = QuizAnswer("c@x.mv", "Hussain", listOf(1, 0), Date(1500))
        assertEquals(3, QuizMath.score(quiz, key, a.choices))
        assertEquals(1, QuizMath.score(quiz, key, b.choices))
        // The same score: who answered first comes first.
        assertEquals(listOf(QuizResult("Hussain", 3), QuizResult("Aminath", 3)), QuizMath.winners(quiz, key, listOf(a, b, c)))
        assertEquals(listOf(100, 66), QuizMath.rightShare(quiz, key, listOf(a, b, c)))
    }

    @Test
    fun aQuizOpensOnlyWhenComplete() {
        assertNull(QuizMath.problem(quiz, key))
        assertEquals(R.string.quiz_answer_needed, QuizMath.problem(quiz, listOf(1)))
        assertEquals(R.string.quiz_options_needed, QuizMath.problem(quiz.copy(questions = listOf(QuizQuestion("Q", listOf("only")))), listOf(0)))
        assertEquals(R.string.quiz_who_needed, QuizMath.problem(quiz.copy(everyone = false), key))
    }

    @Test
    fun answeringAsksBeforeSendingOnce() {
        var sent: List<Int>? = null
        compose.setContent { NgoTheme { AnswerPage(quiz, busy = false, notice = null, onSend = { sent = it }, onBack = {}) } }
        compose.onNodeWithText("6").performScrollTo().performClick()
        compose.onNodeWithText("Answered 1 of 2").assertExists()
        compose.onNodeWithText("Send my answers").performScrollTo().performClick()
        compose.onNodeWithText("1 not answered yet. Send your answers anyway? They cannot be changed after.").assertExists()
        compose.onNodeWithText("Yes, send them").performScrollTo().performClick()
        assertEquals(listOf(1, -1), sent)
    }

    @Test
    fun aClosedQuizShowsMyScoreWinnersAndTheRightAnswers() {
        val closed = quiz.copy(status = Quiz.CLOSED, results = listOf(QuizResult("Hussain", 3)), answered = 3)
        compose.setContent { NgoTheme { QuizResultPage(closed, QuizAnswer("me@x.mv", "Me", listOf(1, 1)), key, null, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.contains("Winners") && rows.contains("1. Hussain: 3"))
        assertTrue(rows.toString(), rows.any { it.startsWith("2. Who made Braille? The right answer: Louis Braille. You chose Helen Keller.") })
    }

    @Test
    fun theListPutsWhatAsksMeFirst() {
        compose.setContent { NgoTheme { QuizListPage(listOf(quiz), emptyList(), runs = false, email = "me@x.mv", notice = null, returnTo = null,
            onOpen = {}, onAnswer = {}, onMake = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertEquals("Open for you", rows.first())
        assertTrue(rows.toString(), rows[1].startsWith("Braille week quiz. 2 questions"))
    }
}
