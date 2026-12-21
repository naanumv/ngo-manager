package mv.mns.ngo.ui.members

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.PhotosSource
import mv.mns.ngo.data.ProfilePhoto
import mv.mns.ngo.data.SelfServiceSource
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow

/**
 * A member's picture in a circle: their photo, or their initials on the theme's colour when they have none.
 * [description] is what a screen reader says for the photo; null where the words around it already say whose
 * it is (the initials are never read: the name is always beside them).
 */
@Composable
fun Avatar(photo: ByteArray?, name: String, size: Dp, description: String? = null, modifier: Modifier = Modifier) {
    val image = remember(photo) { photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    if (image != null) {
        Image(image, contentDescription = description, contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape).let { if (description == null) it.clearAndSetSemantics {} else it })
    } else {
        Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clearAndSetSemantics {},
            contentAlignment = Alignment.Center) {
            Text(initials(name), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = (size.value * 0.38f).sp,
                style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** "Aishath Ali" -> "AA"; one name -> its first letter. */
internal fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { words ->
        listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull()).joinToString("") { it.take(1).uppercase() }
    }

/**
 * "My photo": the photo now (or none), one waiting for approval, the organisation's photo rules, and taking or
 * choosing a new one. A new photo is shown before it is sent, then sent for approval, or put at once where the
 * organisation needs no approval. Removing one's own photo is asked once on the page.
 */
@Composable
internal fun MyPhotoPage(
    orgId: String,
    memberId: String,
    name: String,
    current: ByteArray?,
    waiting: Boolean,
    rules: String,
    approval: Boolean,
    actor: Actor,
    self: SelfServiceSource,
    photos: PhotosSource,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf<ByteArray?>(null) }
    var making by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    var removing by remember { mutableStateOf(false) }
    fun use(uri: android.net.Uri?) {
        if (uri == null) return
        making = true
        notice = null
        scope.launch {
            val made = withContext(Dispatchers.Default) { ProfilePhoto.make(context, uri) }
            making = false
            if (made == null) notice = R.string.my_photo_failed to true else chosen = made
        }
    }
    fun run(done: Int, action: suspend () -> ActionResult) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = done to false; chosen = null; removing = false }
                is ActionResult.Problem -> notice = result.message to true
            }
            busy = false
        }
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { use(it) }
    val cameraFile = remember { ProfilePhoto.cameraFile(context) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) use(ProfilePhoto.uriOf(context, cameraFile)) }
    val idle = !busy && !making
    BackHandler(enabled = idle) { if (chosen != null) chosen = null else onDone() }

    val newPhoto = chosen
    val rows = buildList {
        when {
            making -> add(ClassicRow.Line("busy", stringResource(R.string.my_photo_working), live = true))
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", stringResource(notice!!.first), notice!!.second, live = true))
        }
        if (newPhoto != null) {
            add(ClassicRow.Line("ready", stringResource(if (approval) R.string.my_photo_ready_approval else R.string.my_photo_ready)))
            add(ClassicRow.Action("send", stringResource(if (approval) R.string.my_photo_send else R.string.my_photo_use), ClassicRow.FILLED, enabled = idle) {
                run(if (approval) R.string.my_photo_sent else R.string.my_photo_saved) {
                    if (approval) self.suggestPhoto(orgId, memberId, name, newPhoto, actor) else photos.put(orgId, memberId, newPhoto, actor)
                }
            })
            add(ClassicRow.Action("drop", stringResource(R.string.my_photo_drop), enabled = idle) { chosen = null })
            return@buildList
        }
        add(ClassicRow.Line("now", stringResource(if (current != null) R.string.my_photo_has else R.string.my_photo_none)))
        if (waiting) add(ClassicRow.Line("waiting", stringResource(R.string.my_photo_waiting)))
        if (rules.isNotBlank()) {
            add(ClassicRow.Heading("h-rules", stringResource(R.string.my_photo_rules_heading)))
            add(ClassicRow.Line("rules", rules.trim()))
        }
        add(ClassicRow.Action("take", stringResource(R.string.my_photo_take), ClassicRow.FILLED, enabled = idle) {
            runCatching { take.launch(ProfilePhoto.uriOf(context, cameraFile)) }
        })
        add(ClassicRow.Action("choose", stringResource(R.string.my_photo_choose), enabled = idle) {
            choose.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        })
        if (current != null) {
            if (!removing) add(ClassicRow.Action("remove", stringResource(R.string.my_photo_remove), enabled = idle) { removing = true })
            else {
                add(ClassicRow.Line("remove-confirm", stringResource(if (approval) R.string.my_photo_remove_confirm_approval else R.string.my_photo_remove_confirm),
                    error = true, live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.my_photo_remove_yes), ClassicRow.DANGER, enabled = idle) {
                    run(R.string.my_photo_removed) { photos.remove(orgId, memberId, actor) }
                })
                add(ClassicRow.Action("remove-no", stringResource(R.string.my_photo_keep), enabled = idle) { removing = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.my_photo_back), enabled = idle, onClick = onDone))
    }
    ClassicPage(top = {
        Heading(stringResource(if (newPhoto != null) R.string.my_photo_new_heading else R.string.my_photo_heading))
        val shown = newPhoto ?: current
        Avatar(shown, name, 200.dp,
            description = shown?.let { stringResource(if (newPhoto != null) R.string.my_photo_new_heading else R.string.photo_yours) },
            modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).padding(vertical = 8.dp))
    }, rows = rows, focusId = if (newPhoto != null) "ready" else null)
}
