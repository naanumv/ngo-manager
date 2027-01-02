package mv.mns.ngo.ui.finance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.ReceiptReading
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Receipt photos (owner, 2026-10-27, option A): shrunk on the phone to a readable picture of at
 * most about [LIMIT] bytes and kept in the database with the entry, so the free plan is enough.
 */
object ReceiptImage {
    /** Comfortably under the database's 1 MB per record. */
    const val LIMIT = 300_000

    /** The photo at [uri] as a JPEG of at most [LIMIT] bytes, its long side at most 1600 pixels; null when it cannot be read. */
    fun shrink(context: Context, uri: Uri): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3200) sample *= 2
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        var bitmap = scaled(decoded, 1600)
        var quality = 75
        var fitting: ByteArray? = null
        // Still too big: a little lower quality first, then smaller; never below a readable size.
        while (fitting == null && maxOf(bitmap.width, bitmap.height) >= 400) {
            val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
            if (bytes.size <= LIMIT) fitting = bytes
            else if (quality > 45) quality -= 10
            else { bitmap = scaled(bitmap, (maxOf(bitmap.width, bitmap.height) * 0.8).toInt()); quality = 70 }
        }
        fitting
    }.getOrNull()

    private fun scaled(b: Bitmap, longSide: Int): Bitmap {
        val long = maxOf(b.width, b.height)
        if (long <= longSide) return b
        val ratio = longSide.toFloat() / long
        return Bitmap.createScaledBitmap(b, (b.width * ratio).toInt().coerceAtLeast(1), (b.height * ratio).toInt().coerceAtLeast(1), true)
    }

    /** Where a photo taken with the camera is put first (the app's own cache, shared with the camera app only). */
    fun cameraFile(context: Context): File = File(context.cacheDir, "shared").apply { mkdirs() }.let { File(it, "receipt.jpg") }

    fun uriOf(context: Context, file: File): Uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
}

/** A receipt chosen in the form: a new photo, or the one saved before taken off. */
sealed interface ReceiptChange {
    data class New(val bytes: ByteArray) : ReceiptChange
    data object Removed : ReceiptChange
}

/**
 * The receipt part of an entry form: whether there is one, and buttons to take a photo of it,
 * choose one (a screenshot of the bank's transfer receipt, for example), or take it off. A new photo can fill
 * the form ([onRead], owner, 2026-11-10): its text is read on the phone and what it says is shown to confirm;
 * [autoRead]: a receipt shared into the app is read at once, so recording takes seconds.
 */
@Composable
internal fun ReceiptPicker(hadOne: Boolean, change: ReceiptChange?, enabled: Boolean, onChange: (ReceiptChange?) -> Unit,
                           onRead: ((ReceiptReading.Found, List<String>) -> Unit)? = null, autoRead: Boolean = false,
                           onAutoRead: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var readProblem by remember { mutableStateOf<Int?>(null) }
    fun readIt(bytes: ByteArray) {
        val done = onRead ?: return
        reading = true
        readProblem = null
        scope.launch {
            when (val result = ReceiptText.read(bytes)) {
                is ReceiptText.Result.Read -> done(ReceiptReading.read(result.lines), ReceiptReading.readable(result.lines))
                is ReceiptText.Result.Problem -> readProblem = result.message
            }
            reading = false
        }
    }
    // Once per form (the form keeps that it was done: this part leaves the screen while the preview is shown, and
    // reading again on coming back kept reopening the preview, owner, 2026-11-10).
    LaunchedEffect(Unit) {
        val bytes = (change as? ReceiptChange.New)?.bytes
        if (autoRead && bytes != null) { onAutoRead(); readIt(bytes) }
    }
    fun use(uri: Uri?) {
        if (uri == null) return
        working = true
        failed = false
        scope.launch {
            val bytes = withContext(Dispatchers.Default) { ReceiptImage.shrink(context, uri) }
            working = false
            if (bytes == null) failed = true else onChange(ReceiptChange.New(bytes))
        }
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { use(it) }
    val cameraFile = remember { ReceiptImage.cameraFile(context) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) use(ReceiptImage.uriOf(context, cameraFile)) }
    val has = change is ReceiptChange.New || (hadOne && change != ReceiptChange.Removed)
    Section {
        StatusText(stringResource(when {
            working -> R.string.finance_receipt_working
            reading -> R.string.finance_read_working
            failed -> R.string.finance_receipt_failed
            readProblem != null -> readProblem!!
            change is ReceiptChange.New -> R.string.finance_receipt_added
            has -> R.string.finance_receipt_kept
            else -> R.string.finance_receipt_none
        }), isError = failed || readProblem != null, Modifier.padding(16.dp))
        val newPhoto = (change as? ReceiptChange.New)?.bytes
        if (onRead != null && newPhoto != null) {
            Button(onClick = { readIt(newPhoto) }, enabled = enabled && !working && !reading,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp)) { Text(stringResource(R.string.finance_read_button)) }
        }
        OutlinedButton(onClick = { runCatching { take.launch(ReceiptImage.uriOf(context, cameraFile)) } }, enabled = enabled && !working,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp)) { Text(stringResource(R.string.finance_receipt_take)) }
        OutlinedButton(onClick = { choose.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = enabled && !working,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp)) { Text(stringResource(R.string.finance_receipt_choose)) }
        if (has) {
            OutlinedButton(onClick = { onChange(if (hadOne) ReceiptChange.Removed else null) }, enabled = enabled && !working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp)) { Text(stringResource(R.string.finance_receipt_remove)) }
        }
    }
}

