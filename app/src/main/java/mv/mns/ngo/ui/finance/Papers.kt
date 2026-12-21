package mv.mns.ngo.ui.finance

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.FinanceDocument
import mv.mns.ngo.data.FinanceDocuments
import mv.mns.ngo.data.FinanceDocumentsSource
import mv.mns.ngo.data.ReceiptReading
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.spoken
import java.io.ByteArrayOutputStream
import java.io.File

/*
 * The papers behind a payment or a request (owner, 2026-11-14; see [FinanceDocument]): listed on its page, each opened
 * to be seen, read aloud (the words on a photo or on each page of a PDF are read on the phone) or shared; added as a
 * photo or a PDF file.
 */

/** "Bill or invoice", "Transfer slip"... */
@Composable
internal fun paperKind(kind: String): String = stringResource(when (kind) {
    FinanceDocument.BILL -> R.string.finance_paper_bill
    FinanceDocument.SLIP -> R.string.finance_paper_slip
    FinanceDocument.QUOTATION -> R.string.finance_paper_quotation
    else -> R.string.finance_paper_other
})

/** "230 KB", "1.2 MB". */
@Composable
private fun sizeWords(bytes: Int): String = if (bytes < 1_000_000) stringResource(R.string.finance_paper_kb, (bytes + 999) / 1000)
    else stringResource(R.string.finance_paper_mb, "%.1f".format(java.util.Locale.US, bytes / 1_000_000.0))

/**
 * The papers part of a payment's or request's page: a heading, each paper, a warning when a bill is needed and missing
 * ([missingBillOver]: the amount above which one is needed), and adding one ([onAdd]: null when this person may not).
 * [fromRequest]: the request's papers shown with a payment that pays it.
 */
@Composable
internal fun paperRows(papers: List<FinanceDocument>, fromRequest: List<FinanceDocument> = emptyList(), missingBillOver: String? = null,
                       busy: Boolean, onPaper: (String) -> Unit, onAdd: (() -> Unit)?): List<ClassicRow> {
    if (papers.isEmpty() && fromRequest.isEmpty() && missingBillOver == null && onAdd == null) return emptyList()
    val open = stringResource(R.string.org_open)
    // The words each paper is said with, looked up once here (the rows are made outside the screen's drawing).
    val kinds = FinanceDocument.KINDS.associateWith { paperKind(it) }
    val pdf = stringResource(R.string.finance_paper_pdf)
    val photo = stringResource(R.string.finance_paper_photo)
    val fromTheRequestWords = stringResource(R.string.finance_paper_from_request)
    val sizes = (papers + fromRequest).associate { it.id to sizeWords(it.size) }
    val added = (papers + fromRequest).associate { d ->
        d.id to d.addedByName.ifBlank { null }?.let { stringResource(R.string.finance_paper_added, it, Dates.shown(d.addedOn)) }
    }
    return buildList {
        add(ClassicRow.Heading("h-papers", stringResource(R.string.finance_papers)))
        missingBillOver?.let { add(ClassicRow.Line("bill-missing", stringResource(R.string.finance_bill_missing, it), error = true)) }
        fun item(d: FinanceDocument, fromTheRequest: Boolean) = ClassicRow.Item("paper-${d.id}",
            listOfNotNull(kinds[d.kind] ?: kinds.getValue(FinanceDocument.OTHER), if (d.isPdf) pdf else photo, sizes[d.id]).joinToString(", "),
            listOfNotNull(if (fromTheRequest) fromTheRequestWords else null, added[d.id]).joinToString(" "),
            open) { onPaper(d.id) }
        papers.forEach { add(item(it, false)) }
        fromRequest.forEach { add(item(it, true)) }
        if (papers.isEmpty() && fromRequest.isEmpty()) add(ClassicRow.Line("papers-none", stringResource(R.string.finance_papers_none), tone = ClassicRow.EMPTY))
        onAdd?.let { add(ClassicRow.Action("paper-add", stringResource(R.string.finance_paper_add), enabled = !busy, onClick = it)) }
    }
}

/** What was chosen to add: the file, its type and its name. */
private class Chosen(val bytes: ByteArray, val type: String, val name: String)

/**
 * Adding a paper: what it is (a bill to a payment, a quotation to a request first: [kind]), then a photo taken or
 * chosen, or a PDF file. Saved as soon as it is chosen ([onAdd]); [busy] while saving.
 */
