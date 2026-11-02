package mv.mns.ngo.ui.finance

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.ImportBatch
import mv.mns.ngo.data.Money
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.spoken

/*
 * Undo an import (owner, 2026-11-02, after a file went into the wrong account): an import is undone as a
 * whole, never by deleting the account (books keep their trail). Each import is one item; undoing asks
 * first, saying how many entries and how much, and removes only that import's entries.
 */

/** "65 entries into Main account. 2 Nov 2026, by Naanu. In 12,684.00 MVR, out 3,000.00 MVR." */
@Composable
private fun batchWords(b: ImportBatch, s: FinanceSettings): Pair<String, String> {
    val account = s.account(b.account)
    val currency = account?.currency.orEmpty()
    fun money(v: Long) = "${Money.shown(v)} $currency".trim()
    val title = pluralStringResource(R.plurals.finance_import_batch, b.ids.size, b.ids.size, account?.name.orEmpty())
    val day = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(b.at))
    return title to stringResource(R.string.finance_import_batch_detail, day, b.by, money(b.moneyIn), money(b.moneyOut))
}

@Composable
internal fun ImportsPage(batches: List<ImportBatch>, s: FinanceSettings, busy: Boolean, notice: Notice?, returnTo: String?,
                         onUndo: (String) -> Unit, onBack: () -> Unit) {
    val undo = stringResource(R.string.finance_import_undo)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.finance_imports_intro)))
        if (batches.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.finance_imports_none)))
        batches.forEach { b ->
            val (title, detail) = batchWords(b, s)
            add(ClassicRow.Item(b.key, title, detail, undo) { onUndo(b.key) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_imports)) }, rows = rows, focusId = returnTo)
}

@Composable
internal fun UndoImportPage(b: ImportBatch, s: FinanceSettings, addedContacts: Int, busy: Boolean, notice: Notice?, onUndo: () -> Unit, onCancel: () -> Unit) {
    val (title, detail) = batchWords(b, s)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { FinanceHeading(stringResource(R.string.finance_import_undo_heading)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Text("$title $detail", style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        if (addedContacts > 0) Text(pluralStringResource(R.plurals.finance_import_undo_contacts, addedContacts, addedContacts), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        StatusText(stringResource(R.string.finance_import_undo_sure), isError = true, paragraph)
        Button(onClick = onUndo, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(R.plurals.finance_import_undo_yes, b.ids.size, b.ids.size))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
