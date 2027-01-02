package mv.mns.ngo.data

import java.util.Locale

/*
 * A policy's text, as written in a document and pasted in (owner, 2026-11-12): for any organisation and any country,
 * so no level is named in the code. Each line that starts a part is known by its kind: a heading word ("Chapter",
 * "Article", "Section", "Part", "Baabu", ބާބު, މާއްދާ) or a numbering ("1.", "(1)", "1.1", "a.", "(a)", "(ii)", (ހ),
 * "-"). The levels come from the document itself, as Word works out an outline: the kind met first is the top level,
 * a kind not met yet on the way down is one level deeper, and a kind met above closes everything under it. A line
 * with no mark goes on the part above it. So BVISM's chapters, points, A and 1, a law's ބާބު, މާއްދާ, (ހ) and (1),
 * and Part, Section, (1), (a) all come out as they are written.
 *
 * The text is kept as the person wrote it; the parts are worked out each time it is read, with the lines each takes,
 * so changing one part changes exactly its own lines and nothing else (owner, 2026-11-12: in the old system,
 * changing "apple" sometimes changed "ball" instead).
 */
object PolicyText {

    /**
     * One part: its [mark] ("Chapter 2", "3.", "(a)"), its [title] (the rest of its first line), the [lines] under
     * it before its own parts ([body]), and its [parts]. [path]: where it is, "1.3.2" (one-based); [first] and
     * [ownEnd]: the lines of the text it takes itself (its first line to just before its first part), [end]: with its
     * parts too.
     */
    data class Part(
        val path: String,
        val kind: String,
        val mark: String,
        val title: String,
        val body: List<String>,
        val parts: List<Part>,
        val first: Int,
        val ownEnd: Int,
        val end: Int
    ) {
        /** How many parts under it, at every level. */
        val count: Int get() = parts.size + parts.sumOf { it.count }
    }

    /** A policy's text read: the lines before its first part ([intro]) and its top parts. */
    data class Read(val intro: List<String>, val parts: List<Part>) {
        /** The part at [path] ("2.1"), or null. */
        fun at(path: String): Part? {
            var level = parts
            var found: Part? = null
            for (n in path.split(".")) {
                found = level.getOrNull((n.toIntOrNull() ?: return null) - 1) ?: return null
                level = found.parts
            }
            return found
        }

        /** How many parts there are at each level, from the top: [3, 12, 40]. */
        fun levels(): List<Int> {
            val counts = mutableListOf<Int>()
            fun walk(ps: List<Part>, depth: Int) {
                if (ps.isEmpty()) return
                if (counts.size <= depth) counts += 0
                counts[depth] += ps.size
                ps.forEach { walk(it.parts, depth + 1) }
            }
            walk(parts, 0)
            return counts
        }
    }

