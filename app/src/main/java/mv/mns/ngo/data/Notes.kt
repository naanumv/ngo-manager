package mv.mns.ngo.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R

/*
 * Notes (owner, 2026-11-12): "My notes", seen only by the one who writes them, and a group's notes, seen by everyone
 * in that group. A note may be for a meeting, so it is found with it. Only its writer changes or removes a note. Kept
 * at organizations/{org}/myNotes/{note} (with the writer's email) and organizations/{org}/groups/{group}/notes/{note}.
 */

/**
 * One note. [groupId]: the group it is shared with, or "" for the writer's own. [meetingGroup] and [meetingId]: the
 * meeting it is for ("" when none), with [meetingName] said as "3, 20 Nov 2026, Board meeting".
 */
data class Note(
    val id: String,
    val title: String,
    val text: String,
    val groupId: String = "",
    val author: String = "",
    val authorName: String = "",
    val meetingGroup: String = "",
    val meetingId: String = "",
    val meetingName: String = "",
    val writtenOn: String = "",
    val changedOn: String = ""
) {
    companion object {
        fun newId(): String = FirebaseFirestore.getInstance().collection("x").document().id

        /** The newest first: by the day last changed or written, then by title. */
        val ORDER: Comparator<Note> = compareByDescending<Note> { it.changedOn.ifEmpty { it.writtenOn } }.thenBy { it.title.lowercase() }
    }
}

/** Checks for the note form; a text resource, or null when fine. */
object NoteInput {
    fun problem(title: String, text: String): Int? = if (title.isBlank() && text.isBlank()) R.string.note_error_empty else null
}

class NotesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun mine(orgId: String) = db.collection("organizations/$orgId/myNotes")
    private fun group(orgId: String, groupId: String) = db.collection("organizations/$orgId/groups/$groupId/notes")
    private fun place(orgId: String, n: Note): CollectionReference = if (n.groupId.isEmpty()) mine(orgId) else group(orgId, n.groupId)

    /** [email]'s own notes (the rules let each read only their own, so the list asks for exactly those). */
    fun watchMine(orgId: String, email: String): Flow<Result<List<Note>>> =
        mine(orgId).whereEqualTo("author", email).watch { s -> s.documents.map { read(it.id, "", it.data.orEmpty()) }.sortedWith(Note.ORDER) }

    /** The notes of [groupId], for those in it. */
    fun watchGroup(orgId: String, groupId: String): Flow<Result<List<Note>>> =
        group(orgId, groupId).watch { s -> s.documents.map { read(it.id, groupId, it.data.orEmpty()) }.sortedWith(Note.ORDER) }

    /** A note written ([isNew]) or changed; the writer stays the one who wrote it. */
    suspend fun save(orgId: String, n: Note, isNew: Boolean, actor: Actor): ActionResult = attempt(orgId, actor) {
        val doc = place(orgId, n).document(n.id)
        if (isNew) doc.set(write(n) + stamp(actor)).await() else doc.update(write(n) - "author" - "writtenOn" + stamp(actor)).await()
        ActionResult.Done
    }

    suspend fun remove(orgId: String, n: Note, actor: Actor): ActionResult = attempt(orgId, actor) {
        place(orgId, n).document(n.id).delete().await()
        ActionResult.Done
    }

    private fun stamp(actor: Actor): Map<String, Any> = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(n: Note): Map<String, Any> = mapOf(
            "title" to n.title.trim(), "text" to n.text.trim(), "author" to n.author, "authorName" to n.authorName,
            "meetingGroup" to n.meetingGroup, "meetingId" to n.meetingId, "meetingName" to n.meetingName,
            "writtenOn" to n.writtenOn, "changedOn" to n.changedOn
        )

        fun read(id: String, groupId: String, d: Map<String, Any?>): Note {
            fun s(k: String) = d[k] as? String ?: ""
            return Note(id, s("title"), s("text"), groupId, s("author"), s("authorName"), s("meetingGroup"), s("meetingId"), s("meetingName"),
                s("writtenOn"), s("changedOn"))
        }
    }
}
