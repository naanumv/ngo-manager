package mv.mns.ngo.ui.members

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.PersonSignature
import mv.mns.ngo.data.SignaturesSource
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.spoken
import java.io.ByteArrayOutputStream

/**
 * One's signature, in My profile (owner, 2026-12-20): drawn with a finger, or a photo of it signed on white paper (the way
 * for those who do not see the screen, or prefer their pen). It waits until one who manages access approves it; then the
 * documents this person signs carry it.
 */
@Composable
internal fun MySignatureSection(orgId: String, name: String, actor: Actor, source: SignaturesSource = SignaturesSource()) {
    var mine by remember(orgId) { mutableStateOf<PersonSignature?>(null) }
    LaunchedEffect(orgId) { source.watchMine(orgId, actor.email).collect { a -> a.getOrNull().let { mine = it } } }
    var drawing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    fun save(png: ByteArray?) {
        if (png == null) { notice = Notice(R.string.signature_failed); return }
        busy = true; notice = null
        scope.launch {
            notice = when (val r = source.save(orgId, actor.email, name, png, actor)) {
                ActionResult.Done -> { drawing = false; Notice(R.string.signature_sent, isError = false) }
                is ActionResult.Problem -> Notice(r.message, args = r.args)
            }
            busy = false
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { save(withContext(Dispatchers.Default) { signatureFromPhoto(context, uri) }) }
    }
    SectionTitle(stringResource(R.string.signature_heading))
    val paragraph = Modifier.padding(horizontal = 4.dp)
    val shown = mine
    if (shown != null && shown.image.isNotEmpty()) {
        val picture = remember(shown.image.contentHashCode()) { BitmapFactory.decodeByteArray(shown.image, 0, shown.image.size)?.asImageBitmap() }
        val said = stringResource(if (shown.approved) R.string.signature_approved else R.string.signature_waiting)
        picture?.let {
            Image(it, contentDescription = said, modifier = Modifier.fillMaxWidth().height(90.dp).background(Color.White).padding(8.dp))
        }
        StatusText(said, isError = false, paragraph)
    } else Text(stringResource(R.string.signature_none), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
    if (drawing) {
        SignaturePad(enabled = !busy, onDone = { save(it) }, onCancel = { drawing = false })
    } else {
        OutlinedButton(onClick = { notice = null; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.signature_photo)) }
        OutlinedButton(onClick = { notice = null; drawing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.signature_draw))
        }
        if (shown != null) OutlinedButton(onClick = {
            busy = true
            scope.launch { notice = (source.remove(orgId, actor.email) as? ActionResult.Problem)?.let { Notice(it.message) }; busy = false }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.signature_remove)) }
    }
    notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
}

/**
 * A white box to sign in with a finger; Done makes it a picture (only the strokes, the rest see-through). With TalkBack on,
 * a double tap and hold passes the finger's movement to the box (TalkBack's own way; apps cannot turn exploring off), and
 * the phone gives a short tick as each stroke starts and ends, so a blind person signs on the screen too.
 */
@Composable
private fun SignaturePad(enabled: Boolean, onDone: (ByteArray?) -> Unit, onCancel: () -> Unit) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    BackHandler(onBack = onCancel)
    val described = stringResource(R.string.signature_pad)
    Section {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { context -> SignatureView(context, described) { strokes.add(it) } },
            update = { view -> view.enabledNow = enabled; view.strokes = strokes.toList() },
            modifier = Modifier.fillMaxWidth().height(200.dp).border(1.dp, Color.Gray).onSizeChanged { size = it })
    }
    OutlinedButton(onClick = { strokes.clear() }, enabled = enabled && strokes.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.signature_clear)) }
    Button(onClick = { onDone(signatureFromStrokes(strokes.toList(), size)) }, enabled = enabled && strokes.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.signature_use)) }
    OutlinedButton(onClick = onCancel, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
}

/** Android's own view for signing: it draws the strokes, and ticks as each starts and ends. */
private class SignatureView(context: Context, private val described: String, private val onStroke: (List<Offset>) -> Unit) : android.view.View(context) {
    var enabledNow = true
    var strokes: List<List<Offset>> = emptyList()
        set(value) { field = value; invalidate() }
    private var current = mutableListOf<Offset>()
    private val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK; strokeWidth = 5f; style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
    }

    init {
        setBackgroundColor(android.graphics.Color.WHITE)
        contentDescription = described
        isFocusable = true
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (!enabledNow) return false
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                current = mutableListOf(Offset(event.x, event.y))
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            }
            android.view.MotionEvent.ACTION_MOVE -> { current.add(Offset(event.x, event.y)); invalidate() }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                if (current.size > 1) onStroke(current.toList())
                current = mutableListOf()
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        (strokes + listOf(current)).filter { it.size > 1 }.forEach { line ->
            val path = android.graphics.Path().apply { moveTo(line.first().x, line.first().y); line.drop(1).forEach { lineTo(it.x, it.y) } }
            canvas.drawPath(path, ink)
        }
    }
}

