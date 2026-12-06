package mv.mns.ngo.data

import java.util.Locale

/**
 * Posts kept in another system, read from a sheet (owner, 2026-12-05: the old app's notices, exported as CSV, sorted
 * into each committee by bringing the same file into each and leaving out the others). Columns are found by their
 * names, in any order: a title, the text, who wrote it and when. Nothing about any one system is fixed here, except
 * that text written as paragraphs joined by " | " is read back as paragraphs, and a line the old app left at the start
 * of every text ("userdata: 0x0") is not kept.
 */
object PostsImport {
    /** One post read: its row in the sheet (to tell it apart), title, text, writer as written, and day ("" not known). */
    data class Post(val row: Int, val title: String, val text: String, val writer: String, val date: String)

    private val TITLE = setOf("title", "subject", "heading")
    private val TEXT = setOf("body", "text", "notice", "message", "content", "note")
    private val WRITER = setOf("author", "writer", "posted by", "by", "name")
    private val DATE = setOf("timestamp", "date", "posted on", "written on", "time")
    private val STRAY = Regex("^userdata: 0x[0-9a-f]+$", RegexOption.IGNORE_CASE)

    private fun simple(s: String) = s.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    /** The posts in [table] (its first row the column names); empty when no title or text column is found. */
    fun read(table: List<List<String>>): List<Post> {
        val head = table.firstOrNull()?.map(::simple) ?: return emptyList()
        fun col(names: Set<String>) = head.indexOfFirst { it in names }
        val title = col(TITLE); val text = col(TEXT); val writer = col(WRITER); val date = col(DATE)
        if (title < 0 && text < 0) return emptyList()
        return table.drop(1).mapIndexedNotNull { i, r ->
            val t = r.getOrNull(title).orEmpty().trim()
            val body = paragraphs(r.getOrNull(text).orEmpty())
            if (t.isEmpty() && body.isEmpty()) null
            else Post(i + 2, t, body, r.getOrNull(writer).orEmpty().trim(), dayOf(r.getOrNull(date).orEmpty()))
        }
    }

    /** Whether a post read is already in the group ([ALREADY]), maybe is ([MAYBE]), or is new (null). */
    const val ALREADY = "already"
    const val MAYBE = "maybe"

    /**
     * Each post's place among what the group already holds (owner, 2026-12-06: the same care in every import): the
     * same title and day, or the same text, is [ALREADY] there; the same day under another title, [MAYBE] (its title
     * corrected since). [here]: the group's posts (title, text, day). By row.
     */
    fun alreadyHere(posts: List<Post>, here: List<Triple<String, String, String>>): Map<Int, String> {
        val titled = here.map { (t, _, d) -> simple(t) to d }.toSet()
        val texts = here.map { simple(it.second) }.filter { it.isNotEmpty() }.toSet()
        val days = here.map { it.third }.filter { it.isNotEmpty() }.toSet()
        return posts.mapNotNull { p ->
            when {
                (p.title.isNotBlank() && (simple(p.title) to p.date) in titled) || (simple(p.text).isNotEmpty() && simple(p.text) in texts) -> p.row to ALREADY
                p.date.isNotEmpty() && p.date in days -> p.row to MAYBE
                else -> null
            }
        }.toMap()
    }

    /** The text as paragraphs, one a line: " | " between paragraphs read as new lines; the stray line left out. */
    fun paragraphs(text: String): String = text.split(" | ", "\n").map { it.trim() }.filter { it.isNotEmpty() && !STRAY.matches(it) }.joinToString("\n")

    /** "2026-05-11 22:19" or "11/05/2026" as "2026-05-11"; "" for anything else. */
    fun dayOf(text: String): String {
        val t = text.trim()
        Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(t)?.let { return it.value }
        Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{4})").find(t)?.let { m ->
            val (d, mo, y) = m.destructured
            return "%s-%02d-%02d".format(y, mo.toInt(), d.toInt())
        }
        return ""
    }
}
