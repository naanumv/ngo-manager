package mv.mns.ngo.ui.members

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FlexDate
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.Letter
import mv.mns.ngo.data.LetterSettings
import mv.mns.ngo.data.LettersSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OfficeHolders
import mv.mns.ngo.data.OfficeHoldersSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.PositionsSource
import mv.mns.ngo.data.ServiceEntry
import mv.mns.ngo.data.ServiceLine
import mv.mns.ngo.data.ServiceRecord
import mv.mns.ngo.data.ServiceSource
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.activities.kindName
import mv.mns.ngo.ui.spoken
import java.text.SimpleDateFormat
import java.util.Locale

/** A [FlexDate] as people read it: "2019", "March 2019" or "1 Mar 2019". */
internal fun flexShown(value: String): String = when (FlexDate.precision(value)) {
    FlexDate.YEAR -> value
    FlexDate.MONTH -> runCatching {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM", Locale.ROOT).parse(value)!!)
    }.getOrDefault(value)
    else -> Dates.shown(value)
}

/** "From 2019 to March 2021", "Since 1 Jan 2026", or one day. */
@Composable
private fun period(from: String, to: String): String = when {
    from.isEmpty() && to.isEmpty() -> ""
    from == to -> flexShown(from)
    to.isEmpty() -> stringResource(R.string.service_since, flexShown(from))
    from.isEmpty() -> stringResource(R.string.service_until, flexShown(to))
    else -> stringResource(R.string.service_from_to, flexShown(from), flexShown(to))
}

/** One line of the record in words: "Treasurer", "Chair, Education committee", "Workshop on voting rights". */
@Composable
private fun lineWords(line: ServiceLine): String = when (line.kind) {
    ServiceLine.JOINED -> stringResource(R.string.service_joined, line.title)
    ServiceLine.POSITION -> line.title
    ServiceLine.GROUP -> listOf(line.title, line.place).filter { it.isNotBlank() }.joinToString(", ")
    ServiceLine.ACTIVITY -> line.title.ifBlank { kindName(line.place) }
    else -> listOf(line.title, line.place).filter { it.isNotBlank() }.joinToString(", ")
}

/** Where the service record is inside a member's page. */
private sealed interface ServicePlace {
    data object Record : ServicePlace
    data object Since : ServicePlace
    data class Entry(val entry: ServiceEntry?) : ServicePlace
    data object WriteLetter : ServicePlace
    data object LetterLook : ServicePlace
    /** An issued letter: its page as issued, shared as PDF or saved as a Word file. */
    data class Issued(val id: String) : ServicePlace
    data object GiveCertificate : ServicePlace
    data class CertificateOpen(val id: String) : ServicePlace
    data object CertificateLook : ServicePlace
}

/**
 * A member's service record (from their page): when they joined, positions they held, committees
 * and teams they served on, activities they took part in, and earlier service entered by hand;
 * and reference letters made from it. [registeredOn]: when the register first had them, used
 * until a "member since" date is entered.
 */
