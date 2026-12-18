package mv.mns.ngo.data

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/*
 * The papers behind a payment (owner, 2026-11-14: "do it professionally"): the bill or invoice (what was bought, from
 * whom, for how much), the transfer slip (that the money left the account), a quotation (the price given before
 * buying, kept with a request so approvers see what they approve), or another paper. Several per payment or request,
 * each a photo (shrunk on the phone, as receipts are) or a PDF kept exactly as it is, in pieces under the database's
 * 1 MB per record, at most [FinanceDocuments.MAX_PDF] in all. A request's papers stay with it and are shown with the
 * payments that pay it, so nothing is copied. The receipt photo an entry may already have stays as it was.
 * Kept at organizations/{org}/documents/{id}, with pieces/{n}.
 */

/**
 * One paper. [entry] or [request]: what it belongs to (the other ""); [requestBy]: the email of whoever asked, so
 * they may see and add the papers of their own request; [type]: "image/jpeg" or "application/pdf"; [size] in bytes.
 */
data class FinanceDocument(
    val id: String,
    val kind: String,
    val type: String,
    val name: String,
    val size: Int,
    val pieces: Int,
    val entry: String = "",
    val request: String = "",
    val requestBy: String = "",
    val addedByName: String = "",
    val addedOn: String = ""
) {
    val isPdf: Boolean get() = type == FinanceDocuments.PDF

    companion object {
        const val BILL = "bill"
        const val SLIP = "slip"
        const val QUOTATION = "quotation"
        const val OTHER = "other"
        val KINDS = listOf(BILL, SLIP, QUOTATION, OTHER)
    }
}

object FinanceDocuments {
    const val PDF = "application/pdf"
    const val JPEG = "image/jpeg"
    /** Each piece comfortably under the database's 1 MB per record. */
    const val PIECE = 800_000
    /** A PDF larger than this is refused (a bill or quotation is usually far smaller). */
    const val MAX_PDF = 5_000_000

    /** [bytes] in pieces of at most [PIECE]; nothing when empty. */
    fun pieces(bytes: ByteArray): List<ByteArray> = (bytes.indices step PIECE).map { from -> bytes.copyOfRange(from, minOf(from + PIECE, bytes.size)) }

    /** The pieces joined back, in their order. */
    fun joined(pieces: List<ByteArray>): ByteArray = pieces.fold(ByteArray(0)) { all, p -> all + p }

    /** Whether [bytes] are a PDF (they start with "%PDF"), so a file named .pdf that is not one is refused. */
    fun looksLikePdf(bytes: ByteArray): Boolean = bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "%PDF"

    /**
     * Whether payment [e] needs a bill under [settings] and has none among [documents] (its own, and those of the
     * request it pays). Only money out, from the day the rule was turned on, above its amount.
     */
    fun needsBill(e: FinanceEntry, settings: FinanceSettings, documents: List<FinanceDocument>): Boolean =
        settings.billOver > 0 && e.type == FinanceEntry.OUT && e.status in listOf(FinanceEntry.APPROVED, FinanceEntry.WAITING) &&
            e.date >= settings.billFrom &&
            e.lines.sumOf { it.amount } > settings.billOver &&
            documents.none { it.kind == FinanceDocument.BILL && (it.entry == e.id || (e.request.isNotEmpty() && it.request == e.request)) }
}

class FinanceDocumentsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun documents(orgId: String) = db.collection("organizations/$orgId/documents")

    /** Every paper's details (not the files), for those who see finance: which payments have which papers. */
    fun watchAll(orgId: String): Flow<Result<List<FinanceDocument>>> = documents(orgId).watch { s ->
        s.documents.map { read(it.id, it.data.orEmpty()) }.sortedBy { it.addedOn }
    }

    /** The papers of request [requestId] asked by [email] (what the one who asked may see of their own request). */
    fun watchMine(orgId: String, requestId: String, email: String): Flow<Result<List<FinanceDocument>>> =
        documents(orgId).whereEqualTo("requestBy", email).whereEqualTo("request", requestId).watch { s ->
            s.documents.map { read(it.id, it.data.orEmpty()) }.sortedBy { it.addedOn }
        }

    /** A new paper with its file, in one step. */
    suspend fun add(orgId: String, d: FinanceDocument, bytes: ByteArray, actor: Actor, today: String, about: String): ActionResult = attempt(orgId, actor) {
        val doc = documents(orgId).document(d.id)
        val parts = FinanceDocuments.pieces(bytes)
        db.batch().apply {
            // With its history entry naming it (the database rules require it; security review 2026-12-18).
            val audit = db.collection("organizations/$orgId/auditLog").document()
            set(doc, write(d.copy(size = bytes.size, pieces = parts.size, addedOn = today)) + stamp(actor) + ("auditId" to audit.id))
            parts.forEachIndexed { i, p -> set(doc.collection("pieces").document("$i"), mapOf("data" to Blob.fromBytes(p)) + stamp(actor)) }
            set(audit, historyEntry(actor, "member", "finance.document_added", about, listOf(d.kind)) + ("records" to listOf("documents/${d.id}")))
        }.commit().await()
        ActionResult.Done
    }

    /** The file of [d], its pieces joined. */
    suspend fun file(orgId: String, d: FinanceDocument): Result<ByteArray> = runCatching {
        val pieces = documents(orgId).document(d.id).collection("pieces").get().await().documents
            .sortedBy { it.id.toIntOrNull() ?: 0 }.map { it.getBlob("data")?.toBytes() ?: error("missing piece") }
        check(pieces.size == d.pieces) { "missing pieces" }
        FinanceDocuments.joined(pieces)
    }

    /** [d] removed with its file. */
    suspend fun remove(orgId: String, d: FinanceDocument, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        val doc = documents(orgId).document(d.id)
        db.batch().apply {
            (0 until d.pieces).forEach { delete(doc.collection("pieces").document("$it")) }
            delete(doc)
            set(db.document("organizations/$orgId/auditLog/${d.id}-removed"),
                historyEntry(actor, "member", "finance.document_removed", about, listOf(d.kind)) + ("records" to listOf("documents/${d.id}")))
        }.commit().await()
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
        fun newId(): String = FirebaseFirestore.getInstance().collection("x").document().id

        fun write(d: FinanceDocument): Map<String, Any> = mapOf(
            "kind" to d.kind, "type" to d.type, "name" to d.name, "size" to d.size, "pieces" to d.pieces, "entry" to d.entry,
            "request" to d.request, "requestBy" to d.requestBy, "addedByName" to d.addedByName, "addedOn" to d.addedOn
        )

        fun read(id: String, d: Map<String, Any?>): FinanceDocument {
            fun s(k: String) = d[k] as? String ?: ""
            fun n(k: String) = (d[k] as? Number)?.toInt() ?: 0
            return FinanceDocument(id, s("kind"), s("type"), s("name"), n("size"), n("pieces"), s("entry"), s("request"), s("requestBy"),
                s("addedByName"), s("addedOn"))
        }
    }
}
