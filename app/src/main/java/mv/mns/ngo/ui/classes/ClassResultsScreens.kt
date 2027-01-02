package mv.mns.ngo.ui.classes

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ClassTest
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.MyClassRecord
import mv.mns.ngo.data.ClassPlaces
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.StudentResult
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.ShareFile
import mv.mns.ngo.ui.spoken

/**
 * The class's results for its teachers and those who manage or view classes: each student's total and grade, highest
 * first, each opening their report card; the results shared as a spreadsheet; and the report cards released to the
 * students (by those who manage classes, when the class needs their approval).
 */
@Composable
internal fun ResultsArea(orgId: String, c: SchoolClass, role: ClassRole, sessions: List<ClassSession>, tests: List<ClassTest>, actor: Actor,
                         source: ClassesSource, onBack: () -> Unit,
                         /** The organisation's classes seen, for those ranked together with this one. */
                         others: List<SchoolClass> = emptyList(),
                         /** Manages classes: draws lots between equal totals. */
                         manages: Boolean = false) {
    val context = LocalContext.current
    // For the one who releases the cards: their place in the committee running the class, or their organisation position.
    var groups by remember(orgId) { mutableStateOf<List<mv.mns.ngo.data.Group>>(emptyList()) }
    var holders by remember(orgId) { mutableStateOf(mv.mns.ngo.data.OfficeHolders()) }
    LaunchedEffect(orgId) { mv.mns.ngo.data.GroupsSource().watchList(orgId).collect { a -> a.getOrNull()?.let { groups = it } } }
    LaunchedEffect(orgId) { mv.mns.ngo.data.OfficeHoldersSource().watchAll(orgId).collect { a -> a.getOrNull()?.let { holders = it } } }
    val myName = LocalMyName.current
    val table = ClassResults.table(c, sessions, tests)
    // Places (owner, 2026-12-03): this class's, or with the classes ranked together with it (either one naming the other).
    val rule = c.plan.places
    val today = Conditions.today()
    val group = others.filter { o -> o.id != c.id && (o.id in rule.rankedWith || c.id in mv.mns.ngo.data.ClassTerms.planOf(o,
        mv.mns.ngo.data.ClassTerms.current(o, today)).places.rankedWith) }
    val groupEntries = rememberPlaceEntries(orgId, if (rule.count > 0) group else emptyList(), source)
    var draws by remember(orgId) { mutableStateOf<List<mv.mns.ngo.data.PlacesDraw>>(emptyList()) }
    LaunchedEffect(orgId, rule.count) { if (rule.count > 0) source.watchDraws(orgId).collect { a -> a.getOrNull()?.let { draws = it } } }
    val mine = table.map { (p, r) -> ClassPlaces.Entry("${c.id}/${p.key}", p.name, c.name, r.total, r.parts) }
    val placed = ClassPlaces.of(rule, mine + groupEntries.values.flatten(), draws)
    // Each of this class's students' place, for their report card when the class puts it there (owner, 2026-12-16:
    // usually not; places are announced at the prize-giving).
    val placeOf: Map<String, Int> = if (!rule.onReport) emptyMap() else placed.places.flatMap { pl -> pl.entries.map { it.id to pl.place } }
        .toMap().filterKeys { it.startsWith("${c.id}/") }.mapKeys { it.key.removePrefix("${c.id}/") }
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The organisation's look and the class's card design, for the cards made and released here.
    val docs = LocalClassDocs.current
    // Certificates of completion (owner, 2026-12-18): given to its students by those who look after the class, each
    // kept with the student's record in People where they have one.
    val givesCertificates = role == ClassRole.MANAGER
    val certificates = remember { mv.mns.ngo.data.CertificatesSource() }
    val looks = remember { mv.mns.ngo.data.LookSource() }
    var given by remember(c.id) { mutableStateOf<List<mv.mns.ngo.data.Certificate>>(emptyList()) }
    LaunchedEffect(c.id, givesCertificates) {
        if (givesCertificates) certificates.watchFrom(orgId, mv.mns.ngo.data.Certificates.FROM_CLASS, c.id, mv.mns.ngo.data.Certificates.COURSE).collect { a -> a.getOrNull()?.let { given = it } }
    }
    // Each student's own blanks in the words: their grade once complete, their place where the class gives places.
    val personal: Map<String, Map<String, String>> = table.associate { (p, r) ->
        p.key to mapOf(mv.mns.ngo.data.CertificateWords.GRADE to (r.grade.takeIf { r.complete }.orEmpty()),
            mv.mns.ngo.data.CertificateWords.PLACE to (placeOf[p.key]?.let { placeWord(it) }.orEmpty()))
    }
    val classDates = listOf(c.startsOn, c.endsOn).filter { it.isNotEmpty() }.map { Dates.shown(it) }.distinct().joinToString(" - ")
    fun certificateKey(p: ClassPerson) = p.memberId ?: p.personId ?: p.key
    fun certificatesOf(p: ClassPerson) = given.filter { it.personKey == certificateKey(p) && !it.cancelled }
    // Who completed the course, as the class's plan says (owner, 2026-12-20): only they are offered a certificate.
    val standings = table.associate { (p, r) -> p.key to mv.mns.ngo.data.CompletionStanding.of(c.plan, p.key, r, tests) }
    fun completed(p: ClassPerson) = standings[p.key]?.completed != false
    var givingTo by remember(c.id) { mutableStateOf<List<ClassPerson>?>(null) }
    var openCertificate by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    givingTo?.let { people ->
        val giving = mv.mns.ngo.ui.certificates.rememberCertificateGiving(orgId)
        val names = people.singleOrNull()?.name ?: pluralStringResource(R.plurals.class_students_count, people.size, people.size)
        mv.mns.ngo.ui.certificates.GiveCertificatePage(names, listOf(mv.mns.ngo.data.Certificates.COURSE), giving.settings, listOf(c.name), busy, notice,
            preview = mv.mns.ngo.ui.certificates.CertificatePreview(docs.look, LocalOrgName.current, people.first().name, giving.signers, giving.images),
            onGive = { kind, opening, title, words, values ->
                busy = true; notice = null
                scope.launch {
                    mv.mns.ngo.ui.certificates.giveCertificates(certificates, looks, orgId, docs.look,
                        people.map { mv.mns.ngo.data.CertificateFor(certificateKey(it), it.name, it.email.orEmpty()) }, kind, opening, title,
                        { who -> mv.mns.ngo.data.CertificateWords.fill(words, values + personal[people.first { certificateKey(it) == who.key }.key].orEmpty()
                            .filterValues { it.isNotBlank() }) },
                        giving.signers, giving.settings, actor, mv.mns.ngo.data.Certificates.FROM_CLASS, c.id, c.name, giving.signerEmails).fold(
                        onSuccess = { made -> givingTo = null
                            notice = Notice(R.string.certificates_given_count, isError = false, args = listOf(made.size.toString())) },
                        onFailure = { notice = Notice(mv.mns.ngo.data.messageForDatabaseError(it)) })
                    busy = false
                }
            }, onBack = { givingTo = null; notice = null }, start = mapOf(mv.mns.ngo.data.CertificateWords.ABOUT to c.name,
                mv.mns.ngo.data.CertificateWords.DATES to classDates), first = personal[people.first().key].orEmpty())
        return
    }
    given.firstOrNull { it.id == openCertificate }?.let { cert ->
        mv.mns.ngo.ui.certificates.CertificatePage(cert, mv.mns.ngo.ui.certificates.keptLook(orgId, cert.lookVersion, docs.look, looks), LocalOrgName.current,
            canCancel = givesCertificates, busy = busy, notice = notice, images = mv.mns.ngo.ui.certificates.rememberSignatureImages(orgId, cert.signatures),
            onCancel = { reason ->
                busy = true
                scope.launch {
                    notice = when (val r = certificates.cancel(orgId, cert, reason, actor)) {
                        ActionResult.Done -> Notice(R.string.certificate_cancelled, isError = false)
                        is ActionResult.Problem -> Notice(r.message)
                    }
                    busy = false
                }
            }, onBack = { openCertificate = null; notice = null })
        return
    }
    val one = table.firstOrNull { it.first.key == open }
    if (one != null) {
        val back = { returnTo = "r-${one.first.key}"; open = null }
        BackHandler(onBack = back)
        val (p, r) = one
        val markOf = { t: ClassTest -> t.marks[p.key]?.let { context.getString(R.string.class_mark_out_of, ClassResults.mark(it), ClassResults.mark(t.outOf)) }
            ?: context.getString(R.string.class_not_marked) }
        // Made today, in the class's design now (a released card keeps the one it was released with: the student's page).
        val design = docs.designOf(c.id)
        val signed = mv.mns.ngo.ui.certificates.rememberSignatureImages(orgId, listOf(c.reportsSigner?.version.orEmpty())).firstOrNull()
        val card = reportCard(c, p.name, r.parts, r.total, r.complete, r.grade, r.attendance, placeOf[p.key],
            testsOf = { part -> tests.filter { it.part == part && it.marked && (it.sitters == null || p.key in it.sitters) }.map { it.name to markOf(it) } },
            on = Conditions.today(), design = design, signer = c.reportsSigner, signature = signed)
        val cardFile = stringResource(R.string.class_card_file, p.name, c.name).take(120)
        ClassicPage(top = { ClassHeading(p.name) }, rows = listOfNotNull(notice?.let { ClassicRow.Line("notice", it.spoken(), it.isError, live = true) }) +
            reportRows(c, p, r, sessions, tests) +
            // Shared only once the report cards are released (owner, 2026-12-20: otherwise releasing them means nothing).
            (if (mayShareCard(c)) listOf(ClassicRow.Action("card", stringResource(R.string.class_card_share), ClassicRow.FILLED) {
                notice = shareCard(context, card, docs.look, design, cardFile) },
                // As words for a message (owner, 2026-12-20), readable, in the app's language.
                ClassicRow.Action("card-text", stringResource(R.string.class_card_copy)) { notice = copyCard(context, card) })
            else listOf(ClassicRow.Line("card", stringResource(R.string.class_reports_not_released)))) +
            (if (!givesCertificates) emptyList() else certificatesOf(p).map { cert ->
                ClassicRow.Item("cert-${cert.id}", cert.title, mv.mns.ngo.ui.certificates.certificateLine(cert, withName = false),
                    stringResource(R.string.org_open)) { openCertificate = cert.id }
            } + listOfNotNull(
                // Where the class says what completing takes: whether this student has, and what is missing.
                standings[p.key]?.takeIf { c.plan.completion.any }?.let { s ->
                    ClassicRow.Line("completion", completionWords(c.plan, s), tone = if (s.completed) ClassicRow.GOOD else ClassicRow.WARN) },
                if (certificatesOf(p).isEmpty() && completed(p)) ClassicRow.Action("certificate", stringResource(R.string.class_certificate_give)) {
                givingTo = listOf(p); notice = null } else null)) +
            ClassicRow.Action("back", stringResource(R.string.class_results_back), onClick = back))
        return
    }
    BackHandler(onBack = onBack)
    val mayRelease = role == ClassRole.MANAGER || (role == ClassRole.TEACHER && !c.reportsNeedApproval)
    val mySignatureAnswer by androidx.compose.runtime.produceState<Result<mv.mns.ngo.data.PersonSignature?>?>(null, orgId, actor.email) {
        mv.mns.ngo.data.SignaturesSource().watchMine(orgId, actor.email).collect { value = it }
    }
    val mySignature = mySignatureAnswer?.getOrNull()
    val sheet = resultsTable(c, table)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("plan", c.plan.parts.map { stringResource(R.string.class_part_weight, it.name, it.weight) }.joinToString(", ")
            .ifBlank { stringResource(R.string.class_plan_empty) }))
        add(ClassicRow.Line("reports", when {
            c.reportsReleased -> listOfNotNull(stringResource(R.string.class_reports_released_on, Dates.shown(c.reportsReleasedOn)),
                c.reportsApprovedBy.ifBlank { null }?.let { stringResource(R.string.class_reports_approved_by, it) }).joinToString(" ")
            c.reportsNeedApproval -> stringResource(R.string.class_reports_waiting_approval)
            else -> stringResource(R.string.class_reports_not_released)
        }, tone = if (c.reportsReleased) ClassicRow.GOOD else ClassicRow.PLAIN))
        // Released now, the cards would carry no signature (owner, 2026-12-20): said before releasing, while it waits.
        if (mayRelease && !c.reportsReleased && mySignature?.approved == false)
            add(ClassicRow.Line("signature-waiting", stringResource(R.string.class_release_signature_waiting), tone = ClassicRow.WARN))
        if (mayRelease && c.students.isNotEmpty()) add(ClassicRow.Action("release",
            stringResource(if (c.reportsReleased) R.string.class_reports_take_back else R.string.class_reports_release),
            if (c.reportsReleased) ClassicRow.OUTLINED else ClassicRow.FILLED, enabled = !busy) {
            busy = true; notice = null
            scope.launch {
                val release = !c.reportsReleased
                val by = if (role == ClassRole.MANAGER && c.reportsNeedApproval) actor.email else ""
                // Each card keeps the design and look it is released with (owner, 2026-12-18: issued documents never change).
                val kept = if (release) docs.keepLook(c.id) else ""
                // Who releases them, as the cards say it (owner, 2026-12-20): their position in the committee that runs the
                // class and its name when they are in it, else their organisation position; and their approved signature.
                val signer = if (!release) null else {
                    val g = groups.firstOrNull { it.id == c.runBy }
                    val inIt = g?.people?.firstOrNull { it.email == actor.email }
                    val place = if (g != null && inIt != null) listOfNotNull(inIt.position?.let { pid -> g.positions.firstOrNull { it.id == pid }?.name }, g.name)
                        .joinToString(", ") else holders.now.firstOrNull { it.email == actor.email }?.position.orEmpty()
                    mv.mns.ngo.data.Signer(myName, place, mv.mns.ngo.data.SignaturesSource().keep(orgId, actor.email, actor))
                }
                when (val r = source.releaseReports(orgId, c, release, table.map { it.second }, by, Conditions.today(), actor, placeOf,
                    docs.designOf(c.id), kept, signer)) {
                    ActionResult.Done -> notice = Notice(if (release) R.string.class_reports_released else R.string.class_reports_taken_back, isError = false)
                    is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                }
                busy = false
            }
        })
        // The sheet's and the file's names in the person's language, as the notices' export does.
        val sheetName = stringResource(R.string.class_results_sheet)
        val fileName = stringResource(R.string.class_results_file, c.name.take(60).replace(Regex("[\\\\/:*?\"<>|]"), "-"))
        if (table.isNotEmpty()) add(ClassicRow.Action("share", stringResource(R.string.class_results_share)) {
            notice = ShareFile.table(context, sheet, sheetName, fileName)
        })
        // Certificates of completion for every student without one yet, together (each opened from the student's page).
        val withoutCertificate = table.map { it.first }.filter { certificatesOf(it).isEmpty() && completed(it) }
        val notCompleted = if (c.plan.completion.any) table.count { !completed(it.first) } else 0
        if (givesCertificates && notCompleted > 0) add(ClassicRow.Line("not-completed",
            pluralStringResource(R.plurals.class_not_completed_count, notCompleted, notCompleted)))
        if (givesCertificates && withoutCertificate.isNotEmpty()) add(ClassicRow.Action("certificates",
            pluralStringResource(R.plurals.class_certificates_give_all, withoutCertificate.size, withoutCertificate.size)) {
            givingTo = withoutCertificate; notice = null })
        if (rule.count > 0) {
            add(ClassicRow.Heading("h-places", stringResource(R.string.class_places)))
            if (group.isNotEmpty()) add(ClassicRow.Line("with", stringResource(R.string.class_places_with_said, group.joinToString(", ") { it.name })))
            group.filter { it.id !in groupEntries }.forEach { o ->
                add(ClassicRow.Line("unread-${o.id}", stringResource(R.string.class_places_unread, o.name), error = true))
            }
            lowestWords(rule)?.let { add(ClassicRow.Line("least", it)) }
            if (table.any { !it.second.complete }) add(ClassicRow.Line("so-far", stringResource(R.string.class_places_so_far)))
            if (placed.places.isEmpty()) add(ClassicRow.Line("no-places", stringResource(R.string.class_places_nobody)))
            placed.places.forEach { pl ->
                val who = pl.entries.joinToString("; ") { e -> listOfNotNull(e.name, e.className.takeIf { group.isNotEmpty() },
                    context.getString(R.string.class_points_of_100, ClassResults.totalPoints(e.total))).joinToString(", ") }
                add(ClassicRow.Line("pl-${pl.place}-${pl.entries.first().id}", listOfNotNull("${placeWord(pl.place)}: $who",
                    pl.drawn?.let { d -> stringResource(R.string.class_places_drawn, Dates.shown(d.on), d.by) }).joinToString(". "),
                    tone = ClassicRow.GOOD))
            }
            // Equal totals waiting for lots: drawn here by one who manages classes, kept for everyone to see.
            placed.waiting.forEach { tie ->
                add(ClassicRow.Line("tie-${tie.place}", stringResource(R.string.class_places_tie, placeWord(tie.place), tie.entries.joinToString(", ") { it.name }),
                    tone = ClassicRow.WARN))
                if (manages) add(ClassicRow.Action("draw-${tie.place}", stringResource(R.string.class_places_draw, placeWord(tie.place)), enabled = !busy) {
                    busy = true; notice = null
                    scope.launch {
                        val among = tie.entries.map { it.id }
                        when (val r = source.saveDraw(orgId, c.name, among, ClassPlaces.draw(among), actor.email, Conditions.today(), actor)) {
                            ActionResult.Done -> notice = Notice(R.string.class_places_drawn_now, isError = false)
                            is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                        }
                        busy = false
                    }
                })
            }
        }
        add(ClassicRow.Heading("h-students", stringResource(R.string.class_results_heading)))
        if (table.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_students_none), tone = ClassicRow.EMPTY))
        table.forEachIndexed { i, (p, r) ->
            add(ClassicRow.Item("r-${p.key}", stringResource(R.string.class_result_line, i + 1, p.name),
                resultWords(r), stringResource(R.string.class_report_open)) { open = p.key })
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_results_title, c.name)) }, rows = rows, focusId = returnTo)
}

