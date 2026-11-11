package mv.mns.ngo.data

import java.util.Locale

/**
 * Who has something else at a meeting's time (owner, 2026-11-10): while a meeting is planned, the planner sees at
 * once who of its people has another group's meeting then, and can find a time that suits everyone. Nothing is
 * blocked. Each meeting planned in a group keeps a small "busy" record (when, and whose time it takes), readable by
 * everyone in the organisation; the meeting itself (agenda, place) stays with its group.
 */
object Clashes {
    /** One planned meeting's time: [people] by [GroupPerson.key]; [everyone]: a meeting of all members. */
    data class Busy(
        val groupId: String,
        val meetingId: String,
        val date: String,
        val from: String,
        val until: String,
        val people: List<String> = emptyList(),
        val everyone: Boolean = false
    )

    /** [other] takes the time of [people] (keys) of the meeting being planned; [all]: every one of them. */
    data class Clash(val other: Busy, val people: List<String>, val all: Boolean)

    /** How long a meeting lasts when it has no end time and its group has none to learn from (agreed: 1 hour). */
    const val DEFAULT_MINUTES = 60

    /** "18:30" as minutes of the day; null when not a time. */
    fun minutes(time: String): Int? {
        val m = Regex("^(\\d{1,2}):(\\d{2})$").find(time.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        return if (h in 0..23 && min in 0..59) h * 60 + min else null
    }

    fun time(minutes: Int): String = "%02d:%02d".format(Locale.ROOT, (minutes / 60).coerceAtMost(23), minutes % 60)

    /**
     * How long the group's meetings usually last (agreed 2026-11-10): the middle of its held meetings with a start
     * and an end time, so one very long meeting does not count for much; [DEFAULT_MINUTES] when it has none.
     */
    fun usualLength(meetings: List<Meeting>): Int {
        val lengths = meetings.filter { it.held }.mapNotNull { m ->
            val from = minutes(m.time) ?: return@mapNotNull null
            val until = minutes(m.endTime) ?: return@mapNotNull null
            (until - from).takeIf { it in 5..12 * 60 }
        }.sorted()
        return if (lengths.isEmpty()) DEFAULT_MINUTES else lengths[lengths.size / 2]
    }

    /** The busy record of a meeting planned in a group (null: held already, or no time yet, so it takes no one's time). */
    fun of(groupId: String, meeting: Meeting, people: List<String>, everyone: Boolean, usual: Int): Busy? {
        if (meeting.held) return null
        val from = minutes(meeting.time) ?: return null
        val until = minutes(meeting.endTime)?.takeIf { it > from } ?: (from + usual).coerceAtMost(24 * 60 - 1)
        return Busy(groupId, meeting.id, meeting.date, time(from), time(until), if (everyone) emptyList() else people.distinct(), everyone)
    }

    /**
     * Other meetings at the time of [planned] that take the time of some of its people, most people first. Its own
     * record (the meeting being changed) never clashes with itself.
     */
    fun find(planned: Busy, others: List<Busy>): List<Clash> {
        val from = minutes(planned.from) ?: return emptyList()
        val until = minutes(planned.until) ?: return emptyList()
        return others.filter { o ->
            o.meetingId != planned.meetingId && o.date == planned.date &&
                (minutes(o.from) ?: return@filter false) < until && from < (minutes(o.until) ?: return@filter false)
        }.mapNotNull { o ->
            when {
                planned.everyone && o.everyone -> Clash(o, emptyList(), all = true)
                planned.everyone -> Clash(o, o.people, all = false)
                o.everyone -> Clash(o, planned.people, all = true)
                else -> planned.people.filter { it in o.people }.takeIf { it.isNotEmpty() }?.let { Clash(o, it, all = false) }
            }
        }.sortedByDescending { if (it.all) Int.MAX_VALUE else it.people.size }
    }

    /**
     * Times on [planned]'s day when no one of its people has anything else, for a meeting as long as [planned]: on the
     * half hour from [dayStart] to [dayEnd] (minutes of the day), the [count] nearest the time chosen, earliest first.
     */
    fun freeTimes(planned: Busy, others: List<Busy>, count: Int = 3, dayStart: Int = 8 * 60, dayEnd: Int = 22 * 60): List<String> {
        val from = minutes(planned.from) ?: dayStart
        val length = ((minutes(planned.until) ?: (from + DEFAULT_MINUTES)) - from).coerceAtLeast(15)
        return generateSequence(dayStart) { it + 30 }.takeWhile { it + length <= dayEnd }
            .filter { start -> find(planned.copy(from = time(start), until = time(start + length)), others).isEmpty() }
            .sortedBy { kotlin.math.abs(it - from) }.take(count).sorted().map { time(it) }.toList()
    }
}
