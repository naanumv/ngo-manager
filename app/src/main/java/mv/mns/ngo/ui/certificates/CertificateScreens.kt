package mv.mns.ngo.ui.certificates

import android.text.Layout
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Certificate
import mv.mns.ngo.data.CertificateSettings
import mv.mns.ngo.data.CertificateWords
import mv.mns.ngo.data.Certificates
import mv.mns.ngo.data.CertificatesSource
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OfficeHolders
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.documents.DocumentPdf
import mv.mns.ngo.ui.members.Heading
import mv.mns.ngo.ui.spoken

/** The parts a certificate's design may leave out, with their words. */
private val CERTIFICATE_PARTS = listOf(Looks.PART_LOGO to R.string.design_part_logo, Looks.PART_SIGNATURES to R.string.design_part_signatures,
    Looks.PART_FOOTER to R.string.design_part_footer)

/** A kind of certificate in words ("Took part"). */
@Composable
internal fun kindWords(kind: String): String = stringResource(when (kind) {
    Certificates.COURSE -> R.string.certificate_kind_course
    Certificates.TOOK_PART -> R.string.certificate_kind_took_part
    Certificates.ORGANISED -> R.string.certificate_kind_organised
    Certificates.PLACE -> R.string.certificate_kind_place
    Certificates.SERVICE -> R.string.certificate_kind_service
    else -> R.string.certificate_kind_other
})

/** The usual title of a kind ("Certificate of Participation"), changed freely before giving. */
@Composable
internal fun titleOf(kind: String): String = stringResource(when (kind) {
    Certificates.COURSE -> R.string.certificate_title_course
    Certificates.TOOK_PART -> R.string.certificate_title_took_part
    Certificates.ORGANISED -> R.string.certificate_title_organised
    Certificates.PLACE -> R.string.certificate_title_place
    Certificates.SERVICE -> R.string.certificate_title_service
    else -> R.string.certificate_title_other
})

/** The app's own standard words of a kind (when the organisation has not written its own), with their blanks. */
@Composable
internal fun standardWords(kind: String): String = stringResource(when (kind) {
    Certificates.COURSE -> R.string.certificate_template_course
    Certificates.TOOK_PART -> R.string.certificate_template_took_part
    Certificates.ORGANISED -> R.string.certificate_template_organised
    Certificates.PLACE -> R.string.certificate_template_place
    Certificates.SERVICE -> R.string.certificate_template_service
    else -> R.string.certificate_template_other
})

/** The line above the name: "This is to certify that", or "This certificate is presented to" for thanks and service. */
@Composable
internal fun openingOf(kind: String): String = stringResource(when (kind) {
    Certificates.ORGANISED, Certificates.SERVICE, Certificates.OTHER -> R.string.certificate_opening_presented
    else -> R.string.certificate_certify
})

/** A kind's words as the organisation keeps them, else the app's standard words. */
@Composable
internal fun wordsOf(settings: CertificateSettings, kind: String): String = settings.templates[kind] ?: standardWords(kind)

/**
 * Who signs now: each signing position chosen in certificates' settings, with its holders' names ("" when nobody holds
 * it), kept with each certificate as given.
 */
internal fun signersNow(settings: CertificateSettings, positions: List<Position>, holders: OfficeHolders): List<Pair<String, String>> =
    settings.signers.mapNotNull { id -> positions.firstOrNull { it.id == id } }
        .map { p -> p.name to holders.now.filter { it.positionId == p.id }.joinToString(", ") { it.name } }

/** Whose signature goes over each signer's line ([signersNow]'s order): the holder's email when one person holds it. */
internal fun signerEmails(settings: CertificateSettings, positions: List<Position>, holders: OfficeHolders): List<String?> =
    settings.signers.mapNotNull { id -> positions.firstOrNull { it.id == id } }
        .map { p -> holders.now.filter { it.positionId == p.id }.singleOrNull()?.email?.takeIf { it.isNotBlank() } }

/** The signatures kept as versions (by their ids), as pictures, read once; a missing one is null. */
@Composable
internal fun rememberSignatureImages(orgId: String, ids: List<String>): List<ByteArray?> {
    var images by remember(orgId, ids) { mutableStateOf<List<ByteArray?>>(emptyList()) }
    LaunchedEffect(orgId, ids) {
        if (ids.any { it.isNotEmpty() }) { val s = mv.mns.ngo.data.SignaturesSource(); images = ids.map { s.version(orgId, it) } }
    }
    return images
}