@Composable
fun ServiceArea(
    membership: Membership,
    actor: Actor,
    person: Person,
    registeredOn: String?,
    activities: List<Activity>,
    onBack: () -> Unit,
    source: ServiceSource = ServiceSource(),
    letters: LettersSource = LettersSource(),
    holdersSource: OfficeHoldersSource = OfficeHoldersSource(),
    groupsSource: GroupsSource = GroupsSource(),
    positionsSource: PositionsSource = PositionsSource(),
    lookSource: mv.mns.ngo.data.LookSource = mv.mns.ngo.data.LookSource(),
    certificates: mv.mns.ngo.data.CertificatesSource = mv.mns.ngo.data.CertificatesSource()
) {
    val orgId = membership.orgId
    val orgName = membership.name.orEmpty()
    val canEdit = membership.can(Permission.EditPeople.id)
    val canWrite = membership.can(Permission.WriteLetters.id)
    // Letters' design and words: those who set up members, or run the organisation (owner, 2026-12-18).
    val canSetLook = membership.can(Permission.ManageOrganisation.id) || membership.can(Permission.SetUpMembers.id)
    // Certificates (owner, 2026-12-18): given by those with the permission; their design and signers by them or those
    // who run the organisation.
    // By kind (owner, 2026-12-18): the kinds this person may give, each a permission given to them, their position or
    // committee; the standard words, look and signers by those who set up certificates.
    val kinds = mv.mns.ngo.data.Certificates.kindsGiven { membership.can(it) }
    val canGive = kinds.isNotEmpty()
    val canSetCertificates = membership.can(Permission.SetUpCertificates.id) || membership.can(Permission.ManageOrganisation.id)
    var given by remember { mutableStateOf<List<mv.mns.ngo.data.Certificate>>(emptyList()) }
    var certificateSettings by remember { mutableStateOf(mv.mns.ngo.data.CertificateSettings()) }
    LaunchedEffect(orgId, person.id) { certificates.watchFor(orgId, person.id).collect { a -> a.getOrNull()?.let { given = it } } }
    LaunchedEffect(orgId) { if (canGive || canSetCertificates) certificates.watchSettings(orgId).collect { a -> a.getOrNull()?.let { certificateSettings = it } } }
    var orgLook by remember { mutableStateOf(mv.mns.ngo.data.OrgLook()) }
    var record by remember { mutableStateOf(ServiceRecord()) }
    var holders by remember { mutableStateOf(OfficeHolders()) }
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    var positions by remember { mutableStateOf<List<Position>>(emptyList()) }
    var look by remember { mutableStateOf(LetterSettings()) }
    var issued by remember { mutableStateOf<List<Letter>>(emptyList()) }
    var place by remember { mutableStateOf<ServicePlace>(ServicePlace.Record) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(orgId, person.id) { source.watch(orgId, person.id).collect { a -> a.getOrNull()?.let { record = it } } }
    LaunchedEffect(orgId) { holdersSource.watchAll(orgId).collect { a -> a.getOrNull()?.let { holders = it } } }
    LaunchedEffect(orgId) { groupsSource.watchList(orgId).collect { a -> a.getOrNull()?.let { groups = it } } }
    LaunchedEffect(orgId) { positionsSource.watchList(orgId).collect { a -> a.getOrNull()?.let { positions = it } } }
    LaunchedEffect(orgId) { if (canWrite || canSetLook) letters.watchSettings(orgId).collect { a -> a.getOrNull()?.let { look = it } } }
    LaunchedEffect(orgId, person.id) { letters.watchFor(orgId, person.id).collect { a -> a.getOrNull()?.let { issued = it } } }
    LaunchedEffect(orgId) { lookSource.watch(orgId).collect { a -> a.getOrNull()?.let { orgLook = it } } }
    // The letterhead is the organisation's look's; letters set up before it keep their own lines until it has some.
    fun withLetterhead(l: mv.mns.ngo.data.OrgLook) = if (l.letterhead.isBlank()) l.copy(letterhead = look.heading) else l

    val lines = ServiceLine.recordOf(person.id, record, registeredOn, holders, groups, activities, orgName)
    fun go(to: ServicePlace) { notice = null; place = to }
    fun saveRecord(after: ServiceRecord, back: String?) {
        busy = true
        scope.launch {
            when (val result = source.save(orgId, person, after, actor)) {
                ActionResult.Done -> { notice = Notice(R.string.service_saved, isError = false); returnTo = back; place = ServicePlace.Record }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }
    // A letter already issued, saved again as a document.
    var saving by remember { mutableStateOf<Letter?>(null) }
    val signatures = look.signers.mapNotNull { id -> positions.firstOrNull { it.id == id } }
        .map { p -> p.name to holders.now.filter { it.positionId == p.id }.joinToString(", ") { it.name } }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mv.mns.ngo.ui.home.SharedContent.DOCX)) { uri ->
        val letter = saving ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        notice = runCatching {
            context.contentResolver.openOutputStream(uri)!!.use {
                it.write(mv.mns.ngo.data.Docx.fromHtml(letterDocument(withLetterhead(orgLook).letterhead, look.closing, letter, signatures, context.getString(R.string.letter_ref, letter.number),
                    context.getString(R.string.letter_date, Dates.shown(letter.issuedOn)))))
            }
        }.fold({ Notice(R.string.letter_saved, isError = false) }, { Notice(R.string.export_failed) })
    }
    fun saveAsDocument(letter: Letter) {
        saving = letter
        saveFile.launch(context.getString(R.string.letter_file_name, person.name, letter.number.replace('/', '-')))
    }

    when (val shown = place) {
        ServicePlace.Record -> {
            BackHandler(onBack = onBack)
            val openLabel = stringResource(R.string.org_open)
            val byHand = stringResource(R.string.service_by_hand)
            ClassicPage(
                top = { Heading(stringResource(R.string.service_heading, person.name)) },
                focusId = returnTo,
                rows = buildList {
                    notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
                    if (canWrite) add(ClassicRow.Action("letter", stringResource(R.string.letter_write), ClassicRow.FILLED) { go(ServicePlace.WriteLetter) })
                    if (canGive) add(ClassicRow.Action("certificate", stringResource(R.string.certificate_give)) { go(ServicePlace.GiveCertificate) })
                    if (canEdit) {
                        add(ClassicRow.Action("since", if (record.memberSince.isEmpty()) stringResource(R.string.service_since_add)
                            else stringResource(R.string.service_since_change, flexShown(record.memberSince))) { go(ServicePlace.Since) })
                        add(ClassicRow.Action("add", stringResource(R.string.service_add)) { go(ServicePlace.Entry(null)) })
                    }
                    add(ClassicRow.Heading("h-record", pluralStringResource(R.plurals.service_count, lines.size, lines.size)))
                    if (lines.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.service_none), tone = ClassicRow.EMPTY))
                    lines.forEachIndexed { index, line ->
                        val entry = if (line.byHand && line.kind == ServiceLine.OTHER) record.entries.firstOrNull { it.title == line.title && it.from == line.from } else null
                        add(ClassicRow.Item("l$index-${entry?.id.orEmpty()}", lineWords(line),
                            listOf(period(line.from, line.to), byHand.takeIf { line.byHand }.orEmpty()).filter { it.isNotBlank() }.joinToString(". ").ifEmpty { null },
                            openLabel, onClick = if (canEdit && entry != null) ({ go(ServicePlace.Entry(entry)) }) else null))
                    }
                    if (issued.isNotEmpty()) {
                        add(ClassicRow.Heading("h-letters", pluralStringResource(R.plurals.letters_issued, issued.size, issued.size)))
                        issued.forEach { letter ->
                            add(ClassicRow.Item("letter-${letter.id}", stringResource(R.string.letter_ref, letter.number),
                                listOf(Dates.shown(letter.issuedOn), letter.about).joinToString(". "),
                                stringResource(R.string.org_open)) { returnTo = "letter-${letter.id}"; go(ServicePlace.Issued(letter.id)) })
                        }
                    }
                    if (given.isNotEmpty()) {
                        add(ClassicRow.Heading("h-certificates", pluralStringResource(R.plurals.certificates_given, given.size, given.size)))
                        given.forEach { c ->
                            add(ClassicRow.Item("cert-${c.id}", c.title, mv.mns.ngo.ui.certificates.certificateLine(c, withName = false),
                                stringResource(R.string.org_open)) { returnTo = "cert-${c.id}"; go(ServicePlace.CertificateOpen(c.id)) })
                        }
                    }
                    if (canSetLook) add(ClassicRow.Action("look", stringResource(R.string.letter_look)) { go(ServicePlace.LetterLook) })
                    if (canSetCertificates) add(ClassicRow.Action("certificate-look", stringResource(R.string.certificate_look)) { go(ServicePlace.CertificateLook) })
                    add(ClassicRow.Action("back", stringResource(R.string.back_to_member, person.name), onClick = onBack))
                }
            )
        }
        ServicePlace.Since -> {
            BackHandler(enabled = !busy) { go(ServicePlace.Record) }
            var since by rememberSaveable { mutableStateOf(record.memberSince) }
            Page(top = { Heading(stringResource(R.string.service_since_heading, person.name)) }) {
                Text(stringResource(R.string.service_since_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                Section { FlexDateInput(stringResource(R.string.service_member_since), since, !busy) { since = it } }
                notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
                Button(onClick = { saveRecord(record.copy(memberSince = since), "since") }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.access_save_button)) }
                OutlinedButton(onClick = { go(ServicePlace.Record) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.service_back))
                }
            }
        }
        is ServicePlace.Entry -> {
            BackHandler(enabled = !busy) { go(ServicePlace.Record) }
            EntryPage(shown.entry, busy, notice,
                onSave = { saved ->
                    val others = record.entries.filter { it.id != saved.id }
                    saveRecord(record.copy(entries = others + saved), "add")
                },
                onRemove = { saveRecord(record.copy(entries = record.entries.filter { it.id != shown.entry?.id }), "add") },
                onBack = { go(ServicePlace.Record) })
        }
        ServicePlace.WriteLetter -> {
            BackHandler(enabled = !busy) { go(ServicePlace.Record) }
            LetterPage(person, orgName, record, lines, groups, activities, busy, notice,
                onIssue = { about, text ->
                    busy = true
                    notice = null
                    scope.launch {
                        // The look it is issued with, kept as it is now, so the letter shows the same later.
                        val version = lookSource.keep(orgId, orgLook, actor).orEmpty()
                        // Each signing position's holder, with their approved signature kept as it is now (one holder only).
                        val signers = look.signers.mapNotNull { id -> positions.firstOrNull { it.id == id } }.map { p ->
                            val holding = holders.now.filter { it.positionId == p.id }
                            mv.mns.ngo.data.Signer(holding.joinToString(", ") { it.name }, p.name,
                                holding.singleOrNull()?.email?.takeIf { it.isNotBlank() }?.let { mv.mns.ngo.data.SignaturesSource().keep(orgId, it, actor) }.orEmpty())
                        }
                        letters.issue(orgId, person, about, text, Conditions.today(), actor, look.design, version, signers).fold(
                            onSuccess = { letter -> notice = Notice(R.string.letter_issued, isError = false, args = listOf(letter.number)); place = ServicePlace.Issued(letter.id) },
                            onFailure = { notice = Notice(mv.mns.ngo.data.messageForDatabaseError(it)) }
                        )
                        busy = false
                    }
                },
                onBack = { go(ServicePlace.Record) })
        }
        is ServicePlace.Issued -> {
            val letter = issued.firstOrNull { it.id == shown.id }
            val back = { returnTo = "letter-${shown.id}"; go(ServicePlace.Record) }
            BackHandler(enabled = !busy, onBack = back)
            if (letter == null) { LaunchedEffect(issued) { if (issued.isNotEmpty()) back() }; return }
            // As issued: the look of its version (today's for letters issued before designs), and its own design.
            var issuedLook by remember(letter.id) { mutableStateOf<mv.mns.ngo.data.OrgLook?>(null) }
            LaunchedEffect(letter.id, orgLook) {
                issuedLook = letter.lookVersion.takeIf { it.isNotEmpty() }?.let { lookSource.version(orgId, it) } ?: orgLook
            }
            val shownLook = withLetterhead(issuedLook ?: orgLook)
            val ref = stringResource(R.string.letter_ref, letter.number)
            val date = stringResource(R.string.letter_date, Dates.shown(letter.issuedOn))
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            val images = mv.mns.ngo.ui.certificates.rememberSignatureImages(orgId, letter.signers.map { it.version })
            val body = letterBody(letter, look.closing, signatures, ref, date, images)
            Page(top = { Heading(ref) }) {
                notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
                mv.mns.ngo.ui.documents.PagePreview(listOf(letter.id, shownLook, signatures, images.map { it?.size }), mv.mns.ngo.ui.documents.pageWords(shownLook, letter.design)) {
                    mv.mns.ngo.ui.documents.DocumentPdf.firstPage(shownLook, letter.design, orgName, rtl, body = body)
                }
                Button(onClick = {
                    val pdf = runCatching { mv.mns.ngo.ui.documents.DocumentPdf.make(shownLook, letter.design, orgName, rtl, body) }.getOrNull()
                    notice = if (pdf == null) Notice(R.string.export_failed) else mv.mns.ngo.ui.ShareFile.share(context, pdf,
                        context.getString(R.string.letter_file_name, person.name, letter.number.replace('/', '-')) + ".pdf", "application/pdf")
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.letter_share_pdf))
                }
                OutlinedButton(onClick = { saveAsDocument(letter) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.letter_save_word))
                }
                OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.service_back)) }
            }
        }
        ServicePlace.GiveCertificate -> {
            val approvedSignatures = mv.mns.ngo.ui.certificates.rememberApprovedSignatures(orgId)
            mv.mns.ngo.ui.certificates.GiveCertificatePage(person.name, kinds, certificateSettings,
                lines.map { lineWords(it) }.filter { it.isNotBlank() }.distinct(), busy, notice,
                preview = mv.mns.ngo.ui.certificates.CertificatePreview(orgLook, orgName, person.name,
                    mv.mns.ngo.ui.certificates.signersNow(certificateSettings, positions, holders),
                    mv.mns.ngo.ui.certificates.signerEmails(certificateSettings, positions, holders).map { it?.let(approvedSignatures::get) }),
                onGive = { kind, opening, title, words, values ->
                    busy = true
                    notice = null
                    scope.launch {
                        mv.mns.ngo.ui.certificates.giveCertificates(certificates, lookSource, orgId, orgLook,
                            listOf(mv.mns.ngo.data.CertificateFor(person.id, person.name)), kind, opening, title,
                            { mv.mns.ngo.data.CertificateWords.fill(words, values) },
                            mv.mns.ngo.ui.certificates.signersNow(certificateSettings, positions, holders), certificateSettings, actor,
                            signerEmails = mv.mns.ngo.ui.certificates.signerEmails(certificateSettings, positions, holders)).fold(
                            onSuccess = { made -> notice = Notice(R.string.certificate_given, isError = false, args = listOf(made.first().number))
                                place = ServicePlace.CertificateOpen(made.first().id) },
                            onFailure = { notice = Notice(mv.mns.ngo.data.messageForDatabaseError(it)) })
                        busy = false
                    }
                },
                onBack = { go(ServicePlace.Record) })
        }
        is ServicePlace.CertificateOpen -> {
            val c = given.firstOrNull { it.id == shown.id }
            val back = { returnTo = "cert-${shown.id}"; go(ServicePlace.Record) }
            if (c == null) { BackHandler(onBack = back); LaunchedEffect(given) { if (given.isNotEmpty()) back() }; return }
            mv.mns.ngo.ui.certificates.CertificatePage(c, mv.mns.ngo.ui.certificates.keptLook(orgId, c.lookVersion, orgLook, lookSource), orgName,
                canCancel = membership.can(mv.mns.ngo.data.Certificates.permissionFor(c.kind)), busy = busy, notice = notice,
                images = mv.mns.ngo.ui.certificates.rememberSignatureImages(orgId, c.signatures),
                onCancel = { reason ->
                    busy = true
                    scope.launch {
                        notice = when (val r = certificates.cancel(orgId, c, reason, actor)) {
                            ActionResult.Done -> Notice(R.string.certificate_cancelled, isError = false)
                            is ActionResult.Problem -> Notice(r.message)
                        }
                        busy = false
                    }
                }, onBack = back)
        }
        ServicePlace.CertificateLook -> {
            mv.mns.ngo.ui.certificates.CertificateLookPage(certificateSettings, positions, holders, orgLook, orgName, notice,
                onChange = { changes ->
                    scope.launch { notice = (certificates.changeSettings(orgId, changes, actor) as? ActionResult.Problem)?.let { Notice(it.message) } }
                },
                onBack = { returnTo = "certificate-look"; go(ServicePlace.Record) })
        }
        ServicePlace.LetterLook -> {
            BackHandler(enabled = !busy) { go(ServicePlace.Record) }
            LetterLookPage(look, positions, withLetterhead(orgLook), orgName, notice,
                onChange = { changes ->
                    scope.launch { notice = (letters.changeSettings(orgId, changes, actor) as? ActionResult.Problem)?.let { Notice(it.message) } }
                },
                onBack = { returnTo = "look"; go(ServicePlace.Record) })
        }
    }
}

