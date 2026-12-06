package mv.mns.ngo

import mv.mns.ngo.data.ClassLesson
import mv.mns.ngo.data.LessonsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Lesson notes a teacher writes for the students to read (owner, 2026-12-06). */
class ClassLessonsTest {
    @Test
    fun aLessonNeedsATitleAndItsWords_andKeepsAllItsParts() {
        assertEquals(R.string.lesson_error_title, ClassLesson.problem(ClassLesson("l", " ", "2026-12-06", "Text")))
        assertEquals(R.string.lesson_error_text, ClassLesson.problem(ClassLesson("l", "Lesson 1", "2026-12-06", " ")))
        val l = ClassLesson("l1", "Lesson 1", "2026-12-06", "Greetings\nwww.bvism.mv", shared = false, byName = "Teacher", byEmail = "t@bvism.mv")
        assertNull(ClassLesson.problem(l))
        assertEquals(l, LessonsSource.read("l1", LessonsSource.write(l)))
    }

    @Test
    fun newestDayFirst() {
        val a = ClassLesson("a", "B lesson", "2026-12-01", "x")
        val b = ClassLesson("b", "A lesson", "2026-12-06", "x")
        val c = ClassLesson("c", "C lesson", "2026-12-06", "x")
        assertEquals(listOf("b", "c", "a"), listOf(a, b, c).sortedWith(ClassLesson.ORDER).map { it.id })
    }
}
