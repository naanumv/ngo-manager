package mv.mns.ngo

import mv.mns.ngo.data.Quiz
import mv.mns.ngo.data.QuizMath
import mv.mns.ngo.data.QuizQuestion
import mv.mns.ngo.data.QuizWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.Date

/** Owner, 2026-12-30: each person their own order of questions and choices, when the quiz says so. */
class QuizShuffleTest {
    private val day1 = QuizWindow(Date(1_000), Date(2_000))
    private val day2 = QuizWindow(Date(3_000), Date(4_000))
    private val questions = (1..8).map { QuizQuestion("q$it", "Question $it", options = listOf("A", "B", "C", "D")) } +
        QuizQuestion("w", "Write", QuizQuestion.WRITTEN)
    private val quiz = Quiz("quiz1", "Roadha quiz", questions = questions,
        windows = questions.associate { it.id to if (it.id in setOf("q1", "q2", "q3", "q4")) day1 else day2 })

    @Test
    fun offKeepsTheOrderAsWritten() {
        assertEquals(questions.indices.toList(), questions.map { QuizMath.places(quiz, "a@x.mv").getValue(it.id) })
        assertEquals(listOf(0, 1, 2, 3), QuizMath.choiceOrder(quiz, questions[0], "a@x.mv"))
    }

    @Test
    fun eachPersonTheirOwnOrder_theSameEveryTime_neverIntoAnotherDay() {
        val on = quiz.copy(shuffleQuestions = true, shuffleChoices = true)
        val people = (1..10).map { "p$it@x.mv" }
        val orders = people.map { p -> QuizMath.places(on, p) }
        // The same order every time for one person.
        assertEquals(orders[0], QuizMath.places(on, "P1@x.mv"))
        // Different people, different orders.
        assertNotEquals(1, orders.map { o -> questions.sortedBy { o[it.id] }.map { it.id } }.distinct().size)
        // A day's questions keep that day's places.
        orders.forEach { o ->
            assertEquals(setOf(0, 1, 2, 3), listOf("q1", "q2", "q3", "q4").map { o.getValue(it) }.toSet())
            assertEquals(setOf(4, 5, 6, 7, 8), listOf("q5", "q6", "q7", "q8", "w").map { o.getValue(it) }.toSet())
        }
        // Choices: every choice once, in each person's own order; a written answer has none to shuffle.
        val choiceOrders = people.map { QuizMath.choiceOrder(on, questions[0], it) }
        choiceOrders.forEach { assertEquals(listOf(0, 1, 2, 3), it.sorted()) }
        assertNotEquals(1, choiceOrders.distinct().size)
        assertEquals(emptyList<Int>(), QuizMath.choiceOrder(on, questions.last(), "p1@x.mv"))
    }
}