/** The approved signatures now, by email: shown on a certificate before it is given. */
@Composable
internal fun rememberApprovedSignatures(orgId: String): Map<String, ByteArray> {
    var all by remember(orgId) { mutableStateOf<Map<String, ByteArray>>(emptyMap()) }
    LaunchedEffect(orgId) {
        mv.mns.ngo.data.SignaturesSource().watchAll(orgId, approvedOnly = true).collect { a -> a.getOrNull()?.let { l -> all = l.associate { it.email to it.image } } }
    }
    return all
}

/** A certificate's page, the same drawing for its picture and its PDF: centred, the person's name large, signatures. */
@Composable
internal fun certificateBody(c: Certificate, images: List<ByteArray?> = emptyList()): DocumentPdf.Writer.() -> Unit {
    val certify = c.opening.ifBlank { stringResource(R.string.certificate_certify) }
    val given = stringResource(R.string.certificate_given_on, Dates.shown(c.issuedOn))
    val number = stringResource(R.string.certificate_number, c.number)
    val cancelled = if (c.cancelled) stringResource(R.string.certificate_cancelled_line, c.cancelReason) else ""
    val centre = Layout.Alignment.ALIGN_CENTER
    return {
        if (cancelled.isNotEmpty()) text(cancelled, 13f, bold = true, align = centre, color = android.graphics.Color.rgb(176, 0, 32), after = 10f)
        gap(30f)
        text(c.title, 26f, bold = true, align = centre, after = 26f)
        text(certify, 13f, align = centre, after = 14f)
        text(c.personName, 24f, bold = true, align = centre, after = 16f)
        text(c.words, 13.5f, align = centre, after = 30f)
        text(given, 11f, align = centre, after = 2f)
        text(number, 11f, align = centre, after = 20f)
        if (c.design.shows(Looks.PART_SIGNATURES)) signatures(c.signers.map { (position, name) -> name to position }, images)
    }
}

/** "Certificate of Participation. Aishath Ali. Given on 2 Mar 2026. Cancelled." */
@Composable
internal fun certificateLine(c: Certificate, withName: Boolean): String = listOfNotNull(c.title, c.personName.takeIf { withName },
    c.words.ifBlank { null }, stringResource(R.string.certificate_given_on, Dates.shown(c.issuedOn)),
    if (c.cancelled) stringResource(R.string.certificate_cancelled_said) else null).joinToString(". ")

/**
 * One certificate as given: a picture of its page (said in words to screen readers), shared as PDF; cancelled (with
 * the reason) by those who give certificates, never changed. [look]: the organisation's look it was given with.
 */
@Composable
internal fun CertificatePage(c: Certificate, look: OrgLook, orgName: String, canCancel: Boolean, busy: Boolean, notice: Notice?,
                             onCancel: (String) -> Unit, onBack: () -> Unit, images: List<ByteArray?> = emptyList()) {
    val context = LocalContext.current
    var cancelling by rememberSaveable(c.id) { mutableStateOf(false) }
    var reason by rememberSaveable(c.id) { mutableStateOf("") }
    var shareNotice by remember(c.id) { mutableStateOf<Notice?>(null) }
    BackHandler(enabled = !busy) { if (cancelling) cancelling = false else onBack() }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val body = certificateBody(c, images)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { Heading(stringResource(R.string.certificate_number, c.number)) }) {
        (shareNotice ?: notice)?.let { StatusText(it.spoken(), it.isError, paragraph) }
        if (c.cancelled) StatusText(stringResource(R.string.certificate_cancelled_line, c.cancelReason), isError = true, paragraph)
        mv.mns.ngo.ui.documents.PagePreview(listOf(c, look, images.map { it?.size }), listOf(certificateLine(c, withName = true),
            mv.mns.ngo.ui.documents.pageWords(look, c.design)).joinToString(". ")) {
            DocumentPdf.firstPage(look, c.design, orgName, rtl, body = body)
        }
        Button(onClick = {
            val pdf = runCatching { DocumentPdf.make(look, c.design, orgName, rtl, body) }.getOrNull()
            shareNotice = if (pdf == null) Notice(R.string.export_failed) else mv.mns.ngo.ui.ShareFile.share(context, pdf,
                context.getString(R.string.certificate_file_name, c.personName, c.number.replace('/', '-')), "application/pdf")
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.certificate_share)) }
        if (canCancel && !c.cancelled) {
            if (!cancelling) OutlinedButton(onClick = { cancelling = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.certificate_cancel))
            } else {
                Text(stringResource(R.string.certificate_cancel_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                Section {
                    Column(Modifier.padding(16.dp)) {
                        TextInput(reason, { reason = it }, stringResource(R.string.certificate_cancel_reason), kind = InputKind.Lines, enabled = !busy)
                    }
                }
                Button(onClick = { onCancel(reason) }, enabled = !busy && reason.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.certificate_cancel_yes))
                }
                OutlinedButton(onClick = { cancelling = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.certificate_cancel_keep))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.certificate_back)) }
    }
}

