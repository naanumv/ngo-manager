package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import java.util.UUID

/*
 * The annual report (owner, 2026-10-25/27; started 2026-11-02): a report per year, in the
 * organisation's OWN format. The ministry's format can change any time, so nothing about it is in
 * the code: a format is a list of sections (title, kind, the ministry's help text), changed whenever
 * needed; each year's report keeps the format it was started with. A section's text is either
 * written by people or filled from the app (activities, finance, next year's plans...) and then
 * edited: what is saved is always words, so the report reads as people wrote it.
 */

/**
 * One section of a report format. [kind]: what fills it ([ReportKind]); [help]: the ministry's instructions.
 * [group]: for meetings and the committee, the one committee or team it is about ("" for all of them), so a
 * format can have the executive committee's meetings and the general meetings as two sections, as the
 * ministry's format does. [registration] and [registeredOn]: for the organisation section, kept with the
 * format so each year's report has them without typing them again.
 */
data class ReportSection(val id: String, val title: String, val kind: String = ReportKind.WRITTEN, val help: String = "",
                         val group: String = "", val registration: String = "", val registeredOn: String = "") {
    companion object {
        fun newId(): String = "s" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/** What fills a section. The modules that can fill themselves today are marked "fills". */
object ReportKind {
    const val WRITTEN = "written"
    /** The organisation's name and the year (fills). */
    const val ORGANISATION = "organisation"
    /** The year's activities, grouped, in report sentences (fills, from Activities). */
    const val ACTIVITIES = "activities"
    /** Meetings held in the year by each committee and team: date, attendance, decisions (fills, from Meetings). */
    const val MEETINGS = "meetings"
    /** Members who joined and left in the year, with why they left (fills, from the membership history). */
    const val MEMBERS = "members"
    /** The committees and teams, who serves in which position, and the changes in the year (fills, from Groups). */
    const val COMMITTEE = "committee"
    /** The year's money: in by kind and giver, out by kind, balances (fills, from Finance). */
    const val FINANCE = "finance"
    /** Next year's plans with their budgets and quarters (fills, from Finance budgets). */
    const val PLANS = "plans"
    /** Approval at the annual general meeting, and signature lines for the office holders (fills). */
    const val APPROVAL = "approval"

    val ALL = listOf(WRITTEN, ORGANISATION, ACTIVITIES, MEETINGS, MEMBERS, COMMITTEE, FINANCE, PLANS, APPROVAL)
    /** Kinds the app can fill today. */
    val FILLS = setOf(ORGANISATION, ACTIVITIES, MEETINGS, MEMBERS, COMMITTEE, FINANCE, PLANS, APPROVAL)
}

/** The organisation's report format: its sections, in order. */
data class ReportFormat(val sections: List<ReportSection>) {
    fun move(id: String, by: Int): ReportFormat {
        val i = sections.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in sections.indices) return this
        val list = sections.toMutableList()
        list[i] = sections[j].also { list[j] = sections[i] }
        return ReportFormat(list)
    }

    fun with(section: ReportSection): ReportFormat =
        if (sections.any { it.id == section.id }) ReportFormat(sections.map { if (it.id == section.id) section else it })
        else ReportFormat(sections + section)

    fun without(id: String): ReportFormat = ReportFormat(sections.filter { it.id != id })

    companion object {
        /**
         * Sections from pasted headings, one per line ("1. About the association" or "About the
         * association"); numbers and bullets at the start are taken off. Each starts as written;
         * the kind is chosen afterwards.
         */
        fun fromHeadings(text: String): ReportFormat = ReportFormat(text.lines()
            .map { it.trim().replace(Regex("^([0-9]+[.)]?|[-•*])\\s*"), "").trim() }
            .filter { it.isNotEmpty() }
            .map { ReportSection(ReportSection.newId(), it) })
    }
}

/** One year's report: the format it was started with, each section's words, and the sections marked done. */
data class AnnualReport(
    val year: String,
    val sections: List<ReportSection>,
    val texts: Map<String, String> = emptyMap(),
    val done: List<String> = emptyList()
) {
    fun text(id: String): String = texts[id].orEmpty()
    val doneCount: Int get() = sections.count { it.id in done }
}

/** Reads and saves the report format (settings/reportFormat) and the reports (annualReports/{year}). */
class AnnualReportSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun formatDoc(orgId: String) = db.document("organizations/$orgId/settings/reportFormat")
    private fun reports(orgId: String) = db.collection("organizations/$orgId/annualReports")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    /** The format, live; null when the organisation has not set one (the screen offers a starting one). */
    fun watchFormat(orgId: String): Flow<Result<ReportFormat?>> = formatDoc(orgId).watch { d ->
        if (!d.exists()) null else ReportFormat(sectionsOf(d.get("sections")))
    }

    fun watchReports(orgId: String): Flow<Result<List<AnnualReport>>> = reports(orgId).watch { s ->
        s.documents.map { readReport(it.id, it.data.orEmpty()) }.sortedByDescending { it.year }
    }

    suspend fun saveFormat(orgId: String, format: ReportFormat, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(formatDoc(orgId), mapOf("sections" to format.sections.map(::writeSection), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "report.format", format.sections.size.toString()))
            .commit().await()
    }

    /** Starts [year]'s report with [format] as it is now (later changes to the format do not change it). */
    suspend fun start(orgId: String, year: String, format: ReportFormat, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(reports(orgId).document(year), mapOf("year" to year, "sections" to format.sections.map(::writeSection),
                "texts" to emptyMap<String, String>(), "done" to emptyList<String>(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "report.started", year))
            .commit().await()
    }

    /** Saves one section's words, and whether it is done; only that section changes (others may be writing theirs). */
    suspend fun saveSection(orgId: String, year: String, section: ReportSection, text: String, done: Boolean, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(reports(orgId).document(year), mapOf(
                "texts" to mapOf(section.id to text),
                "done" to if (done) FieldValue.arrayUnion(section.id) else FieldValue.arrayRemove(section.id),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            .set(history(orgId), historyEntry(actor, "member", "report.section", year, listOf(section.title)))
            .commit().await()
    }

    /** Changes the sections of [year]'s report itself (the format it keeps), keeping every section's words. */
    suspend fun saveSections(orgId: String, year: String, sections: List<ReportSection>, actor: Actor): ActionResult = attempt(orgId, actor) {
        reports(orgId).document(year).update(mapOf("sections" to sections.map(::writeSection), "updatedBy" to actor.uid,
            "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> Unit): ActionResult = try {
        // Offline, a write would be queued silently; ask the server first.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun writeSection(s: ReportSection): Map<String, Any> = mapOf("id" to s.id, "title" to s.title, "kind" to s.kind, "help" to s.help,
            "group" to s.group, "registration" to s.registration, "registeredOn" to s.registeredOn)

        fun sectionsOf(value: Any?): List<ReportSection> = (value as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { m ->
            val id = m["id"] as? String ?: return@mapNotNull null
            ReportSection(id, m["title"] as? String ?: "", (m["kind"] as? String)?.takeIf { it in ReportKind.ALL } ?: ReportKind.WRITTEN, m["help"] as? String ?: "",
                m["group"] as? String ?: "", m["registration"] as? String ?: "", m["registeredOn"] as? String ?: "")
        }

        fun readReport(id: String, d: Map<String, Any?>): AnnualReport = AnnualReport(
            year = d["year"] as? String ?: id,
            sections = sectionsOf(d["sections"]),
            texts = (d["texts"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }.toMap(),
            done = (d["done"] as? List<*>).orEmpty().filterIsInstance<String>()
        )
    }
}

/** A committee or team and its meetings of a year, as the report needs them. */
data class YearMeetings(val group: Group, val meetings: List<Meeting>, val shared: List<SharedMeeting>)

/**
 * One-time reads for filling report sections (owner: the report needs what happened, not live
 * screens). Each group's own meetings are read where this person may see that group's work; for
 * the others, what the group shared with everyone. Nothing is guessed: what cannot be read is left out.
 */
class ReportFillSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    suspend fun groups(orgId: String): List<Group> =
        db.collection("organizations/$orgId/groups").get().await().documents.map { GroupsSource.read(it.id, it.data.orEmpty()) }

    /** Every group's meetings held in [year] (official, held, not called off), newest groups' work by date. */
    suspend fun meetings(orgId: String, year: String): List<YearMeetings> {
        val shared = runCatching {
            db.collection("organizations/$orgId/sharedMeetings").get().await().documents.map { MeetingsSource.readShared(it.id, it.data.orEmpty()) }
        }.getOrDefault(emptyList()).filter { it.date.startsWith(year) }
        return groups(orgId).filter { !it.closed || it.past.any { p -> p.to.startsWith(year) } }.map { g ->
            val own = runCatching {
                db.collection("organizations/$orgId/groups/${g.id}/meetings").get().await().documents.map { MeetingsSource.read(it.id, it.data.orEmpty()) }
            }.getOrNull()
            YearMeetings(g, own.orEmpty().filter { it.date.startsWith(year) && it.held && !it.notHeld && it.official }.sortedBy { it.date },
                if (own == null) shared.filter { it.groupId == g.id }.sortedBy { it.date } else emptyList())
        }.filter { it.meetings.isNotEmpty() || it.shared.isNotEmpty() }
    }
}

/** Members who joined (or came back) and who left in a year, by name, with the reason someone left. */
data class MemberChanges(val joined: List<String>, val left: List<Pair<String, String?>>, val now: Int)

/** One-time reads of the members register and office holders for the report. */
class ReportPeopleSource(private val people: PeopleSource = PeopleSource(), private val holders: OfficeHoldersSource = OfficeHoldersSource()) {

    /** From each member's membership history (one read each, for those who may see members' details). */
    suspend fun changes(orgId: String, year: String): MemberChanges = kotlinx.coroutines.coroutineScope {
        val everyone = people.watchList(orgId).first().getOrThrow()
        val histories = everyone.chunked(20).flatMap { chunk ->
            chunk.map { p -> async { p to people.details(orgId, p).getOrNull()?.history.orEmpty() } }.map { it.await() }
        }
        fun inYear(e: MembershipEvent) = e.at?.let { java.text.SimpleDateFormat("yyyy", java.util.Locale.ROOT).format(it) } == year
        MemberChanges(
            joined = histories.filter { (_, h) -> h.any { inYear(it) && it.change in setOf("joined", "rejoined", "imported") } }.map { it.first.name }.sorted(),
            left = histories.mapNotNull { (p, h) -> h.firstOrNull { inYear(it) && it.change == "left" }?.let { p.name to (it.reason ?: p.leftReason) } }
                .sortedBy { it.first },
            now = everyone.count { it.current })
    }

    suspend fun officeHolders(orgId: String): OfficeHolders = holders.watchAll(orgId).first().getOrThrow()
}
