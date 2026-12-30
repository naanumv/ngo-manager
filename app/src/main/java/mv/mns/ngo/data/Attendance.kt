package mv.mns.ngo.data

/*
 * Attendance (owner, 2026-11-11): how often each person was at their group's meetings, and which meetings were best
 * and least attended. Facts only, in plain words ("Present at 9 of 12 meetings"); no scores or rankings of people
 * beyond who was present most. Fair by design: a meeting counts for someone only while they were in the group (from
 * when they joined it until they left), or when the meeting itself marks them present or sending apologies.
 * Everything is worked out from meetings this person may already read, so it shows no one more than before.
 */
object Attendance {

    /** A time [key] (see [GroupPerson.keyFor]) was in the group: from [from] to [to] ("" not known, or still in it). */
    data class Stint(val key: String, val name: String, val from: String = "", val to: String = "")

    enum class Mark { PRESENT, LATE, APOLOGIES, ABSENT }

    /** One meeting that counts for a person, and how they were marked at it. */
    data class Line(val meeting: Meeting, val mark: Mark)

    /** One person's attendance, newest meeting first. */
    data class Record(val key: String, val name: String, val lines: List<Line>) {
        val counted: Int get() = lines.size
        /** Present, on time or late. */
        val present: Int get() = lines.count { it.mark == Mark.PRESENT || it.mark == Mark.LATE }
        val late: Int get() = lines.count { it.mark == Mark.LATE }
        val apologies: Int get() = lines.count { it.mark == Mark.APOLOGIES }
        val absent: Int get() = lines.count { it.mark == Mark.ABSENT }
        /** Present out of counted, rounded to a whole number; 0 when nothing counted. */
        val percent: Int get() = if (counted == 0) 0 else Math.round(present * 100.0 / counted).toInt()
        /** How many of the latest meetings in a row they were not at (with apologies or without). */
        val missedInARow: Int get() = lines.takeWhile { it.mark == Mark.APOLOGIES || it.mark == Mark.ABSENT }.size
    }

    /** How many came to one meeting, of how many were in the group then. */
    data class Turnout(val meeting: Meeting, val present: Int, val of: Int) {
        val percent: Int get() = if (of == 0) 0 else Math.round(present * 100.0 / of).toInt()
    }

    /** What a group's leaders are told first (see [summary]). */
    data class Summary(
        /** Those present at the most meetings (more than one when tied); empty when no one came to any. */
        val mostPresent: List<Record>,
        val best: Turnout?,
        val lowest: Turnout?,
        /** Those not at the latest [MISSED_IN_A_ROW] meetings or more, most missed first. */
        val missing: List<Record>
    )

    /** After this many meetings in a row without someone, the leaders are told, so they can check on them early. */
    const val MISSED_IN_A_ROW = 3

    /** Meetings that count: held and official (a working discussion is not a meeting people are expected at). */
    fun counts(m: Meeting): Boolean = m.held && m.official

    /** Whether one of [stints] covers [date]. */
    fun inGroupOn(stints: List<Stint>, date: String): Boolean =
        stints.any { (it.from.isEmpty() || it.from <= date) && (it.to.isEmpty() || date <= it.to) }

    /** How [keys] (one person, perhaps known by more than one key) were marked at [m]: the best of them. */
    fun markOf(keys: Set<String>, m: Meeting): Mark = when {
        keys.any { it in m.late } -> Mark.LATE
        keys.any { it in m.present } -> Mark.PRESENT
        keys.any { it in m.apologies } -> Mark.APOLOGIES
        else -> Mark.ABSENT
    }

    /** One person's attendance at [meetings]: those held while they were in the group, or that name them. */
    fun record(keys: Set<String>, name: String, stints: List<Stint>, meetings: List<Meeting>): Record {
        val theirs = stints.filter { it.key in keys }
        val lines = meetings.filter { counts(it) }
            .filter { m -> inGroupOn(theirs, m.date) || keys.any { it in m.present || it in m.apologies } }
            .sortedWith(compareByDescending<Meeting> { it.date }.thenByDescending { it.time })
            .map { Line(it, markOf(keys, it)) }
        return Record(keys.firstOrNull().orEmpty(), name, lines)
    }

    /** Everyone's attendance, by name: each person once, however many times they were in the group. */
    fun records(stints: List<Stint>, meetings: List<Meeting>): List<Record> =
        stints.groupBy { it.key }.map { (key, theirs) -> record(setOf(key), theirs.first().name, stints, meetings) }
            .filter { it.counted > 0 }
            .sortedBy { it.name.lowercase() }

    /**
     * How many came to each meeting that counts: of the number in the group when it was recorded ([Meeting.total]),
     * or, when that is not known, of those whose time in the group covers its day (never fewer than came).
     */
    fun turnouts(stints: List<Stint>, meetings: List<Meeting>): List<Turnout> =
        meetings.filter { counts(it) }.map { m ->
            val inIt = stints.filter { inGroupOn(listOf(it), m.date) }.map { it.key }.distinct().size
            val of = if (m.total > 0) m.total else inIt
            Turnout(m, m.present.size, maxOf(of, m.present.size))
        }

    fun summary(records: List<Record>, turnouts: List<Turnout>): Summary {
        val most = records.maxOfOrNull { it.present } ?: 0
        // Best and lowest by share present; on a tie, the best is the more recent meeting and the lowest the earlier.
        val ordered = turnouts.filter { it.of > 0 }
            .sortedWith(compareBy<Turnout> { it.percent }.thenBy { it.meeting.date }.thenBy { it.meeting.time })
        return Summary(
            mostPresent = if (most == 0) emptyList() else records.filter { it.present == most },
            best = ordered.lastOrNull(),
            lowest = ordered.firstOrNull()?.takeIf { ordered.size > 1 && it.percent < ordered.last().percent },
            missing = records.filter { it.missedInARow >= MISSED_IN_A_ROW }.sortedByDescending { it.missedInARow }
        )
    }

