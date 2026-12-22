package mv.mns.ngo.data

import java.util.UUID
import kotlin.random.Random

/*
 * Recitation tests (owner, 2026-12-03): tests where a student recites what they have memorised and an examiner
 * listens (a Hifz class's exams, or any class that memorises a text in numbered parts). Nothing about any text, class
 * or organisation is fixed here: the class names its parts ("Juz") and the places in a part ("Page"), says how many
 * questions come with how much is memorised, how questions are given, the time, and the mistakes it marks and what
 * each takes off. It is a feature an organisation is given ([Feature.Recitation]); without it, none of this is seen.
 */

/**
 * How much a student has memorised: parts [from] to [to] (either way round: some memorise from the last part), and,
 * when it was chosen by surah and verse as each day is (owner, 2026-12-22: "make it same"), where it begins and ends.
 */
data class Memorised(val from: Int, val to: Int, val start: Quran.Place? = null, val end: Quran.Place? = null) {
    val low: Int get() = minOf(from, to)
    val high: Int get() = maxOf(from, to)
    val count: Int get() = high - low + 1
    val parts: List<Int> get() = (low..high).toList()

    companion object {
        /** From [start] to [end] (either way round), with the parts they are in. */
        fun of(start: Quran.Place, end: Quran.Place) = Memorised(Quran.partOf(start.surah, start.verse), Quran.partOf(end.surah, end.verse), start, end)

        /** "1-7", "1 to 7", "7" (one part), "26–30": as written in a sheet. */
        fun read(text: String): Memorised? {
            val n = Regex("\\d+").findAll(text).map { it.value.toInt() }.toList()
            return when (n.size) {
                1 -> Memorised(n[0], n[0])
                2 -> Memorised(n[0], n[1])
                else -> null
            }?.takeIf { it.low >= 1 }
        }
    }
}

/** A kind of mistake the examiner marks (lahn jali, lahn khafi, a reminder...), and the marks each one takes off. */
data class MistakeKind(val id: String, val name: String, val takesOff: Double) {
    companion object {
        fun newId(): String = "k" + UUID.randomUUID().toString().replace("-", "").take(8)
    }
}

/**
 * How a class's recitation test goes. Parts: [partName] ("Juz"), [parts] of them, each with [places] places a question
 * starts at ([placeName], "Page"). Questions: [perBlock] for every [blockSize] parts memorised, counted upwards (with
 * 5 and 4: 3 parts give 4 questions, 7 give 8, 11 give 12). [drawing]: how they are given. Time: [timer], [minutes].
 * Marks: out of [total], each mistake taking off its kind's marks, never below 0.
 */
