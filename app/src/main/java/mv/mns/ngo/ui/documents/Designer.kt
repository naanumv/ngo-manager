package mv.mns.ngo.ui.documents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken
import java.io.ByteArrayOutputStream

/**
 * The first page of a document as a picture, drawn by the same painter as the PDF that is shared (owner, 2026-12-18:
 * see each change at once). Said to a screen reader as [description], the page in words, since the picture tells it
 * nothing. [draw] makes the picture, off the screen's thread; it is drawn again whenever [key] changes.
 */
@Composable
fun PagePreview(key: Any, description: String, draw: () -> Bitmap) {
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(key) { picture = withContext(Dispatchers.Default) { runCatching { draw().asImageBitmap() }.getOrNull() } }
    picture?.let {
        Image(it, contentDescription = null, contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().padding(4.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                .semantics { contentDescription = description })
    }
}

/** A colour in words: its name where it is one offered, else its code ("#1A2B3C"). */
@Composable
fun colourWords(colour: Int): String = when (Looks.COLOURS.firstOrNull { it.second == colour }?.first) {
    "navy" -> stringResource(R.string.colour_navy)
    "teal" -> stringResource(R.string.colour_teal)
    "maroon" -> stringResource(R.string.colour_maroon)
    "forest" -> stringResource(R.string.colour_forest)
    "royal" -> stringResource(R.string.colour_royal)
    "purple" -> stringResource(R.string.colour_purple)
    "gold" -> stringResource(R.string.colour_gold)
    "orange" -> stringResource(R.string.colour_orange)
    "charcoal" -> stringResource(R.string.colour_charcoal)
    "black" -> stringResource(R.string.colour_black)
    else -> Looks.code(colour)
}

@Composable
fun layoutWords(layout: String): String = stringResource(when (layout) {
    Looks.MODERN -> R.string.design_layout_modern
    Looks.SIMPLE -> R.string.design_layout_simple
    else -> R.string.design_layout_classic
})

/**
 * The page in words, for those who listen to the screen: its layout, colours, whether the logo shows, and the font, in
 * the order a reader meets them ("Classic layout: the logo, then the name centred in navy over a double line...").
 */
@Composable
fun pageWords(orgLook: OrgLook, design: DocDesign): String {
    val look = design.on(orgLook)
    val logo = design.shows(Looks.PART_LOGO) && look.logo != null
    return listOf(
        stringResource(R.string.design_preview_said, layoutWords(design.layout)),
        stringResource(when (design.layout) {
            Looks.MODERN -> if (logo) R.string.design_said_modern_logo else R.string.design_said_modern
            Looks.SIMPLE -> if (logo) R.string.design_said_simple_logo else R.string.design_said_simple
            else -> if (logo) R.string.design_said_classic_logo else R.string.design_said_classic
        }, colourWords(look.main), colourWords(look.accent)),
        stringResource(if (look.font == Looks.SERIF) R.string.design_font_serif else R.string.design_font_sans),
        if (design.shows(Looks.PART_FOOTER) && look.footer.isNotBlank()) stringResource(R.string.design_said_footer) else ""
    ).filter { it.isNotEmpty() }.joinToString(". ") + "."
}

/** A colour chosen by name, or by typing its code (any colour a designer gives). */
@Composable
internal fun ColourChoice(label: String, colour: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    val own = "own"
    val named = Looks.COLOURS.firstOrNull { it.second == colour }
    var typing by remember { mutableStateOf(named == null) }
    var code by remember(colour) { mutableStateOf(Looks.code(colour)) }
    DropDownChoice(label, Looks.COLOURS.map { (id, c) -> id to colourWords(c) } + (own to stringResource(R.string.colour_own)),
        if (typing) own else named?.first, enabled) { id ->
        if (id == own) typing = true
        else { typing = false; Looks.COLOURS.firstOrNull { it.first == id }?.let { onChange(it.second) } }
    }
    if (typing) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            TextInput(code, { typed -> code = typed; Looks.parse(typed)?.let(onChange) }, stringResource(R.string.colour_code),
                help = stringResource(R.string.colour_code_help), enabled = enabled)
        }
    }
}

