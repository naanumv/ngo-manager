package mv.mns.ngo.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/**
 * One thing the organisation did or took part in on a day: a meeting, workshop, visit... Recorded
 * with choices more than typing, so everyone can do it, and so reports can be made from it later.
 * [kind]: a ready-made kind ("@meeting"...) or one the organisation added. [involvement]: HELD,
 * ATTENDED or TOOK_PART. [members]: member ids from the register (with their names, so the list
 * reads without loading members). [series]: a name shared by related sessions (for example the
 * sessions validating one law), so a report can show them as one item.
 */
data class Activity(
    val id: String,
    val date: String,
    val kind: String,
    val involvement: String,
    val title: String = "",
    val partners: List<String> = emptyList(),
    val place: String = "",
    val members: List<ActivityMember> = emptyList(),
    val guests: List<String> = emptyList(),
    val series: String = "",
    val notes: String = ""
) {
    companion object {
        const val HELD = "held"
        const val ATTENDED = "attended"
        const val TOOK_PART = "took_part"
        val INVOLVEMENTS = listOf(HELD, ATTENDED, TOOK_PART)
    }
}

data class ActivityMember(val id: String, val name: String)

/** The organisation's own lists for activities (settings/activities): kinds it added, and names it has used. */
data class ActivitySettings(
    val kinds: List<String> = emptyList(),
    val partners: List<String> = emptyList(),
    val places: List<String> = emptyList(),
    val guests: List<String> = emptyList()
) {
    val allKinds: List<String> get() = READY_KINDS + kinds

    /** After saving [activity]: partners and places it used are remembered, most recent first. */
    fun remembering(activity: Activity): ActivitySettings = copy(
        partners = (activity.partners + partners).distinctBy { it.lowercase() }.take(MAX_REMEMBERED),
        places = (listOf(activity.place).filter { it.isNotBlank() } + places).distinctBy { it.lowercase() }.take(MAX_REMEMBERED),
        guests = (activity.guests + guests).distinctBy { it.lowercase() }.take(MAX_REMEMBERED)
    )

    companion object {
        val READY_KINDS = listOf("@meeting", "@workshop", "@training", "@awareness", "@event", "@visit", "@other")
        const val MAX_REMEMBERED = 200
    }
}

/** Pure rules for activities, kept apart from the database so they can be tested. */
object ActivityRules {
    /**
     * When adding an activity: the series the organisation is most likely continuing, from the
     * latest activity of the same kind with the same partner that belonged to a series. Offered,
     * never forced.
     */
    fun suggestedSeries(all: List<Activity>, kind: String, partners: List<String>): String? =
        all.filter { it.series.isNotBlank() && it.kind == kind && it.partners.any { p -> partners.any { q -> q.equals(p, ignoreCase = true) } } }
            .maxByOrNull { it.date }?.series

    /** The place last used with any of these partners, so it need not be chosen again. */
    fun suggestedPlace(all: List<Activity>, partners: List<String>): String? =
        all.filter { it.place.isNotBlank() && it.partners.any { p -> partners.any { q -> q.equals(p, ignoreCase = true) } } }
            .maxByOrNull { it.date }?.place

    /** The title of the latest session in [series], for the next session of it. */
    fun suggestedTitle(all: List<Activity>, series: String): String? =
        all.filter { it.title.isNotBlank() && it.series.equals(series, ignoreCase = true) }.maxByOrNull { it.date }?.title

    /** Every series name used so far, most recent first. */
    fun seriesNames(all: List<Activity>): List<String> =
        all.sortedByDescending { it.date }.map { it.series }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

    /** Newest first; on the same day, in the order they were recorded. */
    fun sorted(all: List<Activity>): List<Activity> = all.sortedByDescending { it.date }

    /** Activities whose title, partner, place, series, notes or people contain [query]. */
    fun matching(all: List<Activity>, query: String): List<Activity> {
        val q = query.trim()
        if (q.isEmpty()) return all
        return all.filter { a ->
            (listOf(a.title, a.place, a.series, a.notes) + a.partners + a.guests + a.members.map { it.name })
                .any { it.contains(q, ignoreCase = true) }
        }
    }

    /** A copy for doing the same again on [date]: same kind, partners, place, people and series. */
    fun repeat(activity: Activity, date: String): Activity = activity.copy(id = "", date = date, notes = "")
}

