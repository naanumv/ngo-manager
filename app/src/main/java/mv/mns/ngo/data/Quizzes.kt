package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Quizzes (owner, 2026-12-28): a tool of its own, not only for classes. Those given "Make and run quizzes" (a person, a
 * position or a committee, such as a quiz committee) make them, choose who answers (everyone, or chosen committees and
 * teams), open and close them; results, statistics and winners follow. The right answers are kept apart
 * ([QuizSource.key]) and read only by those who run quizzes until the quiz closes, so nobody can look them up while
 * answering.
 */
data class Quiz(
    val id: String,
    val title: String,
    val about: String = "",
    val status: String = DRAFT,
    /** Everyone in the organisation answers; otherwise the people of [groups] at the time it opened ([emails]). */
    val everyone: Boolean = true,
    val groups: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val questions: List<QuizQuestion> = emptyList(),
    /** How many winners are named when it closes (0: none). */
    val winners: Int = 3,
    /** Once closed: those with the best scores, in order, with their scores; and how many answered. */
    val results: List<QuizResult> = emptyList(),
    val answered: Int = 0
) {
    val points: Int get() = questions.sumOf { it.points }

    /** Whether [email] is asked to answer it. */
    fun asks(email: String): Boolean = everyone || email in emails

    companion object {
        const val DRAFT = "draft"
        const val OPEN = "open"
        const val CLOSED = "closed"
        const val MOST_QUESTIONS = 100
        const val MOST_OPTIONS = 8
    }
}

data class QuizQuestion(val text: String, val options: List<String>, val points: Int = 1)

data class QuizResult(val name: String, val score: Int)

/** One person's answers: the option chosen for each question (-1: none). */
data class QuizAnswer(val email: String, val name: String, val choices: List<Int>, val at: Date? = null)

/** Scores, winners and how each question went, worked out from the answers and the right answers. */
object QuizMath {
    fun score(quiz: Quiz, key: List<Int>, choices: List<Int>): Int =
        quiz.questions.indices.sumOf { i -> if (choices.getOrNull(i) != null && choices[i] >= 0 && choices[i] == key.getOrNull(i)) quiz.questions[i].points else 0 }

    /** Everyone's score, best first; the same score: who answered first. */
    fun ranking(quiz: Quiz, key: List<Int>, answers: List<QuizAnswer>): List<Pair<QuizAnswer, Int>> =
        answers.map { it to score(quiz, key, it.choices) }
            .sortedWith(compareByDescending<Pair<QuizAnswer, Int>> { it.second }.thenBy { it.first.at?.time ?: Long.MAX_VALUE })

    /** The winners: the first [Quiz.winners] of the ranking with any points. */
    fun winners(quiz: Quiz, key: List<Int>, answers: List<QuizAnswer>): List<QuizResult> =
        ranking(quiz, key, answers).filter { it.second > 0 }.take(quiz.winners).map { QuizResult(it.first.name, it.second) }

    /** For each question, how many of those who answered chose the right option (percent, 0 when nobody answered). */
    fun rightShare(quiz: Quiz, key: List<Int>, answers: List<QuizAnswer>): List<Int> = quiz.questions.indices.map { i ->
        if (answers.isEmpty()) 0 else answers.count { it.choices.getOrNull(i) == key.getOrNull(i) } * 100 / answers.size
    }

    /** The reason a quiz cannot be opened (a text resource), or null: a title, a question, each with two options and its right answer. */
    fun problem(quiz: Quiz, key: List<Int>): Int? = when {
        quiz.title.isBlank() -> mv.mns.ngo.R.string.quiz_title_needed
        quiz.questions.isEmpty() -> mv.mns.ngo.R.string.quiz_question_needed
        quiz.questions.any { q -> q.text.isBlank() || q.options.count { it.isNotBlank() } < 2 } -> mv.mns.ngo.R.string.quiz_options_needed
        quiz.questions.indices.any { i -> key.getOrNull(i)?.let { it in quiz.questions[i].options.indices } != true } -> mv.mns.ngo.R.string.quiz_answer_needed
        !quiz.everyone && quiz.groups.isEmpty() -> mv.mns.ngo.R.string.quiz_who_needed
        else -> null
    }
}

class QuizSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun quizzes(orgId: String) = db.collection("organizations/$orgId/quizzes")
    private fun keyDoc(orgId: String, id: String) = db.document("organizations/$orgId/quizzes/$id/private/key")
    private fun answers(orgId: String, id: String) = db.collection("organizations/$orgId/quizzes/$id/answers")

    /** Every quiz (those who run quizzes). */
    fun watchAll(orgId: String): Flow<Result<List<Quiz>>> = quizzes(orgId).watch { s -> s.documents.map { quizOf(it.id, it.data.orEmpty()) } }

    /** The quizzes this person is asked to answer, open or closed (drafts are never shown to them). */
    fun watchForMe(orgId: String, email: String): Flow<Result<List<Quiz>>> = combine(
        quizzes(orgId).whereEqualTo("everyone", true).whereIn("status", listOf(Quiz.OPEN, Quiz.CLOSED)).watch { s -> s.documents.map { quizOf(it.id, it.data.orEmpty()) } },
        quizzes(orgId).whereArrayContains("emails", email).watch { s -> s.documents.map { quizOf(it.id, it.data.orEmpty()) } }
    ) { a, b -> runCatching { (a.getOrThrow() + b.getOrThrow().filter { it.status != Quiz.DRAFT }).distinctBy { it.id } } }

    /** The right answers: those who run quizzes, or anyone once it is closed. */
    fun watchKey(orgId: String, id: String): Flow<Result<List<Int>>> = keyDoc(orgId, id).watch { d ->
        (d.get("answers") as? List<*>).orEmpty().map { (it as? Number)?.toInt() ?: -1 }
    }

    fun watchAnswers(orgId: String, id: String): Flow<Result<List<QuizAnswer>>> = answers(orgId, id).watch { s -> s.documents.map { answerOf(it.id, it.data.orEmpty()) } }

    fun watchMyAnswer(orgId: String, id: String, email: String): Flow<Result<QuizAnswer?>> =
        answers(orgId, id).document(email).watch { d -> if (d.exists()) answerOf(d.id, d.data.orEmpty()) else null }

    /** Saves a quiz being made (always a draft here) with its right answers apart. */
    suspend fun save(orgId: String, quiz: Quiz, key: List<Int>, actor: Actor): Pair<ActionResult, String> = try {
        val ref = if (quiz.id.isEmpty()) quizzes(orgId).document() else quizzes(orgId).document(quiz.id)
        db.batch().apply {
            set(ref, fields(quiz.copy(status = Quiz.DRAFT, emails = emptyList()), actor))
            set(keyDoc(orgId, ref.id), mapOf("answers" to key, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "quiz.saved", quiz.title.trim()))
        }.commit().await()
        ActionResult.Done to ref.id
    } catch (e: Exception) { ActionResult.Problem(messageForDatabaseError(e)) to quiz.id }

    /** Opens it to [emails] (the chosen committees' people now; none when it is for everyone). */
    suspend fun open(orgId: String, quiz: Quiz, emails: List<String>, actor: Actor): ActionResult = attempt {
        db.batch().apply {
            update(quizzes(orgId).document(quiz.id), mapOf("status" to Quiz.OPEN, "emails" to emails.distinct().take(2000),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "quiz.opened", quiz.title))
        }.commit().await()
    }

    /** Closes it with its results: the winners and how many answered, for everyone it asked. */
    suspend fun close(orgId: String, quiz: Quiz, results: List<QuizResult>, answered: Int, actor: Actor): ActionResult = attempt {
        db.batch().apply {
            update(quizzes(orgId).document(quiz.id), mapOf("status" to Quiz.CLOSED, "answered" to answered,
                "results" to results.map { mapOf("name" to it.name, "score" to it.score) }, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "quiz.closed", quiz.title))
        }.commit().await()
    }

    /** Sends one's answers, once. */
    suspend fun answer(orgId: String, quiz: Quiz, choices: List<Int>, name: String, actor: Actor): ActionResult = attempt {
        answers(orgId, quiz.id).document(actor.email).set(mapOf("name" to name.trim().take(200), "choices" to choices,
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    private fun fields(q: Quiz, actor: Actor) = hashMapOf<String, Any>(
        "title" to q.title.trim(), "about" to q.about.trim(), "status" to q.status, "everyone" to q.everyone, "groups" to q.groups,
        "emails" to q.emails, "winners" to q.winners, "results" to emptyList<Any>(), "answered" to 0,
        "questions" to q.questions.map { mapOf("text" to it.text.trim(), "options" to it.options.map(String::trim).filter(String::isNotEmpty), "points" to it.points) },
        "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    private fun quizOf(id: String, d: Map<String, Any?>) = Quiz(
        id = id, title = d["title"] as? String ?: "", about = d["about"] as? String ?: "", status = d["status"] as? String ?: Quiz.DRAFT,
        everyone = d["everyone"] as? Boolean ?: true, groups = (d["groups"] as? List<*>).orEmpty().filterIsInstance<String>(),
        emails = (d["emails"] as? List<*>).orEmpty().filterIsInstance<String>(), winners = (d["winners"] as? Number)?.toInt() ?: 3,
        questions = (d["questions"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let { m ->
            QuizQuestion(m["text"] as? String ?: "", (m["options"] as? List<*>).orEmpty().filterIsInstance<String>(), (m["points"] as? Number)?.toInt() ?: 1) } },
        results = (d["results"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let { m -> QuizResult(m["name"] as? String ?: "", (m["score"] as? Number)?.toInt() ?: 0) } },
        answered = (d["answered"] as? Number)?.toInt() ?: 0)

    private fun answerOf(id: String, d: Map<String, Any?>) = QuizAnswer(id, d["name"] as? String ?: "",
        (d["choices"] as? List<*>).orEmpty().map { (it as? Number)?.toInt() ?: -1 }, (d["updatedAt"] as? com.google.firebase.Timestamp)?.toDate())

    private suspend fun attempt(block: suspend () -> Unit): ActionResult = try { block(); ActionResult.Done } catch (e: Exception) { ActionResult.Problem(messageForDatabaseError(e)) }
}
