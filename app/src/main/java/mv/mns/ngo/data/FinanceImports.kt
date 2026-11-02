package mv.mns.ngo.data

/**
 * One import of entries from a file, as a whole: into which account, by whom, when, how many and how
 * much. [ids]: its entries, so it can be undone (FinanceSource.undoImport).
 */
data class ImportBatch(val key: String, val account: String, val by: String, val at: Long, val ids: List<String>, val moneyIn: Long, val moneyOut: Long)

object FinanceImports {
    /**
     * The imports in [entries], newest first. Entries carry their import's number; those imported before
     * the number was kept are told apart by account, who imported them and the minute they were saved
     * (an import is saved at once), so an earlier import can be undone too.
     */
    fun batches(entries: List<FinanceEntry>): List<ImportBatch> = entries.filter { it.imported }
        .groupBy { e -> if (e.importId.isNotEmpty()) e.importId else "old:${e.account}:${e.recordedBy}:${e.changedAt / 60_000}" }
        .map { (key, list) ->
            ImportBatch(key, list.first().account, list.first().recordedByName.ifBlank { list.first().recordedBy }, list.maxOf { it.changedAt }, list.map { it.id },
                moneyIn = list.filter { it.type == FinanceEntry.IN }.sumOf { it.amount },
                moneyOut = list.filter { it.type == FinanceEntry.OUT }.sumOf { it.amount })
        }
        .sortedByDescending { it.at }
}
