package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await


/**
 * A year's annual report as published to members (owner, 2026-12-29): first the draft the executive committee passed,
 * for members to read before the general meeting, then the report the general meeting approved. A copy of the words as
 * they stood when published, so members never see the report while it is being written; publishing again replaces it.
 * Read by those given "Read published annual reports" (the general assembly, say) and by those who see reports.
 */
data class PublishedReport(
    val year: String,
    val stage: String,
    val title: String,
    /** The draft or amendment line under the title, as the report's files carry it ("" none). */
    val marker: String,
    /** Each section: its numbered heading and its words. */
    val parts: List<Pair<String, String>>,
    val publishedOn: String,
    val publishedBy: String,
    /**
     * Which time this year was published, counting up (reviewer, 2026-12-30: published drafts versioned): members and the
     * general meeting can say which version they read and approved; a change after publishing is a new version.
     */
    val version: Int = 1,
    /** When the authority's approval was marked and the report finished ("" not finished). */
    val finishedOn: String = ""
) {
    val approved: Boolean get() = stage == APPROVED || stage == FINISHED
    /** Approved by the authority (a ministry, a registrar): the report is final and no longer changed. */
    val finished: Boolean get() = stage == FINISHED

    companion object {
        const val DRAFT = "draft"
        const val APPROVED = "approved"
        /**
         * The last step (owner, 2026-12-30: after the general meeting, the ministry approves it; then it is done): the
         * report is kept as it is, read by all who may, changed by no one until those who make reports open it again.
         */
        const val FINISHED = "finished"
        /** The ministry's format has 12 sections; room to spare, as the database rules allow. */
        const val MOST_PARTS = 40
    }
}

class PublishedReportsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun all(orgId: String) = db.collection("organizations/$orgId/publishedReports")

    /** Every published year, newest first. */
    fun watchAll(orgId: String): Flow<Result<List<PublishedReport>>> = all(orgId).watch { s ->
        s.documents.map { read(it.id, it.data.orEmpty()) }.sortedByDescending { it.year }
    }

    suspend fun publish(orgId: String, r: PublishedReport, actor: Actor): ActionResult = try {
        all(orgId).document(r.year).set(write(r) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Taken back: members no longer see that year until it is published again. */
    suspend fun withdraw(orgId: String, year: String): ActionResult = try {
        all(orgId).document(year).delete().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(r: PublishedReport): Map<String, Any> = mapOf("year" to r.year, "stage" to r.stage, "title" to r.title, "marker" to r.marker,
            "parts" to r.parts.take(PublishedReport.MOST_PARTS).map { (h, w) -> mapOf("heading" to h, "words" to w) },
            "publishedOn" to r.publishedOn, "publishedBy" to r.publishedBy, "version" to r.version.toLong(), "finishedOn" to r.finishedOn)

        fun read(id: String, d: Map<String, Any?>) = PublishedReport(id,
            (d["stage"] as? String)?.takeIf { it == PublishedReport.APPROVED || it == PublishedReport.FINISHED } ?: PublishedReport.DRAFT,
            d["title"] as? String ?: "", d["marker"] as? String ?: "",
            (d["parts"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map { (it["heading"] as? String ?: "") to (it["words"] as? String ?: "") },
            d["publishedOn"] as? String ?: "", d["publishedBy"] as? String ?: "", ((d["version"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
            d["finishedOn"] as? String ?: "")
    }
}
