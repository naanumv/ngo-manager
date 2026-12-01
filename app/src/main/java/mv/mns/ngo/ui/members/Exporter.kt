package mv.mns.ngo.ui.members

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import mv.mns.ngo.R
import mv.mns.ngo.data.ExportChoice
import mv.mns.ngo.data.ExportStore
import mv.mns.ngo.data.ExportTable
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.Notice

/**
 * Takes an export's rows out of the app: copied as text, saved where the person chooses, or shared to another app;
 * and keeps its last choices and quick exports on the phone under [storeKey]. One for members and every group in
 * People, so each exports the same way. Made with [rememberExporter] where the area starts, so the save launchers
 * are registered once and the answer from the file picker always finds them.
 */
internal class Exporter(
    private val context: android.content.Context,
    private val copy: (String) -> Unit,
    private val launch: (xlsx: Boolean, fileName: String, bytes: ByteArray, count: Int) -> Unit
) {
    var notice by mutableStateOf<Notice?>(null)

    fun start(storeKey: String): ExportChoice = ExportStore.last(context, storeKey) ?: ExportChoice()
    fun quick(storeKey: String): List<Pair<String, ExportChoice>> = ExportStore.quick(context, storeKey)

    fun saveQuick(storeKey: String, name: String, choice: ExportChoice) {
        ExportStore.saveQuick(context, storeKey, name, choice)
        notice = Notice(R.string.export_quick_saved, isError = false, args = listOf(name))
    }

    /** [fileName] without its ending; [sheetName]: the spreadsheet's tab. */
    fun export(storeKey: String, choice: ExportChoice, rows: List<List<String>>, share: Boolean, fileName: String, sheetName: String) {
        ExportStore.saveLast(context, storeKey, choice)
        val count = rows.size - 1
        if (choice.format == ExportChoice.TEXT) {
            copy(ExportTable.text(rows))
            notice = Notice(R.string.export_copied, isError = false, args = listOf(count.toString()))
            return
        }
        val xlsx = choice.format == ExportChoice.XLSX
        val bytes = if (xlsx) Xlsx.write(rows, sheetName) else ExportTable.csv(rows).toByteArray(Charsets.UTF_8)
        val file = fileName + if (xlsx) ".xlsx" else ".csv"
        if (share) notice = shareExport(context, bytes, file, xlsx) else launch(xlsx, file, bytes, count)
    }
}

@Composable
internal fun rememberExporter(): Exporter {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // An export waiting for the person to choose where to save it.
    var pending by remember { mutableStateOf<Pair<ByteArray, Int>?>(null) }
    var exporter: Exporter? = null
    fun saveTo(uri: android.net.Uri?) {
        val (bytes, count) = pending ?: return
        pending = null
        if (uri == null) return
        exporter?.notice = runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) } }
            .fold({ Notice(R.string.export_done, isError = false, args = listOf(count.toString())) }, { Notice(R.string.export_failed) })
    }
    val saveXlsx = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { saveTo(it) }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { saveTo(it) }
    exporter = remember {
        Exporter(context, { clipboard.setText(androidx.compose.ui.text.AnnotatedString(it)) }) { xlsx, file, bytes, count ->
            pending = bytes to count
            if (xlsx) saveXlsx.launch(file) else saveCsv.launch(file)
        }
    }
    return exporter
}

/**
 * Hands an export to another app (WhatsApp, Telegram, email...) through Android's share sheet. The
 * file is written to the app's own cache folder and shared read-only, so no storage permission
 * is needed and nothing is left in the phone's shared storage.
 */
private fun shareExport(context: android.content.Context, bytes: ByteArray, fileName: String, xlsx: Boolean): Notice? = runCatching {
    val folder = java.io.File(context.cacheDir, "shared").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
    val file = java.io.File(folder, fileName).apply { writeBytes(bytes) }
    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType(if (xlsx) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" else "text/csv")
        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(android.content.Intent.createChooser(send, null))
    null
}.getOrElse { Notice(R.string.export_failed) }