/**
 * A document's design: its layout and the parts it shows ([parts]: each part and its words), for the page it is
 * chosen on. Every change shows on the page picture above it.
 */
@Composable
fun DesignChoices(design: DocDesign, parts: List<Pair<String, Int>>, enabled: Boolean, look: OrgLook? = null,
                  onColours: ((Int?, Int?) -> Unit)? = null, onChange: (DocDesign) -> Unit) {
    Section {
        DropDownChoice(stringResource(R.string.design_layout), Looks.LAYOUTS.map { it to layoutWords(it) }, design.layout, enabled) {
            onChange(design.copy(layout = it))
        }
        // Its own colours, or the organisation's (owner, 2026-12-20): a certificate of achievement in gold, a course's
        // in the organisation's blue. The logo, font and letterhead stay the organisation's on every document.
        if (onColours != null && look != null) {
            val own = design.main != null || design.accent != null
            DropDownChoice(stringResource(R.string.design_colours_choice), listOf("org" to stringResource(R.string.design_colours_org),
                "own" to stringResource(R.string.design_colours_own)), if (own) "own" else "org", enabled) { choice ->
                if (choice == "org") onColours(null, null) else if (!own) onColours(look.main, look.accent)
            }
            if (own) {
                ColourChoice(stringResource(R.string.design_main_colour), design.main ?: look.main, enabled) { onColours(it, design.accent ?: look.accent) }
                ColourChoice(stringResource(R.string.design_accent_colour), design.accent ?: look.accent, enabled) { onColours(design.main ?: look.main, it) }
                if (!Looks.readableOnPaper(design.main ?: look.main)) StatusText(stringResource(R.string.design_main_light), isError = false,
                    Modifier.padding(horizontal = 16.dp))
            }
        }
        parts.forEach { (part, words) ->
            CheckRow(stringResource(words), null, design.shows(part), enabled) { on -> onChange(design.showing(part, on)) }
        }
    }
}

/** A sample letter's first page, for seeing a look or a letter design before any is issued. */
@Composable
fun SampleLetter(look: OrgLook, design: DocDesign, orgName: String) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val body = sampleLetterBody(design)
    PagePreview(listOf(look, design, orgName), pageWords(look, design)) { DocumentPdf.firstPage(look, design, orgName, rtl, body = body) }
}

/** A sample letter's words, for seeing a design on a page before any letter is written. */
@Composable
fun sampleLetterBody(design: DocDesign): DocumentPdf.Writer.() -> Unit {
    val title = stringResource(R.string.design_sample_title)
    val words = stringResource(R.string.design_sample_text)
    val signer = stringResource(R.string.design_sample_signer)
    val position = stringResource(R.string.design_sample_position)
    return {
        title(title)
        text(words, 11.5f, after = 8f)
        if (design.shows(Looks.PART_SIGNATURES)) signatures(listOf(signer to position))
    }
}

/**
 * Words typed into a live page: saved a moment after typing stops ([save]), and taking others' changes as they come
 * while this person is not typing there (owner, 2026-12-18: everyone working on it sees the page as it changes).
 */
@Composable
fun liveText(remote: String, save: (String) -> Unit): Pair<String, (String) -> Unit> {
    var text by remember { mutableStateOf(remote) }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(remote) { if (!typing) text = remote }
    LaunchedEffect(text, typing) {
        if (!typing) return@LaunchedEffect
        kotlinx.coroutines.delay(1200)
        typing = false
        if (text.trim() != remote.trim()) save(text)
    }
    return text to { typed: String -> text = typed; typing = true }
}

/**
 * The organisation's look (owner, 2026-12-18), for those who run it: the page picture first, then the colours, the font,
 * the logo, the letterhead and footer words. Live: each choice is saved at once ([onChange], only the part changed) and
 * shows on everyone's page, as two people choosing together on a call would want.
 */
