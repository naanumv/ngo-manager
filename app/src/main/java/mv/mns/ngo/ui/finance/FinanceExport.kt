package mv.mns.ngo.ui.finance

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.AuditPack
import mv.mns.ngo.data.FinanceDocument
import mv.mns.ngo.data.FinanceDocumentsSource
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.ShareFile

/**
 * Exports entries, made from the database whenever asked (nothing is kept on the phone): an Excel
 * table, or an audit pack ([AuditPack]: the table, each account's entries ready to import again, and every
 * receipt and paper, named by the payment they belong to). Handed to Android's share sheet, so it can be
 * saved to Drive, sent or kept, with no storage permission.
 */
internal object FinanceExport {

    /** Shares the export ([name]: the file's own, else "Finance entries" and the day); a notice when it could not be made, null when the share sheet opened. */
    suspend fun share(context: Context, orgId: String, table: List<List<String>>, withReceipt: List<FinanceEntry>, auditPack: Boolean,
                      today: String, source: FinanceSource, name: String? = null,
                      /** The audit pack's papers (bills, slips, quotations), each with the payment it is for. */
                      papers: List<Pair<FinanceDocument, FinanceEntry>> = emptyList(),
                      /** The audit pack's import files: each account's name and its entries as [mv.mns.ngo.data.FinanceImport.asFile] writes them. */
                      importFiles: List<Pair<String, List<List<String>>>> = emptyList()): Notice? = runCatching {
        val xlsx = Xlsx.write(table, "Entries")
        val (bytes, fileName, type) = if (!auditPack) Triple(xlsx, name ?: "Finance entries $today.xlsx", ShareFile.XLSX)
        else Triple(withContext(Dispatchers.IO) { pack(orgId, xlsx, withReceipt, source, papers, importFiles) }, "Audit pack $today.zip", "application/zip")
        ShareFile.share(context, bytes, fileName, type)
    }.getOrElse { Notice(R.string.export_failed) }

    /**
     * The table, the import files, every receipt and every paper that could be read; one that could not be read is
     * left out rather than stopping the pack.
     */
    private suspend fun pack(orgId: String, xlsx: ByteArray, entries: List<FinanceEntry>, source: FinanceSource,
                             papers: List<Pair<FinanceDocument, FinanceEntry>>, importFiles: List<Pair<String, List<List<String>>>>): ByteArray {
        val paperSource = FinanceDocumentsSource()
        val files = mutableListOf(AuditPack.TABLE to xlsx)
        importFiles.forEach { (account, rows) -> files += AuditPack.importName(account) to Xlsx.write(rows, "Entries") }
        entries.forEach { e -> source.receipt(orgId, e.id).getOrNull()?.let { files += AuditPack.receiptName(e) to it } }
        val kinds = mutableMapOf<String, Int>()
        papers.forEach { (d, e) ->
            paperSource.file(orgId, d).getOrNull()?.let { file ->
                // Two papers of one kind on one payment: numbered, so neither is lost.
                val n = kinds.merge("${e.id} ${d.kind}", 1, Int::plus)!!
                files += AuditPack.paperName(e, d.kind, n, d.isPdf) to file
            }
        }
        return AuditPack.write(files)
    }

}
