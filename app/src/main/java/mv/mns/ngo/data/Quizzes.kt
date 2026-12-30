package mv.mns.ngo.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Date

/**
 * Quizzes (owner, 2026-12-28): a tool of its own, run by those given "Make and run quizzes" (a person, a position or a
 * quiz committee). One quiz fits the ways an organisation runs them, chosen in plain words:
 * - its questions come all at once, or one a day (as BVISM's daily question in Ramazan);
 * - a question asks to choose one option, to choose all that apply, or to write the answer (written answers are matched
 *   to the right one, close spellings suggested, and those who run it decide);
 * - results come out when it is closed, or by themselves at a chosen day and time; with one a day, each day's right
 *   answer may be shown when that day ends;
 * - winners are those with the most points, the most answers given, or the most days in a row, for the whole quiz
 *   and, if chosen, each week;
 * - those answering give the details asked, filled in from their member record.
 * The right answers are kept apart and read only by those who run it until they are out; everything is live.
 */
data class Quiz(
    val id: String,
    val title: String,
    val about: String = "",
    val status: String = DRAFT,
    val everyone: Boolean = true,
    val groups: List<String> = emptyList(),
    /** The chosen committees' people when it opened (the database checks answers against them). */
    val emails: List<String> = emptyList(),
    val questions: List<QuizQuestion> = emptyList(),
    /** [ALL_AT_ONCE] or [DAILY]. */
    val schedule: String = ALL_AT_ONCE,
    /** One a day: the first day (yyyy-MM-dd); question n opens n days later, from the start of the day to its end. */
    val firstDay: String = "",
    /**
     * One a day: the time each question opens and closes on its day (owner, 2026-12-28: "every morning 6 o'clock"),
     * as HH:mm; a closing time not after the opening one closes it the next day.
     */
    val dayOpens: String = "00:00",
    val dayCloses: String = "23:59",
    /** All at once: when answers open (owner, 2026-12-28); null: as soon as it is opened. */
    val opensAt: Date? = null,
    /** Each day's own questions: how many open together on one day (owner, 2026-12-28: "not limited to one"). */
    val perDay: Int = 1,
    /** All at once: answers close by themselves at this time (null: when it is closed). */
    val endsAt: Date? = null,
    /** Results come out by themselves at this time (null: when it is closed). */
    val resultsAt: Date? = null,
    /** One a day: each day's right answer is shown when that day ends. */
    val revealEach: Boolean = false,
    /**
     * Each person gets the questions open together in their own order ([shuffleQuestions]: a day's own among
     * themselves, never into another day), and a choice question's choices in their own order ([shuffleChoices]), the
     * same every time they come back (owner, 2026-12-30). Answers keep the choices as written; results list them so.
     */
    val shuffleQuestions: Boolean = false,
    val shuffleChoices: Boolean = false,
    /** [BY_POINTS], [BY_ANSWERS] or [BY_STREAK]. */
    val winnersBy: String = BY_POINTS,
    val winners: Int = 3,
    /** One a day: winners of each week too. */
    val weekly: Boolean = false,
    /** Member form fields asked from those answering, filled in from their record. */
    val ask: List<String> = emptyList(),
    /** When each question may be answered (question id to its window), worked out when saved. */
    val windows: Map<String, QuizWindow> = emptyMap()
) {
    val points: Int get() = questions.sumOf { it.points }

    fun asks(email: String): Boolean = everyone || email.lowercase() in emails

    /** Whether the results are out at [now]: closed, or its results time passed. */
    fun resultsOut(now: Date): Boolean = status == CLOSED || (status == OPEN && resultsAt?.let { !now.before(it) } == true)

    /** Whether answers are still taken at [now] (open, and not past its end). */
    fun takesAnswers(now: Date): Boolean = status == OPEN && endsAt?.let { now.before(it) } != false && !resultsOut(now)

    /** Whether question [q] may be answered at [now]. */
    fun openFor(q: QuizQuestion, now: Date): Boolean = takesAnswers(now) && windows[q.id]?.let { !now.before(it.from) && now.before(it.to) } != false

    /** Whether question [q]'s right answer may be shown at [now] to those it asked. */
    fun revealed(q: QuizQuestion, now: Date): Boolean = resultsOut(now) || (revealEach && windows[q.id]?.let { !now.before(it.to) } == true)

    companion object {
        const val DRAFT = "draft"
        const val OPEN = "open"
        const val CLOSED = "closed"
        const val ALL_AT_ONCE = "once"
        const val DAILY = "daily"
        const val BY_POINTS = "points"
        const val BY_ANSWERS = "answers"
        const val BY_STREAK = "streak"
        const val MOST_QUESTIONS = 100
        const val MOST_OPTIONS = 8
    }
}

