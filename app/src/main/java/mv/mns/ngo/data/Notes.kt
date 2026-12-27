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
 * in that group. A note may be for a meeting, so it is found with it. Kept at organizations/{org}/myNotes/{note} (with
 * the writer's email) and organizations/{org}/groups/{group}/notes/{note}. A group's notes are its quiet posts, shown
 * with its notices (owner, 2026-12-05: one place per group): everyone in the group changes them, paragraph by
 * paragraph, each change kept with who made it and when (…/notes/{note}/changes); only the writer removes one.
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
    val changedOn: String = "",
    /** Who changed it last ("" when only its writer has). */
    val changedByName: String = "",
    /** The group it was shared from, said with it ("" for one written here). */
    val sharedFrom: String = "",
    /** The bringing-in it came with, from a file ("" written here), so one bringing-in can be undone. */
    val importId: String = "",
    /**
     * When it was written, to the minute (milliseconds; owner, 2026-12-16: a group's posts in the order they were posted,
     * with the time); 0 for one written before this was kept, or brought in from a file (its day alone is known).
     */
    val writtenAt: Long = 0
) {
    companion object {
        fun newId(): String = FirebaseFirestore.getInstance().collection("x").document().id

        /** The newest first: by the day last changed or written, then by title. */
        val ORDER: Comparator<Note> = compareByDescending<Note> { it.changedOn.ifEmpty { it.writtenOn } }.thenBy { it.title.lowercase() }
    }
}

/** One change to a group's note: by whom, on which day, the text before and after. */
data class NoteChange(val by: String, val on: String, val before: String, val after: String, val at: Long)

