package mv.mns.ngo.ui.finance

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.ReceiptReading
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle

/** What the person chose to put in the form from the receipt; null: left as it is. */
internal data class ReceiptFill(
    val date: String? = null,
    val amount: Long? = null,
    val reference: String? = null,
    val person: String? = null,
    val remark: String? = null
)

/**
 * What the receipt says, before anything goes into the form (owner, 2026-11-10: "a preview to confirm"). Each
 * value found is a tick box (ticked as the person ticked it last time), with a choice when the receipt shows
 * more than one; "Fill the form" puts in only what is ticked, and everything stays editable in the form. The
 * whole text read is below, so a blind person hears the receipt itself too.
 */
@Composable
internal fun ReceiptFillPage(
    found: ReceiptReading.Found,
    text: List<String>,
    /** Money out: who it was paid to; money in: who it came from. */
    moneyOut: Boolean,
    /** The amount can be filled only while the entry has one part (several parts each have their own). */
    oneAmount: Boolean,
    onFill: (ReceiptFill) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    fun ticked(key: String) = runCatching { prefs.getBoolean(key, true) }.getOrDefault(true)
    val people = if (moneyOut) found.to.ifEmpty { found.from } else found.from.ifEmpty { found.to }
    var date by rememberSaveable { mutableStateOf(found.dates.firstOrNull()) }
    var amount by rememberSaveable { mutableStateOf(found.amounts.firstOrNull()) }
    var reference by rememberSaveable { mutableStateOf(found.references.firstOrNull()) }
    var person by rememberSaveable { mutableStateOf(people.firstOrNull()) }
    var remark by rememberSaveable { mutableStateOf(found.remarks.firstOrNull()) }
    var useDate by rememberSaveable { mutableStateOf(ticked(DATE)) }
    var useAmount by rememberSaveable { mutableStateOf(ticked(AMOUNT) && oneAmount) }
    var useReference by rememberSaveable { mutableStateOf(ticked(REFERENCE)) }
    var usePerson by rememberSaveable { mutableStateOf(ticked(PERSON)) }
    var useRemark by rememberSaveable { mutableStateOf(ticked(REMARK)) }
    val money = { a: Long -> listOf(found.currency, Money.shown(a)).filter { it.isNotEmpty() }.joinToString(" ") }

    Page(top = { FinanceHeading(stringResource(R.string.finance_read_heading)) }) {
        val nothing = found.dates.isEmpty() && found.amounts.isEmpty() && found.references.isEmpty() && people.isEmpty() && found.remarks.isEmpty()
        Text(stringResource(if (nothing) R.string.finance_read_none_found else R.string.finance_read_intro),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        if (!nothing) Section {
            Column {
                FoundItem(stringResource(R.string.finance_date), found.dates, date, useDate, { Dates.shown(it) }, onUse = { useDate = it }) { date = it }
                FoundItem(stringResource(R.string.finance_read_amount), found.amounts, amount, useAmount, money, enabled = oneAmount,
                    why = if (oneAmount) null else stringResource(R.string.finance_read_amount_parts), onUse = { useAmount = it }) { amount = it }
                FoundItem(stringResource(R.string.finance_reference), found.references, reference, useReference, { it }, onUse = { useReference = it }) { reference = it }
                FoundItem(stringResource(if (moneyOut) R.string.finance_read_paid_to else R.string.finance_read_from), people, person, usePerson, { it },
                    onUse = { usePerson = it }) { person = it }
                FoundItem(stringResource(R.string.finance_note), found.remarks, remark, useRemark, { it }, onUse = { useRemark = it }) { remark = it }
            }
        }
        Button(onClick = {
            runCatching {
                prefs.edit().putBoolean(DATE, useDate).putBoolean(REFERENCE, useReference).putBoolean(PERSON, usePerson)
                    .putBoolean(REMARK, useRemark).apply { if (oneAmount) putBoolean(AMOUNT, useAmount) }.apply()
            }
            onFill(ReceiptFill(
                date = date.takeIf { useDate },
                amount = amount.takeIf { useAmount && oneAmount },
                reference = reference.takeIf { useReference },
                person = person.takeIf { usePerson },
                remark = remark.takeIf { useRemark }))
        }, enabled = !nothing, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_read_fill)) }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_back_to_entry)) }
        if (text.isNotEmpty()) {
            SectionTitle(stringResource(R.string.finance_read_all_text))
            // One line each, so a screen reader can go through the receipt line by line.
            Section { Column(Modifier.padding(16.dp)) { text.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) } } }
        }
    }
}

/** One value found: a tick box saying it; when the receipt shows several, a choice of which (never guessed). */
@Composable
private fun <T> FoundItem(title: String, options: List<T>, chosen: T?, use: Boolean, shown: (T) -> String, enabled: Boolean = true,
                          why: String? = null, onUse: (Boolean) -> Unit, onChoose: (T) -> Unit) {
    if (options.isEmpty()) return
    CheckRow(title, why ?: chosen?.let(shown), use && enabled, enabled = enabled, onChange = onUse)
    if (options.size > 1 && use && enabled) {
        DropDownChoice(stringResource(R.string.finance_read_which, title), options.map { shown(it) to shown(it) }, chosen?.let(shown),
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) { s -> options.firstOrNull { shown(it) == s }?.let(onChoose) }
    }
}

private const val PREFS = "receipt_fill"
private const val DATE = "date"
private const val AMOUNT = "amount"
private const val REFERENCE = "reference"
private const val PERSON = "person"
private const val REMARK = "remark"
