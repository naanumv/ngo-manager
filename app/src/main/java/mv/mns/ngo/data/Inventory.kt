package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R

/**
 * Inventory (owner, 2026-12-28): the things an organisation has besides money, of any kind (T-shirts, white canes,
 * laptops, phones...), how many each holder keeps, and every movement. Holders are members (their record's id, as
 * linked to their sign-in through selfLinks) or a place or someone outside, kept by name under a key of its own
 * ([Thing.OTHER]). One record per thing, its movements beside it in organizations/{org}/inventoryMoves, so an activity,
 * a donor or a holder's own page reads the same data rather than a copy.
 */
data class Thing(
    val id: String,
    val name: String,
    /** Kept one by one, such as a laptop: at most one, with its own number ([serial]). */
    val single: Boolean = false,
    /** What one is called when counted ("pieces", "boxes"); "" for plain numbers. */
    val unit: String = "",
    val serial: String = "",
    val note: String = "",
    /** How many each holder keeps (holder key to number), never below one: a holder with none is not listed. */
    val counts: Map<String, Int> = emptyMap(),
    /** Each holder's name as it was when they were given it (members' names are read from their records when known). */
    val names: Map<String, String> = emptyMap()
) {
    val total: Int get() = counts.values.sum()

    companion object {
        /** A holder who is not a member: a place (an office, a store) or someone outside, kept by name. */
        const val OTHER = "x:"
        fun otherKey(name: String): String = OTHER + name.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').take(60)
    }
}

/**
 * One movement of a thing: [kind] is one of [RECEIVED] (into [to], from [source]: a donor, a shop, a Finance entry),
 * [GIVEN] (out of [from], to [recipient]: a member, a person, or at an [activity]), [PASSED] (from one holder to
 * another), [LOST] (lost, damaged or used up, out of [from]) or [COUNTED] (a holder's count put right, [count] being
 * the number they now have).
 */
data class ThingMove(
    val id: String,
    val item: String,
    val itemName: String,
    val kind: String,
    val count: Int,
    val date: String,
    val from: String = "",
    val fromName: String = "",
    val to: String = "",
    val toName: String = "",
    /** Who received it, when given out: a member's record id ("" for someone typed) and the name. */
    val recipient: String = "",
    val recipientName: String = "",
    /** Where it came from, when received: a donor, a shop... in words; and the Finance entry it was bought with. */
    val source: String = "",
    val entry: String = "",
    val activity: String = "",
    val activityName: String = "",
    val note: String = "",
    val byName: String = ""
) {
    companion object {
        const val RECEIVED = "received"
        const val GIVEN = "given"
        const val PASSED = "passed"
        const val LOST = "lost"
        const val COUNTED = "counted"
        /** What a holder records themselves (owner, 2026-12-28, choice A): only out of what they hold. */
        val BY_HOLDERS = listOf(GIVEN, PASSED, LOST)
    }
}

/** What a movement does to the counts, checked before it is saved (and again by the database rules). */
object InventoryRules {
    /** The reason [move] cannot be made on [thing] (a text resource), or null when it can. */
    fun problem(thing: Thing, move: ThingMove): Int? {
        val held = thing.counts[move.from] ?: 0
        return when {
            move.kind == ThingMove.COUNTED && move.count < 0 -> R.string.inventory_count_wrong
            move.kind != ThingMove.COUNTED && move.count <= 0 -> R.string.inventory_count_wrong
            move.count > MOST -> R.string.inventory_count_wrong
            move.kind == ThingMove.RECEIVED && move.to.isBlank() -> R.string.inventory_holder_needed
            move.kind == ThingMove.PASSED && (move.to.isBlank() || move.to == move.from) -> R.string.inventory_holder_needed
            move.kind in listOf(ThingMove.GIVEN, ThingMove.PASSED, ThingMove.LOST, ThingMove.COUNTED) && move.from.isBlank() -> R.string.inventory_holder_needed
            move.kind in listOf(ThingMove.GIVEN, ThingMove.PASSED, ThingMove.LOST) && move.count > held -> R.string.inventory_more_than_held
            thing.single && after(thing, move).total > 1 -> R.string.inventory_single_one
            else -> null
        }
    }

