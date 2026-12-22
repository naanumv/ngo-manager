package mv.mns.ngo.ui.home

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How this person arranges Home's tools on this phone (Settings, Arrange Home; owner, 2026-11-11): their order, and
 * which are hidden, for each organisation on its own (owner, 2026-12-22: hiding a tool in one organisation hid it in
 * the other too). A tool not arranged yet (new, or newly allowed) keeps its place in the app's own order, after the
 * arranged ones. Hiding only takes it off Home: what the person may do is unchanged.
 */
object HomeLayout {
    private const val PREFS = "home_layout"

    var order by mutableStateOf<List<String>>(emptyList())
        private set
    var hidden by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The organisation whose arrangement is in use ("" before one is open). */
    private var scope = ""

    fun load(context: Context) = read(context)

    /**
     * Uses [orgId]'s own arrangement. One kept from before arrangements were per organisation (one for the phone) is
     * where each organisation starts, until it is changed there.
     */
    fun useFor(context: Context, orgId: String) {
        if (orgId == scope) return
        scope = orgId
        read(context)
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
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key("order"), ids.joinToString(",")).apply()
    }

    fun setShown(context: Context, id: String, shown: Boolean) {
        hidden = if (shown) hidden - id else hidden + id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(key("hidden"), hidden).apply()
    }
}
