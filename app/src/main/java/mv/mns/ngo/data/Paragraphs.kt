package mv.mns.ngo.data

/**
 * A note's paragraphs (each line with words in it), changed one at a time (owner, 2026-12-05: in his old systems a
 * change went to the wrong paragraph, or came in as a new one). A paragraph is found by its words as they were when
 * it was opened, at its place or, if others were added or removed above it meanwhile, wherever it is now; changed by
 * someone else meanwhile, nothing is changed (null), so no one's words are lost. Writing a new line inside one splits
 * it; empty, it is removed. Only that line of the text changes; every other line stays exactly as it was.
 */
object Paragraphs {
    /**
     * Whether [line] only separates parts of a text ("-----", "* * *", "____", "═══"): no letter or number in it, at
     * least three marks. Shown as a thin line, not as words to read or a paragraph to open.
     */
    fun isSeparator(line: String): Boolean {
        val marks = line.filter { !it.isWhitespace() }
        return marks.length >= 3 && marks.all { it in SEPARATOR_MARKS }
    }

    private const val SEPARATOR_MARKS = "-_=*~•·.–—―─━═#+"

    /** The paragraphs of [text], in order. */
    fun of(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** The text's line where paragraph [index], with the words [was], is now; null when it is not there as it was. */
    private fun lineOf(lines: List<String>, index: Int, was: String): Int? {
        val withWords = lines.indices.filter { lines[it].isNotBlank() }
        withWords.getOrNull(index)?.takeIf { lines[it].trim() == was }?.let { return it }
        return withWords.filter { lines[it].trim() == was }.singleOrNull()
    }

    private fun linesOf(written: String) = written.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** Paragraph [index] (as [was]) written as [now]: one or more paragraphs, or none to remove it. */
    fun change(text: String, index: Int, was: String, now: String): String? {
        val lines = text.lines()
        val at = lineOf(lines, index, was) ?: return null
        return (lines.subList(0, at) + linesOf(now) + lines.subList(at + 1, lines.size)).joinToString("\n")
    }

    /** [written] put in after paragraph [index] (as [was]); at the very start for index -1. */
    fun addAfter(text: String, index: Int, was: String, written: String): String? {
        if (linesOf(written).isEmpty()) return text
        if (index < 0) return (linesOf(written) + text.lines().let { if (text.isEmpty()) emptyList() else it }).joinToString("\n")
        val lines = text.lines()
        val at = lineOf(lines, index, was) ?: return null
        return (lines.subList(0, at + 1) + linesOf(written) + lines.subList(at + 1, lines.size)).joinToString("\n")
    }

    /** Paragraph [index] (as [was]) joined onto the one above it (as [above]), as one paragraph. */
    fun joinAbove(text: String, index: Int, was: String, above: String): String? {
        val lines = text.lines()
        val at = lineOf(lines, index, was) ?: return null
        val up = (at - 1 downTo 0).firstOrNull { lines[it].isNotBlank() } ?: return null
        if (lines[up].trim() != above) return null
        return (lines.subList(0, up) + (lines[up].trimEnd() + " " + lines[at].trim()) + lines.subList(at + 1, lines.size)).joinToString("\n")
    }
}