/**
 * Giving a certificate to [names] (one person, or several together), as a ministry or school does: its kind (those this
 * person may give, [kinds]), what it is for (chosen from [about], or typed), when, where, the role or place where the
 * kind asks, its title, and its words from the organisation's standard words with their blanks filled in; the words
 * for [first] are shown as they will read. Each person's own blanks (their grade, their place) come from [personal].
 * [onGive] gets the kind, the line above the name, the title, the words with blanks, and the blanks filled here.
 */
@Composable
internal fun GiveCertificatePage(names: String, kinds: List<String>, settings: CertificateSettings, about: List<String>, busy: Boolean, notice: Notice?,
                                 onGive: (kind: String, opening: String, title: String, words: String, values: Map<String, String>) -> Unit,
                                 onBack: () -> Unit, startKind: String = kinds.first(), start: Map<String, String> = emptyMap(),
                                 first: Map<String, String> = emptyMap(), preview: CertificatePreview? = null) {
    var kind by rememberSaveable { mutableStateOf(startKind.takeIf { it in kinds } ?: kinds.first()) }
    var what by rememberSaveable { mutableStateOf(start[CertificateWords.ABOUT].orEmpty()) }
    var dates by rememberSaveable { mutableStateOf(start[CertificateWords.DATES].orEmpty()) }
    var venue by rememberSaveable { mutableStateOf(start[CertificateWords.VENUE].orEmpty()) }
    var role by rememberSaveable { mutableStateOf(start[CertificateWords.ROLE].orEmpty()) }
    var place by rememberSaveable { mutableStateOf(1) }
    val standardTitle = titleOf(kind)
    val standard = wordsOf(settings, kind)
    var title by rememberSaveable(kind) { mutableStateOf(standardTitle) }
    var words by rememberSaveable(kind) { mutableStateOf(standard) }
    val placeWords = mv.mns.ngo.ui.classes.placeWord(place)
    val values = mapOf(CertificateWords.ABOUT to what, CertificateWords.DATES to dates, CertificateWords.VENUE to venue,
        CertificateWords.ROLE to role, CertificateWords.PLACE to if (kind == Certificates.PLACE) placeWords else "")
    val reads = CertificateWords.fill(words, values + first.filterValues { it.isNotBlank() })
    BackHandler(enabled = !busy, onBack = onBack)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { Heading(stringResource(R.string.certificate_give_heading, names)) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (kinds.size > 1) DropDownChoice(stringResource(R.string.certificate_kind), kinds.map { it to kindWords(it) }, kind, !busy) { kind = it }
                if (about.size > 1) DropDownChoice(stringResource(R.string.certificate_what_for), about.map { it to it }, what.takeIf { it in about },
                    !busy, search = about.size > 12) { what = it }
                TextInput(what, { what = it }, stringResource(R.string.certificate_about_field), enabled = !busy)
                TextInput(dates, { dates = it }, stringResource(R.string.certificate_dates_field), enabled = !busy,
                    help = stringResource(R.string.certificate_dates_help))
                if (kind == Certificates.TOOK_PART) TextInput(venue, { venue = it }, stringResource(R.string.certificate_venue_field), enabled = !busy)
                if (kind == Certificates.ORGANISED || kind == Certificates.SERVICE) TextInput(role, { role = it }, stringResource(R.string.certificate_role_field),
                    enabled = !busy, help = stringResource(R.string.certificate_role_help))
                if (kind == Certificates.PLACE && first[CertificateWords.PLACE].isNullOrBlank()) DropDownChoice(stringResource(R.string.certificate_which_place),
                    (1..5).map { it.toString() to mv.mns.ngo.ui.classes.placeWord(it) }, place.toString(), !busy) { place = it.toInt() }
            }
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.certificate_title_field), enabled = !busy)
                TextInput(words, { words = it }, stringResource(R.string.certificate_words_field), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.certificate_words_help))
            }
        }
        // As it will read, for the first person (each person's own grade or place filled in for them).
        val opening = openingOf(kind)
        StatusText(stringResource(R.string.certificate_reads, opening, reads), isError = false, paragraph, live = false)
        // And as it will print, before it is given (owner, 2026-12-20): a given certificate is numbered and never changed.
        preview?.let { p ->
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            // Its number comes when it is given: the year and "…" until then.
            val today = mv.mns.ngo.data.Conditions.today()
            val sample = Certificate("preview", today.take(4) + "/…", kind, opening, personName = p.firstName,
                title = title, words = reads, issuedOn = today, signers = p.signers, design = settings.designFor(kind))
            val body = certificateBody(sample, p.images)
            mv.mns.ngo.ui.SectionTitle(stringResource(R.string.certificate_preview))
            mv.mns.ngo.ui.documents.PagePreview(listOf(sample, p.look), mv.mns.ngo.ui.documents.pageWords(p.look, sample.design)) {
                DocumentPdf.firstPage(p.look, sample.design, p.orgName, rtl, body = body)
            }
        }
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        Button(onClick = { onGive(kind, opening, title, words, values) }, enabled = !busy && title.isNotBlank() && reads.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.certificate_give_now)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * How certificates look and who signs them (owner, 2026-12-18): live, each choice saved at once and seen by colleagues
 * at once; a sample certificate shows each change.
 */
