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
internal data class MemberCardWords(val organisation: String, val name: String, val number: String?, val since: String?, val status: String) {
    /** "Aishath Ali, member 214, since 2019, current member." As a screen reader says it, and as it is checked. */
    fun spoken(numberWord: (String) -> String, sinceWord: (String) -> String): String =
        listOfNotNull(name, number?.let(numberWord), since?.let(sinceWord), status).joinToString(", ") + "."
}

/** A member's card from their record: the number from the organisation's member-number question, if it has one. */
@Composable
internal fun memberCardOf(organisation: String, person: Person, values: Map<String, Any>, form: MemberForm): MemberCardWords =
    MemberCardWords(organisation, person.name,
        form.memberNumber?.let { f -> FormField.answerText(values[f.id] ?: person.listValues[f.id])?.trim()?.ifEmpty { null } },
        person.joinedOn.ifEmpty { null }?.let { flexShown(it) },
        stringResource(if (person.current) R.string.member_status_current else R.string.member_status_former))

/** The card's one line, in the app's language. */
@Composable
internal fun MemberCardWords.said(): String {
    val numberWord = stringResource(R.string.member_card_number)
    val sinceWord = stringResource(R.string.member_card_since)
    return spoken({ numberWord.format(it) }, { sinceWord.format(it) })
}

/**
 * The card as a picture (the size of a bank card, 1012 by 638 points), for sharing or showing at a door: the
 * organisation's colours, its logo and name on a band, then the member's name large, the number, since when and the
 * status. A light main colour gets dark words, so it is always readable.
 */
internal fun memberCardPicture(card: MemberCardWords, look: OrgLook, numberLine: String?, sinceLine: String?): Bitmap {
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
    draw(card.organisation, paint(44f, true, onBand), x, 55f, (w - x - 48f).toInt())
    var y = 220f
    y = draw(card.name, paint(64f, true, Color.BLACK), 48f, y, w - 96) + 18f
    numberLine?.let { y = draw(it, paint(40f, false, Color.DKGRAY), 48f, y, w - 96) + 8f }
    sinceLine?.let { y = draw(it, paint(40f, false, Color.DKGRAY), 48f, y, w - 96) + 8f }
    val accent = if (Looks.readableOnPaper(look.accent)) look.accent else Color.BLACK
    draw(card.status, paint(40f, true, accent), 48f, h - 100f, w - 96)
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
    mv.mns.ngo.ui.SectionTitle(stringResource(R.string.member_card_heading))
    mv.mns.ngo.ui.documents.PagePreview(listOf(card, look), said) { memberCardPicture(card, look, numberLine, sinceLine) }
    OutlinedButton(onClick = {
        val png = runCatching {
            ByteArrayOutputStream().also { memberCardPicture(card, look, numberLine, sinceLine).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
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
