package mv.mns.ngo.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/**
 * When to remind of one's classes (owner, 2026-12-03: "using alarm triggers like the prayer time notifications, which
 * work offline"): worked out on the phone from its own copy of the coming classes, so a reminder comes on time without
 * internet. Each class at its start, a chosen number of minutes before it, or both.
 */
object ReminderPlan {
    /** A coming class, as kept on the phone: where it is from and what to say. */
    data class Meet(val org: String, val orgName: String, val classId: String, val name: String, val date: String, val from: String,
                    val to: String = "", val place: String = "", val online: Boolean = false, val link: String = "")

    /** A reminder due at [at] (milliseconds), of [meet], [before] minutes before it begins (0: as it begins). */
    data class Due(val at: Long, val meet: Meet, val before: Int)

    /** The reminder choices: on, at the start, and minutes before (0: not before). */
    data class Choices(val on: Boolean = true, val atStart: Boolean = true, val before: Int = 10)

    /** The minutes-before choices offered. */
    val BEFORE = listOf(5, 10, 15, 30, 60)

    /** The moment [date] at [time] ("17:45") begins in [zone]; null when either is not a real one. */
    fun startOf(date: String, time: String, zone: TimeZone = TimeZone.getDefault()): Long? {
        val d = date.split("-").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 } ?: return null
        val t = time.split(":").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 && it[0] in 0..23 && it[1] in 0..59 } ?: return null
        return Calendar.getInstance(zone).apply { clear(); set(d[0], d[1] - 1, d[2], t[0], t[1], 0) }.timeInMillis
    }

    /** Every reminder after [now], soonest first. */
    fun dues(meets: List<Meet>, choices: Choices, now: Long, zone: TimeZone = TimeZone.getDefault()): List<Due> {
        if (!choices.on) return emptyList()
        return meets.flatMap { m ->
            val start = startOf(m.date, m.from, zone) ?: return@flatMap emptyList()
            listOfNotNull(
                if (choices.atStart) Due(start, m, 0) else null,
                if (choices.before > 0) Due(start - choices.before * 60_000L, m, choices.before) else null)
        }.filter { it.at > now }.sortedBy { it.at }
    }

    fun write(meets: List<Meet>): String = JSONArray(meets.map { m ->
        JSONObject(mapOf("org" to m.org, "orgName" to m.orgName, "classId" to m.classId, "name" to m.name, "date" to m.date, "from" to m.from,
            "to" to m.to, "place" to m.place, "online" to m.online, "link" to m.link))
    }).toString()

    fun read(json: String?): List<Meet> = runCatching {
        val a = JSONArray(json ?: return emptyList())
        (0 until a.length()).map { i -> a.getJSONObject(i) }.map { o ->
            Meet(o.optString("org"), o.optString("orgName"), o.optString("classId"), o.optString("name"), o.optString("date"), o.optString("from"),
                o.optString("to"), o.optString("place"), o.optBoolean("online"), o.optString("link"))
        }
    }.getOrDefault(emptyList())

    /** The coming classes of [classes] for [days] days from [today], as kept for reminders. */
    fun meets(org: String, orgName: String, today: String, days: Int, classes: List<SchoolClass>, entries: List<CalendarEntry>,
              changes: Map<String, List<ClassChange>>): List<Meet> =
        (0 until days).map { ClassCalendar.plusDays(today, it) }.flatMap { date ->
            ClassCalendar.meetingsOn(date, classes, entries, changes).filter { it.slot.from.isNotEmpty() }.map { m ->
                Meet(org, orgName, m.cls.id, m.cls.name, date, m.slot.from, m.slot.to, m.slot.place, m.slot.online, m.joinLink.orEmpty())
            }
        }
}
