package mv.mns.ngo.ui.members

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import java.io.ByteArrayOutputStream

/**
 * What a member card says (owner, 2026-12-18: read aloud, checked by number or name): the organisation, the member's
 * name, their member number where the organisation keeps one, since when, and whether they are a member now.
 */
internal data class MemberCardWords(val organisation: String, val name: String, val number: String?, val since: String?, val status: String,
                                     /** What the organisation's design adds (owner, 2026-12-20): its title, chosen answers, valid until, a line, the photo. */
                                     val title: String? = null, val details: List<Pair<String, String>> = emptyList(),
                                     val validUntil: String? = null, val back: String? = null, val photo: ByteArray? = null,
                                     /** The organisation's band down the side instead of across the top. */
                                     val side: Boolean = false,
                                     /** The questions on it whose answers are private (not in the members list), asked about before sharing. */
                                     val privateShown: List<String> = emptyList()) {
    /** "Aishath Ali, member 214, since 2019, current member." As a screen reader says it, and as it is checked. */
    fun spoken(numberWord: (String) -> String, sinceWord: (String) -> String, validWord: (String) -> String = { it }): String =
        listOfNotNull(title, name, number?.let(numberWord), since?.let(sinceWord)).plus(details.map { (q, a) -> "$q: $a" })
            .plus(listOfNotNull(validUntil?.let(validWord), status, back)).joinToString(", ").trimEnd('.') + "."

    override fun equals(other: Any?): Boolean = other is MemberCardWords && organisation == other.organisation && name == other.name &&
        number == other.number && since == other.since && status == other.status && title == other.title && details == other.details &&
        validUntil == other.validUntil && back == other.back && side == other.side && privateShown == other.privateShown && (photo?.contentEquals(other.photo ?: ByteArray(0)) ?: (other.photo == null))
    override fun hashCode(): Int = listOf(organisation, name, number, since, status, title, details, validUntil, back, side, privateShown, photo?.contentHashCode()).hashCode()
}

/**
 * A member's card from their record: the number from the organisation's member-number question, if it has one, and
 * what the organisation's card design adds ([photo]: theirs, shown when the design asks for it).
 */
@Composable
internal fun memberCardOf(organisation: String, person: Person, values: Map<String, Any>, form: MemberForm, photo: ByteArray? = null): MemberCardWords {
    val design = form.card
    return MemberCardWords(organisation, person.name,
        form.memberNumber?.let { f -> FormField.answerText(values[f.id] ?: person.listValues[f.id])?.trim()?.ifEmpty { null } },
        person.joinedOn.ifEmpty { null }?.let { flexShown(it) },
        stringResource(if (person.current) R.string.member_status_current else R.string.member_status_former),
        title = design.title.trim().ifEmpty { null },
        // A sensitive answer (health, for example) is never on a card that is shared as a picture, even in an older design.
        details = design.fields.mapNotNull { id -> form.field(id)?.takeIf { !it.retired && !it.sensitive }?.let { f ->
            FormField.answerText(values[f.id] ?: person.listValues[f.id])?.trim()?.ifEmpty { null }?.let { a -> f.shown to when (f.type) {
                mv.mns.ngo.data.FieldType.Choice -> f.shownChoice(a)
                mv.mns.ngo.data.FieldType.Country -> mv.mns.ngo.ui.Countries.name(a)
                else -> a
            } }
        } },
        validUntil = design.validOn(mv.mns.ngo.data.Conditions.today())?.let { mv.mns.ngo.ui.Dates.shown(it) },
        back = design.back.trim().ifEmpty { null },
        photo = photo.takeIf { design.photo && form.photos },
        side = design.layout == mv.mns.ngo.data.MemberCardDesign.SIDE,
        privateShown = design.fields.mapNotNull { id -> form.field(id) }.filter { f -> !f.inList && !f.retired && !f.sensitive &&
            !FormField.answerText(values[f.id] ?: person.listValues[f.id]).isNullOrBlank() }.map { it.shown })
}