/** A part as the points it gives of its weight: "Class tests: 16 of 20 points", or "not yet" (owner, 2026-12-06). */
/** A student's report card is shared only once the class's report cards are released (owner, 2026-12-20). */
internal fun mayShareCard(c: SchoolClass): Boolean = c.reportsReleased

@Composable
internal fun partWords(part: AssessmentPart, score: Double?): String =
    // Points in the total kept apart from a test's own marks (owner, 2026-12-12: "18 of 20" and "85 of 100" read alike).
    if (score == null) stringResource(R.string.class_report_part_none, part.name, part.weight)
    else stringResource(R.string.class_report_part_points, part.name, ClassResults.points(score, part.weight), part.weight, ClassResults.percent(score))

/** A test's own marks for student [key], said as such ("Test 1: 85 out of 100, the test's own marks"); [none] when not marked. */
@Composable
internal fun testMarkWords(t: ClassTest, key: String, none: Int): String = t.marks[key]?.let {
    stringResource(R.string.class_test_own_marks, t.name, ClassResults.mark(it), ClassResults.mark(t.outOf))
} ?: stringResource(R.string.class_report_test, t.name, stringResource(none))

/** "Total so far: 78 of 100. Grade B. Attendance 85%." */
@Composable
private fun resultWords(r: StudentResult): String = listOfNotNull(
    stringResource(if (r.complete) R.string.class_total else R.string.class_total_so_far, ClassResults.totalPoints(r.total)),
    // A grade only once every part has its points: on a total so far, F says nothing yet (owner, 2026-12-06).
    r.grade.ifBlank { null }?.takeIf { r.complete }?.let { stringResource(R.string.class_grade, it) },
    r.attendance?.let { stringResource(R.string.class_attendance_short, it) }
).joinToString(" ")

