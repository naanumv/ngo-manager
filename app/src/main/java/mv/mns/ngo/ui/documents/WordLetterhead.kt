package mv.mns.ngo.ui.documents

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * A letterhead brought in from the Word file an organisation already uses (owner, 2026-12-20: "they insert that
 * letterhead into the Word file and make it a PDF"): its header's lines, each by where it is lined up, its footer's
 * words and its first picture (the logo), so they come in as the parts of the organisation's own letterhead, every one of
 * which can then be changed. Word's exact positions are not kept: the parts are laid out the letterhead's way.
 */
object WordLetterhead {
    /** What a Word file's header and footer hold. */
    data class Parts(val centre: List<String>, val left: List<String>, val right: List<String>, val footer: List<String>, val picture: ByteArray?) {
        val isEmpty: Boolean get() = centre.isEmpty() && left.isEmpty() && right.isEmpty() && footer.isEmpty() && picture == null
    }

    /** The parts of a .docx file's headers and footers; null when it is not one. */
    fun read(docx: ByteArray): Parts? = runCatching {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(docx)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { e ->
                if (!e.isDirectory && (e.name.startsWith("word/header") || e.name.startsWith("word/footer") || e.name.startsWith("word/media/") ||
                        e.name.startsWith("word/_rels/header"))) files[e.name] = zip.readBytes()
            }
        }
        if (files.keys.none { it.startsWith("word/header") || it.startsWith("word/footer") }) return null
        val centre = mutableListOf<String>(); val left = mutableListOf<String>(); val right = mutableListOf<String>(); val footer = mutableListOf<String>()
        files.keys.filter { it.matches(Regex("word/header\\d*\\.xml")) }.sorted().take(1).forEach { name ->
            paragraphs(String(files.getValue(name), Charsets.UTF_8)).forEach { (text, align) ->
                when (align) { "center" -> centre += text; "right", "end" -> right += text; else -> left += text }
            }
        }
        files.keys.filter { it.matches(Regex("word/footer\\d*\\.xml")) }.sorted().take(1).forEach { name ->
            footer += paragraphs(String(files.getValue(name), Charsets.UTF_8)).map { it.first }
        }
        // The header's picture: the one its relationships name first, else the first picture in the file.
        val rels = files.keys.filter { it.startsWith("word/_rels/header") }.sorted().firstOrNull()?.let { String(files.getValue(it), Charsets.UTF_8) }
        val target = rels?.let { Regex("Target=\"(media/[^\"]+)\"").find(it)?.groupValues?.get(1) }
        val picture = (target?.let { files["word/$it"] } ?: files.entries.filter { it.key.startsWith("word/media/") }.minByOrNull { it.key }?.value)
            ?.takeIf { bytes -> isPicture(bytes) }
        Parts(centre.distinct(), left.distinct(), right.distinct(), footer.distinct(), picture)
    }.getOrNull()

    /** Each paragraph's words and how it is lined up ("left", "center", "right"), empty ones left out. */
    private fun paragraphs(xml: String): List<Pair<String, String>> = Regex("<w:p[ >].*?</w:p>", RegexOption.DOT_MATCHES_ALL).findAll(xml).mapNotNull { p ->
        val text = Regex("<w:t(?: [^>]*)?>(.*?)</w:t>", RegexOption.DOT_MATCHES_ALL).findAll(p.value).joinToString("") { unescape(it.groupValues[1]) }.trim()
        val align = Regex("<w:jc w:val=\"([a-z]+)\"").find(p.value)?.groupValues?.get(1) ?: "left"
        text.takeIf { it.isNotEmpty() }?.let { it to align }
    }.toList()

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

    /** A PNG or a JPEG (the pictures Android can draw on a page). */
    private fun isPicture(b: ByteArray) = b.size > 8 && ((b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte()) || (b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()))
}