@Composable
internal fun CertificateLookPage(settings: CertificateSettings, positions: List<Position>, holders: OfficeHolders, look: OrgLook, orgName: String,
                                 notice: Notice?, onChange: (Map<String, Any>) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    // Which design is being changed (owner, 2026-12-20: each kind of certificate its own layout and colours): the shared
    // one, used by every kind without its own, or one kind's.
    val shared = "shared"
    var forKind by rememberSaveable { mutableStateOf(shared) }
    val kind = forKind.takeIf { it != shared }
    val design = if (kind == null) settings.design else settings.designFor(kind)
    val sampleKind = kind ?: Certificates.TOOK_PART
    val sampleWords = CertificateWords.fill(wordsOf(settings, sampleKind), mapOf(CertificateWords.ABOUT to stringResource(R.string.certificate_sample_about),
        CertificateWords.DATES to Dates.shown(mv.mns.ngo.data.Conditions.today()), CertificateWords.PLACE to "1", CertificateWords.GRADE to "A"))
    val sample = Certificate("sample", java.time.LocalDate.now().year.toString() + "/1", sampleKind, openingOf(sampleKind),
        personName = stringResource(R.string.design_sample_signer), title = titleOf(sampleKind), words = sampleWords,
        issuedOn = mv.mns.ngo.data.Conditions.today(), signers = signersNow(settings, positions, holders), design = design)
    // The design before each change made here, per design being changed, so the last change can be undone (reviewer,
    // 2026-12-27: every choice saves at once, so undo is how a mistake is taken back).
    var before by remember { mutableStateOf(mapOf<String, List<DocDesign>>()) }
    // Saved merged into what is kept, so colours taken off are taken off the kept design too.
    fun keep(d: DocDesign) {
        val whole: Map<String, Any> = d.stored() + listOfNotNull(("main" to com.google.firebase.firestore.FieldValue.delete()).takeIf { d.main == null },
            ("accent" to com.google.firebase.firestore.FieldValue.delete()).takeIf { d.accent == null })
        onChange(if (kind == null) mapOf("design" to whole) else mapOf("designs" to mapOf(kind to whole)))
    }
    fun save(d: DocDesign) { before = before + (forKind to (before[forKind].orEmpty() + design).takeLast(20)); keep(d) }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val body = certificateBody(sample)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { Heading(stringResource(R.string.certificate_look)) }) {
        Section {
            DropDownChoice(stringResource(R.string.certificate_design_for), listOf(shared to stringResource(R.string.certificate_design_shared)) +
                Certificates.KINDS.map { it to kindWords(it) }, forKind) { forKind = it }
        }
        mv.mns.ngo.ui.documents.PagePreview(listOf(sample, look), mv.mns.ngo.ui.documents.pageWords(look, design)) {
            DocumentPdf.firstPage(look, design, orgName, rtl, body = body)
        }
        Text(stringResource(R.string.certificate_look_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        val ownDesign = kind != null && kind in settings.designs
        if (kind != null) {
            StatusText(stringResource(if (ownDesign) R.string.certificate_kind_own else R.string.certificate_kind_shared, kindWords(kind)), isError = false, paragraph)
            OutlinedButton(onClick = {
                onChange(mapOf("designs" to mapOf(kind to if (ownDesign) com.google.firebase.firestore.FieldValue.delete() else settings.design.stored())))
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (ownDesign) R.string.certificate_kind_use_shared else R.string.certificate_kind_make_own))
            }
        }
        val undo = before[forKind].orEmpty()
        if ((kind == null || ownDesign) && undo.isNotEmpty()) OutlinedButton(onClick = {
            before = before + (forKind to undo.dropLast(1)); keep(undo.last())
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.design_undo)) }
        if (kind == null || ownDesign) mv.mns.ngo.ui.documents.DesignChoices(design, CERTIFICATE_PARTS, true, look,
            onColours = { main, accent -> save(design.copy(main = main, accent = accent)) }) { save(it) }
        if (kind == null || ownDesign) mv.mns.ngo.ui.documents.ElementsEditor(design, look, orgName, true, body) { save(design.copy(elements = it)) }
        // Each kind's standard words, written live (owner, 2026-12-18: professional words to start, changed when wanted).
        mv.mns.ngo.ui.SectionTitle(stringResource(R.string.certificate_standard_words))
        Text(stringResource(R.string.certificate_blanks_help), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Certificates.KINDS.forEach { kind ->
                    androidx.compose.runtime.key(kind) {
                        val (text, type) = mv.mns.ngo.ui.documents.liveText(wordsOf(settings, kind)) { onChange(mapOf("templates" to mapOf(kind to it.trim()))) }
                        TextInput(text, type, kindWords(kind), kind = InputKind.Lines)
                    }
                }
            }
        }
        if (settings.templates.isNotEmpty()) OutlinedButton(onClick = { onChange(mapOf("templates" to com.google.firebase.firestore.FieldValue.delete())) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.certificate_standard_again)) }
        if (positions.isNotEmpty()) Section {
            MultiDropDownChoice(stringResource(R.string.certificate_signers), positions.map { it.id to it.name }, settings.signers.toSet()) { picked ->
                onChange(mapOf("signers" to positions.map { it.id }.filter { it in picked }.take(Certificates.MOST_SIGNERS)))
            }
        }
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.certificate_back)) }
    }
}

