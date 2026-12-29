package mv.mns.ngo.ui.quizzes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.QuizImport
import mv.mns.ngo.data.QuizQuestion
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.chosenFileName
import mv.mns.ngo.ui.home.SharedContent

/**
 * Questions brought in from a document (owner, 2026-12-28): how to write it, with an example; a Word or text file, or
 * the text pasted (a document shared in or opened with the app comes already filled in); Check says each question as it
 * was understood and anything that could not be read; Add puts them in the quiz, to look over before saving.
 */
@Composable
internal fun QuizImportPage(shared: String?, busy: Boolean, onAdd: (QuizImport.Read) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf(shared.orEmpty()) }
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    var read by remember { mutableStateOf(shared?.let { QuizImport.read(it, ::newQuestionId) }) }
    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val words = if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) SharedContent.docxText(bytes).orEmpty()
                else bytes.toString(Charsets.UTF_8)
            text = words
            fileName = chosenFileName(context, uri)
            read = QuizImport.read(words, ::newQuestionId)
            status = null
        }.onFailure { status = R.string.import_file_unreadable }
    }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { Text(stringResource(R.string.quiz_import), style = MaterialTheme.typography.headlineMedium, modifier = paragraph.semantics { heading() }) }) {
        Text(stringResource(R.string.quiz_import_how), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        SectionTitle(stringResource(R.string.quiz_import_example_title))
        Text(stringResource(R.string.quiz_import_example), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        SectionTitle(stringResource(R.string.import_add_heading))
        fileName?.let { Text(stringResource(R.string.import_file_name, it), style = MaterialTheme.typography.bodyLarge, modifier = paragraph) }
        Button(onClick = { chooseFile.launch(arrayOf("text/plain", SharedContent.DOCX, "application/octet-stream")) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_choose_document)) }
        TextInput(text, { text = it; read = null }, stringResource(R.string.quiz_import_paste), kind = InputKind.Lines, enabled = !busy)
        status?.let { StatusText(stringResource(it), isError = true, paragraph) }
        OutlinedButton(onClick = { read = QuizImport.read(text, ::newQuestionId) }, enabled = !busy && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_check)) }
        read?.let { r ->
            SectionTitle(stringResource(R.string.import_check_heading))
            StatusText(pluralStringResource(R.plurals.quiz_import_ready, r.questions.size, r.questions.size), isError = r.questions.isEmpty(), paragraph)
            r.problems.forEach { p -> StatusText(stringResource(R.string.quiz_import_problem, p.number, stringResource(p.message)), isError = true, paragraph) }
            // Each question as it was understood: its words, how it is answered, and its right answer.
            r.questions.forEachIndexed { i, q ->
                val key = r.keys[q.id]
                val right = when (q.kind) {
                    QuizQuestion.WRITTEN -> key?.texts.orEmpty().joinToString(", ")
                    else -> key?.picks.orEmpty().mapNotNull { q.options.getOrNull(it) }.joinToString(", ")
                }
                Text(stringResource(R.string.quiz_import_said, i + 1, q.text, stringResource(kindWord(q.kind)), right,
                    pluralStringResource(R.plurals.quiz_points_said, q.points, q.points)), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            }
            if (r.questions.isNotEmpty()) Button(onClick = { onAdd(r) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(pluralStringResource(R.plurals.quiz_import_add, r.questions.size, r.questions.size))
            }
        }
        TextButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

private fun kindWord(kind: String): Int = when (kind) {
    QuizQuestion.MANY -> R.string.quiz_kind_many
    QuizQuestion.WRITTEN -> R.string.quiz_kind_written
    else -> R.string.quiz_kind_one
}

private fun newQuestionId(): String = java.util.UUID.randomUUID().toString().take(8)
