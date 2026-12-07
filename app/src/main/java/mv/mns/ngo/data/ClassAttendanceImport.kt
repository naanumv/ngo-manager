package mv.mns.ngo.data

import mv.mns.ngo.R
import java.util.Locale

/**
 * Bringing in a class's attendance kept elsewhere (owner, 2026-12-03: "the attendance the teachers marked in other
 * platforms"), in any of the three shapes attendance sheets have:
 *  - a register: one row per student, one column per day ("Name", "2026-11-01", "2026-11-03", ...), each cell a mark;
 *  - a list: one row per day ("Date", "Topic", "Present", "Notes"), those present named in one cell, separated by
 *    commas, semicolons or new lines (the others absent that day);
 *  - pairs: each day two columns, its date over the names and each name's mark beside it (owner, 2026-12-03: the
 *    Arabic teacher's sheet: 3, 2 or 1 for how well they took part, 0 absent, a reason written when excused); a name
 *    not on a day was not in the class then.
 * Nothing is guessed silently (owner: "make it smart", as the other imports): the sheet is first read as written
 * ([read]); then each name in it is matched to a student of the class, the same name at once and a close spelling
 * offered first ([guess], [closest]), and each mark word is given its meaning, the usual words at once ([known]) and
 * any other (in any language: "Haaziru", "Naadhey", "Salaam") chosen by the person bringing it in; numbers can be
 * participation marks ([build]'s numbers). Only then are the days made. On days the class already has, the sheet adds
 * what is missing (participation marks, reasons, students who joined later) and says where it differs; those
 * differences change only when chosen.
 */
object ClassAttendanceImport {
    /** The list's columns, as shown and copied. */
    val LIST_COLUMNS = listOf("Date", "Topic", "Present", "Notes")

    /** What a mark means. */
    const val PRESENT = "present"
    const val ABSENT = "absent"
    /** Absent with a reason given: counted as the class's plan says. */
    const val EXCUSED = "excused"
    /** Not counted that day: not in the class then, or not marked. */
    const val AWAY = "away"
    val MEANINGS = listOf(PRESENT, ABSENT, EXCUSED, AWAY)

    /** An empty cell, as a mark word. */
    const val EMPTY = ""

    // Teachers' registers too (owner, 2026-12-07: "Names of Teachers").
    private val NAME_HEADS = setOf("name", "student", "students", "student name", "full name", "names of students", "names",
        "teacher", "teachers", "teacher name", "names of teachers")
    private val DATE_HEADS = setOf("date", "day", "session date", "class date")
    private val TOPIC_HEADS = setOf("topic", "lesson", "subject", "what was taught")
    private val PRESENT_HEADS = setOf("present", "attended", "attendance", "students present", "who came")
    private val NOTES_HEADS = setOf("notes", "note", "remarks")

    private val KNOWN = mapOf(
        PRESENT to setOf("p", "present", "yes", "y", "1", "✓", "✔", "true", "here", "attended"),
        ABSENT to setOf("a", "absent", "no", "n", "0", "false", "x", "✗", "✘"),
        EXCUSED to setOf("e", "excused", "l", "leave", "on leave", "permission", "sick", "apology", "apologies")
    )

    /** The meaning of a usual mark word; null for any other (the person bringing it in chooses). An empty cell: absent, to be changed. */
    fun known(word: String): String? = if (word == EMPTY) ABSENT else KNOWN.entries.firstOrNull { simple(word) in it.value }?.key

    /**
     * One day as written: its row or column [line], [date], [topic], and each name's mark word, simple (a list: those
     * present, [Sheet.listed]); [written]: each mark as written, a reason kept as the teacher put it.
     */
    data class Day(val line: Int, val date: String, val topic: String, val marks: Map<String, String>, val written: Map<String, String> = emptyMap())

    data class Sheet(
        val days: List<Day>,
        /** The names in the sheet, as first written, in order. */
        val names: List<String>,
        /** Each mark word (simple; [EMPTY] for an empty cell) and how many times it is used, most used first. */
        val marks: List<Pair<String, Int>>,
        /** A list (those present named each day) rather than a register. */
        val listed: Boolean,
        val problems: List<ImportProblem>,
        /** Neither a register (dates across the top) nor a list (a date column) nor pairs were found. */
        val notReadable: Boolean
    ) {
        /** Marks beyond 1 and 0 are numbers: likely how well each took part (3, 2, 1), rather than present or not. */
        val markNumbers: Boolean get() = marks.any { (w, _) -> (whole(w) ?: 0) >= 2 }
    }

