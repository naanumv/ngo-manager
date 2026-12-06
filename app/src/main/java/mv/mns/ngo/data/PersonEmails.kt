package mv.mns.ngo.data

/**
 * Everyone's emails as their one record keeps them, and the places that follow them (owner, 2026-12-06: "one person,
 * one central record ... whatever way we give permissions, it should reach them when we give access").
 *
 * Committees and classes reach people only by the email they sign in with, kept in each place for the database rules.
 * A person added before their record had an email, or whose email changed since, is given the email their record has
 * now, wherever they are, by [PeopleReachedKeeper]. Places with someone chosen by email alone are left as chosen.
 * Pure, so it is tested.
 */
object PersonEmails {
    /**
     * Each person's emails by their id (a member's, or anyone's in People: one id each), A to Z: a member's emails
     * linked to their record ([links], email to member), and the answers to People's email questions ([answers] by
     * person id, the questions in [form]).
     */
    fun of(links: Map<String, String>, answers: Map<String, Map<String, Any>>, form: MemberForm): Map<String, List<String>> {
        val emailQuestions = form.inUse.filter { it.type == FieldType.Email }.map { it.id }
        val fromLinks = links.entries.groupBy({ it.value }, { it.key.trim().lowercase() })
        val fromAnswers = answers.mapValues { (_, values) ->
            emailQuestions.mapNotNull { q -> (values[q] as? String)?.trim()?.lowercase()?.takeIf { it.contains('@') } }
        }
        return (fromLinks.keys + fromAnswers.keys).associateWith { id -> (fromLinks[id].orEmpty() + fromAnswers[id].orEmpty()).distinct().sorted() }
            .filterValues { it.isNotEmpty() }
    }

    /**
     * The email a place should have for someone it now has as [current]: kept while it is still one of [theirs] (or
     * their record has none); otherwise theirs, one with access ([withAccess]) first, then the first A to Z, never one
     * someone else there has ([taken]).
     */
    fun forPlace(current: String?, theirs: List<String>, withAccess: Set<String>, taken: Set<String>): String? {
        if (theirs.isEmpty() || current in theirs) return current
        val free = theirs.filter { it !in taken }
        return free.firstOrNull { it in withAccess } ?: free.firstOrNull() ?: current
    }

    /**
     * [people] (in a group or a class, each with an id or not, [idOf]) with the emails their records have now; null
     * when nobody changes. [emailOf] and [withEmail] read and set a person's email in the place.
     */
    fun <P> follow(
        people: List<P>,
        emailsOf: Map<String, List<String>>,
        withAccess: Set<String>,
        idOf: (P) -> String?,
        emailOf: (P) -> String?,
        withEmail: (P, String?) -> P
    ): List<P>? {
        val taken = people.mapNotNull(emailOf).toMutableSet()
        var changed = false
        val now = people.map { p ->
            val id = idOf(p) ?: return@map p
            val current = emailOf(p)
            val email = forPlace(current, emailsOf[id].orEmpty(), withAccess, taken - setOfNotNull(current))
            if (email == current) p else {
                changed = true
                current?.let { taken.remove(it) }
                email?.let { taken.add(it) }
                withEmail(p, email)
            }
        }
        return if (changed) now else null
    }

    /**
     * Who in People each email belongs to (owner, 2026-12-07: their own details filled into a notice response), from
     * the answers to People's email questions: email to (person id, name). Members are left out (their record is linked
     * by selfLinks); an email two people share links to neither, as it cannot say who signs in with it.
     */
    fun peopleLinks(answers: Map<String, Map<String, Any>>, form: MemberForm, names: Map<String, String>,
                    memberIds: Set<String>): Map<String, Pair<String, String>> {
        val byEmail = of(emptyMap(), answers.filterKeys { it !in memberIds }, form)
            .flatMap { (id, emails) -> emails.map { it to id } }.groupBy({ it.first }, { it.second })
        return byEmail.filterValues { it.distinct().size == 1 }.mapValues { (_, ids) -> ids.first() to names[ids.first()].orEmpty() }
    }

    /** [g]'s people with the emails their records have now; null when nobody changes or it is closed. */
    fun group(g: Group, emailsOf: Map<String, List<String>>, withAccess: Set<String>): Group? =
        if (g.closed) null
        else follow(g.people, emailsOf, withAccess, { it.memberId ?: it.personId }, { it.email }, { p, e -> p.copy(email = e) })
            ?.let { g.copy(people = it) }

    /** Teachers or students of a class with the emails their records have now; null when nobody changes. */
    fun classPeople(people: List<ClassPerson>, emailsOf: Map<String, List<String>>, withAccess: Set<String>): List<ClassPerson>? =
        follow(people, emailsOf, withAccess, { it.memberId ?: it.personId }, { it.email }, { p, e -> p.copy(email = e) })
}
