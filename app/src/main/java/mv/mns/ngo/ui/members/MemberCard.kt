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
                                     val validUntil: String? = null, val back: String? = null, val photo: ByteArray? = null) {
    /** "Aishath Ali, member 214, since 2019, current member." As a screen reader says it, and as it is checked. */
    fun spoken(numberWord: (String) -> String, sinceWord: (String) -> String, validWord: (String) -> String = { it }): String =
        listOfNotNull(title, name, number?.let(numberWord), since?.let(sinceWord)).plus(details.map { (q, a) -> "$q: $a" })
            .plus(listOfNotNull(validUntil?.let(validWord), status, back)).joinToString(", ").trimEnd('.') + "."

    override fun equals(other: Any?): Boolean = other is MemberCardWords && organisation == other.organisation && name == other.name &&
        number == other.number && since == other.since && status == other.status && title == other.title && details == other.details &&
        validUntil == other.validUntil && back == other.back && (photo?.contentEquals(other.photo ?: ByteArray(0)) ?: (other.photo == null))
    override fun hashCode(): Int = listOf(organisation, name, number, since, status, title, details, validUntil, back, photo?.contentHashCode()).hashCode()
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
        details = design.fields.mapNotNull { id -> form.field(id)?.takeIf { !it.retired }?.let { f ->
            FormField.answerText(values[f.id] ?: person.listValues[f.id])?.trim()?.ifEmpty { null }?.let { a -> f.shown to when (f.type) {
                mv.mns.ngo.data.FieldType.Choice -> f.shownChoice(a)
                mv.mns.ngo.data.FieldType.Country -> mv.mns.ngo.ui.Countries.name(a)
                else -> a
            } }
        } },
        validUntil = design.validOn(mv.mns.ngo.data.Conditions.today())?.let { mv.mns.ngo.ui.Dates.shown(it) },
        back = design.back.trim().ifEmpty { null },
        photo = photo.takeIf { design.photo && form.photos })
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
 * organisation's colours, its logo and name on a band, then the member's name large, the number, since when and the
 * status. A light main colour gets dark words, so it is always readable.
 */
internal fun memberCardPicture(card: MemberCardWords, look: OrgLook, numberLine: String?, sinceLine: String?, validLine: String? = null): Bitmap {
    val w = 1012; val h = 638
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)
    val round = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 36f, 36f, round)
    val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.main }
    c.save(); c.clipRect(0f, 0f, w.toFloat(), 170f); c.drawRoundRect(RectF(0f, 0f, w.toFloat(), 340f), 36f, 36f, band); c.restore()
    val onBand = Looks.textOn(look.main)
    var x = 48f
    look.logo?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }?.let { logo ->
        val size = 110f
        val scale = size / maxOf(logo.width, logo.height)
        c.drawBitmap(Bitmap.createScaledBitmap(logo, (logo.width * scale).toInt().coerceAtLeast(1), (logo.height * scale).toInt().coerceAtLeast(1), true),
            x, 30f, null)
        x += size + 28f
        logo.recycle()
    }
    fun paint(size: Float, bold: Boolean, colour: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; color = colour; typeface = Typeface.create(if (look.font == Looks.SERIF) Typeface.SERIF else Typeface.SANS_SERIF,
            if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    fun draw(text: String, p: TextPaint, left: Float, top: Float, width: Int): Float {
        val l = StaticLayout.Builder.obtain(text, 0, text.length, p, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        c.save(); c.translate(left, top); l.draw(c); c.restore()
        return top + l.height
    }
    val bandTop = if (card.title != null) 30f else 55f
    val afterName = draw(card.organisation, paint(if (card.title != null) 40f else 44f, true, onBand), x, bandTop, (w - x - 48f).toInt())
    card.title?.let { draw(it, paint(32f, false, onBand), x, afterName + 4f, (w - x - 48f).toInt()) }
    // The member's photo on the right, under the band, when the design shows it.
    var right = w - 48
    card.photo?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }?.let { photo ->
        val size = 220
        val square = Bitmap.createScaledBitmap(photo, size, size, true)
        c.drawBitmap(square, (w - 48 - size).toFloat(), 200f, null)
        right = w - 48 - size - 24
        photo.recycle()
    }
    val accent = if (Looks.readableOnPaper(look.accent)) look.accent else Color.BLACK
    val bottom = h - (if (card.back != null) 150f else 110f)
    var y = 200f
    y = draw(card.name, paint(58f, true, Color.BLACK), 48f, y, right - 48) + 12f
    // The lines under the name, as many as fit above the status: the number, since when, the chosen answers, valid until.
    val lines = listOfNotNull(numberLine, sinceLine) + card.details.map { (q, a) -> "$q: $a" } + listOfNotNull(validLine)
    for (line in lines) {
        val p = paint(34f, false, Color.DKGRAY)
        if (y + p.textSize * 1.3f > bottom) break
        y = draw(line, p, 48f, y, right - 48) + 4f
    }
    draw(card.status, paint(38f, true, accent), 48f, bottom + 8f, w - 96)
    card.back?.let { draw(it, paint(26f, false, Color.GRAY), 48f, h - 70f, w - 96) }
    return bitmap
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
    OutlinedButton(onClick = {
        val png = runCatching {
            ByteArrayOutputStream().also { memberCardPicture(card, look, numberLine, sinceLine, validLine).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }.getOrNull()
        onNotice(if (png == null) Notice(R.string.export_failed) else mv.mns.ngo.ui.ShareFile.share(context, png,
            context.getString(R.string.member_card_file, card.name), "image/png"))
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
    val questions = form.inUse.filter { it.id != form.memberNumber?.id }
    val sample = MemberCardWords(organisation, sampleName, form.memberNumber?.let { "214" }, "2019", stringResource(R.string.member_status_current),
        title = design.title.trim().ifEmpty { null },
        details = design.fields.mapNotNull { id -> form.field(id)?.let { it.shown to stringResource(R.string.member_card_sample_answer) } },
        validUntil = design.validOn(mv.mns.ngo.data.Conditions.today())?.let { mv.mns.ngo.ui.Dates.shown(it) },
        back = design.back.trim().ifEmpty { null })
    val numberLine = sample.number?.let { stringResource(R.string.member_card_number_line, it) }
    val sinceLine = stringResource(R.string.member_card_since_line, "2019")
    val validLine = sample.validUntil?.let { stringResource(R.string.member_card_valid_line, it) }
    Page(top = { Heading(stringResource(R.string.member_card_design)) }) {
        mv.mns.ngo.ui.documents.PagePreview(listOf(sample, look), sample.said()) { memberCardPicture(sample, look, numberLine, sinceLine, validLine) }
        Text(stringResource(R.string.member_card_design_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