    /** A session ready to bring in, from row or column [line] (as people see it in their sheet); [named]: the students on it. */
    data class Row(val line: Int, val session: ClassSession, val named: Set<String> = emptySet())

    /**
     * Where the sheet differs from a day already kept, for one student: their attendance ([here], [sheet]: [PRESENT],
     * [ABSENT], [EXCUSED] or [AWAY]) or, the same attendance, their participation mark.
     */
    data class Difference(val date: String, val key: String, val here: String, val sheet: String, val markHere: Int? = null, val markSheet: Int? = null)

    /** A mark more than the class's most (owner's sheet: 33, meaning 3): taken as present, the mark left out. */
    data class TooHigh(val date: String, val name: String, val mark: Int)

    data class Check(
        val ready: List<Row>,
        /** Days the class already has a session on: left as they are, but for students added to the class after them. */
        val existingDays: List<String>,
        /** Students of the class not in a register at all: not counted on its days. */
        val notInSheet: List<String>,
        /**
         * Kept days with the marks of students added to the class after them (owner, 2026-12-03: the file brought in
         * again once a student was added), and how many marks that adds.
         */
        val filled: List<ClassSession> = emptyList(),
        val marksFilled: Int = 0,
        /** Those students' first day in the file: their joined date moves back to it. */
        val joinedBack: Map<String, String> = emptyMap(),
        /** On kept days: participation marks and reasons the sheet adds where there were none. */
        val participationAdded: Int = 0,
        val reasonsAdded: Int = 0,
        /** On kept days: where the sheet says otherwise (changed only when chosen). */
        val differences: List<Difference> = emptyList(),
        val tooHigh: List<TooHigh> = emptyList(),
        /** Days after the class ended (joined into another): left out. */
        val afterEnd: Int = 0,
        /** Marks of students on days before they came from a class joined into this one (those days are kept there). */
        val beforeJoined: Int = 0
    )

    fun simple(s: String) = s.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    /** A mark that is a whole number ("3", or "3.0" as some sheets keep it), else null. */
    fun whole(word: String): Int? = word.trim().toDoubleOrNull()?.takeIf { it >= 0 && it == Math.floor(it) && it < 1000 }?.toInt()

    /** How a student is marked on a day: [PRESENT], [EXCUSED], [AWAY] or [ABSENT]. */
    fun markOf(key: String, present: Set<String>, excused: Set<String>, away: Set<String>): String = when (key) {
        in present -> PRESENT
        in excused -> EXCUSED
        in away -> AWAY
        else -> ABSENT
    }

    /** Reads [table] as written. A day written twice: the later one is kept (a correction). */
    fun read(table: List<List<String>>): Sheet {
        val headAt = table.indexOfFirst { row -> row.any { simple(it) in DATE_HEADS || simple(it) in NAME_HEADS } }
        if (headAt < 0) return readPairs(table) ?: Sheet(emptyList(), emptyList(), emptyList(), false, emptyList(), notReadable = true)
        val head = table[headAt].map(::simple)
        val rows = table.drop(headAt + 1)
        val problems = mutableListOf<ImportProblem>()
        val names = LinkedHashMap<String, String>()
        fun named(raw: String) { if (raw.isNotBlank()) names.putIfAbsent(simple(raw), raw.trim()) }
        val dateCol = head.indexOfFirst { it in DATE_HEADS }
        val days = mutableListOf<Day>()
        val listed = dateCol >= 0
        if (listed) {
            val topicCol = head.indexOfFirst { it in TOPIC_HEADS }
            val presentCol = head.indexOfFirst { it in PRESENT_HEADS }
            val notesCol = head.indexOfFirst { it in NOTES_HEADS }
            rows.forEachIndexed { i, r ->
                if (r.all { it.isBlank() }) return@forEachIndexed
                val line = headAt + i + 2
                val raw = r.getOrNull(dateCol).orEmpty()
                val day = MemberImport.date(raw)
                if (day == null) { problems += ImportProblem(line, R.string.class_import_bad_date, listOf(raw)); return@forEachIndexed }
                val present = r.getOrNull(presentCol).orEmpty().split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                present.forEach(::named)
                // Notes about the day go with its topic (a session keeps one line about what was done).
                val topic = listOf(r.getOrNull(topicCol).orEmpty(), r.getOrNull(notesCol).orEmpty()).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(". ")
                days += Day(line, day, topic, present.associate { simple(it) to PRESENT })
            }
        } else {
            val nameCol = head.indexOfFirst { it in NAME_HEADS }
            val dayCols = table[headAt].mapIndexedNotNull { c, h -> if (c == nameCol) null else MemberImport.date(h)?.let { c to it } }
            if (dayCols.isEmpty()) return Sheet(emptyList(), emptyList(), emptyList(), false, emptyList(), notReadable = true)
            val people = rows.filter { simple(it.getOrNull(nameCol).orEmpty()).isNotEmpty() }
            people.forEach { named(it[nameCol]) }
            dayCols.forEach { (c, day) ->
                days += Day(c + 1, day, "", people.associate { r -> simple(r[nameCol]) to simple(r.getOrNull(c).orEmpty()) })
            }
        }
        return sheetOf(days, names, listed, problems)
    }

