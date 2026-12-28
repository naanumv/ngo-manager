package mv.mns.ngo.data

import mv.mns.ngo.R

/**
 * Quiz questions written in a document (owner, 2026-12-28: "write every question and answer in a document and bring
 * it in"), from a file, a share, Open with, or pasted text. Plain to write, as a teacher would:
 *
 *     1. Which island is the capital of the Maldives?
 *     a) Addu
 *     b) Malé *
 *     c) Fuvahmulah
 *     Points: 2
 *
 *     2. Which of these does a white cane do? (choose all that are right)
 *     a) Finds steps *
 *     b) Tells others the person is blind *
 *     c) Carries bags
 *
 *     3. Who made the reading system for blind people?
 *     Answer: Louis Braille
 *     Answer: Braille
 *
 * A question starts with its number ("1." "1)" "Q1." or "Question 1:"); its options start with a letter ("a)" "A."
 * "(a)"), the right ones marked with a star (or "(right)" or "✓"). More than one right option: choose all that are
 * right. No options but "Answer:" lines: a written answer, each line one way of writing it. "Points:" is optional (1).
 * Lines before the first question are left out (a title, instructions). In Dhivehi: options with a Thaana letter
 * ("ހ)"), and "ޖަވާބު:" and "ޕޮއިންޓް:" for Answer and Points.
 */
object QuizImport {
    data class Problem(val number: Int, val message: Int)

    data class Read(val questions: List<QuizQuestion>, val keys: Map<String, QuizKey>, val problems: List<Problem>)

    private val QUESTION = Regex("^\\s*(?:(?:question|q)\\s*)?(\\d{1,3})\\s*[.):-]\\s*(.*)$", RegexOption.IGNORE_CASE)
    // A letter, Latin or Thaana ("a)" "ހ)"): documents are written in English or Dhivehi.
    private val OPTION = Regex("^\\s*\\(?([a-zA-Z\\u0780-\\u07A5])\\s*[).:-]\\s*(.+)$")
    private val ANSWER = Regex("^\\s*(?:answer|right answer|correct answer|ޖަވާބު|ރަނގަޅު ޖަވާބު)\\s*[:=-]\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val POINTS = Regex("^\\s*(?:points?|marks?|ޕޮއިންޓް)\\s*[:=-]\\s*(\\d{1,3})\\s*$", RegexOption.IGNORE_CASE)
    private val RIGHT = Regex("\\s*(\\*|✓|✔|\\((?:right|correct)\\))\\s*$", RegexOption.IGNORE_CASE)

    /** The questions of [text], ids made with [newId], each with its right answers; and why any could not be read. */
    fun read(text: String, newId: () -> String): Read {
        val blocks = mutableListOf<Pair<Int, MutableList<String>>>()
        text.replace("\r", "").lines().forEach { line ->
            val q = QUESTION.find(line)
            // A question's number; an option "a. 1)" never starts one (it has a letter first).
            if (q != null && OPTION.find(line) == null) blocks += q.groupValues[1].toInt() to mutableListOf(q.groupValues[2].trim())
            else blocks.lastOrNull()?.second?.add(line)
        }
        val questions = mutableListOf<QuizQuestion>()
        val keys = mutableMapOf<String, QuizKey>()
        val problems = mutableListOf<Problem>()
        blocks.forEach { (number, lines) ->
            val words = StringBuilder(lines.first())
            val options = mutableListOf<String>()
            val picks = mutableListOf<Int>()
            val answers = mutableListOf<String>()
            var points = 1
            lines.drop(1).forEach { line ->
                val option = OPTION.find(line)
                val answer = ANSWER.find(line)
                val pts = POINTS.find(line)
                when {
                    pts != null -> points = pts.groupValues[1].toInt().coerceIn(1, 100)
                    answer != null -> answers += answer.groupValues[1].trim()
                    option != null -> {
                        val raw = option.groupValues[2].trim()
                        if (RIGHT.containsMatchIn(raw)) picks += options.size
                        options += raw.replace(RIGHT, "").trim()
                    }
                    // Words of the question going on over a line, before its options.
                    line.isNotBlank() && options.isEmpty() && answers.isEmpty() -> words.append(' ').append(line.trim())
                }
            }
            val wording = words.toString().trim()
            val problem = when {
                wording.isEmpty() -> R.string.quiz_import_no_words
                options.isNotEmpty() && options.size < 2 -> R.string.quiz_import_one_option
                options.isNotEmpty() && picks.isEmpty() -> R.string.quiz_import_no_right
                options.isEmpty() && answers.isEmpty() -> R.string.quiz_import_no_answer
                else -> null
            }
            if (problem != null) { problems += Problem(number, problem); return@forEach }
            val id = newId()
            val kind = when { options.isEmpty() -> QuizQuestion.WRITTEN; picks.size > 1 -> QuizQuestion.MANY; else -> QuizQuestion.ONE }
            questions += QuizQuestion(id, wording.take(2000), kind, options.map { it.take(300) }.take(20), points)
            keys[id] = QuizKey(picks, answers.map { it.take(300) }.take(20))
        }
        return Read(questions.take(100), keys, problems)
    }
}
