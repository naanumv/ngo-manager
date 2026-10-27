package mv.mns.ngo.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.Locale

/*
 * Finance (owner, 2026-10-27; docs/FINANCE_DESIGN.md). Built in steps; this is step 1: accounts,
 * money in, money out, transfers, refunds, approval as each organisation sets it, and the lists to
 * check balances against the bank. Everything here fits any NGO: the ways of working are settings.
 */

/**
 * Money is kept as whole hundredths (laari, cents), never as a decimal number, so totals are
 * exact however many entries are added up.
 */
object Money {
    /** "1,234.5" or "1234.50" as 123450; null when it is not an amount (or has more than two decimals). */
    fun parse(text: String): Long? {
        val clean = text.trim().replace(",", "").replace(" ", "")
        if (!Regex("^[0-9]+(\\.[0-9]{0,2})?$").matches(clean)) return null
        val whole = clean.substringBefore('.').toLongOrNull() ?: return null
        val fraction = clean.substringAfter('.', "").padEnd(2, '0')
        return whole * 100 + fraction.toLong()
    }

    /** 123450 as "1,234.50". */
    fun shown(amount: Long): String {
        val sign = if (amount < 0) "-" else ""
        val a = kotlin.math.abs(amount)
        return sign + "%,d.%02d".format(Locale.US, a / 100, a % 100)
    }

    /** For a text box: 123450 as "1234.50", 0 as "". */
    fun typed(amount: Long): String = if (amount == 0L) "" else "%d.%02d".format(Locale.US, amount / 100, amount % 100)
}

/**
 * Where the organisation keeps money: a bank account, or cash. [opening] on [openingDate] sums up
 * everything before the app was used (no old years needed). [held]: money the bank keeps and does
 * not let the organisation use (a minimum balance, 2,000 for a BML NGO account); it is still the
 * organisation's, so it is never spending, but the balance shown leaves it out, as the bank does.
 */