/** A plain grey square standing for a member's photo on the designer's sample card. */
private val SAMPLE_PHOTO: ByteArray by lazy {
    val square = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }
    ByteArrayOutputStream().also { square.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

/** The card's one line, in the app's language. */
@Composable
internal fun MemberCardWords.said(): String {
    val numberWord = stringResource(R.string.member_card_number)
    val sinceWord = stringResource(R.string.member_card_since)
    val validWord = stringResource(R.string.member_card_valid)
    return spoken({ numberWord.format(it) }, { sinceWord.format(it) }, { validWord.format(it) })
}

/**
 * The card as a picture (the size of a bank card, 1012 by 638 points), for sharing or showing at a door: the
 * organisation's colours, its logo and name on a band (at the top, or down the side when [MemberCardWords.side]), then
 * the member's name large, the number, since when, the chosen answers and the status. A light main colour gets dark
 * words, so it is always readable.
 *
 * It fits itself to what it holds (owner, 2026-12-21: "only 4 fields and no real design"; reviewer: "adaptive"): the
 * words get smaller, down to a size still easy to read, then the answers go into two columns, then the card grows
 * taller (up to a square); an answer is never cut short. Only what still does not fit is left out,
 * and [memberCardLeftOut] says how many lines, so the designer warns before anyone shares a card that lost something.
 */
internal fun memberCardPicture(card: MemberCardWords, look: OrgLook, numberLine: String?, sinceLine: String?, validLine: String? = null): Bitmap {
    val bitmap = Bitmap.createBitmap(CARD_WIDTH, cardHeight(card, look, numberLine, sinceLine, validLine), Bitmap.Config.ARGB_8888)
    layOutCard(card, look, numberLine, sinceLine, validLine, bitmap.height, Canvas(bitmap))
    return bitmap
}

/** How many of the card's lines do not fit on it (0: everything is shown). */
internal fun memberCardLeftOut(card: MemberCardWords, look: OrgLook, numberLine: String?, sinceLine: String?, validLine: String? = null): Int =
    layOutCard(card, look, numberLine, sinceLine, validLine, cardHeight(card, look, numberLine, sinceLine, validLine), null)

private const val CARD_WIDTH = 1012
/** A bank card's shape; taller only when what it holds needs it, never past a square. */
private const val CARD_HEIGHT = 638
private const val TALLEST_CARD = 1012
/**
 * The words under the name start at this size and get smaller, but never below [SMALLEST_LINE]: past it the card
 * grows taller, then says what does not fit (reviewer, 2026-12-21: "do not silently shrink text to an unreadable size").
 */
private const val LARGEST_LINE = 36f
private const val SMALLEST_LINE = 32f
/** The photo's size at the foot of a side band. */
private const val SIDE_PHOTO = 200f
/** Narrower than this, two columns would cut most answers short. */
private const val SMALLEST_COLUMN = 380f

/** The card's height: a bank card's, or as much taller as its lines need. */
private fun cardHeight(card: MemberCardWords, look: OrgLook, numberLine: String?, sinceLine: String?, validLine: String?): Int {
    val heights = generateSequence(CARD_HEIGHT) { it + 40 }.takeWhile { it < TALLEST_CARD }.plus(TALLEST_CARD).toList()
    // Growing taller comes before two columns, which wrap each answer more.
    return heights.firstOrNull { layOutCard(card, look, numberLine, sinceLine, validLine, it, null, columnsAllowed = false) == 0 }
        ?: heights.firstOrNull { layOutCard(card, look, numberLine, sinceLine, validLine, it, null) == 0 } ?: TALLEST_CARD
}

/** Lays the card out at height [h], drawing it on [c] when given; returns how many lines did not fit. */
private fun layOutCard(card: MemberCardWords, look: OrgLook, numberLine: String?, sinceLine: String?, validLine: String?, h: Int, c: Canvas?,
                       columnsAllowed: Boolean = true): Int {
    val w = CARD_WIDTH; val margin = 48f
    fun paint(size: Float, bold: Boolean, colour: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; color = colour; typeface = Typeface.create(if (look.font == Looks.SERIF) Typeface.SERIF else Typeface.SANS_SERIF,
            if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    fun layout(text: String, p: TextPaint, width: Int, lines: Int = Int.MAX_VALUE): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, width.coerceAtLeast(1)).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(lines).setEllipsize(if (lines == Int.MAX_VALUE) null else android.text.TextUtils.TruncateAt.END).build()
    fun draw(l: StaticLayout, left: Float, top: Float): Float {
        c?.let { it.save(); it.translate(left, top); l.draw(it); it.restore() }
        return top + l.height
    }
    c?.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.main }
    val onBand = Looks.textOn(look.main)
    val logo = if (c == null) null else look.logo?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
    fun drawLogo(left: Float, top: Float, size: Float) {
        logo ?: return
        val scale = size / maxOf(logo.width, logo.height)
        c?.drawBitmap(Bitmap.createScaledBitmap(logo, (logo.width * scale).toInt().coerceAtLeast(1), (logo.height * scale).toInt().coerceAtLeast(1), true),
            left, top, null)
    }
    // Where the member's part of the card is: under a top band, or beside a side band.
    val left: Float; val top: Float
    // With the band down the side, the photo sits at the band's foot, so the member's part keeps its whole width.
    var bandShort = false
    if (card.side) {
        val bandWidth = 300f
        c?.let { it.save(); it.clipRect(0f, 0f, bandWidth, h.toFloat()); it.drawRoundRect(RectF(0f, 0f, bandWidth * 2, h.toFloat()), 36f, 36f, band); it.restore() }
        var y = 40f
        if (look.logo != null) { drawLogo(40f, y, 100f); y += 124f }
        y = draw(layout(card.organisation, paint(if (card.organisation.length > 30) 30f else 36f, true, onBand), (bandWidth - 72).toInt(), 5), 36f, y) + 8f
        card.title?.let { y = draw(layout(it, paint(26f, false, onBand), (bandWidth - 72).toInt(), 2), 36f, y) }
        if (card.photo != null) {
            val photoTop = h - 40f - SIDE_PHOTO
            // The band's words must end above the photo; otherwise the card grows taller.
            bandShort = y + 16f > photoTop
            card.photo.let { bytes -> if (c == null) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }?.let { photo ->
                c?.drawBitmap(Bitmap.createScaledBitmap(photo, SIDE_PHOTO.toInt(), SIDE_PHOTO.toInt(), true), (bandWidth - SIDE_PHOTO) / 2, photoTop, null)
                photo.recycle()
            }
        }
        left = bandWidth + margin; top = 48f
    } else {
        // The band is as tall as the organisation's name needs (up to two lines) with the card's title under it,
        // so a long name is never cut short (reviewer, 2026-12-21).
        val x = if (look.logo != null) margin + 138f else margin
        val nameLayout = layout(card.organisation, paint(40f, true, onBand), (w - x - margin).toInt(), 2)
        val titleLayout = card.title?.let { layout(it, paint(30f, false, onBand), (w - x - margin).toInt(), 1) }
        val bandHeight = maxOf(170f, 30f + nameLayout.height + (titleLayout?.let { it.height + 4f } ?: 0f) + 26f)
        c?.let { it.save(); it.clipRect(0f, 0f, w.toFloat(), bandHeight); it.drawRoundRect(RectF(0f, 0f, w.toFloat(), bandHeight * 2), 36f, 36f, band); it.restore() }
        if (look.logo != null) drawLogo(margin, 30f, 110f)
        val afterName = draw(nameLayout, x, 30f)
        titleLayout?.let { draw(it, x, afterName + 4f) }
        left = margin; top = bandHeight + 30f
    }
    logo?.recycle()
    // Across the top, the member's photo is at the end of their part.
    var right = w - margin
    if (!card.side && card.photo != null) {
        card.photo.let { bytes -> if (c == null) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }?.let { photo ->
            c?.drawBitmap(Bitmap.createScaledBitmap(photo, 220, 220, true), w - margin - 220, top, null)
            photo.recycle()
        }
        right = w - margin - 220 - 24
    }
    val accent = if (Looks.readableOnPaper(look.accent)) look.accent else Color.BLACK
    val backLayout = card.back?.let { layout(it, paint(26f, false, Color.GRAY), (w - left - margin).toInt(), 2) }
    val statusLayout = layout(card.status, paint(38f, true, accent), (w - left - margin).toInt(), 1)
    val bottom = h - 36f - (backLayout?.let { it.height + 12f } ?: 0f) - statusLayout.height - 16f
    // The name: large, smaller when long, never more than two lines.
    val nameSize = if (paint(58f, true, Color.BLACK).measureText(card.name) > (right - left) * 1.6f) 46f else 58f
    var y = draw(layout(card.name, paint(nameSize, true, Color.BLACK), (right - left).toInt(), 2), left, top) + 12f
    // The lines under the name: the number, since when, the chosen answers, valid until. The largest size at which
    // they all fit; then the answers in two columns; then what still does not fit is left out.
    val lines = listOfNotNull(numberLine, sinceLine) + card.details.map { (q, a) -> "$q: $a" } + listOfNotNull(validLine)
    val room = bottom - y
    fun height(size: Float, columns: Int): Float {
        val p = paint(size, false, Color.DKGRAY)
        val width = ((right - left - (columns - 1) * 24f) / columns).toInt()
        val heights = lines.map { layout(it, p, width).height + 4f }
        return if (columns == 1) heights.sum() else heights.chunked(columns).sumOf { row -> row.max().toDouble() }.toFloat()
    }
    var size = LARGEST_LINE; var columns = 1
    while (size > SMALLEST_LINE && height(size, 1) > room) size -= 2f
    // Two columns only where each is still wide enough for an answer; otherwise the card grows taller instead.
    if (columnsAllowed && height(size, 1) > room && lines.size > 1 && (right - left - 24f) / 2 >= SMALLEST_COLUMN) { columns = 2; size = LARGEST_LINE; while (size > SMALLEST_LINE && height(size, 2) > room) size -= 2f }
    val p = paint(size, false, Color.DKGRAY)
    val columnWidth = (right - left - (columns - 1) * 24f) / columns
    var shown = 0
    for (row in lines.chunked(columns)) {
        // Each answer whole, never cut with "…": what does not fit is counted and said instead.
        val laid = row.map { layout(it, p, columnWidth.toInt()) }
        val rowHeight = laid.maxOf { it.height } + 4f
        if (y + rowHeight > bottom) break
        laid.forEachIndexed { i, l -> draw(l, left + i * (columnWidth + 24f), y) }
        y += rowHeight; shown += row.size
    }
    draw(statusLayout, left, bottom + 8f)
    backLayout?.let { draw(it, left, h - 36f - it.height) }
    return lines.size - shown + (if (bandShort) 1 else 0)
}

/**
 * One's own member card (My profile): the card as it looks, said to screen readers as one line, and shared as a
 * picture to show where membership is asked for.
 */
@Composable
internal fun MemberCardSection(card: MemberCardWords, look: OrgLook, onNotice: (Notice?) -> Unit) {
    val context = LocalContext.current
    val said = card.said()
    val numberLine = card.number?.let { stringResource(R.string.member_card_number_line, it) }
    val sinceLine = card.since?.let { stringResource(R.string.member_card_since_line, it) }
    val validLine = card.validUntil?.let { stringResource(R.string.member_card_valid_line, it) }
    mv.mns.ngo.ui.SectionTitle(stringResource(R.string.member_card_heading))
    mv.mns.ngo.ui.documents.PagePreview(listOf(card, look), said) { memberCardPicture(card, look, numberLine, sinceLine, validLine) }
    fun share() {
        val png = runCatching {
            ByteArrayOutputStream().also { memberCardPicture(card, look, numberLine, sinceLine, validLine).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }.getOrNull()
        onNotice(if (png == null) Notice(R.string.export_failed) else mv.mns.ngo.ui.ShareFile.share(context, png,
            context.getString(R.string.member_card_file, card.name), "image/png"))
    }
    OutlinedButton(onClick = {
        // A private answer on the card is said before the picture leaves the phone (reviewer, 2026-12-21: "a privacy
        // check before sharing"); with none, sharing is one tap.
        if (card.privateShown.isEmpty()) share()
        else mv.mns.ngo.ui.Dialogs.builder(context)
            .setTitle(context.getString(R.string.member_card_share_check_title))
            .setMessage(context.getString(R.string.member_card_share_check, card.privateShown.joinToString(", ")))
            .setPositiveButton(context.getString(R.string.member_card_share)) { _, _ -> share() }
            .setNegativeButton(context.getString(R.string.cancel), null)
            .show()
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.member_card_share)) }
}

/** Finds the members a typed number or name is for: the number exactly, or every word of the name. */
internal fun membersFor(typed: String, members: List<Person>, numberOf: (Person) -> String?): List<Person> {
    val t = typed.trim().lowercase()
    if (t.isEmpty()) return emptyList()
    val byNumber = members.filter { numberOf(it)?.trim()?.lowercase() == t }
    if (byNumber.isNotEmpty()) return byNumber
    val words = t.split(Regex("\\s+"))
    return members.filter { p -> words.all { w -> p.name.lowercase().contains(w) } }.take(10)
}

/**
 * Checking a member card (owner, 2026-12-18), for those who see the members list: the number or name typed, and each
 * member it is for said in one line ("Aishath Ali, member 214, since 2019, current member"), so a door or an event
 * knows at once; one who is not a member now is said so.
 */
@Composable
internal fun CheckMemberPage(organisation: String, members: List<Person>, form: MemberForm, onBack: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(onBack = onBack)
    val numberField = form.memberNumber
    val found = checked?.let { q -> membersFor(q, members) { p -> numberField?.let { FormField.answerText(p.listValues[it.id]) } } }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { Heading(stringResource(R.string.member_check_heading)) }) {
        Text(stringResource(R.string.member_check_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(typed, { typed = it; checked = null }, stringResource(R.string.member_check_field), kind = InputKind.Words,
                    onDone = { checked = typed })
            }
        }
        Button(onClick = { checked = typed }, enabled = typed.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.member_check_now))
        }
        when {
            found == null -> Unit
            found.isEmpty() -> StatusText(stringResource(R.string.member_check_none, checked.orEmpty()), isError = true, paragraph)
            else -> found.forEach { p ->
                val card = memberCardOf(organisation, p, emptyMap(), form)
                StatusText(card.said(), isError = !p.current, paragraph)
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.back_to_members)) }
    }
}