    /** [thing] once [move] is made: counts changed, a holder left with none taken off, a new holder named. */
    fun after(thing: Thing, move: ThingMove): Thing {
        val counts = thing.counts.toMutableMap()
        val names = thing.names.toMutableMap()
        fun add(key: String, n: Int, name: String) {
            val now = (counts[key] ?: 0) + n
            if (now > 0) { counts[key] = now; if (name.isNotBlank() && key !in names) names[key] = name.trim() } else { counts.remove(key); names.remove(key) }
        }
        when (move.kind) {
            ThingMove.RECEIVED -> add(move.to, move.count, move.toName)
            ThingMove.GIVEN, ThingMove.LOST -> add(move.from, -move.count, move.fromName)
            ThingMove.PASSED -> { add(move.from, -move.count, move.fromName); add(move.to, move.count, move.toName) }
            ThingMove.COUNTED -> add(move.from, move.count - (counts[move.from] ?: 0), move.fromName)
        }
        return thing.copy(counts = counts, names = names)
    }

    /** What [holder] keeps, thing by thing, for their own page. */
    fun heldBy(things: List<Thing>, holder: String): List<Pair<Thing, Int>> =
        things.mapNotNull { t -> t.counts[holder]?.takeIf { it > 0 }?.let { t to it } }.sortedBy { it.first.name.lowercase() }

    /** The most of one thing in one movement (the rules check the same). */
    const val MOST = 1_000_000
}