    private val WORDS = listOf("chapter", "part", "article", "section", "clause", "schedule", "annex", "appendix", "rule", "regulation",
        "baabu", "baab", "maadhdhaa", "maadhaa", "maaddaa", "maadda", "ބާބު", "މާއްދާ", "ފަސްލު")
    private val WORD = Regex("^(${WORDS.joinToString("|")})(\\s+[\\w\\u0780-\\u07BF.-]+)?\\s*[:.\\-–]?\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val ROMAN = Regex("^(i|ii|iii|iv|v|vi|vii|viii|ix|x|xi|xii|xiii|xiv|xv)$")
    // What may follow a heading word as its number: 3, 3A, 2.1, IV, a letter, or a number in words.
    private val NUMBER = Regex("^([0-9]+[A-Za-z]?|[0-9]+(\\.[0-9]+)+|[ivxlIVXL]{1,6}|[A-Za-z]|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|" +
        "thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|[\\u0660-\\u0669]+)$",
        RegexOption.IGNORE_CASE)
    // Dhivehi puts the number first: "1 ވަނަ ބާބު", "ފުރަތަމަ ބާބު", then maybe a title.
    // The number: "1", "1 ވަނަ", or an ordinal in words, which ends in ވަނަ or is ފުރަތަމަ ("this chapter" is text).
    private val THAANA_WORD = Regex("^([0-9]+(?:\\s*ވަނަ)?|ފުރަތަމަ|[\\u0780-\\u07BF]+ވަނަ)\\s+(ބާބު|މާއްދާ|ފަސްލު)\\s*[:.\\-–]?\\s*(.*)$")
    // Thaana letters as laws number with them: (ހ) (ށ) (ނ) ...
    private val THAANA_LETTER = Regex("^[\\u0780-\\u07A5]$")
    // A Thaana letter may be followed by a colon too ("ހ: ..." and "(ހ): ...", as Dhivehi documents often write it).
    private val MARK = Regex("^(\\(([^()\\s]{1,6})\\):?|([0-9]+(?:\\.[0-9]+)+)\\.?|([0-9]+)[.)]|([A-Za-z]{1,4})[.)]|([\\u0780-\\u07A5])[.):]|[-•*])\\s+(.*)$")

    /** The kind and parts of a line that starts a part, or null for a line of text. [lastLetter]: the last a, b, c... met. */
    private fun markOf(line: String, lastLetter: Char?): Triple<String, String, String>? {
        WORD.matchEntire(line)?.let { m ->
            val word = m.groupValues[1].lowercase(Locale.ROOT)
            val number = m.groupValues[2].trim().trimEnd('.', ':')
            // A heading word only with its number ("Chapter 3: Members", "Part IV"); "Part of the money..." is text.
            if (NUMBER.matches(number)) return Triple("word:$word", (m.groupValues[1] + " " + number).trim(), m.groupValues[3].trim())
        }
        THAANA_WORD.matchEntire(line)?.let { m ->
            if (line.length <= 80) return Triple("word:" + m.groupValues[2], (m.groupValues[1] + " " + m.groupValues[2]).trim(), m.groupValues[3].trim())
        }
        val m = MARK.matchEntire(line) ?: return null
        val rest = m.groupValues[7].trim()
        val inBrackets = m.groupValues[2]
        return when {
            inBrackets.isNotEmpty() -> {
                val kind = when {
                    inBrackets.all { it.isDigit() } -> "(1)"
                    THAANA_LETTER.matches(inBrackets) -> "ހ"
                    roman(inBrackets, lastLetter) -> "(i)"
                    inBrackets.all { it.isLetter() } && inBrackets.length == 1 -> if (inBrackets[0].isUpperCase()) "(A)" else "(a)"
                    else -> return null
                }
                Triple(kind, m.groupValues[1].removeSuffix(":"), rest)
            }
            m.groupValues[3].isNotEmpty() -> Triple("1." + ".1".repeat(m.groupValues[3].count { it == '.' }), m.groupValues[3], rest)
            m.groupValues[4].isNotEmpty() -> Triple("1.", m.groupValues[0].substringBefore(' ').trim(), rest)
            m.groupValues[5].isNotEmpty() -> {
                val letters = m.groupValues[5]
                when {
                    roman(letters, lastLetter) -> Triple("i.", m.groupValues[0].substringBefore(' '), rest)
                    letters.length == 1 -> Triple(if (letters[0].isUpperCase()) "A." else "a.", m.groupValues[0].substringBefore(' '), rest)
                    else -> null
                }
            }
            // One kind however the letter is written ((ހ), ހ., ހ:), so a document mixing them keeps one level.
            m.groupValues[6].isNotEmpty() -> Triple("ހ", m.groupValues[0].substringBefore(' '), rest)
            else -> Triple("-", m.groupValues[1], rest)
        }
    }

    private const val THAANA_ORDER = "ހށނރބޅކއވމފދތލގޏސޑޒޓޔޕޖޗ"

    /** The longest line taken as a heading's title from the line under it, and how a sentence ends (not a title). */
    private const val TITLE_LINE = 80
    private val SENTENCE_ENDS = setOf('.', '،', ',', ':', ';', '?', '!', '؟')

    /** Which in its list a mark is (1 for "1.", "a.", "(i)", "(ހ)"), or null (a heading word in words, a bullet). */
    private fun numberOf(kind: String, mark: String): Int? {
        val token = mark.removePrefix("(").trimEnd(')', '.', ':').substringAfterLast(' ').substringAfterLast('.')
        return when {
            kind == "-" -> null
            token.all { it.isDigit() } && token.isNotEmpty() -> token.toInt()
            kind == "i." || kind == "(i)" -> romanValue(token)
            THAANA_LETTER.matches(token) -> THAANA_ORDER.indexOf(token[0]).takeIf { it >= 0 }?.plus(1)
            token.length == 1 && token[0].isLetter() -> token.lowercase(Locale.ROOT)[0] - 'a' + 1
            ROMAN.matches(token.lowercase(Locale.ROOT)) -> romanValue(token)
            else -> null
        }
    }

    private fun romanValue(token: String): Int? {
        val values = mapOf('i' to 1, 'v' to 5, 'x' to 10, 'l' to 50)
        val t = token.lowercase(Locale.ROOT)
        if (t.isEmpty() || t.any { it !in values }) return null
        return t.indices.sumOf { k -> val v = values.getValue(t[k]); if (k + 1 < t.length && values.getValue(t[k + 1]) > v) -v else v }
    }

    /** Roman numbering, not a letter: "ii", "iv"; a lone "i", "v" or "x" only when it does not follow h, u or w in a list of letters. */
    private fun roman(token: String, lastLetter: Char?): Boolean {
        val t = token.lowercase(Locale.ROOT)
        if (!ROMAN.matches(t)) return false
        if (t.length > 1) return true
        val before = mapOf('i' to 'h', 'v' to 'u', 'x' to 'w')[t[0]]
        return lastLetter?.lowercaseChar() != before
    }

    /** Reads [text] into its parts. */
    fun read(text: String): Read {
        val lines = text.lines()
        class Open(val kind: String, val mark: String, val title: String, val first: Int, val number: Int?) {
            val body = mutableListOf<String>()
            val parts = mutableListOf<Part>()
            var ownEnd = -1
        }
        val intro = mutableListOf<String>()
        val top = mutableListOf<Part>()
        val stack = mutableListOf<Open>()
        var lastLetter: Char? = null
        fun close(o: Open, end: Int, index: Int, parentPath: String) {
            val path = if (parentPath.isEmpty()) "$index" else "$parentPath.$index"
            val part = Part(path, o.kind, o.mark, o.title, o.body.toList(), o.parts.toList(), o.first,
                if (o.ownEnd < 0) end else o.ownEnd, end)
            if (stack.isEmpty()) top += part else stack.last().parts += part
        }
        fun pathOf(depth: Int): String = (0 until depth).joinToString(".") { d ->
            val parent = if (d == 0) top else stack[d - 1].parts
            "${parent.size + 1}"
        }
        // Closes the open parts from [depth] down, at line [end].
        fun closeFrom(depth: Int, end: Int) {
            while (stack.size > depth) {
                val o = stack.removeAt(stack.size - 1)
                val siblings = if (stack.isEmpty()) top else stack.last().parts
                close(o, end, siblings.size + 1, pathOf(stack.size))
            }
        }
        // Lines already used as the title of the heading above them.
        val titles = mutableSetOf<Int>()
        lines.forEachIndexed { i, raw ->
            val line = raw.trim()
            if (line.isEmpty() || i in titles) return@forEachIndexed
            val mark = markOf(line, lastLetter)?.let { found ->
                // A heading word alone on its line takes the next line as its title, as Maldivian laws and regulations
                // write a chapter ("ދެވަނަ ބާބު", then "ތައުލީމީ ކޮމިޓީ"; owner's legal team, 2026-12-31): a short line
                // that is not a part of its own and does not end as a sentence does.
                if (!found.first.startsWith("word:") || found.third.isNotEmpty()) return@let found
                val next = (i + 1 until lines.size).firstOrNull { lines[it].isNotBlank() } ?: return@let found
                val title = lines[next].trim()
                if (title.length > TITLE_LINE || title.last() in SENTENCE_ENDS || markOf(title, lastLetter) != null) found
                else { titles += next; Triple(found.first, found.second, title) }
            }
            if (mark == null) {
                if (stack.isEmpty()) intro += line else stack.last().body += line
                return@forEachIndexed
            }
            val (kind, shown, title) = mark
            if (kind == "a." || kind == "(a)" || kind == "A." || kind == "(A)") lastLetter = shown.trim('(', ')', '.').lastOrNull()
            val number = numberOf(kind, shown)
            val same = stack.indices.filter { stack[it].kind == kind }
            // The level it goes on: one of its kind it follows on from (2 after 1); a list of that kind starting again
            // at 1 is deeper still ("1." under "a.", or "1." straight under "02."; owner's draft, 2026-12-05: the
            // address lines 1 to 6 of chapter 02 had come out beside the chapters); else the deepest of its kind;
            // none yet: deeper.
            val follows = same.lastOrNull { j -> number != null && stack[j].number?.let { it + 1 } == number }
            val at = when {
                same.isEmpty() -> -1
                follows != null -> follows
                number == 1 -> -1
                else -> same.last()
            }
            if (at >= 0) closeFrom(at, i)
            stack.lastOrNull()?.let { if (it.ownEnd < 0) it.ownEnd = i }
            stack += Open(kind, shown, title, i, number)
        }
        closeFrom(0, lines.size)
        return Read(intro, top)
    }

    /** Every part, at every level, in reading order. */
    fun all(read: Read): List<Part> {
        val out = mutableListOf<Part>()
        fun walk(ps: List<Part>) { ps.forEach { out += it; walk(it.parts) } }
        walk(read.parts)
        return out
    }

    /** Which in its list a part is (3 for "3.", "Article 3", "3 ވަނަ މާއްދާ", (ނ)), or null. */
    fun numberOfPart(p: Part): Int? = numberOf(p.kind, p.mark) ?: Regex("\\d+").find(p.mark)?.value?.toIntOrNull()

    /**
     * Searching a policy (owner, 2026-12-05): a number alone, or a heading word and a number ("12", "article 12",
     * "12 ވަނަ މާއްދާ"), finds the parts numbered so first; then every part whose words hold what was written, in
     * reading order.
     */
    fun search(read: Read, query: String): List<Part> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val n = Regex("\\d+").find(q)?.value?.toIntOrNull()
        val word = q.replace(Regex("[\\d.:()]"), " ").replace("ވަނަ", " ").trim().lowercase(Locale.ROOT)
        val parts = all(read)
        val numbered = if (n == null || (word.isNotEmpty() && WORDS.none { it == word })) emptyList()
            else parts.filter { p -> numberOfPart(p) == n && (word.isEmpty() || p.kind == "word:$word") }.sortedBy { it.path.count { c -> c == '.' } }
        val lower = q.lowercase(Locale.ROOT)
        val worded = parts.filter { p -> p !in numbered && (p.title.lowercase(Locale.ROOT).contains(lower) || p.body.any { it.lowercase(Locale.ROOT).contains(lower) }) }
        return numbered + worded
    }

