package mv.mns.ngo.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.zip.ZipInputStream

/**
 * Text, a document or a link shared into the app from another one (owner, 2026-12-05: "as a receipt goes to Finance"):
 * kept here until the person says where it goes, among the places they may write (Home asks). A text file and a Word
 * file (.docx) are read as their text; a link alone is kept as a link (a class's online link, or a note).
 */
object SharedContent {
    /** What was shared: a title (the subject or the file's name), its text, and the link when the text is only one. */
    data class Shared(val title: String, val text: String, val link: String?)

    /** Waiting to be placed, or null. Observed, so Home asks at once. */
    var waiting by mutableStateOf<Shared?>(null)
        private set

    /** Takes text or a document from a share [intent], or one opened with this app; true when it was something this app reads. */
    fun take(context: Context, intent: Intent?): Boolean {
        if (intent?.action == Intent.ACTION_VIEW) {
            // Opened with NGO Manager (owner, 2026-12-26): the file itself, then the same choices as sharing it in.
            val uri = intent.data ?: return false
            val type = intent.type ?: context.contentResolver.getType(uri).orEmpty()
            waiting = runCatching { readFile(context, uri, type) }.getOrNull() ?: return false
            return true
        }
        if (intent?.action != Intent.ACTION_SEND) return false
        val type = intent.type.orEmpty()
        if (type.startsWith("image/")) return false
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }?.let { read(subject, it) }
            ?: streamOf(intent)?.let { uri -> runCatching { readFile(context, uri, type) }.getOrNull() }
            ?: return false
        waiting = shared
        return true
    }

    /** Placed, or the person chose not to: let go. */
    fun done() { waiting = null }

    /**
     * A text as shared, with its link when it holds exactly one (owner, 2026-12-16: Google Meet shares its link with words
     * around it, such as "Join my meeting: https://meet.google.com/..."); the words are kept too, for a note.
     */
    fun read(subject: String, text: String): Shared {
        val links = Regex("https?://\\S+", RegexOption.IGNORE_CASE).findAll(text).map { it.value.trimEnd('.', ',', ')', ']', '>', '"', '\'') }.distinct().toList()
        return Shared(subject, text.trim(), links.singleOrNull())
    }

    private fun streamOf(intent: Intent): Uri? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)

    private fun readFile(context: Context, uri: Uri, type: String): Shared? {
        val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }.orEmpty().substringBeforeLast('.')
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val text = when {
            type == DOCX || isZip(bytes) -> docxText(bytes)
            type.startsWith("text/") -> bytes.toString(Charsets.UTF_8)
            else -> null
        }?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return Shared(name, text, null)
    }

    private fun isZip(b: ByteArray) = b.size > 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte()

    /** A Word file's text, one paragraph a line (its word/document.xml, tags taken out). */
    fun docxText(bytes: ByteArray): String? {
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: return null
                if (entry.name == "word/document.xml") return xmlText(zip.readBytes().toString(Charsets.UTF_8))
            }
        }
    }

    /**
     * A Word file's paragraphs (a table as one, see below), each with whether it is a heading (a Heading or Title style, or an outline level as Word's
     * navigation pane shows), for bringing in a report section by section; null when it is not a Word file.
     */
    fun docxParagraphs(bytes: ByteArray, smallHeadings: MutableSet<Int>? = null,
                       /**
                        * Paragraphs written all in bold (their places in the list): older reports often make a section's
                        * title bold instead of giving it a heading style (owner's reports for 2022 to 2024).
                        */
                       boldParagraphs: MutableSet<Int>? = null): List<Pair<String, Boolean>>? {
        val xml = ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.firstOrNull { it.name == "word/document.xml" } ?: return null
            zip.readBytes().toString(Charsets.UTF_8)
        }
        // Only top headings start a part (Title, Heading 1, outline level 1); smaller headings inside a section are its words.
        val heading = Regex("""<w:pStyle w:val="(?i:title|heading ?1)"|<w:outlineLvl w:val="0"""")
        // The smaller ones ([smallHeadings]: their places in the list), so the words under them stay with them.
        val small = Regex("""<w:pStyle w:val="(?i:heading ?[2-6])"|<w:outlineLvl w:val="[1-5]"""")
        val all = RegexOption.DOT_MATCHES_ALL
        return Regex("""<w:tbl>.*?</w:tbl>|<w:p[ >].*?</w:p>|<w:p/>""", all).findAll(xml).map { m ->
            when {
                // A table comes in as the report writes one (owner, 2026-12-29: a report finished in Word and brought
                // back keeps its finance tables): one line a row, its cells parted by " | ", a row of one cell a title.
                m.value.startsWith("<w:tbl>") -> Regex("""<w:tr[ >].*?</w:tr>""", all).findAll(m.value).map { row ->
                    val cells = Regex("""<w:tc>.*?</w:tc>""", all).findAll(row.value).map { xmlText(it.value).replace('\n', ' ').trim() }.toList()
                    if (cells.size == 1) cells[0] + " | " else cells.joinToString(" | ")
                }.filter { it.isNotBlank() }.joinToString("\n") to false
                // A list item keeps its mark, so it is a list again.
                m.value.contains("<w:numPr>") && !heading.containsMatchIn(m.value) -> "• " + xmlText(m.value).trim() to false
                else -> xmlText(m.value).trim() to heading.containsMatchIn(m.value)
            } to (!m.value.startsWith("<w:tbl>") && small.containsMatchIn(m.value)) to (!m.value.startsWith("<w:tbl>") && allBold(m.value))
        }.filter { it.first.first.first.isNotEmpty() && it.first.first.first != "• " }.toList()
            .also { list ->
                smallHeadings?.addAll(list.indices.filter { list[it].first.second })
                boldParagraphs?.addAll(list.indices.filter { list[it].second })
            }.map { it.first.first }
    }

    /** Whether every run of a paragraph that has words is bold. */
    private fun allBold(paragraph: String): Boolean {
        val runs = Regex("""<w:r[ >].*?</w:r>""", RegexOption.DOT_MATCHES_ALL).findAll(paragraph).map { it.value }
            .filter { it.contains("<w:t") && xmlText(it).isNotBlank() }.toList()
        return runs.isNotEmpty() && runs.all { Regex("""<w:bC?s?/>|<w:bC?s? w:val="(1|true|on)"/>""").containsMatchIn(it) }
    }

    /** The words of a Word document's XML: paragraphs and line breaks as new lines, everything else taken out. */
    fun xmlText(xml: String): String = xml
        .replace(Regex("</w:p>"), "\n").replace(Regex("<w:br[^>]*/>"), "\n").replace(Regex("<w:tab[^>]*/>"), "\t")
        .replace(Regex("<[^>]+>"), "")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        .lines().map { it.trimEnd() }.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()

    const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
}