/** A report card: each part with its weight and score, the total and grade, and what the student may sit. */
@Composable
private fun reportRows(c: SchoolClass, p: ClassPerson, r: StudentResult, sessions: List<ClassSession>, tests: List<ClassTest>): List<ClassicRow> =
    buildList {
        add(ClassicRow.Line("total", resultWords(r), tone = ClassicRow.GOOD))
        add(ClassicRow.Heading("h-parts", stringResource(R.string.class_report_parts)))
        c.plan.parts.forEach { part ->
            val score = r.parts[part.id]
            add(ClassicRow.Line("part-${part.id}", partWords(part, score)))
            if (part.kind == AssessmentPart.MARKS) tests.filter { it.part == part.id && (it.sitters == null || p.key in it.sitters) }.forEach { t ->
                add(ClassicRow.Line("t-${t.id}", testMarkWords(t, p.key, R.string.class_not_marked)))
            }
        }
        val standings = c.plan.sitRules.mapNotNull { rule -> ClassResults.standing(c.plan, rule.part, p.key, sessions, tests) }
        if (standings.isNotEmpty()) {
            add(ClassicRow.Heading("h-sit", stringResource(R.string.class_report_sit)))
            standings.forEach { st ->
                add(ClassicRow.Line("sit-${st.part}", standingLines(c.plan, st, forStudent = false).joinToString(" "),
                    tone = if (ClassResults.warns(st)) ClassicRow.WARN else ClassicRow.GOOD))
            }
        }
        ClassResults.lastNote(p.key, sessions)?.let { (day, note) ->
            add(ClassicRow.Line("last", stringResource(R.string.class_last_lesson, Dates.shown(day), note)))
        }
    }

