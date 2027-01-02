package mv.mns.ngo.data

import android.util.Log
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/*
 * "Clear test entries" (owner, 2026-10-27, 2026-11-03 and 2026-11-08): before an organisation starts real use, its
 * owner clears what was entered while trying the app, module by module and, inside a module, part by part (all
 * parts ticked by default). People with access, positions, groups and the set-ups stay; the accounts stay, and
 * their starts can be reset. The history is never cleared: one line in it says what was cleared and how much.
 * Once the owner says real use has started (settings/live, written once), the database refuses any clearing.
 *
 * A new module that keeps records adds its parts to [TestPiece] and [TestEntriesSource.refs], so nothing is missed.
 */

/** One module, in the order the page lists them. */
enum class TestPart(val id: String) {
    MEMBERS("members"),
    ACTIVITIES("activities"),
    MEETINGS("meetings"),
    /** The notice board and committees' notices (owner, 2026-12-06: added since, and missed). */
    NOTICES("notices"),
    NOTES("notes"),
    POLICIES("policies"),
    FINANCE("finance"),
    ANNUAL_REPORTS("reports"),
    CLASSES("classes"),
    /** Tasks given and their timelines (owner, 2026-12-19: every module that keeps records). */
    TASKS("tasks"),
    /** Fee payments (the fees themselves are a set-up, and stay). */
    FEES("fees"),
    /** The inventory's things and their movements (owner, 2026-12-28). */
    INVENTORY("inventory"),
    /** Quizzes with their answers (owner, 2026-12-28). */
    QUIZZES("quizzes"),
    /** Private chats and committees' chats (owner, 2026-12-28). */
    MESSAGES("messages"),
    /** Committees and teams: who served before, and whole groups made for testing (chosen one by one). */
    GROUPS("groups"),
    PAST_HOLDERS("pastHolders");

    val pieces: List<TestPiece> get() = TestPiece.entries.filter { it.part == this }

    companion object {
        fun of(id: String): TestPart? = entries.firstOrNull { it.id == id }
    }
}

/** One part of a module the owner can clear on its own (a module with one part is cleared whole). */
enum class TestPiece(val part: TestPart, val id: String) {
    /**
     * People: member records with their private parts, unique answers and links to app accounts; the people in every
     * group (the built-in Guests and Paid or paying too); everyone's answers to the questions about people, sensitive
     * ones included; and which records were joined into one.
     */
    MEMBER_RECORDS(TestPart.MEMBERS, "members.records"),
    MEMBER_CHANGES(TestPart.MEMBERS, "members.changes"),
    /** Letters, and their numbering starts again. */
    MEMBER_LETTERS(TestPart.MEMBERS, "members.letters"),
    /** Certificates, and their numbering starts again. */
    MEMBER_CERTIFICATES(TestPart.MEMBERS, "members.certificates"),
    /** Who was online and when (kept for People with access). */
    MEMBER_PRESENCE(TestPart.MEMBERS, "members.presence"),
    ACTIVITIES(TestPart.ACTIVITIES, "activities"),
    /** Every group's meetings with their votes and planned times, and what they shared with everyone. */
    MEETINGS_HELD(TestPart.MEETINGS, "meetings.meetings"),
    MEETING_NOTICES(TestPart.MEETINGS, "meetings.notices"),
    /** The organisation's notice board, with who read each and their responses. */
    NOTICE_BOARD(TestPart.NOTICES, "notices.board"),
    /** Every committee's and team's notices, with who saw each and their responses. */
    GROUP_NOTICES(TestPart.NOTICES, "notices.groups"),
    /** Every group's quiet posts (brought in too), with their changes and who saw them. */
    GROUP_NOTES(TestPart.NOTES, "notes.groups"),
    /** The organisation's policies and groups' rules, with their versions, drafts and confirmations. */
    POLICIES(TestPart.POLICIES, "policies"),
    /** Entries and their receipts. */
    FINANCE_ENTRIES(TestPart.FINANCE, "finance.entries"),
    FINANCE_REQUESTS(TestPart.FINANCE, "finance.requests"),
    FINANCE_BUDGETS(TestPart.FINANCE, "finance.budgets"),
    FINANCE_CONTACTS(TestPart.FINANCE, "finance.contacts"),
    /** Not removed: each account's starting balance and date are set back to empty (the accounts stay). */
    FINANCE_STARTS(TestPart.FINANCE, "finance.starts"),
    ANNUAL_REPORTS(TestPart.ANNUAL_REPORTS, "reports"),
    /**
     * Only the years chosen, each report with its published copy (owner, 2026-12-31: a test 2025 report goes, the real
     * 2026 one stays); none until chosen.
     */
    TEST_REPORTS(TestPart.ANNUAL_REPORTS, "reports.year"),
    /** Every class with its students, sessions, tests, days changed, excuses, lesson notes, answers and own views. */
    CLASSES(TestPart.CLASSES, "classes"),
    /**
     * Only the classes chosen, each with everything in it (owner, 2026-12-21: a class made for testing goes, the real
     * ones stay); none until chosen.
     */
    TEST_CLASSES(TestPart.CLASSES, "classes.whole"),
    /** The academic calendar, its draft, and the lots drawn for places. */
    CALENDAR(TestPart.CLASSES, "classes.calendar"),
    /** Every task with its timeline. */
    TASKS(TestPart.TASKS, "tasks"),
    /** Every fee payment (each one's Finance entry is cleared with Finance's entries). */
    FEE_PAYMENTS(TestPart.FEES, "fees.payments"),
    INVENTORY(TestPart.INVENTORY, "inventory"),
    QUIZZES(TestPart.QUIZZES, "quizzes"),
    MESSAGES(TestPart.MESSAGES, "messages"),
    /** Not removed: each group's "served before" list, all of it or the people chosen (see [TestChoices]). */
    GROUP_PAST(TestPart.GROUPS, "groups.past"),
    /** Whole groups made for testing, with all their work: only those chosen, never one with groups under it. */
    TEST_GROUPS(TestPart.GROUPS, "groups.whole"),
    /** Not removed: the office holders' record is rewritten without who held a position before. */
    PAST_HOLDERS(TestPart.PAST_HOLDERS, "pastHolders");