/**
 * A date as far as it is known: a drop-down for how exactly (a day, a month, a year), then the
 * date, or only the year typed. [value] is a [FlexDate]; "" when not given.
 */
@Composable
private fun FlexDateInput(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    var precision by rememberSaveable { mutableStateOf(if (value.isEmpty()) FlexDate.DAY else FlexDate.precision(value)) }
    DropDownChoice(
        stringResource(R.string.service_how_exact, label),
        listOf(FlexDate.DAY to stringResource(R.string.service_exact_day), FlexDate.MONTH to stringResource(R.string.service_exact_month),
            FlexDate.YEAR to stringResource(R.string.service_exact_year)),
        precision, enabled
    ) { chosen ->
        precision = chosen
        // What was given stays, cut to the new precision ("2019-03-01" as a year is "2019").
        if (value.isNotEmpty()) onChange(FlexDate.cut(fullDate(value), chosen))
    }
    if (precision == FlexDate.YEAR) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            TextInput(value.take(4), { typed -> onChange(typed.filter { it.isDigit() }.take(4)) }, label, kind = InputKind.Number, enabled = enabled)
        }
    } else {
        DateChoice(label, value.takeIf { it.isNotEmpty() }?.let { fullDate(it) }, enabled) { picked -> onChange(picked?.let { FlexDate.cut(it, precision) }.orEmpty()) }
    }
}

