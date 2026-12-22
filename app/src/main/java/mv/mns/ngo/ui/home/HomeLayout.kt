package mv.mns.ngo.ui.home

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How this person arranges Home's tools on this phone (Settings, Arrange Home; owner, 2026-11-11): their order, and
 * which are hidden. Kept for each person in each organisation, with the person's own account, so it follows them to every
 * phone at once and another account on the same phone has its own (owner, 2026-12-22: "as muting a group in Telegram
 * applies on every device"). A copy on the phone shows it at once and when offline. A tool not arranged yet (new, or newly allowed) keeps its place in the app's own order, after the
 * arranged ones. Hiding only takes it off Home: what the person may do is unchanged.
 */
object HomeLayout {
    private const val PREFS = "home_layout"

    var order by mutableStateOf<List<String>>(emptyList())
        private set
    var hidden by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Whose arrangement in which organisation is in use: "uid|orgId" ("" before one is open). */
    private var scope = ""
    private var orgId = ""
    private var uid = ""
    private var following: com.google.firebase.firestore.ListenerRegistration? = null

    fun load(context: Context) = read(context)

    /**
     * Uses the signed-in person's arrangement in [orgId], and follows it as it changes on their other phones. One kept
     * on this phone from before (one for the phone) is where they start, until they change it.
     */
    fun useFor(context: Context, orgId: String) {
        val uid = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty()
        useFor(context, uid, orgId)
    }

    internal fun useFor(context: Context, uid: String, orgId: String) {
        val next = "$uid|$orgId"
        if (next == scope) return
        scope = next; this.uid = uid; this.orgId = orgId
        read(context)
        following?.remove(); following = null
        if (uid.isEmpty() || orgId.isEmpty()) return
        val app = context.applicationContext
        following = runCatching {
            com.google.firebase.firestore.FirebaseFirestore.getInstance().document("users/$uid").addSnapshotListener { snap, _ ->
                if (scope != next || snap == null) return@addSnapshotListener
                val saved = (snap.get("home") as? Map<*, *>)?.get(orgId) as? Map<*, *>
                if (saved == null) {
                    // Nothing kept with the account yet: what this phone has becomes the person's arrangement.
                    if (order.isNotEmpty() || hidden.isNotEmpty()) keep()
                    return@addSnapshotListener
                }
                order = movedIntoPeople((saved["order"] as? List<*>).orEmpty().filterIsInstance<String>())
                hidden = movedIntoPeople((saved["hidden"] as? List<*>).orEmpty().filterIsInstance<String>()).toSet()
                writeLocal(app)
            }
        }.getOrNull()
    }

    /** Saves the arrangement with the person's account (their own record, which only they may read and change). */
    private fun keep() {
        if (uid.isEmpty() || orgId.isEmpty()) return
        runCatching {
            com.google.firebase.firestore.FirebaseFirestore.getInstance().document("users/$uid")
                .set(mapOf("home" to mapOf(orgId to mapOf("order" to order, "hidden" to hidden.toList()))),
                    com.google.firebase.firestore.SetOptions.merge())
        }
    }

    private fun writeLocal(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(key("order"), order.joinToString(",")).putStringSet(key("hidden"), hidden).apply()
    }

    private fun read(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val orderKey = key("order").takeIf { p.contains(it) } ?: "order"
        val hiddenKey = key("hidden").takeIf { p.contains(it) } ?: "hidden"
        order = movedIntoPeople(p.getString(orderKey, "").orEmpty().split(",").filter { it.isNotBlank() })
        hidden = movedIntoPeople(p.getStringSet(hiddenKey, emptySet()).orEmpty().toList()).toSet()
    }

    private fun key(name: String) = if (scope.isEmpty()) name else "$name:$scope"

    /**
     * Members became a group inside People (owner, 2026-12-01: one place), so a place given to Members on Home is
     * People's now; People keeps its own place when it already had one.
     */
    fun movedIntoPeople(ids: List<String>): List<String> =
        if ("people" in ids) ids - "members" else ids.map { if (it == "members") "people" else it }

    /** [ids] in this person's order: the arranged ones first, then the others as the app lists them. */
    fun arranged(ids: List<String>, order: List<String> = this.order): List<String> =
        order.filter { it in ids } + ids.filter { it !in order }

    /** [tools] as Home shows them: in this person's order, without the hidden ones. */
    fun apply(tools: List<HomeTool>): List<HomeTool> {
        val byId = tools.associateBy { it.id }
        return arranged(tools.map { it.id }).filter { it !in hidden }.mapNotNull { byId[it] }
    }

    /** [ids] with [id] moved one place up (toward the top of Home). */
    fun movedUp(ids: List<String>, id: String): List<String> {
        val i = ids.indexOf(id)
        if (i <= 0) return ids
        return ids.toMutableList().apply { this[i] = this[i - 1]; this[i - 1] = id }
    }

    fun setOrder(context: Context, ids: List<String>) {
        order = ids
        writeLocal(context); keep()
    }

    fun setShown(context: Context, id: String, shown: Boolean) {
        hidden = if (shown) hidden - id else hidden + id
        writeLocal(context); keep()
    }
}
