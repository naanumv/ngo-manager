package mv.mns.ngo.ui.finance

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.FinanceDocument
import mv.mns.ngo.data.FinanceDocumentsSource
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.ShareFile
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exports entries, made from the database whenever asked (nothing is kept on the phone): an Excel
 * table, or an audit pack (the table and every receipt in one zip file, each receipt named by its
 * date and the entry's id, as in the table's first column). Handed to Android's share sheet, so it
 * can be saved to Drive, sent or kept, with no storage permission.
 */
internal object FinanceExport {

    /** Shares the export ([name]: the file's own, else "Finance entries" and the day); a notice when it could not be made, null when the share sheet opened. */
    suspend fun share(context: Context, orgId: String, table: List<List<String>>, withReceipt: List<FinanceEntry>, auditPack: Boolean,
                      today: String, source: FinanceSource, name: String? = null,
                      /** The audit pack's papers (bills, slips, quotations), each with the payment it is for. */
                      papers: List<Pair<FinanceDocument, FinanceEntry>> = emptyList()): Notice? = runCatching {
        val xlsx = Xlsx.write(table, "Entries")
        val (bytes, fileName, type) = if (!auditPack) Triple(xlsx, name ?: "Finance entries $today.xlsx", ShareFile.XLSX)
        else Triple(withContext(Dispatchers.IO) { pack(orgId, xlsx, withReceipt, source, papers) }, "Audit pack $today.zip", "application/zip")
        ShareFile.share(context, bytes, fileName, type)
    }.getOrElse { Notice(R.string.export_failed) }

    /**
     * The table, every receipt and every paper that could be read (named by the payment's date, its id as in the
     * table, and what the paper is); one that could not be read is left out rather than stopping the pack.
     */
    private suspend fun pack(orgId: String, xlsx: ByteArray, entries: List<FinanceEntry>, source: FinanceSource,
                             papers: List<Pair<FinanceDocument, FinanceEntry>>): ByteArray {
        val out = ByteArrayOutputStream()
        val paperSource = FinanceDocumentsSource()
        val named = mutableSetOf<String>()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("Entries.xlsx")); zip.write(xlsx); zip.closeEntry()
            entries.forEach { e ->
                source.receipt(orgId, e.id).getOrNull()?.let { photo ->
                    zip.putNextEntry(ZipEntry("Receipts/${e.date} ${e.id}.jpg")); zip.write(photo); zip.closeEntry()
                }
            }
            papers.forEach { (d, e) ->
                paperSource.file(orgId, d).getOrNull()?.let { file ->
                    val base = "Papers/${e.date} ${e.id} ${d.kind}"
                    // Two papers of one kind on one payment: numbered, so neither is lost.
                    val name = generateSequence(1) { it + 1 }.map { n -> if (n == 1) base else "$base $n" }.first { it !in named }.also { named += it }
                    zip.putNextEntry(ZipEntry(name + if (d.isPdf) ".pdf" else ".jpg")); zip.write(file); zip.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }

}