/** A [FlexDate] as a full day for the date picker: "2019" is 1 Jan 2019, "2019-03" is 1 Mar 2019. */
private fun fullDate(value: String): String = when (value.trimEnd('-').length) {
    4 -> value.take(4) + "-01-01"
    7 -> value.take(7) + "-01"
    else -> value.take(10)
}

/** Earlier service entered by hand: what, where, from and to (as far as known), and where it was found. */
@Composable
private fun EntryPage(existing: ServiceEntry?, busy: Boolean, notice: Notice?, onSave: (ServiceEntry) -> Unit, onRemove: () -> Unit, onBack: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var where by rememberSaveable { mutableStateOf(existing?.place.orEmpty()) }
    var from by rememberSaveable { mutableStateOf(existing?.from.orEmpty()) }
    var to by rememberSaveable { mutableStateOf(existing?.to.orEmpty()) }
    var still by rememberSaveable { mutableStateOf(existing != null && existing.to.isEmpty()) }
    var source by rememberSaveable { mutableStateOf(existing?.source.orEmpty()) }
    var missing by remember { mutableStateOf(false) }
    Page(top = { Heading(if (existing == null) stringResource(R.string.service_add) else existing.title) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it; missing = false }, stringResource(R.string.service_title), kind = InputKind.Words,
                    error = if (missing) stringResource(R.string.service_title_missing) else null,
                    help = stringResource(R.string.service_title_help), enabled = !busy)
                TextInput(where, { where = it }, stringResource(R.string.service_where), kind = InputKind.Words,
                    help = stringResource(R.string.service_where_help), enabled = !busy)
            }
        }
        Section { FlexDateInput(stringResource(R.string.service_from), from, !busy) { from = it } }
        Section {
            CheckRow(stringResource(R.string.service_still), null, still, !busy) { still = it; if (it) to = "" }
            if (!still) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FlexDateInput(stringResource(R.string.service_to), to, !busy) { to = it }
            }
        }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(source, { source = it }, stringResource(R.string.service_source), help = stringResource(R.string.service_source_help), enabled = !busy)
            }
        }
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Button(onClick = {
            if (title.isBlank()) missing = true
            else onSave(ServiceEntry(existing?.id ?: ServiceEntry.newId(), title.trim(), where.trim(), from, if (still) "" else to, source.trim()))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.access_save_button)) }
        if (existing != null) {
            OutlinedButton(onClick = onRemove, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.service_remove))
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.service_back)) }
    }
}

