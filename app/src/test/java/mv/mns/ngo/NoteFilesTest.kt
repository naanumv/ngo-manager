package mv.mns.ngo

import mv.mns.ngo.data.Note
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.documents.DocumentFonts
import mv.mns.ngo.ui.notes.notePdf
import mv.mns.ngo.ui.notes.noteWord
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A note shared as a Word file or a PDF (owner, 2026-12-27): a long note runs on over the pages, nothing cut off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NoteFilesTest {
    @Before
    fun fonts() = DocumentFonts.init(RuntimeEnvironment.getApplication())

    private fun pages(pdf: ByteArray) = Regex("/Type /Page[^s]").findAll(String(pdf, Charsets.ISO_8859_1)).count()

    @Test
    fun aLongNoteAsOneParagraphRunsOnOverSeveralPages() {
        // One paragraph far longer than a page: before, it was drawn past the page's bottom and lost.
        val words = List(900) { "word$it" }.joinToString(" ")
        val pdf = notePdf(Note("n1", "Planning notes", words), "Written by Aisha, 20 Dec 2026.", OrgLook(), "BVISM")
        File("build/test-documents").apply { mkdirs() }.resolve("note-long.pdf").writeBytes(pdf)
        assertTrue(pages(pdf).toString(), pages(pdf) >= 3)
    }

    @Test
    fun aShortNoteIsOnePage() {
        assertTrue(pages(notePdf(Note("n2", "Call", "Call the council on Sunday."), "Mine", OrgLook(), "BVISM")) == 1)
    }

    @Test
    fun theWordFileHasTheNameTheOrganisationAndTheWords_noEmptyHeading() {
        val html = noteWord(Note("n3", "", "Bring the banners\n• Water\n• Chairs"), "BVISM")
        assertTrue(html.contains("<h1>Bring the banners</h1>"))
        assertTrue(html.contains("BVISM"))
        assertTrue(html.contains("<li>Water</li>"))
        assertTrue(!html.contains("<h2></h2>"))
    }
}
