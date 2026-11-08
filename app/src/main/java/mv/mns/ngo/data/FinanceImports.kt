package mv.mns.ngo.data

/**
 * One import of entries from a file, as a whole: into which account, by whom, when, how many and how
 * much. [ids]: its entries, so it can be undone (FinanceSource.undoImport).
 */
data class ImportBatch(val key: String, val account: String, val by: String, val at: Long, val ids: List<String>, val moneyIn: Long, val moneyOut: Long)

object FinanceImports {
    /**
     * How long an import can be undone, as the finance set-up says (owner, 2026-11-08: allowed or not, 3 days, a week or a
     * month; 3 days by default as agreed on 2026-11-02); after that it is part of the books and a wrong entry is
     * corrected one by one. While the organisation is still trying the app (before "Real use starts now") any import
     * can be undone, however old.
     */
    const val UNDO_DAYS = 3
    val UNDO_CHOICES = listOf(0, 3, 7, 30)

    /** A new import's number; it starts with the time of the import, so the time stays known after its entries change. */
    fun newId(now: Long = System.currentTimeMillis()): String =
        "i" + now.toString(36) + "_" + java.util.UUID.randomUUID().toString().replace("-", "").take(8)

    /** When an import was made, from its number (imports numbered before the time was kept: null). */
    fun timeOf(key: String): Long? = Regex("^i([0-9a-z]+)_").find(key)?.groupValues?.get(1)?.toLongOrNull(36)

    /** The imports that may still be undone: made in the last [days] days (0: none); every one while [testing]. */
    fun undoable(entries: List<FinanceEntry>, days: Int = UNDO_DAYS, testing: Boolean = false, now: Long = System.currentTimeMillis()): List<ImportBatch> =
        batches(entries).filter { testing || (days > 0 && now - it.at <= days * 24L * 60 * 60 * 1000) }

    /**
     * The imports in [entries], newest first. Entries carry their import's number; those imported before
     * the number was kept are told apart by account, who imported them and the minute they were saved
     * (an import is saved at once), so an earlier import can be undone too.
     */
    fun batches(entries: List<FinanceEntry>): List<ImportBatch> = entries.filter { it.imported }
        .groupBy { e -> if (e.importId.isNotEmpty()) e.importId else "old:${e.account}:${e.recordedBy}:${e.changedAt / 60_000}" }
        .map { (key, list) ->
            // When it was imported: from its number, else its first entry (an entry changed later must not make the import look newer).
            ImportBatch(key, list.first().account, list.first().recordedByName.ifBlank { list.first().recordedBy }, timeOf(key) ?: list.minOf { it.changedAt }, list.map { it.id },
                moneyIn = list.filter { it.type == FinanceEntry.IN }.sumOf { it.amount },
                moneyOut = list.filter { it.type == FinanceEntry.OUT }.sumOf { it.amount })
        }
        .sortedByDescending { it.at }
}
