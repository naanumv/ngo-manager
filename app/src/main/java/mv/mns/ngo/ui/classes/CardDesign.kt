package mv.mns.ngo.ui.classes

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.spoken

/**
 * What report cards are drawn with, given by Classes: the organisation's look now, each class's card design (live),
 * keeping the look as a version when cards are released ([keepLook], its id, "" when it could not be kept), and reading
 * a kept version back ([keptLook], null when it cannot be read: the card is then shown in today's look).
 */
internal class ClassDocs(
    val look: OrgLook = OrgLook(),
    val designs: Map<String, DocDesign> = emptyMap(),
    val keepLook: suspend (classId: String) -> String = { "" },
    val keptLook: suspend (version: String) -> OrgLook? = { null }
) {
    fun designOf(classId: String): DocDesign = designs[classId] ?: DocDesign()
}

internal val LocalClassDocs = compositionLocalOf { ClassDocs() }

/**
 * The look a released card was released with ([version]), read once; today's look until it is read, and when it
 * cannot be (or the card was released before looks were kept).
 */
@Composable
internal fun keptLookOf(version: String): OrgLook {
    val docs = LocalClassDocs.current
    var kept by remember(version) { mutableStateOf<OrgLook?>(null) }
    LaunchedEffect(version) { if (version.isNotEmpty()) kept = docs.keptLook(version) }
    return kept ?: docs.look
}

/** The parts a report card's design may leave out, with their words. */
private val CARD_PART_WORDS = mapOf(
    Looks.PART_LOGO to R.string.design_part_logo,
    Looks.PART_PLACE to R.string.design_part_place,
    Looks.PART_GRADE to R.string.design_part_grade,
    Looks.PART_ATTENDANCE to R.string.design_part_attendance,
    Looks.PART_TESTS to R.string.design_part_tests,
    Looks.PART_FOOTER to R.string.design_part_footer)

/**
 * A class's report card design, from its settings (owner, 2026-12-18): the layout and the parts it shows, seen at once
 * on a sample card of this class, and used for every other class this person looks after or for those chosen. Live:
 * each choice is saved at once and seen by everyone working on it; there is nothing to save.
 *
 * [onLayout], [onPart] and [onColours] save one choice; [onUseFor] copies the design to the classes given.
 */
@Composable
internal fun CardDesignPage(c: SchoolClass, design: DocDesign, look: OrgLook, orgName: String, kept: List<SchoolClass>, notice: Notice?,
                            busy: Boolean, onLayout: (String) -> Unit, onPart: (String, Boolean) -> Unit, onColours: (Int?, Int?) -> Unit,
                            onUseFor: (List<SchoolClass>) -> Unit, onBack: () -> Unit,
                            onElements: (List<mv.mns.ngo.data.DesignElement>) -> Unit = {}) {
    var choosing by rememberSaveable(c.id) { mutableStateOf(false) }
    var chosen by rememberSaveable(c.id) { mutableStateOf(listOf<String>()) }
    // Classes whose design is about to be replaced, asked first (reviewer, 2026-12-27: never applied to others in one tap).
    var confirming by remember(c.id) { mutableStateOf<List<SchoolClass>?>(null) }
    // The designs before each change made here, newest last, so the last change can be undone (each choice saves at once).
    var before by remember(c.id) { mutableStateOf(listOf<DocDesign>()) }
    fun changing(then: () -> Unit) { before = (before + design).takeLast(20); then() }
    androidx.activity.compose.BackHandler(enabled = !busy, onBack = {
        when { confirming != null -> confirming = null; choosing -> choosing = false; else -> onBack() }
    })
    val paragraph = Modifier.padding(horizontal = 4.dp)
    val first = c.plan.parts.firstOrNull()?.id
    val sampleTest = stringResource(R.string.class_card_sample_test)
    val sampleMark = stringResource(R.string.class_mark_out_of, "18", "20")
    // A card of this class with every part filled in, so each choice shows on it.
    val sample = reportCard(c, stringResource(R.string.class_card_sample_student), c.plan.parts.associate { it.id to null }, 0.0,
        complete = true, grade = stringResource(R.string.class_card_sample_grade), attendance = 95, place = 1,
        testsOf = { part -> if (part == first) listOf(sampleTest to sampleMark) else emptyList() }, on = mv.mns.ngo.data.Conditions.today(), design = design)
    Page(top = { ClassHeading(stringResource(R.string.class_card_design_heading, c.name)) }) {
        confirming?.let { others ->
            StatusText(pluralStringResource(R.plurals.class_card_design_replace_sure, others.size, others.size, others.joinToString(", ") { it.name }),
                isError = true, paragraph)
            Button(onClick = { onUseFor(others); confirming = null; choosing = false; chosen = emptyList() }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(pluralStringResource(R.plurals.class_card_design_use_chosen, others.size, others.size))
            }
            OutlinedButton(onClick = { confirming = null }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.cancel))
            }
            return@Page
        }
        if (choosing) {
            Text(stringResource(R.string.class_card_design_choose_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            Section {
                kept.forEach { other ->
                    CheckRow(other.name, null, other.id in chosen, !busy) { on -> chosen = if (on) chosen + other.id else chosen - other.id }
                }
            }
            notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
            Button(onClick = { confirming = kept.filter { it.id in chosen } }, enabled = !busy && chosen.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(pluralStringResource(R.plurals.class_card_design_use_chosen, chosen.size, chosen.size))
            }
            OutlinedButton(onClick = { choosing = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.cancel))
            }
            return@Page
        }
        mv.mns.ngo.ui.documents.PagePreview(listOf(look, design, sample), mv.mns.ngo.ui.documents.pageWords(look, design)) {
            ReportCardPdf.firstPage(sample, look, design)
        }
        Text(stringResource(R.string.class_card_design_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        // Undo: the design as it was before the last change made here, put back the same way, one choice at a time.
        if (before.isNotEmpty()) OutlinedButton(onClick = {
            val was = before.last()
            before = before.dropLast(1)
            if (was.layout != design.layout) onLayout(was.layout)
            (was.hidden - design.hidden).forEach { onPart(it, false) }
            (design.hidden - was.hidden).forEach { onPart(it, true) }
            if (was.main != design.main || was.accent != design.accent) onColours(was.main, was.accent)
            if (was.elements != design.elements) onElements(was.elements)
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.design_undo)) }
        mv.mns.ngo.ui.documents.DesignChoices(design, Looks.CARD_PARTS.map { it to CARD_PART_WORDS.getValue(it) }, !busy, look,
            { m, a -> changing { onColours(m, a) } }) { changed ->
            // Only what changed is saved, so two people choosing together never undo each other.
            changing {
                if (changed.layout != design.layout) onLayout(changed.layout)
                (changed.hidden - design.hidden).forEach { onPart(it, false) }
                (design.hidden - changed.hidden).forEach { onPart(it, true) }
            }
        }
        mv.mns.ngo.ui.documents.ElementsEditor(design, look, orgName, !busy, ReportCardPdf.body(sample)) { els -> changing { onElements(els) } }
        Section {
            SectionTitle(stringResource(R.string.class_card_design_for))
            if (kept.isEmpty()) Text(stringResource(R.string.class_card_design_no_others), style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp))
            else {
                Button(onClick = { confirming = kept }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 52.dp)) {
                    Text(pluralStringResource(R.plurals.class_card_design_use_all, kept.size, kept.size))
                }
                OutlinedButton(onClick = { choosing = true }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.class_card_design_choose))
                }
            }
        }
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_back))
        }
    }
}
