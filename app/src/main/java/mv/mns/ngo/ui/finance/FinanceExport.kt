package mv.mns.ngo.ui.finance

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.Notice
import java.io.ByteArrayOutputStream
import java.io.File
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
                      today: String, source: FinanceSource, name: String? = null): Notice? = runCatching {
        val xlsx = Xlsx.write(table, "Entries")
        val (bytes, fileName, type) = if (!auditPack) Triple(xlsx, name ?: "Finance entries $today.xlsx", XLSX_TYPE)
        else Triple(withContext(Dispatchers.IO) { pack(orgId, xlsx, withReceipt, source) }, "Audit pack $today.zip", "application/zip")
        val folder = File(context.cacheDir, "shared").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(folder, fileName.replace(Regex("[\\\\/:*?\"<>|]"), " ")).apply { writeBytes(bytes) }
        val send = Intent(Intent.ACTION_SEND).setType(type)
            .putExtra(Intent.EXTRA_STREAM, ReceiptImage.uriOf(context, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    }.getOrElse { Notice(R.string.export_failed) }

    /** The table and every receipt that could be read; one that could not is left out rather than stopping the pack. */
    private suspend fun pack(orgId: String, xlsx: ByteArray, entries: List<FinanceEntry>, source: FinanceSource): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("Entries.xlsx")); zip.write(xlsx); zip.closeEntry()
            entries.forEach { e ->
                source.receipt(orgId, e.id).getOrNull()?.let { photo ->
                    zip.putNextEntry(ZipEntry("Receipts/${e.date} ${e.id}.jpg")); zip.write(photo); zip.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }

    private const val XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
}
