package mv.mns.ngo.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Date

/**
 * A published finance summary (owner, 2026-12-18, money levels): the totals of a year ([YEAR]) or of an event or budget
 * ([EVENT]), for those given "See finance summaries". Kept as numbers, never as words, so each reader reads it in their
 * own language; never entries, names of givers or payees, or receipts (the database rules take nothing else).
 */
data class FinanceSummary(
    val id: String,
    val kind: String,
    /** The year ("2025") or the event's name. */
    val title: String,
    val from: String,
    val to: String,
    /** One part per currency. */
    val parts: List<SummaryPart>,
    /** The name of whoever published it. */
    val publishedBy: String,
    val at: Date?,
    /** When it was last published, as the server keeps it: withdrawing names its history entry by it. */
    val changed: Timestamp? = null
) {
    companion object {
        const val YEAR = "year"
        const val EVENT = "event"

        fun yearId(year: String) = "year-$year"

        /** One summary per budget, or per name where the event has no budget (the same name in any case is one event). */
        fun eventId(budget: Budget?, purpose: String): String =
            if (budget != null) "event-b${budget.id}"
            else "event-n" + MessageDigest.getInstance("SHA-256").digest(purpose.trim().lowercase().toByteArray())
                .joinToString("") { "%02x".format(it) }.take(24)
    }
}

/**
 * The totals in one currency. A year has its start and end balances, money in and out by kind, and each event's totals;
 * an event has what it raised and spent, and the amount its budget passed ([passed], null without a budget).
 */
data class SummaryPart(
    val currency: String,
    val raised: Long,
    val spent: Long,
    val opening: Long? = null,
    val closing: Long? = null,
    val passed: Long? = null,
    val raisedByKind: List<Pair<String, Long>> = emptyList(),
    val spentByKind: List<Pair<String, Long>> = emptyList(),
    val events: List<SummaryEvent> = emptyList()
) {
    val surplus: Long get() = raised - spent
}

data class SummaryEvent(val name: String, val raised: Long, val spent: Long)

/** The totals of a year or an event, from the approved entries, as the full reports count them. */
object FinanceSummaries {
    /** Kinds and events beyond these are summed into the rest by the reports anyway; the rules take no more. */
    private const val MOST_KINDS = 60
    private const val MOST_EVENTS = 100

    fun ofYear(year: String, accounts: List<FinanceAccount>, entries: List<FinanceEntry>): List<SummaryPart> =
        accounts.groupBy { it.currency }.map { (currency, group) ->
            val ids = group.map { it.id }.toSet()
            val r = FinanceMath.yearReport(year, group, entries.filter { it.account in ids || it.toAccount in ids })
            SummaryPart(currency, r.income, r.spending, opening = r.opening, closing = r.closing,
                raisedByKind = r.incomeByKind.take(MOST_KINDS), spentByKind = r.spendingByKind.take(MOST_KINDS),
                events = r.events.take(MOST_EVENTS).map { (name, e) -> SummaryEvent(name, e.raised, e.spent) })
        }.take(5)

    fun ofEvent(entries: List<FinanceEntry>, budget: Budget?, purpose: String, currency: String): SummaryPart {
        val r = FinanceMath.eventReport(entries, budget, purpose)
        return SummaryPart(currency, r.raised, r.spent, passed = budget?.total)
    }
}

