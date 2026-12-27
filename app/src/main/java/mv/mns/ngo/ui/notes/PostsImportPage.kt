package mv.mns.ngo.ui.notes

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.Note
import mv.mns.ngo.data.PostsImport
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken

/**
 * Bringing posts kept elsewhere into a group as its quiet posts (owner, 2026-12-05): a file (Excel or CSV), each post
 * read from it listed with its title, day and writer, ticked to bring in or left out, so the same file brought into
 * each committee keeps only that committee's. Nobody is told (they are old); one bringing-in can be undone.
 */
@Composable
internal fun PostsImportPage(groupName: String, existing: List<Note>, busy: Boolean, notice: Notice?,
                             onBringIn: (List<PostsImport.Post>) -> Unit, onUndo: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var posts by remember { mutableStateOf<List<PostsImport.Post>?>(null) }
    var unreadable by remember { mutableStateOf(false) }
    // Rows left out, by their row in the sheet.
    var leftOut by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val read = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            PostsImport.read(if (Xlsx.isXlsx(bytes)) Xlsx.read(bytes) else Table.parse(bytes.toString(Charsets.UTF_8)))
        }.getOrNull()
        posts = read; unreadable = read.isNullOrEmpty()
        // Already here, or maybe (the same day, another title): left out unless ticked, so nothing comes in twice.
        leftOut = PostsImport.alreadyHere(read.orEmpty(), existing.map { Triple(it.title, it.text, it.writtenOn) }).keys.toList()
    }
    BackHandler(enabled = !busy, onBack = onBack)
    // Bringing-ins already done here, newest first, each to undo.
    val done = existing.filter { it.importId.isNotEmpty() }.groupBy { it.importId }.entries.sortedByDescending { it.key }
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.posts_import_intro, groupName)))
        // How to make the file, until one is chosen (owner, 2026-12-27).
        if (posts == null) addAll(mv.mns.ngo.ui.fileGuideRows(mv.mns.ngo.data.ImportSamples.posts(), "Posts",
            stringResource(R.string.posts_import_heading, groupName)))
        add(ClassicRow.Action("choose", stringResource(R.string.import_choose_file), if (posts == null) ClassicRow.FILLED else ClassicRow.OUTLINED,
            enabled = !busy) { choose.launch(arrayOf("*/*")) })
        if (unreadable) add(ClassicRow.Line("unreadable", stringResource(R.string.posts_import_unreadable), error = true, live = true))
        val found = posts.orEmpty()
        if (found.isNotEmpty()) {
            val chosen = found.filter { it.row !in leftOut }
            add(ClassicRow.Line("found", pluralStringResource(R.plurals.posts_import_found, found.size, found.size, chosen.size), live = true))
            add(ClassicRow.Action("bring", pluralStringResource(R.plurals.posts_import_button, chosen.size, chosen.size), ClassicRow.FILLED,
                enabled = !busy && chosen.isNotEmpty()) { onBringIn(chosen) })
            add(ClassicRow.Heading("h-posts", stringResource(R.string.posts_import_each)))
            val here = PostsImport.alreadyHere(found, existing.map { Triple(it.title, it.text, it.writtenOn) })
            val alreadyWord = stringResource(R.string.posts_import_already)
            val maybeWord = stringResource(R.string.posts_import_maybe)
            if (here.isNotEmpty()) add(ClassicRow.Line("here", pluralStringResource(R.plurals.posts_import_here, here.size, here.size)))
            found.forEach { p ->
                add(ClassicRow.Toggle("p-${p.row}", p.title.ifBlank { p.text.lineSequence().first() },
                    listOfNotNull(when (here[p.row]) { PostsImport.ALREADY -> alreadyWord; PostsImport.MAYBE -> maybeWord; else -> null },
                        p.date.ifBlank { null }?.let { Dates.shown(it) }, p.writer.ifBlank { null }).joinToString(", ").ifBlank { null },
                    checked = p.row !in leftOut, enabled = !busy) { on -> leftOut = if (on) leftOut - p.row else leftOut + p.row })
            }
        }
        if (done.isNotEmpty()) {
            add(ClassicRow.Heading("h-done", stringResource(R.string.posts_import_done_heading)))
            done.forEach { (id, notes) ->
                add(ClassicRow.Action("undo-$id", pluralStringResource(R.plurals.posts_import_undo, notes.size, notes.size), enabled = !busy) { onUndo(id) })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notice_cancel), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = { NotesHeading(stringResource(R.string.posts_import_heading, groupName)) }, rows = rows)
}