/** Someone who has seen a group's note: [at] in milliseconds (0 while the server has not said yet). */
data class NoteSeen(val email: String, val name: String, val at: Long)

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
        group(orgId, groupId).watch { s -> s.documents.map { read(it.id, groupId,
            it.getData(com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()) }.sortedWith(Note.ORDER) }

    /**
     * A note written ([isNew]) or changed; the writer stays the one who wrote it. A group's note changed ([before]: as it
     * was) keeps the change with who made it ([name]) and when.
     */
    suspend fun save(orgId: String, n: Note, isNew: Boolean, actor: Actor, before: Note? = null, name: String = ""): ActionResult = attempt(orgId, actor) {
        val doc = place(orgId, n).document(n.id)
        // Written now: the time from the database's own clock, the same on every phone.
        if (isNew) doc.set(write(n) + stamp(actor) + ("writtenAt" to FieldValue.serverTimestamp())).await()
        else db.batch().apply {
            update(doc, write(n) - "author" - "writtenOn" + stamp(actor))
            if (n.groupId.isNotEmpty() && before != null && before.text != n.text.trim()) set(doc.collection("changes").document(),
                mapOf("byEmail" to actor.email, "byName" to name, "on" to n.changedOn, "before" to before.text, "after" to n.text.trim(),
                    "at" to FieldValue.serverTimestamp()))
        }.commit().await()
        ActionResult.Done
    }

    /**
     * A change to the note's text made on the text as it is now on the server ([change] gives the new text, or null when
     * the part being changed was changed by someone else meanwhile: then nothing is saved). A group's note keeps the
     * change with who made it and when.
     */
    suspend fun changeText(orgId: String, n: Note, actor: Actor, name: String, today: String, change: (String) -> String?): ActionResult =
        attempt(orgId, actor) {
            val doc = place(orgId, n).document(n.id)
            val changed = db.runTransaction { t ->
                val now = t.get(doc)
                if (!now.exists()) return@runTransaction R.string.removed_elsewhere
                val before = now.getString("text").orEmpty()
                val after = change(before) ?: return@runTransaction R.string.note_changed_meanwhile
                if (after.isBlank() && now.getString("title").isNullOrBlank()) return@runTransaction R.string.note_error_empty
                t.update(doc, mapOf("text" to after.trim(), "changedOn" to today, "changedByName" to name) + stamp(actor))
                if (n.groupId.isNotEmpty()) t.set(doc.collection("changes").document(), mapOf("byEmail" to actor.email, "byName" to name,
                    "on" to today, "before" to before, "after" to after.trim(), "at" to FieldValue.serverTimestamp()))
                null
            }.await()
            changed?.let { ActionResult.Problem(it) } ?: ActionResult.Done
        }

    /**
     * Marks a group's note seen by [actor] ([name] as said to the others), once (owner, 2026-12-06: "seen by this many
     * people, and when"); its writer is not counted.
     */
    suspend fun markSeen(orgId: String, n: Note, actor: Actor, name: String) {
        if (n.groupId.isEmpty() || n.author == actor.email) return
        runCatching {
            val doc = place(orgId, n).document(n.id).collection("reads").document(actor.email)
            if (!doc.get().await().exists()) doc.set(mapOf("name" to name, "at" to FieldValue.serverTimestamp())).await()
        }
    }

    /** Who has seen a group's note and when, the first first. */
    fun watchSeen(orgId: String, n: Note): Flow<Result<List<NoteSeen>>> =
        place(orgId, n).document(n.id).collection("reads").watch { s ->
            s.documents.map { d -> NoteSeen(d.id, d.getString("name").orEmpty(), d.getTimestamp("at")?.toDate()?.time ?: 0L) }.sortedBy { it.at }
        }

    /** The changes made to a group's note, newest first. */
    fun watchChanges(orgId: String, n: Note): Flow<Result<List<NoteChange>>> =
        place(orgId, n).document(n.id).collection("changes").watch { s ->
            s.documents.map { d -> NoteChange(d.getString("byName").orEmpty().ifBlank { d.getString("byEmail").orEmpty() }, d.getString("on").orEmpty(),
                d.getString("before").orEmpty(), d.getString("after").orEmpty(), d.getTimestamp("at")?.seconds ?: 0L) }
                .sortedByDescending { it.at }
        }

    /** A copy of the note given to another group ([to]), said as shared from [fromName]. */
    suspend fun shareTo(orgId: String, n: Note, to: String, fromName: String, actor: Actor, name: String, today: String): ActionResult =
        save(orgId, n.copy(id = Note.newId(), groupId = to, author = actor.email, authorName = name, writtenOn = today, changedOn = "",
            changedByName = "", sharedFrom = fromName, meetingGroup = "", meetingId = "", meetingName = ""), isNew = true, actor = actor)

    /**
     * Posts read from a file ([PostsImport]) brought into a group as its quiet posts, each with its own day and writer as
     * written, all marked with one [importId] (in batches of 400, as one write may hold no more than 500).
     */
    suspend fun bringIn(orgId: String, groupId: String, posts: List<PostsImport.Post>, importId: String, actor: Actor, myName: String,
                        today: String): ActionResult = attempt(orgId, actor) {
        posts.chunked(400).forEach { part ->
            db.batch().apply {
                part.forEach { p ->
                    set(group(orgId, groupId).document(Note.newId()), write(Note("", p.title, p.text, groupId, actor.email, p.writer.ifBlank { myName },
                        writtenOn = p.date.ifEmpty { today }, importId = importId)) + stamp(actor))
                }
            }.commit().await()
        }
        ActionResult.Done
    }

    /** One bringing-in undone: the posts it brought into [groupId] taken out (only one's own, as the rules allow). */
    suspend fun undoBringIn(orgId: String, groupId: String, importId: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        val docs = group(orgId, groupId).whereEqualTo("importId", importId).whereEqualTo("author", actor.email).get(Source.SERVER).await().documents
        docs.chunked(400).forEach { part -> db.batch().apply { part.forEach { delete(it.reference) } }.commit().await() }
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
            "writtenOn" to n.writtenOn, "changedOn" to n.changedOn, "changedByName" to n.changedByName, "sharedFrom" to n.sharedFrom, "importId" to n.importId
        )

        fun read(id: String, groupId: String, d: Map<String, Any?>): Note {
            fun s(k: String) = d[k] as? String ?: ""
            return Note(id, s("title"), s("text"), groupId, s("author"), s("authorName"), s("meetingGroup"), s("meetingId"), s("meetingName"),
                s("writtenOn"), s("changedOn"), s("changedByName"), s("sharedFrom"), s("importId"),
                writtenAt = (d["writtenAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L)
        }
    }
}

/** The first words of [line], up to about [most] letters, with "…" when cut; whole words only. */
fun firstWords(line: String, most: Int = 50): String {
    val text = line.trim()
    if (text.length <= most) return text
    val start = text.take(most + 1)
    // Cut at the last space within reach; a line without one is cut at [most] letters.
    val cut = if (' ' in start) start.substringBeforeLast(' ').trim() else text.take(most)
    return cut.trimEnd(',', '.', '،', ';', ':') + "…"
}
