package mv.mns.ngo

import mv.mns.ngo.data.PastReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A past year's report brought in as it was written (owner, 2026-12-31). The shapes below are those found in BVISM's
 * real reports for 2020 to 2024 (tried on the files themselves before this was built; the files are not kept here).
 */
class PastReportTest {
    private val titles = listOf("ޖަމްޢިއްޔާއާއި ބެހޭ މައުލޫމާތު", "ޖަމްޢިއްޔާ ހިންގާ އިސްވެރިއެއްގެ ބަޔާން",
        "ހިންގާ ކޮމިޓީގެ ޖަލްސާ ބޭއްވުނު ޢަދަދާއި، ޖަލްސާތަކުގައި ފާސްކުރެވުނު މުހިންމު ކަންތައްތައް", "ފައިސާ ގެ ތަފްސީލް",
        "އަންނަ އަހަރު ކުރުމަށް ރާވާފައިވާ ކަންތައްތައް، ފައިސާގެ ތަފްސީލާ އެކީ")

    @Test
    fun everyWordIsKeptUnderTheReportsOwnHeadings() {
        val letterhead = "Blind and Visually Impaired Society of Maldives"
        val paragraphs = listOf(
            "އަހަރީ ރިޕޯޓު 2023" to true,
            letterhead to false,
            "ފިހުރިސްތު" to true,
            "ފައިސާގެ ތަފްސީލް ........ 9" to false,            // contents line: names a section without starting it
            "2023 ވަނަ އަހަރު ޖަމްޢިއްޔާ ހިނގައިދިޔަ ގޮތުގެ ރިޕޯޓް" to true, // the title, not the leader's statement
            "ޖަމްޢިއްޔާ އާއި ބެހޭ މަޢުލޫމާތު:" to false,            // bold, worded as that year wrote it
            "2010 ގައި ރަޖިސްޓަރީ ކުރެވުނެވެ." to false,
            "ޖަމްޢިއްޔާ ހިންގާ އިސްވެރިޔާގެ ބަޔާން" to true,
            "ޝުކުރިއްޔާ." to false,
            letterhead to false,                                  // the letterhead again on the next page
            "4. ހިންގާ ކޮމިޓީގެ ޖަލްސާ ބޭއްވުނު ޢަދަދާއި، ޖަލްސާތަކުގައި ފާސްކުރެވުނު މުހިންމު ކަންތައްތައް" to true,
            "1 ވަނަ ޖަލްސާ" to true,                              // a heading inside the section
            "ތާރީޚް: 06 ޖަނަވަރީ 2023" to false,
            "2. ބަޖެޓް ފާސްކުރުން" to true,                       // numbered below 4: inside the section
            "• ފައިސާގެ ތަފްސީލް" to false,                        // Word's numbered list names the section
            "ޖުމްލަ | 146510" to false,
            "2024 ވަނަ އަހަރު ހިންގުމަށް ރާވާފައިވާ ހަރަކާތްތައް ފައިސާގެ ތަފްސީލާއި އެކު" to true,
            "ހިފްޒު ކްލާސް: 3000" to false)
        val read = PastReport.read(paragraphs, titles, bold = setOf(5))
        assertEquals(listOf(
            "އަހަރީ ރިޕޯޓު 2023",
            "ޖަމްޢިއްޔާ އާއި ބެހޭ މަޢުލޫމާތު:",
            "ޖަމްޢިއްޔާ ހިންގާ އިސްވެރިޔާގެ ބަޔާން",
            "4. ހިންގާ ކޮމިޓީގެ ޖަލްސާ ބޭއްވުނު ޢަދަދާއި، ޖަލްސާތަކުގައި ފާސްކުރެވުނު މުހިންމު ކަންތައްތައް",
            "ފައިސާގެ ތަފްސީލް",
            "2024 ވަނަ އަހަރު ހިންގުމަށް ރާވާފައިވާ ހަރަކާތްތައް ފައިސާގެ ތަފްސީލާއި އެކު"), read.parts.map { it.first })
        // The cover keeps its words, the contents line without its dots and page number.
        assertEquals("$letterhead\n\nފިހުރިސްތު\n\nފައިސާގެ ތަފްސީލް\n\n2023 ވަނަ އަހަރު ޖަމްޢިއްޔާ ހިނގައިދިޔަ ގޮތުގެ ރިޕޯޓް", read.parts[0].second)
        assertEquals("1 ވަނަ ޖަލްސާ\n\nތާރީޚް: 06 ޖަނަވަރީ 2023\n\n2. ބަޖެޓް ފާސްކުރުން", read.parts[3].second)
        assertEquals(mapOf(letterhead to 1), read.repeated)
        assertEquals("2023", read.year)
        // Every word of the file is kept, apart from the repeated letterhead and the contents line's page number.
        val all = paragraphs.sumOf { PastReport.count(it.first) }
        assertEquals(all - PastReport.count(letterhead) - 1, read.wordsKept)
    }

    @Test
    fun aBoldSentenceSharingSomeWordsWithALaterTitleStaysWhereItIs() {
        val read = PastReport.read(listOf(
            "ޖަމްޢިއްޔާއާއި ބެހޭ މައުލޫމާތު" to true,
            "ފައިސާގެ ތަފްސީލު ބަލާނެ ފަރާތެއް ހަމަޖެއްސުނެވެ." to false, // bold, but a sentence of section 1
            "ޖަމްޢިއްޔާ ހިންގާ އިސްވެރިއެއްގެ ބަޔާން" to true), titles, bold = setOf(1))
        assertEquals(2, read.parts.size)
        assertEquals("ފައިސާގެ ތަފްސީލު ބަލާނެ ފަރާތެއް ހަމަޖެއްސުނެވެ.", read.parts[0].second)
    }

    @Test
    fun headingsAreComparedAsEachYearSpelledThem() {
        assertTrue(PastReport.alike("ފައިސާގެ ތަފްސީލް", "ފައިސާ ގެ ތަފްސީލް"))
        assertTrue(PastReport.alike("ޖަމްޢިއްޔާގެ މަޤްޞަދުތައް ޙާޞިލް ކުރުމުގެ ގޮތުން", "ޖަމްޢިއްޔާގެ މަޤްސަދު ޙާޞިލް ކުރުމުގެ ގޮތުން"))
        assertTrue(PastReport.alike("7. About the association", "About the association"))
        assertFalse(PastReport.alike("2023 ވަނަ އަހަރު ޖަމްޢިއްޔާ ހިނގައިދިޔަ ގޮތުގެ ރިޕޯޓް", "ޖަމްޢިއްޔާ ހިންގާ އިސްވެރިއެއްގެ ބަޔާން"))
    }
}
