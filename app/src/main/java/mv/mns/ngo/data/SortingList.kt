package mv.mns.ngo.data

import java.util.Locale

/**
 * A sorting list for the annual report's activities (owner, 2026-12-28: "70 activities by hand, coming back to the chat
 * for each, is hard work"): written as a document, each group's name on a line of its own and its activities under it,
 * one on each line starting with the date ("2026-04-16, Religious awareness sessions", "16/04/2026 Religious..."). A
 * group named "Leave out" (ދޫކޮށްލާ) leaves its activities out of the report. Lines before the first group are left out (a title).
 *
 * Each line is matched to the year's activities by its date and title: one activity on that date is that one; several,
 * the one whose title shares most words with the line. An activity in a series brings its whole series ([ActivitySort]).
 */
object SortingList {
    /** A group of the list: its name and the activities found for it ([items]: sort keys); [leaveOut] for "Leave out". */
    data class Group(val name: String, val items: List<String>, val leaveOut: Boolean)

    /**
     * What a list says: its groups, the lines that matched no activity (as written), how many lines matched and how many
     * activities they cover ([activities]: a series counts each of its activities), and the items put in more than one
     * group ([twice]: item to the group it ends in, the last), so the counts are understood (reviewer, 2026-12-28: "48
     * found" and later "47 of 47 sorted").
     */
    data class Read(val groups: List<Group>, val notFound: List<String>, val lines: Int = 0, val activities: Int = 0,
                    val twice: Map<String, String> = emptyMap()) {
        val placed: Int get() = groups.sumOf { it.items.size }
    }

    private val ISO = Regex("""^\s*(\d{4})-(\d{1,2})-(\d{1,2})\b[\s,.:;–—-]*(.*)$""")
    private val DMY = Regex("""^\s*(\d{1,2})[/.](\d{1,2})[/.](\d{4})\b[\s,.:;–—-]*(.*)$""")
    private val BULLET = Regex("""^\s*([-•*]|\d{1,3}[.)])\s+""")
    // "Leave out" as the app's own example says it, in English and in Dhivehi (translator, round 49).
    private val LEAVE_OUT = setOf("leave out", "ދޫކޮށްލާ")

    /** The date ("2026-04-16") and the rest of [line], when it starts with a date. */
    fun dated(line: String): Pair<String, String>? {
        val l = line.replace(BULLET, "")
        ISO.find(l)?.let { m -> val (y, mo, d, rest) = m.destructured; return date(y, mo, d)?.let { it to rest.trim() } }
        DMY.find(l)?.let { m -> val (d, mo, y, rest) = m.destructured; return date(y, mo, d)?.let { it to rest.trim() } }
        return null
    }

    private fun date(y: String, m: String, d: String): String? {
        val mi = m.toIntOrNull() ?: return null
        val di = d.toIntOrNull() ?: return null
        if (mi !in 1..12 || di !in 1..31) return null
        return "%s-%02d-%02d".format(Locale.ROOT, y, mi, di)
    }

    private fun words(s: String): Set<String> = s.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }.toSet()

    fun read(text: String, activities: List<Activity>): Read {
        val groups = mutableListOf<Pair<String, MutableList<String>>>()
        val notFound = mutableListOf<String>()
        var lines = 0
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val d = dated(line)
            if (d == null) { groups += line.replace(BULLET, "").trimEnd(':').trim() to mutableListOf(); continue }
            val group = groups.lastOrNull() ?: continue
            val (date, title) = d
            val onDay = activities.filter { it.date == date }
            val match = onDay.singleOrNull() ?: onDay.maxByOrNull { a -> (words(a.title + " " + a.series + " " + a.notes) intersect words(title)).size }
                ?.takeIf { a -> (words(a.title + " " + a.series + " " + a.notes) intersect words(title)).isNotEmpty() }
            if (match == null) notFound += line else { group.second += ActivitySort.keyOf(match); lines++ }
        }
        val kept = groups.filter { it.second.isNotEmpty() }.map { (name, items) -> Group(name, items.distinct(), name.lowercase(Locale.ROOT) in LEAVE_OUT) }
        val groupsOf = kept.flatMap { g -> g.items.map { it to g.name } }.groupBy({ it.first }, { it.second })
        val twice = groupsOf.filterValues { it.distinct().size > 1 }.mapValues { it.value.last() }
        val unique = groupsOf.keys
        return Read(kept, notFound, lines, activities.count { ActivitySort.keyOf(it) in unique }, twice)
    }

    /** The name an item is said by: its series, else its activity's title. */
    fun nameOf(key: String, activities: List<Activity>): String =
        activities.firstOrNull { ActivitySort.keyOf(it) == key }?.let { a -> a.series.ifBlank { a.title } } ?: key

    /** [c] with the list's groups made categories (a name already used is that category) and its activities under them. */
    fun applied(read: Read, c: SectionChoices): SectionChoices = read.groups.fold(c) { acc, g ->
        if (g.leaveOut) acc.place(g.items, SectionChoices.LEFT_OUT)
        else {
            val cat = acc.categories.firstOrNull { it.name.trim().equals(g.name, ignoreCase = true) } ?: ReportCategory(ReportCategory.newId(), g.name.take(120))
            acc.withCategory(cat).place(g.items, cat.id)
        }
    }
}
