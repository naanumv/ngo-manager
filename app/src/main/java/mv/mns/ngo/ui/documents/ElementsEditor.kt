package mv.mns.ngo.ui.documents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.DesignElement
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.TextInput
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Designing on the page (owner, 2026-12-20: "draw something, write something, anywhere; every font and formatting, as
 * other design tools do; usable and beautiful for everyone, and for screen readers"). The page as it prints: those who
 * see it tap a part to choose it, drag it to move it, and drag its corner to size it. The same parts are a list under it,
 * each said in words (what it is, where, how big) with buttons to move, size, change or take it off, so nothing needs
 * the page picture. Saved after each change ([onElements], the whole list), never during a drag.
 */
@Composable
fun ElementsEditor(design: DocDesign, look: OrgLook, orgName: String, enabled: Boolean, body: DocumentPdf.Writer.() -> Unit,
                   onElements: (List<DesignElement>) -> Unit) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    var elements by remember(design.elements) { mutableStateOf(design.elements) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    // Undo and redo (redesign stage 6): the parts as they were before each change, the last 30.
    var undone by remember { mutableStateOf(listOf<List<DesignElement>>()) }
    var redone by remember { mutableStateOf(listOf<List<DesignElement>>()) }
    var historySaid by remember { mutableStateOf<Int?>(null) }
    fun keep(list: List<DesignElement>) { elements = list.map { it.placed() }; onElements(elements) }
    fun save(list: List<DesignElement>) {
        undone = (undone + listOf(elements)).takeLast(UNDO_STEPS); redone = emptyList(); historySaid = null
        keep(list)
    }
    fun change(e: DesignElement) = save(elements.map { if (it.id == e.id) e else it })
    // Drawing with a finger on the page itself, the page picture under it; becomes one part, moved and sized like the rest.
    var drawingNew by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    if (drawingNew) {
        DrawingPad(picture, enabled, onDone = { e -> e?.let { save(elements + it); chosen = it.id }; drawingNew = false })
        return
    }
    editing?.let { id -> elements.firstOrNull { it.id == id } }?.let { e ->
        val at = elements.indexOfFirst { it.id == e.id }
        // Layers: later parts are drawn over earlier ones.
        fun moveTo(to: Int) = save(elements.toMutableList().apply { add(to, removeAt(at)) })
        ElementPage(e, enabled, onChange = { change(it) }, onRemove = { save(elements.filter { it.id != e.id }); editing = null; chosen = null },
            onDone = { editing = null }, layer = at + 1, layers = elements.size,
            onForward = if (at < elements.size - 1) ({ moveTo(at + 1) }) else null,
            onBackward = if (at > 0) ({ moveTo(at - 1) }) else null)
        return
    }
    SectionTitle(stringResource(R.string.elements_heading))
    Text(stringResource(R.string.elements_about), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
    // The page, live: drawn again after each change, a drag shown as an outline until it ends.
    val shown = design.copy(elements = elements)
    LaunchedEffect(shown, look, orgName, rtl) {
        picture = withContext(Dispatchers.Default) { runCatching { DocumentPdf.firstPage(look, shown, orgName, rtl, scale = 1.2f, body = body).asImageBitmap() }.getOrNull() }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var dragging by remember { mutableStateOf<DesignElement?>(null) }
    val said = stringResource(R.string.elements_page_said, elements.size)
    Box(Modifier.fillMaxWidth().aspectRatio(DesignElement.PAGE_W / DesignElement.PAGE_H).onSizeChanged { size = it }
        .semantics { contentDescription = said }
        .pointerInput(elements, enabled) {
            if (!enabled) return@pointerInput
            detectTapGestures { at -> chosen = hit(elements, at, size)?.id }
        }
        .pointerInput(elements, enabled, chosen) {
            if (!enabled) return@pointerInput
            var resizing = false
            detectDragGestures(
                onDragStart = { at ->
                    val scale = size.width / DesignElement.PAGE_W
                    val sel = elements.firstOrNull { it.id == chosen }
                    // From the chosen part's corner: sizing it; anywhere on a part: moving it.
                    resizing = sel != null && Offset((sel.x + sel.w) * scale, (sel.y + sel.h) * scale).minus(at).getDistance() < 48f
                    val e = if (resizing) sel else hit(elements, at, size)
                    chosen = e?.id; dragging = e
                },
                onDrag = { change, by ->
                    change.consume()
                    val scale = size.width / DesignElement.PAGE_W
                    dragging = dragging?.let { d ->
                        if (resizing) d.copy(w = (d.w + by.x / scale).coerceAtLeast(4f), h = (d.h + by.y / scale).coerceAtLeast(if (d.kind == DesignElement.LINE) 0f else 4f))
                        else d.copy(x = d.x + by.x / scale, y = d.y + by.y / scale)
                    }
                },
                onDragEnd = { dragging?.let { change(it) }; dragging = null },
                onDragCancel = { dragging = null })
        }) {
        picture?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        Canvas(Modifier.fillMaxSize()) {
            val scale = this.size.width / DesignElement.PAGE_W
            (dragging ?: elements.firstOrNull { it.id == chosen })?.let { e ->
                drawRect(Color(0xFF1F4FA8), Offset(e.x * scale, e.y * scale), Size(maxOf(e.w, 2f) * scale, maxOf(e.h, 2f) * scale), style = Stroke(3f))
                drawCircle(Color(0xFF1F4FA8), 12f, Offset((e.x + e.w) * scale, (e.y + e.h) * scale))
            }
        }
    }
    // Undo and Redo, each saying what it did.
    if (undone.isNotEmpty() || redone.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { redone = redone + listOf(elements); keep(undone.last()); undone = undone.dropLast(1); historySaid = R.string.elements_undone },
                enabled = enabled && undone.isNotEmpty(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.elements_undo)) }
            OutlinedButton(onClick = { undone = undone + listOf(elements); keep(redone.last()); redone = redone.dropLast(1); historySaid = R.string.elements_redone },
                enabled = enabled && redone.isNotEmpty(), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.elements_redo)) }
        }
        historySaid?.let { mv.mns.ngo.ui.StatusText(stringResource(it), isError = false, Modifier.padding(horizontal = 4.dp)) }
    }
    // The parts in words, each with its buttons.
    elements.forEachIndexed { i, e ->
        androidx.compose.runtime.key(e.id) {
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(elementWords(e, i + 1), style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { chosen = e.id; editing = e.id }, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.elements_change))
                        }
                        OutlinedButton(onClick = { save(elements.filter { it.id != e.id }) }, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.elements_remove))
                        }
                    }
                }
            }
        }
    }
    // Adding a part: it starts near the middle of the page, chosen, and opens to be filled in.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.Default) { elementPicture(context, uri) }
            if (bytes != null) { val e = DesignElement(DesignElement.newId(), DesignElement.PICTURE, 220f, 360f, 150f, 110f, picture = bytes); save(elements + e); chosen = e.id }
        }
    }
    val wordsSample = stringResource(R.string.elements_new_words)
    if (elements.size < DesignElement.MOST) Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fun add(e: DesignElement) { save(elements + e); chosen = e.id; editing = e.id }
            // A toolbar of what can be added, side by side and wrapping (reviewer, 2026-12-27: not a column of large
            // buttons); words first, as most often used. Each button says in full what it adds.
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val tools = listOf<Pair<Int, () -> Unit>>(
                    R.string.elements_add_words to { add(DesignElement(DesignElement.newId(), DesignElement.TEXT, 150f, 380f, 300f, 40f, text = wordsSample)) },
                    R.string.elements_add_line to { add(DesignElement(DesignElement.newId(), DesignElement.LINE, 150f, 420f, 300f, 0f)) },
                    R.string.elements_add_box to { add(DesignElement(DesignElement.newId(), DesignElement.BOX, 60f, 60f, 475f, 722f)) },
                    R.string.elements_add_circle to { add(DesignElement(DesignElement.newId(), DesignElement.CIRCLE, 247f, 350f, 100f, 100f)) },
                    R.string.elements_add_picture to { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    R.string.elements_add_drawing to { drawingNew = true })
                tools.forEachIndexed { i, (label, onAdd) ->
                    if (i == 0) Button(onClick = onAdd, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(label)) }
                    else androidx.compose.material3.FilledTonalButton(onClick = onAdd, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(label))
                    }
                }
            }
        }
    }
}

