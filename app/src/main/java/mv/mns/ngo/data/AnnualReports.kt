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
import mv.mns.ngo.R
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
                         val group: String = "", val registration: String = "", val registeredOn: String = "",
                         /** Meetings: whose ([MAIN], [ALL] or [CHOSEN] in [groups]); "" for a section saved before, by [group]. */
                         val scope: String = "", val groups: List<String> = emptyList()) {
    /**
     * The groups whose meetings a meetings section counts (reviewer, 2026-12-21), or null for every group. A section
     * saved before keeps its meaning: [group] empty is every group, otherwise that one.
     */
    fun meetingGroups(all: List<Group>): Set<String>? = when (effectiveScope) {
        // Main committees: those at the top, not a general assembly of all members (its meetings are general meetings).
        MAIN -> all.filter { it.parent == null && !it.allMembers }.map { it.id }.toSet()
        ASSEMBLY -> all.filter { it.allMembers }.map { it.id }.toSet()
        ALL -> null
        CHOSEN -> groups.toSet()
        else -> if (group.isEmpty()) null else setOf(group)
    }

    /**
     * [scope], with the ministry's section 8 ("general meetings held") of a format saved from the starting one before
     * the general assembly could be chosen (owner, 2026-12-29) read as the general assembly's, so no one has to change
     * it by hand. Its id is the starting format's; one chosen by hand keeps its choice.
     */
    val effectiveScope: String get() =
        if (scope.isEmpty() && group.isEmpty() && kind == ReportKind.MEETINGS && id == STARTER_GENERAL_MEETINGS) ASSEMBLY else scope

    companion object {
        /** The id the starting format gives its section 8, general meetings (see [effectiveScope]). */
        const val STARTER_GENERAL_MEETINGS = "starter7"
        const val MAIN = "main"
        /** The general assembly (a group of all members): the ministry's "general meetings held" (2026-12-29). */
        const val ASSEMBLY = "assembly"
        const val ALL = "all"
        const val CHOSEN = "chosen"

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
    /** The year's classes: students, days held and attendance (fills, from Classes; agreed with the owner). */
    const val CLASSES = "classes"

    val ALL = listOf(WRITTEN, ORGANISATION, ACTIVITIES, MEETINGS, MEMBERS, COMMITTEE, CLASSES, FINANCE, PLANS, APPROVAL)
    /** Kinds the app can fill today. */
    val FILLS = setOf(ORGANISATION, ACTIVITIES, MEETINGS, MEMBERS, COMMITTEE, CLASSES, FINANCE, PLANS, APPROVAL)
}

/**
 * The organisation's report format: its sections, in order, and the report's own language ([language]: "dv", "en"; ""
 * for a format saved before it was asked, written in the app's language as then). Owner, 2026-12-28: an organisation
 * writes its report in its own language whatever language the app is in for the one writing it.
 */
data class ReportFormat(val sections: List<ReportSection>, val language: String = "") {
    fun move(id: String, by: Int): ReportFormat {
        val i = sections.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in sections.indices) return this
        val list = sections.toMutableList()
        list[i] = sections[j].also { list[j] = sections[i] }
        return copy(sections = list)
    }

    fun with(section: ReportSection): ReportFormat =
        if (sections.any { it.id == section.id }) copy(sections = sections.map { if (it.id == section.id) section else it })
        else copy(sections = sections + section)

    fun without(id: String): ReportFormat = copy(sections = sections.filter { it.id != id })

    companion object {
        /**
         * Sections from pasted headings, one per line ("1. About the association" or "About the
         * association"); numbers and bullets at the start are taken off. Each starts as written;
         * the kind is chosen afterwards.
         */
        /**
         * A report started with older sections, brought to [format] (owner, 2026-12-29: the 2026 report had 9 sections,
         * the format 12) without losing a word: each of the format's sections takes over the report's section with the
         * same title, or else the first of the same kind that fills itself (activities, finance...), keeping its id, so
         * its words, choices and "done" stay; the rest of the format's sections come in new; a section of the report
         * matching none is kept at the end when it holds words ([texts]), and left out when empty.
         */
        fun adopted(report: List<ReportSection>, format: List<ReportSection>, texts: Map<String, String>): List<ReportSection> {
            fun key(t: String) = t.trim().replace(Regex("^[0-9]+[.)]?\\s*"), "").lowercase()
            val left = report.toMutableList()
            val taken = format.map { f ->
                val same = left.firstOrNull { key(it.title) == key(f.title) }
                    ?: left.firstOrNull { it.kind == f.kind && f.kind != ReportKind.WRITTEN }
                // The format's meaning goes with it, whatever id the section takes (see effectiveScope).
                val g = f.copy(scope = f.effectiveScope)
                if (same == null) g.copy(id = ReportSection.newId()) else { left.remove(same); g.copy(id = same.id) }
            }
            return taken + left.filter { texts[it.id].orEmpty().isNotBlank() }
        }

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
    val choices: Map<String, SectionChoices> = emptyMap(),
    /** The day it was last changed ("2026-02-11"), "" when not known: a change after the meeting that approved it is an
     *  amendment not yet approved (reviewer, 2026-12-27: the approval belongs to the version approved). */
    val changedOn: String = "",
    /** Its own language, kept from the format it started with ([ReportFormat.language]); "" for the app's language. */
    val language: String = ""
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
 * id or [LEFT_OUT]), [together] (similar activities in a category written as one sentence) with
 * [categoryTogether] for categories set otherwise, and [sentences]: a sentence's own words where someone edited
 * it (keyed by its category and group, see [sentenceKey]), with [basedOn], the app's words it was edited from,
 * so a sentence whose activities changed afterwards is pointed out, never silently replaced;
 * meetings and members: [leftOut] (meetings, decisions or people not to mention);
 * finance: [incomeAs] (each kind of money received: [EACH_GIVER], [EVENT_GIVERS], [ONE_LINE] with how many gave,
 * or [BY_EVENT]) and [groupBy] for the money spent; plans: [groupBy].
 */
data class SectionChoices(
    val categories: List<ReportCategory> = emptyList(),
    val placed: Map<String, String> = emptyMap(),
    val together: Boolean = true,
    val leftOut: Set<String> = emptySet(),
    val incomeAs: Map<String, String> = emptyMap(),
    val groupBy: String = "",
    val categoryTogether: Map<String, Boolean> = emptyMap(),
    val sentences: Map<String, String> = emptyMap(),
    val basedOn: Map<String, String> = emptyMap(),
    /**
     * The words "Fill" last put into the section (owner, 2026-11-03: filling must not be a one-time paste): when the
     * section still holds them, filling again after more sorting or records replaces only that part, and the
     * committee's own paragraphs around it stay.
     */
    val filled: String = "",
    /** The day [filled] was put in ("2026-12-03"): a filled part is a copy of that day, not live (reviewer, 2026-12-27). */
    val filledOn: String = "",
    /**
     * Activities joined into one point of the report (owner, 2026-11-16: the NAPDI launch, orientation and committee
     * meetings said once, though not a series): sort item key to the point's name. Only the report is changed; the
     * activities stay as recorded, each still its own row in the full list.
     */
    val points: Map<String, String> = emptyMap(),
    /** The full list of activities after the categories: "" none, [LIST_BY_MONTH] or [LIST_BY_CATEGORY]. */
    val fullList: String = "",
    /** Whether sentences say how many members and guests took part. */
    val counts: Boolean = false
) {
    /** Whether similar activities in category [id] are written as one sentence. */
    fun togetherIn(id: String): Boolean = categoryTogether[id] ?: together
    fun incomeShown(kind: String): String = incomeAs[kind] ?: EACH_GIVER

    /** The words for a sentence the app drafted as [draft]: someone's own words when edited, else the draft. */
    fun words(key: String, draft: String): String = sentences[key] ?: draft
    /** A sentence edited from words the app would now write differently (its activities changed since). */
    fun changedSince(key: String, draft: String): Boolean = key in sentences && basedOn[key] != draft
    fun edited(key: String, words: String, draft: String): SectionChoices =
        if (words.trim() == draft.trim()) copy(sentences = sentences - key, basedOn = basedOn - key)
        else copy(sentences = sentences + (key to words.trim()), basedOn = basedOn + (key to draft))
    /** Keeps the edited words and takes them as matching the app's [draft] now ("Keep my words"). */
    fun keptAgainst(key: String, draft: String): SectionChoices = copy(basedOn = basedOn + (key to draft))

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
    /** Everything under category [from] goes under [into], and [from] is taken away (two names for one area). */
    fun merged(from: String, into: String): SectionChoices = if (from == into || categories.none { it.id == into }) this else copy(
        categories = categories.filter { it.id != from },
        placed = placed.mapValues { (_, to) -> if (to == from) into else to },
        categoryTogether = categoryTogether - from,
        sentences = sentences.filterKeys { !it.startsWith("$from|") }, basedOn = basedOn.filterKeys { !it.startsWith("$from|") })
    fun toggled(key: String, inIt: Boolean): SectionChoices = copy(leftOut = if (inIt) leftOut - key else leftOut + key)

    /** The point [item] is joined into, or null. */
    fun pointOf(item: String): String? = points[item]
    /** [items] joined into one point named [name] (any taken out of that point before are free again). */
    fun joinedAsPoint(name: String, items: Collection<String>): SectionChoices {
        val n = name.trim()
        return copy(points = points.filterValues { !it.equals(n, ignoreCase = true) } + items.associateWith { n })
    }
    /** The point [name] taken apart: its activities are said as before. */
    fun pointApart(name: String): SectionChoices = copy(points = points.filterValues { !it.equals(name.trim(), ignoreCase = true) })

    companion object {
        const val LEFT_OUT = "-"
        /** How finance spending or plans are grouped. */
        const val BY_BUDGET = "budget"
        const val BY_PROGRAMME = "programme"
        const val BY_KIND = "kind"
        const val BY_NONE = "none"
        /** How a kind of money received is written. */
        const val EACH_GIVER = "each"
        const val ONE_LINE = "one"
        const val BY_EVENT = "event"
        /** Each event as a small heading with each giver named under it, then the total (BVISM's 2025 report). */
        const val EVENT_GIVERS = "eventGivers"
        const val LIST_BY_MONTH = "month"
        const val LIST_BY_CATEGORY = "category"

        /** A joined sentence's lasting key: its category and the group the report writes it from. */
        fun sentenceKey(categoryId: String, groupKey: String) = "$categoryId|$groupKey"

        /**
         * Several people sorting one section at once (owner, 2026-11-15: "they both are trying to choose different
         * items for the same category, or add to different categories"): [mine] is what this person changed from
         * [base], the choices as their phone had them; [theirs] is what is saved now, with what others changed
         * meanwhile. Only what this person changed is put on top of [theirs], so nobody's sorting is lost. Where
         * both changed the very same thing (one activity moved to two categories), this later change stands, and
         * both see it, as the page is live.
         */
        fun merge(base: SectionChoices, mine: SectionChoices, theirs: SectionChoices): SectionChoices {
            fun <V> map(b: Map<String, V>, m: Map<String, V>, t: Map<String, V>): Map<String, V> {
                val out = t.toMutableMap()
                (b.keys + m.keys).forEach { k ->
                    when {
                        k !in m -> if (k in b) out.remove(k)
                        m[k] != b[k] -> out[k] = m.getValue(k)
                    }
                }
                return out
            }
            fun <V> one(b: V, m: V, t: V): V = if (m != b) m else t
            // Categories: those this person added, renamed or took away; the order this person gave, with any
            // category another added meanwhile kept at the end.
            val baseIds = base.categories.map { it.id }.toSet()
            val mineIds = mine.categories.map { it.id }.toSet()
            val removed = baseIds - mineIds
            val renamed = mine.categories.filter { c -> base.categories.any { it.id == c.id && it.name != c.name } }.associateBy { it.id }
            val kept = theirs.categories.filter { it.id !in removed }.map { renamed[it.id] ?: it }
            val added = mine.categories.filter { it.id !in baseIds && kept.none { k -> k.id == it.id } }
            val all = kept + added
            val orderChanged = mine.categories.map { it.id } != base.categories.map { it.id }.filter { it in mineIds } + mine.categories.map { it.id }.filter { it !in baseIds }
            val categories = if (!orderChanged) all
                else mine.categories.mapNotNull { c -> all.firstOrNull { it.id == c.id } } + all.filter { it.id !in mineIds }
            return SectionChoices(
                categories = categories,
                // An activity another put under a category this person took away is not sorted any more, as on one phone.
                placed = map(base.placed, mine.placed, theirs.placed).filterValues { it !in removed },
                together = one(base.together, mine.together, theirs.together),
                leftOut = theirs.leftOut + (mine.leftOut - base.leftOut) - (base.leftOut - mine.leftOut),
                incomeAs = map(base.incomeAs, mine.incomeAs, theirs.incomeAs),
                groupBy = one(base.groupBy, mine.groupBy, theirs.groupBy),
                categoryTogether = map(base.categoryTogether, mine.categoryTogether, theirs.categoryTogether),
                sentences = map(base.sentences, mine.sentences, theirs.sentences),
                basedOn = map(base.basedOn, mine.basedOn, theirs.basedOn),
                filled = one(base.filled, mine.filled, theirs.filled),
                filledOn = one(base.filledOn, mine.filledOn, theirs.filledOn),
                points = map(base.points, mine.points, theirs.points),
                fullList = one(base.fullList, mine.fullList, theirs.fullList),
                counts = one(base.counts, mine.counts, theirs.counts)
            )
        }

        fun write(c: SectionChoices): Map<String, Any> = mapOf(
            "categories" to c.categories.map { mapOf("id" to it.id, "name" to it.name) },
            "placed" to c.placed, "together" to c.together, "leftOut" to c.leftOut.sorted(), "incomeAs" to c.incomeAs, "groupBy" to c.groupBy,
            "categoryTogether" to c.categoryTogether, "sentences" to c.sentences, "basedOn" to c.basedOn, "filled" to c.filled, "filledOn" to c.filledOn,
            "points" to c.points, "fullList" to c.fullList, "counts" to c.counts)

        private fun strings(value: Any?): Map<String, String> =
            (value as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }.toMap()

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
                incomeAs = strings(m["incomeAs"]),
                groupBy = m["groupBy"] as? String ?: "",
                categoryTogether = (m["categoryTogether"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String && v is Boolean) k to v else null }.toMap(),
                sentences = strings(m["sentences"]),
                basedOn = strings(m["basedOn"]), filled = m["filled"] as? String ?: "", filledOn = m["filledOn"] as? String ?: "",
                points = strings(m["points"]), fullList = m["fullList"] as? String ?: "", counts = m["counts"] as? Boolean ?: false)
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
     * Items under one category that may be one point: those whose short titles or series share a short name written
     * in capitals ("NAPDI", "UNSDCF"), not joined yet, two or more. Only offered; the committee decides (owner,
     * 2026-11-16). A name used by most of the items (an organisation's own) says nothing and is not offered.
     */
    fun pointSuggestions(under: List<SortItem>, c: SectionChoices): List<Pair<String, List<String>>> {
        val free = under.filter { c.pointOf(it.key) == null }
        val shortName = Regex("\\b[A-Z][A-Z0-9]{2,}\\b")
        val named = free.associate { item -> item.key to item.activities.flatMap { a -> shortName.findAll(a.title + " " + a.series).map { it.value } }.toSet() }
        return named.values.flatten().distinct().mapNotNull { name ->
            val with = free.filter { name in named.getValue(it.key) }.map { it.key }
            name.takeIf { with.size >= 2 && with.size * 2 <= free.size.coerceAtLeast(4) }?.let { it to with }
        }.sortedByDescending { it.second.size }
    }

    /** The report area recorded with an item ([Activity.area]); "" when none was said. */
    fun areaOf(item: SortItem): String = item.activities.map { it.area.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()

    /** Items not sorted yet that carry a report area from recording. */
    fun withArea(items: List<SortItem>, c: SectionChoices): List<SortItem> = items.filter { !c.isSorted(it.key) && areaOf(it).isNotEmpty() }

    /**
     * Each item not sorted yet that carries a report area put under the category of that name (made when there is
     * none yet), so the year's end is a short review of what was said while recording.
     */
    fun placedByArea(items: List<SortItem>, c: SectionChoices): SectionChoices = withArea(items, c).fold(c) { now, item ->
        val area = areaOf(item)
        val cat = now.categories.firstOrNull { it.name.trim().equals(area, ignoreCase = true) } ?: ReportCategory(ReportCategory.newId(), area)
        now.withCategory(cat).place(listOf(item.key), cat.id)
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
    private fun presence(orgId: String, year: String) = reports(orgId).document(year).collection("presence")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    /** The format, live; null when the organisation has not set one (the screen offers a starting one). */
    fun watchFormat(orgId: String): Flow<Result<ReportFormat?>> = formatDoc(orgId).watch { d ->
        if (!d.exists()) null else ReportFormat(sectionsOf(d.get("sections")), d.getString("language").orEmpty())
    }

    fun watchReports(orgId: String): Flow<Result<List<AnnualReport>>> = reports(orgId).watch { s ->
        s.documents.map { readReport(it.id, it.data.orEmpty()) }.sortedByDescending { it.year }
    }

    private fun designDoc(orgId: String) = db.document("organizations/$orgId/settings/reportDesign")

    /** How the official report's pages look (owner, 2026-12-20): its own colours and what its designer put on its pages. */
    fun watchDesign(orgId: String): Flow<Result<DocDesign>> = designDoc(orgId).watch { d -> DocDesign.read(d.get("design")) }

    suspend fun saveDesign(orgId: String, design: DocDesign, actor: Actor): ActionResult = try {
        designDoc(orgId).set(mapOf("design" to design.stored(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    suspend fun saveFormat(orgId: String, format: ReportFormat, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(formatDoc(orgId), mapOf("sections" to format.sections.map(::writeSection), "language" to format.language,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "report.format", format.sections.size.toString()))
            .commit().await()
    }

    /** Changes the language one year's report is written in (its words already written stay as they are). */
    suspend fun saveLanguage(orgId: String, year: String, language: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        reports(orgId).document(year).update(mapOf("language" to language, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    }

    /** Starts [year]'s report with [format] as it is now (later changes to the format do not change it). */
    suspend fun start(orgId: String, year: String, format: ReportFormat, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(reports(orgId).document(year), mapOf("year" to year, "sections" to format.sections.map(::writeSection), "language" to format.language,
                "texts" to emptyMap<String, String>(), "done" to emptyList<String>(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "report.started", year))
            .commit().await()
    }

    /**
     * A section's words, saved as they are written (owner, 2026-12-18: live, every colleague sees them at once): saved
     * only if the section still holds [base], the words this person last had from it, so nobody's words are ever written
     * over; otherwise [R.string.report_section_changed_meanwhile], and the page shows both to put together. Not written to
     * the history each time ([noteWritten] once, on leaving).
     */
    suspend fun saveWords(orgId: String, year: String, sectionId: String, base: String, text: String, actor: Actor): ActionResult =
        attemptResult(orgId, actor) {
            val doc = reports(orgId).document(year)
            db.runTransaction<ActionResult> { t ->
                val now = (t.get(doc).get("texts") as? Map<*, *>)?.get(sectionId) as? String ?: ""
                if (now != base) return@runTransaction ActionResult.Problem(R.string.report_section_changed_meanwhile)
                t.update(doc, FieldPath.of("texts", sectionId), text, FieldPath.of("updatedBy"), actor.uid,
                    FieldPath.of("updatedAt"), FieldValue.serverTimestamp())
                ActionResult.Done
            }.await()
        }

    /** A section marked done (or not), at once, whoever else is writing. */
    suspend fun markDone(orgId: String, year: String, sectionId: String, done: Boolean, actor: Actor): ActionResult = attempt(orgId, actor) {
        reports(orgId).document(year).update(mapOf("done" to if (done) FieldValue.arrayUnion(sectionId) else FieldValue.arrayRemove(sectionId),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    /** One history entry for a visit in which this person wrote in [section]. */
    suspend fun noteWritten(orgId: String, year: String, section: ReportSection, actor: Actor): ActionResult = attempt(orgId, actor) {
        history(orgId).set(historyEntry(actor, "member", "report.section", year, listOf(section.title))).await()
    }

    /**
     * Saves what goes into one section ([SectionChoices]): what this person changed from [base] is put on top of what
     * is saved now ([SectionChoices.merge]), so several people can sort at once and none of it is lost. Not written
     * to the history one by one (sorting a year's activities is many small steps); the section's words, when saved, are.
     */
    suspend fun saveChoices(orgId: String, year: String, sectionId: String, base: SectionChoices, choices: SectionChoices,
                            actor: Actor): ActionResult = attempt(orgId, actor) {
        val doc = reports(orgId).document(year)
        db.runTransaction { t ->
            val theirs = SectionChoices.read((t.get(doc).get("choices") as? Map<*, *>)?.get(sectionId))
            t.update(doc, FieldPath.of("choices", sectionId), SectionChoices.write(SectionChoices.merge(base, choices, theirs)),
                FieldPath.of("updatedBy"), actor.uid, FieldPath.of("updatedAt"), FieldValue.serverTimestamp())
        }.await()
    }

    /** Who is writing or sorting which section of [year]'s report now (each says so while the page is open). */
    fun watchPresence(orgId: String, year: String): Flow<Result<List<ReportPresence>>> = presence(orgId, year).watch { s ->
        s.documents.map { d ->
            ReportPresence(d.id, d.getString("name").orEmpty(), d.getString("section").orEmpty(), d.getString("doing").orEmpty(),
                d.getTimestamp("at")?.toDate()?.time ?: 0L)
        }
    }

    /** Says [actor] is [doing] ([ReportPresence.WRITING] or [ReportPresence.SORTING]) section [sectionId] now. */
    suspend fun here(orgId: String, year: String, sectionId: String, doing: String, name: String, actor: Actor) {
        runCatching {
            presence(orgId, year).document(actor.email).set(mapOf("name" to name, "section" to sectionId, "doing" to doing,
                "at" to FieldValue.serverTimestamp())).await()
        }
    }

    /** [actor] left the section. */
    suspend fun gone(orgId: String, year: String, actor: Actor) {
        runCatching { presence(orgId, year).document(actor.email).delete().await() }
    }

    /** Changes the sections of [year]'s report itself (the format it keeps), keeping every section's words. */
    suspend fun saveSections(orgId: String, year: String, sections: List<ReportSection>, actor: Actor): ActionResult = attempt(orgId, actor) {
        reports(orgId).document(year).update(mapOf("sections" to sections.map(::writeSection), "updatedBy" to actor.uid,
            "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    private suspend fun attemptResult(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Offline, a write would be queued silently; ask the server first.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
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
            "group" to s.group, "registration" to s.registration, "registeredOn" to s.registeredOn, "scope" to s.scope, "groups" to s.groups)

        fun sectionsOf(value: Any?): List<ReportSection> = (value as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { m ->
            val id = m["id"] as? String ?: return@mapNotNull null
            ReportSection(id, m["title"] as? String ?: "", (m["kind"] as? String)?.takeIf { it in ReportKind.ALL } ?: ReportKind.WRITTEN, m["help"] as? String ?: "",
                m["group"] as? String ?: "", m["registration"] as? String ?: "", m["registeredOn"] as? String ?: "",
                (m["scope"] as? String)?.takeIf { it in listOf(ReportSection.MAIN, ReportSection.ALL, ReportSection.CHOSEN) }.orEmpty(),
                (m["groups"] as? List<*>).orEmpty().filterIsInstance<String>())
        }

        fun readReport(id: String, d: Map<String, Any?>): AnnualReport = AnnualReport(
            year = d["year"] as? String ?: id,
            sections = sectionsOf(d["sections"]),
            texts = (d["texts"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }.toMap(),
            done = (d["done"] as? List<*>).orEmpty().filterIsInstance<String>(),
            choices = (d["choices"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> if (k is String) k to SectionChoices.read(v) else null }.toMap(),
            changedOn = (d["updatedAt"] as? com.google.firebase.Timestamp)?.toDate()
                ?.let { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(it) }.orEmpty(),
            language = d["language"] as? String ?: ""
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
data class ReportMember(val id: String, val name: String, val number: String = "", val reason: String? = null,
                        /** Their name in other languages, for a report in one of them. */
                        val names: Map<String, String> = emptyMap()) {
    fun nameIn(language: String): String = OtherNames.shown(name, names, language)
}

/** Members who joined (or came back) and who left in a year, and the members now. */
data class MemberChanges(val joined: List<ReportMember>, val left: List<ReportMember>, val now: Int)

object MemberYear {
    /**
     * Who joined and who left in [year], by each member's built-in Joined on and Left on dates (owner, 2026-11-03);
     * a member without a date counts by the app's own record (added as new in that year, marked as left in it).
     * Coming back ("rejoined") counts as joining. A record imported or typed in from an old list without a date is
     * never joining. Each member with their number, so namesakes are told apart; by number, then name.
     */
    fun changes(year: String, form: MemberForm, everyone: List<Pair<Person, PersonDetails?>>): MemberChanges {
        val numberField = form.memberNumber
        fun answer(p: Person, d: PersonDetails?, f: FormField) = FormField.answerText(p.listValues[f.id] ?: d?.values?.get(f.id))?.trim().orEmpty()
        fun inYear(e: MembershipEvent) = e.at?.let { java.text.SimpleDateFormat("yyyy", java.util.Locale.ROOT).format(it) } == year
        fun member(p: Person, d: PersonDetails?, reason: String? = null) = ReportMember(p.id, p.name, numberField?.let { answer(p, d, it) }.orEmpty(), reason, p.names)
        val joined = everyone.filter { (p, d) ->
            val history = d?.history.orEmpty()
            history.any { inYear(it) && it.change == "rejoined" } ||
                (if (p.joinedOn.isNotEmpty()) p.joinedOn.startsWith(year) else history.any { inYear(it) && it.change == "joined" })
        }.map { (p, d) -> member(p, d) }
        val left = everyone.mapNotNull { (p, d) ->
            val event = d?.history.orEmpty().lastOrNull { it.change == "left" }
            val leftInYear = if (p.leftOn.isNotEmpty()) !p.current && p.leftOn.startsWith(year) else event != null && inYear(event) && !p.current
            if (leftInYear) member(p, d, event?.reason ?: p.leftReason) else null
        }
        return MemberChanges(ordered(joined), ordered(left), everyone.count { it.first.current })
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

    /** The members register by id, for names in the report's language; empty where this person cannot list members. */
    suspend fun register(orgId: String): Map<String, Person> =
        runCatching { people.watchList(orgId).first().getOrThrow().associateBy { it.id } }.getOrDefault(emptyMap())
}

/**
 * Who signs the report, as the ministry's form has it (owner's 2026 report: all 11 committee members came in a random
 * order, "additional member" first): the holder of each position held by one person, in the organisation's order of
 * positions (president first, as set up); positions shared by several (additional members) sign only by hand. Never
 * an email for a name: a holder not in the members register is left for the committee to write in.
 */
object ReportSigners {
    /** The key a position is ticked off by in "Choose what goes in" (the ministry's form has four: president, vice, secretary, treasurer). */
    fun key(positionId: String) = "s:$positionId"

    fun of(h: OfficeHolders?, positionOrder: List<String>, leftOut: Set<String> = emptySet()): List<OfficeHolder> {
        val now = h?.now.orEmpty().filter { !it.name.contains('@') }
        val shared = now.groupBy { it.positionId }.filterValues { it.size > 1 }.keys
        return now.filter { it.positionId !in shared && key(it.positionId) !in leftOut }
            .sortedBy { positionOrder.indexOf(it.positionId).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    }
}

/** One seat in a committee as the report says it: the position ("" none) and who holds it. */
data class CommitteeSeat(val position: String, val name: String)

/** A change during the year: someone who stopped holding a position ([until]), and who took it over ([by], [from]). */
data class CommitteeChange(val position: String, val name: String, val until: String, val by: String = "", val from: String = "")

/** A committee as the report says it: its seats in the organisation's order, and the changes during the year. */
data class CommitteeBlock(val id: String, val name: String, val seats: List<CommitteeSeat>, val changes: List<CommitteeChange>)

/**
 * What the committee section says (owner, 2026-11-03; as trustees' reports list the governing body, each person
 * with their office, and the dates of those who served part of the year): [blocks], one per committee; [others],
 * office holders in no committee (only when the section is about every committee); [notLinked], positions held by
 * someone not in the members register (never shown by email: said before filling, to be put right); [shared],
 * positions that usually chair meetings yet are held by several people.
 */
data class CommitteeYear(val blocks: List<CommitteeBlock>, val others: List<CommitteeSeat>, val notLinked: List<String>, val shared: List<String>)

object CommitteeYears {
    /**
     * [language]: the report's (names said in it when given, owner 2026-12-29); [people]: the members register by id,
     * where it can be read, for members' names in that language.
     */
    fun of(year: String, groups: List<Group>, holders: OfficeHolders?, positions: List<Position>, about: String,
           language: String = "", people: Map<String, Person> = emptyMap()): CommitteeYear {
        val h = holders ?: OfficeHolders()
        fun pos(id: String, written: String) = positions.firstOrNull { it.id == id }?.nameIn(language) ?: written
        fun who(memberId: String?, written: String) = memberId?.let { people[it] }?.nameIn(language) ?: written
        val rank = positions.mapIndexed { i, p -> p.id to i }.toMap()
        fun known(name: String) = !name.contains('@')
        fun inYear(date: String) = date.startsWith(year)
        val open = groups.filter { !it.closed || it.past.any { p -> inYear(p.to) } }.sortedBy { it.name.lowercase() }
        val chosen = if (about.isEmpty()) open else open.filter { it.id == about }
        val blocks = chosen.map { g ->
            fun groupPosition(id: String?) = g.positions.firstOrNull { it.id == id }
            // Seats held through organisation positions first, in the organisation's order; then those added by hand.
            val bySeat = g.byPosition(h.now).filter { known(it.name) }.sortedWith(compareBy<OfficeHolder> { rank[it.positionId] ?: Int.MAX_VALUE }.thenBy { it.name.lowercase() })
                .map { CommitteeSeat(pos(it.positionId, it.position), who(it.memberId, it.name)) }
            val byHand = g.people.sortedWith(compareBy<GroupPerson> { p -> g.positions.indexOfFirst { it.id == p.position }.let { if (it < 0) Int.MAX_VALUE else it } }
                .thenBy { it.name.lowercase() })
                .map { CommitteeSeat(groupPosition(it.position)?.nameIn(language).orEmpty(), who(it.memberId, it.name)) }
            // Who stopped holding a seat in the year, and who took that seat over.
            val leftSeats = h.past.filter { it.positionId in g.orgPositions && inYear(it.to) && known(it.name) }.map { p ->
                val next = h.now.firstOrNull { it.positionId == p.positionId && it.since >= p.to && known(it.name) }
                CommitteeChange(pos(p.positionId, p.position), who(p.memberId, p.name), p.to, next?.let { who(it.memberId, it.name) }.orEmpty(), next?.since.orEmpty())
            }
            val leftByHand = g.past.filter { inYear(it.to) }.map { p ->
                val position = groupPosition(p.position)?.nameIn(language) ?: p.position
                val next = g.people.firstOrNull { it.position == p.position && p.position.isNotEmpty() && it.since >= p.to }
                CommitteeChange(position, who(p.memberId, p.name), p.to, next?.let { who(it.memberId, it.name) }.orEmpty(), next?.since.orEmpty())
            }
            CommitteeBlock(g.id, g.nameIn(language), bySeat + byHand, (leftSeats + leftByHand).sortedBy { it.until })
        }
        val inCommittees = open.flatMap { it.orgPositions }.toSet()
        val others = if (about.isNotEmpty()) emptyList() else h.now.filter { it.positionId !in inCommittees && known(it.name) }
            .sortedWith(compareBy<OfficeHolder> { rank[it.positionId] ?: Int.MAX_VALUE }.thenBy { it.name.lowercase() })
            .map { CommitteeSeat(pos(it.positionId, it.position), who(it.memberId, it.name)) }
        val relevant = h.now.filter { about.isEmpty() || it.positionId in chosen.flatMap { g -> g.orgPositions } }
        val notLinked = relevant.filter { !known(it.name) }.map { it.position }.distinct()
        val chairs = positions.filter { it.chairsMeetings }.map { it.id }.toSet()
        val shared = relevant.filter { it.positionId in chairs }.groupBy { it.positionId }.filterValues { it.size > 1 }.values.map { it.first().position }
        return CommitteeYear(blocks, others, notLinked, shared)
    }
}

/**
 * Someone working on a section of the annual report now (owner, 2026-11-15: "it can show this person is editing"):
 * said when they open the section's words or its sorting, again every minute while it stays open, and taken away
 * when they leave. [at]: when last said, in milliseconds; one not said for [FRESH] is taken as gone (a phone that
 * closed without leaving).
 */
data class ReportPresence(val email: String, val name: String, val section: String, val doing: String, val at: Long) {
    fun fresh(now: Long): Boolean = now - at < FRESH

    companion object {
        const val WRITING = "writing"
        const val SORTING = "sorting"
        const val FRESH = 2 * 60 * 1000L
        const val EVERY = 60 * 1000L

        /** The others working on [section] now, apart from [me]. */
        fun others(all: List<ReportPresence>, section: String, me: String, now: Long): List<ReportPresence> =
            all.filter { it.section == section && it.email != me && it.fresh(now) }.sortedBy { it.name.lowercase() }
    }
}

/** Where a year's report stands: a draft, approved as it is, or changed since it was approved. */
sealed interface ReportStanding {
    data object Draft : ReportStanding
    data class Approved(val on: String) : ReportStanding
    data class Amended(val approvedOn: String, val changedOn: String) : ReportStanding

    companion object {
        /** [approvedOn]: the day of the meeting that passed it ("" not approved). Changed on a later day: amended. */
        fun of(report: AnnualReport, approvedOn: String): ReportStanding = when {
            approvedOn.isEmpty() -> Draft
            report.changedOn.isNotEmpty() && report.changedOn > approvedOn -> Amended(approvedOn, report.changedOn)
            else -> Approved(approvedOn)
        }
    }
}

/** One class in a year's report: its students, the days it was held that year, and attendance (null: not known). */
data class ClassYear(val name: String, val students: Int, val days: Int?, val attendance: Int?)

object ClassesInYear {
    /**
     * The classes that ran in [year]: held on a day of it, or running then by their dates. Attendance is those present
     * out of those counted each day (a student not yet in the class, or gone, is not counted), as a whole percent.
     * [sessions]: each class's days, null where they could not be read.
     */
    fun of(year: String, classes: List<SchoolClass>, sessions: Map<String, List<ClassSession>?>): List<ClassYear> =
        classes.mapNotNull { c ->
            val days = sessions[c.id]?.filter { it.date.startsWith(year) }
            val ran = (days?.isNotEmpty() == true) || ((c.startsOn.isEmpty() || c.startsOn <= "$year-12-31") &&
                (c.endsOn.isEmpty() || c.endsOn >= "$year-01-01") && (c.startsOn.isNotEmpty() || c.endsOn.isNotEmpty()))
            if (!ran) return@mapNotNull null
            val keys = c.students.map { it.key }.toSet()
            val counted = days?.sumOf { d -> keys.count { it !in d.away } } ?: 0
            val present = days?.sumOf { d -> d.present.count { it in keys } } ?: 0
            ClassYear(c.name, c.students.size, days?.size, if (days == null || counted == 0) null else (present * 100 + counted / 2) / counted)
        }.sortedBy { it.name.lowercase() }
}