/** The results as a spreadsheet: each student, each part's score, the total and grade, and attendance. */
@Composable
private fun resultsTable(c: SchoolClass, table: List<Pair<ClassPerson, StudentResult>>): List<List<String>> {
    val header = listOf(stringResource(R.string.class_col_place), stringResource(R.string.member_name)) +
        c.plan.parts.map { stringResource(R.string.class_part_weight, it.name, it.weight) } +
        listOf(stringResource(R.string.class_col_total), stringResource(R.string.class_col_grade), stringResource(R.string.class_col_attendance))
    return listOf(header) + table.mapIndexed { i, (p, r) ->
        // Each part as the points it gave of its weight (the column says the weight), the total out of 100.
        listOf("${i + 1}", p.name) + c.plan.parts.map { part -> r.parts[part.id]?.let { ClassResults.points(it, part.weight) }.orEmpty() } +
            listOf(ClassResults.totalPoints(r.total), r.grade, r.attendance?.let { "$it%" }.orEmpty())
    }
}

/**
 * A student's own page (owner, 2026-11-17: as students see their own in a university's system): their attendance and
 * what they may sit, said early when they are close to a rule; their marks once released; and their report card once
 * released.
 */
@Composable
internal fun MyClassPage(orgId: String, c: SchoolClass, actor: Actor, source: ClassesSource, onBack: () -> Unit,
                         /** For one who also looks after or teaches the class: its page for them. */
                         onKeep: (() -> Unit)? = null) {
    val context = LocalContext.current
    // Saving one's report card on the phone: the PDF made, then written where the person chooses.
    var savingCard by remember { mutableStateOf<ByteArray?>(null) }
    var cardSaved by remember { mutableStateOf<Int?>(null) }
    val saveCard = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val bytes = savingCard
        if (uri != null && bytes != null) cardSaved = if (runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) } }.isSuccess)
            R.string.class_my_report_saved else R.string.export_failed
        savingCard = null
    }
    var record by remember(c.id) { mutableStateOf<MyClassRecord?>(null) }
    var myKey by remember(c.id) { mutableStateOf<String?>(null) }
    var failed by remember(c.id) { mutableStateOf(false) }
    // Their own view holds their key in the class; they never read the list of students.
    LaunchedEffect(c.id) {
        source.watchMyRecord(orgId, c.id, actor.email).collect { a -> a.onSuccess { record = it.first; myKey = it.second; failed = false }.onFailure { failed = true } }
    }
    // Their requests to be excused (owner, 2026-12-03).
    var excuses by remember(c.id) { mutableStateOf<List<mv.mns.ngo.data.ExcuseRequest>>(emptyList()) }
    LaunchedEffect(c.id) { source.watchMyExcuses(orgId, c.id, actor.email).collect { a -> a.getOrNull()?.let { excuses = it } } }
    var asking by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    // The day a new request starts on: the next class, or the one tapped.
    var askDate by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var askNotice by remember { mutableStateOf<Notice?>(null) }
    var askBusy by remember { mutableStateOf(false) }
    val askScope = rememberCoroutineScope()
    if (asking != null && myKey != null) {
        val editing = excuses.firstOrNull { it.id == asking }
        val nextDay = mv.mns.ngo.data.ClassCalendar.next(Conditions.today(), "00:00", listOf(c), emptyList(), emptyMap())[c.id]?.date ?: Conditions.today()
        AskExcusePage(c, editing, askDate ?: nextDay, askBusy, askNotice,
            onAsk = { date, reason ->
                askBusy = true; askNotice = null
                askScope.launch {
                    when (val r = source.askExcuse(orgId, c, editing?.id ?: mv.mns.ngo.data.ExcuseRequest.newId(), date, reason, editing?.askedOn.orEmpty(), actor)) {
                        ActionResult.Done -> { asking = null; askNotice = Notice(R.string.class_excuse_sent, isError = false) }
                        is ActionResult.Problem -> askNotice = Notice(r.message, args = r.args)
                    }
                    askBusy = false
                }
            },
            onWithdraw = editing?.takeIf { it.status == mv.mns.ngo.data.ExcuseRequest.ASKED }?.let { e -> {
                askBusy = true; askNotice = null
                askScope.launch {
                    when (val r = source.withdrawExcuse(orgId, c, e, actor)) {
                        ActionResult.Done -> { asking = null; askNotice = Notice(R.string.class_excuse_withdrawn, isError = false) }
                        is ActionResult.Problem -> askNotice = Notice(r.message, args = r.args)
                    }
                    askBusy = false
                }
            } },
            onBack = { asking = null; askNotice = null })
        return
    }
    // Work being answered in the app, by id.
    var answering by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    val answeringWork = record?.work?.firstOrNull { it.id == answering && it.questions.isNotEmpty() }
    if (answeringWork != null) {
        AnswerWorkPage(orgId, c, answeringWork, actor, source, onBack = { answering = null })
        return
    }
    // The lesson notes their teachers have shared (owner, 2026-12-06).
    var lessonsOpen by rememberSaveable(c.id) { mutableStateOf(false) }
    if (lessonsOpen) {
        LessonsArea(orgId, c, canWrite = false, sharedOnly = true, actor = actor, onBack = { lessonsOpen = false })
        return
    }
    BackHandler(onBack = onBack)
    val key = myKey.orEmpty()
    // Their next class and any day changed, so they know when and how to join (owner, 2026-12-03).
    val changes = rememberChanges(orgId, listOf(c), source)[c.id].orEmpty()
    val entries = rememberEntries(orgId)
    val (clockDay, clockNow) = rememberClock()
    // Left the class (owner, 2026-12-05): their history only, no next class nor asking to be excused.
    val gone = record?.leftOn?.let { it.isNotEmpty() && it < clockDay } == true
    // Which term is shown, as on the class page (owner, 2026-12-06: "if the student wants to check their previous
    // results"): the one now, an earlier one, or all together; its own assessment and only its days, tests and work.
    var termChoice by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    val nowTerm = mv.mns.ngo.data.ClassTerms.current(c, clockDay)
    val term = if (termChoice == MY_ALL_TERMS) null else c.terms.firstOrNull { it.id == termChoice } ?: nowTerm
    val plan = mv.mns.ngo.data.ClassTerms.planOf(c, term)
    fun inTerm(day: String) = day.isEmpty() || mv.mns.ngo.data.ClassTerms.inTerm(c, term, day)
    val mine = record?.let { r ->
        if (c.terms.isEmpty()) r else r.copy(sessions = r.sessions.filter { inTerm(it.date) }, tests = r.tests.filter { inTerm(it.date.ifEmpty { it.dueOn }) },
            work = r.work.filter { inTerm(it.date.ifEmpty { it.dueOn }) }, lessons = r.lessons.filter { inTerm(it.first) },
            // The report card released is the one of the term now.
            report = r.report.takeIf { term?.id == nowTerm?.id })
    }
    val partOn = plan.parts.any { it.kind == AssessmentPart.PARTICIPATION }
    val partPart = plan.parts.firstOrNull { it.kind == AssessmentPart.PARTICIPATION }
    val markParts = plan.parts.filter { it.kind == AssessmentPart.MARKS }
    // Work under no part of this term's plan: tutorials, practice and the like.
    val otherWork = mine?.work.orEmpty().filter { w -> markParts.none { it.id == w.partId } }
    val showsDays = c.studentsSeeAttendance || partOn
    // Each kind of thing in its own place (owner, 2026-12-12: "instead of scrolling down", a place for the final exam
    // and for class tests, the days, and the work the teachers give), opened on its own page; Back returns to it.
    var section by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    /** What the student may sit of [partId] and what is missing, judged by what they can see of their own record. */
    @Composable
    fun standingOf(partId: String): mv.mns.ngo.data.SitStanding? = mine?.let { m ->
        ClassResults.standing(plan, partId, key, if (c.studentsSeeAttendance) m.sessions else emptyList(), m.tests)
            ?.let { s -> if (c.studentsSeeAttendance) s else s.copy(conditions = s.conditions.filter { it.source != mv.mns.ngo.data.SitCondition.ATTENDANCE }) }
            ?.takeIf { it.conditions.isNotEmpty() }
    }
    /** A piece of work given, with who gave it and when, what to do and by when; and its Answer button. */
    @Composable
    fun workRows(w: mv.mns.ngo.data.MyWork): List<ClassicRow> {
        // Under a part with conditions they do not meet yet (owner, 2026-12-03): seen, with what is missing, but not
        // opened, unless the teacher let them sit it.
        val blocked = if (w.allowed) null else standingOf(w.partId)?.takeIf { !it.meetsAll }
        return listOfNotNull(ClassicRow.Line("w-${w.id}", listOfNotNull(w.name,
            w.dueOn.ifBlank { null }?.let { due -> stringResource(if (due < clockDay) R.string.class_work_was_due else R.string.class_work_due, Dates.shown(due)) },
            w.instructions.ifBlank { null }, w.link.ifBlank { null },
            w.posted?.let { stringResource(R.string.class_given_by, it.by, Dates.moment(it.at)) },
            blocked?.let { standingLines(plan, it, forStudent = true).joinToString(" ") }).joinToString(". "),
            tone = if (blocked != null || (w.dueOn.isNotEmpty() && w.dueOn >= clockDay)) ClassicRow.WARN else ClassicRow.PLAIN),
            if (w.questions.isNotEmpty() && blocked == null) ClassicRow.Action("answer-${w.id}", stringResource(R.string.answers_open, w.name)) { answering = w.id } else null)
    }
    /** A mark, with who gave it and when. */
    @Composable
    fun markLine(t: mv.mns.ngo.data.ClassTest) = ClassicRow.Line("t-${t.id}", listOfNotNull(testMarkWords(t, key, R.string.class_not_sat),
        t.marksBy?.let { stringResource(R.string.class_marked_by, it.by, Dates.moment(it.at)) }).joinToString(". "))
    val rules = rememberClassRules(orgId, c.id, c.runBy)
    if (section == MY_RULES) { ClassRulesArea(orgId, c, rules.orEmpty(), actor, LocalMyName.current, onBack = { backFrom = MY_RULES; section = null }); return }
    val shownSection = section
    if (shownSection != null && mine != null && key.isNotEmpty()) {
        val leave = { backFrom = shownSection; section = null }
        BackHandler(onBack = leave)
        val part = markParts.firstOrNull { MY_PART + it.id == shownSection }
        val title = when {
            shownSection == MY_DAYS -> stringResource(if (c.studentsSeeAttendance) R.string.class_my_attendance else R.string.class_my_days)
            part != null -> part.name
            shownSection == MY_OTHER_WORK -> stringResource(R.string.class_other_work)
            shownSection == MY_EXCUSES -> stringResource(R.string.class_excuse_heading)
            else -> stringResource(R.string.class_my_report)
        }
        val rows = buildList {
            when {
                shownSection == MY_DAYS -> {
                    if (c.studentsSeeAttendance) {
                        val (attended, held) = ClassResults.attendance(plan, key, mine.sessions)
                        add(ClassicRow.Line("attendance", if (held == 0) stringResource(R.string.class_no_sessions_yet)
                            else stringResource(R.string.class_attendance_said, ClassResults.percent(attended * 100.0 / held), attended, held)))
                    }
                    if (partPart != null) add(ClassicRow.Line("rate", ClassResults.participation(plan, key, mine.sessions)
                        ?.let { partWords(partPart, it) } ?: stringResource(R.string.class_participation_none)))
                    // Each day, newest first: there or not (when the class shows attendance), their mark, why they were
                    // away, their lesson of the day, and who marked it when.
                    val words = attendanceWords().toMap()
                    val lessonOf = mine.lessons.toMap()
                    mine.sessions.filter { c.studentsSeeAttendance || it.participation[key] != null }.sortedByDescending { it.date }.forEach { d ->
                        val mark = mv.mns.ngo.data.ClassAttendanceImport.markOf(key, d.present, d.excused, d.away)
                        add(ClassicRow.Line("day-${d.id}", listOfNotNull(
                            dayWords(Dates.shown(d.date), words[mark].orEmpty(), d.participation[key]?.takeIf { partOn }, plan.participationOutOf, d.reasons[key]),
                            lessonOf[d.date]?.let { stringResource(R.string.class_lesson_line, Dates.shown(d.date), it) },
                            d.marked?.let { stringResource(R.string.class_marked_by, it.by, Dates.moment(it.at)) }).joinToString(". ")))
                    }
                    // Lesson notes of days not kept as their days (brought in before), still theirs to read.
                    mine.lessons.filter { (day, _) -> mine.sessions.none { it.date == day } }.forEachIndexed { i, (day, note) ->
                        add(ClassicRow.Line("lesson-$i", stringResource(R.string.class_lesson_line, Dates.shown(day), note)))
                    }
                }
                part != null -> {
                    standingOf(part.id)?.let { st -> add(ClassicRow.Line("sit", standingLines(plan, st, forStudent = true).joinToString(" "),
                        tone = if (ClassResults.warns(st)) ClassicRow.WARN else ClassicRow.GOOD)) }
                    mine.work.filter { it.partId == part.id }.forEach { addAll(workRows(it)) }
                    add(ClassicRow.Heading("h-marks", stringResource(R.string.class_my_marks)))
                    val tests = mine.tests.filter { it.part == part.id }
                    if (tests.isEmpty()) add(ClassicRow.Line("no-marks", stringResource(R.string.class_my_marks_none)))
                    tests.forEach { add(markLine(it)) }
                }
                shownSection == MY_OTHER_WORK -> otherWork.forEach { addAll(workRows(it)) }
                shownSection == MY_EXCUSES -> {
                    askNotice?.let { add(ClassicRow.Line("excuse-notice", it.spoken(), it.isError, live = true)) }
                    if (!c.finished && !gone) add(ClassicRow.Action("excuse", stringResource(R.string.class_excuse_ask), ClassicRow.FILLED) {
                        askDate = null; asking = NEW_EXCUSE; askNotice = null })
                    excuses.sortedByDescending { it.date }.forEach { e ->
                        if (e.status == mv.mns.ngo.data.ExcuseRequest.ASKED) add(ClassicRow.Item("ex-${e.id}", excuseWords(e, withName = false), null,
                            stringResource(R.string.org_open)) { asking = e.id; askNotice = null })
                        else add(ClassicRow.Line("ex-${e.id}", excuseWords(e, withName = false),
                            tone = if (e.status == mv.mns.ngo.data.ExcuseRequest.ACCEPTED) ClassicRow.GOOD else ClassicRow.WARN))
                    }
                }
                else -> mine.report?.takeIf { c.reportsReleased }?.let { report ->
                    add(ClassicRow.Line("report-total", listOfNotNull(stringResource(R.string.class_total, ClassResults.totalPoints(report.total)),
                        report.grade.ifBlank { null }?.let { stringResource(R.string.class_grade, it) }).joinToString(" "), tone = ClassicRow.GOOD))
                    report.place?.let { add(ClassicRow.Line("report-place", stringResource(R.string.class_my_place, placeWord(it)), tone = ClassicRow.GOOD)) }
                    plan.parts.forEach { pt -> add(ClassicRow.Line("rp-${pt.id}", partWords(pt, report.parts[pt.id]))) }
                    // As it was released: its design and look then, whatever they are now.
                    val design = report.design ?: LocalClassDocs.current.designOf(c.id)
                    val look = keptLookOf(report.lookVersion)
                    val card = reportCard(c, LocalMyName.current, report.parts, report.total, report.parts.values.all { it != null }, report.grade,
                        report.attendance, report.place, testsOf = { pid -> mine.tests.filter { it.part == pid && it.marked }.map { t ->
                            t.name to (t.marks[key]?.let { context.getString(R.string.class_mark_out_of, ClassResults.mark(it), ClassResults.mark(t.outOf)) }
                                ?: context.getString(R.string.class_not_marked)) } },
                        on = report.on.ifEmpty { Conditions.today() }, design = design, signer = report.signer,
                        signature = mv.mns.ngo.ui.certificates.rememberSignatureImages(orgId, listOf(report.signer?.version.orEmpty())).firstOrNull())
                    val cardFile = stringResource(R.string.class_card_file, LocalMyName.current, c.name).take(120)
                    add(ClassicRow.Action("share", stringResource(R.string.class_my_report_share)) { shareCard(context, card, look, design, cardFile) })
                    cardSaved?.let { add(ClassicRow.Line("card-saved", stringResource(it))) }
                    // Kept on one's own phone too (owner, 2026-12-20).
                    add(ClassicRow.Action("save", stringResource(R.string.class_my_report_save)) {
                        runCatching { ReportCardPdf.make(card, look, design) }.onSuccess { savingCard = it; saveCard.launch("$cardFile.pdf") }
                    })
                }
            }
            add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = leave))
        }
        ClassicPage(top = { ClassHeading(title) }, rows = rows, focusId = "card-saved".takeIf { cardSaved != null })
        return
    }
    val open = stringResource(R.string.org_open)
    val rows = buildList {
        if (gone) add(ClassicRow.Line("left", stringResource(R.string.class_you_left, Dates.shown(record!!.leftOn))))
        add(ClassicRow.Line("about", listOfNotNull(c.about.ifBlank { null },
            c.teachers.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_teachers_said, it) },
            timetableWords(c)?.let { "$it." }).joinToString(" ").ifBlank { stringResource(R.string.class_no_details) }))
        c.terms.lastOrNull()?.takeIf { !gone && !c.finished && mv.mns.ngo.data.ClassCalendar.afterLastTerm(c, clockDay) }?.let { t ->
            add(ClassicRow.Line("term-ended", stringResource(R.string.class_term_ended_student, t.name, Dates.shown(t.to)), tone = ClassicRow.WARN))
        }
        if (c.terms.isNotEmpty()) {
            val nowWord = stringResource(R.string.class_term_now)
            add(ClassicRow.Choice("term", stringResource(R.string.class_term_shown),
                c.terms.reversed().map { t -> t.id to (if (t.id == nowTerm?.id) "${t.name}, $nowWord" else t.name) } +
                    (MY_ALL_TERMS to stringResource(R.string.class_term_all)), termChoice ?: nowTerm?.id) { termChoice = it })
        }
        if (!gone) mv.mns.ngo.data.ClassCalendar.next(clockDay, clockNow, listOf(c), entries, mapOf(c.id to changes))[c.id]?.let { n ->
            addAll(nextRows(listOf(n), clockDay, clockNow, showClass = false,
                onAskExcuse = if (c.finished || myKey == null) null else ({ nx -> askDate = nx.date; asking = NEW_EXCUSE; askNotice = null })))
        }
        changes.filter { maxOf(it.date, it.heldOn.orEmpty()) >= clockDay }.forEach { ch ->
            add(ClassicRow.Line("chg-${ch.id}", changeWords(ch, ""), tone = ClassicRow.WARN))
        }
        when {
            mine != null && key.isEmpty() -> add(ClassicRow.Line("not", stringResource(R.string.class_not_your_record)))
            mine == null && failed -> add(ClassicRow.Line("failed", stringResource(R.string.classes_failed), error = true))
            mine == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        }
        if (key.isNotEmpty() && mine != null) {
            // Work due soon, said first (owner, 2026-12-02: what to do and by when).
            val toDo = mine.work.filter { it.dueOn >= clockDay }
            if (toDo.isNotEmpty()) add(ClassicRow.Line("to-do", pluralStringResource(R.plurals.class_work_to_do, toDo.size, toDo.size,
                toDo.minOf { it.dueOn }.let { Dates.shown(it) }), tone = ClassicRow.WARN))
            add(ClassicRow.Heading("h-mine", stringResource(R.string.class_my_sections)))
            if (showsDays) {
                val (attended, held) = ClassResults.attendance(plan, key, mine.sessions)
                add(ClassicRow.Item(MY_DAYS, stringResource(if (c.studentsSeeAttendance) R.string.class_my_attendance else R.string.class_my_days),
                    listOfNotNull(if (c.studentsSeeAttendance && held > 0)
                        stringResource(R.string.class_attendance_said, ClassResults.percent(attended * 100.0 / held), attended, held) else null,
                        partPart?.let { pp -> ClassResults.participation(plan, key, mine.sessions)?.let { partWords(pp, it) } }).joinToString(" ").ifBlank { null },
                    open, R.drawable.ic_tool_activities) { section = MY_DAYS })
            }
            // A place for each part marked (class tests, the final exam...): its work and its marks.
            markParts.forEach { pt ->
                val tests = mine.tests.filter { it.part == pt.id }
                val work = mine.work.count { it.partId == pt.id && it.dueOn >= clockDay }
                add(ClassicRow.Item(MY_PART + pt.id, pt.name, listOfNotNull(
                    if (tests.isEmpty()) stringResource(R.string.class_my_marks_none)
                        else pluralStringResource(R.plurals.class_part_marked, tests.size, tests.size, tests.last().let { t ->
                            t.marks[key]?.let { stringResource(R.string.class_mark_out_of, ClassResults.mark(it), ClassResults.mark(t.outOf)) } ?: stringResource(R.string.class_not_sat) }),
                    if (work > 0) pluralStringResource(R.plurals.class_work_count, work, work) else null).joinToString(" "),
                    open, R.drawable.ic_tool_reports) { section = MY_PART + pt.id })
            }
            if (otherWork.isNotEmpty()) add(ClassicRow.Item(MY_OTHER_WORK, stringResource(R.string.class_other_work),
                pluralStringResource(R.plurals.class_work_count, otherWork.size, otherWork.size), open, R.drawable.ic_tool_notes) { section = MY_OTHER_WORK })
            add(ClassicRow.Item("lesson-notes", stringResource(R.string.class_lessons_open), null, open, R.drawable.ic_tool_notes) { lessonsOpen = true })
            if (!rules.isNullOrEmpty()) add(ClassicRow.Item(MY_RULES, pluralStringResource(R.plurals.class_rules_open, rules.size, rules.size), null,
                open, R.drawable.ic_tool_policies) { section = MY_RULES })
            val waiting = excuses.count { it.status == mv.mns.ngo.data.ExcuseRequest.ASKED }
            add(ClassicRow.Item(MY_EXCUSES, stringResource(R.string.class_excuse_heading),
                if (waiting > 0) pluralStringResource(R.plurals.class_my_excuses_waiting, waiting, waiting) else null,
                open, R.drawable.ic_tool_notices) { section = MY_EXCUSES })
            if (c.reportsReleased && mine.report != null) add(ClassicRow.Item(MY_REPORT, stringResource(R.string.class_my_report),
                stringResource(R.string.class_total, ClassResults.totalPoints(mine.report.total)), open, R.drawable.ic_tool_reports) { section = MY_REPORT })
        }
        // One who also looks after or teaches the class opens it as a student first (owner, 2026-12-12), and goes on from here.
        if (onKeep != null) add(ClassicRow.Action("keep", stringResource(R.string.class_keep_open), onClick = onKeep))
        add(ClassicRow.Action("back", stringResource(R.string.classes_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(c.name) }, rows = rows, focusId = backFrom)
}