private const val WHOLE = "whole"
private const val ACTIVITY = "activity"
private const val GROUP = "group"
private const val PERIOD = "period"

/**
 * Writing a reference letter: about the whole service, one activity, one committee, or a period.
 * The app writes a first draft from the record; the person edits it; issuing numbers and keeps it,
 * then saves it as a document.
 */
@Composable
private fun LetterPage(
    person: Person,
    orgName: String,
    record: ServiceRecord,
    lines: List<ServiceLine>,
    groups: List<Group>,
    activities: List<Activity>,
    busy: Boolean,
    notice: Notice?,
    onIssue: (about: String, text: String) -> Unit,
    onBack: () -> Unit
) {
    var scope by rememberSaveable { mutableStateOf(WHOLE) }
    var which by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    val mine = activities.filter { a -> a.members.any { it.id == person.id } }.sortedByDescending { it.date }
    val myGroups = groups.filter { g -> g.people.any { it.memberId == person.id } || g.past.any { it.memberId == person.id } }
    val chosenLines = when (scope) {
        ACTIVITY -> lines.filter { it.kind == ServiceLine.JOINED } + lines.filter { it.kind == ServiceLine.ACTIVITY && mine.firstOrNull { a -> a.id == which }?.date == it.from }
        GROUP -> lines.filter { it.kind == ServiceLine.JOINED } + lines.filter { it.kind == ServiceLine.GROUP && it.place == groups.firstOrNull { g -> g.id == which }?.name }
        PERIOD -> lines.filter { l -> l.kind == ServiceLine.JOINED || ((from.isEmpty() || FlexDate.sortKey(l.to.ifEmpty { "9999" }) >= FlexDate.sortKey(from)) &&
            (to.isEmpty() || FlexDate.sortKey(l.from) <= FlexDate.sortKey(to))) }
        else -> lines
    }
    val draft = draftLetter(person.name, orgName, record, chosenLines)
    var text by remember(scope, which, from, to, draft) { mutableStateOf(draft) }
    val about = when (scope) {
        ACTIVITY -> mine.firstOrNull { it.id == which }?.let { it.title.ifBlank { kindName(it.kind) } + ", " + Dates.shown(it.date) }
        GROUP -> groups.firstOrNull { it.id == which }?.name
        PERIOD -> period(from, to)
        else -> null
    } ?: stringResource(R.string.letter_about_whole)
    Page(top = { Heading(stringResource(R.string.letter_heading, person.name)) }) {
        Section {
            DropDownChoice(stringResource(R.string.letter_scope), listOf(
                WHOLE to stringResource(R.string.letter_about_whole), ACTIVITY to stringResource(R.string.letter_about_activity),
                GROUP to stringResource(R.string.letter_about_group), PERIOD to stringResource(R.string.letter_about_period)), scope, !busy) {
                scope = it; which = ""
            }
            when (scope) {
                ACTIVITY -> DropDownChoice(stringResource(R.string.letter_which_activity),
                    mine.map { it.id to (it.title.ifBlank { kindName(it.kind) } + ", " + Dates.shown(it.date)) }, which, !busy) { which = it }
                GROUP -> DropDownChoice(stringResource(R.string.letter_which_group), myGroups.map { it.id to it.name }, which, !busy) { which = it }
                PERIOD -> {
                    DateChoice(stringResource(R.string.service_from), from.ifEmpty { null }, !busy) { from = it.orEmpty() }
                    DateChoice(stringResource(R.string.service_to), to.ifEmpty { null }, !busy) { to = it.orEmpty() }
                }
            }
        }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(text, { text = it }, stringResource(R.string.letter_text), kind = InputKind.Lines,
                    help = stringResource(R.string.letter_text_help), enabled = !busy)
            }
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Button(onClick = { onIssue(about, text.trim()) }, enabled = !busy && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.letter_issue)) }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.service_back)) }
    }
}