/** The topmost part under [at] (a point on the page picture of [size]). */
private fun hit(elements: List<DesignElement>, at: Offset, size: IntSize): DesignElement? {
    if (size.width == 0) return null
    val scale = size.width / DesignElement.PAGE_W
    val x = at.x / scale; val y = at.y / scale
    return elements.lastOrNull { e -> x in (e.x - 8f)..(e.x + e.w + 8f) && y in (e.y - 8f)..(e.y + maxOf(e.h, 4f) + 8f) }
}

/** "2. Words: Certificate of Merit, handwriting, 28 points. 150 from the left, 380 from the top, 300 wide, 40 high." */
@Composable
internal fun elementWords(e: DesignElement, number: Int): String {
    val what = when (e.kind) {
        DesignElement.TEXT -> stringResource(R.string.elements_words_said, e.text.lines().firstOrNull().orEmpty().take(60), fontWords(e.font), e.size.roundToInt())
        DesignElement.LINE -> stringResource(R.string.elements_line_said)
        DesignElement.BOX -> stringResource(R.string.elements_box_said)
        DesignElement.CIRCLE -> stringResource(R.string.elements_circle_said)
        DesignElement.DRAWING -> stringResource(R.string.elements_drawing_said)
        else -> stringResource(R.string.elements_picture_said)
    }
    val said = stringResource(R.string.elements_said, number, what, e.x.roundToInt(), e.y.roundToInt(), e.w.roundToInt(), e.h.roundToInt())
    return when (e.pages) {
        DesignElement.EVERY -> said + " " + stringResource(R.string.elements_pages_every_said)
        DesignElement.AFTER_FIRST -> said + " " + stringResource(R.string.elements_pages_after_said)
        else -> said
    }
}

