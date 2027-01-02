package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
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
    val permissions: List<String> = emptyList(),
    /** The features the platform gave the organisation (ids, see [Feature]); null: every feature. */
    val features: List<String>? = null,
    /** Features the organisation asked the platform for and does not have yet. */
    val askedFor: List<String> = emptyList(),
    /** This person's position there ([Position.id]), if any. */
    val position: String? = null
) {
    /** Mirrors can() in the database rules, which make the real decision. */
    fun can(permission: String): Boolean = (owner || permission in permissions) && Feature.allows(features, permission)

    fun has(feature: Feature): Boolean = feature.id in Feature.given(features)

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
        /**
         * Signed in with an account no organisation has added, and not a platform admin: the app
         * signs it out at once and says why on the sign-in screen (owner, 2026-10-26), so a public
         * app never leaves a stranger on an empty page.
         */
        fun notRegistered(state: MyOrganisations): Boolean = state is Found && state.list.isEmpty() && !state.platformAdmin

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

    /**
     * The person's organisations, live: when someone gives them access, changes what they may do
     * or turns their access off, Home changes at once (tools appear or go). Only the server's
     * answer counts ([watch]): an empty answer from the phone's cache while offline would wrongly
     * say "not registered".
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun watch(email: String): Flow<MyOrganisations> {
        val key = email.trim().lowercase(Locale.ROOT)
        return db.collectionGroup("accounts").whereEqualTo("email", key).watch { it }.mapLatest { answer ->
            answer.fold(
                onSuccess = { accounts -> runCatching { buildPatiently(key, accounts) }.getOrElse { MyOrganisations.Problem(messageForDatabaseError(it)) } },
                onFailure = { MyOrganisations.Problem(messageForDatabaseError(it)) }
            )
        }
    }

    /**
     * [build], asked again a few times when the server does not answer at once (reviewer, build 306: "No internet
     * connection" showed for a moment as the app opened, then went): the first answers after the phone connects can
     * still be refused as offline, so a short wait is tried before saying there is no internet.
     */
    private suspend fun buildPatiently(key: String, accounts: QuerySnapshot): MyOrganisations {
        repeat(START_TRIES - 1) { n ->
            try { return build(key, accounts) } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                kotlinx.coroutines.delay(START_WAIT_MS * (n + 1))
            }
        }
        return build(key, accounts)
    }

    private suspend fun build(key: String, accounts: QuerySnapshot): MyOrganisations {
        val platformAdmin = db.document("platformAdmins/$key").get(Source.SERVER).await().exists()
        val list = accounts.documents.mapNotNull { account ->
            val org = account.reference.parent.parent ?: return@mapNotNull null
            // The directory holds each organisation's public name, readable by anyone signed in, so
            // even a paused organisation or one that turned access off can be named.
            val name = db.document("directory/${org.id}").get(Source.SERVER).await().getString("name")
            val info = orgInfo(org.id)
            val status = when {
                account.getBoolean("active") != true -> Membership.Status.AccessOff
                info.active -> Membership.Status.Open
                else -> Membership.Status.Paused
            }
            @Suppress("UNCHECKED_CAST")
            val permissions = (account.get("permissions") as? List<String>).orEmpty()
            Membership(org.id, name, owner = account.getBoolean("owner") == true, status = status, permissions = permissions,
                features = info.features, askedFor = info.askedFor, position = account.getString("position"))
        }
        return MyOrganisations.Found(MyOrganisations.sorted(list), platformAdmin)
    }

    private class OrgInfo(val active: Boolean, val features: List<String>?, val askedFor: List<String>)

    // With access on, the rules refuse to open the organisation only when it is paused.
    private suspend fun orgInfo(orgId: String): OrgInfo = try {
        val doc = db.document("organizations/$orgId").get(Source.SERVER).await()
        OrgInfo(
            doc.getString("status") == "active",
            (doc.get("features") as? List<*>)?.filterIsInstance<String>(),
            (doc.get("askedFor") as? List<*>).orEmpty().filterIsInstance<String>()
        )
    } catch (denied: FirebaseFirestoreException) {
        if (denied.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) OrgInfo(false, null, emptyList()) else throw denied
    }

    /**
     * Asks the platform for [feature] (owners and people who manage the organisation). The platform
     * admin sees the request on the organisation and gives the feature or not.
     */
    suspend fun askFor(orgId: String, feature: Feature, actor: Actor): ActionResult = try {
        db.batch()
            .update(db.document("organizations/$orgId"), mapOf("askedFor" to FieldValue.arrayUnion(feature.id)))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "organisation.asked_feature", feature.id))
            .commit().await()
        // The platform admins hear of it.
        Push.tell(orgId, Push.FEATURES)
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}

/** How many times the organisations are asked for as the app opens, and the wait between tries (growing each time). */
private const val START_TRIES = 4
private const val START_WAIT_MS = 1_000L
