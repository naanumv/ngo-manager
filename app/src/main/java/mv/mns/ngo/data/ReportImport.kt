package mv.mns.ngo.data

import java.util.Locale

/**
 * Bringing a report written in Word into the year's report (owner, 2026-12-29), section by section: a paragraph that
 * names one of the report's sections (as the format names it, numbered or not) begins that section, and the paragraphs
 * under it are its words. A heading that names no section stays, with its words, in the section it is in (owner,
 * 2026-12-31: nothing is left out; the real reports have headings inside sections, one for each meeting), and is listed
 * so the person sees where it went; what comes before the first section (a cover, a title) is listed and left out.
 */
object ReportImport {
    /**
     * What a file says: each section's words found (by section id), headings before any section (left out), headings
     * matching no section kept in the section they are in (heading, section id), sections not found.
     */
    data class Read(val texts: Map<String, String>, val notMatched: List<String>, val notFound: List<String>,
                    val keptInside: List<Pair<String, String>> = emptyList())

    /**
     * [paragraphs]: each paragraph's words and whether Word marks it a heading. [notWritten]: the words the app writes
     * under a section with nothing in it yet ("Not written yet", in each language), never taken as the section's words
     * (owner, 2026-12-30: a report saved as Word and brought back would have put them into sections 3 and 8).
     */
    fun read(paragraphs: List<Pair<String, Boolean>>, sections: List<ReportSection>, notWritten: Set<String> = emptySet(),
             smallHeadings: Set<Int> = emptySet()): Read {
        val placeholders = notWritten.map { key(it) }.toSet()
        val byKey = sections.associateBy { key(it.title) }
        val texts = linkedMapOf<String, MutableList<Pair<String, Boolean>>>()
        val notMatched = mutableListOf<String>()
        val keptInside = mutableListOf<Pair<String, String>>()
        var current: String? = null
        paragraphs.forEachIndexed { index, (text, heading) ->
            // A heading the app wrote may end with the section's state, "(not finished)": the section's name before it.
            // Or, for a heading, a section it reads surely like, as the person may have spelled it differently
            // ("ފައިސާގެ ތަފްސީލް" for "ފައިސާ ގެ ތަފްސީލް"), each section once (owner, 2026-12-31).
            val section = (byKey[key(text)] ?: STATE_AFTER.find(text)?.let { byKey[key(it.groupValues[1])] }
                ?: if (heading) sections.firstOrNull { it.id !in texts && PastReport.alike(text, it.title, surely = true) } else null)
                ?.takeIf { text.length <= MOST_HEADING }
            when {
                section != null -> { current = section.id; texts.getOrPut(section.id) { mutableListOf() } }
                heading && current == null -> notMatched += text
                heading -> { keptInside += text to current!!; texts.getValue(current!!) += text to true }
                key(text) in placeholders -> Unit
                else -> current?.let { texts.getValue(it) += text to (index in smallHeadings) }
            }
        }
        // Paragraphs apart, as the report writes them; words straight under one of the section's own headings stay
        // with it, as a title ending in ":" heads the lines straight under it (owner, 2026-12-30: a long sentence ending
        // in ":" under such a heading came back as a heading itself).
        val found = texts.filterValues { it.isNotEmpty() }.mapValues { (_, paragraphs) ->
            paragraphs.foldIndexed(StringBuilder()) { i, all, (text, heading) ->
                val under = paragraphs.getOrNull(i - 1)?.let { (before, small) -> small && before.endsWith(":") && !heading } == true
                if (i > 0) all.append(if (under) "\n" else "\n\n")
                all.append(text)
            }.toString()
        }
        return Read(found, notMatched, sections.filter { it.id !in found }.map { it.id }, keptInside)
    }

    /** A heading as compared: its numbering ("4.", "4)", "٤-") and punctuation taken off, spaces made one, any case. */
    internal fun key(text: String): String = text.trim()
        .replace(Regex("""^[\p{Nd}]+([.)\-:]|\s)\s*"""), "")
        .replace(Regex("""[\p{P}\p{S}]"""), " ")
        .replace(Regex("""\s+"""), " ").trim().lowercase(Locale.ROOT)

    private val STATE_AFTER = Regex("""^(.+?)\s*\([^()]*\)\s*$""")

    /** Longer than this, a paragraph is words, not a heading, even when it repeats a section's name. */
    private const val MOST_HEADING = 160
}