/** The strokes drawn, as a small PNG cut to the signature, see-through around it. */
internal fun signatureFromStrokes(strokes: List<List<Offset>>, size: IntSize): ByteArray? = runCatching {
    if (strokes.isEmpty() || size.width <= 0) return null
    val all = strokes.flatten()
    val left = all.minOf { it.x } - 8f; val top = all.minOf { it.y } - 8f
    val width = (all.maxOf { it.x } + 8f - left).toInt().coerceAtLeast(1); val height = (all.maxOf { it.y } + 8f - top).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK; strokeWidth = 5f; style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
    }
    strokes.filter { it.size > 1 }.forEach { line ->
        val path = android.graphics.Path().apply { moveTo(line.first().x - left, line.first().y - top); line.drop(1).forEach { lineTo(it.x - left, it.y - top) } }
        canvas.drawPath(path, paint)
    }
    small(bitmap)
}.getOrNull()

/**
 * A photo of a signature on white paper, as a small PNG: the paper made see-through and the ink kept dark, so it sits on
 * any document's line as if signed there.
 */
internal fun signatureFromPhoto(context: Context, uri: Uri): ByteArray? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 900) sample *= 2
    val photo = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        ?: return null
    val w = photo.width; val h = photo.height
    val pixels = IntArray(w * h).also { photo.getPixels(it, 0, w, 0, 0, w, h) }
    // Ink: clearly darker than the paper around it; the rest becomes see-through.
    val light = pixels.map { (android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it)) / 3 }
    val paper = light.sorted()[light.size * 3 / 4]
    val ink = (paper * 0.65).toInt()
    for (i in pixels.indices) pixels[i] = if (light[i] < ink) android.graphics.Color.argb(255, 20, 20, 30) else android.graphics.Color.TRANSPARENT
    val inked = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    // Cut to the ink, so no paper is left around it.
    val xs = (0 until w).filter { x -> (0 until h).any { y -> pixels[y * w + x] != android.graphics.Color.TRANSPARENT } }
    val ys = (0 until h).filter { y -> (0 until w).any { x -> pixels[y * w + x] != android.graphics.Color.TRANSPARENT } }
    if (xs.isEmpty() || ys.isEmpty()) return null
    small(Bitmap.createBitmap(inked, xs.first(), ys.first(), xs.last() - xs.first() + 1, ys.last() - ys.first() + 1))
}.getOrNull()

/** At most 600 points wide, as a PNG small enough to keep. */
private fun small(bitmap: Bitmap): ByteArray? {
    val scale = 600f / bitmap.width
    val sized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, 600, (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
    return ByteArrayOutputStream().also { sized.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray().takeIf { it.size <= PersonSignature.LIMIT }
}

/**
 * Signatures, for those who approve them (Menu): waiting ones first, each seen as a picture and said by whose it is,
 * approved or taken off. Only an approved signature goes on documents.
 */
@Composable
fun SignaturesArea(orgId: String, myName: String, actor: Actor, onBack: () -> Unit, source: SignaturesSource = SignaturesSource()) {
    var all by remember(orgId) { mutableStateOf<List<PersonSignature>?>(null) }
    LaunchedEffect(orgId) { source.watchAll(orgId, approvedOnly = false).collect { a -> all = a.getOrNull() ?: all ?: emptyList() } }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    mv.mns.ngo.ui.Page(top = { Heading(stringResource(R.string.signatures_heading)) }) {
        Text(stringResource(R.string.signatures_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        val list = all
        when {
            list == null -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            list.isEmpty() -> Text(stringResource(R.string.signatures_none), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            else -> list.forEach { s ->
                androidx.compose.runtime.key(s.email) {
                    val whose = s.name.ifBlank { s.email }
                    val said = stringResource(if (s.approved) R.string.signatures_approved_of else R.string.signatures_waiting_of, whose)
                    Section {
                        val picture = remember(s.image.contentHashCode()) { BitmapFactory.decodeByteArray(s.image, 0, s.image.size)?.asImageBitmap() }
                        picture?.let { Image(it, contentDescription = said, modifier = Modifier.fillMaxWidth().height(80.dp).background(Color.White).padding(8.dp)) }
                        Text(said, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        if (!s.approved) Button(onClick = {
                            busy = true
                            scope.launch {
                                notice = when (val r = source.approve(orgId, s.email, myName, actor)) {
                                    ActionResult.Done -> Notice(R.string.signatures_approved, isError = false)
                                    is ActionResult.Problem -> Notice(r.message, args = r.args)
                                }
                                busy = false
                            }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp)) {
                            Text(stringResource(R.string.signatures_approve, whose))
                        }
                        OutlinedButton(onClick = {
                            busy = true
                            scope.launch { notice = (source.remove(orgId, s.email) as? ActionResult.Problem)?.let { Notice(it.message) }; busy = false }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp)) {
                            Text(stringResource(R.string.signatures_take_off, whose))
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.menu_back)) }
    }
}
