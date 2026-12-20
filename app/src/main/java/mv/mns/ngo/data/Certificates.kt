package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * A certificate (owner, 2026-12-18): given to a person for a course finished, an activity taken part in or organised,
 * a place won, or service; numbered one after another ("2026/14"), kept as issued (its words, signers, design and the
 * organisation's look then) and never changed: only cancelled, with the reason kept, so a check says so.
 */
data class Certificate(
    val id: String,
    val number: String,
    val kind: String,
    /** The line above the name ("This is to certify that"), as given. */
    val opening: String = "",
    /** Who it was given to: their key in People or a class ("m:…", a person's id), their name, and email when known. */
    val personKey: String = "",
    val personName: String = "",
    val email: String = "",
    /** "Certificate of Participation", and what it is for ("for taking part in the Braille workshop, March 2026"). */
    val title: String = "",
    val words: String = "",
    val issuedOn: String = "",
    /** Where it came from: a class or an activity (its id and name), or nothing. */
    val fromKind: String = "",
    val fromId: String = "",
    val fromName: String = "",
    /** Who signs, as issued: each position and its holder's name. */
    val signers: List<Pair<String, String>> = emptyList(),
    val design: DocDesign = DocDesign(),
    val lookVersion: String = "",
    val cancelled: Boolean = false,
    val cancelReason: String = "",
    /** Each signer's signature as given (a kept version's id, "" none), in the signers' order (owner, 2026-12-20). */
    val signatures: List<String> = emptyList()
)

/**
 * How certificates look, who signs them, and each kind's own standard words ([templates], by kind; a kind not there
 * uses the app's), in settings/certificates, changed live by those who set up certificates.
 */
data class CertificateSettings(val design: DocDesign = DocDesign(Looks.CLASSIC), val signers: List<String> = emptyList(),
                               val templates: Map<String, String> = emptyMap(),
                               /** A kind's own design (owner, 2026-12-20: each kind its own layout and colours); a kind not here uses [design]. */
                               val designs: Map<String, DocDesign> = emptyMap()) {
    fun designFor(kind: String): DocDesign = designs[kind] ?: design
}

/**
 * A certificate's words from its kind's template (owner, 2026-12-18: like decisions, standard professional words
 * with blanks, changed when wanted): each {blank} is filled from what it is for and from the person (their grade,
 * their place); a part in [square brackets] is left out when a blank in it has nothing, so the words read well either
 * way ("has taken part in the Braille workshop[, held {dates}]").
 */
object CertificateWords {
    const val ABOUT = "about"
    const val DATES = "dates"
    const val VENUE = "venue"
    const val ROLE = "role"
    const val PLACE = "place"
    const val GRADE = "grade"
    val BLANKS = listOf(ABOUT, DATES, VENUE, ROLE, PLACE, GRADE)

    private val optional = Regex("\\[([^\\[\\]]*)]")
    private val blank = Regex("\\{([a-zA-Z]+)}")

    fun fill(template: String, values: Map<String, String>): String {
        fun valueOf(name: String) = values[name].orEmpty().trim()
        val kept = optional.replace(template) { part ->
            val inside = part.groupValues[1]
            if (blank.findAll(inside).any { valueOf(it.groupValues[1]).isEmpty() }) "" else inside
        }
        return blank.replace(kept) { valueOf(it.groupValues[1]) }
            .replace(Regex("[ \\t]{2,}"), " ").replace(Regex(" +([,.;:])"), "$1").trim()
    }
}

object Certificates {
    const val COURSE = "course"
    const val TOOK_PART = "tookPart"
    const val ORGANISED = "organised"
    const val PLACE = "place"
    const val SERVICE = "service"
    const val OTHER = "other"
    val KINDS = listOf(TOOK_PART, ORGANISED, PLACE, COURSE, SERVICE, OTHER)

    const val FROM_CLASS = "class"
    const val FROM_ACTIVITY = "activity"

    /** At most this many signers on one certificate, and words of these lengths (the rules hold the same). */
    const val MOST_SIGNERS = 6
    const val TITLE_LIMIT = 200
    const val WORDS_LIMIT = 1000

    /** The permission to give certificates of [kind] ("certificates.course"...). */
    fun permissionFor(kind: String): String = "certificates.$kind"

    /** The kinds [can] says this person may give (a class's keepers give their students theirs apart from these). */
    fun kindsGiven(can: (String) -> Boolean): List<String> = KINDS.filter { can(permissionFor(it)) }

    /** A certificate's id from its number: "2026/14" is kept as "2026-14", so a number is checked by reading one record. */
    fun idOf(number: String): String = number.trim().replace('/', '-')

    /** A typed number as it is kept ("2026/14", "2026-14", " 2026 / 14 " all the same), or null if it cannot be one. */
    fun numberTyped(typed: String): String? {
        val m = Regex("^\\s*(\\d{4})\\s*[/\\-]\\s*(\\d{1,6})\\s*$").find(typed) ?: return null
        return m.groupValues[1] + "/" + m.groupValues[2].trimStart('0').ifEmpty { "0" }
    }
}

/** One person a certificate is given to. */
data class CertificateFor(val key: String, val name: String, val email: String = "")

/**
 * Certificates (organizations/{org}/certificates/{number as id}), their numbers (settings/certificateCounter) and how
 * they look (settings/certificates).
 */
class CertificatesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun settings(orgId: String) = db.document("organizations/$orgId/settings/certificates")
    private fun counter(orgId: String) = db.document("organizations/$orgId/settings/certificateCounter")
    private fun certificates(orgId: String) = db.collection("organizations/$orgId/certificates")
    // What a check by number shows, kept apart (self-review, 2026-12-18): only what the certificate itself says, never
    // the person's email or record, so going through the numbers one by one gives nobody's contact details.
    private fun checks(orgId: String) = db.collection("organizations/$orgId/certificateChecks")

    fun watchSettings(orgId: String): Flow<Result<CertificateSettings>> = settings(orgId).watch { s ->
        CertificateSettings(if (s.exists()) DocDesign.read(s.get("design")) else DocDesign(Looks.CLASSIC),
            (s.get("signers") as? List<*>).orEmpty().filterIsInstance<String>(),
            (s.get("templates") as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? String)?.let { key to it } } }
                .toMap().filterKeys { it in Certificates.KINDS },
            (s.get("designs") as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.takeIf { it in Certificates.KINDS }?.let { it to DocDesign.read(v) } }.toMap())
    }

    /**
     * Changes only what is in [changes] ("design", "signers", "templates" with one kind's words, or FieldValue.delete()
     * for the standard words again; "designs" with one kind's own design, or a kind's FieldValue.delete() for the shared
     * one again), at once: a live page (owner, 2026-12-18).
     */
    suspend fun changeSettings(orgId: String, changes: Map<String, Any>, actor: Actor): ActionResult = try {
        settings(orgId).set(changes + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()),
            com.google.firebase.firestore.SetOptions.merge()).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** The certificates given to the person with [key] (in People), newest first. */
    fun watchFor(orgId: String, key: String): Flow<Result<List<Certificate>>> =
        certificates(orgId).whereEqualTo("personKey", key).watch { s -> newestFirst(s.documents.map { read(it.id, it.data.orEmpty()) }) }

    /** This person's own certificates, by their email. */
    fun watchMine(orgId: String, email: String): Flow<Result<List<Certificate>>> =
        certificates(orgId).whereEqualTo("email", email).watch { s -> newestFirst(s.documents.map { read(it.id, it.data.orEmpty()) }) }

    /** The certificates of [kind] given from a class or an activity (to show who already has one). */
    fun watchFrom(orgId: String, fromKind: String, fromId: String, kind: String): Flow<Result<List<Certificate>>> =
        certificates(orgId).whereEqualTo("fromKind", fromKind).whereEqualTo("fromId", fromId).whereEqualTo("kind", kind)
            .watch { s -> newestFirst(s.documents.map { read(it.id, it.data.orEmpty()) }) }

    /** What the certificate with [number] says (its public part), read from the server; null when there is none. */
    suspend fun check(orgId: String, number: String): Result<Certificate?> = runCatching {
        val d = checks(orgId).document(Certificates.idOf(number)).get(com.google.firebase.firestore.Source.SERVER).await()
        if (d.exists()) read(d.id, d.data.orEmpty()) else null
    }

    /**
     * Gives the same certificate to each of [people] (one, or a class's students together), each with the next number,
     * the numbers and the history written at once. Returns the certificates given.
     */
    suspend fun issue(orgId: String, people: List<CertificateFor>, kind: String, opening: String, title: String, words: (CertificateFor) -> String,
                      today: String, signers: List<Pair<String, String>>, design: DocDesign, lookVersion: String, actor: Actor,
                      fromKind: String = "", fromId: String = "", fromName: String = "", signatures: List<String> = emptyList()): Result<List<Certificate>> = runCatching {
        require(people.isNotEmpty() && people.size <= 200)
        db.runTransaction { tx ->
            var next = tx.get(counter(orgId)).getLong("next") ?: 1L
            val made = people.map { p ->
                val number = today.take(4) + "/" + next++
                val c = Certificate(Certificates.idOf(number), number, kind, opening.trim().take(Certificates.TITLE_LIMIT), p.key, p.name.trim(), p.email, title.trim().take(Certificates.TITLE_LIMIT),
                    words(p).trim().take(Certificates.WORDS_LIMIT), today, fromKind, fromId, fromName, signers.take(Certificates.MOST_SIGNERS),
                    design, lookVersion, signatures = signatures.take(Certificates.MOST_SIGNERS))
                val stamp = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
                tx.set(certificates(orgId).document(c.id), write(c) + stamp)
                tx.set(checks(orgId).document(c.id), checkOf(c) + stamp)
                c
            }
            tx.set(counter(orgId), mapOf("next" to next, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            tx.set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "certificate.issued",
                made.singleOrNull()?.personName ?: title, made.map { it.number }))
            made
        }.await()
    }

    /** Cancels a certificate given by mistake: it stays, said to be cancelled and why, with the history. */
    suspend fun cancel(orgId: String, c: Certificate, reason: String, actor: Actor): ActionResult = try {
        db.batch().apply {
            val cancelled = mapOf("cancelled" to true, "cancelReason" to reason.trim().take(300),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
            update(certificates(orgId).document(c.id), cancelled)
            update(checks(orgId).document(c.id), cancelled)
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "certificate.cancelled", c.personName, listOf(c.number)))
        }.commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        private fun newestFirst(list: List<Certificate>) = list.sortedByDescending { it.issuedOn + it.number.substringAfter('/').padStart(8, '0') }

        fun write(c: Certificate): Map<String, Any> = mapOf("number" to c.number, "kind" to c.kind, "opening" to c.opening, "personKey" to c.personKey,
            "personName" to c.personName, "email" to c.email, "title" to c.title, "words" to c.words, "issuedOn" to c.issuedOn,
            "fromKind" to c.fromKind, "fromId" to c.fromId, "fromName" to c.fromName,
            "signers" to c.signers.map { (position, name) -> mapOf("position" to position, "name" to name) },
            "design" to c.design.stored(), "lookVersion" to c.lookVersion, "cancelled" to false, "cancelReason" to "",
            "signatures" to c.signatures)

        /** The public part: what the certificate says, nothing that reaches the person. */
        fun checkOf(c: Certificate): Map<String, Any> = mapOf("number" to c.number, "kind" to c.kind, "opening" to c.opening,
            "personName" to c.personName, "title" to c.title, "words" to c.words, "issuedOn" to c.issuedOn, "cancelled" to false, "cancelReason" to "")

        fun read(id: String, d: Map<String, Any?>): Certificate = Certificate(id, d["number"] as? String ?: "", d["kind"] as? String ?: Certificates.OTHER,
            d["opening"] as? String ?: "", d["personKey"] as? String ?: "", d["personName"] as? String ?: "", d["email"] as? String ?: "", d["title"] as? String ?: "",
            d["words"] as? String ?: "", d["issuedOn"] as? String ?: "", d["fromKind"] as? String ?: "", d["fromId"] as? String ?: "",
            d["fromName"] as? String ?: "",
            (d["signers"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let { m -> (m["position"] as? String ?: "") to (m["name"] as? String ?: "") } },
            DocDesign.read(d["design"]), d["lookVersion"] as? String ?: "", d["cancelled"] == true, d["cancelReason"] as? String ?: "",
            (d["signatures"] as? List<*>).orEmpty().filterIsInstance<String>())
    }
}
