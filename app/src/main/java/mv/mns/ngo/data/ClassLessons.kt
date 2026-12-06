package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.util.UUID

/**
 * A lesson's notes, written by the class's teacher (or those who look after it) for its students to read (owner,
 * 2026-12-06: "the teacher can give the lessons, the lesson notes, so that the student can read it"): its [title], the
 * day it is for ([date]), its [text] (one paragraph a line, phone numbers, emails and links tapped as in notes), and
 * whether students read it yet ([shared]: a teacher may prepare it before the day). [byName] wrote it.
 */
data class ClassLesson(
    val id: String,
    val title: String,
    val date: String,
    val text: String,
    val shared: Boolean = true,
    val byName: String = "",
    val byEmail: String = ""
) {
    companion object {
        fun newId(): String = "les" + UUID.randomUUID().toString().replace("-", "").take(10)

        /** Newest day first; on one day, by title. */
        val ORDER: Comparator<ClassLesson> = compareByDescending<ClassLesson> { it.date }.thenBy { it.title.lowercase() }

        /** What stops it being saved, or null. */
        fun problem(l: ClassLesson): Int? = when {
            l.title.isBlank() -> R.string.lesson_error_title
            l.text.isBlank() -> R.string.lesson_error_text
            else -> null
        }
    }
}

/** Kept as organizations/{org}/classes/{class}/lessons/{lesson}; the database rules say who reads and writes. */
class LessonsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun lessons(orgId: String, classId: String) = db.collection("organizations/$orgId/classes/$classId/lessons")

    /** The lessons: all of them, or ([sharedOnly], for a student) those students read. */
    fun watch(orgId: String, classId: String, sharedOnly: Boolean): Flow<Result<List<ClassLesson>>> =
        (if (sharedOnly) lessons(orgId, classId).whereEqualTo("shared", true) else lessons(orgId, classId)).watch { s ->
            s.documents.map { read(it.id, it.data.orEmpty()) }.sortedWith(ClassLesson.ORDER)
        }

    suspend fun save(orgId: String, classId: String, l: ClassLesson, actor: Actor): ActionResult = attempt(orgId, actor) {
        lessons(orgId, classId).document(l.id).set(write(l) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    }

    suspend fun remove(orgId: String, classId: String, l: ClassLesson, actor: Actor): ActionResult = attempt(orgId, actor) {
        lessons(orgId, classId).document(l.id).delete().await()
        ActionResult.Done
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(l: ClassLesson): Map<String, Any> = mapOf("title" to l.title.trim(), "date" to l.date, "text" to l.text.trim(),
            "shared" to l.shared, "byName" to l.byName, "byEmail" to l.byEmail)

        fun read(id: String, d: Map<String, Any?>): ClassLesson = ClassLesson(id, d["title"] as? String ?: "", d["date"] as? String ?: "",
            d["text"] as? String ?: "", d["shared"] as? Boolean ?: true, d["byName"] as? String ?: "", d["byEmail"] as? String ?: "")
    }
}