/** Reads, publishes and withdraws published summaries (organizations/{org}/financeSummaries). */
class FinanceSummariesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun summaries(orgId: String) = db.collection("organizations/$orgId/financeSummaries")

    /** Every published summary, years first (newest first), then events (latest first), live. */
    fun watch(orgId: String): Flow<Result<List<FinanceSummary>>> = summaries(orgId).watch { snapshot ->
        snapshot.documents.map { summaryOf(it) }
            .sortedWith(compareBy<FinanceSummary> { it.kind != FinanceSummary.YEAR }.thenByDescending { it.to }.thenBy { it.title })
    }

    /** Publishes (or publishes again, replacing) a summary, with its history entry in the same write. */
    suspend fun publish(orgId: String, id: String, kind: String, title: String, from: String, to: String, parts: List<SummaryPart>,
                        publishedBy: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        val history = db.collection("organizations/$orgId/auditLog").document()
        db.batch()
            .set(summaries(orgId).document(id), mapOf(
                "kind" to kind, "title" to title.take(120), "from" to from, "to" to to,
                "parts" to parts.map { stored(it, kind) }, "publishedBy" to publishedBy.take(120), "auditId" to history.id,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history, historyEntry(actor, "member", "finance.summary_published", title, listOf("@kind:$kind")) +
                ("records" to listOf("financeSummaries/$id")))
            .commit().await()
    }

    /** Withdraws a summary (members no longer see it), with its history entry named by when it was last published. */
    suspend fun withdraw(orgId: String, summary: FinanceSummary, actor: Actor): ActionResult = attempt(orgId, actor) {
        val ref = summaries(orgId).document(summary.id)
        val changed = ref.get(Source.SERVER).await().getTimestamp("updatedAt")
        db.batch()
            .delete(ref)
            .set(db.document("organizations/$orgId/auditLog/${removedId(summary.id, changed)}"),
                historyEntry(actor, "member", "finance.summary_withdrawn", summary.title, listOf("@kind:${summary.kind}")) +
                    ("records" to listOf("financeSummaries/${summary.id}")))
            .commit().await()
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> Unit): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    private fun stored(p: SummaryPart, kind: String): Map<String, Any> = buildMap {
        put("currency", p.currency)
        put("raised", p.raised)
        put("spent", p.spent)
        if (kind == FinanceSummary.YEAR) {
            put("opening", p.opening ?: 0L)
            put("closing", p.closing ?: 0L)
            put("raisedByKind", p.raisedByKind.map { (k, v) -> mapOf("kind" to k, "amount" to v) })
            put("spentByKind", p.spentByKind.map { (k, v) -> mapOf("kind" to k, "amount" to v) })
            put("events", p.events.map { mapOf("name" to it.name, "raised" to it.raised, "spent" to it.spent) })
        } else p.passed?.let { put("passed", it) }
    }

    private fun summaryOf(doc: DocumentSnapshot): FinanceSummary {
        fun amounts(v: Any?): List<Pair<String, Long>> = (v as? List<*>).orEmpty().mapNotNull { x ->
            val m = x as? Map<*, *> ?: return@mapNotNull null
            (m["kind"] as? String ?: "") to ((m["amount"] as? Number)?.toLong() ?: return@mapNotNull null)
        }
        val parts = (doc.get("parts") as? List<*>).orEmpty().mapNotNull { p ->
            val m = p as? Map<*, *> ?: return@mapNotNull null
            SummaryPart(
                currency = m["currency"] as? String ?: "",
                raised = (m["raised"] as? Number)?.toLong() ?: 0,
                spent = (m["spent"] as? Number)?.toLong() ?: 0,
                opening = (m["opening"] as? Number)?.toLong(),
                closing = (m["closing"] as? Number)?.toLong(),
                passed = (m["passed"] as? Number)?.toLong(),
                raisedByKind = amounts(m["raisedByKind"]),
                spentByKind = amounts(m["spentByKind"]),
                events = (m["events"] as? List<*>).orEmpty().mapNotNull { e ->
                    val x = e as? Map<*, *> ?: return@mapNotNull null
                    SummaryEvent(x["name"] as? String ?: "", (x["raised"] as? Number)?.toLong() ?: 0, (x["spent"] as? Number)?.toLong() ?: 0)
                }
            )
        }
        return FinanceSummary(doc.id, doc.getString("kind").orEmpty(), doc.getString("title").orEmpty(), doc.getString("from").orEmpty(),
            doc.getString("to").orEmpty(), parts, doc.getString("publishedBy").orEmpty(), doc.getTimestamp("updatedAt")?.toDate(),
            doc.getTimestamp("updatedAt"))
    }
}