private const val MY_DAYS = "my-days"
private const val MY_PART = "my-part-"
private const val MY_OTHER_WORK = "my-other-work"
private const val MY_EXCUSES = "my-excuses"
private const val MY_REPORT = "my-report"
private const val MY_RULES = "my-rules"

/** The organisation's name, and the person's own name, for report cards (given by Classes). */
internal val LocalOrgName = androidx.compose.runtime.compositionLocalOf { "" }
internal val LocalMyName = androidx.compose.runtime.compositionLocalOf { "" }

/**
 * A report card, in the app's language, as [ReportCardPdf] lays it out (owner, 2026-12-06): who and which class, each
 * part with its weight and the points it gave, each marked test under its part, the total out of 100, the grade once
 * every part has its points, attendance and place; issued on [on]. The class's card [design] may leave out the tests,
 * grade, attendance or place (owner, 2026-12-18).
 */
@Composable
internal fun reportCard(c: SchoolClass, student: String, parts: Map<String, Double?>, total: Double, complete: Boolean, grade: String,
                        attendance: Int?, place: Int?, testsOf: (String) -> List<Pair<String, String>>,
                        on: String, design: mv.mns.ngo.data.DocDesign, signer: mv.mns.ngo.data.Signer? = null,
                        signature: ByteArray? = null): ReportCardPdf.Card {
    val notYet = stringResource(R.string.class_card_not_yet)
    val withTests = design.shows(mv.mns.ngo.data.Looks.PART_TESTS)
    val rows = c.plan.parts.flatMap { part ->
        listOf(ReportCardPdf.Row(part.name, part.weight.toString(), parts[part.id]?.let { ClassResults.points(it, part.weight) } ?: notYet)) +
            (if (withTests) testsOf(part.id) else emptyList()).map { (name, mark) -> ReportCardPdf.Row(name, "", mark, indent = true) }
    }
    return ReportCardPdf.Card(
        organisation = LocalOrgName.current,
        title = stringResource(R.string.class_card_title),
        about = listOfNotNull(stringResource(R.string.class_card_student, student), stringResource(R.string.class_card_class, c.name),
            place?.takeIf { design.shows(mv.mns.ngo.data.Looks.PART_PLACE) }?.let { stringResource(R.string.class_card_place, placeWord(it)) }),
        head = ReportCardPdf.Row(stringResource(R.string.class_card_part), stringResource(R.string.class_card_weight), stringResource(R.string.class_card_points)),
        rows = rows,
        total = ReportCardPdf.Row(stringResource(if (complete) R.string.class_card_total else R.string.class_card_total_so_far), "100", ClassResults.totalPoints(total)),
        // A grade only once every part has its points (a grade on a total so far is not the student's grade); what they
        // may sit is for the class during the term, not for the report card (owner, 2026-12-06).
        after = listOfNotNull(grade.ifBlank { null }?.takeIf { complete && design.shows(mv.mns.ngo.data.Looks.PART_GRADE) }
                ?.let { stringResource(R.string.class_card_grade, it) },
            // The share of classes attended, apart from the attendance marks a part may give (owner, 2026-12-20: "Attendance"
            // twice looked like a mistake).
            attendance?.takeIf { design.shows(mv.mns.ngo.data.Looks.PART_ATTENDANCE) }?.let { stringResource(R.string.class_card_attended, it) }),
        footer = stringResource(R.string.class_card_issued, Dates.shown(on), LocalOrgName.current.ifBlank { c.name }),
        rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl,
        signer = signer?.let { it.name to it.position }, signature = signature,
        outOf = stringResource(R.string.class_mark_out_of, "%1\$s", "%2\$s")
    )
}