data class QuizWindow(val from: Date, val to: Date)

/** [kind]: [ONE] option, [MANY] (all that apply) or [WRITTEN]. */
data class QuizQuestion(val id: String, val text: String, val kind: String = ONE, val options: List<String> = emptyList(), val points: Int = 1) {
    companion object {
        const val ONE = "one"
        const val MANY = "many"
        const val WRITTEN = "written"
    }
}

/** A question's right answer: the right options, or the written answers taken as right. */
data class QuizKey(val picks: List<Int> = emptyList(), val texts: List<String> = emptyList())

/** One answer given: the options picked, or the words written; when. */
data class QuizGiven(val picks: List<Int> = emptyList(), val text: String = "", val at: Date? = null)

/** One person's answers, question by question. */
data class QuizAnswer(val email: String, val name: String, val given: Map<String, QuizGiven>)

/** How a written answer compares with the right ones. */
enum class Match { RIGHT, CLOSE, DIFFERENT }

data class QuizStanding(val email: String, val name: String, val points: Int, val answered: Int, val streak: Int, val lastAt: Long)

object QuizMath {
    /**
     * The order [me] sees [quiz]'s questions in: each one's place (0 first). Questions open together (one day's, or all
     * of a quiz answered at once) keep the places they have between them, in [me]'s own order when shuffled; the same
     * order every time, on any phone, as it comes from the quiz and the person alone.
     */
    fun places(quiz: Quiz, me: String): Map<String, Int> {
        val ids = quiz.questions.map { it.id }
        if (!quiz.shuffleQuestions) return ids.withIndex().associate { it.value to it.index }
        val together = ids.withIndex().groupBy { quiz.windows[it.value]?.from }
        return together.values.flatMap { group ->
            val places = group.map { it.index }
            group.map { it.value }.shuffled(java.util.Random(seed(quiz.id, me, "q"))).zip(places)
        }.toMap()
    }

    /** The order [me] sees [q]'s choices in: the choices' places as written, in the order shown. */
    fun choiceOrder(quiz: Quiz, q: QuizQuestion, me: String): List<Int> =
        if (!quiz.shuffleChoices || q.kind == QuizQuestion.WRITTEN) q.options.indices.toList()
        else q.options.indices.shuffled(java.util.Random(seed(quiz.id, me, q.id)))

    /** A number from the quiz, the person and what is ordered: the same on every phone (Java's string hash is fixed). */
    private fun seed(quiz: String, me: String, what: String): Long = "$quiz|${me.lowercase()}|$what".hashCode().toLong()

    /** Words compared without case, spaces, marks or vowel signs' differences in spacing. */
    fun normal(s: String): String = s.lowercase().replace(Regex("[\\s\\p{P}]+"), "")

    /** How [text] compares with the right [texts]: the same, close (a small spelling difference), or different. */
    fun match(text: String, texts: List<String>): Match {
        val t = normal(text)
        if (t.isEmpty()) return Match.DIFFERENT
        if (texts.any { normal(it) == t }) return Match.RIGHT
        val close = texts.any { k -> val n = normal(k); n.isNotEmpty() && distance(n, t) <= maxOf(1, n.length / 5) }
        return if (close) Match.CLOSE else Match.DIFFERENT
    }

    /** Letters to change, add or remove to turn [a] into [b]. */
    fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    /**
     * Whether [g] is right: options exactly the right ones; a written answer as decided by those who run it ([marked])
     * or, until they decide, when it matches a right answer.
     */
    fun right(q: QuizQuestion, key: QuizKey?, g: QuizGiven?, marked: Boolean?): Boolean {
        if (g == null || key == null) return false
        return when (q.kind) {
            QuizQuestion.WRITTEN -> marked ?: (match(g.text, key.texts) == Match.RIGHT)
            else -> g.picks.toSet() == key.picks.toSet() && g.picks.isNotEmpty()
        }
    }