/** An entry's receipt: the photo for those who see it, and sharing it (to look closer, or to send it on). */
@Composable
internal fun ReceiptPage(orgId: String, entryId: String, title: String, source: FinanceSource, onBack: () -> Unit) {
    val context = LocalContext.current
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    var failed by remember { mutableStateOf(false) }
    // The receipt's own words, read on the phone, so a blind person hears what the photo says (owner, 2026-11-10).
    var text by remember { mutableStateOf<List<String>?>(null) }
    var reading by remember { mutableStateOf(false) }
    var readProblem by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(entryId) { source.receipt(orgId, entryId).fold({ bytes = it }, { failed = true }) }
    Page(top = { FinanceHeading(stringResource(R.string.finance_receipt)) }) {
        StatusText(title, isError = false, Modifier.padding(horizontal = 4.dp))
        val b = bytes
        when {
            failed -> StatusText(stringResource(R.string.finance_receipt_cannot_open), isError = true, Modifier.padding(horizontal = 4.dp))
            b == null -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            else -> {
                val image = remember(b) { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }
                image?.let { Image(it, contentDescription = stringResource(R.string.finance_receipt_photo), modifier = Modifier.fillMaxWidth()) }
                if (text == null) {
                    OutlinedButton(onClick = {
                        reading = true
                        readProblem = null
                        scope.launch {
                            when (val result = ReceiptText.read(b)) {
                                is ReceiptText.Result.Read -> text = ReceiptReading.readable(result.lines)
                                is ReceiptText.Result.Problem -> readProblem = result.message
                            }
                            reading = false
                        }
                    }, enabled = !reading, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_read_text_button)) }
                }
                when {
                    reading -> StatusText(stringResource(R.string.finance_read_working), isError = false, Modifier.padding(horizontal = 4.dp))
                    readProblem != null -> StatusText(stringResource(readProblem!!), isError = true, Modifier.padding(horizontal = 4.dp))
                }
                text?.let { lines ->
                    // Said when the reading is done, with how much was read and that it is not checked (reviewer, build 306).
                    StatusText(pluralStringResource(R.plurals.finance_read_done, lines.size, lines.size) + " " +
                        stringResource(R.string.finance_read_may_be_wrong), isError = false, Modifier.padding(horizontal = 4.dp))
                    SectionTitle(stringResource(R.string.finance_read_all_text))
                    // One line each, so a screen reader can go through the receipt line by line.
                    Section { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
                        lines.forEach { Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge) }
                    } }
                }
                OutlinedButton(onClick = {
                    runCatching {
                        val file = File(File(context.cacheDir, "shared").apply { mkdirs() }, "receipt-$entryId.jpg").apply { writeBytes(b) }
                        context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("image/jpeg").putExtra(android.content.Intent.EXTRA_STREAM, ReceiptImage.uriOf(context, file))
                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                    }
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_receipt_share)) }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_back_to_entry)) }
    }
}