/** Shares [card] as a PDF in the organisation's [look] and the card's [design], named after the student and class. */
/** The card as readable words on the clipboard, ready to paste into a message. */
private fun copyCard(context: Context, card: ReportCardPdf.Card): Notice = runCatching {
    context.getSystemService(android.content.ClipboardManager::class.java)!!
        .setPrimaryClip(android.content.ClipData.newPlainText(card.title, ReportCardPdf.text(card)))
}.fold({ Notice(R.string.class_card_copied, isError = false) }, { Notice(R.string.export_failed) })

private fun shareCard(context: Context, card: ReportCardPdf.Card, look: mv.mns.ngo.data.OrgLook, design: mv.mns.ngo.data.DocDesign, fileName: String): Notice? =
    runCatching { ReportCardPdf.make(card, look, design) }.fold({ mv.mns.ngo.ui.ShareFile.share(context, it, fileName, "application/pdf") },
        { Notice(R.string.export_failed) })

/**
 * "Completed the course: attended 96% (80% needed), sat Final exam, 85.2 (pass mark 50)." or "Not completed yet: ..."
 * with each condition as it stands.
 */
@Composable
internal fun completionWords(plan: mv.mns.ngo.data.AssessmentPlan, s: mv.mns.ngo.data.CompletionStanding): String {
    val c = plan.completion
    val parts = listOfNotNull(
        s.attendanceMet?.let { met -> stringResource(if (met) R.string.class_completion_attendance_met else R.string.class_completion_attendance_short,
            s.attendance ?: 0, c.minAttendance) }
    ) + s.sat.map { (id, sat) -> val name = plan.parts.firstOrNull { it.id == id }?.name.orEmpty()
        stringResource(if (sat) R.string.class_completion_sat else R.string.class_completion_not_sat, name) } +
        listOfNotNull(s.passed?.let { passed -> when {
            !s.totalKnown -> stringResource(R.string.class_completion_total_waiting, c.passMark)
            passed -> stringResource(R.string.class_completion_passed, ClassResults.totalPoints(s.total), c.passMark)
            else -> stringResource(R.string.class_completion_not_passed, ClassResults.totalPoints(s.total), c.passMark)
        } })
    return stringResource(if (s.completed) R.string.class_completion_done else R.string.class_completion_not_yet, parts.joinToString(", "))
}