/** Reads and saves activities (organizations/{org}/activities) and their settings. */
class ActivitiesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun activities(orgId: String) = db.collection("organizations/$orgId/activities")
    // The kinds (set up with activities.setup) and the names remembered while recording
    // (activities.edit) are kept apart, so recording never needs the right to set up.
    private fun settingsDoc(orgId: String) = db.document("organizations/$orgId/settings/activities")
    private fun namesDoc(orgId: String) = db.document("organizations/$orgId/settings/activityNames")

    suspend fun list(orgId: String): Result<List<Activity>> = runCatching {
        activities(orgId).get(Source.SERVER).await().documents.map { activityOf(it) }
    }

    private fun activityOf(doc: DocumentSnapshot): Activity {
        @Suppress("UNCHECKED_CAST")
        return Activity(
            id = doc.id,
            date = doc.getString("date").orEmpty(),
            kind = doc.getString("kind").orEmpty(),
            involvement = doc.getString("involvement") ?: Activity.HELD,
            title = doc.getString("title").orEmpty(),
            partners = (doc.get("partners") as? List<*>).orEmpty().filterIsInstance<String>(),
            place = doc.getString("place").orEmpty(),
            members = (doc.get("members") as? List<Map<String, Any?>>).orEmpty().mapNotNull { m ->
                (m["id"] as? String)?.let { ActivityMember(it, m["name"] as? String ?: "") }
            },
            guests = (doc.get("guests") as? List<*>).orEmpty().filterIsInstance<String>(),
            series = doc.getString("series").orEmpty(),
            notes = doc.getString("notes").orEmpty()
        )
    }

    /** The activities one member took part in (found by memberIds, which every save keeps). */
    suspend fun forMember(orgId: String, memberId: String): Result<List<Activity>> = runCatching {
        activities(orgId).whereArrayContains("memberIds", memberId).get(Source.SERVER).await().documents.map { activityOf(it) }
    }

    suspend fun settings(orgId: String): Result<ActivitySettings> = runCatching {
        val doc = settingsDoc(orgId).get(Source.SERVER).await()
        val names = namesDoc(orgId).get(Source.SERVER).await()
        // Names recorded before they had their own place are still read from the settings.
        fun list(key: String) = ((names.get(key) ?: doc.get(key)) as? List<*>).orEmpty().filterIsInstance<String>()
        ActivitySettings((doc.get("kinds") as? List<*>).orEmpty().filterIsInstance<String>(), list("partners"), list("places"), list("guests"))
    }

    /** Adds ([activity] id empty) or changes an activity, remembers its partner and place, and records it in the history. */
    suspend fun save(orgId: String, activity: Activity, settings: ActivitySettings, actor: Actor): ActionResult = attempt(orgId, actor) {
        val ref = if (activity.id.isEmpty()) activities(orgId).document() else activities(orgId).document(activity.id)
        val after = settings.remembering(activity)
        db.batch().apply {
            set(ref, mapOf(
                "date" to activity.date,
                "kind" to activity.kind,
                "involvement" to activity.involvement,
                "title" to activity.title.trim(),
                "partners" to activity.partners,
                "place" to activity.place.trim(),
                "members" to activity.members.map { mapOf("id" to it.id, "name" to it.name) },
                // Lets a member's page find their activities with one search.
                "memberIds" to activity.members.map { it.id },
                "guests" to activity.guests,
                "series" to activity.series.trim(),
                "notes" to activity.notes.trim(),
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            if (after != settings) set(namesDoc(orgId), mapOf(
                "partners" to after.partners, "places" to after.places, "guests" to after.guests,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
            ))
            set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", if (activity.id.isEmpty()) "activity.added" else "activity.changed",
                    activity.title.ifBlank { activity.date }))
        }.commit().await()
        ActionResult.Done
    }

    /** Removes an activity recorded by mistake, with a history entry. */
    suspend fun delete(orgId: String, activity: Activity, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .delete(activities(orgId).document(activity.id))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "activity.deleted", activity.title.ifBlank { activity.date }))
            .commit().await()
        ActionResult.Done
    }

    /** Saves the organisation's own kinds of activity. */
    suspend fun saveKinds(orgId: String, settings: ActivitySettings, kinds: List<String>, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(settingsDoc(orgId), mapOf("kinds" to kinds, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "activity.kinds", null))
            .commit().await()
        ActionResult.Done
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}
