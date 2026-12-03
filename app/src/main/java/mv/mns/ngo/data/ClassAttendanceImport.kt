package mv.mns.ngo.data

import mv.mns.ngo.R
import java.util.Locale

/**
 * Bringing in a class's attendance kept elsewhere (owner, 2026-12-03: "the attendance the teachers marked in other
 * platforms"), in either of the two shapes attendance sheets have:
 *  - a register: one row per student, one column per day ("Name", "2026-11-01", "2026-11-03", ...), each cell saying
 *    present or absent ("P", "Present", "Yes", "1", a tick; "A", "Absent", "No", "0" or empty);
 *  - a list: one row per day ("Date", "Topic", "Present", "Notes"), those present named in one cell, separated by
 *    commas, semicolons or new lines.
 * Students are matched to the class by name (case and spaces aside). Nothing is guessed: a name not in the class or a
 * mark it cannot read is listed with its row; days the class already has a session on are left as they are.
 */
object ClassAttendanceImport {
    /** The list's columns, as shown and copied. */
    val LIST_COLUMNS = listOf("Date", "Topic", "Present", "Notes")

    private val NAME_HEADS = setOf("name", "student", "students", "student name", "full name")
    private val DATE_HEADS = setOf("date", "day", "session date", "class date")
    private val TOPIC_HEADS = setOf("topic", "lesson", "subject", "what was taught")
    private val PRESENT_HEADS = setOf("present", "attended", "attendance", "students present", "who came")
    private val NOTES_HEADS = setOf("notes", "note", "remarks")

    private val PRESENT_MARKS = setOf("p", "present", "yes", "y", "1", "✓", "✔", "true", "here", "attended")
    private val ABSENT_MARKS = setOf("a", "absent", "no", "n", "0", "false", "", "-", "away", "e", "excused", "l", "leave")

    /** A session ready to bring in, from row or column [line] (as people see it in their sheet). */
    data class Row(val line: Int, val session: ClassSession)

    data class Check(
        val ready: List<Row>,
        val problems: List<ImportProblem>,
        /** Days the class already has a session on: left as they are. */
        val existingDays: List<String>,
        /** Neither a register (dates across the top) nor a list (a date column) was found. */
        val notReadable: Boolean
    )

    private fun simple(s: String) = s.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    /**
     * Reads [table] for the class whose students are [students]; [existing]: its sessions' days; [newId] gives each
     * new session its id.
     */
    fun check(table: List<List<String>>, students: List<ClassPerson>, existing: Set<String>, newId: () -> String): Check {
        val byName = students.associateBy { simple(it.name) }
        val problems = mutableListOf<ImportProblem>()
        fun student(line: Int, name: String): ClassPerson? = byName[simple(name)].also {
            if (it == null && name.isNotBlank()) problems += ImportProblem(line, R.string.class_import_not_in_class, listOf(name.trim()))
        }
        val headAt = table.indexOfFirst { row -> row.any { simple(it) in DATE_HEADS || simple(it) in NAME_HEADS } }
        if (headAt < 0) return Check(emptyList(), emptyList(), emptyList(), notReadable = true)
        val head = table[headAt].map(::simple)
        val rows = table.drop(headAt + 1)
        val sessions = mutableListOf<Row>()
        val dateCol = head.indexOfFirst { it in DATE_HEADS }
        if (dateCol >= 0) {
            // A list: one row per day.
            val topicCol = head.indexOfFirst { it in TOPIC_HEADS }
            val presentCol = head.indexOfFirst { it in PRESENT_HEADS }
            val notesCol = head.indexOfFirst { it in NOTES_HEADS }
            rows.forEachIndexed { i, r ->
                val line = headAt + i + 2
                val raw = r.getOrNull(dateCol).orEmpty()
                val day = MemberImport.date(raw)
                if (day == null) { problems += ImportProblem(line, R.string.class_import_bad_date, listOf(raw)); return@forEachIndexed }
                val present = r.getOrNull(presentCol).orEmpty().split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                    .mapNotNull { student(line, it)?.key }.toSet()
                // Notes about the day go with its topic (a session keeps one line about what was done).
                val topic = listOf(r.getOrNull(topicCol).orEmpty(), r.getOrNull(notesCol).orEmpty()).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(". ")
                sessions += Row(line, ClassSession(newId(), day, topic, present))
            }
        } else {
            // A register: a student per row, a day per column.
            val nameCol = head.indexOfFirst { it in NAME_HEADS }
            val dayCols = table[headAt].mapIndexedNotNull { c, h -> if (c == nameCol) null else MemberImport.date(h)?.let { c to it } }
            if (dayCols.isEmpty()) return Check(emptyList(), emptyList(), emptyList(), notReadable = true)
            val present = dayCols.associate { it.second to mutableSetOf<String>() }
            rows.forEachIndexed { i, r ->
                val line = headAt + i + 2
                val p = student(line, r.getOrNull(nameCol).orEmpty()) ?: return@forEachIndexed
                dayCols.forEach { (c, day) ->
                    val mark = simple(r.getOrNull(c).orEmpty())
                    when (mark) {
                        in PRESENT_MARKS -> present.getValue(day) += p.key
                        in ABSENT_MARKS -> Unit
                        else -> problems += ImportProblem(line, R.string.class_import_bad_mark, listOf(r.getOrNull(c).orEmpty(), day))
                    }
                }
            }
            dayCols.forEach { (c, day) -> sessions += Row(c + 1, ClassSession(newId(), day, present = present.getValue(day))) }
        }
        val (already, fresh) = sessions.distinctBy { it.session.date }.partition { it.session.date in existing }
        return Check(fresh.sortedBy { it.session.date }, problems, already.map { it.session.date }.sorted(), notReadable = false)
    }
}
