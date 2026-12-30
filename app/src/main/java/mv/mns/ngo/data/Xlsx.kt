package mv.mns.ngo.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Reads the first sheet of an Excel file (.xlsx) as a table of text, the same shape as
 * [Table.parse], so an import works the same from Excel as from CSV. An .xlsx file is a zip of
 * XML files: the cells are in xl/worksheets/sheetN.xml, and most text is kept once in
 * xl/sharedStrings.xml and referred to by number. Formatting and formulas are ignored; a
 * formula's last calculated value is used.
 */
object Xlsx {
    /** Whether [bytes] look like an .xlsx file (a zip) rather than text. */
    fun isXlsx(bytes: ByteArray): Boolean = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    fun read(bytes: ByteArray): List<List<String>> {
        val parts = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (entry.name == "xl/sharedStrings.xml" || entry.name.matches(Regex("xl/worksheets/sheet\\d+\\.xml"))) {
                    parts[entry.name] = zip.readBytes()
                }
            }
        }
        val shared = parts["xl/sharedStrings.xml"]?.let { sharedStrings(it) }.orEmpty()
        // The first sheet: the lowest number (sheet1.xml in files made by Excel and Google Sheets).
        val sheet = parts.keys.filter { it.startsWith("xl/worksheets/") }
            .minByOrNull { it.filter(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE } ?: return emptyList()
        return cells(parts.getValue(sheet), shared)
    }

    private fun parser(bytes: ByteArray): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setInput(ByteArrayInputStream(bytes), "UTF-8")
    }

    /**
     * The tag's name without a prefix: Excel writes <row>, but files made by other programs (for
     * example ones written with the .NET Open XML library) write <x:row>; both mean the same.
     */
    private val XmlPullParser.tag: String get() = name.substringAfter(':')

    /** Each shared text (<si>), joining its pieces (<t>), which formatted text splits into runs. */
    private fun sharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val p = parser(bytes)
        var current: StringBuilder? = null
        var inText = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.tag) {
                    "si" -> current = StringBuilder()
                    "t" -> inText = true
                    // Phonetic hints (East Asian text) are not part of the cell's text.
                    "rPh" -> inText = false
                }
                XmlPullParser.TEXT -> if (inText) current?.append(p.text)
                XmlPullParser.END_TAG -> when (p.tag) {
                    "t" -> inText = false
                    "si" -> { list.add(current.toString()); current = null }
                }
            }
        }
        return list
    }

    private fun cells(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val rows = sortedMapOf<Int, MutableMap<Int, String>>()
        val p = parser(bytes)
        var rowNumber = 0
        var column = 0
        var type: String? = null
        var value = StringBuilder()
        var inValue = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.tag) {
                    "row" -> rowNumber = p.getAttributeValue(null, "r")?.toIntOrNull() ?: (rowNumber + 1)
                    "c" -> {
                        column = columnIndex(p.getAttributeValue(null, "r")) ?: (column + 1)
                        type = p.getAttributeValue(null, "t")
                        value = StringBuilder()
                    }
                    "v", "t" -> inValue = true
                }
                XmlPullParser.TEXT -> if (inValue) value.append(p.text)
                XmlPullParser.END_TAG -> when (p.tag) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val raw = value.toString()
                        val text = when (type) {
                            "s" -> raw.trim().toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                            "b" -> if (raw.trim() == "1") "yes" else "no"
                            else -> plainNumber(raw)
                        }
                        if (text.isNotBlank()) rows.getOrPut(rowNumber) { mutableMapOf() }[column] = text.trim()
                    }
                }
            }
        }
        // Rows as lists from column A, so the columns line up with the header row.
        return rows.values.map { row -> (0..(row.keys.maxOrNull() ?: -1)).map { row[it].orEmpty() } }
    }

    /** "B12" -> 1 (columns counted from A = 0). */
    internal fun columnIndex(reference: String?): Int? {
        val letters = reference?.takeWhile { it.isLetter() }?.uppercase()?.takeIf { it.isNotEmpty() } ?: return null
        return letters.fold(0) { total, c -> total * 26 + (c - 'A' + 1) } - 1
    }

    /** Excel keeps whole numbers as "7771234" but sometimes as "7771234.0"; people mean the former. */
    private fun plainNumber(raw: String): String =
        if (Regex("^-?\\d+\\.0+$").matches(raw.trim())) raw.trim().substringBefore('.') else raw

    /**
     * Writes [rows] as an .xlsx file with one sheet named [sheet]: every cell as text (so ID card
     * numbers like 057 keep their zeros), the first row as column names, kept in view while
     * scrolling. Opens in Excel, Google Sheets and LibreOffice, and imports back into this app.
     */
    fun write(rows: List<List<String>>, sheet: String, numbers: Set<String> = emptySet()): ByteArray {
        // Columns of amounts ([numbers], by their name in the first row) written as numbers, so a spreadsheet adds them
        // up (owner, 2026-12-30: the exported budgets' amounts were text); only plain amounts, never with a leading zero.
        val numberAt = rows.firstOrNull().orEmpty().mapIndexedNotNull { i, name -> i.takeIf { name in numbers } }.toSet()
        val amount = Regex("^-?(0|[1-9]\\d{0,11})(\\.\\d{1,2})?$")
        fun esc(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            .filter { it == '\t' || it == '\n' || it == '\r' || it >= ' ' }
        fun column(i: Int): String = if (i < 26) ('A' + i).toString() else column(i / 26 - 1) + ('A' + i % 26)
        val data = StringBuilder()
        rows.forEachIndexed { r, row ->
            data.append("<row r=\"${r + 1}\">")
            row.forEachIndexed { c, cell ->
                if (cell.isNotEmpty() && r > 0 && c in numberAt && amount.matches(cell)) {
                    data.append("<c r=\"${column(c)}${r + 1}\"><v>$cell</v></c>")
                } else if (cell.isNotEmpty()) {
                    data.append("<c r=\"${column(c)}${r + 1}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(cell)}</t></is></c>")
                }
            }
            data.append("</row>")
        }
        // Excel refuses sheet names longer than 31 letters or with [ ] : * ? / \
        val sheetName = esc(sheet.replace(Regex("[\\[\\]:*?/\\\\]"), " ").take(31))
        val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val files = linkedMapOf(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                """<Default Extension="xml" ContentType="application/xml"/>""" +
                """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
                """</Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                """<Relationship Id="rId1" Type="$rel/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            "xl/workbook.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<workbook xmlns="$ns" xmlns:r="$rel"><sheets><sheet name="$sheetName" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                """<Relationship Id="rId1" Type="$rel/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""",
            "xl/worksheets/sheet1.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<worksheet xmlns="$ns"><sheetViews><sheetView workbookViewId="0">""" +
                """<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""" +
                """<sheetData>$data</sheetData></worksheet>"""
        )
        return ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                files.forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray(Charsets.UTF_8)); zip.closeEntry() }
            }
        }.toByteArray()
    }
}