/** A first draft of a letter from the record's [lines], one paragraph per line, in the person's language. */
@Composable
private fun draftLetter(name: String, orgName: String, record: ServiceRecord, lines: List<ServiceLine>): String {
    val joined = lines.firstOrNull { it.kind == ServiceLine.JOINED }
    val paragraphs = buildList {
        add(if (joined != null) stringResource(R.string.letter_certify_since, name, orgName, flexShown(joined.from))
            else stringResource(R.string.letter_certify, name, orgName))
        lines.filter { it.kind == ServiceLine.POSITION }.forEach { l ->
            add(stringResource(R.string.letter_served_as, name, l.title, period(l.from, l.to)))
        }
        lines.filter { it.kind == ServiceLine.GROUP }.forEach { l ->
            add(if (l.title.isBlank()) stringResource(R.string.letter_served_on, name, l.place, period(l.from, l.to))
                else stringResource(R.string.letter_served_on_as, name, l.place, l.title, period(l.from, l.to)))
        }
        val acts = lines.filter { it.kind == ServiceLine.ACTIVITY }
        if (acts.size == 1) {
            add(stringResource(R.string.letter_took_part_one, name, lineWords(acts.single()), flexShown(acts.single().from)))
        } else if (acts.size > 1) {
            add(pluralStringResource(R.plurals.letter_took_part, acts.size, name, acts.size,
                acts.takeLast(5).reversed().map { lineWords(it) }.joinToString(", ")))
        }
        lines.filter { it.kind == ServiceLine.OTHER }.forEach { l ->
            add(listOf(lineWords(l), period(l.from, l.to)).filter { it.isNotBlank() }.joinToString(", ") + ".")
        }
    }
    return paragraphs.joinToString("\n\n")
}

