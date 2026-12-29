package mv.mns.ngo.ui.home

import android.content.Context
import mv.mns.ngo.data.OrgHome
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How this person arranges Home's tools on this phone (Settings, Arrange Home; owner, 2026-11-11): their order, and
 * which are hidden. Kept for each person in each organisation, with the person's own account, so it follows them to every
 * phone at once and another account on the same phone has its own (owner, 2026-12-22: "as muting a group in Telegram
 * applies on every device"). A copy on the phone shows it at once and when offline. Until they arrange it, Home follows
 * the organisation's Home for everyone ([OrgHome]); once they have, a tool they get later is offered as new rather than
 * put on Home (owner, 2026-12-28). Hiding only takes it off Home: what the person may do is unchanged.
 */
object HomeLayout {
    private const val PREFS = "home_layout"

    var order by mutableStateOf<List<String>>(emptyList())
        private set
    var hidden by mutableStateOf<Set<String>>(emptySet())
        private set
    /**
     * The tools this person has already been shown or decided about (owner, 2026-12-28): a tool they get later is
     * offered on Home ("New for you") instead of being put there, once they arranged Home themselves.
     */
    var seen by mutableStateOf<Set<String>>(emptySet())
        private set
    /** The organisation's Home for everyone this person last followed ([OrgHome.savedAt]; 0 none). */
    var followed by mutableStateOf(0L)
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
                seen = movedIntoPeople((saved["seen"] as? List<*>).orEmpty().filterIsInstance<String>()).toSet()
                followed = maxOf(followed, (saved["followed"] as? Number)?.toLong() ?: 0L)
                writeLocal(app)
            }
        }.getOrNull()
    }

    /** Saves the arrangement with the person's account (their own record, which only they may read and change). */
    private fun keep() {
        if (uid.isEmpty() || orgId.isEmpty()) return
        runCatching {
            com.google.firebase.firestore.FirebaseFirestore.getInstance().document("users/$uid")
                .set(mapOf("home" to mapOf(orgId to mapOf("order" to order, "hidden" to hidden.toList(), "seen" to seen.toList(), "followed" to followed))),
                    com.google.firebase.firestore.SetOptions.merge())
        }
    }

    private fun writeLocal(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(key("order"), order.joinToString(",")).putStringSet(key("hidden"), hidden).putStringSet(key("seen"), seen)
            .putLong(key("followed"), followed).apply()
    }

    private fun read(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val orderKey = key("order").takeIf { p.contains(it) } ?: "order"
        val hiddenKey = key("hidden").takeIf { p.contains(it) } ?: "hidden"
        order = movedIntoPeople(p.getString(orderKey, "").orEmpty().split(",").filter { it.isNotBlank() })
        hidden = movedIntoPeople(p.getStringSet(hiddenKey, emptySet()).orEmpty().toList()).toSet()
        seen = movedIntoPeople(p.getStringSet(key("seen"), emptySet()).orEmpty().toList()).toSet()
        followed = p.getLong(key("followed"), 0L)
    }

    /**
     * The organisation saved its Home for everyone after this person last followed it (owner, 2026-12-30: he set six
     * tools, and his other accounts still showed ten or eleven, arranged before): their Home becomes the organisation's
     * once; they can arrange their own again from Settings.
     */
    fun follow(context: Context, org: OrgHome) {
        if (org.savedAt <= followed) return
        order = emptyList(); hidden = emptySet(); seen = emptySet()
        followed = org.savedAt
        writeLocal(context); keep()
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

    /** Whether this person arranged Home themselves; otherwise the organisation's Home for everyone is theirs. */
    val arrangedByPerson: Boolean get() = order.isNotEmpty() || hidden.isNotEmpty()

    /** What Home shows: [shown] tools, tools [fresh] to this person (offered, not put there), and [more] in Tools. */
    data class View(val shown: List<HomeTool>, val fresh: List<HomeTool>, val more: Int)

    /**
     * Home for [tools] (those this person may use): their own arrangement when they made one, a tool they never saw
     * offered as new; otherwise the organisation's [org] order (the app's order after it), the first [OrgHome.shown].
     */
    fun view(tools: List<HomeTool>, org: OrgHome, order: List<String> = this.order, hidden: Set<String> = this.hidden,
             seen: Set<String> = this.seen): View {
        val byId = tools.associateBy { it.id }
        val ids = tools.map { it.id }
        if (order.isNotEmpty() || hidden.isNotEmpty()) {
            // Before anything was noted as seen (an arrangement from an earlier version), every tool there is counts.
            val known = seen.ifEmpty { ids.toSet() }
            val shown = arranged(ids, order).filter { it !in hidden && it in known }.mapNotNull { byId[it] }
            return View(shown, tools.filter { it.id !in known && it.id !in hidden }, ids.size - shown.size)
        }
        val base = defaultOrder(ids, org)
        val shown = (if (org.shown == OrgHome.ALL) base else base.take(org.shown)).mapNotNull { byId[it] }
        return View(shown, emptyList(), ids.size - shown.size)
    }

    /** [ids] in the organisation's order, the ones it did not place after them as the app lists them. */
    fun defaultOrder(ids: List<String>, org: OrgHome): List<String> = org.order.filter { it in ids } + ids.filter { it !in org.order }

    /** Notes [ids] as seen: everyone's tools as Home shows them now, so only a tool given later is new. */
    fun noteSeen(context: Context, ids: List<String>) {
        if (ids.all { it in seen }) return
        seen = seen + ids
        writeLocal(context); keep()
    }

    /** A new tool put on Home, at the end. */
    fun addFresh(context: Context, id: String) {
        seen = seen + id
        if (order.isNotEmpty() && id !in order) order = order + id
        writeLocal(context); keep()
    }

    /** A new tool left off Home: it stays in Tools, and can be shown from Arrange Home. */
    fun dismissFresh(context: Context, id: String) {
        seen = seen + id
        hidden = hidden + id
        writeLocal(context); keep()
    }

    /**
     * Arranging Home for the first time starts from what Home shows now (the organisation's order, those after its
     * number hidden), so nothing jumps when the first change is made.
     */
    fun startArranging(context: Context, tools: List<HomeTool>, org: OrgHome) {
        if (arrangedByPerson) return
        val base = defaultOrder(tools.map { it.id }, org)
        order = base
        hidden = if (org.shown == OrgHome.ALL) emptySet() else base.drop(org.shown).toSet()
        seen = seen + base
        writeLocal(context); keep()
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
