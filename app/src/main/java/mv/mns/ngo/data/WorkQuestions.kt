package mv.mns.ngo.data

import java.util.Locale
import java.util.UUID

/*
 * Questions answered in the app (owner, 2026-12-02, classes stage 2): a teacher builds a test, an exercise or an
 * assignment from questions; students answer in the app (with TalkBack, one question at a time on one page) and hand
 * it in; questions with a right answer are marked by the app, written answers by the teacher, and the total is the
 * student's mark, which reaches them as the class's part says. Students never receive the right answers: their copy of
 * the questions has none (see [WorkQuestion.forStudents]).
 */

/**
 * One question: its [type], the question [text], the [options] to choose from (choice types), the right answers
 * ([correct]: options' texts, or the accepted answers to fill in a blank) and its [marks].
 */
data class WorkQuestion(
    val id: String,
    val type: String,
    val text: String,
    val options: List<String> = emptyList(),
    val correct: List<String> = emptyList(),
    val marks: Double = 1.0
) {
    /** Marked by the app (a right answer exists); otherwise the teacher marks it. */
    val autoMarked: Boolean get() = type in AUTO

    /** The question as students receive it: no right answers. */
    fun forStudents(): WorkQuestion = copy(correct = emptyList())

    /**
     * The mark an [answer] earns: all of the marks or none (several answers: exactly the right ones). Null for written
     * answers, which the teacher marks.
     */
    fun markOf(answer: List<String>): Double? {
        val given = answer.map { it.trim() }.filter { it.isNotEmpty() }
        return when (type) {
            ONE, TRUE_FALSE -> if (given.size == 1 && given[0] in correct) marks else 0.0
            SEVERAL -> if (given.toSet() == correct.toSet() && given.isNotEmpty()) marks else 0.0
            BLANK -> if (given.size == 1 && correct.any { same(it, given[0]) }) marks else 0.0
            else -> null
        }
    }

    companion object {
        const val ONE = "one"
        const val SEVERAL = "several"
        const val TRUE_FALSE = "trueFalse"
        const val BLANK = "blank"
        const val SHORT = "short"
        const val LONG = "long"
        val TYPES = listOf(ONE, SEVERAL, TRUE_FALSE, BLANK, SHORT, LONG)
        private val AUTO = setOf(ONE, SEVERAL, TRUE_FALSE, BLANK)

        /** True or false questions' two options, kept as words the app gives in the reader's language. */
        const val TRUE = "@true"
        const val FALSE = "@false"

        fun newId(): String = "q" + UUID.randomUUID().toString().replace("-", "").take(8)

        /** A blank's answer matches whatever the case, spaces or a full stop at the end ("Malé" is "male "). */
        private fun same(a: String, b: String): Boolean = simple(a) == simple(b)
        private fun simple(s: String) = s.trim().trimEnd('.').lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

        /** Checks for a question: a text resource, or null when it can be saved. */
        fun problem(q: WorkQuestion): Int? = when {
            q.text.isBlank() -> mv.mns.ngo.R.string.question_error_text
            q.marks <= 0 -> mv.mns.ngo.R.string.question_error_marks
            q.type in setOf(ONE, SEVERAL) && q.options.count { it.isNotBlank() } < 2 -> mv.mns.ngo.R.string.question_error_options
            q.type in setOf(ONE, SEVERAL, TRUE_FALSE) && q.correct.none { it in q.options } -> mv.mns.ngo.R.string.question_error_correct
            q.type == ONE && q.correct.size != 1 -> mv.mns.ngo.R.string.question_error_correct
            q.type == BLANK && q.correct.none { it.isNotBlank() } -> mv.mns.ngo.R.string.question_error_blank
            else -> null
        }

        fun write(q: WorkQuestion): Map<String, Any> = mapOf("id" to q.id, "type" to q.type, "text" to q.text.trim(),
            "options" to q.options.map { it.trim() }.filter { it.isNotEmpty() }, "correct" to q.correct.map { it.trim() }.filter { it.isNotEmpty() },
            "marks" to q.marks)

        fun read(m: Map<*, *>): WorkQuestion? {
            val id = m["id"] as? String ?: return null
            return WorkQuestion(id, (m["type"] as? String)?.takeIf { it in TYPES } ?: SHORT, m["text"] as? String ?: "",
                (m["options"] as? List<*>).orEmpty().filterIsInstance<String>(), (m["correct"] as? List<*>).orEmpty().filterIsInstance<String>(),
                (m["marks"] as? Number)?.toDouble() ?: 1.0)
        }

        fun readAll(v: Any?): List<WorkQuestion> = (v as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull(::read)
    }
}

/**
 * One student's answers to work done in the app: [answers] by question id (choices' texts, or what they wrote), and
 * whether they [handedIn] it (then it no longer changes), on [handedInOn].
 */
data class WorkAnswers(val work: String, val email: String, val answers: Map<String, List<String>> = emptyMap(),
                       val handedIn: Boolean = false, val handedInOn: String = "") {
    companion object {
        /** One document per student and work: the work's id and the student's email. */
        fun idOf(work: String, email: String) = "${work}__$email"
    }
}

/** A student's mark for work done in the app: what the app marked, what the teacher gave written answers, and the total. */
object WorkMarking {
    /** Marks by question: the app's for questions with a right answer, the teacher's ([written]) for the others. */
    fun byQuestion(questions: List<WorkQuestion>, answers: WorkAnswers?, written: Map<String, Double>): Map<String, Double?> =
        questions.associate { q -> q.id to (if (q.autoMarked) answers?.let { q.markOf(it.answers[q.id].orEmpty()) } ?: 0.0 else written[q.id]) }

    /** The total, once every written answer has its mark; null while one is still to be marked (or not handed in). */
    fun total(questions: List<WorkQuestion>, answers: WorkAnswers?, written: Map<String, Double>): Double? {
        if (answers == null || !answers.handedIn) return null
        val marks = byQuestion(questions, answers, written)
        return if (marks.values.any { it == null }) null else marks.values.sumOf { it ?: 0.0 }
    }

    fun outOf(questions: List<WorkQuestion>): Double = questions.sumOf { it.marks }
}