data class FinanceAccount(
    val id: String,
    val name: String,
    val cash: Boolean = false,
    val bank: String = "",
    val number: String = "",
    val currency: String = "MVR",
    val opening: Long = 0,
    val openingDate: String = "",
    val held: Long = 0,
    val closed: Boolean = false
) {
    companion object {
        fun newId(): String = "a" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * When entries of one type need approval: [on], only from [from] upwards (0: every amount), and
 * how many approvals ([needed]) by people with "Approve money".
 */
data class ApprovalRule(val on: Boolean = false, val from: Long = 0, val needed: Int = 1) {
    fun needs(amount: Long): Boolean = on && (from <= 0 || amount >= from)
}

/** One organisation's finance set-up (settings/finance), changed with finance.setup. */
data class FinanceSettings(
    val accounts: List<FinanceAccount> = emptyList(),
    /** Kinds the organisation added, besides the ready-made ones. */
    val incomeKinds: List<String> = emptyList(),
    val spendingKinds: List<String> = emptyList(),
    /** Ready-made kinds it does not use: no longer offered (entries keep them). */
    val hiddenKinds: List<String> = emptyList(),
    val approveIn: ApprovalRule = ApprovalRule(),
    val approveOut: ApprovalRule = ApprovalRule(),
    val approveTransfer: ApprovalRule = ApprovalRule(),
    /** The person who recorded an entry may not approve it (separation of duties). */
    val notOwn: Boolean = true
) {
    val offeredIncomeKinds: List<String> get() = READY_INCOME.filter { it !in hiddenKinds } + incomeKinds
    val offeredSpendingKinds: List<String> get() = READY_SPENDING.filter { it !in hiddenKinds } + spendingKinds
    val openAccounts: List<FinanceAccount> get() = accounts.filter { !it.closed }

    /** The rule for [type]: a refund is money coming in. */
    fun ruleFor(type: String): ApprovalRule = when (type) {
        FinanceEntry.OUT -> approveOut
        FinanceEntry.TRANSFER -> approveTransfer
        else -> approveIn
    }

    fun account(id: String): FinanceAccount? = accounts.firstOrNull { it.id == id }

    companion object {
        val READY_INCOME = listOf("@sponsorship", "@donation", "@membership", "@sales", "@grant", "@income_other")
        val READY_SPENDING = listOf("@travel", "@accommodation", "@meals", "@venue", "@equipment", "@supplies", "@prizes",
            "@fees", "@bank", "@admin", "@fundraising", "@projects", "@spending_other")
    }
}

/** A part of an entry: its amount, its kind, and the event or project it was for ("" none). */
data class EntryLine(val amount: Long, val kind: String = "", val purpose: String = "")

/**
 * Money in, money out, a transfer between the organisation's own accounts, or a refund (money
 * back for a payment, which reduces that spending; it is never income). A payment covering
 * different things has several [lines]. [contact]: who was paid or who paid ([Contact.id]), with
 * the name as it was then. [status]: [APPROVED] counts; [WAITING] and [NOT_APPROVED] do not yet.
 */
data class FinanceEntry(
    val id: String,
    val type: String,
    val date: String,
    val account: String,
    val lines: List<EntryLine>,
    /** A transfer: the account it went to, and what arrived there when the currencies differ (0: the same). */
    val toAccount: String = "",
    val toAmount: Long = 0,
    val contact: String = "",
    val contactName: String = "",
    val reference: String = "",
    val note: String = "",
    val status: String = APPROVED,
    /** Emails of those who approved it, and their names (for reading). */
    val approvals: List<String> = emptyList(),
    val approvedBy: List<String> = emptyList(),
    val notApprovedReason: String = "",
    val recordedBy: String = "",
    val recordedByName: String = "",
    /** A refund: the payment it returns money for. */
    val refundOf: String = ""
) {
    val amount: Long get() = lines.sumOf { it.amount }
    val arrived: Long get() = if (toAmount > 0) toAmount else amount

    /** What it does to [accountId]'s balance. */
    fun effectOn(accountId: String): Long = when (type) {
        IN, REFUND -> if (account == accountId) amount else 0
        OUT -> if (account == accountId) -amount else 0
        TRANSFER -> (if (account == accountId) -amount else 0) + (if (toAccount == accountId) arrived else 0)
        else -> 0
    }

    companion object {
        const val IN = "in"
        const val OUT = "out"
        const val TRANSFER = "transfer"
        const val REFUND = "refund"
        val TYPES = listOf(IN, OUT, TRANSFER, REFUND)

        const val APPROVED = "approved"
        const val WAITING = "waiting"
        const val NOT_APPROVED = "not_approved"
    }
}

/**
 * Someone the organisation pays or is paid by: a person, shop or company. [detail] tells two with
 * the same name apart (an account number, a phone number, a registration number); [place] where
 * they are (an island).
 */
data class Contact(val id: String, val name: String, val detail: String = "", val place: String = "") {
    /** "Mohamed Ahmed, 7712345, Hithadhoo": said whenever namesakes must be told apart. */
    val described: String get() = listOf(name, detail, place).filter { it.isNotBlank() }.joinToString(", ")
}

/** Pure rules for finance, apart from the database so they can be tested. */
object FinanceMath {
    /**
     * [account]'s balance from its opening: everything approved since its opening date (and what
     * waits too when [withWaiting]). The bank's own figure leaves out what it holds ([shown]).
     */
    fun balance(account: FinanceAccount, entries: List<FinanceEntry>, withWaiting: Boolean = false): Long =
        account.opening + entries.filter { counts(it, withWaiting) && it.date >= account.openingDate }.sumOf { it.effectOn(account.id) }

    /** The balance as the bank shows it: without what the bank holds. */
    fun shown(account: FinanceAccount, entries: List<FinanceEntry>, withWaiting: Boolean = false): Long =
        balance(account, entries, withWaiting) - account.held

    private fun counts(e: FinanceEntry, withWaiting: Boolean) = e.status == FinanceEntry.APPROVED || (withWaiting && e.status == FinanceEntry.WAITING)

    /** Income in [entries] (approved), by currency of their accounts. */
    fun income(entries: List<FinanceEntry>, accounts: List<FinanceAccount>, from: String, to: String): Map<String, Long> =
        byCurrency(entries.filter { it.type == FinanceEntry.IN }, accounts, from, to) { it.amount }

    /** Spending in [entries] (approved), refunds taken off, by currency. */
    fun spending(entries: List<FinanceEntry>, accounts: List<FinanceAccount>, from: String, to: String): Map<String, Long> =
        byCurrency(entries.filter { it.type == FinanceEntry.OUT || it.type == FinanceEntry.REFUND }, accounts, from, to) {
            if (it.type == FinanceEntry.REFUND) -it.amount else it.amount
        }

    private fun byCurrency(list: List<FinanceEntry>, accounts: List<FinanceAccount>, from: String, to: String, value: (FinanceEntry) -> Long) =
        list.filter { it.status == FinanceEntry.APPROVED && it.date >= from && it.date <= to }
            .groupBy { e -> accounts.firstOrNull { it.id == e.account }?.currency ?: "" }
            .mapValues { (_, l) -> l.sumOf(value) }

    /** How [entry] is saved: waiting for approval when the rule says so, otherwise it counts at once. */
    fun statusFor(settings: FinanceSettings, entry: FinanceEntry): String =
        if (settings.ruleFor(entry.type).needs(entry.amount)) FinanceEntry.WAITING else FinanceEntry.APPROVED

    /** Whether [email] may approve [entry] now. */
    fun mayApprove(settings: FinanceSettings, entry: FinanceEntry, email: String): Boolean =
        entry.status == FinanceEntry.WAITING && email !in entry.approvals && !(settings.notOwn && entry.recordedBy == email)

    /** [entry] with [email]'s approval: approved once enough have approved. */
    fun approvedBy(settings: FinanceSettings, entry: FinanceEntry, email: String, name: String): FinanceEntry {
        val approvals = entry.approvals + email
        return entry.copy(approvals = approvals, approvedBy = entry.approvedBy + name,
            status = if (approvals.size >= settings.ruleFor(entry.type).needed.coerceAtLeast(1)) FinanceEntry.APPROVED else FinanceEntry.WAITING)
    }

    /** Newest first; the same day, the latest recorded first (ids are not ordered, so the list keeps its order). */
    fun sorted(entries: List<FinanceEntry>): List<FinanceEntry> = entries.sortedByDescending { it.date }

    /** Every event or project named so far, most recent first, for choosing again. */
    fun purposes(entries: List<FinanceEntry>): List<String> =
        sorted(entries).flatMap { e -> e.lines.map { it.purpose } }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
}

/** Reads and saves finance (organizations/{org}/finance, contacts, settings/finance). */
class FinanceSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun entries(orgId: String) = db.collection("organizations/$orgId/finance")
    private fun contacts(orgId: String) = db.collection("organizations/$orgId/contacts")
    private fun settingsDoc(orgId: String) = db.document("organizations/$orgId/settings/finance")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    fun watchEntries(orgId: String): Flow<Result<List<FinanceEntry>>> = entries(orgId).watch { s -> s.documents.map { read(it.id, it.data.orEmpty()) } }

    /** Entries waiting for approval (Home's "Waiting for you"). */
    fun watchWaiting(orgId: String): Flow<Result<List<FinanceEntry>>> =
        entries(orgId).whereEqualTo("status", FinanceEntry.WAITING).watch { s -> s.documents.map { read(it.id, it.data.orEmpty()) } }

    fun watchContacts(orgId: String): Flow<Result<List<Contact>>> = contacts(orgId).watch { s ->
        s.documents.map { Contact(it.id, it.getString("name").orEmpty(), it.getString("detail").orEmpty(), it.getString("place").orEmpty()) }
            .sortedBy { it.name.lowercase() }
    }

    fun watchSettings(orgId: String): Flow<Result<FinanceSettings>> = settingsDoc(orgId).watch { readSettings(it) }

    /**
     * Records [entry] (new when its id is empty) and, when it is new, a new [contact] in the same
     * step; the history says what was done. A change sends an approved entry back for approval
     * when the rules say so ([FinanceMath.statusFor]).
     */
    suspend fun save(orgId: String, entry: FinanceEntry, newContact: Contact?, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        val isNew = entry.id.isEmpty()
        val ref = if (isNew) entries(orgId).document() else entries(orgId).document(entry.id)
        db.batch().apply {
            newContact?.let { c ->
                set(contacts(orgId).document(c.id), mapOf("name" to c.name.trim(), "detail" to c.detail.trim(), "place" to c.place.trim(),
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            }
            set(ref, write(entry) + stamp(actor))
            set(history(orgId), historyEntry(actor, "member", if (isNew) "finance.added" else "finance.changed", about))
        }.commit().await()
        ActionResult.Done
    }

    /** Approves [entry] in [actor]'s name (one of the approvals it needs), in a transaction so two approvers never undo each other. */
    suspend fun approve(orgId: String, entryId: String, settings: FinanceSettings, name: String, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        val ref = entries(orgId).document(entryId)
        db.runTransaction { tx ->
            val now = read(entryId, tx.get(ref).data.orEmpty())
            // Approved meanwhile by someone else, or changed: nothing to add.
            if (FinanceMath.mayApprove(settings, now, actor.email)) {
                val after = FinanceMath.approvedBy(settings, now, actor.email, name)
                tx.update(ref, mapOf("status" to after.status, "approvals" to after.approvals, "approvedBy" to after.approvedBy) + stamp(actor))
                tx.set(history(orgId), historyEntry(actor, "member",
                    if (after.status == FinanceEntry.APPROVED) "finance.approved" else "finance.approval", about))
            }
            null
        }.await()
        ActionResult.Done
    }

    /** Not approved, with why: the one who recorded it changes it (it then waits again) or removes it. */
    suspend fun notApprove(orgId: String, entryId: String, reason: String, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        db.batch()
            .update(entries(orgId).document(entryId), mapOf("status" to FinanceEntry.NOT_APPROVED, "notApprovedReason" to reason.trim()) + stamp(actor))
            .set(history(orgId), historyEntry(actor, "member", "finance.not_approved", about, listOfNotNull(reason.trim().ifBlank { null })))
            .commit().await()
        ActionResult.Done
    }

    /** Removes an entry made by mistake, said in the history. */
    suspend fun remove(orgId: String, entryId: String, actor: Actor, about: String): ActionResult = attempt(orgId, actor) {
        db.batch()
            .delete(entries(orgId).document(entryId))
            .set(history(orgId), historyEntry(actor, "member", "finance.removed", about))
            .commit().await()
        ActionResult.Done
    }

    /** Changes a contact's name, detail or place (entries keep the name they were recorded with). */
    suspend fun saveContact(orgId: String, contact: Contact, actor: Actor): ActionResult = attempt(orgId, actor) {
        contacts(orgId).document(contact.id).set(mapOf("name" to contact.name.trim(), "detail" to contact.detail.trim(),
            "place" to contact.place.trim(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    }

    /** Saves the finance set-up, said in the history. */
    suspend fun saveSettings(orgId: String, settings: FinanceSettings, actor: Actor, change: String): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(settingsDoc(orgId), writeSettings(settings) + stamp(actor))
            .set(history(orgId), historyEntry(actor, "member", "finance.setup", change.ifBlank { null }))
            .commit().await()
        ActionResult.Done
    }

    fun newContactId(orgId: String): String = contacts(orgId).document().id

    private fun stamp(actor: Actor): Map<String, Any> = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(e: FinanceEntry): Map<String, Any?> = mapOf(
            "type" to e.type, "date" to e.date, "account" to e.account,
            "lines" to e.lines.map { mapOf("amount" to it.amount, "kind" to it.kind, "purpose" to it.purpose) },
            // Kept whole, so the rules can check the approval limits.
            "amount" to e.amount,
            "toAccount" to e.toAccount, "toAmount" to e.toAmount, "contact" to e.contact, "contactName" to e.contactName,
            "reference" to e.reference, "note" to e.note, "status" to e.status, "approvals" to e.approvals, "approvedBy" to e.approvedBy,
            "notApprovedReason" to e.notApprovedReason, "recordedBy" to e.recordedBy, "recordedByName" to e.recordedByName,
            "refundOf" to e.refundOf
        )

        fun read(id: String, d: Map<String, Any?>): FinanceEntry {
            fun text(k: String) = d[k] as? String ?: ""
            fun strings(k: String) = (d[k] as? List<*>).orEmpty().filterIsInstance<String>()
            fun long(v: Any?) = (v as? Number)?.toLong() ?: 0L
            return FinanceEntry(
                id = id, type = text("type"), date = text("date"), account = text("account"),
                lines = (d["lines"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map {
                    EntryLine(long(it["amount"]), it["kind"] as? String ?: "", it["purpose"] as? String ?: "")
                },
                toAccount = text("toAccount"), toAmount = long(d["toAmount"]), contact = text("contact"), contactName = text("contactName"),
                reference = text("reference"), note = text("note"), status = text("status").ifEmpty { FinanceEntry.APPROVED },
                approvals = strings("approvals"), approvedBy = strings("approvedBy"), notApprovedReason = text("notApprovedReason"),
                recordedBy = text("recordedBy"), recordedByName = text("recordedByName"), refundOf = text("refundOf")
            )
        }

        private fun writeRule(r: ApprovalRule) = mapOf("on" to r.on, "from" to r.from, "needed" to r.needed)
        private fun readRule(v: Any?): ApprovalRule = (v as? Map<*, *>)?.let {
            ApprovalRule(it["on"] == true, (it["from"] as? Number)?.toLong() ?: 0, (it["needed"] as? Number)?.toInt() ?: 1)
        } ?: ApprovalRule()

        fun writeSettings(s: FinanceSettings): Map<String, Any?> = mapOf(
            "accounts" to s.accounts.map { a ->
                mapOf("id" to a.id, "name" to a.name, "cash" to a.cash, "bank" to a.bank, "number" to a.number, "currency" to a.currency,
                    "opening" to a.opening, "openingDate" to a.openingDate, "held" to a.held, "closed" to a.closed)
            },
            "incomeKinds" to s.incomeKinds, "spendingKinds" to s.spendingKinds, "hiddenKinds" to s.hiddenKinds,
            // Kept by type, as the entries name them, so the rules find an entry's rule directly.
            "approve" to mapOf(FinanceEntry.IN to writeRule(s.approveIn), FinanceEntry.OUT to writeRule(s.approveOut),
                FinanceEntry.TRANSFER to writeRule(s.approveTransfer), FinanceEntry.REFUND to writeRule(s.approveIn)),
            "notOwn" to s.notOwn
        )

        fun readSettings(doc: DocumentSnapshot): FinanceSettings = readSettings(doc.data.orEmpty())

        fun readSettings(d: Map<String, Any?>): FinanceSettings {
            fun strings(k: String) = (d[k] as? List<*>).orEmpty().filterIsInstance<String>()
            val approve = d["approve"] as? Map<*, *>
            return FinanceSettings(
                accounts = (d["accounts"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { a ->
                    val id = a["id"] as? String ?: return@mapNotNull null
                    FinanceAccount(id, a["name"] as? String ?: "", a["cash"] == true, a["bank"] as? String ?: "", a["number"] as? String ?: "",
                        a["currency"] as? String ?: "MVR", (a["opening"] as? Number)?.toLong() ?: 0, a["openingDate"] as? String ?: "",
                        (a["held"] as? Number)?.toLong() ?: 0, a["closed"] == true)
                },
                incomeKinds = strings("incomeKinds"), spendingKinds = strings("spendingKinds"), hiddenKinds = strings("hiddenKinds"),
                approveIn = readRule(approve?.get(FinanceEntry.IN)), approveOut = readRule(approve?.get(FinanceEntry.OUT)),
                approveTransfer = readRule(approve?.get(FinanceEntry.TRANSFER)),
                notOwn = d["notOwn"] != false
            )
        }
    }
}