/** "First", "Second", ... (places up to five; beyond, the number). */
@Composable
internal fun placeWord(place: Int): String = when (place) {
    1 -> stringResource(R.string.class_place_1)
    2 -> stringResource(R.string.class_place_2)
    3 -> stringResource(R.string.class_place_3)
    4 -> stringResource(R.string.class_place_4)
    5 -> stringResource(R.string.class_place_5)
    else -> stringResource(R.string.class_place_n, place)
}

/**
 * The results of [classes] ranked together with this one, by class id, each as in its term now (its plan, its students
 * then, its sessions and tests); a class whose records cannot be read (not one's to see) is left out.
 */
@Composable
private fun rememberPlaceEntries(orgId: String, classes: List<SchoolClass>, source: ClassesSource): Map<String, List<ClassPlaces.Entry>> {
    var entries by remember(orgId) { mutableStateOf<Map<String, List<ClassPlaces.Entry>>>(emptyMap()) }
    classes.forEach { o ->
        androidx.compose.runtime.key(o.id) {
            LaunchedEffect(o.id) {
                kotlinx.coroutines.flow.combine(source.watchRoster(orgId, o.id), source.watchSessions(orgId, o.id), source.watchTests(orgId, o.id)) { r, s, t ->
                    placeEntriesOf(o, r.getOrNull(), s.getOrNull(), t.getOrNull())
                }.collect { list -> if (list != null) entries = entries + (o.id to list) }
            }
        }
    }
    return entries
}

private const val NEW_EXCUSE = "@new"

/** A class's results for places, as in its term now; null until its students, sessions and tests are all read. */
private fun placeEntriesOf(o: SchoolClass, roster: List<ClassPerson>?, sessions: List<ClassSession>?, tests: List<ClassTest>?): List<ClassPlaces.Entry>? {
    if (roster == null || sessions == null || tests == null) return null
    val oc = o.copy(students = roster)
    val term = mv.mns.ngo.data.ClassTerms.current(oc, Conditions.today())
    return ClassResults.table(mv.mns.ngo.data.ClassTerms.view(oc, term), mv.mns.ngo.data.ClassTerms.sessions(oc, term, sessions),
        mv.mns.ngo.data.ClassTerms.tests(oc, term, tests)).map { (p, res) -> ClassPlaces.Entry("${o.id}/${p.key}", p.name, o.name, res.total, res.parts) }
}

/** On a student's page, all terms together. */
private const val MY_ALL_TERMS = "@all"