@Composable
fun LookPage(look: OrgLook, orgName: String, notice: Notice?, onChange: (Map<String, Any?>) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<Int?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val made = withContext(Dispatchers.Default) { logoFrom(context, uri) }
            if (made == null) problem = R.string.design_logo_failed else { problem = null; onChange(mapOf("logo" to made)) }
        }
    }
    val (letterhead, typeLetterhead) = liveText(look.letterhead) { onChange(mapOf("letterhead" to it)) }
    val (footer, typeFooter) = liveText(look.footer) { onChange(mapOf("footer" to it)) }
    Page(top = { mv.mns.ngo.ui.members.Heading(stringResource(R.string.design_look_heading)) }) {
        StatusText(stringResource(R.string.design_look_about), isError = false, Modifier.padding(horizontal = 4.dp), live = false)
        SampleLetter(look, DocDesign(), orgName)
        when {
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
            problem != null -> StatusText(stringResource(problem!!), isError = true, Modifier.padding(horizontal = 4.dp))
        }
        SectionTitle(stringResource(R.string.design_colours))
        Section {
            ColourChoice(stringResource(R.string.design_main_colour), look.main, true) { onChange(mapOf("main" to it)) }
            ColourChoice(stringResource(R.string.design_accent_colour), look.accent, true) { onChange(mapOf("accent" to it)) }
            DropDownChoice(stringResource(R.string.design_font), listOf(Looks.SANS to stringResource(R.string.design_font_sans),
                Looks.SERIF to stringResource(R.string.design_font_serif)), look.font, true) { onChange(mapOf("font" to it)) }
        }
        // A main colour too light for words on white paper: headings print in black, and the app says so.
        if (!Looks.readableOnPaper(look.main)) StatusText(stringResource(R.string.design_main_light), isError = false, Modifier.padding(horizontal = 4.dp))
        SectionTitle(stringResource(R.string.design_logo))
        OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (look.logo == null) R.string.design_logo_choose else R.string.design_logo_change))
        }
        if (look.logo != null) OutlinedButton(onClick = { onChange(mapOf("logo" to null)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.design_logo_remove)) }
        TextInput(letterhead, typeLetterhead, stringResource(R.string.design_letterhead), kind = InputKind.Lines,
            help = stringResource(R.string.design_letterhead_help))
        androidx.compose.runtime.CompositionLocalProvider(LocalOrgNameForLook provides orgName) { LetterheadChoices(look, onChange) }
        TextInput(footer, typeFooter, stringResource(R.string.design_footer), kind = InputKind.Lines,
            help = stringResource(R.string.design_footer_help))
        OutlinedButton(onClick = { onChange(mapOf("main" to Looks.NAVY, "accent" to Looks.TEAL, "font" to Looks.SANS)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.design_reset_look)) }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.menu_back))
        }
    }
}

/**
 * The organisation's own letterhead (owner, 2026-12-20), on every document instead of a layout's heading: laid out here
 * part by part (each a field or a choice, the same for those who see the page and those who listen to it, the page
 * picture above showing each change), or a picture of the one it already has. Every change saves the whole letterhead,
 * so what is kept is always whole.
 */
