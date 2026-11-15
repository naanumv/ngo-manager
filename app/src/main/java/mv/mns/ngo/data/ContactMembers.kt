package mv.mns.ngo.data

import java.util.Locale

/*
 * Contacts and members are one person seen from two sides (owner, 2026-11-15): someone paid or paying may join later,
 * and a member may leave and still be paid. One person stays one contact, linked to their record in the register, so
 * all their money is seen on both sides; nothing is copied, split or hidden, and a payment is never rewritten because
 * someone joined or left: its date says whether it was before, during or after their membership.
 */
object ContactMembers {
    /** Where a payment falls in someone's membership: before they joined, or after they left (during: null). */
    enum class Standing { BEFORE_JOINING, AFTER_LEAVING }

    private fun simple(name: String) = name.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    /**
     * For each contact not linked to a member: the members with the same name (case and spaces aside) who are not
     * linked to another contact and whom the finance team has not said are someone else. Only asked, never linked by
     * itself: two people can share a name.
     */
    fun sameNamed(contacts: List<Contact>, people: List<Person>): Map<String, List<Person>> {
        val linked = contacts.map { it.member }.filter { it.isNotEmpty() }.toSet()
        val byName = people.filter { it.id !in linked }.groupBy { simple(it.name) }
        return contacts.filter { it.member.isEmpty() }
            .associate { c -> c.id to byName[simple(c.name)].orEmpty().filter { it.id !in c.notMembers } }
            .filterValues { it.isNotEmpty() }
    }

    /** Where a payment on [date] falls in [p]'s membership; null during it, or when the dates are not known. */
    fun standing(p: Person, date: String): Standing? = when {
        p.joinedOn.isNotEmpty() && date < p.joinedOn -> Standing.BEFORE_JOINING
        !p.current && p.leftOn.isNotEmpty() && date > p.leftOn -> Standing.AFTER_LEAVING
        else -> null
    }
}
