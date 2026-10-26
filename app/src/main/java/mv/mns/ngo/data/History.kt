package mv.mns.ngo.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.flow.Flow
import java.util.Date

/** One entry of the activity history: who did what, when, and about whom. */
data class HistoryEntry(
    val at: Date?,
    val byEmail: String,
    /** "platform" for the platform's actions, otherwise someone in the organisation. */
    val role: String,
    val action: String,
    val about: String?,
    /**
     * What exactly changed: names of fields, or "@code" for things the app names itself
     * ("@name" the full name; form settings "@order", "@sort", "@import:on", "@name:off"...);
     * "+Field" a field added, "-Field" a field retired.
     */
    val details: List<String> = emptyList(),
    /** The entry's own id, so a live list keeps each entry in its place. */
    val id: String = ""
)

/** Reads the organisation's activity history (organizations/{org}/auditLog), newest first. */
class HistorySource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    /** The latest entries, live: something done while the history is open appears at the top. */
    fun watchRecent(orgId: String, limit: Long = 200): Flow<Result<List<HistoryEntry>>> = watch("organizations/$orgId/auditLog", limit)

    /** The platform's own history (platformLog): what platform admins did, across organisations. */
    fun watchPlatform(limit: Long = 200): Flow<Result<List<HistoryEntry>>> = watch("platformLog", limit)

    private fun watch(path: String, limit: Long): Flow<Result<List<HistoryEntry>>> = db.collection(path)
        .orderBy("at", Query.Direction.DESCENDING)
        .limit(limit)
        .watch { snapshot ->
            snapshot.documents.map {
                HistoryEntry(
                    at = it.getTimestamp("at")?.toDate(),
                    byEmail = it.getString("byEmail").orEmpty(),
                    role = it.getString("as").orEmpty(),
                    action = it.getString("action").orEmpty(),
                    about = it.getString("about"),
                    details = (it.get("details") as? List<*>).orEmpty().filterIsInstance<String>(),
                    id = it.id
                )
            }
    }
}
