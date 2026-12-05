package mv.mns.ngo

import mv.mns.ngo.ui.home.SharedContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Text, a Word file or a link shared into the app (owner, 2026-12-05). */
class SharedContentTest {
    @Test
    fun aLinkAloneIsALink_andTextIsText() {
        assertEquals("https://meet.google.com/abc-defg-hij", SharedContent.read("", " https://meet.google.com/abc-defg-hij ").link)
        assertNull(SharedContent.read("", "Join us: https://meet.google.com/abc").link)
        assertEquals("Agenda", SharedContent.read("Agenda", "1. Budget").title)
    }

    @Test
    fun aWordFilesText_oneParagraphALine() {
        val xml = "<w:document><w:body><w:p><w:r><w:t>Next meeting</w:t></w:r></w:p><w:p><w:r><w:t>Saturday &amp; Sunday</w:t>" +
            "<w:br/><w:t>at 8</w:t></w:r></w:p></w:body></w:document>"
        assertEquals("Next meeting\nSaturday & Sunday\nat 8", SharedContent.xmlText(xml))
        // Kept in a zip as word/document.xml.
        val zip = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.ZipOutputStream(out).use { z -> z.putNextEntry(java.util.zip.ZipEntry("word/document.xml")); z.write(xml.toByteArray()); z.closeEntry() }
        }.toByteArray()
        assertEquals("Next meeting\nSaturday & Sunday\nat 8", SharedContent.docxText(zip))
    }
}