    /** Each person's points, answers given and longest run of days answered in a row, over [questions]. */
    fun standings(quiz: Quiz, questions: List<QuizQuestion>, keys: Map<String, QuizKey>, answers: List<QuizAnswer>,
                  marks: Map<String, Map<String, Boolean>>): List<QuizStanding> = answers.map { a ->
        val mine = questions.filter { it.id in a.given }
        val points = mine.filter { q -> right(q, keys[q.id], a.given[q.id], marks[a.email]?.get(q.id)) }.sumOf { it.points }
        // Days in a row: each day's questions together, a day counting when any of them was answered.
        var best = 0; var run = 0
        questions.chunked(quiz.perDay.coerceIn(1, MOST_PER_DAY)).forEach { day ->
            if (day.any { it.id in a.given }) { run++; best = maxOf(best, run) } else run = 0
        }
        QuizStanding(a.email, a.name, points, mine.size, best, mine.maxOfOrNull { a.given[it.id]?.at?.time ?: 0L } ?: 0L)
    }

    /** Best first, as the quiz chooses its winners; level: who finished first. */
    fun ranking(quiz: Quiz, standings: List<QuizStanding>): List<QuizStanding> = standings.sortedWith(
        compareByDescending<QuizStanding> { when (quiz.winnersBy) { Quiz.BY_ANSWERS -> it.answered; Quiz.BY_STREAK -> it.streak; else -> it.points } }
            .thenByDescending { it.points }.thenBy { it.lastAt })

    /** The number the winners are chosen by. */
    fun measure(quiz: Quiz, s: QuizStanding): Int = when (quiz.winnersBy) { Quiz.BY_ANSWERS -> s.answered; Quiz.BY_STREAK -> s.streak; else -> s.points }

    fun winners(quiz: Quiz, ranked: List<QuizStanding>): List<QuizStanding> = ranked.filter { measure(quiz, it) > 0 }.take(quiz.winners)

    /** One a day: the questions week by week (7 days each). */
    fun weeks(quiz: Quiz): List<List<QuizQuestion>> = if (quiz.schedule != Quiz.DAILY) emptyList() else quiz.questions.chunked(7 * quiz.perDay.coerceIn(1, MOST_PER_DAY))

    /**
     * Each question's time to be answered, as the database checks it: day by day, or, all at once from a chosen
     * opening time (until its end, or far ahead when it ends by being closed); none when it opens on being opened.
     */
    fun windows(quiz: Quiz): Map<String, QuizWindow> = when {
        quiz.schedule == Quiz.DAILY -> dailyWindows(quiz)
        quiz.opensAt != null -> quiz.questions.associate { it.id to QuizWindow(quiz.opensAt, quiz.endsAt ?: FAR_AHEAD) }
        else -> emptyMap()
    }

    /** "No end": a quiz that ends when it is closed (its window must have an end for the database). */
    val FAR_AHEAD = Date(4_102_444_800_000L)

    /** [quiz] with the words of its questions from [asks] (those not given yet keep what the quiz itself holds). */
    fun withAsks(quiz: Quiz, asks: Map<String, QuizQuestion>): Quiz =
        quiz.copy(questions = quiz.questions.map { q -> asks[q.id]?.let { a -> q.copy(text = a.text, options = a.options) } ?: q })

    /** The most questions one day may have. */
    const val MOST_PER_DAY = 20

    /**
     * The questions whose words one may read at [now] (those who run it: every one): all of them once it is open, or,
     * day by day, those whose day has begun. The database decides the same and gives no other.
     */
    fun readable(quiz: Quiz, now: Date, runs: Boolean): List<String> =
        quiz.questions.map { it.id }.filter { id -> runs || quiz.windows[id]?.let { !now.before(it.from) } ?: true }

