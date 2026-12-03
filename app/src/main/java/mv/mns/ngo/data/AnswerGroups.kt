package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * A group that fills itself from answers (owner, 2026-12-02: "blind people shown through the answers of specific
 * questions"): everyone in [base] (members, [Everyone.MEMBERS], or one of the organisation's groups) whose answers meet
 * [filter]. Nobody is added to it by hand and it keeps nothing of its own: who is in it is worked out each time from
 * the answers, so it changes as soon as an answer does. It is seen by whoever sees [base], each counting from the
 * answers they may see. Nothing about any organisation's questions is fixed here.
 */
data class AnswerGroup(val id: String, val name: String, val base: String, val filter: MemberFilter,
                       /**
                        * A group people are also added to by hand ("" for none: a group of its own). Its people are then
                        * those added to it and those these answers bring in (owner, 2026-12-03: "the blind people of the
                        * country", members among them), each shown once.
                        */
                       val into: String = "") {
    companion object {
        /** Letters and digits only, like a group's id, and never one of them ("a" + ten). */
        fun newId(): String = "a" + UUID.randomUUID().toString().replace("-", "").take(10)

        /** Checks for a name: given, and not the name of another group by answers or of a group. */
        fun nameProblem(name: String, others: List<AnswerGroup>, groups: List<String>, id: String?): Int? = when {
            name.isBlank() -> mv.mns.ngo.R.string.roles_name_missing
            others.any { it.id != id && it.name.trim().equals(name.trim(), ignoreCase = true) } ||
                groups.any { it.trim().equals(name.trim(), ignoreCase = true) } -> mv.mns.ngo.R.string.roles_name_taken
            else -> null
        }

        /** The ids of [candidates] (each person with the answers this reader may see) that [group]'s filter takes. */
        fun ids(group: AnswerGroup, form: MemberForm, candidates: List<Pair<Person, Map<String, Any>>>, today: String): Set<String> =
            candidates.filter { (p, a) -> group.filter.matches(form, p, a, today) }.map { it.first.id }.toSet()

        fun toStored(groups: List<AnswerGroup>): List<Map<String, Any>> = groups.map { g ->
            mapOf("id" to g.id, "name" to g.name.trim(), "base" to g.base, "into" to g.into, "who" to g.filter.who,
                "conditions" to g.filter.conditions.map { c ->
                    mapOf("field" to c.field, "values" to c.values, "text" to c.text, "from" to c.from, "to" to c.to,
                        "age" to c.age, "presence" to c.presence, "notContains" to c.notContains)
                })
        }

        fun fromStored(stored: Any?): List<AnswerGroup> = (stored as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>().mapNotNull { g ->
            val id = g["id"] as? String ?: return@mapNotNull null
            val conditions = (g["conditions"] as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>().mapNotNull { c ->
                Condition(c["field"] as? String ?: return@mapNotNull null, (c["values"] as? List<*>).orEmpty().filterIsInstance<String>(),
                    c["text"] as? String ?: "", c["from"] as? String ?: "", c["to"] as? String ?: "", c["age"] == true,
                    c["presence"] as? String ?: "", c["notContains"] == true)
            }
            AnswerGroup(id, g["name"] as? String ?: "", g["base"] as? String ?: Everyone.MEMBERS,
                MemberFilter(g["who"] as? String ?: MemberFilter.CURRENT, conditions), g["into"] as? String ?: "")
        }
    }
}

/** The organisation's groups by answers (settings/answerGroups), kept by those who set up members. */
class AnswerGroupsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/answerGroups")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    fun watch(orgId: String): Flow<Result<List<AnswerGroup>>> = doc(orgId).watch { AnswerGroup.fromStored(it.get("groups")) }

    /** Keeps [group] (a new one, or in place of the one with its id); the history says it. */
    suspend fun keep(orgId: String, all: List<AnswerGroup>, group: AnswerGroup, actor: Actor): ActionResult =
        write(orgId, all.filter { it.id != group.id } + group, actor, if (all.any { it.id == group.id }) "answer_group.changed" else "answer_group.added", group.name)

    suspend fun remove(orgId: String, all: List<AnswerGroup>, group: AnswerGroup, actor: Actor): ActionResult =
        write(orgId, all.filter { it.id != group.id }, actor, "answer_group.removed", group.name)

    private suspend fun write(orgId: String, groups: List<AnswerGroup>, actor: Actor, action: String, name: String): ActionResult = try {
        db.batch()
            .set(doc(orgId), mapOf("groups" to AnswerGroup.toStored(groups), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", action, name.trim()))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}
