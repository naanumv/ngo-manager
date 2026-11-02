package mv.mns.ngo.data

import com.google.firebase.firestore.FieldPath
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

/**
 * One year's report: the format it was started with, each section's words, the sections marked done, and
 * [choices]: what the report committee chose to put in each filled section (kept, so filling again after new
 * records keeps them).
 */
data class AnnualReport(
    val year: String,
    val sections: List<ReportSection>,
    val texts: Map<String, String> = emptyMap(),
    val done: List<String> = emptyList(),
    val choices: Map<String, SectionChoices> = emptyMap()
) {
    fun text(id: String): String = texts[id].orEmpty()
    fun choices(id: String): SectionChoices = choices[id] ?: SectionChoices()
    val doneCount: Int get() = sections.count { it.id in done }
}

/** A category the year's activities are sorted under (Education, Awareness, a partner...), named by the organisation. */
data class ReportCategory(val id: String, val name: String) {
    companion object {
        fun newId(): String = "c" + UUID.randomUUID().toString().replace("-", "").take(8)
    }
}

/**
 * "Choose what goes in" for one section (owner, 2026-11-02: choose, group and leave out first, then the
 * words). Which parts are used depends on the section's kind:
 * activities: [categories] in the report's order, [placed] (a sort item, see [ActivitySort], to a category
 * id or [LEFT_OUT]) and [together] (similar activities in a category written as one sentence);
 * meetings and members: [leftOut] (meetings, decisions or people not to mention);
 * finance: [oneLine] (kinds of money received written as one line with how many gave, instead of each
 * giver) and [groupBy] for the money spent; plans: [groupBy].
 */