@Composable
internal fun fontWords(font: String): String = stringResource(when (font) {
    Looks.SERIF -> R.string.font_serif
    Looks.SCRIPT -> R.string.font_script
    Looks.HANDWRITING -> R.string.font_handwriting
    Looks.CASUAL -> R.string.font_casual
    Looks.MONO -> R.string.font_mono
    else -> R.string.font_sans
})

/**
 * One part, changed: its words and how they look, or its line and fill; where it is and how big, each as a number
 * with buttons a little less and a little more (5 points; the page is 595 wide and 842 high).
 */
@Composable
private fun ElementPage(e: DesignElement, enabled: Boolean, onChange: (DesignElement) -> Unit, onRemove: () -> Unit, onDone: () -> Unit,
                        layer: Int = 1, layers: Int = 1, onForward: (() -> Unit)? = null, onBackward: (() -> Unit)? = null) {
    androidx.activity.compose.BackHandler(onBack = onDone)
    var text by remember(e.id) { mutableStateOf(e.text) }
    LaunchedEffect(text) { if (text != e.text) { kotlinx.coroutines.delay(800); onChange(e.copy(text = text.take(1000))) } }
    mv.mns.ngo.ui.members.Heading(stringResource(R.string.elements_change_heading))
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (e.kind == DesignElement.TEXT) {
                TextInput(text, { text = it }, stringResource(R.string.elements_words_field), kind = InputKind.Lines, enabled = enabled)
                DropDownChoice(stringResource(R.string.elements_font), Looks.FONTS.map { it to fontWords(it) }, e.font, enabled) { onChange(e.copy(font = it)) }
                DropDownChoice(stringResource(R.string.elements_size), listOf(9, 10, 11, 12, 14, 16, 18, 20, 24, 28, 32, 40, 48, 60, 72).map { it.toString() to it.toString() },
                    e.size.roundToInt().toString(), enabled) { onChange(e.copy(size = it.toFloat())) }
                CheckRow(stringResource(R.string.elements_bold), null, e.bold, enabled) { onChange(e.copy(bold = it)) }
                CheckRow(stringResource(R.string.elements_italic), null, e.italic, enabled) { onChange(e.copy(italic = it)) }
                DropDownChoice(stringResource(R.string.elements_align), listOf(DesignElement.START to stringResource(R.string.elements_align_start),
                    DesignElement.CENTRE to stringResource(R.string.elements_align_centre), DesignElement.END to stringResource(R.string.elements_align_end)),
                    e.align, enabled) { onChange(e.copy(align = it)) }
            }
            if (e.kind != DesignElement.PICTURE) ColourChoice(stringResource(if (e.kind == DesignElement.TEXT) R.string.elements_colour else R.string.elements_line_colour),
                e.colour, enabled) { onChange(e.copy(colour = it)) }
            if (e.kind in listOf(DesignElement.LINE, DesignElement.BOX, DesignElement.CIRCLE, DesignElement.DRAWING)) {
                val widths = listOf("0.5", "1", "1.5", "2", "3", "4", "6")
                DropDownChoice(stringResource(R.string.elements_thickness), widths.map { it to it },
                    widths.firstOrNull { it.toFloat() == e.thickness } ?: "1.5", enabled) { onChange(e.copy(thickness = it.toFloat())) }
            }
            if (e.kind == DesignElement.BOX || e.kind == DesignElement.CIRCLE) {
                CheckRow(stringResource(R.string.elements_filled), null, e.fill != null, enabled) { onChange(e.copy(fill = if (it) 0xFFF2F2F2.toInt() else null)) }
                e.fill?.let { f -> ColourChoice(stringResource(R.string.elements_fill_colour), f, enabled) { onChange(e.copy(fill = it)) } }
            }
        }
    }
    // On which pages: a frame or a watermark on every page, a page heading on all but the cover.
    Section {
        DropDownChoice(stringResource(R.string.elements_pages), listOf(DesignElement.FIRST to stringResource(R.string.elements_pages_first),
            DesignElement.EVERY to stringResource(R.string.elements_pages_every), DesignElement.AFTER_FIRST to stringResource(R.string.elements_pages_after)),
            e.pages, enabled) { onChange(e.copy(pages = it)) }
    }
    // Placed on the page in one tap, by an edge or the middle (reviewer, 2026-12-27), side by side where there is room.
    mv.mns.ngo.ui.SectionTitle(stringResource(R.string.elements_align_page))
    Section {
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DesignElement.ALIGNS.forEach { how ->
                androidx.compose.material3.FilledTonalButton(onClick = { onChange(e.aligned(how)) }, enabled = enabled,
                    modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(alignWords(how))) }
            }
        }
    }
    // Where it is and how big, in points, a little at a time.
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Stepper(stringResource(R.string.elements_from_left), e.x, enabled) { onChange(e.copy(x = it).placed()) }
            Stepper(stringResource(R.string.elements_from_top), e.y, enabled) { onChange(e.copy(y = it).placed()) }
            Stepper(stringResource(R.string.elements_width), e.w, enabled) { onChange(e.copy(w = it).placed()) }
            if (e.kind != DesignElement.LINE) Stepper(stringResource(R.string.elements_height), e.h, enabled) { onChange(e.copy(h = it).placed()) }
            else Stepper(stringResource(R.string.elements_slope), e.h, enabled, allowNegative = true) { onChange(e.copy(h = it)) }
        }
    }
    // Its layer: which parts it is drawn over and under (redesign stage 6).
    if (layers > 1) Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            mv.mns.ngo.ui.StatusText(stringResource(R.string.elements_layer_said, layer, layers), isError = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onBackward?.invoke() }, enabled = enabled && onBackward != null, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.elements_backward))
                }
                OutlinedButton(onClick = { onForward?.invoke() }, enabled = enabled && onForward != null, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.elements_forward))
                }
            }
        }
    }
    OutlinedButton(onClick = onRemove, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.elements_remove)) }
    Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.elements_done)) }
}