@Composable
private fun LetterheadChoices(look: OrgLook, onChange: (Map<String, Any?>) -> Unit) {
    val head = look.head
    fun save(h: mv.mns.ngo.data.Letterhead) = onChange(mapOf("head" to h.stored()))
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<Int?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val made = withContext(Dispatchers.Default) { letterheadPictureFrom(context, uri) }
            if (made == null) problem = R.string.letterhead_picture_failed
            else { problem = null; onChange(mapOf("headPicture" to made, "head" to head.copy(kind = mv.mns.ngo.data.Letterhead.PICTURE).stored())) }
        }
    }
    // The Word letterhead the organisation already uses, brought in as parts that can each be changed.
    var broughtIn by remember { mutableStateOf<Int?>(null) }
    val word = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val parts = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()?.let { WordLetterhead.read(it) }
            }
            if (parts == null || parts.isEmpty) { broughtIn = R.string.letterhead_word_failed; return@launch }
            val names = parts.centre.ifEmpty { parts.left.take(1) }
            val brought = head.copy(kind = mv.mns.ngo.data.Letterhead.OWN, names = names.joinToString("\n"),
                left = parts.left.filter { it !in names }.joinToString("\n"), right = parts.right.joinToString("\n"),
                motto = parts.footer.joinToString("  "), logoSide = if (parts.right.isNotEmpty() && parts.left.isEmpty()) mv.mns.ngo.data.Letterhead.LEFT else head.logoSide)
            val logo = parts.picture?.let { withContext(Dispatchers.Default) { logoFromBytes(it) } }
            onChange(mapOf("head" to brought.stored()) + (logo?.let { mapOf("logo" to it) } ?: emptyMap()))
            broughtIn = R.string.letterhead_word_done
        }
    }
    SectionTitle(stringResource(R.string.letterhead_heading))
    Text(stringResource(R.string.letterhead_about), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
    OutlinedButton(onClick = { broughtIn = null; word.launch(arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.letterhead_word)) }
    broughtIn?.let { StatusText(stringResource(it), isError = it == R.string.letterhead_word_failed, Modifier.padding(horizontal = 4.dp)) }
    Section {
        DropDownChoice(stringResource(R.string.letterhead_kind), listOf("" to stringResource(R.string.letterhead_kind_layout),
            mv.mns.ngo.data.Letterhead.OWN to stringResource(R.string.letterhead_kind_own),
            mv.mns.ngo.data.Letterhead.PICTURE to stringResource(R.string.letterhead_kind_picture)), head.kind, true) { kind ->
            save(head.copy(kind = kind))
        }
    }
    when (head.kind) {
        mv.mns.ngo.data.Letterhead.OWN -> {
            val (top, typeTop) = liveText(head.top) { save(head.copy(top = it.take(200))) }
            val (names, typeNames) = liveText(head.names) { save(head.copy(names = it.take(300))) }
            val (left, typeLeft) = liveText(head.left) { save(head.copy(left = it.take(300))) }
            val (right, typeRight) = liveText(head.right) { save(head.copy(right = it.take(300))) }
            val (motto, typeMotto) = liveText(head.motto) { save(head.copy(motto = it.take(200))) }
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    TextInput(top, typeTop, stringResource(R.string.letterhead_top), help = stringResource(R.string.letterhead_top_help))
                    TextInput(names, typeNames, stringResource(R.string.letterhead_names), kind = InputKind.Lines, help = stringResource(R.string.letterhead_names_help))
                    DropDownChoice(stringResource(R.string.letterhead_logo_side), listOf(mv.mns.ngo.data.Letterhead.LEFT to stringResource(R.string.letterhead_side_left),
                        mv.mns.ngo.data.Letterhead.RIGHT to stringResource(R.string.letterhead_side_right),
                        mv.mns.ngo.data.Letterhead.CENTRE to stringResource(R.string.letterhead_side_centre)), head.logoSide, true) { save(head.copy(logoSide = it)) }
                    TextInput(left, typeLeft, stringResource(R.string.letterhead_left), kind = InputKind.Lines, help = stringResource(R.string.letterhead_left_help))
                    TextInput(right, typeRight, stringResource(R.string.letterhead_right), kind = InputKind.Lines, help = stringResource(R.string.letterhead_right_help))
                }
            }
            Section {
                ColourChoice(stringResource(R.string.letterhead_line_colour), head.line, true) { save(head.copy(line = it)) }
                DropDownChoice(stringResource(R.string.letterhead_line_width), listOf("1" to stringResource(R.string.letterhead_line_thin),
                    "2" to stringResource(R.string.letterhead_line_medium), "4" to stringResource(R.string.letterhead_line_thick)),
                    head.lineWidth.toString().takeIf { it in listOf("1", "2", "4") } ?: "2", true) { save(head.copy(lineWidth = it.toInt())) }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    TextInput(motto, typeMotto, stringResource(R.string.letterhead_motto), help = stringResource(R.string.letterhead_motto_help))
                }
            }
        }
        mv.mns.ngo.data.Letterhead.PICTURE -> {
            Text(stringResource(if (head.picture == null) R.string.letterhead_picture_none else R.string.letterhead_picture_kept),
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (head.picture == null) R.string.letterhead_picture_choose else R.string.letterhead_picture_change))
            }
        }
    }
    problem?.let { StatusText(stringResource(it), isError = true, Modifier.padding(horizontal = 4.dp)) }
    // Anything more, anywhere on every document's first page: words in any font, lines, shapes, pictures.
    ElementsEditor(DocDesign(elements = head.elements), look.copy(head = head.copy(elements = emptyList())), LocalOrgNameForLook.current, true,
        sampleLetterBody(DocDesign())) { save(head.copy(elements = it)) }
}

