package mv.mns.ngo.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Export choices kept on this phone, per organisation: the last ones used (so the next export
 * starts from them) and named quick exports ("Phone list"). Only the choices are kept, never
 * members' data.
 */
object ExportStore {
    private const val PREFS = "export"

    fun last(context: Context, orgId: String): ExportChoice? =
        prefs(context).getString("last_$orgId", null)?.let { runCatching { read(JSONObject(it)) }.getOrNull() }

    fun saveLast(context: Context, orgId: String, choice: ExportChoice) =
        prefs(context).edit().putString("last_$orgId", write(choice).toString()).apply()

    fun quick(context: Context, orgId: String): List<Pair<String, ExportChoice>> = runCatching {
        val list = JSONArray(prefs(context).getString("quick_$orgId", "[]"))
        (0 until list.length()).map { list.getJSONObject(it) }.map { it.getString("name") to read(it.getJSONObject("choice")) }
    }.getOrDefault(emptyList())

    /** Adds or replaces the quick export called [name]. */
    fun saveQuick(context: Context, orgId: String, name: String, choice: ExportChoice) {
        val list = quick(context, orgId).filter { it.first != name } + (name to choice)
        val json = JSONArray(list.map { (n, c) -> JSONObject().put("name", n).put("choice", write(c)) })
        prefs(context).edit().putString("quick_$orgId", json.toString()).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    internal fun write(c: ExportChoice): JSONObject = JSONObject()
        .put("columns", JSONArray(c.columns))
        .put("leftOut", JSONArray(c.leftOut.toList()))
        .put("format", c.format)
        .apply {
            c.filter?.let { f ->
                put("filter", JSONObject().put("who", f.who).put("conditions", JSONArray(f.conditions.map { k ->
                    JSONObject().put("field", k.field).put("values", JSONArray(k.values)).put("text", k.text)
                        .put("from", k.from).put("to", k.to).put("age", k.age).put("presence", k.presence)
                        .put("notContains", k.notContains)
                })))
            }
        }

    internal fun read(o: JSONObject): ExportChoice {
        fun strings(a: JSONArray?) = a?.let { (0 until it.length()).map { i -> it.getString(i) } }.orEmpty()
        val filter = o.optJSONObject("filter")?.let { f ->
            val list = f.optJSONArray("conditions") ?: JSONArray()
            MemberFilter(f.optString("who", MemberFilter.CURRENT), (0 until list.length()).map { list.getJSONObject(it) }.map { k ->
                Condition(k.getString("field"), strings(k.optJSONArray("values")), k.optString("text"), k.optString("from"),
                    k.optString("to"), k.optBoolean("age"), k.optString("presence"), k.optBoolean("notContains"))
            })
        }
        return ExportChoice(filter, strings(o.optJSONArray("columns")), strings(o.optJSONArray("leftOut")).toSet(),
            o.optString("format", ExportChoice.XLSX))
    }
}