data class RecitationRules(
    val partName: String = "",
    val parts: Int = 30,
    val placeName: String = "",
    val places: Int = 20,
    val blockSize: Int = 5,
    val perBlock: Int = 4,
    val drawing: String = DRAW_APP,
    /** The numbers a student picks from (1 to [numbers]), when they pick. */
    val numbers: Int = 20,
    val timer: String = TIMER_NONE,
    val minutes: Double = 2.0,
    val total: Double = 100.0,
    val mistakes: List<MistakeKind> = emptyList()
) {
    /** How many questions someone who memorised [m] is asked. */
    fun questionCount(m: Memorised): Int = blocks(m).size * perBlock

    /** The parts memorised in blocks of [blockSize], from the first memorised. */
    fun blocks(m: Memorised): List<List<Int>> = m.parts.chunked(blockSize.coerceAtLeast(1))

    /** How many numbers the student picks: none, one, one for each block, or one for each question. */
    fun numbersToPick(m: Memorised): Int = when (drawing) {
        DRAW_ONE_NUMBER -> 1
        DRAW_NUMBER_PER_BLOCK -> blocks(m).size
        DRAW_NUMBER_PER_QUESTION -> questionCount(m)
        else -> 0
    }

    /** The whole time a student has, in minutes (null: no timer). Per question with time carried forward: questions × minutes. */
    fun minutesFor(m: Memorised): Double? = when (timer) {
        TIMER_CARRY -> questionCount(m) * minutes
        TIMER_EACH -> questionCount(m) * minutes
        TIMER_STUDENT -> minutes
        else -> null
    }

    /**
     * The questions given to someone who memorised [m]: each a part and a place in it, inside what they memorised, none
     * twice. [test] and the [picked] numbers decide them, so the same numbers always give the same questions (the
     * examiner can show how they were drawn); drawn by the app, [seed] (kept once drawn) does.
     */
    fun draw(m: Memorised, test: String, student: String, picked: List<Int>, seed: Long): List<RecitationQuestion> {
        val blocks = blocks(m)
        val used = mutableSetOf<Pair<Int, Int>>()
        fun from(random: Random, partsIn: List<Int>, count: Int, number: Int?): List<RecitationQuestion> = (1..count).mapNotNull {
            // A place not given yet; with few parts and places, as many as there are.
            var q: Pair<Int, Int>? = null
            repeat(50) { if (q == null) { val c = partsIn[random.nextInt(partsIn.size)] to (random.nextInt(places.coerceAtLeast(1)) + 1); if (c !in used) q = c } }
            q?.let { used += it; RecitationQuestion(it.first, it.second, number) }
        }
        fun random(vararg keys: Any) = Random(keys.joinToString("|").hashCode().toLong())
        return when (drawing) {
            // Each block of parts gets its own questions (4 for every 5 parts means 4 from each 5), so a student who
            // memorised ten is never asked only from the first five (review, 2026-12-05).
            DRAW_ONE_NUMBER -> picked.firstOrNull()?.let { n ->
                val random = random(test, n, m.low, m.high)
                blocks.flatMap { block -> from(random, block, perBlock, n) }
            }.orEmpty()
            DRAW_NUMBER_PER_BLOCK -> blocks.flatMapIndexed { i, block ->
                picked.getOrNull(i)?.let { n -> from(random(test, n, block.first(), block.last()), block, perBlock, n) }.orEmpty()
            }
            DRAW_NUMBER_PER_QUESTION -> picked.flatMap { n -> from(random(test, n, m.low, m.high), m.parts, 1, n) }
            DRAW_APP -> Random(seed xor student.hashCode().toLong()).let { random -> blocks.flatMap { block -> from(random, block, perBlock, null) } }
            else -> emptyList()
        }
    }

    companion object {
        /** The app draws the questions at once. */
        const val DRAW_APP = "app"
        /** The student picks one number, which holds all their questions. */
        const val DRAW_ONE_NUMBER = "oneNumber"
        /** The student picks a number for each block of parts, each holding that block's questions. */
        const val DRAW_NUMBER_PER_BLOCK = "numberPerBlock"
        /** The student picks a number for each question. */
        const val DRAW_NUMBER_PER_QUESTION = "numberPerQuestion"
        /** The examiner asks their own questions and notes where each started; the app checks it is inside the range. */
        const val DRAW_EXAMINER = "examiner"
        val DRAWINGS = listOf(DRAW_APP, DRAW_ONE_NUMBER, DRAW_NUMBER_PER_BLOCK, DRAW_NUMBER_PER_QUESTION, DRAW_EXAMINER)

        const val TIMER_NONE = "none"
        /** Minutes per question, the time left carried to the next (owner's case: 2 minutes, 8 questions: 16 minutes). */
        const val TIMER_CARRY = "carry"
        /** Minutes for each question on its own. */
        const val TIMER_EACH = "each"
        /** One time for the whole of each student's test. */
        const val TIMER_STUDENT = "student"
        val TIMERS = listOf(TIMER_NONE, TIMER_CARRY, TIMER_EACH, TIMER_STUDENT)

        fun write(r: RecitationRules): Map<String, Any?> = mapOf("partName" to r.partName.trim(), "parts" to r.parts, "placeName" to r.placeName.trim(),
            "places" to r.places, "blockSize" to r.blockSize, "perBlock" to r.perBlock, "drawing" to r.drawing, "numbers" to r.numbers,
            "timer" to r.timer, "minutes" to r.minutes, "total" to r.total,
            "mistakes" to r.mistakes.map { mapOf("id" to it.id, "name" to it.name.trim(), "takesOff" to it.takesOff) })

        fun read(v: Any?): RecitationRules? {
            val m = v as? Map<*, *> ?: return null
            fun int(k: String, d: Int) = (m[k] as? Number)?.toInt() ?: d
            fun num(k: String, d: Double) = (m[k] as? Number)?.toDouble() ?: d
            return RecitationRules(m["partName"] as? String ?: "", int("parts", 30), m["placeName"] as? String ?: "", int("places", 20),
                int("blockSize", 5), int("perBlock", 4), (m["drawing"] as? String)?.takeIf { it in DRAWINGS } ?: DRAW_APP, int("numbers", 20),
                (m["timer"] as? String)?.takeIf { it in TIMERS } ?: TIMER_NONE, num("minutes", 2.0), num("total", 100.0),
                (m["mistakes"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { k ->
                    (k["id"] as? String)?.let { MistakeKind(it, k["name"] as? String ?: "", (k["takesOff"] as? Number)?.toDouble() ?: 0.0) }
                })
        }
    }
}

/** One question: the [part] and the [place] in it where the student starts reciting; [number] picked for it, if any. */
data class RecitationQuestion(val part: Int, val place: Int, val number: Int? = null,
                              /** Mistakes the examiner marked, by kind. */
                              val mistakes: Map<String, Int> = emptyMap())

/**
 * One student's recitation: what they had memorised, the numbers they picked, their questions as marked, the seed the
 * app drew with, and whether the examiner finished it (then its mark is theirs).
 */
data class RecitationSheet(
    val memorised: Memorised,
    val picked: List<Int> = emptyList(),
    val questions: List<RecitationQuestion> = emptyList(),
    val seed: Long = 0,
    val finished: Boolean = false,
    val note: String = "",
    /**
     * When the examiner started the time, and the question on now with when it began (milliseconds; 0: not started),
     * kept with the sheet so leaving the page, or the phone, never restarts a student's time (review, 2026-12-05).
     */
    val startedAt: Long = 0,
    val current: Int = 0,
    val currentAt: Long = 0
) {
    /** What the mistakes take off, and the mark: [RecitationRules.total] less that, never below 0. */
    fun takenOff(rules: RecitationRules): Double = questions.sumOf { q ->
        q.mistakes.entries.sumOf { (kind, n) -> (rules.mistakes.firstOrNull { it.id == kind }?.takesOff ?: 0.0) * n }
    }

    fun mark(rules: RecitationRules): Double = (rules.total - takenOff(rules)).coerceAtLeast(0.0)

    companion object {
        fun write(s: RecitationSheet): Map<String, Any?> = mapOf("from" to s.memorised.from, "to" to s.memorised.to, "picked" to s.picked,
            "questions" to s.questions.map { q -> mapOf("part" to q.part, "place" to q.place, "number" to q.number, "mistakes" to q.mistakes) },
            "seed" to s.seed, "finished" to s.finished, "note" to s.note.trim(), "startedAt" to s.startedAt, "current" to s.current,
            "currentAt" to s.currentAt)

        fun read(v: Any?): RecitationSheet? {
            val m = v as? Map<*, *> ?: return null
            fun int(x: Any?) = (x as? Number)?.toInt()
            return RecitationSheet(Memorised(int(m["from"]) ?: return null, int(m["to"]) ?: return null),
                (m["picked"] as? List<*>).orEmpty().mapNotNull(::int),
                (m["questions"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { q ->
                    RecitationQuestion(int(q["part"]) ?: return@mapNotNull null, int(q["place"]) ?: 1, int(q["number"]),
                        (q["mistakes"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, n) -> (k as? String)?.let { it to (int(n) ?: 0) } }.toMap())
                },
                (m["seed"] as? Number)?.toLong() ?: 0, m["finished"] == true, m["note"] as? String ?: "",
                (m["startedAt"] as? Number)?.toLong() ?: 0, int(m["current"]) ?: 0, (m["currentAt"] as? Number)?.toLong() ?: 0)
        }
    }
}