/** A certificate given with the organisation's look as it is now, kept as a version so it shows the same later. */
internal suspend fun giveCertificates(source: CertificatesSource, lookSource: mv.mns.ngo.data.LookSource, orgId: String, look: OrgLook,
                                      people: List<mv.mns.ngo.data.CertificateFor>, kind: String, opening: String, title: String,
                                      words: (mv.mns.ngo.data.CertificateFor) -> String, signers: List<Pair<String, String>>,
                                      settings: CertificateSettings, actor: Actor,
                                      fromKind: String = "", fromId: String = "", fromName: String = "",
                                      signerEmails: List<String?> = emptyList()): Result<List<Certificate>> {
    val forClass = fromId.takeIf { fromKind == Certificates.FROM_CLASS }
    val version = lookSource.keep(orgId, look, actor, forClass = forClass, forCertificate = kind.takeIf { forClass == null }).orEmpty()
    // Each signer's approved signature as it is now, kept so the certificate shows it the same later (owner, 2026-12-20).
    val signatures = signerEmails.map { email -> email?.let { mv.mns.ngo.data.SignaturesSource().keep(orgId, it, actor) }.orEmpty() }
    return source.issue(orgId, people, kind, opening, title, words, mv.mns.ngo.data.Conditions.today(), signers, settings.designFor(kind), version, actor,
        fromKind, fromId, fromName, signatures)
}

/**
 * Certificates for every member, from the Menu: their own (given to their record or their email), and checking any
 * certificate by its number: whose it is, what for, when, and whether it was cancelled.
 */