class InventorySource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun things(orgId: String) = db.collection("organizations/$orgId/inventory")
    private fun moves(orgId: String) = db.collection("organizations/$orgId/inventoryMoves")

    /** Every thing (those who may see Inventory). */
    fun watchAll(orgId: String): Flow<Result<List<Thing>>> = things(orgId).watch { s -> s.documents.map { thingOf(it.id, it.data.orEmpty()) }.sortedBy { it.name.lowercase() } }

    /** What [holder] (one's member record) keeps, for a holder without the right to see all of Inventory. */
    fun watchHeld(orgId: String, holder: String): Flow<Result<List<Thing>>> =
        things(orgId).whereArrayContains("holderKeys", holder).watch { s -> s.documents.map { thingOf(it.id, it.data.orEmpty()) }.sortedBy { it.name.lowercase() } }

    /** A thing's movements, newest first; [holder]: only those out of or into that holder (a holder's own view). */
    fun watchMoves(orgId: String, item: String, holder: String? = null): Flow<Result<List<ThingMove>>> =
        (if (holder == null) moves(orgId).whereEqualTo("item", item) else moves(orgId).whereEqualTo("item", item).whereEqualTo("from", holder))
            .watch { s -> s.documents.map { moveOf(it.id, it.data.orEmpty()) }.sortedWith(compareByDescending<ThingMove> { it.date }.thenByDescending { it.id }) }

    /** What was given out at an activity, for its page. */
    fun watchAtActivity(orgId: String, activity: String): Flow<Result<List<ThingMove>>> =
        moves(orgId).whereEqualTo("activity", activity).watch { s -> s.documents.map { moveOf(it.id, it.data.orEmpty()) } }

    /** Adds a thing or changes its name, unit, number and note (never its counts: those change only by movements). */
    suspend fun save(orgId: String, thing: Thing, actor: Actor): ActionResult = attempt(orgId, actor) {
        val ref = if (thing.id.isEmpty()) things(orgId).document() else things(orgId).document(thing.id)
        val fields = hashMapOf<String, Any>("name" to thing.name.trim(), "single" to thing.single, "unit" to thing.unit.trim(),
            "serial" to thing.serial.trim(), "note" to thing.note.trim(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        if (thing.id.isEmpty()) fields += mapOf("counts" to emptyMap<String, Int>(), "names" to emptyMap<String, String>(),
            "holderKeys" to emptyList<String>(), "total" to 0, "lastMove" to "")
        db.batch().apply {
            set(ref, fields, com.google.firebase.firestore.SetOptions.merge())
            set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", if (thing.id.isEmpty()) "inventory.added" else "inventory.changed", thing.name.trim()))
        }.commit().await()
        ActionResult.Done
    }

    /**
     * Records [move] and the counts it leaves, together and against the thing as it is now (two people recording at
     * once cannot both give out the same T-shirts).
     */
    suspend fun record(orgId: String, move: ThingMove, actor: Actor): ActionResult = attempt(orgId, actor) {
        val thingRef = things(orgId).document(move.item)
        val moveRef = moves(orgId).document()
        val log = db.collection("organizations/$orgId/auditLog").document()
        val problem = db.runTransaction { t ->
            val now = t.get(thingRef).let { d -> thingOf(d.id, d.data ?: return@runTransaction R.string.inventory_gone) }
            InventoryRules.problem(now, move)?.let { return@runTransaction it }
            val after = InventoryRules.after(now, move)
            t.update(thingRef, mapOf("counts" to after.counts, "names" to after.names, "holderKeys" to after.counts.keys.sorted(),
                "total" to after.total, "lastMove" to moveRef.id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            t.set(moveRef, hashMapOf<String, Any>("item" to move.item, "itemName" to now.name, "kind" to move.kind, "count" to move.count,
                "date" to move.date, "from" to move.from, "fromName" to move.fromName.trim(), "to" to move.to, "toName" to move.toName.trim(),
                "recipient" to move.recipient, "recipientName" to move.recipientName.trim(), "source" to move.source.trim(),
                "entry" to move.entry, "activity" to move.activity, "activityName" to move.activityName.trim(), "note" to move.note.trim(),
                "byName" to move.byName.trim(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            t.set(log, historyEntry(actor, "member", "inventory.moved", "${now.name}: ${move.count}"))
            null
        }.await()
        problem?.let { ActionResult.Problem(it) } ?: ActionResult.Done
    }

    private fun thingOf(id: String, d: Map<String, Any?>) = Thing(
        id = id, name = d["name"] as? String ?: "", single = d["single"] as? Boolean ?: false, unit = d["unit"] as? String ?: "",
        serial = d["serial"] as? String ?: "", note = d["note"] as? String ?: "",
        counts = (d["counts"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toInt()?.takeIf { it > 0 }?.let { key to it } } }.toMap(),
        names = (d["names"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? String)?.let { key to it } } }.toMap())

    private fun moveOf(id: String, d: Map<String, Any?>) = ThingMove(
        id = id, item = d["item"] as? String ?: "", itemName = d["itemName"] as? String ?: "", kind = d["kind"] as? String ?: "",
        count = (d["count"] as? Number)?.toInt() ?: 0, date = d["date"] as? String ?: "", from = d["from"] as? String ?: "",
        fromName = d["fromName"] as? String ?: "", to = d["to"] as? String ?: "", toName = d["toName"] as? String ?: "",
        recipient = d["recipient"] as? String ?: "", recipientName = d["recipientName"] as? String ?: "", source = d["source"] as? String ?: "",
        entry = d["entry"] as? String ?: "", activity = d["activity"] as? String ?: "", activityName = d["activityName"] as? String ?: "",
        note = d["note"] as? String ?: "", byName = d["byName"] as? String ?: "")

    private suspend fun attempt(orgId: String, actor: Actor, block: suspend () -> ActionResult): ActionResult = try {
        block()
    } catch (e: Exception) {
        ActionResult.Problem(messageForDatabaseError(e))
    }
}