    /** For each question, the share of those who answered it who were right (percent). */
    fun rightShare(quiz: Quiz, keys: Map<String, QuizKey>, answers: List<QuizAnswer>, marks: Map<String, Map<String, Boolean>>): List<Pair<Int, Int>> =
        quiz.questions.map { q ->
            val gave = answers.filter { q.id in it.given }
            val right = gave.count { a -> right(q, keys[q.id], a.given[q.id], marks[a.email]?.get(q.id)) }
            gave.size to (if (gave.isEmpty()) 0 else right * 100 / gave.size)
        }

    /** One a day: question n from the start of [firstDay] + n days to its end, on this phone's clock. */
    fun dailyWindows(quiz: Quiz): Map<String, QuizWindow> {
        val start = runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).parse(quiz.firstDay) }.getOrNull() ?: return emptyMap()
        val (oh, om) = clock(quiz.dayOpens) ?: (0 to 0)
        val (ch, cm) = clock(quiz.dayCloses) ?: (23 to 59)
        return quiz.questions.mapIndexed { i, q ->
            val day = i / quiz.perDay.coerceIn(1, MOST_PER_DAY)
            val from = Calendar.getInstance().apply { time = start; add(Calendar.DAY_OF_YEAR, day); set(Calendar.HOUR_OF_DAY, oh); set(Calendar.MINUTE, om) }
            val to = Calendar.getInstance().apply { time = start; add(Calendar.DAY_OF_YEAR, day); set(Calendar.HOUR_OF_DAY, ch); set(Calendar.MINUTE, cm) }
            if (!to.after(from)) to.add(Calendar.DAY_OF_YEAR, 1)
            q.id to QuizWindow(from.time, to.time)
        }.toMap()
    }

    /** "06:30" as (6, 30); null when it is not a time of day. */
    fun clock(text: String): Pair<Int, Int>? = Regex("^(\\d{1,2}):(\\d{2})$").find(text.trim())?.destructured
        ?.let { (h, m) -> (h.toInt() to m.toInt()).takeIf { it.first in 0..23 && it.second in 0..59 } }

    /** The reason it cannot be opened yet (a text resource), or null. */
    /** What one question still needs (its words, two options, its right answer), or null. */
    fun questionProblem(q: QuizQuestion, k: QuizKey?): Int? = when {
        q.text.isBlank() || (q.kind != QuizQuestion.WRITTEN && q.options.count(String::isNotBlank) < 2) -> mv.mns.ngo.R.string.quiz_options_needed
        if (q.kind == QuizQuestion.WRITTEN) k?.texts?.any(String::isNotBlank) != true
        else k?.picks?.let { p -> p.isNotEmpty() && p.all { it in q.options.indices } && (q.kind == QuizQuestion.MANY || p.size == 1) } != true -> mv.mns.ngo.R.string.quiz_answer_needed
        else -> null
    }

    fun problem(quiz: Quiz, keys: Map<String, QuizKey>): Int? = when {
        quiz.title.isBlank() -> mv.mns.ngo.R.string.quiz_title_needed
        quiz.questions.isEmpty() -> mv.mns.ngo.R.string.quiz_question_needed
        quiz.questions.any { it.text.isBlank() || (it.kind != QuizQuestion.WRITTEN && it.options.count(String::isNotBlank) < 2) } -> mv.mns.ngo.R.string.quiz_options_needed
        quiz.questions.any { q -> val k = keys[q.id]
            if (q.kind == QuizQuestion.WRITTEN) k?.texts?.any(String::isNotBlank) != true else k?.picks?.let { p -> p.isNotEmpty() && p.all { it in q.options.indices } && (q.kind == QuizQuestion.MANY || p.size == 1) } != true
        } -> mv.mns.ngo.R.string.quiz_answer_needed
        !quiz.everyone && quiz.groups.isEmpty() -> mv.mns.ngo.R.string.quiz_who_needed
        quiz.schedule == Quiz.DAILY && quiz.firstDay.isBlank() -> mv.mns.ngo.R.string.quiz_first_day_needed
        else -> null
    }
}

class QuizSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun quizzes(orgId: String) = db.collection("organizations/$orgId/quizzes")
    private fun keys(orgId: String, id: String) = db.collection("organizations/$orgId/quizzes/$id/private")
    private fun answers(orgId: String, id: String) = db.collection("organizations/$orgId/quizzes/$id/answers")
    /**
     * Each question's words and options, one record each (owner, 2026-12-28: no one may see a question before its
     * time): the database gives one only once its day has begun, and to those who run the quiz always.
     */
    private fun asks(orgId: String, id: String) = db.collection("organizations/$orgId/quizzes/$id/asks")

    /** The words of [ids] (see [QuizMath.readable]), live; a question not given (yet) is left out. */
    fun watchAsks(orgId: String, id: String, ids: List<String>): Flow<Map<String, QuizQuestion>> {
        val flows = ids.map { q -> asks(orgId, id).document(q).watch { d -> if (d.exists()) q to QuizQuestion(q, d.getString("text").orEmpty(), "", strings(d.get("options"))) else null } }
        return if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyMap())
        else combine(flows) { parts -> parts.mapNotNull { it.getOrNull() }.toMap() }
    }

    fun watchAll(orgId: String): Flow<Result<List<Quiz>>> = quizzes(orgId).watch { s -> s.documents.map { quizOf(it.id, it.data.orEmpty()) } }

    fun watchForMe(orgId: String, email: String): Flow<Result<List<Quiz>>> = combine(
        quizzes(orgId).whereEqualTo("everyone", true).whereIn("status", listOf(Quiz.OPEN, Quiz.CLOSED)).watch { s -> s.documents.map { quizOf(it.id, it.data.orEmpty()) } },
        quizzes(orgId).whereArrayContains("emails", email.lowercase()).watch { s -> s.documents.map { quizOf(it.id, it.data.orEmpty()) } }
    ) { a, b -> runCatching { (a.getOrThrow() + b.getOrThrow().filter { it.status != Quiz.DRAFT }).distinctBy { it.id } } }

    /** One quiz, live: a question put right while someone reads it shows at once. */
    fun watchOne(orgId: String, id: String): Flow<Result<Quiz?>> = quizzes(orgId).document(id).watch { d -> if (d.exists()) quizOf(d.id, d.data.orEmpty()) else null }

    /**
     * The right answers one may read, live, question by question (each kept in its own record, so a day's answer can be
     * shown when its day ends while the others stay hidden); also the written answers' decisions ("marks").
     */
    fun watchKeys(orgId: String, id: String, questions: List<String>): Flow<Map<String, QuizKey>> {
        val flows = questions.map { q -> keys(orgId, id).document(q).watch { d -> q to keyOf(d.data.orEmpty()) } }
        return if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyMap()) else combine(flows) { parts -> parts.mapNotNull { it.getOrNull() }.toMap() }
    }

    fun watchMarks(orgId: String, id: String): Flow<Result<Map<String, Map<String, Boolean>>>> = keys(orgId, id).document(MARKS).watch { d ->
        d.data.orEmpty().filterKeys { it !in STAMPS }.mapNotNull { (email, v) ->
            (v as? Map<*, *>)?.mapNotNull { (q, r) -> (q as? String)?.let { key -> (r as? Boolean)?.let { key to it } } }?.toMap()?.let { email to it }
        }.toMap()
    }

    fun watchAnswers(orgId: String, id: String): Flow<Result<List<QuizAnswer>>> = answers(orgId, id).watch { s -> s.documents.map { answerOf(it.id, it.data.orEmpty()) } }

    fun watchMyAnswer(orgId: String, id: String, email: String): Flow<Result<QuizAnswer?>> =
        answers(orgId, id).document(email.lowercase()).watch { d -> if (d.exists()) answerOf(d.id, d.data.orEmpty()) else null }

    /** Saves the quiz and its right answers; its windows worked out again. Open quizzes may be put right too. */
    suspend fun save(orgId: String, quiz: Quiz, keyOf: Map<String, QuizKey>, actor: Actor): Pair<ActionResult, String> = try {
        val ref = if (quiz.id.isEmpty()) quizzes(orgId).document() else quizzes(orgId).document(quiz.id)
        val windows = QuizMath.windows(quiz)
        // Questions taken out (only before it opens): their words go too.
        val gone = if (quiz.id.isEmpty()) emptyList() else asks(orgId, ref.id).get().await().documents.map { it.id } - quiz.questions.map { it.id }.toSet()
        db.batch().apply {
            gone.forEach { delete(asks(orgId, ref.id).document(it)) }
            set(ref, fields(quiz.copy(windows = windows), actor, new = quiz.id.isEmpty()), com.google.firebase.firestore.SetOptions.merge())
            quiz.questions.forEach { q ->
                set(asks(orgId, ref.id).document(q.id), mapOf("text" to q.text.trim(), "options" to q.options.map(String::trim).filter(String::isNotEmpty),
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                val k = keyOf[q.id] ?: QuizKey()
                set(keys(orgId, ref.id).document(q.id), mapOf("picks" to k.picks, "texts" to k.texts.map(String::trim).filter(String::isNotEmpty),
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            }
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "quiz.saved", quiz.title.trim()))
        }.commit().await()
        ActionResult.Done to ref.id
    } catch (e: Exception) { ActionResult.Problem(messageForDatabaseError(e)) to quiz.id }

    suspend fun open(orgId: String, quiz: Quiz, emails: List<String>, actor: Actor): ActionResult = attempt {
        db.batch().apply {
            update(quizzes(orgId).document(quiz.id), mapOf("status" to Quiz.OPEN, "everyone" to quiz.everyone, "emails" to emails.map(String::lowercase).distinct().take(2000),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "quiz.opened", quiz.title))
        }.commit().await()
        Push.tell(orgId, Push.QUIZ, "opened", quiz.id)
    }

    /** Closes it: no more answers, and the results are out for everyone it asked. */
    suspend fun close(orgId: String, quiz: Quiz, actor: Actor): ActionResult = attempt {
        db.batch().apply {
            update(quizzes(orgId).document(quiz.id), mapOf("status" to Quiz.CLOSED, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "quiz.closed", quiz.title))
        }.commit().await()
        Push.tell(orgId, Push.QUIZ, "closed", quiz.id)
    }

    /**
     * The details asked of those who answered [quiz] (ID card, address and the like) removed once it is closed and they
     * are no longer needed (reviewer, 2026-12-30: how long they are kept); answers and results stay.
     */
    suspend fun removeDetails(orgId: String, quiz: Quiz, emails: List<String>, actor: Actor): ActionResult = attempt {
        emails.map { it.lowercase() }.distinct().chunked(400).forEach { part ->
            db.batch().apply { part.forEach { delete(answers(orgId, quiz.id).document(it).collection("private").document("details")) } }.commit().await()
        }
        db.collection("organizations/$orgId/auditLog").document().set(historyEntry(actor, "member", "quiz.detailsRemoved", quiz.title)).await()
    }

    /** A written answer decided right or wrong by those who run it. */
    suspend fun mark(orgId: String, quiz: String, email: String, question: String, right: Boolean, actor: Actor): ActionResult = attempt {
        keys(orgId, quiz).document(MARKS).set(mapOf(email to mapOf(question to right), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()),
            com.google.firebase.firestore.SetOptions.merge()).await()
    }

    /** One answer, once: the database takes it only while that question is open. */
    suspend fun answer(orgId: String, quiz: Quiz, question: QuizQuestion, given: QuizGiven, name: String, details: Map<String, String>?, actor: Actor): ActionResult = attempt {
        val ref = answers(orgId, quiz.id).document(actor.email.lowercase())
        db.batch().apply {
            set(ref, mapOf("name" to name.trim().take(200), "last" to question.id,
                "given" to mapOf(question.id to mapOf("picks" to given.picks, "text" to given.text.trim().take(1000), "at" to FieldValue.serverTimestamp())),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()), com.google.firebase.firestore.SetOptions.merge())
            details?.let { set(ref.collection("private").document("details"), mapOf("values" to it, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())) }
        }.commit().await()
    }

    private fun fields(q: Quiz, actor: Actor, new: Boolean) = hashMapOf<String, Any?>(
        "title" to q.title.trim(), "about" to q.about.trim(), "everyone" to q.everyone, "groups" to q.groups,
        // Only what each question is (its kind and points): its words are in asks, given out at its time.
        "questions" to q.questions.map { mapOf("id" to it.id, "kind" to it.kind, "points" to it.points) },
        "perDay" to q.perDay.coerceIn(1, QuizMath.MOST_PER_DAY), "opensAt" to q.opensAt?.let { Timestamp(it) },
        "qids" to q.questions.map { it.id }, "schedule" to q.schedule, "firstDay" to q.firstDay,
        "dayOpens" to q.dayOpens, "dayCloses" to q.dayCloses,
        "endsAt" to q.endsAt?.let { Timestamp(it) }, "resultsAt" to q.resultsAt?.let { Timestamp(it) }, "revealEach" to q.revealEach,
        "shuffleQuestions" to q.shuffleQuestions, "shuffleChoices" to q.shuffleChoices,
        "winnersBy" to q.winnersBy, "winners" to q.winners, "weekly" to q.weekly, "ask" to q.ask,
        "windows" to q.windows.mapValues { (_, w) -> mapOf("from" to Timestamp(w.from), "to" to Timestamp(w.to)) },
        "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
    ).apply { if (new) { put("status", Quiz.DRAFT); put("emails", emptyList<String>()) } }

    private fun quizOf(id: String, d: Map<String, Any?>) = Quiz(
        id = id, title = d["title"] as? String ?: "", about = d["about"] as? String ?: "", status = d["status"] as? String ?: Quiz.DRAFT,
        everyone = d["everyone"] as? Boolean ?: true, groups = strings(d["groups"]), emails = strings(d["emails"]),
        questions = (d["questions"] as? List<*>).orEmpty().mapIndexedNotNull { i, it -> (it as? Map<*, *>)?.let { m ->
            QuizQuestion(m["id"] as? String ?: "q$i", m["text"] as? String ?: "", m["kind"] as? String ?: QuizQuestion.ONE, strings(m["options"]),
                (m["points"] as? Number)?.toInt() ?: 1) } },
        schedule = d["schedule"] as? String ?: Quiz.ALL_AT_ONCE, firstDay = d["firstDay"] as? String ?: "",
        dayOpens = d["dayOpens"] as? String ?: "00:00", dayCloses = d["dayCloses"] as? String ?: "23:59",
        perDay = (d["perDay"] as? Number)?.toInt() ?: 1, opensAt = (d["opensAt"] as? Timestamp)?.toDate(),
        endsAt = (d["endsAt"] as? Timestamp)?.toDate(), resultsAt = (d["resultsAt"] as? Timestamp)?.toDate(), revealEach = d["revealEach"] == true,
        shuffleQuestions = d["shuffleQuestions"] == true, shuffleChoices = d["shuffleChoices"] == true,
        winnersBy = d["winnersBy"] as? String ?: Quiz.BY_POINTS, winners = (d["winners"] as? Number)?.toInt() ?: 3, weekly = d["weekly"] == true,
        ask = strings(d["ask"]),
        windows = (d["windows"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> val m = v as? Map<*, *>
            val from = (m?.get("from") as? Timestamp)?.toDate(); val to = (m?.get("to") as? Timestamp)?.toDate()
            if (k is String && from != null && to != null) k to QuizWindow(from, to) else null }.toMap())

    private fun keyOf(d: Map<String, Any?>) = QuizKey((d["picks"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() }, strings(d["texts"]))

    private fun answerOf(id: String, d: Map<String, Any?>) = QuizAnswer(id, d["name"] as? String ?: "",
        (d["given"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> val m = v as? Map<*, *> ?: return@mapNotNull null
            (k as? String)?.let { it to QuizGiven((m["picks"] as? List<*>).orEmpty().mapNotNull { p -> (p as? Number)?.toInt() }, m["text"] as? String ?: "",
                (m["at"] as? Timestamp)?.toDate()) } }.toMap())

    private fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()

    private suspend fun attempt(block: suspend () -> Unit): ActionResult = try { block(); ActionResult.Done } catch (e: Exception) { ActionResult.Problem(messageForDatabaseError(e)) }

    companion object {
        /** The record of written answers' decisions, beside the right answers. */
        const val MARKS = "marks"
        private val STAMPS = setOf("updatedBy", "updatedAt")
    }
}