@Composable
fun CertificatesArea(membership: Membership, actor: Actor, myKey: String?, onBack: () -> Unit,
                     source: CertificatesSource = CertificatesSource(), lookSource: mv.mns.ngo.data.LookSource = mv.mns.ngo.data.LookSource()) {
    val orgId = membership.orgId
    var byEmail by remember(orgId) { mutableStateOf<List<Certificate>>(emptyList()) }
    var byRecord by remember(orgId, myKey) { mutableStateOf<List<Certificate>>(emptyList()) }
    LaunchedEffect(orgId) { source.watchMine(orgId, actor.email).collect { a -> a.getOrNull()?.let { byEmail = it } } }
    LaunchedEffect(orgId, myKey) { if (myKey != null) source.watchFor(orgId, myKey).collect { a -> a.getOrNull()?.let { byRecord = it } } }
    var orgLook by remember(orgId) { mutableStateOf(OrgLook()) }
    LaunchedEffect(orgId) { lookSource.watch(orgId).collect { a -> a.getOrNull()?.let { orgLook = it } } }
    val mine = (byEmail + byRecord).distinctBy { it.id }.sortedByDescending { it.issuedOn + it.number.substringAfter('/').padStart(8, '0') }
    var open by remember { mutableStateOf<Certificate?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var checkingPage by rememberSaveable { mutableStateOf(false) }
    // Setting up certificates from the Menu (owner, 2026-12-20: it was only at the bottom of a member's record, out of
    // reach of one who sets up certificates without seeing members).
    val canSetUp = membership.can(mv.mns.ngo.data.Permission.SetUpCertificates.id) || membership.can(mv.mns.ngo.data.Permission.ManageOrganisation.id)
    val gives = Certificates.kindsGiven(membership::can)
    var designing by rememberSaveable { mutableStateOf(false) }
    if (designing && canSetUp) {
        var settings by remember(orgId) { mutableStateOf(CertificateSettings()) }
        var positions by remember(orgId) { mutableStateOf<List<Position>>(emptyList()) }
        var holders by remember(orgId) { mutableStateOf(OfficeHolders()) }
        var notice by remember { mutableStateOf<Notice?>(null) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        LaunchedEffect(orgId) { source.watchSettings(orgId).collect { a -> a.getOrNull()?.let { settings = it } } }
        LaunchedEffect(orgId) { mv.mns.ngo.data.PositionsSource().watchList(orgId).collect { a -> a.getOrNull()?.let { positions = it } } }
        LaunchedEffect(orgId) { mv.mns.ngo.data.OfficeHoldersSource().watchAll(orgId).collect { a -> a.getOrNull()?.let { holders = it } } }
        CertificateLookPage(settings, positions, holders, orgLook, membership.name.orEmpty(), notice,
            onChange = { changes ->
                scope.launch { notice = (source.changeSettings(orgId, changes, actor) as? mv.mns.ngo.data.ActionResult.Problem)?.let { Notice(it.message) } }
            },
            onBack = { designing = false; returnTo = "look" })
        return
    }
    open?.let { c ->
        val look = keptLook(orgId, c.lookVersion, orgLook, lookSource)
        CertificatePage(c, look, membership.name.orEmpty(), canCancel = false, busy = false, notice = null, onCancel = {},
            images = rememberSignatureImages(orgId, c.signatures),
            onBack = { returnTo = "c-${c.id}"; open = null })
        return
    }
    if (checkingPage) {
        CheckPage(orgId, source, onBack = { checkingPage = false; returnTo = "check" })
        return
    }
    BackHandler(onBack = onBack)
    val rows = buildList {
        add(ClassicRow.Action("check", stringResource(R.string.certificate_check)) { checkingPage = true })
        if (canSetUp) add(ClassicRow.Action("look", stringResource(R.string.certificate_look)) { designing = true })
        // Each kind is given where it belongs, so a certificate says what it was for: said here to those who give.
        if (gives.isNotEmpty()) {
            add(ClassicRow.Heading("h-giving", stringResource(R.string.certificates_giving)))
            if (Certificates.COURSE in gives) add(ClassicRow.Line("give-course", stringResource(R.string.certificates_give_course)))
            if (gives.any { it in listOf(Certificates.TOOK_PART, Certificates.ORGANISED, Certificates.PLACE) })
                add(ClassicRow.Line("give-activity", stringResource(R.string.certificates_give_activity)))
            if (gives.any { it in listOf(Certificates.SERVICE, Certificates.OTHER) }) add(ClassicRow.Line("give-member", stringResource(R.string.certificates_give_member)))
        }
        add(ClassicRow.Heading("h-mine", stringResource(R.string.certificates_mine)))
        if (mine.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.certificates_mine_none), tone = ClassicRow.EMPTY))
        mine.forEach { c -> add(ClassicRow.Item("c-${c.id}", c.title, certificateLine(c, withName = false), stringResource(R.string.org_open)) { open = c }) }
        add(ClassicRow.Action("back", stringResource(R.string.menu_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.certificates_heading)) }, rows = rows, focusId = returnTo)
}