/**
 * Drawing on the page with a finger: the page as it is under the strokes, in its own shape. "Use this drawing" makes the
 * strokes one part, its box around them, its points kept across and down that box (fewer when very many).
 */
@Composable
private fun DrawingPad(page: ImageBitmap?, enabled: Boolean, onDone: (DesignElement?) -> Unit) {
    androidx.activity.compose.BackHandler(onBack = { onDone(null) })
    val strokes = remember { androidx.compose.runtime.mutableStateListOf<List<Offset>>() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val described = stringResource(R.string.elements_drawing_pad)
    mv.mns.ngo.ui.members.Heading(stringResource(R.string.elements_add_drawing))
    Section {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { context -> FingerDrawView(context, described) { strokes.add(it) } },
            update = { v -> v.enabledNow = enabled; v.strokes = strokes.toList(); v.background = page?.asAndroidBitmap() },
            modifier = Modifier.fillMaxWidth().aspectRatio(DesignElement.PAGE_W / DesignElement.PAGE_H).onSizeChanged { size = it })
    }
    OutlinedButton(onClick = { strokes.clear() }, enabled = strokes.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.signature_clear))
    }
    Button(onClick = { onDone(drawingOf(strokes.toList(), size)) }, enabled = strokes.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.elements_drawing_use))
    }
    OutlinedButton(onClick = { onDone(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
}

/** Strokes drawn on a page picture of [size] as a drawing part: its box around them on the page, points across and down it. */
internal fun drawingOf(strokes: List<List<Offset>>, size: IntSize): DesignElement? {
    if (strokes.isEmpty() || size.width == 0) return null
    val scale = size.width / DesignElement.PAGE_W
    var page = strokes.map { st -> st.map { Offset(it.x / scale, it.y / scale) } }
    // Fewer points when very many, every other one, until they fit.
    while (page.sumOf { it.size } > DesignElement.MOST_POINTS) page = page.map { st -> st.filterIndexed { i, _ -> i % 2 == 0 || i == st.lastIndex } }
    val all = page.flatten()
    val left = all.minOf { it.x }; val top = all.minOf { it.y }
    val w = (all.maxOf { it.x } - left).coerceAtLeast(4f); val h = (all.maxOf { it.y } - top).coerceAtLeast(4f)
    return DesignElement(DesignElement.newId(), DesignElement.DRAWING, left, top, w, h, thickness = 2f,
        strokes = page.map { st -> st.map { ((it.x - left) / w) to ((it.y - top) / h) } }).placed()
}

/** A number in points with "5 less" and "5 more" beside it, said with its label: "From the left: 150". */
@Composable
private fun Stepper(label: String, value: Float, enabled: Boolean, allowNegative: Boolean = false, onChange: (Float) -> Unit) {
    val now = value.roundToInt()
    if (allowNegative) Text(stringResource(R.string.elements_value_said, label, now), style = MaterialTheme.typography.bodyLarge)
    else {
        // An exact number typed (redesign stage 6), applied once typing pauses so each digit is not saved on its own.
        var typed by remember(now) { mutableStateOf(now.toString()) }
        LaunchedEffect(typed) {
            val n = typed.toIntOrNull()
            if (n != null && n != now && n in 0..MOST_POINTS) { kotlinx.coroutines.delay(800); onChange(n.toFloat()) }
        }
        TextInput(typed, { typed = it.filter(Char::isDigit).take(4) }, label, kind = InputKind.Number,
            error = if (typed.toIntOrNull()?.let { it in 0..MOST_POINTS } == false) stringResource(R.string.elements_points_error, MOST_POINTS) else null,
            help = stringResource(R.string.elements_points_help), enabled = enabled)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onChange((value - 5f).let { if (allowNegative) it else it.coerceAtLeast(0f) }) }, enabled = enabled,
            modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.elements_less, label)) }
        OutlinedButton(onClick = { onChange(value + 5f) }, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
            Text(stringResource(R.string.elements_more, label))
        }
    }
}

