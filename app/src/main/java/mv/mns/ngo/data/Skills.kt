package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * A skill a member lists on their profile (owner, 2026-12-18), and whether they can teach it. [name] is a common skill's
 * key ("@swimming", said in the app's language) or a name a member added ("Guitar"), written once for everyone (see
 * [Skills.added]) so a skill is never spelt three ways.
 */
data class Skill(val name: String, val teaches: Boolean = false)

/** Someone found by a skill: their record, their name, and whether they can teach it. */
data class SkilledPerson(val personId: String, val name: String, val teaches: Boolean)

object Skills {
    /** At most this many skills a member lists (the database rules agree). */
    const val MOST = 20

    /** Shortest and longest name of a skill a member adds (the database rules agree). */
    const val SHORTEST = 2
    const val LONGEST = 40

    /** The common skills offered from the start, as keys (said through R.string.skill_<key>). Short, on purpose. */
    val COMMON = listOf(
        "braille", "sign_language", "teaching", "music", "singing", "art", "design", "photography", "writing", "translation",
        "computers", "driving", "swimming", "sports", "cooking", "sewing", "first_aid", "public_speaking", "organising_events",
        "fundraising", "accounting", "counselling"
    ).map { "@$it" }

    /**
     * A name a member typed, as kept: spaces tidied, and if it is a common skill or one already added, written that way
     * ("swimming" is the common "@swimming"; "guitar" is the "Guitar" someone added first). [shown] gives a skill's words.
     */
    fun added(typed: String, known: List<String>, shown: (String) -> String): String {
        val clean = typed.trim().replace(Regex("\\s+"), " ")
        return known.firstOrNull { shown(it).equals(clean, ignoreCase = true) } ?: clean
    }

    /** Whether [typed] can be added as a new skill: of a fitting length, and not one already known. */
    fun canAdd(typed: String, known: List<String>, shown: (String) -> String): Boolean {
        val clean = typed.trim().replace(Regex("\\s+"), " ")
        return clean.length in SHORTEST..LONGEST && '/' !in clean && known.none { shown(it).equals(clean, ignoreCase = true) }
    }

    /** One's list with [skill] added, or its "can teach" changed if already there; at most [MOST]. */
    fun with(list: List<Skill>, skill: Skill): List<Skill> =
        if (list.any { it.name == skill.name }) list.map { if (it.name == skill.name) skill else it }
        else (list + skill).take(MOST)
}

/**
 * Skills in the database: organizations/{org}/skills/{person} (a member's list, see the rules) and
 * organizations/{org}/skillNames/{name in lower case} (names members added, for everyone's suggestions).
 */
class SkillsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun skills(orgId: String) = db.collection("organizations/$orgId/skills")
    private fun names(orgId: String) = db.collection("organizations/$orgId/skillNames")

    /** A member's skills, live (none when they have listed none). */
    fun watch(orgId: String, personId: String): Flow<Result<List<Skill>>> =
        skills(orgId).document(personId).watch { doc ->
            (doc.get("list") as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let { m ->
                (m["name"] as? String)?.let { name -> Skill(name, m["teaches"] == true) }
            } }
        }

    /** The names members have added, live, for suggestions as one types. */
    fun watchNames(orgId: String): Flow<Result<List<String>>> =
        names(orgId).watch { snapshot -> snapshot.documents.mapNotNull { it.getString("name") }.sortedBy { it.lowercase() } }

    /** Whether every member may search skills (else only those who see people's details), live. */
    fun watchOpenToAll(orgId: String): Flow<Result<Boolean>> =
        db.document("organizations/$orgId/settings/skills").watch { it.getBoolean("everyone") == true }

    /**
     * Saves [personId]'s skills under [recordName] (their name as the record has it; the rules check it). A name not
     * common nor added before is added to everyone's suggestions first, so the next one finds it.
     */
    suspend fun save(orgId: String, personId: String, recordName: String, list: List<Skill>, actor: Actor): ActionResult = try {
        list.map { it.name }.filter { !it.startsWith("@") }.forEach { name ->
            val named = names(orgId).document(name.lowercase())
            if (!named.get(Source.SERVER).await().exists()) named.set(mapOf("name" to name)).await()
        }
        skills(orgId).document(personId).set(mapOf(
            "list" to list.map { mapOf("name" to it.name, "teaches" to it.teaches) },
            "names" to list.map { it.name },
            "name" to recordName,
            "updatedBy" to actor.uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Everyone who listed [skill], by name; those who can teach it first. */
    suspend fun find(orgId: String, skill: String): Result<List<SkilledPerson>> = runCatching {
        skills(orgId).whereArrayContains("names", skill).get(Source.SERVER).await().documents.map { doc ->
            val teaches = (doc.get("list") as? List<*>).orEmpty().any { (it as? Map<*, *>)?.let { m -> m["name"] == skill && m["teaches"] == true } == true }
            SkilledPerson(doc.id, doc.getString("name").orEmpty(), teaches)
        }.sortedWith(compareBy({ !it.teaches }, { it.name.lowercase() }))
    }

    /** Lets every member search skills, or only those who see people's details. */
    suspend fun openToAll(orgId: String, everyone: Boolean, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/settings/skills")
            .set(mapOf("everyone" to everyone, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}
