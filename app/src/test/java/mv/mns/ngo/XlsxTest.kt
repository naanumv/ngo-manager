package mv.mns.ngo

import mv.mns.ngo.data.MemberImport
import mv.mns.ngo.data.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Excel files are read as the same table a CSV gives, so importing works the same from both. */
@RunWith(RobolectricTestRunner::class)
class XlsxTest {

    private fun xlsx(files: Map<String, String>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip -> files.forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() } }
    }.toByteArray()

    @Test
    fun theFirstSheetIsReadWithSharedTextNumbersAndGaps() {
        val shared = """<sst><si><t>Full name</t></si><si><t>Phone</t></si><si><r><t>Aminath </t></r><r><t>Ali</t></r></si></sst>"""
        val sheet = """<worksheet><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="D1" t="inlineStr"><is><t>Born</t></is></c></row>
            <row r="2"><c r="A2" t="s"><v>2</v></c><c r="B2"><v>7771234</v></c><c r="C2" t="b"><v>1</v></c><c r="D2"><v>45000</v></c></row>
            </sheetData></worksheet>"""
        val bytes = xlsx(mapOf("xl/sharedStrings.xml" to shared, "xl/worksheets/sheet1.xml" to sheet,
            "xl/worksheets/sheet2.xml" to "<worksheet><sheetData/></worksheet>"))
        assertTrue(Xlsx.isXlsx(bytes))
        assertFalse(Xlsx.isXlsx("Full name,Phone".toByteArray()))
        assertEquals(listOf(listOf("Full name", "Phone", "", "Born"), listOf("Aminath Ali", "7771234", "yes", "45000")), Xlsx.read(bytes))
        assertEquals("2023-03-15", MemberImport.date("45000"))
    }

    @Test
    fun filesWithPrefixedTagsAndPlainTextCellsAreReadToo() {
        // As written by the .NET Open XML library: <x:row>, text kept in the cell itself (t="str"),
        // an empty shared text list, and empty cells.
        val ns = "xmlns:x=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
        val sheet = """<x:worksheet $ns><x:sheetData>
            <x:row r="1"><x:c r="A1" t="str"><x:v>Full name</x:v></x:c><x:c r="B1" t="str"><x:v>Phone</x:v></x:c><x:c r="C1" t="str"><x:v>Born</x:v></x:c></x:row>
            <x:row r="2"><x:c r="A2" t="str"><x:v>Aminath Ali</x:v></x:c><x:c r="B2" t="str" /><x:c r="C2" t="str"><x:v>1998-08-09</x:v></x:c></x:row>
            </x:sheetData></x:worksheet>"""
        val bytes = xlsx(mapOf("xl/sharedStrings.xml" to "<x:sst $ns />", "xl/worksheets/sheet1.xml" to sheet))
        assertEquals(listOf(listOf("Full name", "Phone", "Born"), listOf("Aminath Ali", "", "1998-08-09")), Xlsx.read(bytes))
    }

    @Test
    fun anExportedExcelFileReadsBackTheSame_zerosAndDhivehiKept() {
        val rows = listOf(listOf("Full name", "Membership number"), listOf("މަރިޔަމް & Ali <x>", "057"), listOf("Hassan", ""))
        assertEquals(listOf(listOf("Full name", "Membership number"), listOf("މަރިޔަމް & Ali <x>", "057"), listOf("Hassan")),
            Xlsx.read(Xlsx.write(rows, "BVISM members: 2026")))
    }

    @Test
    fun amountColumnsAreNumbers_otherColumnsStayText() {
        // Owner, 2026-12-30: the exported budgets' amounts were text, so a spreadsheet could not add them up.
        val rows = listOf(listOf("Budget", "Amount passed", "Membership number"), listOf("Camp", "220000.00", "057"), listOf("Trip", "057", "12"))
        val bytes = Xlsx.write(rows, "Budgets", numbers = setOf("Amount passed"))
        val sheet = java.util.zip.ZipInputStream(bytes.inputStream()).use { z ->
            generateSequence { z.nextEntry }.first { it.name.endsWith("sheet1.xml") }.let { String(z.readBytes()) } }
        assertTrue(sheet, sheet.contains("<c r=\"B2\"><v>220000.00</v></c>"))
        // A leading zero is never a number; nor is a column not named.
        assertTrue(sheet, sheet.contains("<c r=\"B3\" t=\"inlineStr\">"))
        assertTrue(sheet, sheet.contains("<c r=\"C2\" t=\"inlineStr\">") && sheet.contains("<c r=\"C3\" t=\"inlineStr\">"))
        assertEquals(listOf(listOf("Budget", "Amount passed", "Membership number"), listOf("Camp", "220000", "057"), listOf("Trip", "057", "12")),
            Xlsx.read(bytes))
    }
}