/** How many changes Undo can take back. */
private const val UNDO_STEPS = 30

/** The largest position or size typed, in points (a little over the page's height, 842). */
private const val MOST_POINTS = 1000

/** A picture for a page, small enough to keep with the design (a PNG, or a JPEG when that is smaller). */
internal fun elementPicture(context: Context, uri: Uri): ByteArray? = runCatching {
    val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    var side = 700
    while (side >= 200) {
        val scale = side.toFloat() / maxOf(decoded.width, decoded.height)
        val sized = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true) else decoded
        val png = ByteArrayOutputStream().also { sized.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        if (png.size <= DesignElement.PICTURE_LIMIT) return png
        val jpeg = ByteArrayOutputStream().also { sized.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
        if (jpeg.size <= DesignElement.PICTURE_LIMIT) return jpeg
        side -= 150
    }
    null
}.getOrNull()

/** "To the left margin", "Centre across", ... */
private fun alignWords(how: String): Int = when (how) {
    DesignElement.ALIGN_LEFT -> R.string.elements_align_left
    DesignElement.ALIGN_CENTRE -> R.string.elements_align_centre_page
    DesignElement.ALIGN_RIGHT -> R.string.elements_align_right
    DesignElement.ALIGN_TOP -> R.string.elements_align_top
    DesignElement.ALIGN_MIDDLE -> R.string.elements_align_middle
    else -> R.string.elements_align_bottom
}
