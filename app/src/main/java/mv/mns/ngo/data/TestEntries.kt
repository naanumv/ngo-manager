package mv.mns.ngo.data

import android.util.Log
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/*
 * "Clear test entries" (owner, 2026-10-27 and 2026-11-03): before an organisation starts real use, its owner clears
 * what was entered while trying the app, module by module, now and in future modules. People with access, positions,
 * groups and the set-ups stay. The history is never cleared: one line in it says what was cleared and how much.
 * Once the owner says real use has started (settings/live, written once), the database refuses any clearing.
 *
 * A new module that keeps records adds its part to [TestPart] and [TestEntriesSource.refs], so nothing is missed.
 */

/** One module's test entries, in the order the page lists them. */
enum class TestPart(val id: String) {
    /** The members register: records, private parts, unique answers, links to app accounts, suggested changes, letters. */
    MEMBERS("members"),
    ACTIVITIES("activities"),
    /** Every group's meetings and notices (with votes), and what they shared with everyone. */
    MEETINGS("meetings"),
    /** Entries and receipts, requests, budgets and contacts; the accounts and their set-up stay. */
    FINANCE("finance"),
    ANNUAL_REPORTS("reports"),
    /** Who held a position before ("served until" lines); who holds one now stays. */
    PAST_HOLDERS("pastHolders");

    companion object {
        fun of(id: String): TestPart? = entries.firstOrNull { it.id == id }
    }
}

/** How much each part holds: the main records (members, entries...) and, for finance, its other lists. */
data class TestCounts(val main: Map<TestPart, Int>, val financeRequests: Int = 0, val financeBudgets: Int = 0, val financeContacts: Int = 0) {
    fun of(part: TestPart): Int = main[part] ?: 0
    /** Everything [parts] would remove, for "This removes 45 entries for good". */
    fun total(parts: Set<TestPart>): Int = parts.sumOf { of(it) + if (it == TestPart.FINANCE) financeRequests + financeBudgets + financeContacts else 0 }
}

class TestEntriesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun org(orgId: String) = "organizations/$orgId"
    private fun liveDoc(orgId: String) = db.document("${org(orgId)}/settings/live")

    /** When real use started ("2026-11-03"), live; null while the organisation is still trying the app. */
    fun watchLive(orgId: String): Flow<Result<String?>> = liveDoc(orgId).watch { d -> if (d.exists()) d.getString("since").orEmpty() else null }

    private suspend fun ids(path: String): List<DocumentReference> = db.collection(path).get(Source.SERVER).await().documents.map { it.reference }

    /** Every document a part removes (read from the server, so nothing is missed by a cache). */
    private suspend fun refs(orgId: String, part: TestPart): List<DocumentReference> {
        val o = org(orgId)
        return when (part) {
            TestPart.MEMBERS -> {
                val people = ids("$o/people")
                people.flatMap { ids("${it.path}/private") } + people + ids("$o/unique") + ids("$o/selfLinks") +
                    ids("$o/changeRequests") + ids("$o/letters")
            }
            TestPart.ACTIVITIES -> ids("$o/activities")
            TestPart.MEETINGS -> ids("$o/groups").flatMap { g ->
                val meetings = ids("${g.path}/meetings")
                meetings.flatMap { ids("${it.path}/voters") + ids("${it.path}/ballots") } + meetings + ids("${g.path}/notices")
            } + ids("$o/sharedMeetings")
            TestPart.FINANCE -> ids("$o/receipts") + ids("$o/finance") + ids("$o/requests") + ids("$o/budgets") + ids("$o/contacts")
            TestPart.ANNUAL_REPORTS -> ids("$o/annualReports")
            // Not removed: the office holders' record is rewritten without its past (see [clear]).
            TestPart.PAST_HOLDERS -> emptyList()
        }
    }

    /** How much each part holds now, for the page (the owner sees the numbers before choosing). */
    suspend fun counts(orgId: String): Result<TestCounts> = runCatching {
        val o = org(orgId)
        fun size(path: String) = db.collection(path).get(Source.SERVER)
        val meetings = ids("$o/groups").sumOf { g -> size("${g.path}/meetings").await().size() + size("${g.path}/notices").await().size() }
        val past = OfficeHoldersSource.read(db.document("$o/settings/officeHolders").get(Source.SERVER).await().data.orEmpty()).past.size
        TestCounts(mapOf(
            TestPart.MEMBERS to size("$o/people").await().size(),
            TestPart.ACTIVITIES to size("$o/activities").await().size(),
            TestPart.MEETINGS to meetings,
            TestPart.FINANCE to size("$o/finance").await().size(),
            TestPart.ANNUAL_REPORTS to size("$o/annualReports").await().size(),
            TestPart.PAST_HOLDERS to past),
            financeRequests = size("$o/requests").await().size(),
            financeBudgets = size("$o/budgets").await().size(),
            financeContacts = size("$o/contacts").await().size())
    }

    /**
     * Removes [parts] for good, writes one history line ("Test entries cleared: members 12, activities 30"), and, when
     * [startRealUse], says real use has started from [today] (clearing is then refused for good).
     */
    suspend fun clear(orgId: String, parts: Set<TestPart>, counts: TestCounts, startRealUse: Boolean, today: String, actor: Actor): Cleared {
        val o = org(orgId)
        val done = mutableSetOf<TestPart>()
        // Part by part, in small batches, so a part that cannot be cleared is named and the others are not held up.
        for (part in TestPart.entries.filter { it in parts }) {
            try {
                refs(orgId, part).chunked(BATCH).forEach { chunk -> db.batch().apply { chunk.forEach { delete(it) } }.commit().await() }
                if (part == TestPart.MEMBERS) db.document("$o/settings/letterCounter").delete().await()
                if (part == TestPart.PAST_HOLDERS) {
                    val holders = OfficeHoldersSource.read(db.document("$o/settings/officeHolders").get(Source.SERVER).await().data.orEmpty())
                    db.document("$o/settings/officeHolders").set(OfficeHoldersSource.write(holders.copy(past = emptyList())) +
                        mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
                done += part
            } catch (error: Exception) {
                Log.w("TestEntries", "Clearing ${part.id} failed", error)
                record(o, done, counts, false, today, actor, orgId)
                return Cleared(done, part, messageForDatabaseError(error))
            }
        }
        return try {
            record(o, done, counts, startRealUse, today, actor, orgId)
            Cleared(done, null, null)
        } catch (error: Exception) {
            Cleared(done, null, messageForDatabaseError(error))
        }
    }

    /** The one history line for what was cleared, and real use started when asked. Nothing cleared and no start: nothing written. */
    private suspend fun record(o: String, done: Set<TestPart>, counts: TestCounts, startRealUse: Boolean, today: String, actor: Actor, orgId: String) {
        if (done.isEmpty() && !startRealUse) return
        db.batch().apply {
            set(db.collection("$o/auditLog").document(), historyEntry(actor, "member", "tests.cleared", counts.total(done).toString(),
                TestPart.entries.filter { it in done }.map { "${it.id}:${counts.of(it)}" } + listOfNotNull("@live".takeIf { startRealUse })))
            if (startRealUse) set(liveDoc(orgId), mapOf("since" to today, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        }.commit().await()
    }

    private companion object {
        /** Deletes per batch: small, so the database's checks per request stay well within its limits. */
        const val BATCH = 100
    }
}

/** What clearing did: the parts [cleared]; the part it stopped at ([failedAt], null: none) and why ([reason], a message). */
data class Cleared(val cleared: Set<TestPart>, val failedAt: TestPart?, val reason: Int?)
