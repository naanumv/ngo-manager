package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * Which version of the app each person last opened the organisation with (owner, 2026-12-30: after a release people
 * update one by one, and those who manage access need to see who is still on an old one). Each person writes only their
 * own; those who manage access read it on the person's access page.
 */
data class InstalledVersion(val name: String, val build: Long, val seenOn: String)

class InstalledVersionsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun doc(orgId: String, email: String) = db.document("organizations/$orgId/appVersions/${email.lowercase()}")

    /** Kept when the version changed or a day has passed, so a person opening the app often costs one write a day. */
    suspend fun record(orgId: String, email: String, version: InstalledVersion) {
        runCatching {
            val d = doc(orgId, email).get().await()
            if (d.getLong("build") == version.build && d.getString("seenOn") == version.seenOn) return
            doc(orgId, email).set(mapOf("version" to version.name.take(20), "build" to version.build, "seenOn" to version.seenOn,
                "updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }

    fun watch(orgId: String, email: String): Flow<Result<InstalledVersion?>> = doc(orgId, email).watch { d ->
        if (!d.exists()) null else InstalledVersion(d.getString("version").orEmpty(), d.getLong("build") ?: 0L, d.getString("seenOn").orEmpty())
    }

    /**
     * Everyone's, by email, for the list of people with access (owner, 2026-12-31: those who only see the list cannot
     * open a person, so each row says it). Read only by those who see People with access, as the rules allow.
     */
    fun watchAll(orgId: String): Flow<Result<Map<String, InstalledVersion>>> = db.collection("organizations/$orgId/appVersions").watch { s ->
        s.documents.associate { d -> d.id to InstalledVersion(d.getString("version").orEmpty(), d.getLong("build") ?: 0L, d.getString("seenOn").orEmpty()) }
    }
}