    companion object {
        fun of(id: String): TestPiece? = entries.firstOrNull { it.id == id }
    }
}

/** A group as clearing offers it: its name, who served in it before (as said), and whether groups sit under it. */
data class TestGroup(val id: String, val name: String, val past: List<String>, val hasGroupsUnder: Boolean)

/** A class as clearing offers it, for [TestPiece.TEST_CLASSES]. */
data class TestClass(val id: String, val name: String)

/**
 * What to clear inside a part (owner, 2026-12-06: finer clearing): for [TestPiece.GROUP_PAST], by group id the
 * served-before people to take off (their places in the list; a group not named: none of them); for
 * [TestPiece.TEST_GROUPS], the groups to remove.
 */
data class TestChoices(val pastOf: Map<String, Set<Int>> = emptyMap(), val wholeGroups: Set<String> = emptySet(),
                       val wholeClasses: Set<String> = emptySet(), val reportYears: Set<String> = emptySet())

/** How much each part holds (accounts with a start, for [TestPiece.FINANCE_STARTS]); [groups]: the groups, for choosing. */
data class TestCounts(val of: Map<TestPiece, Int>, val groups: List<TestGroup> = emptyList(), val classes: List<TestClass> = emptyList(),
                      /** The years with a report, written or published, for [TestPiece.TEST_REPORTS]. */
                      val reportYears: List<String> = emptyList()) {
    fun of(piece: TestPiece): Int = of[piece] ?: 0
    fun of(part: TestPart): Int = part.pieces.sumOf { of(it) }
    /** Everything [pieces] would remove or reset, for "This removes 45 entries for good". */
    fun total(pieces: Set<TestPiece>): Int = pieces.sumOf { of(it) }
}

class TestEntriesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun org(orgId: String) = "organizations/$orgId"
    private fun liveDoc(orgId: String) = db.document("${org(orgId)}/settings/live")
    private fun financeDoc(orgId: String) = db.document("${org(orgId)}/settings/finance")
    private fun holdersDoc(orgId: String) = db.document("${org(orgId)}/settings/officeHolders")

    private fun wipeDoc(orgId: String) = db.document("${org(orgId)}/settings/wipe")

    /**
     * A copy of every record that can be deleted, and the groups and settings, as one JSON text (owner, 2026-12-06:
     * saved before anything is deleted after real use), each record with its path, so it can be read or brought back.
     */
    suspend fun copyOfEverything(orgId: String): String {
        val all = org.json.JSONObject()
        val refs = (TestPiece.entries.flatMap { piece -> runCatching { refs(orgId, piece) }.getOrDefault(emptyList()) } +
            ids("${org(orgId)}/groups") + ids("${org(orgId)}/settings")).distinctBy { it.path }
        refs.forEach { ref ->
            val d = runCatching { ref.get(Source.SERVER).await() }.getOrNull()
            if (d != null && d.exists()) all.put(ref.path, toJson(d.data.orEmpty()))
        }
        return org.json.JSONObject().put("organisation", orgId).put("savedAt", java.util.Date().toString()).put("records", all).toString(1)
    }

    private fun toJson(value: Any?): Any = when (value) {
        null -> org.json.JSONObject.NULL
        is Map<*, *> -> org.json.JSONObject().also { o -> value.forEach { (k, v) -> o.put(k.toString(), toJson(v)) } }
        is List<*> -> org.json.JSONArray().also { a -> value.forEach { a.put(toJson(it)) } }
        is com.google.firebase.Timestamp -> value.toDate().toInstant().toString()
        is com.google.firebase.firestore.Blob -> android.util.Base64.encodeToString(value.toBytes(), android.util.Base64.NO_WRAP)
        is DocumentReference -> value.path
        is Number, is Boolean, is String -> value
        else -> value.toString()
    }

    /**
     * After real use, deleting is opened by the owner for 25 minutes (the database allows half an hour at most), once a
     * copy of everything was saved and the organisation's name typed; [closeDeleting] ends it at once.
     */
    suspend fun openDeleting(orgId: String, actor: Actor): ActionResult = try {
        wipeDoc(orgId).set(mapOf("until" to com.google.firebase.Timestamp(java.util.Date(System.currentTimeMillis() + 25 * 60_000L)), "saved" to true,
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (e: Exception) {
        ActionResult.Problem(messageForDatabaseError(e))
    }

    fun closeDeleting(orgId: String) { wipeDoc(orgId).delete() }

    /** When real use started ("2026-11-03"), live; null while the organisation is still trying the app. */
    fun watchLive(orgId: String): Flow<Result<String?>> = liveDoc(orgId).watch { d -> if (d.exists()) d.getString("since").orEmpty() else null }

    /**
     * Every group of people: the organisation's own and the built-in ones (Guests, Paid or paying), which are not in
     * settings/roles unless renamed, so they are added here or their people would stay behind (owner, 2026-12-01).
     */
    private suspend fun roleIds(orgId: String): List<String> =
        (RolesSource.readRoles(db.document("${org(orgId)}/settings/roles").get(Source.SERVER).await()).map { it.id } +
            BuiltInGroups.GUESTS + BuiltInGroups.PAYEES).distinct()

    /**
     * Whether the organisation has [feature]: the database refuses even to look at a feature's records without it,
     * so a part of a feature not given (classes, most often) is counted as empty and left alone.
     */
    private suspend fun has(orgId: String, feature: Feature): Boolean =
        feature.id in Feature.given((db.document(org(orgId)).get(Source.SERVER).await().get("features") as? List<*>)?.filterIsInstance<String>())

    private suspend fun ids(path: String): List<DocumentReference> = db.collection(path).get(Source.SERVER).await().documents.map { it.reference }

    /** Every document a part removes (read from the server, so nothing is missed by a cache). */
    private suspend fun refs(orgId: String, piece: TestPiece): List<DocumentReference> {
        val o = org(orgId)
        return when (piece) {
            TestPiece.MEMBER_RECORDS -> {
                val people = ids("$o/people")
                val details = ids("$o/personDetails")
                people.flatMap { ids("${it.path}/private") } + people + ids("$o/unique") + ids("$o/selfLinks") + ids("$o/personLinks") +
                    roleIds(orgId).flatMap { ids("$o/roleMembers/$it/people") } +
                    details.flatMap { ids("${it.path}/sensitive") } + details + ids("$o/joinedPeople") + ids("$o/applications") +
                    // What members added about themselves on My profile goes with the records.
                    ids("$o/skills") + ids("$o/skillNames") + ids("$o/photos")
            }
            TestPiece.MEMBER_CHANGES -> ids("$o/changeRequests")
            TestPiece.MEMBER_LETTERS -> ids("$o/letters")
            TestPiece.MEMBER_CERTIFICATES -> ids("$o/certificates") + ids("$o/certificateChecks")
            TestPiece.MEMBER_PRESENCE -> ids("$o/presence")
            TestPiece.NOTICE_BOARD -> if (!has(orgId, Feature.Notices)) emptyList() else noticesIn("$o/notices")
            TestPiece.GROUP_NOTICES -> if (!has(orgId, Feature.Notices)) emptyList() else ids("$o/groups").flatMap { g -> noticesIn("${g.path}/board") }
            TestPiece.GROUP_NOTES -> if (!has(orgId, Feature.Notes)) emptyList()
                else ids("$o/groups").flatMap { g -> ids("${g.path}/notes").flatMap { n -> ids("${n.path}/changes") + ids("${n.path}/reads") + n } }
            TestPiece.POLICIES -> if (!has(orgId, Feature.Policies)) emptyList() else ids("$o/policies").flatMap { p ->
                // Comments are kept only on the organisation's own policies (a group's rules have none).
                listOf("draft", "versions", "acks", "comments").flatMap { ids("${p.path}/$it") } + p
            } + ids("$o/groups").flatMap { g -> ids("${g.path}/rules") }.flatMap { p ->
                listOf("draft", "versions", "acks").flatMap { ids("${p.path}/$it") } + p
            } + ids("$o/policyComments") + ids("$o/groups").flatMap { g -> ids("${g.path}/policyComments") }
            TestPiece.CALENDAR -> if (!has(orgId, Feature.Classes)) emptyList() else ids("$o/calendar") + ids("$o/calendarDraft") + ids("$o/classDraws")
            TestPiece.ACTIVITIES -> ids("$o/activities") + ids("$o/activityRequests")
            TestPiece.TASKS -> if (!has(orgId, Feature.Tasks)) emptyList() else ids("$o/tasks").flatMap { t -> ids("${t.path}/log") + t }
            TestPiece.FEE_PAYMENTS -> if (!has(orgId, Feature.Fees)) emptyList() else ids("$o/feePayments")
            TestPiece.INVENTORY -> if (!has(orgId, Feature.Inventory)) emptyList() else ids("$o/inventoryMoves") + ids("$o/inventory")
            TestPiece.QUIZZES -> if (!has(orgId, Feature.Quizzes)) emptyList() else ids("$o/quizzes").flatMap { q ->
                // Each answer with its details, the right answers, and each question's words.
                ids("${q.path}/answers").flatMap { a -> ids("${a.path}/private") + a } + ids("${q.path}/private") + ids("${q.path}/asks") + q }
            TestPiece.MESSAGES -> if (!has(orgId, Feature.Messages)) emptyList() else
                ids("$o/conversations").flatMap { c -> ids("${c.path}/messages") + c } + ids("$o/groups").flatMap { g -> ids("${g.path}/chat") }
            TestPiece.MEETINGS_HELD -> ids("$o/groups").flatMap { g ->
                val meetings = ids("${g.path}/meetings")
                ids("${g.path}/joint") + meetings.flatMap { meetingParts(it) } + meetings + ids("${g.path}/busy")
            } + ids("$o/sharedMeetings") + ids("$o/meetingInvites")
            TestPiece.MEETING_NOTICES -> ids("$o/groups").flatMap { g -> ids("${g.path}/notices") }
            // Papers (bills, slips, quotations) with their pieces, then receipts and entries.
            TestPiece.FINANCE_ENTRIES -> ids("$o/documents").flatMap { ids("${it.path}/pieces") + it } + ids("$o/receipts") + ids("$o/finance") +
                // Summaries published from test money go with it.
                ids("$o/financeSummaries")
            TestPiece.FINANCE_REQUESTS -> ids("$o/requests")
            TestPiece.FINANCE_BUDGETS -> ids("$o/budgets")
            TestPiece.FINANCE_CONTACTS -> ids("$o/contacts")
            // Who was working on each report goes with it.
            TestPiece.ANNUAL_REPORTS -> ids("$o/annualReports").flatMap { ids("${it.path}/presence") + it } + ids("$o/publishedReports")
            TestPiece.CLASSES -> if (!has(orgId, Feature.Classes)) emptyList() else ids("$o/classes").flatMap { wholeClass(it) }
            // Rewritten, or chosen one by one (see [clear]).
            TestPiece.FINANCE_STARTS, TestPiece.PAST_HOLDERS, TestPiece.GROUP_PAST, TestPiece.TEST_GROUPS, TestPiece.TEST_CLASSES,
            TestPiece.TEST_REPORTS -> emptyList()
        }
    }

    /** Notices kept at [path] with everything under each: who read it, responses with their tallies and files, counts. */
    private suspend fun noticesIn(path: String): List<DocumentReference> = ids(path).flatMap { n ->
        val responses = ids("${n.path}/responses")
        ids("${n.path}/reads") + ids("${n.path}/changes") + responses.flatMap { r ->
            ids("${r.path}/tally") + ids("${r.path}/handling") + ids("${r.path}/files").flatMap { f -> ids("${f.path}/pieces") + f } + r
        } + ids("${n.path}/count") + n
    }

    /** Everything under a meeting: who voted, the ballots and their counts,. */
    private suspend fun meetingParts(m: DocumentReference): List<DocumentReference> =
        ids("${m.path}/voters") + ids("${m.path}/ballots") + ids("${m.path}/tally") + ids("${m.path}/ballotCount")

    /** A joint meeting's pointers in the committees taking part (groups/<other>/joint/<meeting>). */
    private suspend fun jointPointers(g: DocumentReference, m: DocumentReference): List<DocumentReference> {
        val with = (m.get(Source.SERVER).await().get("jointWith") as? List<*>).orEmpty().filterIsInstance<String>()
        return with.map { other -> db.document("${g.parent.path}/$other/joint/${m.id}") }
    }

    /** A whole class with everything in it. */
    private suspend fun wholeClass(c: DocumentReference): List<DocumentReference> =
        listOf("roster", "sessions", "tests", "changes", "excuses", "lessons", "answers", "mine").flatMap { ids("${c.path}/$it") } + c

    /** A whole group with all its work, for [TestPiece.TEST_GROUPS]. */
    private suspend fun wholeGroup(g: DocumentReference): List<DocumentReference> {
        val meetings = ids("${g.path}/meetings")
        val rules = ids("${g.path}/rules")
        // Its joint meetings' pointers in the other committees go with them (reviewer, 2026-12-27: a whole test committee
        // removed with nothing left behind), as do the pointers it holds to others' meetings.
        val pointers = meetings.flatMap { m -> jointPointers(g, m) } + ids("${g.path}/joint")
        return pointers + meetings.flatMap { meetingParts(it) + it } + ids("${g.path}/busy") +
            ids("${g.path}/notices") + noticesIn("${g.path}/board") +
            rules.flatMap { p -> listOf("draft", "versions", "acks").flatMap { ids("${p.path}/$it") } + p } + ids("${g.path}/removedRules") +
            ids("${g.path}/policyComments") +
            ids("${g.path}/notes").flatMap { n -> ids("${n.path}/changes") + ids("${n.path}/reads") + n } + g
    }

    private suspend fun unlinkContacts(orgId: String, stamp: Map<String, Any>) {
        val linked = db.collection("${org(orgId)}/contacts").whereNotEqualTo("person", "").get(Source.SERVER).await().documents
        linked.chunked(BATCH).forEach { chunk -> db.batch().apply { chunk.forEach { update(it.reference, mapOf("person" to "") + stamp) } }.commit().await() }
    }

    private suspend fun unlinkGuests(orgId: String, stamp: Map<String, Any>) {
        val withPeople = db.collection("${org(orgId)}/activities").get(Source.SERVER).await().documents
            .filter { (it.get("peopleIds") as? List<*>).orEmpty().isNotEmpty() }
        withPeople.chunked(BATCH).forEach { chunk ->
            db.batch().apply {
                chunk.forEach { d ->
                    val names = (d.get("people") as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.get("name") as? String }
                    val guests = (d.get("guests") as? List<*>).orEmpty().filterIsInstance<String>()
                    update(d.reference, mapOf("guests" to TestLinks.guestsAgain(guests, names), "people" to emptyList<Any>(),
                        "peopleIds" to emptyList<String>()) + stamp)
                }
            }.commit().await()
        }
    }

    /** How much each part holds now, for the page (the owner sees the numbers before choosing). */
    suspend fun counts(orgId: String): Result<TestCounts> = runCatching {
        val o = org(orgId)
        suspend fun size(path: String) = db.collection(path).get(Source.SERVER).await().size()
        val groups = ids("$o/groups")
        val accounts = FinanceSource.readSettings(financeDoc(orgId).get(Source.SERVER).await()).accounts
        val notices = has(orgId, Feature.Notices); val notes = has(orgId, Feature.Notes); val policies = has(orgId, Feature.Policies)
        val classes = has(orgId, Feature.Classes)
        val groupDocs = db.collection("$o/groups").get(Source.SERVER).await().documents
        val testGroups = groupDocs.map { d ->
            val past = (d.get("past") as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.map { p ->
                listOfNotNull(p["name"] as? String, (p["position"] as? String)?.ifBlank { null },
                    listOf(p["from"] as? String, p["to"] as? String).filter { !it.isNullOrBlank() }.joinToString(" to ").ifBlank { null }).joinToString(", ")
            }
            TestGroup(d.id, d.getString("name").orEmpty(), past, groupDocs.any { it.getString("parent") == d.id })
        }.sortedBy { it.name.lowercase() }
        val classList = if (classes) db.collection("$o/classes").get(Source.SERVER).await().documents
            .map { TestClass(it.id, it.getString("name").orEmpty()) }.sortedBy { it.name.lowercase() } else emptyList()
        val reportYears = (db.collection("$o/annualReports").get(Source.SERVER).await().documents.map { it.id } +
            db.collection("$o/publishedReports").get(Source.SERVER).await().documents.map { it.id }).distinct().sortedDescending()
        TestCounts(groups = testGroups, classes = classList, reportYears = reportYears, of = mapOf(
            TestPiece.TEST_CLASSES to classList.size,
            TestPiece.TEST_REPORTS to reportYears.size,
            TestPiece.MEMBER_PRESENCE to size("$o/presence"),
            TestPiece.NOTICE_BOARD to if (notices) size("$o/notices") else 0,
            TestPiece.GROUP_NOTICES to if (notices) groups.sumOf { size("${it.path}/board") } else 0,
            TestPiece.GROUP_NOTES to if (notes) groups.sumOf { size("${it.path}/notes") } else 0,
            TestPiece.POLICIES to if (policies) size("$o/policies") + groups.sumOf { size("${it.path}/rules") } else 0,
            TestPiece.CALENDAR to if (classes) size("$o/calendar") + size("$o/calendarDraft") else 0,
            TestPiece.GROUP_PAST to testGroups.sumOf { it.past.size },
            TestPiece.TEST_GROUPS to testGroups.count { !it.hasGroupsUnder },
            TestPiece.MEMBER_RECORDS to size("$o/people") + roleIds(orgId).sumOf { size("$o/roleMembers/$it/people") },
            TestPiece.MEMBER_CHANGES to size("$o/changeRequests"),
            TestPiece.MEMBER_LETTERS to size("$o/letters"),
            TestPiece.MEMBER_CERTIFICATES to size("$o/certificates"),
            TestPiece.ACTIVITIES to size("$o/activities") + size("$o/activityRequests"),
            TestPiece.TASKS to if (has(orgId, Feature.Tasks)) size("$o/tasks") else 0,
            TestPiece.FEE_PAYMENTS to if (has(orgId, Feature.Fees)) size("$o/feePayments") else 0,
            TestPiece.INVENTORY to if (has(orgId, Feature.Inventory)) size("$o/inventory") + size("$o/inventoryMoves") else 0,
            TestPiece.QUIZZES to if (has(orgId, Feature.Quizzes)) size("$o/quizzes") else 0,
            TestPiece.MESSAGES to if (has(orgId, Feature.Messages)) size("$o/conversations") else 0,
            TestPiece.MEETINGS_HELD to groups.sumOf { size("${it.path}/meetings") },
            TestPiece.MEETING_NOTICES to groups.sumOf { size("${it.path}/notices") },
            TestPiece.FINANCE_ENTRIES to size("$o/finance"),
            TestPiece.FINANCE_REQUESTS to size("$o/requests"),
            TestPiece.FINANCE_BUDGETS to size("$o/budgets"),
            TestPiece.FINANCE_CONTACTS to size("$o/contacts"),
            TestPiece.FINANCE_STARTS to accounts.count { it.opening != 0L || it.openingDate.isNotEmpty() },
            TestPiece.ANNUAL_REPORTS to size("$o/annualReports"),
            TestPiece.CLASSES to if (has(orgId, Feature.Classes)) size("$o/classes") else 0,
            TestPiece.PAST_HOLDERS to OfficeHoldersSource.read(holdersDoc(orgId).get(Source.SERVER).await().data.orEmpty()).past.size))
    }

    /**
     * Clears [pieces] for good (part by part, in small batches, so a part that cannot be cleared is named and the
     * others are not held up), writes one history line ("Test entries cleared: finance entries 140, budgets 4"),
     * and, when [startRealUse], says real use has started from [today] (clearing is then refused for good).
     */
    suspend fun clear(orgId: String, pieces: Set<TestPiece>, counts: TestCounts, startRealUse: Boolean, today: String, actor: Actor,
                      choices: TestChoices = TestChoices()): Cleared {
        val stamp = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        val done = mutableSetOf<TestPiece>()
        val order = TestPiece.entries.filter { it in pieces }
        // Everything to remove is read first (reviewer, 2026-12-22): a part that can't be read stops the clearing before
        // anything at all is removed, so nothing is left half done by a refused read.
        val toRemove = mutableMapOf<TestPiece, List<DocumentReference>>()
        for (piece in order) {
            try {
                toRemove[piece] = refs(orgId, piece) + when (piece) {
                    // Only the groups chosen, and never one with groups under it (they would be left with no group above).
                    TestPiece.TEST_GROUPS -> counts.groups.filter { it.id in choices.wholeGroups && !it.hasGroupsUnder }
                        .flatMap { g -> wholeGroup(db.document("${org(orgId)}/groups/${g.id}")) }
                    // Only the classes chosen, each with everything in it (all of them go with "Classes" itself).
                    TestPiece.TEST_CLASSES -> if (TestPiece.CLASSES in pieces) emptyList()
                        else counts.classes.filter { it.id in choices.wholeClasses }.flatMap { c -> wholeClass(db.document("${org(orgId)}/classes/${c.id}")) }
                    // Only the years chosen (every report goes with "Annual reports" itself): the report, who was working
                    // on it, and its published copy.
                    TestPiece.TEST_REPORTS -> if (TestPiece.ANNUAL_REPORTS in pieces) emptyList()
                        else counts.reportYears.filter { it in choices.reportYears }.flatMap { y ->
                            val report = db.document("${org(orgId)}/annualReports/$y")
                            ids("${report.path}/presence") + report + db.document("${org(orgId)}/publishedReports/$y")
                        }
                    else -> emptyList()
                }
            } catch (error: Exception) {
                Log.w("TestEntries", "Reading ${piece.id} failed", error)
                return Cleared(emptySet(), piece, messageForDatabaseError(error))
            }
        }
        for (piece in order) {
            try {
                toRemove[piece].orEmpty().chunked(BATCH).forEach { chunk -> db.batch().apply { chunk.forEach { delete(it) } }.commit().await() }
                when (piece) {
                    // Who served before: all of it, or the people chosen, in each group; the group and its work stay.
                    TestPiece.GROUP_PAST -> counts.groups.filter { it.past.isNotEmpty() && it.id !in choices.wholeGroups }.forEach { g ->
                        val ref = db.document("${org(orgId)}/groups/${g.id}")
                        val past = (ref.get(Source.SERVER).await().get("past") as? List<*>).orEmpty()
                        // Only the people chosen (none unless chosen).
                        val drop = choices.pastOf[g.id].orEmpty()
                        if (drop.isNotEmpty()) ref.update(mapOf("past" to past.filterIndexed { i, _ -> i !in drop }) + stamp).await()
                    }
                    TestPiece.MEMBER_LETTERS -> db.document("${org(orgId)}/settings/letterCounter").delete().await()
                    TestPiece.MEMBER_CERTIFICATES -> db.document("${org(orgId)}/settings/certificateCounter").delete().await()
                    // People cleared but money or activities kept: nothing points at someone no longer there. A
                    // contact is a plain contact again (to sort again); an activity's guests are typed names again.
                    TestPiece.MEMBER_RECORDS -> {
                        if (TestPiece.FINANCE_CONTACTS !in pieces && has(orgId, Feature.Finance)) unlinkContacts(orgId, stamp)
                        if (TestPiece.ACTIVITIES !in pieces && has(orgId, Feature.Activities)) unlinkGuests(orgId, stamp)
                    }
                    TestPiece.FINANCE_STARTS -> {
                        val s = FinanceSource.readSettings(financeDoc(orgId).get(Source.SERVER).await())
                        financeDoc(orgId).set(FinanceSource.writeSettings(s.copy(accounts = s.accounts.map { it.copy(opening = 0, openingDate = "") })) + stamp).await()
                    }
                    TestPiece.PAST_HOLDERS -> {
                        val holders = OfficeHoldersSource.read(holdersDoc(orgId).get(Source.SERVER).await().data.orEmpty())
                        holdersDoc(orgId).set(OfficeHoldersSource.write(holders.copy(past = emptyList())) + stamp).await()
                    }
                    else -> Unit
                }
                done += piece
            } catch (error: Exception) {
                Log.w("TestEntries", "Clearing ${piece.id} failed", error)
                record(orgId, done, counts, false, today, actor)
                return Cleared(done, piece, messageForDatabaseError(error))
            }
        }
        return try {
            record(orgId, done, counts, startRealUse, today, actor)
            Cleared(done, null, null)
        } catch (error: Exception) {
            Cleared(done, null, messageForDatabaseError(error))
        }
    }

    /**
     * The one history line for what was cleared ("finance.budgets:4"; a module cleared whole is named once,
     * "members:12"), and real use started when asked. Nothing cleared and no start: nothing written.
     */
    private suspend fun record(orgId: String, done: Set<TestPiece>, counts: TestCounts, startRealUse: Boolean, today: String, actor: Actor) {
        if (done.isEmpty() && !startRealUse) return
        val details = TestPart.entries.flatMap { part ->
            val cleared = part.pieces.filter { it in done }
            when {
                cleared.isEmpty() -> emptyList()
                cleared.size == part.pieces.size -> listOf("${part.id}:${counts.of(part)}")
                else -> cleared.map { "${it.id}:${counts.of(it)}" }
            }
        }
        db.batch().apply {
            set(db.collection("${org(orgId)}/auditLog").document(), historyEntry(actor, "member", "tests.cleared", counts.total(done).toString(),
                details + listOfNotNull("@live".takeIf { startRealUse })))
            if (startRealUse) set(liveDoc(orgId), mapOf("since" to today, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        }.commit().await()
    }

    private companion object {
        /** Deletes per batch: small, so the database's checks per request stay well within its limits. */
        const val BATCH = 100
    }
}

/** What clearing did: the parts [cleared]; the part it stopped at ([failedAt], null: none) and why ([reason], a message). */
data class Cleared(val cleared: Set<TestPiece>, val failedAt: TestPiece?, val reason: Int?)

/** What clearing people leaves in the records that named them (pure, so it is tested). */
object TestLinks {
    /** An activity's typed guests and the names of the people it had chosen, each name once. */
    fun guestsAgain(guests: List<String>, people: List<String>): List<String> =
        (guests + people).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    /**
     * What is kept but linked to what is chosen to go (reviewer, 2026-12-27: say what clearing leaves behind): each a
     * pair of what goes and what stays that may still name or point to it. Said before anything is removed.
     */
    enum class Link(val goes: TestPiece, val stays: TestPiece) {
        MEMBERS_IN_ACTIVITIES(TestPiece.MEMBER_RECORDS, TestPiece.ACTIVITIES),
        MEMBERS_IN_MEETINGS(TestPiece.MEMBER_RECORDS, TestPiece.MEETINGS_HELD),
        BUDGETS_IN_ENTRIES(TestPiece.FINANCE_BUDGETS, TestPiece.FINANCE_ENTRIES),
        CONTACTS_IN_ENTRIES(TestPiece.FINANCE_CONTACTS, TestPiece.FINANCE_ENTRIES),
        MEETINGS_IN_ACTIVITIES(TestPiece.MEETINGS_HELD, TestPiece.ACTIVITIES)
    }

    /** The links left behind by clearing [ticked]: what goes, while what may point to it stays. */
    fun leftBehind(ticked: Set<TestPiece>): List<Link> = Link.entries.filter { it.goes in ticked && it.stays !in ticked }
}