@Composable
internal fun AddPaperPage(title: String, kind: String, busy: Boolean, notice: Notice?, onAdd: (kind: String, type: String, name: String, bytes: ByteArray) -> Unit,
                          onCancel: () -> Unit,
                          /** Another page's heading, without choosing what kind of paper it is (a file sent with a notice response). */
                          heading: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosenKind by rememberSaveable { mutableStateOf(kind) }
    var working by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }
    BackHandler(enabled = !busy && !working, onBack = onCancel)
    fun use(read: suspend () -> Chosen?, failed: Int) {
        working = true
        problem = null
        scope.launch {
            val chosen = withContext(Dispatchers.IO) { runCatching { read() }.getOrNull() }
            working = false
            if (chosen == null) problem = failed else onAdd(chosenKind, chosen.type, chosen.name, chosen.bytes)
        }
    }
    fun photo(uri: Uri?) {
        if (uri != null) use({ ReceiptImage.shrink(context, uri)?.let { Chosen(it, FinanceDocuments.JPEG, "photo.jpg") } }, R.string.finance_receipt_failed)
    }
    val choosePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo(it) }
    val cameraFile = remember { ReceiptImage.cameraFile(context) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) photo(ReceiptImage.uriOf(context, cameraFile)) }
    val choosePdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            working = true
            problem = null
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { readPdf(context, uri) }.getOrNull() }
                working = false
                when {
                    result == null -> problem = R.string.finance_paper_pdf_failed
                    result.bytes.size > FinanceDocuments.MAX_PDF -> problem = R.string.finance_paper_pdf_too_big
                    !FinanceDocuments.looksLikePdf(result.bytes) -> problem = R.string.finance_paper_not_pdf
                    else -> onAdd(chosenKind, result.type, result.name, result.bytes)
                }
            }
        }
    }
    Page(top = { FinanceHeading(heading ?: stringResource(R.string.finance_paper_add)) }) {
        StatusText(title, isError = false, Modifier.padding(horizontal = 4.dp))
        if (heading == null) Section {
            Column(Modifier.padding(16.dp)) {
                DropDownChoice(stringResource(R.string.finance_paper_what), FinanceDocument.KINDS.map { it to paperKind(it) }, chosenKind,
                    enabled = !busy && !working) { chosenKind = it }
                Text(stringResource(R.string.finance_paper_kinds_help), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp))
            }
        }
        val status = when {
            busy -> stringResource(R.string.finance_paper_saving)
            working -> stringResource(R.string.working)
            problem != null -> stringResource(problem!!)
            notice != null -> notice.spoken()
            else -> null
        }
        status?.let { StatusText(it, isError = problem != null || notice?.isError == true, Modifier.padding(horizontal = 4.dp)) }
        val enabled = !busy && !working
        Button(onClick = { runCatching { takePhoto.launch(ReceiptImage.uriOf(context, cameraFile)) } }, enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_receipt_take)) }
        OutlinedButton(onClick = { choosePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_receipt_choose)) }
        OutlinedButton(onClick = { choosePdf.launch(arrayOf(FinanceDocuments.PDF)) }, enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_paper_choose_pdf)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** The PDF at [uri], with its name; read whole, as it is kept exactly (refused above [FinanceDocuments.MAX_PDF]). */
private fun readPdf(context: Context, uri: Uri): Chosen? {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: "document.pdf"
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        // Stops soon after the limit, so a file too big is known without reading all of it.
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (total <= FinanceDocuments.MAX_PDF) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            total += n
        }
        out.toByteArray()
    } ?: return null
    return Chosen(bytes, FinanceDocuments.PDF, name.take(200))
}

/** The pages of a PDF as pictures, at most [most] of them, and how many it has; nothing when it cannot be opened. */
private fun pdfPages(file: File, most: Int): Pair<List<Bitmap>, Int> = runCatching {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { pdf ->
            (0 until minOf(pdf.pageCount, most)).map { i ->
                pdf.openPage(i).use { page ->
                    val width = 1200
                    val height = (width.toFloat() * page.height / page.width).toInt().coerceIn(1, 3000)
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            } to pdf.pageCount
        }
    }
}.getOrDefault(emptyList<Bitmap>() to 0)

/** Pages shown of a PDF; a longer one is opened in another app for the rest. */
private const val PAGES_SHOWN = 10

/**
 * One paper: the photo or the PDF's pages, its words read aloud on request (a photo, or each page of a PDF), opened
 * in another app or shared, and removed by those who may ([onRemove], asked to be sure).
 */