    private val REFERENCE = Regex("(?i)\\b(${WORDS.filter { it.first().isLetter() && it.first() < '\u0780' }.joinToString("|")})\\s+(\\d+)\\b")
    private val THAANA_REFERENCE = Regex("(\\d+)\\s*ވަނަ\\s*(ބާބު|މާއްދާ|ފަސްލު)")

    /**
     * The parts a line refers to ("see article 21", "21 ވަނަ މާއްދާ"), each once: a part of that heading word and number,
     * else (a document numbered "21." without the word) the top part numbered so. Never the part the line is in.
     */
    fun references(read: Read, line: String, inPath: String = ""): List<Part> {
        val parts = all(read)
        val found = REFERENCE.findAll(line).map { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2].toInt() } +
            THAANA_REFERENCE.findAll(line).map { it.groupValues[2] to it.groupValues[1].toInt() }
        return found.mapNotNull { (word, n) ->
            parts.firstOrNull { it.kind == "word:$word" && numberOfPart(it) == n } ?: read.parts.firstOrNull { numberOfPart(it) == n }
        }.filter { it.path != inPath }.distinctBy { it.path }.toList()
    }

    /**
     * The words a policy explains, from its lines written as definitions ("Member" means ..., "މެންބަރު" ކިޔާނީ ...):
     * each word and the line that explains it.
     */
    fun definitions(read: Read): Map<String, String> {
        val pattern = Regex("[\"“”]([^\"“”]{2,60})[\"“”]\\s*(means|ކިޔާނީ|އަކީ)")
        return all(read).flatMap { p -> listOf(p.title) + p.body }.mapNotNull { line ->
            pattern.find(line)?.let { it.groupValues[1].trim() to line.trim() }
        }.toMap()
    }

    /** The words of [definitions] that [part]'s own lines use (its own definition left out). */
    fun wordsUsed(definitions: Map<String, String>, part: Part): Map<String, String> {
        val own = (listOf(part.title) + part.body).joinToString("\n")
        return definitions.filter { (word, line) -> own.contains(word, ignoreCase = true) && !own.contains(line) }
    }

    /**
     * The earlier wording of the part at [path] in [now]: the latest of [earlier] (newest first, each a version's number and
     * text) in which the part with the same marks on the way to it read otherwise; null when it never changed.
     */
    fun earlierWording(now: Read, nowText: String, path: String, earlier: List<Pair<Int, String>>): Pair<Int, String>? {
        val trail = trailOf(now, path) ?: return null
        val current = ownText(nowText, path)
        for ((version, text) in earlier) {
            val then = read(text)
            val samePath = pathOfTrail(then, trail) ?: return version to ""
            val was = ownText(text, samePath)
            if (was != current) return version to was
        }
        return null
    }

    private fun trailOf(r: Read, path: String): List<String>? {
        val segs = path.split(".")
        return segs.indices.map { k -> r.at(segs.take(k + 1).joinToString("."))?.mark ?: return null }
    }

    private fun pathOfTrail(r: Read, trail: List<String>): String? {
        var level = r.parts; var path = ""
        trail.forEach { mark ->
            val p = level.firstOrNull { it.mark == mark } ?: return null
            path = p.path; level = p.parts
        }
        return path
    }

    /**
     * [text] with the part at [path] written as [replacement] (its first line and its own lines, not its parts):
     * exactly its own lines change; the lines before, its parts and everything after stay as they are.
     */
    fun change(text: String, path: String, replacement: String): String {
        val part = read(text).at(path) ?: return text
        val lines = text.lines()
        return (lines.subList(0, part.first) + replacement.trimEnd().lines() + lines.subList(part.ownEnd, lines.size)).joinToString("\n")
    }

    /** [text] with [newPart] (its lines) put just after the part at [path], with all its own parts. */
    fun addAfter(text: String, path: String, newPart: String): String {
        val part = read(text).at(path) ?: return text
        val lines = text.lines()
        return (lines.subList(0, part.end) + newPart.trimEnd().lines() + lines.subList(part.end, lines.size)).joinToString("\n")
    }

    /** [text] without the part at [path] and its own parts. */
    fun remove(text: String, path: String): String {
        val part = read(text).at(path) ?: return text
        val lines = text.lines()
        return (lines.subList(0, part.first) + lines.subList(part.end, lines.size)).joinToString("\n")
    }

    /** A part's own lines as written, for changing it: its first line and its body. */
    fun ownText(text: String, path: String): String {
        val part = read(text).at(path) ?: return ""
        return text.lines().subList(part.first, part.ownEnd).joinToString("\n").trimEnd()
    }

    /** What Insert puts in at the cursor (owner, 2026-12-06: as in text editors, for those who do not know the rules). */
    enum class Insert {
        /** The next point after the one the cursor is in, at its level. */
        NEXT,
        /** A point inside the one the cursor is in, after its own points. */
        INSIDE,
        /** The next top part: a chapter, or whatever the document's top parts are. */
        TOP
    }

    /** One change to the text: [from] to [to] (characters) written as [text]. */
    data class Edit(val from: Int, val to: Int, val text: String)

    /**
     * What putting a new part in at [cursor] (a character in [text]) changes, last first, so each can be made in turn
     * in the field itself: the new part's line, with the right mark in the document's own style ("4.", "(d)", "ހ:",
     * "Chapter 3:"), after the part the cursor is in with all its own points; and the points after it at its level
     * numbered on ("3." becomes "4."), so no number is written twice. The last edit is the new line; the cursor goes
     * at its end, ready for its words.
     */
    fun insert(text: String, cursor: Int, what: Insert): List<Edit> {
        val read = read(text)
        val lines = text.lines()
        val line = text.take(cursor.coerceIn(0, text.length)).count { it == '\n' }
        // The parts holding the cursor's line, the top one first.
        val chain = mutableListOf<Part>()
        var level = read.parts
        while (true) {
            val p = level.lastOrNull { it.first <= line && (line < it.end || it === level.last()) } ?: break
            chain += p
            level = p.parts
        }
        val thaana = text.any { it in '\u0780'..'\u07BF' }
        val anchor: Part?
        val siblings: List<Part>
        val mark: String
        when {
            what == Insert.INSIDE && chain.isNotEmpty() -> {
                anchor = chain.last()
                siblings = emptyList()
                val last = anchor.parts.lastOrNull()
                mark = if (last != null) markLike(last, lines, (numberOfPart(last) ?: anchor.parts.size) + 1)
                    else firstMarkAtDepth(read, chain.size + 1, anchor, lines, thaana)
            }
            what == Insert.NEXT && chain.isNotEmpty() -> {
                anchor = chain.last()
                siblings = if (chain.size == 1) read.parts else chain[chain.size - 2].parts
                mark = markLike(anchor, lines, (numberOfPart(anchor) ?: (siblings.indexOf(anchor) + 1)) + 1)
            }
            else -> {
                anchor = chain.firstOrNull()
                siblings = read.parts
                val like = anchor ?: read.parts.firstOrNull()
                mark = when {
                    like == null -> if (thaana) "1 ވަނަ ބާބު:" else "Chapter 1:"
                    anchor == null -> markLike(like, lines, 1)
                    else -> markLike(like, lines, (numberOfPart(like) ?: (siblings.indexOf(like) + 1)) + 1)
                }
            }
        }
        // Where the new line goes: after the anchor with all its parts; before the first top part from the intro.
        val at = anchor?.end ?: read.parts.firstOrNull()?.first ?: lines.size
        val edits = mutableListOf<Edit>()
        // The points after it at its level, numbered on, the last first.
        if (what != Insert.INSIDE) {
            val after = if (anchor == null) siblings else siblings.drop(siblings.indexOf(anchor) + 1)
            val start = if (anchor == null) 1 else (numberOfPart(anchor) ?: (siblings.indexOf(anchor) + 1)) + 1
            after.withIndex().reversed().forEach { (k, sib) ->
                if (numberOf(sib.kind, sib.mark) == null) return@forEach
                val now = markLike(sib, lines, start + k + 1, withSeparator = false)
                val lineStart = offsetOf(lines, sib.first)
                val inLine = lines[sib.first].indexOf(sib.mark)
                if (inLine >= 0) edits += Edit(lineStart + inLine, lineStart + inLine + sib.mark.length, now)
            }
        }
        // The new line, ending where its words go (an empty text: just the mark).
        edits += if (text.isBlank()) Edit(0, text.length, "$mark ") else if (at > 0) {
            val end = offsetOf(lines, at - 1) + lines[at - 1].length
            Edit(end, end, "\n$mark ")
        } else Edit(0, 0, "$mark \n")
        return edits
    }

    /** [text] with [edits] made, in turn. */
    fun apply(text: String, edits: List<Edit>): String =
        edits.fold(StringBuilder(text)) { b, e -> b.replace(e.from, e.to, e.text) }.toString()

    private fun offsetOf(lines: List<String>, index: Int): Int = lines.take(index).sumOf { it.length + 1 }

    /** The first point's mark at [depth] in the document's own style, else the usual one under [parent]. */
    private fun firstMarkAtDepth(read: Read, depth: Int, parent: Part, lines: List<String>, thaana: Boolean): String {
        fun find(ps: List<Part>, d: Int): Part? = if (d == depth) ps.firstOrNull { numberOf(it.kind, it.mark) != null }
            else ps.firstNotNullOfOrNull { find(it.parts, d + 1) }
        find(read.parts, 1)?.let { return markLike(it, lines, 1) }
        return when {
            parent.kind.startsWith("word:") -> "1."
            parent.kind == "1." || parent.kind.startsWith("1.") -> if (thaana) "(ހ)" else "(a)"
            parent.kind == "ހ" || parent.kind == "a." || parent.kind == "(a)" || parent.kind == "A." || parent.kind == "(A)" -> if (thaana) "(1)" else "(i)"
            else -> "-"
        }
    }

    /**
     * [p]'s mark written for number [n] in the same style: "3." gives "4.", "(c)" "(d)", "ހ:" "ށ:", "Chapter 3" with
     * its ":" "Chapter 4:", "01." "02.", "iv." "v.", "1.2" "1.3". [withSeparator]: with the ":" or "." written after a
     * heading word's number.
     */
    private fun markLike(p: Part, lines: List<String>, n: Int, withSeparator: Boolean = true): String {
        val m = p.mark
        if (p.kind == "-") return m
        if (p.kind.startsWith("word:")) {
            val digits = Regex("\\d+").find(m)
            val shown = if (digits != null) m.replaceRange(digits.range, n.toString().padStart(digits.value.length, '0'))
                else m.substringBeforeLast(' ') + " " + roman(n, m.substringAfterLast(' ').firstOrNull()?.isUpperCase() == true)
            val after = lines.getOrNull(p.first)?.trim()?.removePrefix(m)?.trimStart()?.firstOrNull()
            return if (withSeparator && after != null && after in ":.-–") "$shown$after" else shown
        }
        // The number token: after the last dot of "1.2", else inside brackets or before the dot, colon or bracket.
        val core = m.removePrefix("(")
        val tokenEnd = core.indexOfFirst { it == ')' || it == ':' || (it == '.' && p.kind != "1." && !p.kind.startsWith("1.1")) }
            .let { if (it < 0) core.length else it }
        val token0 = core.substring(0, tokenEnd)
        val tokenStart = if (p.kind.startsWith("1.1")) token0.lastIndexOf('.') + 1 else if (p.kind == "1.") 0 else 0
        val token = token0.substring(tokenStart).trimEnd('.')
        val written = when {
            token.isNotEmpty() && token.all { it.isDigit() } -> n.toString().padStart(token.length, '0')
            p.kind == "i." || p.kind == "(i)" -> roman(n, token.firstOrNull()?.isUpperCase() == true)
            THAANA_LETTER.matches(token) -> THAANA_ORDER.getOrNull(n - 1)?.toString() ?: return "-"
            token.length == 1 && token[0].isLetter() -> ((if (token[0].isUpperCase()) 'A' else 'a') + (n - 1)).toString()
            else -> return m
        }
        val prefix = if (m.startsWith("(")) "(" else ""
        val startInMark = prefix.length + tokenStart
        return m.substring(0, startInMark) + written + m.substring(startInMark + token.length)
    }

    private fun roman(n: Int, upper: Boolean): String {
        val pairs = listOf(50 to "l", 40 to "xl", 10 to "x", 9 to "ix", 5 to "v", 4 to "iv", 1 to "i")
        var left = n
        val out = StringBuilder()
        pairs.forEach { (v, r) -> while (left >= v) { out.append(r); left -= v } }
        return if (upper) out.toString().uppercase(Locale.ROOT) else out.toString()
    }
}