    /** The days read, a day written twice kept once (the later: a correction), with each mark word counted. */
    fun sheetOf(days: List<Day>, names: Map<String, String>, listed: Boolean, problems: List<ImportProblem>): Sheet {
        val kept = days.groupBy { it.date }.map { (_, same) -> same.last() }.sortedBy { it.date }
        val marks = if (listed) emptyList() else kept.flatMap { it.marks.values }.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.map { it.key to it.value }
        return Sheet(kept, names.values.toList(), marks, listed, problems, notReadable = false)
    }

    /**
     * Pairs: a row of dates (two or more), each over a column of names with their marks in the next column. A row with
     * no mark beside any of its names is the days' labels ("class 1"), kept as each day's topic. A name written twice
     * on a day (a copy left in the sheet) counts once, by its filled-in mark.
     */
    private fun readPairs(table: List<List<String>>): Sheet? {
        val headAt = table.indexOfFirst { row -> row.count { MemberImport.date(it) != null } >= 2 }
        if (headAt < 0) return null
        val head = table[headAt]
        val dayCols = head.mapIndexedNotNull { c, h -> MemberImport.date(h)?.let { c to it } }
        // Each date has its marks' column beside it, empty at the top (a register's dates are side by side).
        if (dayCols.any { (c, _) -> head.getOrNull(c + 1).orEmpty().isNotBlank() }) return null
        val rows = table.drop(headAt + 1).filter { r -> dayCols.any { (c, _) -> r.getOrNull(c).orEmpty().isNotBlank() } }
        val labels = rows.filter { r -> dayCols.all { (c, _) -> r.getOrNull(c + 1).orEmpty().isBlank() } }
        val people = rows - labels.toSet()
        val names = LinkedHashMap<String, String>()
        val days = dayCols.map { (c, day) ->
            val marks = LinkedHashMap<String, String>(); val written = LinkedHashMap<String, String>()
            people.forEach { r ->
                val raw = r.getOrNull(c).orEmpty().trim()
                if (raw.isEmpty()) return@forEach
                val n = simple(raw)
                val mark = r.getOrNull(c + 1).orEmpty().trim()
                if (n in marks && (mark.isEmpty() || marks[n] != EMPTY)) return@forEach
                names.putIfAbsent(n, raw)
                marks[n] = simple(mark); written[n] = mark
            }
            Day(c + 1, day, labels.mapNotNull { it.getOrNull(c)?.trim()?.ifEmpty { null } }.joinToString(". "), marks, written)
        }
        return sheetOf(days, names, listed = false, problems = emptyList())
    }

    /** How alike two names are, from 0 to 1 (the same letters, spaces and case aside, is 1). */
    fun closeness(a: String, b: String): Double {
        val x = simple(a).replace(" ", "")
        val y = simple(b).replace(" ", "")
        if (x.isEmpty() || y.isEmpty()) return 0.0
        var row = IntArray(y.length + 1) { it }
        for (i in 1..x.length) {
            val next = IntArray(y.length + 1); next[0] = i
            for (j in 1..y.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1)
            row = next
        }
        return 1.0 - row[y.length].toDouble() / maxOf(x.length, y.length)
    }