/**
 * Checking a certificate by its number (as printed on it): whose it is, what for and when, or that it was cancelled
 * (and why), or that there is none with that number.
 */
@Composable
private fun CheckPage(orgId: String, source: CertificatesSource, onBack: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Certificate?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { Heading(stringResource(R.string.certificate_check)) }) {
        Text(stringResource(R.string.certificate_check_about), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(typed, { typed = it; found = null; problem = null }, stringResource(R.string.certificate_number_field), enabled = !checking)
            }
        }
        Button(onClick = {
            val number = Certificates.numberTyped(typed)
            if (number == null) { problem = context.getString(R.string.certificate_number_wrong); found = null; return@Button }
            checking = true
            scope.launch {
                source.check(orgId, number).fold(
                    onSuccess = { c -> found = c; problem = if (c == null) context.getString(R.string.certificate_check_none, number) else null },
                    onFailure = { problem = context.getString(mv.mns.ngo.data.messageForDatabaseError(it)); found = null })
                checking = false
            }
        }, enabled = !checking && typed.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.certificate_check_now))
        }
        when {
            checking -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            found != null -> found?.let { c -> StatusText(stringResource(if (c.cancelled) R.string.certificate_check_cancelled else R.string.certificate_check_real,
                c.number, certificateLine(c, withName = true)), isError = c.cancelled, paragraph) }
            problem != null -> StatusText(problem!!, isError = true, paragraph)
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.certificate_back)) }
    }
}

/** The look a certificate was given with (its kept version), or today's until it is read, or when it cannot be. */
@Composable
internal fun keptLook(orgId: String, version: String, now: OrgLook, lookSource: mv.mns.ngo.data.LookSource): OrgLook {
    var kept by remember(version) { mutableStateOf<OrgLook?>(null) }
    LaunchedEffect(version) { if (version.isNotEmpty()) kept = lookSource.version(orgId, version) }
    return kept ?: now
}

/** What giving a certificate needs: how certificates look, and who signs them now. */
internal class CertificateGiving(val settings: CertificateSettings, val signers: List<Pair<String, String>>, val signerEmails: List<String?> = emptyList(),
                                  /** The signers' approved signatures now, for the page before giving. */
                                  val images: List<ByteArray?> = emptyList())

/** What the page before giving needs to show the certificate as it will print: for the first person given it. */
internal class CertificatePreview(val look: OrgLook, val orgName: String, val firstName: String, val signers: List<Pair<String, String>>,
                                  /** Each signer's signature now, in the signers' order (null: none yet). */
                                  val images: List<ByteArray?> = emptyList())

/** Certificates' settings and their signers' names, live, for giving certificates outside a member's record (a class). */
@Composable
internal fun rememberCertificateGiving(orgId: String): CertificateGiving {
    var settings by remember(orgId) { mutableStateOf(CertificateSettings()) }
    var positions by remember(orgId) { mutableStateOf<List<Position>>(emptyList()) }
    var holders by remember(orgId) { mutableStateOf(OfficeHolders()) }
    LaunchedEffect(orgId) { CertificatesSource().watchSettings(orgId).collect { a -> a.getOrNull()?.let { settings = it } } }
    LaunchedEffect(orgId) { mv.mns.ngo.data.PositionsSource().watchList(orgId).collect { a -> a.getOrNull()?.let { positions = it } } }
    LaunchedEffect(orgId) { mv.mns.ngo.data.OfficeHoldersSource().watchAll(orgId).collect { a -> a.getOrNull()?.let { holders = it } } }
    val emails = signerEmails(settings, positions, holders)
    val approved = rememberApprovedSignatures(orgId)
    return CertificateGiving(settings, signersNow(settings, positions, holders), emails, emails.map { it?.let(approved::get) })
}
