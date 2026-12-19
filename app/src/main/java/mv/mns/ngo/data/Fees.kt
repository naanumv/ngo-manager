package mv.mns.ngo.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * A fee the organisation takes (owner, 2026-12-19: for any organisation, never only one way): an amount for each
 * [period] ([WEEKLY], [MONTHLY], [YEARLY], or [ONCE]), from [startsOn] ("yyyy-MM-dd"), for everyone or only for members
 * of some kinds ([kinds]: answers of the member form's "kind of member" question; empty for everyone). A fee no longer
 * taken is stopped ([stoppedOn]: its last day; periods starting after it are not due), never removed, so its payments
 * and what was owed before keep their meaning.
 */
data class Fee(
    val id: String,
    val name: String,
    val amount: Long,
    val period: String = MONTHLY,
    val startsOn: String,
    val kinds: List<String> = emptyList(),
    val stoppedOn: String = ""
) {
    val stopped: Boolean get() = stoppedOn.isNotEmpty()

    /** Whether a member of [kind] ("" not known) pays it: everyone's fee, or one for their kind. */
    fun appliesTo(kind: String): Boolean = kinds.isEmpty() || kind in kinds

    companion object {
        const val WEEKLY = "weekly"
        const val MONTHLY = "monthly"
        const val YEARLY = "yearly"
        const val ONCE = "once"
        val PERIODS = listOf(WEEKLY, MONTHLY, YEARLY, ONCE)
    }
}

/** How the organisation takes fees: [currency] as it writes it ("MVR", "USD"...), and its fees. */
data class FeeSettings(val currency: String = "", val fees: List<Fee> = emptyList()) {
    /** The fees a member of [kind] pays (stopped ones too: what was due before they stopped is still owed). */
    fun forKind(kind: String): List<Fee> = fees.filter { it.appliesTo(kind) }
    fun fee(id: String): Fee? = fees.firstOrNull { it.id == id }
}

/**
 * A fee payment: [periods] periods of [fee] from the period starting [from], paid by member [person] on [date].
 * [financeEntry]: the money-in entry recorded with it in Finance ("" when not). A mistaken payment is [cancelled] with a
 * reason, never removed.
 */
data class FeePayment(
    val id: String,
    val person: String,
    val personName: String,
    val fee: String,
    val from: String,
    val periods: Int,
    val amount: Long,
    val date: String,
    val recordedBy: String = "",
    val recordedByName: String = "",
    val note: String = "",
    val financeEntry: String = "",
    val cancelled: Boolean = false,
    val cancelReason: String = ""
)

/**
 * Where one member stands with one fee on a day: the periods due from when it applies to them, those paid, what is
 * owed, the period paid up to, and what to take next.
 */
data class FeeStanding(
    val fee: Fee,
    /** Periods due up to today (the one running included). */
    val due: Int,
    /** Of those, the ones not paid, by number (0 is the fee's first period). */
    val unpaid: List<Int>,
    /** The last day of the last period paid without a gap from their first, "" when none. */
    val paidUntil: String,
    /** The first period not paid (even a coming one), to be paid next. */
    val nextPeriod: Int
) {
    val owed: Long get() = unpaid.size * fee.amount
    val behind: Boolean get() = unpaid.isNotEmpty()
}

/**
 * Dates and periods, worked out without java.time (the app runs from Android 7). Dates are "yyyy-MM-dd". Period n of a
 * fee starts n weeks, months or years after its start; a monthly fee started on the 31st starts on the month's last day
 * in shorter months.
 */
object FeeMath {
    /** The most periods taken in one payment (the database rules agree). */
    const val MOST_PERIODS = 120

    private fun parts(date: String): Triple<Int, Int, Int>? {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(date) ?: return null
        val (y, mo, d) = m.destructured
        return Triple(y.toInt(), mo.toInt(), d.toInt()).takeIf { it.second in 1..12 && it.third in 1..daysIn(it.first, it.second) }
    }

    fun valid(date: String): Boolean = parts(date) != null

    private fun leap(y: Int) = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0
    private fun daysIn(y: Int, m: Int) = when (m) { 2 -> if (leap(y)) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }

    /** Days since 1970-01-01 (a civil calendar count, any date the app meets). */
    private fun dayNumber(y: Int, m: Int, d: Int): Long {
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468
    }

    private fun fromDayNumber(n: Long): String {
        val z = n + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        val y = yoe + era * 400 + (if (m <= 2) 1 else 0)
        return "%04d-%02d-%02d".format(java.util.Locale.ROOT, y, m, d)
    }

    fun addDays(date: String, days: Int): String {
        val (y, m, d) = parts(date) ?: return date
        return fromDayNumber(dayNumber(y, m, d) + days)
    }

    /** The day period [n] of [fee] starts. */
    fun periodStart(fee: Fee, n: Int): String {
        val (y, m, d) = parts(fee.startsOn) ?: return fee.startsOn
        return when (fee.period) {
            Fee.WEEKLY -> fromDayNumber(dayNumber(y, m, d) + 7L * n)
            Fee.MONTHLY -> {
                val months = (y * 12 + (m - 1)) + n
                val yy = Math.floorDiv(months, 12); val mm = Math.floorMod(months, 12) + 1
                "%04d-%02d-%02d".format(java.util.Locale.ROOT, yy, mm, minOf(d, daysIn(yy, mm)))
            }
            Fee.YEARLY -> "%04d-%02d-%02d".format(java.util.Locale.ROOT, y + n, m, minOf(d, daysIn(y + n, m)))
            else -> fee.startsOn
        }
    }

    /** The last day of period [n] (a fee taken once has one period, with no end: its start is given). */
    fun periodEnd(fee: Fee, n: Int): String = if (fee.period == Fee.ONCE) fee.startsOn else addDays(periodStart(fee, n + 1), -1)

    /** The period of [fee] that [date] falls in (-1 before the fee starts; always 0 for a fee taken once). */
    fun periodOf(fee: Fee, date: String): Int {
        if (date < fee.startsOn) return -1
        if (fee.period == Fee.ONCE) return 0
        // Close by counting, then step to the exact period (months and years differ in length).
        val (y, m, d) = parts(fee.startsOn) ?: return 0
        val (y2, m2, d2) = parts(date) ?: return 0
        var n = when (fee.period) {
            Fee.WEEKLY -> ((dayNumber(y2, m2, d2) - dayNumber(y, m, d)) / 7).toInt()
            Fee.MONTHLY -> (y2 * 12 + m2) - (y * 12 + m)
            else -> y2 - y
        }.coerceAtLeast(0)
        while (n > 0 && periodStart(fee, n) > date) n--
        while (periodStart(fee, n + 1) <= date) n++
        return n
    }

    /**
     * Where a member stands with [fee] on [today]: due from the period they joined in (or the fee's first, if they
     * joined before it; [joinedOn] "" counts as before) up to the one running today, or the one they left in
     * ([leftOn], for a former member). [payments] are theirs, for this fee; cancelled ones do not count.
     */
    fun standing(fee: Fee, payments: List<FeePayment>, joinedOn: String, leftOn: String, today: String): FeeStanding {
        val first = if (joinedOn.isNotEmpty() && joinedOn > fee.startsOn) periodOf(fee, joinedOn) else 0
        val lastDay = listOf(today, leftOn, fee.stoppedOn).filter { it.isNotEmpty() }.min()
        val last = periodOf(fee, lastDay)
        val paid = payments.filter { !it.cancelled && it.fee == fee.id }
            .flatMap { p -> val start = periodOf(fee, p.from).coerceAtLeast(0); (start until start + p.periods).toList() }.toSet()
        val dueList = if (last < first) emptyList() else (first..last).toList()
        val unpaid = dueList.filter { it !in paid }
        var upTo = first - 1
        while (upTo + 1 in paid) upTo++
        val next = generateSequence(first) { it + 1 }.first { it !in paid }
        return FeeStanding(fee, dueList.size, unpaid, if (upTo >= first) periodEnd(fee, upTo) else "",
            if (fee.period == Fee.ONCE && 0 in paid) -1 else next)
    }

    /** What [periods] periods cost. */
    fun cost(fee: Fee, periods: Int): Long = fee.amount * periods
}

/**
 * Fees in the database: organizations/{org}/settings/fees (the fees, by those who set them up) and
 * organizations/{org}/feePayments/{id} (payments; read by those who record them, and by each member for their own).
 * Money records: each is written with its history entry (auditId), as Finance's are.
 */
class FeesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun settingsDoc(orgId: String) = db.document("organizations/$orgId/settings/fees")
    private fun payments(orgId: String) = db.collection("organizations/$orgId/feePayments")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    fun watchSettings(orgId: String): Flow<Result<FeeSettings>> = settingsDoc(orgId).watch { readSettings(it) }

    /** Every payment, live (for those who record payments). */
    fun watchAll(orgId: String): Flow<Result<List<FeePayment>>> =
        payments(orgId).orderBy("date", Query.Direction.DESCENDING).watch { s -> s.documents.map { read(it) } }

    /** One member's payments, live (their own, for a member; anyone's, for those who record payments). */
    fun watchFor(orgId: String, personId: String): Flow<Result<List<FeePayment>>> =
        payments(orgId).whereEqualTo("person", personId).watch { s -> s.documents.map { read(it) }.sortedByDescending { it.date } }

    suspend fun saveSettings(orgId: String, settings: FeeSettings, actor: Actor, about: String): ActionResult = attempt(orgId) {
        val audit = history(orgId)
        db.batch().apply {
            set(settingsDoc(orgId), mapOf(
                "currency" to settings.currency.trim(),
                "fees" to settings.fees.map { f -> mapOf("id" to f.id, "name" to f.name.trim(), "amount" to f.amount, "period" to f.period,
                    "startsOn" to f.startsOn, "kinds" to f.kinds, "stoppedOn" to f.stoppedOn) },
                "auditId" to audit.id
            ) + stamp(actor))
            set(audit, historyEntry(actor, "member", "fees.setup", about) + ("records" to listOf("settings/fees")))
        }.commit().await()
        ActionResult.Done
    }

    /**
     * Records [payment]. With [entry], the same money is recorded in Finance first, as money in (approved or waiting, by
     * Finance's own rules), and the payment names it; if Finance refuses, nothing is recorded.
     */
    suspend fun record(orgId: String, payment: FeePayment, actor: Actor, about: String,
                       entry: FinanceEntry? = null, finance: FinanceSource = FinanceSource(db)): ActionResult = attempt(orgId) {
        val ref = payments(orgId).document()
        val entryId = if (entry != null) {
            val entryRef = finance.newEntryId(orgId)
            when (val result = finance.save(orgId, entry.copy(id = ""), null, actor, about, fixedId = entryRef)) {
                is ActionResult.Problem -> return@attempt result
                else -> entryRef
            }
        } else ""
        val audit = history(orgId)
        db.batch().apply {
            set(ref, write(payment.copy(financeEntry = entryId)) + ("auditId" to audit.id) + stamp(actor))
            set(audit, historyEntry(actor, "member", "fees.recorded", about) + ("records" to listOf("feePayments/${ref.id}")))
        }.commit().await()
        ActionResult.Done
    }

    /** Cancels a mistaken payment, with why (its Finance entry, if any, is cancelled in Finance, as any entry is). */
    suspend fun cancel(orgId: String, payment: FeePayment, reason: String, actor: Actor, about: String): ActionResult = attempt(orgId) {
        val audit = history(orgId)
        db.batch().apply {
            update(payments(orgId).document(payment.id), mapOf("cancelled" to true, "cancelReason" to reason.trim(), "auditId" to audit.id) + stamp(actor))
            set(audit, historyEntry(actor, "member", "fees.cancelled", about, listOf(reason.trim())) + ("records" to listOf("feePayments/${payment.id}")))
        }.commit().await()
        ActionResult.Done
    }

    private fun stamp(actor: Actor): Map<String, Any> = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    private suspend fun attempt(orgId: String, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a payment is refused now instead of queued silently.
        db.document("organizations/$orgId").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(p: FeePayment): Map<String, Any> = mapOf(
            "person" to p.person, "personName" to p.personName, "fee" to p.fee, "from" to p.from, "periods" to p.periods,
            "amount" to p.amount, "date" to p.date, "recordedBy" to p.recordedBy, "recordedByName" to p.recordedByName,
            "note" to p.note.trim(), "financeEntry" to p.financeEntry, "cancelled" to p.cancelled, "cancelReason" to p.cancelReason)

        fun read(doc: DocumentSnapshot): FeePayment = FeePayment(
            id = doc.id, person = doc.getString("person").orEmpty(), personName = doc.getString("personName").orEmpty(),
            fee = doc.getString("fee").orEmpty(), from = doc.getString("from").orEmpty(), periods = (doc.getLong("periods") ?: 1).toInt(),
            amount = doc.getLong("amount") ?: 0, date = doc.getString("date").orEmpty(), recordedBy = doc.getString("recordedBy").orEmpty(),
            recordedByName = doc.getString("recordedByName").orEmpty(), note = doc.getString("note").orEmpty(),
            financeEntry = doc.getString("financeEntry").orEmpty(), cancelled = doc.getBoolean("cancelled") == true,
            cancelReason = doc.getString("cancelReason").orEmpty())

        fun readSettings(doc: DocumentSnapshot): FeeSettings = FeeSettings(
            currency = doc.getString("currency").orEmpty(),
            fees = (doc.get("fees") as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let { m ->
                Fee(id = m["id"] as? String ?: return@let null, name = m["name"] as? String ?: "",
                    amount = (m["amount"] as? Number)?.toLong() ?: 0, period = m["period"] as? String ?: Fee.MONTHLY,
                    startsOn = m["startsOn"] as? String ?: "", kinds = (m["kinds"] as? List<*>).orEmpty().filterIsInstance<String>(),
                    stoppedOn = m["stoppedOn"] as? String ?: "")
            } })
    }
}