@Composable
internal fun PaperPage(orgId: String, d: FinanceDocument, title: String, source: FinanceDocumentsSource, busy: Boolean, notice: Notice?,
                       onRemove: (() -> Unit)?, onBack: () -> Unit,
                       /** Where the file comes from, when it is not a finance paper (a file sent with a notice response), and its heading. */
                       load: (suspend () -> Result<ByteArray>)? = null, heading: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bytes by remember(d.id) { mutableStateOf<ByteArray?>(null) }
    var failed by remember(d.id) { mutableStateOf(false) }
    var pages by remember(d.id) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var pageCount by remember(d.id) { mutableStateOf(0) }
    var words by remember(d.id) { mutableStateOf<List<String>?>(null) }
    var reading by remember { mutableStateOf(false) }
    var readProblem by remember { mutableStateOf<Int?>(null) }
    var removing by remember { mutableStateOf(false) }
    val file = remember(d.id) { File(File(context.cacheDir, "shared").apply { mkdirs() }, fileName(d)) }
    BackHandler(enabled = !busy, onBack = onBack)
    LaunchedEffect(d.id) {
        (load?.invoke() ?: source.file(orgId, d)).fold({ b ->
            bytes = b
            if (d.isPdf) withContext(Dispatchers.IO) {
                file.writeBytes(b)
                pdfPages(file, PAGES_SHOWN).let { (shown, count) -> pages = shown; pageCount = count }
            }
        }, { failed = true })
    }
    Page(top = { FinanceHeading(heading ?: paperKind(d.kind)) }) {
        StatusText(title, isError = false, Modifier.padding(horizontal = 4.dp))
        StatusText(listOfNotNull(if (d.isPdf) d.name else null, sizeWords(d.size),
            d.addedByName.ifBlank { null }?.let { stringResource(R.string.finance_paper_added, it, Dates.shown(d.addedOn)) }).joinToString(". "),
            isError = false, Modifier.padding(horizontal = 4.dp))
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), isError = notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        val b = bytes
        when {
            failed -> StatusText(stringResource(R.string.finance_paper_cannot_open), isError = true, Modifier.padding(horizontal = 4.dp))
            b == null -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            else -> {
                // What it shows: the photo, or the PDF's pages, each said as "Page 1 of 3".
                if (!d.isPdf) {
                    val image = remember(b) { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }
                    image?.let { Image(it, contentDescription = stringResource(R.string.finance_paper_picture, paperKind(d.kind)), modifier = Modifier.fillMaxWidth()) }
                } else {
                    if (pageCount == 0) StatusText(stringResource(R.string.finance_paper_pdf_no_pages), isError = false, Modifier.padding(horizontal = 4.dp))
                    pages.forEachIndexed { i, page ->
                        Image(page.asImageBitmap(), contentDescription = stringResource(R.string.finance_paper_page, i + 1, pageCount),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    }
                    if (pageCount > pages.size) StatusText(stringResource(R.string.finance_paper_more_pages, pages.size, pageCount),
                        isError = false, Modifier.padding(horizontal = 4.dp))
                }
                // Its words, read on the phone, so a blind person hears what the paper says.
                if (words == null && (!d.isPdf || pages.isNotEmpty())) {
                    OutlinedButton(onClick = {
                        reading = true
                        readProblem = null
                        scope.launch {
                            val images = if (d.isPdf) withContext(Dispatchers.Default) { pages.map { jpeg(it) } } else listOf(b)
                            val read = mutableListOf<String>()
                            for ((i, image) in images.withIndex()) {
                                when (val result = ReceiptText.read(image)) {
                                    is ReceiptText.Result.Read -> {
                                        if (d.isPdf) read += context.getString(R.string.finance_paper_page, i + 1, pageCount)
                                        read += ReceiptReading.readable(result.lines)
                                    }
                                    is ReceiptText.Result.Problem -> if (images.size == 1) readProblem = result.message
                                }
                            }
                            if (read.isNotEmpty()) words = read else if (readProblem == null) readProblem = R.string.finance_read_nothing
                            reading = false
                        }
                    }, enabled = !reading, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_read_text_button)) }
                }
                when {
                    reading -> StatusText(stringResource(R.string.finance_read_working), isError = false, Modifier.padding(horizontal = 4.dp))
                    readProblem != null -> StatusText(stringResource(readProblem!!), isError = true, Modifier.padding(horizontal = 4.dp))
                }
                words?.let { lines ->
                    SectionTitle(stringResource(R.string.finance_read_all_text))
                    // One line each, so a screen reader goes through it line by line.
                    Section { Column(Modifier.padding(16.dp)) { lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) } } }
                }
                if (d.isPdf) OutlinedButton(onClick = { openElsewhere(context, file, d) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.finance_paper_open_elsewhere))
                }
                OutlinedButton(onClick = { share(context, file, b, d) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.finance_paper_share))
                }
            }
        }
        if (onRemove != null) {
            if (!removing) OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.finance_paper_remove))
            } else {
                StatusText(stringResource(R.string.finance_paper_remove_ask), isError = true, Modifier.padding(horizontal = 4.dp))
                Button(onClick = { removing = false; onRemove() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.finance_paper_remove_yes))
                }
                OutlinedButton(onClick = { removing = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_remove_no)) }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_paper_back)) }
    }
}

private fun jpeg(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()

/** A safe file name for [d] in the app's own cache ("bill-ab12.pdf"). */
private fun fileName(d: FinanceDocument): String = "${d.kind}-${d.id.take(8)}." + if (d.isPdf) "pdf" else "jpg"

private fun openElsewhere(context: Context, file: File, d: FinanceDocument) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(ReceiptImage.uriOf(context, file), d.type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (_: ActivityNotFoundException) {
        share(context, file, null, d)
    }
}

private fun share(context: Context, file: File, bytes: ByteArray?, d: FinanceDocument) {
    runCatching {
        if (bytes != null && !file.exists()) file.writeBytes(bytes)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(d.type)
            .putExtra(Intent.EXTRA_STREAM, ReceiptImage.uriOf(context, file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }
}