/**
 * How the organisation's member card looks (owner, 2026-12-20): its title, which answers it shows (none at first: the
 * card is shared as a picture, so an ID card number is shown only when chosen), the photo, until when it is valid and a
 * line on it. A sample card shows each choice; saved together.
 */
@Composable
internal fun MemberCardDesignPage(organisation: String, form: MemberForm, look: OrgLook, busy: Boolean, notice: Notice?,
                                  onSave: (mv.mns.ngo.data.MemberCardDesign) -> Unit, onBack: () -> Unit) {
    var design by remember { mutableStateOf(form.card) }
    BackHandler(enabled = !busy, onBack = onBack)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    val sampleName = stringResource(R.string.design_sample_signer)
    // Sensitive answers (health, for example) are never offered: the card is shared as a picture.
    val questions = form.inUse.filter { it.id != form.memberNumber?.id && !it.sensitive }
    val sample = MemberCardWords(organisation, sampleName, form.memberNumber?.let { "214" }, "2019", stringResource(R.string.member_status_current),
        title = design.title.trim().ifEmpty { null },
        details = design.fields.mapNotNull { id -> form.field(id)?.takeIf { !it.sensitive }?.let { it.shown to stringResource(R.string.member_card_sample_answer) } },
        validUntil = design.validOn(mv.mns.ngo.data.Conditions.today())?.let { mv.mns.ngo.ui.Dates.shown(it) },
        back = design.back.trim().ifEmpty { null },
        // The sample shows where the photo goes with a plain square, so the layout can be judged before any photo exists.
        photo = if (design.photo && form.photos) SAMPLE_PHOTO else null,
        side = design.layout == mv.mns.ngo.data.MemberCardDesign.SIDE)
    val numberLine = sample.number?.let { stringResource(R.string.member_card_number_line, it) }
    val sinceLine = stringResource(R.string.member_card_since_line, "2019")
    val validLine = sample.validUntil?.let { stringResource(R.string.member_card_valid_line, it) }
    val leftOut = remember(sample, look) { memberCardLeftOut(sample, look, numberLine, sinceLine, validLine) }
    Page(top = { Heading(stringResource(R.string.member_card_design)) }) {
        mv.mns.ngo.ui.documents.PagePreview(listOf(sample, look), sample.said()) { memberCardPicture(sample, look, numberLine, sinceLine, validLine) }
        // Whether the card holds everything chosen: said right under the sample, so nobody shares a card that lost a line.
        StatusText(if (leftOut == 0) stringResource(R.string.member_card_fits)
            else androidx.compose.ui.res.pluralStringResource(R.plurals.member_card_left_out, leftOut, leftOut), leftOut > 0, paragraph)
        Text(stringResource(R.string.member_card_design_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.member_card_layout_field), listOf(
                    "" to stringResource(R.string.member_card_layout_top), mv.mns.ngo.data.MemberCardDesign.SIDE to stringResource(R.string.member_card_layout_side)),
                    design.layout, !busy) { design = design.copy(layout = it) }
                TextInput(design.title, { design = design.copy(title = it.take(60)) }, stringResource(R.string.member_card_title_field),
                    help = stringResource(R.string.member_card_title_help), enabled = !busy)
                mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.member_card_valid_field), listOf("" to stringResource(R.string.member_card_valid_none),
                    mv.mns.ngo.data.MemberCardDesign.END_OF_YEAR to stringResource(R.string.member_card_valid_year),
                    "date" to stringResource(R.string.member_card_valid_date)),
                    when (design.validUntil) { "", mv.mns.ngo.data.MemberCardDesign.END_OF_YEAR -> design.validUntil; else -> "date" }, !busy) { choice ->
                    design = design.copy(validUntil = if (choice == "date") mv.mns.ngo.data.Conditions.today().take(4) + "-12-31" else choice)
                }
                if (design.validUntil.length == 10) mv.mns.ngo.ui.DateChoice(stringResource(R.string.member_card_valid_date), design.validUntil, enabled = !busy) {
                    design = design.copy(validUntil = it.orEmpty())
                }
                TextInput(design.back, { design = design.copy(back = it.take(200)) }, stringResource(R.string.member_card_back_field),
                    help = stringResource(R.string.member_card_back_help), enabled = !busy)
            }
        }
        mv.mns.ngo.ui.SectionTitle(stringResource(R.string.member_card_shows))
        Text(stringResource(R.string.member_card_shows_about, mv.mns.ngo.data.MemberCardDesign.MOST_FIELDS), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        if (form.fields.any { it.sensitive && !it.retired }) Text(stringResource(R.string.member_card_no_sensitive), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            if (form.photos) mv.mns.ngo.ui.CheckRow(stringResource(R.string.member_card_photo), null, design.photo, !busy) { design = design.copy(photo = it) }
            questions.forEach { q ->
                val on = q.id in design.fields
                mv.mns.ngo.ui.CheckRow(q.shown, stringResource(R.string.member_card_private).takeIf { !q.inList },
                    on, !busy && (on || design.fields.size < mv.mns.ngo.data.MemberCardDesign.MOST_FIELDS)) { tick ->
                    design = design.copy(fields = if (tick) form.inUse.map { it.id }.filter { it in design.fields || it == q.id } else design.fields - q.id)
                }
            }
        }
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        Button(onClick = { onSave(design) }, enabled = !busy && design != form.card,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.member_card_save)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
