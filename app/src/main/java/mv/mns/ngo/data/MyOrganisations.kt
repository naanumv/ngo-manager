package mv.mns.ngo.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.util.Locale

/** One organisation that has registered the signed-in person's email. */
data class Membership(
    val orgId: String,
    /** The organisation's public name; null if it has none yet. */
    val name: String?,
    val owner: Boolean,
    val status: Status,
    /** What this person may do there (see Permissions); owners may do everything. */
    val permissions: List<String> = emptyList()
) {
    /** Mirrors can() in the database rules, which make the real decision. */
    fun can(permission: String): Boolean = owner || permission in permissions

    enum class Status {
        /** Access is on and the organisation is active: it can be opened. */
        Open,
        /** The organisation turned this person's access off. */
        AccessOff,
        /** The organisation is paused by the platform. */
        Paused
    }
}

/** The result of looking up the signed-in person's organisations. */
sealed interface MyOrganisations {
    data object Loading : MyOrganisations
    /** [platformAdmin]: this person may also open the Platform area. */
    data class Found(val list: List<Membership>, val platformAdmin: Boolean = false) : MyOrganisations
    /** [message] is a text resource explaining the problem in plain words. */
    data class Problem(val message: Int) : MyOrganisations

    companion object {
        /** Openable ones first, then by name, so the likely choice is at the top. */
        fun sorted(list: List<Membership>): List<Membership> =
            list.sortedWith(compareBy<Membership> { it.status.ordinal }.thenBy { it.name?.lowercase() ?: "￿" })

        /**
         * Which organisation to open without asking: the only openable one, or the one opened last
         * time if it is still openable. Otherwise null, and the person chooses.
         */
        fun autoOpen(list: List<Membership>, lastOpened: String?): String? {
            val open = list.filter { it.status == Membership.Status.Open }
            return when {
                open.size == 1 -> open.single().orgId
                open.any { it.orgId == lastOpened } -> lastOpened
                else -> null
            }
        }
    }
}

/**
 * Finds the organisations whose access list contains the person's email. The database rules allow
 * this search only for one's own confirmed email (firebase/firestore.rules, "my organisations").
 */
class MyOrganisationsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    suspend fun load(email: String): MyOrganisations = try {
        val key = email.trim().lowercase(Locale.ROOT)
        // Always ask the server: an empty answer from the phone's cache while offline would wrongly
        // say "not registered". Offline, this fails and the person is told there is no internet.
        val accounts = db.collectionGroup("accounts")
            .whereEqualTo("email", key)
            .get(Source.SERVER).await()
        val platformAdmin = db.document("platformAdmins/$key").get(Source.SERVER).await().exists()
        val list = accounts.documents.mapNotNull { account ->
            val org = account.reference.parent.parent ?: return@mapNotNull null
            // The directory holds each organisation's public name, readable by anyone signed in, so
            // even a paused organisation or one that turned access off can be named.
            val name = db.document("directory/${org.id}").get(Source.SERVER).await().getString("name")
            val status = when {
                account.getBoolean("active") != true -> Membership.Status.AccessOff
                isActive(org.id) -> Membership.Status.Open
                else -> Membership.Status.Paused
            }
            @Suppress("UNCHECKED_CAST")
            val permissions = (account.get("permissions") as? List<String>).orEmpty()
            Membership(org.id, name, owner = account.getBoolean("owner") == true, status = status, permissions = permissions)
        }
        MyOrganisations.Found(MyOrganisations.sorted(list), platformAdmin)
    } catch (error: Exception) {
        MyOrganisations.Problem(messageForDatabaseError(error))
    }

    // With access on, the rules refuse to open the organisation only when it is paused.
    private suspend fun isActive(orgId: String): Boolean = try {
        db.document("organizations/$orgId").get(Source.SERVER).await().getString("status") == "active"
    } catch (denied: FirebaseFirestoreException) {
        if (denied.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) false else throw denied
    }
}