data class SectionChoices(
    val categories: List<ReportCategory> = emptyList(),
    val placed: Map<String, String> = emptyMap(),
    val together: Boolean = true,
    val leftOut: Set<String> = emptySet(),
    val oneLine: Set<String> = emptySet(),
    val groupBy: String = ""
) {
    /** The category an item is under; null when not sorted yet, left out, or its category was removed. */
    fun categoryOf(item: String): ReportCategory? = placed[item]?.let { id -> categories.firstOrNull { it.id == id } }
    fun isLeftOut(item: String): Boolean = placed[item] == LEFT_OUT
    fun isSorted(item: String): Boolean = isLeftOut(item) || categoryOf(item) != null

    fun place(items: Collection<String>, to: String): SectionChoices = copy(placed = placed + items.associateWith { to })
    /** Takes a category away; what was under it is not sorted any more (sorted again, never lost silently). */
    fun withoutCategory(id: String): SectionChoices = copy(categories = categories.filter { it.id != id }, placed = placed.filterValues { it != id })
    fun withCategory(c: ReportCategory): SectionChoices =
        if (categories.any { it.id == c.id }) copy(categories = categories.map { if (it.id == c.id) c else it }) else copy(categories = categories + c)
    fun moveCategory(id: String, by: Int): SectionChoices {
        val i = categories.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in categories.indices) return this
        val list = categories.toMutableList()
        list[i] = categories[j].also { list[j] = categories[i] }
        return copy(categories = list)
    }
    fun toggled(key: String, inIt: Boolean): SectionChoices = copy(leftOut = if (inIt) leftOut - key else leftOut + key)

    companion object {
        const val LEFT_OUT = "-"
        /** How finance spending or plans are grouped. */
        const val BY_BUDGET = "budget"
        const val BY_PROGRAMME = "programme"
        const val BY_KIND = "kind"
        const val BY_NONE = "none"

        fun write(c: SectionChoices): Map<String, Any> = mapOf(
            "categories" to c.categories.map { mapOf("id" to it.id, "name" to it.name) },
            "placed" to c.placed, "together" to c.together, "leftOut" to c.leftOut.sorted(), "oneLine" to c.oneLine.sorted(), "groupBy" to c.groupBy)

        fun read(value: Any?): SectionChoices {
            val m = value as? Map<*, *> ?: return SectionChoices()
            return SectionChoices(
                categories = (m["categories"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { c ->
                    val id = c["id"] as? String ?: return@mapNotNull null
                    ReportCategory(id, c["name"] as? String ?: "")
                },
                placed = (m["placed"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }.toMap(),
                together = m["together"] as? Boolean ?: true,
                leftOut = (m["leftOut"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
                oneLine = (m["oneLine"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
                groupBy = m["groupBy"] as? String ?: "")
        }
    }
}

/**
 * The activities sorting (designed with the owner 2026-10-25): the year's activities are gone through one
 * item at a time. A series is one item (its sessions go together); any other activity is its own item.
 */
data class SortItem(val key: String, val activities: List<Activity>) {
    val first: Activity get() = activities.first()
    val firstDate: String get() = first.date
    /** The first partner named, in lower case ("" for none): similar items share it. */
    val partner: String get() = activities.flatMap { it.partners }.firstOrNull { it.isNotBlank() }?.trim()?.lowercase().orEmpty()
}

object ActivitySort {
    fun keyOf(a: Activity): String = if (a.series.isNotBlank()) "s:" + a.series.trim().lowercase() else "a:" + a.id

    /** [activities] as sort items, by their first date. */
    fun items(activities: List<Activity>): List<SortItem> =
        activities.sortedBy { it.date }.groupBy(::keyOf).map { (key, list) -> SortItem(key, list) }.sortedBy { it.firstDate }

    /** The next item not sorted yet after [after] (in date order, starting again from the beginning), skipping [skipped]. */
    fun next(items: List<SortItem>, c: SectionChoices, after: String?, skipped: Set<String> = emptySet()): SortItem? {
        val open = items.filter { !c.isSorted(it.key) && it.key !in skipped }
        val i = items.indexOfFirst { it.key == after }
        return open.firstOrNull { items.indexOf(it) > i } ?: open.firstOrNull()
    }

    /**
     * Items not sorted yet that are like [item]: the same kind and involvement, and the same first partner
     * when it has one ("all the meetings we attended with the ministry"), so they can be moved together.
     */
    fun similar(item: SortItem, items: List<SortItem>, c: SectionChoices): List<SortItem> = items.filter {
        it.key != item.key && !c.isSorted(it.key) && it.first.kind == item.first.kind && it.first.involvement == item.first.involvement &&
            (item.partner.isEmpty() || it.partner == item.partner)
    }

    /**
     * The category an item probably belongs to, from the choices already made: the one used most for items
     * with the same partner, else for the same kind and involvement. Null when nothing like it is sorted.
     */
    fun suggestion(item: SortItem, items: List<SortItem>, c: SectionChoices): ReportCategory? {
        val placed = items.filter { it.key != item.key }.mapNotNull { o -> c.categoryOf(o.key)?.let { o to it } }
        fun most(found: List<Pair<SortItem, ReportCategory>>) = found.groupingBy { it.second }.eachCount().maxByOrNull { it.value }?.key
        return (if (item.partner.isNotEmpty()) most(placed.filter { it.first.partner == item.partner }) else null)
            ?: most(placed.filter { it.first.first.kind == item.first.kind && it.first.first.involvement == item.first.involvement })
    }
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

    /**
     * Saves what goes into one section ([SectionChoices]); only that section's choices change, so several people can sort
     * at once. Not written to the history one by one (sorting a year's activities is many small steps); the
     * section's words, when saved, are.
     */
    suspend fun saveChoices(orgId: String, year: String, sectionId: String, choices: SectionChoices, actor: Actor): ActionResult = attempt(orgId, actor) {
        reports(orgId).document(year).update(FieldPath.of("choices", sectionId), SectionChoices.write(choices),
            FieldPath.of("updatedBy"), actor.uid, FieldPath.of("updatedAt"), FieldValue.serverTimestamp()).await()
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
            done = (d["done"] as? List<*>).orEmpty().filterIsInstance<String>(),
            choices = (d["choices"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String) k to SectionChoices.read(v) else null }.toMap()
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

/** A member as the report names them: [number] from the organisation's member-number question ("" when none), [reason] for leaving. */
data class ReportMember(val id: String, val name: String, val number: String = "", val reason: String? = null)

/**
 * Members who joined (or came back) and who left in a year, and the members now. [joinedQuestion]: the
 * organisation's date-joined question joining was read from ("" when none is chosen: then the history).
 */
data class MemberChanges(val joined: List<ReportMember>, val left: List<ReportMember>, val now: Int, val joinedQuestion: String = "")

object MemberYear {
    /**
     * Who joined and who left in [year] (owner, 2026-11-02: the report counted members typed into the app in
     * 2026 as joining in 2026). Joining is the organisation's own date-joined answer when it has chosen that
     * question, else the history's "joined" (added by hand as a new member); coming back ("rejoined") always
     * counts. A record imported or entered from an old list is never joining. Each member with their number,
     * so namesakes are told apart; by number, then name.
     */
    fun changes(year: String, form: MemberForm, everyone: List<Pair<Person, PersonDetails?>>): MemberChanges {
        val joinedField = form.joinedDate
        val numberField = form.memberNumber
        fun answer(p: Person, d: PersonDetails?, f: FormField) = FormField.answerText(p.listValues[f.id] ?: d?.values?.get(f.id))?.trim().orEmpty()
        fun inYear(e: MembershipEvent) = e.at?.let { java.text.SimpleDateFormat("yyyy", java.util.Locale.ROOT).format(it) } == year
        fun member(p: Person, d: PersonDetails?, reason: String? = null) = ReportMember(p.id, p.name, numberField?.let { answer(p, d, it) }.orEmpty(), reason)
        val joined = everyone.filter { (p, d) ->
            val history = d?.history.orEmpty()
            history.any { inYear(it) && it.change == "rejoined" } ||
                (if (joinedField != null) answer(p, d, joinedField).startsWith(year) else history.any { inYear(it) && it.change == "joined" })
        }.map { (p, d) -> member(p, d) }
        val left = everyone.mapNotNull { (p, d) ->
            d?.history.orEmpty().firstOrNull { inYear(it) && it.change == "left" }?.let { member(p, d, it.reason ?: p.leftReason) }
        }
        return MemberChanges(ordered(joined), ordered(left), everyone.count { it.first.current }, joinedField?.label.orEmpty())
    }

    /** By member number (as numbers when they are numbers), then by name; those without a number after. */
    fun ordered(list: List<ReportMember>): List<ReportMember> = list.sortedWith(
        compareBy<ReportMember> { it.number.isEmpty() }.thenBy { it.number.toLongOrNull() ?: Long.MAX_VALUE }.thenBy { it.number.lowercase() }.thenBy { it.name.lowercase() })
}

/** One-time reads of the members register and office holders for the report. */
class ReportPeopleSource(private val people: PeopleSource = PeopleSource(), private val holders: OfficeHoldersSource = OfficeHoldersSource()) {

    /** From each member's details and membership history (one read each, for those who may see members' details). */
    suspend fun changes(orgId: String, year: String): MemberChanges = kotlinx.coroutines.coroutineScope {
        val form = people.watchForm(orgId).first().getOrThrow()
        val everyone = people.watchList(orgId).first().getOrThrow()
        val withDetails = everyone.chunked(20).flatMap { chunk ->
            chunk.map { p -> async { p to people.details(orgId, p).getOrNull() } }.map { it.await() }
        }
        MemberYear.changes(year, form, withDetails)
    }

    suspend fun officeHolders(orgId: String): OfficeHolders = holders.watchAll(orgId).first().getOrThrow()
}
