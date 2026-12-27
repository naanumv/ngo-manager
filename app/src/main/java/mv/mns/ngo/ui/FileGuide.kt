package mv.mns.ngo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R

/**
 * How to make the file, the same on every import page (owner, 2026-12-27): one example row read as "column: what goes
 * in it", the formats every import reads, and a sample file to fill in ([sample], from ImportSamples, which imports as
 * it is). Placed after the page's own words about its columns.
 */
@Composable
internal fun FileGuide(sample: List<List<String>>, sheet: String, what: String) {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<Notice?>(null) }
    val header = sample.firstOrNull().orEmpty()
    val example = sample.getOrNull(1).orEmpty()
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.import_example_row), style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
        // One line each, so a screen reader goes through the columns one by one; empty cells are left out.
        header.zip(example).filter { (_, v) -> v.isNotBlank() }.forEach { (column, value) ->
            Text(stringResource(R.string.import_example_cell, column, value.replace("\n", " ")), style = MaterialTheme.typography.bodyLarge)
        }
        Text(stringResource(R.string.import_formats), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    FilledTonalButton(onClick = {
        notice = ShareFile.table(context, sample, sheet.take(31), context.getString(R.string.import_sample_file, what) + ".xlsx")
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_share_sample)) }
    notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
}

/** [FileGuide] as rows, for pages laid out as a list. */
@Composable
internal fun fileGuideRows(sample: List<List<String>>, sheet: String, what: String): List<ClassicRow> {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<Notice?>(null) }
    val header = sample.firstOrNull().orEmpty()
    val example = sample.getOrNull(1).orEmpty()
    return buildList {
        add(ClassicRow.Heading("guide-example", stringResource(R.string.import_example_row)))
        header.zip(example).filter { (_, v) -> v.isNotBlank() }.forEachIndexed { i, (column, value) ->
            add(ClassicRow.Line("guide-cell-$i", value.replace("\n", " "), label = column))
        }
        add(ClassicRow.Line("guide-formats", stringResource(R.string.import_formats)))
        add(ClassicRow.Action("guide-sample", stringResource(R.string.import_share_sample)) {
            notice = ShareFile.table(context, sample, sheet.take(31), context.getString(R.string.import_sample_file, what) + ".xlsx")
        })
        notice?.let { add(ClassicRow.Line("guide-notice", it.spoken(), it.isError, live = true)) }
    }
}