    /** The class's students, the closest to [name] first. */
    fun closest(name: String, students: List<ClassPerson>): List<ClassPerson> = students.sortedByDescending { closeness(name, it.name) }

    /**
     * Each name in the sheet with the student it is taken to be: the same name (case and spaces aside), or one written
     * alike that no other name in the sheet is closer to (a slip of a letter or two). Null: to be chosen.
     */
    fun guess(names: List<String>, students: List<ClassPerson>): Map<String, String?> {
        val byName = students.associateBy { simple(it.name) }
        val exact = names.associateWith { byName[simple(it)]?.key }
        val taken = exact.values.filterNotNull().toSet()
        return names.associateWith { n ->
            exact[n] ?: run {
                val open = students.filter { it.key !in taken }
                val best = open.maxByOrNull { closeness(n, it.name) } ?: return@run null
                val score = closeness(n, best.name)
                // Close, and clearly closer than anyone else.
                val second = open.filter { it.key != best.key }.maxOfOrNull { closeness(n, it.name) } ?: 0.0
                best.key.takeIf { score >= 0.75 && score - second >= 0.15 }
            }
        }
    }

    /**
     * The days ready to bring in: [who] gives each name's student (by its simple form; "" leaves the name out), and
     * [meaning] each mark word's meaning. A student not named on a day (in a register or pairs) is not counted that day.
     * [numbers]: whole numbers are participation marks, above 0 present with that mark (out of [outOf]; 0: the class keeps
     * none), 0 absent. A mark word that is not a usual one and means excused is kept as the reason.
     * On a day the class already has ([existingSessions]): a student added to the class after it gets the sheet's mark;
     * for the others the sheet only adds a participation mark or a reason where there is none, and where it differs
     * that is listed in [Check.differences] and changed only with [change].
     */
    fun build(sheet: Sheet, students: List<ClassPerson>, who: Map<String, String>, meaning: Map<String, String>,
              existingSessions: List<ClassSession>, numbers: Boolean = false, outOf: Int = 0, change: Boolean = false,
              /** The class's last day when it was joined into another ("": none): later days are left out. */
              lastDay: String = "",
              /** Students who came from a class joined into this one: their days before they came are not taken here. */
              cameFrom: Set<String> = emptySet(),
              newId: () -> String): Check {
        val existing = existingSessions.associateBy { it.date }
        val keyOf = sheet.names.associate { simple(it) to who[simple(it)].orEmpty() }.filterValues { it.isNotEmpty() }
        val inSheet = keyOf.values.toSet()
        val notInSheet = if (sheet.listed) emptyList() else students.filter { it.key !in inSheet }
        val tooHigh = mutableListOf<TooHigh>()
        val written = sheet.names.associateBy { simple(it) }
        val afterEnd = if (lastDay.isEmpty()) 0 else sheet.days.count { it.date > lastDay }
        var beforeJoined = 0
        val since = students.filter { it.key in cameFrom && it.joinedOn.isNotEmpty() }.associate { it.key to it.joinedOn }
        val rows = sheet.days.filter { lastDay.isEmpty() || it.date <= lastDay }.map { d ->
            val present = mutableSetOf<String>(); val excused = mutableSetOf<String>(); val away = mutableSetOf<String>()
            val marks = mutableMapOf<String, Int>(); val reasons = mutableMapOf<String, String>()
            d.marks.forEach { (name, mark) ->
                val key = keyOf[name] ?: return@forEach
                val n = if (numbers) whole(mark) else null
                when {
                    n != null && n > 0 -> {
                        present += key
                        if (outOf > 0) { if (n <= outOf) marks[key] = n else tooHigh += TooHigh(d.date, written[name] ?: name, n) }
                    }
                    n == 0 -> Unit
                    else -> when (meaning[mark] ?: known(mark)) {
                        PRESENT -> present += key
                        EXCUSED -> {
                            excused += key
                            // A reason written in the cell (not a usual mark word like "E") is kept as written.
                            if (mark != EMPTY && known(mark) == null) d.written[name]?.trim()?.ifEmpty { null }?.let { reasons[key] = it }
                        }
                        AWAY -> away += key
                    }
                }
            }
            // Before they came from the class joined into this one, their days are that class's.
            since.filter { (k, from) -> d.date < from && (k in present || k in excused) }.keys.forEach { k ->
                beforeJoined++; present -= k; excused -= k; marks -= k; reasons -= k; away += k
            }
            val named = d.marks.keys.mapNotNull { keyOf[it] }.filter { k -> since[k]?.let { d.date >= it } ?: true }.toSet()
            if (!sheet.listed) away += students.map { it.key }.filter { it !in named }
            Row(d.line, ClassSession(newId(), d.date, d.topic, present, marks, excused = excused - present,
                away = away - present - excused, reasons = reasons.filterKeys { it !in present }), named)
        }
        val (already, fresh) = rows.partition { it.session.date in existing }
        var filledCount = 0; var marksAdded = 0; var reasonsAdded = 0
        val joinedBack = mutableMapOf<String, String>()
        val differences = mutableListOf<Difference>()
        val filled = already.mapNotNull { row ->
            val kept = existing.getValue(row.session.date)
            val s = row.session
            var present = kept.present; var excused = kept.excused; var away = kept.away
            var marks = kept.participation; var reasons = kept.reasons
            fun take(k: String, mark: String) {
                present = if (mark == PRESENT) present + k else present - k
                excused = if (mark == EXCUSED) excused + k else excused - k
                away = if (mark == AWAY) away + k else away - k
                if (mark != PRESENT) marks = marks - k
                if (mark != EXCUSED) reasons = reasons - k
            }
            students.filter { it.key in row.named }.forEach { p ->
                val k = p.key
                val sheetMark = markOf(k, s.present, s.excused, s.away)
                val keptMark = markOf(k, kept.present, kept.excused, kept.away)
                // Added to the class after that day: the sheet's mark is theirs (owner: the file brought in again).
                if (p.joinedOn.isNotEmpty() && p.joinedOn > kept.date && sheetMark != AWAY) {
                    take(k, sheetMark)
                    s.participation[k]?.let { marks = marks + (k to it) }
                    s.reasons[k]?.let { reasons = reasons + (k to it) }
                    filledCount++
                    joinedBack[k] = minOf(joinedBack[k] ?: kept.date, kept.date)
                    return@forEach
                }
                if (sheetMark != keptMark) {
                    differences += Difference(kept.date, k, keptMark, sheetMark, kept.participation[k], s.participation[k])
                    if (!change) return@forEach
                    take(k, sheetMark)
                }
                val sheetGives = s.participation[k]
                val keptHas = kept.participation[k]
                when {
                    sheetMark != PRESENT || sheetGives == null -> Unit
                    keptHas == null || sheetMark != keptMark -> { marks = marks + (k to sheetGives); if (sheetMark == keptMark) marksAdded++ }
                    keptHas != sheetGives -> {
                        differences += Difference(kept.date, k, keptMark, sheetMark, keptHas, sheetGives)
                        if (change) marks = marks + (k to sheetGives)
                    }
                }
                val reason = s.reasons[k]
                if (sheetMark == EXCUSED && reason != null && reasons[k].isNullOrBlank() && (sheetMark == keptMark || change)) {
                    reasons = reasons + (k to reason); if (sheetMark == keptMark) reasonsAdded++
                }
            }
            kept.copy(present = present, excused = excused, away = away, participation = marks, reasons = reasons).takeIf { it != kept }
        }
        return Check(fresh, already.map { it.session.date }, notInSheet.map { it.name }, filled, filledCount, joinedBack,
            marksAdded, reasonsAdded, differences, tooHigh, afterEnd, beforeJoined)
    }

    /** Names chosen for the same student: each such student's name with the sheet's names (none: all apart). */
    fun chosenTwice(who: Map<String, String>, names: List<String>, students: List<ClassPerson>): List<Pair<String, List<String>>> =
        names.groupBy { who[simple(it)].orEmpty() }.filter { (key, same) -> key.isNotEmpty() && same.size > 1 }
            .map { (key, same) -> (students.firstOrNull { it.key == key }?.name ?: key) to same }
}
