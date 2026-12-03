package mv.mns.ngo.data

import mv.mns.ngo.R
import java.util.Locale

/**
 * Bringing in a class's attendance kept elsewhere (owner, 2026-12-03: "the attendance the teachers marked in other
 * platforms"), in either of the two shapes attendance sheets have:
 *  - a register: one row per student, one column per day ("Name", "2026-11-01", "2026-11-03", ...), each cell a mark;
 *  - a list: one row per day ("Date", "Topic", "Present", "Notes"), those present named in one cell, separated by
 *    commas, semicolons or new lines (the others absent that day).
 * Nothing is guessed silently (owner: "make it smart", as the other imports): the sheet is first read as written
 * ([read]); then each name in it is matched to a student of the class, the same name at once and a close spelling
 * offered first ([guess], [closest]), and each mark word is given its meaning, the usual words at once ([known]) and
 * any other (in any language: "Haaziru", "Naadhey", "Salaam") chosen by the person bringing it in; only then are the
 * days made ([build]). Days the class already has a session on are left as they are.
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

    private val NAME_HEADS = setOf("name", "student", "students", "student name", "full name", "names of students", "names")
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

    /** One day as written: its row or column [line], [date], [topic], and each name's mark word (a list: those present, [listed]). */
    data class Day(val line: Int, val date: String, val topic: String, val marks: Map<String, String>)

    data class Sheet(
        val days: List<Day>,
        /** The names in the sheet, as first written, in order. */
        val names: List<String>,
        /** Each mark word (simple; [EMPTY] for an empty cell) and how many times it is used, most used first. */
        val marks: List<Pair<String, Int>>,
        /** A list (those present named each day) rather than a register. */
        val listed: Boolean,
        val problems: List<ImportProblem>,
        /** Neither a register (dates across the top) nor a list (a date column) was found. */
        val notReadable: Boolean
    )

    /** A session ready to bring in, from row or column [line] (as people see it in their sheet). */
    data class Row(val line: Int, val session: ClassSession)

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
        val joinedBack: Map<String, String> = emptyMap()
    )

    fun simple(s: String) = s.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    /** Reads [table] as written. A day written twice: the later one is kept (a correction). */
    fun read(table: List<List<String>>): Sheet {
        val headAt = table.indexOfFirst { row -> row.any { simple(it) in DATE_HEADS || simple(it) in NAME_HEADS } }
        if (headAt < 0) return Sheet(emptyList(), emptyList(), emptyList(), false, emptyList(), notReadable = true)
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
        val kept = days.groupBy { it.date }.map { (_, same) -> same.last() }.sortedBy { it.date }
        val marks = if (listed) emptyList() else kept.flatMap { it.marks.values }.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.map { it.key to it.value }
        return Sheet(kept, names.values.toList(), marks, listed, problems, notReadable = false)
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
     * [meaning] each mark word's meaning. A student of the class absent from a register is not counted on its days.
     */
    fun build(sheet: Sheet, students: List<ClassPerson>, who: Map<String, String>, meaning: Map<String, String>,
              existingSessions: List<ClassSession>, newId: () -> String): Check {
        val existing = existingSessions.map { it.date }.toSet()
        val keyOf = sheet.names.associate { simple(it) to who[simple(it)].orEmpty() }.filterValues { it.isNotEmpty() }
        val inSheet = keyOf.values.toSet()
        val notInSheet = if (sheet.listed) emptyList() else students.filter { it.key !in inSheet }
        val rows = sheet.days.map { d ->
            val present = mutableSetOf<String>(); val excused = mutableSetOf<String>(); val away = mutableSetOf<String>()
            d.marks.forEach { (name, mark) ->
                val key = keyOf[name] ?: return@forEach
                when (meaning[mark] ?: known(mark)) {
                    PRESENT -> present += key
                    EXCUSED -> excused += key
                    AWAY -> away += key
                }
            }
            away += notInSheet.map { it.key }
            Row(d.line, ClassSession(newId(), d.date, d.topic, present, excused = excused - present, away = away - present - excused))
        }
        val (already, fresh) = rows.partition { it.session.date in existing }
        // On a kept day, only a student added to the class after it gets the file's mark; nobody else's changes.
        val later = students.filter { it.joinedOn.isNotEmpty() }.associateBy { it.key }
        var count = 0
        val joinedBack = mutableMapOf<String, String>()
        val filled = already.mapNotNull { row ->
            val kept = existingSessions.firstOrNull { it.date == row.session.date } ?: return@mapNotNull null
            val keys = later.values.filter { it.joinedOn > kept.date }.map { it.key }.filter { k ->
                k in row.session.present || k in row.session.excused || (k in row.session.away && k !in notInSheet.map { it.key })
            }
            if (keys.isEmpty()) return@mapNotNull null
            keys.forEach { k -> count++; joinedBack[k] = minOf(joinedBack[k] ?: kept.date, kept.date) }
            kept.copy(present = kept.present + keys.filter { it in row.session.present },
                excused = kept.excused + keys.filter { it in row.session.excused },
                away = kept.away - keys.toSet() + keys.filter { it in row.session.away })
        }
        return Check(fresh, already.map { it.session.date }, notInSheet.map { it.name }, filled, count, joinedBack)
    }

    /** Names chosen for the same student: each such student's name with the sheet's names (none: all apart). */
    fun chosenTwice(who: Map<String, String>, names: List<String>, students: List<ClassPerson>): List<Pair<String, List<String>>> =
        names.groupBy { who[simple(it)].orEmpty() }.filter { (key, same) -> key.isNotEmpty() && same.size > 1 }
            .map { (key, same) -> (students.firstOrNull { it.key == key }?.name ?: key) to same }
}