/** How letters look: the lines at the top, the closing words, and which positions sign. */
@Composable
private fun LetterLookPage(look: LetterSettings, positions: List<Position>, orgLook: mv.mns.ngo.data.OrgLook, orgName: String,
                           notice: Notice?, onChange: (Map<String, Any>) -> Unit, onBack: () -> Unit) {
    // Live (owner, 2026-12-18): each choice saved at once and seen on everyone's page; the closing words a moment after
    // typing stops.
    val design = look.design
    val (closing, typeClosing) = mv.mns.ngo.ui.documents.liveText(look.closing) { onChange(mapOf("closing" to it.trim())) }
    Page(top = { Heading(stringResource(R.string.letter_look)) }) {
        // The page as letters will come out, after each choice; the logo, colours and letterhead are the organisation's
        // look (Menu), the same on every document.
        mv.mns.ngo.ui.documents.SampleLetter(orgLook, design, orgName)
        Text(stringResource(R.string.letter_look_from_org), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        mv.mns.ngo.ui.documents.DesignChoices(design, listOf(mv.mns.ngo.data.Looks.PART_LOGO to R.string.design_part_logo,
            mv.mns.ngo.data.Looks.PART_SIGNATURES to R.string.design_part_signatures, mv.mns.ngo.data.Looks.PART_FOOTER to R.string.design_part_footer),
            true) { onChange(mapOf("design" to it.stored())) }
        mv.mns.ngo.ui.documents.ElementsEditor(design, orgLook, orgName, true, mv.mns.ngo.ui.documents.sampleLetterBody(design)) { list ->
            onChange(mapOf("design" to design.copy(elements = list).stored()))
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(closing, typeClosing, stringResource(R.string.letter_look_closing), kind = InputKind.Lines,
                    help = stringResource(R.string.letter_look_closing_help))
            }
        }
        if (positions.isNotEmpty()) {
            Section {
                MultiDropDownChoice(stringResource(R.string.letter_look_signers), positions.map { it.id to it.name }, look.signers.toSet()) { picked ->
                    onChange(mapOf("signers" to positions.map { it.id }.filter { it in picked }))
                }
            }
        }
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        StatusText(stringResource(R.string.design_live), isError = false, Modifier.padding(horizontal = 4.dp), live = false)
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.service_back)) }
    }
}

