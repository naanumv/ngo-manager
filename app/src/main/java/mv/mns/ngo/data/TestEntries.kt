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
    FINANCE("finance"),
    ANNUAL_REPORTS("reports"),
    CLASSES("classes"),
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
    ACTIVITIES(TestPart.ACTIVITIES, "activities"),
    /** Every group's meetings with their votes and planned times, and what they shared with everyone. */
    MEETINGS_HELD(TestPart.MEETINGS, "meetings.meetings"),
    MEETING_NOTICES(TestPart.MEETINGS, "meetings.notices"),
    /** Entries and their receipts. */
    FINANCE_ENTRIES(TestPart.FINANCE, "finance.entries"),
    FINANCE_REQUESTS(TestPart.FINANCE, "finance.requests"),
    FINANCE_BUDGETS(TestPart.FINANCE, "finance.budgets"),
    FINANCE_CONTACTS(TestPart.FINANCE, "finance.contacts"),
    /** Not removed: each account's starting balance and date are set back to empty (the accounts stay). */
    FINANCE_STARTS(TestPart.FINANCE, "finance.starts"),
    ANNUAL_REPORTS(TestPart.ANNUAL_REPORTS, "reports"),
    /** Every class with its students, sessions, tests and each student's own view. */
    CLASSES(TestPart.CLASSES, "classes"),
    /** Not removed: the office holders' record is rewritten without who held a position before. */
    PAST_HOLDERS(TestPart.PAST_HOLDERS, "pastHolders");

    companion object {
        fun of(id: String): TestPiece? = entries.firstOrNull { it.id == id }
    }
}

/** How much each part holds (accounts with a start, for [TestPiece.FINANCE_STARTS]). */
data class TestCounts(val of: Map<TestPiece, Int>) {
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
                people.flatMap { ids("${it.path}/private") } + people + ids("$o/unique") + ids("$o/selfLinks") +
                    roleIds(orgId).flatMap { ids("$o/roleMembers/$it/people") } +
                    details.flatMap { ids("${it.path}/sensitive") } + details + ids("$o/joinedPeople") + ids("$o/applications")
            }
            TestPiece.MEMBER_CHANGES -> ids("$o/changeRequests")
            TestPiece.MEMBER_LETTERS -> ids("$o/letters")
            TestPiece.ACTIVITIES -> ids("$o/activities")
            TestPiece.MEETINGS_HELD -> ids("$o/groups").flatMap { g ->
                val meetings = ids("${g.path}/meetings")
                meetings.flatMap { ids("${it.path}/voters") + ids("${it.path}/ballots") } + meetings + ids("${g.path}/busy")
            } + ids("$o/sharedMeetings")
            TestPiece.MEETING_NOTICES -> ids("$o/groups").flatMap { g -> ids("${g.path}/notices") }
            // Papers (bills, slips, quotations) with their pieces, then receipts and entries.
            TestPiece.FINANCE_ENTRIES -> ids("$o/documents").flatMap { ids("${it.path}/pieces") + it } + ids("$o/receipts") + ids("$o/finance")
            TestPiece.FINANCE_REQUESTS -> ids("$o/requests")
            TestPiece.FINANCE_BUDGETS -> ids("$o/budgets")
            TestPiece.FINANCE_CONTACTS -> ids("$o/contacts")
            // Who was working on each report goes with it.
            TestPiece.ANNUAL_REPORTS -> ids("$o/annualReports").flatMap { ids("${it.path}/presence") + it }
            TestPiece.CLASSES -> if (!has(orgId, Feature.Classes)) emptyList() else ids("$o/classes").flatMap { c ->
                listOf("roster", "sessions", "tests", "mine").flatMap { ids("${c.path}/$it") } + c
            }
            // Rewritten, not removed (see [clear]).
            TestPiece.FINANCE_STARTS, TestPiece.PAST_HOLDERS -> emptyList()
        }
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
        TestCounts(mapOf(
            TestPiece.MEMBER_RECORDS to size("$o/people") + roleIds(orgId).sumOf { size("$o/roleMembers/$it/people") },
            TestPiece.MEMBER_CHANGES to size("$o/changeRequests"),
            TestPiece.MEMBER_LETTERS to size("$o/letters"),
            TestPiece.ACTIVITIES to size("$o/activities"),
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
    suspend fun clear(orgId: String, pieces: Set<TestPiece>, counts: TestCounts, startRealUse: Boolean, today: String, actor: Actor): Cleared {
        val stamp = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        val done = mutableSetOf<TestPiece>()
        for (piece in TestPiece.entries.filter { it in pieces }) {
            try {
                refs(orgId, piece).chunked(BATCH).forEach { chunk -> db.batch().apply { chunk.forEach { delete(it) } }.commit().await() }
                when (piece) {
                    TestPiece.MEMBER_LETTERS -> db.document("${org(orgId)}/settings/letterCounter").delete().await()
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
}
