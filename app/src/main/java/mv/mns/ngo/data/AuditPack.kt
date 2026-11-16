package mv.mns.ngo.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The audit pack (owner, 2026-11-16: "the import and export round circle should work perfectly"): one zip that an
 * auditor reads and the finance import reads back whole. It holds
 * - Entries.xlsx: every entry as people read it (status, approvals, who recorded it), for auditors;
 * - one "Import - <account>.xlsx" per account: that account's approved entries in the import's own columns
 *   ([FinanceImport.asFile]), so a payment split into parts, budgets and lines comes back as it was;
 * - Receipts/<date> <entry>.jpg and Papers/<date> <entry> <kind>[ n].jpg|pdf: named by the Entry column of those
 *   files, so the import puts each one back on the payment it belongs to.
 * Entries waiting for approval or not approved are in Entries.xlsx only: an import saves entries approved.
 */
object AuditPack {
    const val TABLE = "Entries.xlsx"
    private const val IMPORT = "Import - "
    private val RECEIPT = Regex("^Receipts/(\\d{4}-\\d{2}-\\d{2}) (\\S+)\\.jpg$")
    private val PAPER = Regex("^Papers/(\\d{4}-\\d{2}-\\d{2}) (\\S+) (${FinanceDocument.KINDS.joinToString("|")})(?: \\d+)?\\.(jpg|pdf)$")

    /** A file name safe on every phone and computer: characters they refuse become "-". */
    private fun safe(name: String): String = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "-").ifEmpty { "Account" }

    fun importName(accountName: String): String = IMPORT + safe(accountName) + ".xlsx"
    fun receiptName(e: FinanceEntry): String = "Receipts/${e.date} ${e.id}.jpg"

    /** A paper's name; [n] counts papers of one kind on one payment from 1, so none overwrites another. */
    fun paperName(e: FinanceEntry, kind: String, n: Int, pdf: Boolean): String =
        "Papers/${e.date} ${e.id} $kind${if (n > 1) " $n" else ""}.${if (pdf) "pdf" else "jpg"}"

    /** A paper read back: the Entry it belongs to (as in the files), its kind, and the file. */
    class Paper(val entry: String, val kind: String, val pdf: Boolean, val bytes: ByteArray, val fileName: String)

    /** The name a paper put back keeps: the one it had in the pack, without its folder. */
    fun paperFileName(p: Paper): String = p.fileName.take(200)

    /** A pack read back: each account's import file by the account's (file-safe) name, and the files by Entry. */
    class Read(val files: Map<String, List<List<String>>>, val receipts: Map<String, ByteArray>, val papers: List<Paper>) {
        /** The file for [account], matched by name as written in the pack (case and unsafe characters aside). */
        fun fileFor(account: FinanceAccount): List<List<String>>? =
            files.entries.firstOrNull { it.key.equals(safe(account.name), ignoreCase = true) }?.value

        /** How many receipts and papers belong to the Entries in [entries] (the rows about to be imported). */
        fun filesFor(entries: Collection<String>): Int = receipts.keys.count { it in entries } + papers.count { it.entry in entries }
    }

    /** The pack as one zip: [files] in order (name -> content). */
    fun write(files: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip -> files.forEach { (name, bytes) -> zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() } }
        return out.toByteArray()
    }

    /**
     * Reads an audit pack, or null when [bytes] are not one (an Excel file is a zip too, without these files).
     * Names that are not the pack's own are left alone, so a pack someone added notes to still reads.
     */
    fun read(bytes: ByteArray): Read? {
        if (!Xlsx.isXlsx(bytes)) return null
        val files = linkedMapOf<String, List<List<String>>>()
        val receipts = mutableMapOf<String, ByteArray>()
        val papers = mutableListOf<Paper>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    val name = entry.name
                    when {
                        name.startsWith(IMPORT) && name.lowercase(Locale.ROOT).endsWith(".xlsx") ->
                            files[name.removePrefix(IMPORT).dropLast(".xlsx".length)] = Xlsx.read(zip.readBytes())
                        RECEIPT.matches(name) -> receipts[RECEIPT.find(name)!!.groupValues[2]] = zip.readBytes()
                        PAPER.matches(name) -> PAPER.find(name)!!.groupValues.let { g -> papers += Paper(g[2], g[3], g[4] == "pdf", zip.readBytes(), name.substringAfter('/')) }
                    }
                }
            }
        }.getOrElse { return null }
        return if (files.isEmpty()) null else Read(files, receipts, papers)
    }
}