    /**
     * Who was in the group on [date] (reviewer, 2026-12-27: someone added or removed today must never change last
     * week's attendance or quorum): everyone whose time in it covers that day, from the days kept when people join and
     * leave. Someone marked at the meeting ([marked]: present or apologies) counts too, as they were there for it. A
     * person with no joining day (added before days were kept) counts as in it all along: nothing is invented.
     * [stints] empty (not known to this person): those in it now ([now]).
     */
    fun membersOn(stints: List<Stint>, date: String, marked: Collection<String>, now: List<Pair<String, String>>): List<Pair<String, String>> {
        if (stints.isEmpty()) return now
        val then = stints.filter { (it.from.isEmpty() || it.from <= date) && (it.to.isEmpty() || it.to >= date) }.map { it.key to it.name }
        val there = (stints.map { it.key to it.name } + now).filter { it.first in marked }
        // One person once, though they may be in it under two keys (their email as a committee person and their member
        // record as a position holder); the key marked present is the one kept.
        return (there + then).distinctBy { it.first }.distinctBy { it.second.trim().lowercase().replace(Regex("\\s+"), " ") }
    }

    /** The years that have meetings that count, newest first ("2026"). */
    fun years(meetings: List<Meeting>): List<String> = meetings.filter { counts(it) }.map { it.date.take(4) }.distinct().sortedDescending()

    /** [meetings] of [year] ("" every year). */
    fun of(meetings: List<Meeting>, year: String): List<Meeting> = if (year.isEmpty()) meetings else meetings.filter { it.date.startsWith(year) }

    /**
     * Everyone who was ever in [group], with when: its people now (since they joined it), those who left it (from and
     * to), those holding its organisation positions now and before, and in a group of all members the members
     * register (from joining to leaving; [register] null when this person may not list it), only those its rule takes
     * ([form]: the member form, to read the rule).
     */
    fun stintsOf(group: Group, holders: OfficeHolders, register: List<Person>?, form: MemberForm? = null): List<Stint> = buildList {
        // A start recorded only because records began then is not a start (owner, 2026-12-29: January's board meetings
        // read "10 of 10" for a committee of 11, as the people and position holders entered in the app in late 2026 were
        // taken as joining then). Not known, so in it all along, as for anyone with no joining day; a real change made
        // later in the app (someone added afterwards, a position passed on) keeps its day.
        val recordsBegan = (group.people.map { it.since } + group.past.map { it.from }).filter { it.isNotEmpty() }.minOrNull()
        fun groupFrom(day: String) = if (day == recordsBegan) "" else day
        group.people.forEach { add(Stint(it.key, it.name, groupFrom(it.since))) }
        group.past.forEach { add(Stint(GroupPerson.keyFor(it.memberId, it.email, it.name), it.name, groupFrom(it.from), it.to)) }
        // A position's first holder recorded: held it from before records began.
        val firstHeld = (holders.now.map { it.positionId to it.since } + holders.past.map { it.positionId to it.from })
            .filter { it.second.isNotEmpty() }.groupBy({ it.first }, { it.second }).mapValues { (_, days) -> days.min() }
        fun heldFrom(positionId: String, day: String) = if (day == firstHeld[positionId]) "" else day
        holders.now.filter { it.positionId in group.orgPositions }
            .forEach { add(Stint(GroupPerson.keyFor(it.memberId, it.email, it.name), it.name, heldFrom(it.positionId, it.since))) }
        holders.past.filter { it.positionId in group.orgPositions }
            .forEach { add(Stint(GroupPerson.keyFor(it.memberId, it.email, it.name), it.name, heldFrom(it.positionId, it.from), it.to)) }
        // A former member whose leaving day is not known counts only where a meeting names them.
        if (group.allMembers) register.orEmpty().filter { group.takesMember(it, form) }.forEach { p -> memberStint(p)?.let { add(it) } }
    }

    /**
     * One person's keys in [group] (as they would be marked present): by their [email] (null: not known), by their
     * member record ([memberId]: in a group of all members, or when added from the register), and by an organisation
     * position they hold or held.
     */
    fun myKeys(group: Group, holders: OfficeHolders, email: String?, memberId: String?): Set<String> = buildSet {
        fun isThem(e: String?, m: String?) = (email != null && e == email) || (memberId != null && m == memberId)
        group.people.filter { isThem(it.email, it.memberId) }.forEach { add(it.key) }
        group.past.filter { isThem(it.email, it.memberId) }.forEach { add(GroupPerson.keyFor(it.memberId, it.email, it.name)) }
        holders.now.filter { it.positionId in group.orgPositions && isThem(it.email, it.memberId) }
            .forEach { add(GroupPerson.keyFor(it.memberId, it.email, it.name)) }
        holders.past.filter { it.positionId in group.orgPositions && isThem(it.email, it.memberId) }
            .forEach { add(GroupPerson.keyFor(it.memberId, it.email, it.name)) }
        if (group.allMembers && memberId != null) add(GroupPerson.keyFor(memberId, null, ""))
    }

    /** In a group of all members, [person]'s time in it: from joining to leaving (none when they left on a day not known). */
    fun memberStint(person: Person): Stint? =
        if (person.current || person.leftOn.isNotEmpty()) Stint(GroupPerson.keyFor(person.id, null, person.name), person.name, person.joinedOn,
            if (person.current) "" else person.leftOn) else null
}
