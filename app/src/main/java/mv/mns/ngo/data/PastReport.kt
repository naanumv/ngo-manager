package mv.mns.ngo.data

/**
 * A past year's report written in Word, brought in as it was written (owner, 2026-12-31), to be kept as that year's
 * finished report for members to read. Unlike bringing words into this year's report ([ReportImport]), nothing is
 * fitted to today's format and no word is left out: every paragraph goes into a part, under the report's own headings.
 *
 * Tried on BVISM's real reports for 2020 to 2024 first (owner, 2026-12-31): their headings are worded differently from
 * year to year ("ފައިސާގެ ތަފްސީލް" for "ފައިސާ ގެ ތަފްސީލް"), and sections hold headings of their own ("1 ވަނަ ޖަލްސާ"
 * for each meeting), so a part starts only where a section of the report starts:
 * - a heading, a bold line or a list's item that reads like one of the format's sections ([titles]), in the format's
 *   order; or
 * - a heading numbered past the last section's number ("7." after "6."), as reports number their sections; a smaller
 *   number ("2. ހޭލުންތެރި ކުރުން" inside section 7) is a heading within the section, and stays in it.
 * Everything before the first section (the cover, the contents) is the first part. The cover's lines repeated later
 * (the letterhead printed on every page) are taken out and counted, so the person sees how many were.
 */
object PastReport {
    /** The report read: its parts (heading, words), the year it names, and what was counted while reading. */
    data class Read(val parts: List<Pair<String, String>>, val year: String?, val wordsKept: Int,
                    /** The cover's lines found again later and taken out, each with how many times. */
                    val repeated: Map<String, Int>) {
        val repeatsRemoved: Int get() = repeated.values.sum()
    }

    fun read(paragraphs: List<Pair<String, Boolean>>, titles: List<String>, smallHeadings: Set<Int> = emptySet(),
             bold: Set<Int> = emptySet()): Read {
        val parts = mutableListOf<Pair<String, MutableList<String>>>()
        val cover = mutableListOf<String>()
        val coverLines = mutableSetOf<String>()
        var lastTitle = -1
        var lastNumber = 0
        val repeated = linkedMapOf<String, Int>()
        paragraphs.forEachIndexed { i, (raw, topHeading) ->
            val text = raw.trim()
            // A contents line ("Finance ...... 12") names a section without starting it.
            val short = text.length <= MOST_HEADING && !LEADER.containsMatchIn(text)
            val styled = (topHeading || i in smallHeadings) && short
            // A bold line may be a section's title too, but only when it reads like one; a section comes after the one
            // before it, as the format orders them, so a later line like an earlier section's title stays inside.
            // So may a numbered list's item: Word numbers some reports' sections as a list (2022: "7." is the list's).
            val listed = text.startsWith(LIST_MARK)
            // A bold line or a list's item is often just words, so it must read more surely like the title (more than
            // half its words), and may skip at most two sections: a long sentence of section 4 that happens to share
            // words with section 12 would otherwise put every section after it into section 12 (2023's report).
            val matched = when {
                styled -> (lastTitle + 1 until titles.size).firstOrNull { alike(text, titles[it]) }
                (i in bold || listed) && short -> (lastTitle + 1 until minOf(titles.size, lastTitle + 4)).firstOrNull { alike(text, titles[it], surely = true) }
                else -> null
            }
            val number = NUMBER.find(text)?.groupValues?.get(1)?.toIntOrNull()
            val numbered = styled && number != null && number > lastNumber
            when {
                matched != null || numbered -> {
                    // A section found by its title counts as numbered by its place, so "5." inside section 7 stays in it.
                    matched?.let { lastTitle = it; lastNumber = maxOf(lastNumber, it + 1) }
                    if (number != null && number > lastNumber) lastNumber = number
                    parts += text.removePrefix(LIST_MARK) to mutableListOf()
                }
                parts.isEmpty() -> { cover += leaderless(text); coverLines += text }
                text in coverLines -> repeated[text] = (repeated[text] ?: 0) + 1
                else -> parts.last().second += text
            }
        }
        val all = buildList {
            val coverWords = cover.filter { it.isNotBlank() }
            if (coverWords.isNotEmpty()) add(coverWords.first() to coverWords.drop(1).joinToString("\n\n"))
            parts.forEach { (h, words) -> add(h to words.joinToString("\n\n")) }
        }
        val year = YEAR.find(paragraphs.take(12).joinToString(" ") { it.first })?.value
        return Read(all, year, all.sumOf { (h, w) -> count(h) + count(w) }, repeated)
    }

    /** Words in [text], as the preview counts them (table cell marks and contents leaders are not words). */
    fun count(text: String): Int = text.split(Regex("""[\s|]+""")).count { w -> w.any { it.isLetterOrDigit() } }

    /**
     * Whether a heading reads like a section's title, spelled as each year's writer spelled it: letters that sound
     * alike as one ("ޢ" and "އ"), and a word of four letters or more matching when one starts the other ("ފައިސާއާއި"
     * for "ފައިސާ"). Vowel marks stay: without them "ހިންގާ" would start "ހިނގައިދިޔަ", and a report's title
     * ("...ހިނގައިދިޔަ ގޮތުގެ ރިޕޯޓް") was taken for the leader's statement. At least half of the title's words must be there (the next year's plans: "2025 ވަނަ އަހަރު ހިންގުމަށް ރާވާފައިވާ
     * ޙަރަކާތްތައް" for "އަންނަ އަހަރު ކުރުމަށް ރާވާފައިވާ ކަންތައްތައް").
     */
    internal fun alike(heading: String, title: String, surely: Boolean = false): Boolean {
        val have = words(heading)
        val want = words(title)
        if (want.isEmpty()) return false
        val found = want.count { w -> have.any { h -> h == w || (minOf(h.length, w.length) >= 4 && (h.startsWith(w) || w.startsWith(h))) } }
        return if (surely) found * 2 > want.size else found * 2 >= want.size
    }

    private fun words(text: String): List<String> = text.lowercase()
        .replace(NUMBER_START, "")
        .replace('ޙ', 'ހ').replace('ޚ', 'ހ').replace('ޢ', 'އ').replace('ޞ', 'ސ').replace('ޠ', 'ތ').replace('ޡ', 'ޒ').replace('ޤ', 'ގ')
        .split(Regex("""[^\p{L}\p{M}\p{Nd}]+""")).filter { it.isNotEmpty() }

    /** A contents line's dots and page number ("Finance ........ 12") taken off; the line's words stay. */
    private fun leaderless(text: String): String = text.replace(Regex("""\s*\.{4,}\s*[\p{Nd}]*\s*"""), " ").trim()

    /** How [mv.mns.ngo.ui.home.SharedContent.docxParagraphs] marks a list's item. */
    private const val LIST_MARK = "• "
    private val LEADER = Regex("""\.{4,}""")
    private val NUMBER = Regex("""^\s*(\p{Nd}{1,2})\s*[.)\-]""")
    private val NUMBER_START = Regex("""^\s*\p{Nd}{1,2}\s*[.)\-]\s*""")
    private val YEAR = Regex("""\b(19|20)\d\d\b""")
    private const val MOST_HEADING = 160
}
