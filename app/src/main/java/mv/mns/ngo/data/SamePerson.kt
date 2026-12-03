package mv.mns.ngo.data

import kotlinx.coroutines.flow.first

/**
 * Someone already in one of the organisation's groups (a volunteer, a list collected before) who may be the member
 * being added (owner, 2026-12-03: "the system should detect from any group if that person is there"). [question]: the
 * question whose answer is the same (an ID card number...); null when only the names are written alike.
 */
data class GroupMatch(val id: String, val name: String, val groups: List<String>, val question: String?)

/**
 * Looks through every group this person sees for a member being added. Members' questions with the duplicate check
 * on are the proof: where a group asks the same question (the same one, or one of People's with the same words), the
 * same answer is a match and a different answer is another person. Where a group does not ask it, or that person has
 * not answered it, names written alike ([LikelySame]) are a match. Never decides: the person adding is asked.
 */
object SamePerson {
    /** One person in the groups, as read: their name, their groups' names, and every answer of theirs that could be read. */
    data class Record(val id: String, val name: String, val groups: List<String>, val answers: Map<String, Any>)

    fun matches(name: String, answers: Map<String, Any?>, memberForm: MemberForm, peopleForm: MemberForm, records: List<Record>): List<GroupMatch> {
        fun words(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")
        // Each member question with the duplicate check and an answer, with the People's questions that are the same.
        val proofs = memberForm.inUse.filter { it.unique }.mapNotNull { m ->
            val mine = m.uniqueValue(answers[m.id]) ?: return@mapNotNull null
            val same = peopleForm.inUse.filter { f -> f.id == m.id || words(f.label) == words(m.label) }
            if (same.isEmpty()) null else Triple(m, mine, same)
        }
        return records.mapNotNull { r ->
            val compared = proofs.flatMap { (m, mine, same) -> same.mapNotNull { f -> m.uniqueValue(r.answers[f.id])?.let { Triple(m, mine, it) } } }
            when {
                compared.any { (_, mine, theirs) -> mine == theirs } ->
                    GroupMatch(r.id, r.name, r.groups, compared.first { (_, mine, theirs) -> mine == theirs }.first.label)
                // Answered, and differently: another person, whatever their name.
                compared.isNotEmpty() -> null
                LikelySame.alike(name, r.name) -> GroupMatch(r.id, r.name, r.groups, null)
                else -> null
            }
        }
    }

    /**
     * Reads, once at the moment of adding, everyone not yet a member in the groups of [roles] this person sees, with
     * the answers they may see, and gives those who may be the member being added. Nothing found when it cannot read.
     */
    suspend fun find(orgId: String, membership: Membership, roles: List<PeopleRole>, memberForm: MemberForm,
                     name: String, answers: Map<String, Any?>): List<GroupMatch> = runCatching {
        val rolesSource = RolesSource()
        val questions = PeopleQuestionsSource()
        // Members' own questions also asked of groups are the same question there (same id).
        val peopleForm = PeopleAnswers.withShared(questions.watchForm(orgId).first().getOrNull() ?: MemberForm(emptyList()), memberForm)
        // A record joined into another is that person, never offered on its own.
        val joined = PeopleJoin().watchJoined(orgId).first().getOrNull().orEmpty()
        val records = LinkedHashMap<String, Record>()
        for (group in roles.filter { it.on && membership.seesRole(it) }) {
            val inIt = rolesSource.watchPeople(orgId, group.id).first().getOrNull().orEmpty().filter { !it.member && it.id !in joined }
            val reader = PeopleGroups.readers(group.id).firstOrNull { membership.can(it) }
            val given = reader?.let { questions.watchGroup(orgId, group.id, it).first().getOrNull() }.orEmpty()
            inIt.forEach { p ->
                val before = records[p.id]
                records[p.id] = Record(p.id, before?.name ?: p.name, before?.groups.orEmpty() + group.name,
                    before?.answers.orEmpty() + p.values + given[p.id].orEmpty())
            }
        }
        matches(name, answers, memberForm, peopleForm, records.values.toList())
    }.getOrDefault(emptyList())
}
