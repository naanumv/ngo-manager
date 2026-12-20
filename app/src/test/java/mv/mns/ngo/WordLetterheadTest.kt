package mv.mns.ngo

import mv.mns.ngo.ui.documents.WordLetterhead
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A letterhead brought in from the organisation's Word file (owner, 2026-12-20), as parts that can each be changed. */
class WordLetterheadTest {
    private fun para(text: String, align: String? = null) =
        "<w:p>" + (align?.let { "<w:pPr><w:jc w:val=\"$it\"/></w:pPr>" } ?: "") + "<w:r><w:t xml:space=\"preserve\">$text</w:t></w:r></w:p>"

    private fun docx(files: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip -> files.forEach { (name, bytes) -> zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() } }
    }.toByteArray()

    @Test
    fun theHeadersLinesFooterAndPicture_comeInByWhereTheyAreLinedUp() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0)
        val header = "<w:hdr>" + para("ބްލައިންޑް އެންޑް ވިޝުއަލީ", "center") + para("Blind and Visually Impaired Society of Maldives", "center") +
            para("Office: M. Alunthila, Phone: 7553755") + para("E-Mail: bvism2010@gmail.com &amp; more") + para("އިދާރާ: މ. އަލުންތިލަ", "right") + "</w:hdr>"
        val file = docx(mapOf("word/document.xml" to "<w:document/>".toByteArray(), "word/header1.xml" to header.toByteArray(),
            "word/footer1.xml" to ("<w:ftr>" + para("To create equal access in all aspects of life", "center") + "</w:ftr>").toByteArray(),
            "word/_rels/header1.xml.rels" to "<Relationships><Relationship Id=\"rId1\" Target=\"media/image1.png\"/></Relationships>".toByteArray(),
            "word/media/image1.png" to png))
        val parts = WordLetterhead.read(file)!!
        assertEquals(listOf("ބްލައިންޑް އެންޑް ވިޝުއަލީ", "Blind and Visually Impaired Society of Maldives"), parts.centre)
        assertEquals(listOf("Office: M. Alunthila, Phone: 7553755", "E-Mail: bvism2010@gmail.com & more"), parts.left)
        assertEquals(listOf("އިދާރާ: މ. އަލުންތިލަ"), parts.right)
        assertEquals(listOf("To create equal access in all aspects of life"), parts.footer)
        assertArrayEquals(png, parts.picture)
    }

    @Test
    fun aFileWithoutAHeader_orNotAWordFile_bringsNothing() {
        assertNull(WordLetterhead.read(docx(mapOf("word/document.xml" to "<w:document/>".toByteArray()))))
        assertNull(WordLetterhead.read("not a word file".toByteArray()))
    }
}
