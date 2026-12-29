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
    val names: Map<String, String> = emptyMap(),
    /**
     * The sizes or kinds it comes in, in their order ("Small", "Medium"...; owner, 2026-12-28: one thing in one record,
     * every size kept right), or none. With sizes, [counts] stays each holder's total and [bySize] splits it.
     */
    val sizes: List<String> = emptyList(),
    /** Holder key to size to number, for a thing with [sizes]; never below one, as [counts]. */
    val bySize: Map<String, Map<String, Int>> = emptyMap()
) {
    val total: Int get() = counts.values.sum()

    /** How many [holder] keeps, of [size] when it has sizes. */
    fun heldOf(holder: String, size: String = ""): Int =
        if (sizes.isEmpty() || size.isEmpty()) counts[holder] ?: 0 else bySize[holder]?.get(size) ?: 0

    /** How many there are of each size, all holders together, in the sizes' order (sizes with none included). */
    fun sizeTotals(): List<Pair<String, Int>> = sizes.map { s -> s to bySize.values.sumOf { it[s] ?: 0 } }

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
    val byName: String = "",
    /** Which size, for a thing with sizes; "" otherwise. */
    val size: String = ""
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
    const val SHOW_ALL = "all"
    const val SHOW_SINGLE = "single"
    const val SHOW_COUNTED = "counted"
    const val SHOW_PEOPLE = "people"
    const val SHOW_PLACES = "places"

    /** Whether [t] is among those shown by [show]: kept one by one, counted together, kept by people, or in places. */
    fun shows(t: Thing, show: String): Boolean = when (show) {
        SHOW_SINGLE -> t.single
        SHOW_COUNTED -> !t.single
        SHOW_PEOPLE -> t.counts.keys.any { !it.startsWith(Thing.OTHER) }
        SHOW_PLACES -> t.counts.keys.any { it.startsWith(Thing.OTHER) }
        else -> true
    }

    /** The reason [move] cannot be made on [thing] (a text resource), or null when it can. */
    fun problem(thing: Thing, move: ThingMove): Int? {
        val held = thing.heldOf(move.from, move.size)
        return when {
            thing.sizes.isNotEmpty() && move.size !in thing.sizes -> R.string.inventory_size_needed
            thing.sizes.isEmpty() && move.size.isNotEmpty() -> R.string.inventory_size_needed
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
        val bySize = thing.bySize.mapValues { it.value.toMutableMap() }.toMutableMap()
        val sized = thing.sizes.isNotEmpty()
        fun add(key: String, n: Int, name: String) {
            val now = if (sized) {
                val split = bySize.getOrPut(key) { mutableMapOf() }
                val left = (split[move.size] ?: 0) + n
                if (left > 0) split[move.size] = left else split.remove(move.size)
                if (split.isEmpty()) bySize.remove(key)
                split.values.sum()
            } else (counts[key] ?: 0) + n
            if (now > 0) { counts[key] = now; if (name.isNotBlank() && key !in names) names[key] = name.trim() } else { counts.remove(key); names.remove(key) }
        }
        when (move.kind) {
            ThingMove.RECEIVED -> add(move.to, move.count, move.toName)
            ThingMove.GIVEN, ThingMove.LOST -> add(move.from, -move.count, move.fromName)
            ThingMove.PASSED -> { add(move.from, -move.count, move.fromName); add(move.to, move.count, move.toName) }
            ThingMove.COUNTED -> add(move.from, move.count - thing.heldOf(move.from, move.size), move.fromName)
        }
        return thing.copy(counts = counts, names = names, bySize = bySize)
    }

    /**
     * Why [changed] cannot be saved over [before] (a text resource), or null: a size can be added at any time, but one
     * still held cannot be taken away, and a thing already counted without sizes gets sizes only once none are left.
     */
    fun sizesProblem(before: Thing?, changed: Thing): Int? = when {
        changed.sizes.size > MOST_SIZES || changed.sizes.any { it.length > 40 } -> R.string.inventory_sizes_too_many
        changed.sizes.map { it.lowercase() }.distinct().size != changed.sizes.size -> R.string.inventory_sizes_twice
        before == null -> null
        // Sizes for what is already counted (owner, 2026-12-28: correct a record brought in): each keeper's sizes say
        // where all they keep is, no more and no less.
        before.sizes.isEmpty() && changed.sizes.isNotEmpty() && before.total > 0 && !splitsAll(before, changed) -> R.string.inventory_sizes_split_wrong
        before.sizeTotals().any { (s, n) -> n > 0 && s !in changed.sizes } -> R.string.inventory_size_in_use
        before.sizes.isNotEmpty() && changed.sizes.isEmpty() && before.total > 0 -> R.string.inventory_size_in_use
        else -> null
    }

    /** Whether [changed]'s sizes split exactly what each keeper of [before] keeps, among its own sizes only. */
    fun splitsAll(before: Thing, changed: Thing): Boolean =
        changed.bySize.keys == before.counts.keys && before.counts.all { (holder, n) ->
            val split = changed.bySize[holder].orEmpty()
            split.keys.all { it in changed.sizes } && split.values.all { it >= 0 } && split.values.sum() == n
        }

    /**
     * People to choose from, by name; two with the same name told apart (reviewer, 2026-12-28: an asset could go to the
     * wrong one) by what the organisation shows in its members list (a member number...), else when they joined.
     */
    fun personChoices(persons: List<Person>): List<Pair<String, String>> {
        val twice = persons.groupBy { it.name.trim().lowercase() }.filterValues { it.size > 1 }.keys
        return persons.sortedBy { it.name.lowercase() }.map { p ->
            val label = if (p.name.trim().lowercase() !in twice) p.name
            else (p.listValues.values.firstOrNull { it.toString().isNotBlank() }?.toString() ?: p.joinedOn.ifBlank { null })
                ?.let { "${p.name} ($it)" } ?: p.name
            p.id to label
        }
    }

    /** The names written for keepers (places, teams, or people not yet found in People), key to name, by name. */
    fun unlinked(things: List<Thing>): List<Pair<String, String>> =
        things.flatMap { t -> t.counts.keys.filter { it.startsWith(Thing.OTHER) }.map { it to (t.names[it] ?: it.removePrefix(Thing.OTHER)) } }
            .distinctBy { it.first }.sortedBy { it.second.lowercase() }

    /** [thing] with what [from] keeps moved to the person [to] (owner, 2026-12-28: the same person, never a new one). */
    fun linked(thing: Thing, from: String, to: String, toName: String): Thing {
        val n = thing.counts[from] ?: return thing
        val counts = thing.counts - from + (to to (thing.counts[to] ?: 0) + n)
        val names = thing.names - from + (to to toName.trim())
        val bySize = thing.bySize[from]?.let { split ->
            val mine = thing.bySize[to].orEmpty().toMutableMap()
            split.forEach { (size, k) -> mine[size] = (mine[size] ?: 0) + k }
            thing.bySize - from + (to to mine.toMap())
        } ?: thing.bySize
        return thing.copy(counts = counts, names = names, bySize = bySize)
    }

    /** The sizes written one on each line (or with commas), cleaned: no empty ones, each once, in the order written. */
    fun sizesOf(text: String): List<String> =
        text.split('\n', ',', '،').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    /** What [holder] keeps, thing by thing, for their own page. */
    fun heldBy(things: List<Thing>, holder: String): List<Pair<Thing, Int>> =
        things.mapNotNull { t -> t.counts[holder]?.takeIf { it > 0 }?.let { t to it } }.sortedBy { it.first.name.lowercase() }

    /** The most of one thing in one movement (the rules check the same). */
    const val MOST = 1_000_000
    /** The most sizes one thing has (the rules check the same). */
    const val MOST_SIZES = 50
}

class InventorySource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun things(orgId: String) = db.collection("organizations/$orgId/inventory")
    private fun moves(orgId: String) = db.collection("organizations/$orgId/inventoryMoves")
    private fun settingsDoc(orgId: String) = db.document("organizations/$orgId/settings/inventory")

    /**
     * Whether "Bring in earlier records" is offered (owner, 2026-12-28: turned on and off by those who run the
     * organisation, off by default, as the other tools' imports).
     */
    fun watchImportOn(orgId: String): Flow<Result<Boolean>> = settingsDoc(orgId).watch { it.getBoolean("importOn") == true }

    suspend fun saveImportOn(orgId: String, on: Boolean, actor: Actor): ActionResult = try {
        db.batch().apply {
            set(settingsDoc(orgId), mapOf("importOn" to on, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "settings", if (on) "inventory.import.on" else "inventory.import.off", ""))
        }.commit().await()
        ActionResult.Done
    } catch (e: Exception) { ActionResult.Problem(messageForDatabaseError(e)) }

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
    suspend fun save(orgId: String, thing: Thing, actor: Actor, adding: Boolean = thing.id.isEmpty(), splitBySize: Boolean = false): ActionResult = attempt(orgId, actor) {
        val ref = if (thing.id.isEmpty()) things(orgId).document() else things(orgId).document(thing.id)
        val fields = hashMapOf<String, Any>("name" to thing.name.trim(), "single" to thing.single, "unit" to thing.unit.trim(),
            "serial" to thing.serial.trim(), "note" to thing.note.trim(), "sizes" to thing.sizes,
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        // Sizes given to what was counted without them: where each keeper's pieces are, by size ([InventoryRules.splitsAll]).
        if (splitBySize) fields["bySize"] = thing.bySize.mapValues { (_, split) -> split.filterValues { it > 0 } }.filterValues { it.isNotEmpty() }
        if (adding) fields += mapOf("counts" to emptyMap<String, Int>(), "names" to emptyMap<String, String>(),
            "bySize" to emptyMap<String, Any>(), "holderKeys" to emptyList<String>(), "total" to 0, "lastMove" to "")
        db.batch().apply {
            set(ref, fields, com.google.firebase.firestore.SetOptions.merge())
            set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", if (adding) "inventory.added" else "inventory.changed", thing.name.trim()))
        }.commit().await()
        ActionResult.Done
    }

    /**
     * Makes the written keeper [from] the person [to] in every thing they keep (owner, 2026-12-28): what was brought in
     * under a short name ("Saddam") then belongs to the one person in People, who can record their own movements.
     * Each thing is changed against how it is now; the earlier movements keep the name they were recorded with.
     */
    suspend fun link(orgId: String, things: List<Thing>, from: String, fromName: String, to: String, toName: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        things.filter { from in it.counts }.forEach { t ->
            val ref = things(orgId).document(t.id)
            db.runTransaction { tr ->
                val now = tr.get(ref).let { d -> thingOf(d.id, d.data ?: return@runTransaction null) }
                val after = InventoryRules.linked(now, from, to, toName)
                tr.update(ref, mapOf("counts" to after.counts, "names" to after.names, "bySize" to after.bySize, "holderKeys" to after.counts.keys.sorted(),
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                null
            }.await()
        }
        db.collection("organizations/$orgId/auditLog").document().set(historyEntry(actor, "member", "inventory.linked", "$fromName → $toName")).await()
        ActionResult.Done
    }

    /**
     * Adds [thing] and then records [moves] into it, one by one: what it starts with (how many, of which size, kept by
     * whom), from the form or from earlier records. The thing is there even if a later movement is refused, so nothing
     * is half-saved: each movement is whole or not at all.
     */
    suspend fun add(orgId: String, thing: Thing, moves: List<ThingMove>, actor: Actor): ActionResult {
        val id = things(orgId).document().id
        val saved = save(orgId, thing.copy(id = id), actor, adding = true)
        if (saved != ActionResult.Done) return saved
        moves.forEach { m -> record(orgId, m.copy(item = id), actor).let { if (it != ActionResult.Done) return it } }
        return ActionResult.Done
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
            t.update(thingRef, mapOf("counts" to after.counts, "names" to after.names, "bySize" to after.bySize, "holderKeys" to after.counts.keys.sorted(),
                "total" to after.total, "lastMove" to moveRef.id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            t.set(moveRef, hashMapOf<String, Any>("item" to move.item, "itemName" to now.name, "kind" to move.kind, "count" to move.count,
                "date" to move.date, "from" to move.from, "fromName" to move.fromName.trim(), "to" to move.to, "toName" to move.toName.trim(),
                "recipient" to move.recipient, "recipientName" to move.recipientName.trim(), "source" to move.source.trim(),
                "entry" to move.entry, "activity" to move.activity, "activityName" to move.activityName.trim(), "note" to move.note.trim(),
                "byName" to move.byName.trim(), "size" to move.size, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            t.set(log, historyEntry(actor, "member", "inventory.moved", "${now.name}: ${move.count}"))
            null
        }.await()
        problem?.let { ActionResult.Problem(it) } ?: ActionResult.Done
    }

    private fun thingOf(id: String, d: Map<String, Any?>) = Thing(
        id = id, name = d["name"] as? String ?: "", single = d["single"] as? Boolean ?: false, unit = d["unit"] as? String ?: "",
        serial = d["serial"] as? String ?: "", note = d["note"] as? String ?: "",
        counts = (d["counts"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toInt()?.takeIf { it > 0 }?.let { key to it } } }.toMap(),
        names = (d["names"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? String)?.let { key to it } } }.toMap(),
        sizes = (d["sizes"] as? List<*>).orEmpty().filterIsInstance<String>(),
        bySize = (d["bySize"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
            (k as? String)?.let { key -> key to (v as? Map<*, *>).orEmpty().mapNotNull { (s, n) -> (s as? String)?.let { size -> (n as? Number)?.toInt()?.takeIf { it > 0 }?.let { size to it } } }.toMap() }
        }.toMap())

    private fun moveOf(id: String, d: Map<String, Any?>) = ThingMove(
        id = id, item = d["item"] as? String ?: "", itemName = d["itemName"] as? String ?: "", kind = d["kind"] as? String ?: "",
        count = (d["count"] as? Number)?.toInt() ?: 0, date = d["date"] as? String ?: "", from = d["from"] as? String ?: "",
        fromName = d["fromName"] as? String ?: "", to = d["to"] as? String ?: "", toName = d["toName"] as? String ?: "",
        recipient = d["recipient"] as? String ?: "", recipientName = d["recipientName"] as? String ?: "", source = d["source"] as? String ?: "",
        entry = d["entry"] as? String ?: "", activity = d["activity"] as? String ?: "", activityName = d["activityName"] as? String ?: "",
        note = d["note"] as? String ?: "", byName = d["byName"] as? String ?: "", size = d["size"] as? String ?: "")

    private suspend fun attempt(orgId: String, actor: Actor, block: suspend () -> ActionResult): ActionResult = try {
        block()
    } catch (e: Exception) {
        ActionResult.Problem(messageForDatabaseError(e))
    }
}
