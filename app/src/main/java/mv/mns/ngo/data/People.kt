package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignInInput

/**
 * One entry in the organisation's members register (organizations/{org}/people/{id}). This is the
 * register of the organisation's members, which is separate from who may use the app. Entries are
 * never deleted: a former member is kept with [current] false.
 */
data class Person(
    val id: String,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val note: String = "",
    val current: Boolean = true
)

/** Checks for the member form. Returns a text resource, or null when fine. */
object PersonInput {
    fun nameProblem(name: String): Int? = if (name.isBlank()) R.string.error_member_name_missing else null

    /** The email is optional; when given, it must look like one. */
    fun emailProblem(email: String): Int? = if (email.isBlank()) null else SignInInput.emailProblem(email)

    /** Current members first, then by name, so the register reads like a list on paper. */
    fun sorted(list: List<Person>): List<Person> =
        list.sortedWith(compareByDescending<Person> { it.current }.thenBy { it.name.lowercase() })

    /** Members whose name contains [query], ignoring case and spaces around it. */
    fun matching(list: List<Person>, query: String): List<Person> =
        query.trim().let { q -> if (q.isEmpty()) list else list.filter { it.name.contains(q, ignoreCase = true) } }
}

/**
 * Reads and saves the members register. The database rules decide: people.view (or people.edit)
 * to read, people.edit to add or change, a name and a known status on every record, and the
 * person and time of each change. Every change is also written to the activity history.
 */
class PeopleSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    suspend fun list(orgId: String): Result<List<Person>> = runCatching {
        PersonInput.sorted(
            db.collection("organizations/$orgId/people").get(Source.SERVER).await().documents.map {
                Person(
                    id = it.id,
                    name = it.getString("name").orEmpty(),
                    phone = it.getString("phone").orEmpty(),
                    email = it.getString("email").orEmpty(),
                    note = it.getString("note").orEmpty(),
                    current = it.getString("status") != "archived"
                )
            }
        )
    }

    /** Adds a member ([Person.id] empty) or changes one, together with a history entry. */
    suspend fun save(orgId: String, person: Person, actor: Actor): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val people = db.collection("organizations/$orgId/people")
        val ref = if (person.id.isEmpty()) people.document() else people.document(person.id)
        val name = person.name.trim()
        db.batch()
            .set(ref, mapOf(
                "name" to name,
                "phone" to person.phone.trim(),
                "email" to SignInInput.cleanEmail(person.email),
                "note" to person.note.trim(),
                "status" to if (person.current) "active" else "archived",
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", if (person.id.isEmpty()) "member.added" else "member.changed", name))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}