/** The organisation's name, for the letterhead's page picture. */
internal val LocalOrgNameForLook = androidx.compose.runtime.compositionLocalOf { "" }

/** A picture of a letterhead, made about 1240 points wide and small enough to keep (a JPEG, at most 300 KB). */
internal fun letterheadPictureFrom(context: Context, uri: Uri): ByteArray? = runCatching {
    val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    val scale = 1240f / decoded.width
    val sized = if (scale < 1f) Bitmap.createScaledBitmap(decoded, 1240, (decoded.height * scale).toInt().coerceAtLeast(1), true) else decoded
    // Letterheads are mostly white: a JPEG on white keeps it small; quality steps down until it fits.
    val white = Bitmap.createBitmap(sized.width, sized.height, Bitmap.Config.ARGB_8888).also {
        android.graphics.Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(sized, 0f, 0f, null) }
    }
    listOf(88, 78, 68, 55).map { q -> ByteArrayOutputStream().also { white.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray() }
        .firstOrNull { it.size <= mv.mns.ngo.data.Letterhead.PICTURE_LIMIT }
}.getOrNull()

/** The organisation's look, live (opened from the Menu by those who run the organisation). */
@Composable
fun LookArea(membership: mv.mns.ngo.data.Membership, actor: mv.mns.ngo.data.Actor, onBack: () -> Unit,
             source: mv.mns.ngo.data.LookSource = mv.mns.ngo.data.LookSource()) {
    val scope = rememberCoroutineScope()
    var look by remember { mutableStateOf<OrgLook?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    LaunchedEffect(membership.orgId) { source.watch(membership.orgId).collect { a -> a.getOrNull()?.let { look = it } } }
    androidx.activity.compose.BackHandler(onBack = onBack)
    val now = look ?: run {
        Page(top = { mv.mns.ngo.ui.members.Heading(stringResource(R.string.design_look_heading)) }) {
            StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
        }
        return
    }
    LookPage(now, membership.name.orEmpty(), notice, onChange = { changes ->
        // Shown at once on this phone too (the database's own copy changes first), then on everyone's.
        scope.launch {
            notice = (source.change(membership.orgId, changes, actor) as? mv.mns.ngo.data.ActionResult.Problem)?.let { Notice(it.message) }
        }
    }, onBack = onBack)
}

/**
 * A logo from the phone's pictures: at most 400 pixels on its longer side, kept as PNG (clear edges, see-through
 * corners) or, when that is too big, as JPEG; null when it cannot be read or stays over [Looks.LOGO_LIMIT].
 */
/** A logo from a picture's bytes (one brought in from a Word letterhead), made small as [logoFrom] does. */
internal fun logoFromBytes(bytes: ByteArray): ByteArray? = runCatching {
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val scale = 400f / maxOf(decoded.width, decoded.height)
    val small = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1),
        (decoded.height * scale).toInt().coerceAtLeast(1), true) else decoded
    val png = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    (if (png.size <= Looks.LOGO_LIMIT) png else ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray())
        .takeIf { it.size <= Looks.LOGO_LIMIT }
}.getOrNull()

internal fun logoFrom(context: Context, uri: Uri): ByteArray? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 400) sample *= 2
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val scale = 400f / maxOf(decoded.width, decoded.height)
    val small = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1),
        (decoded.height * scale).toInt().coerceAtLeast(1), true) else decoded
    val png = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    (if (png.size <= Looks.LOGO_LIMIT) png else ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray())
        .takeIf { it.size <= Looks.LOGO_LIMIT }
}.getOrNull()

/** The organisation's look, live, for pages that make documents outside the look's own page. */
@Composable
fun rememberOrgLook(orgId: String): OrgLook {
    var look by remember(orgId) { mutableStateOf(OrgLook()) }
    LaunchedEffect(orgId) { mv.mns.ngo.data.LookSource().watch(orgId).collect { a -> a.getOrNull()?.let { look = it } } }
    return look
}