/**
 * A letter as a document Word and Google Docs open (a real .docx, from this page: Docx): the organisation's lines
 * at the top, the number and date, the letter's paragraphs, the closing words, and a place to sign
 * for each signing position with its holder's name.
 */
internal fun letterDocument(letterhead: String, closing: String, letter: Letter, signatures: List<Pair<String, String>>, ref: String, date: String): String {
    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    fun paragraphs(text: String) = text.split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }
        .joinToString("") { "<p>" + esc(it.trim()).replace("\n", "<br>") + "</p>" }
    val top = letterhead.lines().filter { it.isNotBlank() }.joinToString("<br>") { esc(it.trim()) }
    val signs = signatures.joinToString("") { (position, name) -> "<p><br><br>______________________<br>${esc(name)}<br>${esc(position)}</p>" }
    return "<html><head><meta charset=\"utf-8\"><title>${esc(ref)}</title></head><body>" +
        (if (top.isNotEmpty()) "<p style=\"text-align:center\"><b>$top</b></p>" else "") +
        "<p>${esc(ref)}<br>${esc(date)}</p>" + paragraphs(letter.text) + paragraphs(closing) + signs + "</body></html>"
}

/**
 * A letter's words on the page (owner, 2026-12-18), under the heading its design lays out: the number and date, the
 * letter's paragraphs and closing words, and the places to sign where its design shows them. The same for its picture
 * and its PDF.
 */
internal fun letterBody(letter: Letter, closing: String, signatures: List<Pair<String, String>>, ref: String, date: String,
                        images: List<ByteArray?> = emptyList()):
    mv.mns.ngo.ui.documents.DocumentPdf.Writer.() -> Unit = {
    text(ref, 10.5f, after = 1f)
    text(date, 10.5f, after = 14f)
    (letter.text.split(Regex("\\n\\s*\\n")) + closing.split(Regex("\\n\\s*\\n"))).filter { it.isNotBlank() }
        .forEach { text(it.trim(), 11.5f, after = 9f) }
    // Signed as issued (its signers kept with it); a letter issued before that, by today's holders without signatures.
    if (letter.design.shows(mv.mns.ngo.data.Looks.PART_SIGNATURES)) {
        if (letter.signers.isNotEmpty()) signatures(letter.signers.map { it.name to it.position }, images)
        else signatures(signatures.map { (position, name) -> name to position })
    }
}
