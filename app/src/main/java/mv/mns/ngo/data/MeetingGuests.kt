package mv.mns.ngo.data

import java.util.Locale

/**
 * A meeting's guests are people (owner, 2026-12-30: "instead of just names, it should become real people"; one person,
 * one record everywhere): each guest written at a meeting is linked to the person they are ([Meeting.guestIds], id to
 * name as written), as an activity's guests are. Someone already kept (a member, a volunteer, a guest of an activity)
 * is linked as they are, when the name is theirs alone among those the one recording may see; anyone else becomes a
 * person in Guests ([BuiltInGroups.GUESTS]), written in the same step as the meeting. Names that may still be one
 * person are offered to be joined in People ("May be the same person"), never joined by themselves.
 */
object MeetingGuests {
    /** A name as compared: capitals, spaces and titles aside (as [LikelySame] reads names). */
    fun plain(name: String): String = name.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
        .split(Regex("\\s+")).filter { it.isNotEmpty() && it !in TITLES }.joinToString(" ")

    private val TITLES = setOf("mr", "mrs", "ms", "miss", "dr", "prof", "sir", "madam")

    /** The most new people one save writes (the database checks each against the meeting, within its limit per write). */
    const val AT_ONCE = 10

    /** Guests of [m] not linked to a person yet. */
    fun unlinked(m: Meeting): List<String> = m.guests.filter { g -> g.isNotBlank() && m.guestIds.values.none { plain(it) == plain(g) } }

    /**
     * [m] with its guests linked ([link]), new people at most [AT_ONCE] (the rest are linked by a later save): the meeting
     * to save and the new people written with it.
     */
    fun linked(m: Meeting, before: Map<String, String>, known: Map<String, String>, newId: () -> String): Pair<Meeting, Map<String, String>> {
        val (links, made) = link(m.guests, before, known, newId)
        val now = made.entries.take(AT_ONCE).associate { it.key to it.value }
        return m.copy(guestIds = links.filterKeys { it !in made || it in now }) to now
    }

    /**
     * Those the one recording may see, by name: [people] (id, name), a name kept only where it is one person's alone,
     * so a guest is never linked to the wrong one of two of the same name.
     */
    fun known(people: List<Pair<String, String>>): Map<String, String> =
        people.distinctBy { it.first }.groupBy { plain(it.second) }.filter { (k, v) -> k.isNotEmpty() && v.size == 1 }.mapValues { it.value.first().first }

    /**
     * Links [guests] (names as written): one linked [before] keeps its person, one [known] by name is linked to them,
     * anyone else gets a new person ([newId]). Returns the links (id to name as written) and the new people among them.
     */
    fun link(guests: List<String>, before: Map<String, String>, known: Map<String, String>, newId: () -> String): Pair<Map<String, String>, Map<String, String>> {
        val links = linkedMapOf<String, String>()
        val made = linkedMapOf<String, String>()
        guests.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { plain(it) }.forEach { name ->
            val id = before.entries.firstOrNull { plain(it.value) == plain(name) }?.key
                ?: known[plain(name)]?.takeIf { it !in links }
                ?: newId().also { made[it] = name }
            links[id] = name
        }
        return links to made
    }
}
