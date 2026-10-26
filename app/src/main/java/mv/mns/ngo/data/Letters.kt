package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * How the organisation's letters look (settings/letters), set by those who manage it: the lines at
 * the top (name, address, contact), the closing words, and which positions sign (their holders'
 * names are filled in when a letter is made).
 */
data class LetterSettings(
    val heading: String = "",
    val closing: String = "",
    val signers: List<String> = emptyList()
)

/** A letter issued about a member: its number, what it was about, and its words as issued. */
data class Letter(val id: String, val number: String, val memberId: String, val memberName: String, val about: String, val text: String, val issuedOn: String)

/**
 * Reference letters (organizations/{org}/letters/{letter}): made from a member's service record,
 * numbered one after another ("2026/7"), kept as issued and never changed, each in the history.
 */
class LettersSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun settings(orgId: String) = db.document("organizations/$orgId/settings/letters")
    private fun counter(orgId: String) = db.document("organizations/$orgId/settings/letterCounter")
    private fun letters(orgId: String) = db.collection("organizations/$orgId/letters")

    fun watchSettings(orgId: String): Flow<Result<LetterSettings>> = settings(orgId).watch { s ->
        LetterSettings(s.getString("heading").orEmpty(), s.getString("closing").orEmpty(),
            (s.get("signers") as? List<*>).orEmpty().filterIsInstance<String>())
    }

    suspend fun saveSettings(orgId: String, value: LetterSettings, actor: Actor): ActionResult = try {
        settings(orgId).set(mapOf("heading" to value.heading, "closing" to value.closing, "signers" to value.signers,
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** The letters issued about [memberId], newest first. */
    fun watchFor(orgId: String, memberId: String): Flow<Result<List<Letter>>> =
        letters(orgId).whereEqualTo("memberId", memberId).watch { snapshot ->
            snapshot.documents.map { d ->
                Letter(d.id, d.getString("number").orEmpty(), memberId, d.getString("memberName").orEmpty(), d.getString("about").orEmpty(),
                    d.getString("text").orEmpty(), d.getString("issuedOn").orEmpty())
            }.sortedByDescending { it.issuedOn + it.number.padStart(12, '0') }
        }

    /**
     * Issues a letter: takes the next number (this year and a count that never repeats, "2026/7"),
     * keeps the letter as issued, and writes the history, all at once. Returns the letter, or why not.
     */
    suspend fun issue(orgId: String, member: Person, about: String, text: String, today: String, actor: Actor): Result<Letter> = runCatching {
        val ref = letters(orgId).document()
        db.runTransaction { tx ->
            val next = tx.get(counter(orgId)).getLong("next") ?: 1L
            val number = today.take(4) + "/" + next
            tx.set(counter(orgId), mapOf("next" to next + 1, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            tx.set(ref, mapOf("number" to number, "memberId" to member.id, "memberName" to member.name, "about" to about, "text" to text,
                "issuedOn" to today, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            tx.set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "letter.issued", member.name, listOf(number)))
            Letter(ref.id, number, member.id, member.name, about, text, today)
        }.await()
    }
}
