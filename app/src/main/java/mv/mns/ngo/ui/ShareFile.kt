package mv.mns.ngo.ui

import android.content.Context
import android.content.Intent
import mv.mns.ngo.R
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.finance.ReceiptImage
import java.io.File

/**
 * Hands a file to Android's share sheet (Drive, WhatsApp, email...): written to the app's own cache folder and shared
 * read-only, so no storage permission is needed and nothing stays in the phone's shared storage.
 */
object ShareFile {
    const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    /** Shares [bytes] as [fileName]; a notice when it could not be done, null when the share sheet opened. */
    fun share(context: Context, bytes: ByteArray, fileName: String, type: String): Notice? = runCatching {
        val folder = File(context.cacheDir, "shared").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(folder, withExtension(fileName, type).replace(Regex("[\\\\/:*?\"<>|]"), " ")).apply { writeBytes(bytes) }
        val send = Intent(Intent.ACTION_SEND).setType(type)
            .putExtra(Intent.EXTRA_STREAM, ReceiptImage.uriOf(context, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    }.getOrElse { Notice(R.string.export_failed) }

    /**
     * [name] ending as files of [type] do, so the app it goes to knows what it is (owner, 2026-12-29: the annual report's
     * PDF was shared with no ".pdf"); a name already ending so is kept.
     */
    internal fun withExtension(name: String, type: String): String {
        val ending = EXTENSIONS[type] ?: return name
        return if (name.endsWith(ending, ignoreCase = true)) name else name.trimEnd('.', ' ') + ending
    }

    private val EXTENSIONS = mapOf("application/pdf" to ".pdf", XLSX to ".xlsx", mv.mns.ngo.ui.home.SharedContent.DOCX to ".docx",
        "text/csv" to ".csv", "image/png" to ".png", "application/zip" to ".zip", "application/json" to ".json")

    /** Shares [table] as an Excel file with one sheet called [sheet]. */
    fun table(context: Context, table: List<List<String>>, sheet: String, fileName: String, numbers: Set<String> = emptySet()): Notice? =
        runCatching { Xlsx.write(table, sheet, numbers) }.fold({ share(context, it, fileName, XLSX) }, { Notice(R.string.export_failed) })
}
