package mv.mns.ngo.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.NoticeText

/**
 * After a line of text, a button for each phone number, email and link in it: calling opens the phone's dialer,
 * writing opens the email app, a link opens the browser. On notices, notes, groups' quiet posts and policies alike
 * (owner, 2026-12-06: the old notices brought in had emails and numbers that could not be tapped). A list of emails
 * with commas stays one line to read, with one button for each email. [onNoApp]: no app on the phone opens it.
 */
@Composable
fun tapRows(id: String, line: String, onNoApp: () -> Unit): List<ClassicRow> {
    val context = LocalContext.current
    return NoticeText.taps(line).mapIndexed { j, tap ->
        val words = when (tap.kind) {
            NoticeText.Kind.PHONE -> stringResource(R.string.notice_tap_call, tap.text)
            NoticeText.Kind.EMAIL -> stringResource(R.string.notice_tap_email, tap.text)
            NoticeText.Kind.LINK -> stringResource(R.string.notice_tap_link, tap.text)
        }
        ClassicRow.Action("$id-$j", words) { if (!openTap(context, tap)) onNoApp() }
    }
}

private fun openTap(context: Context, tap: NoticeText.Tap): Boolean {
    val action = when (tap.kind) {
        NoticeText.Kind.PHONE -> Intent.ACTION_DIAL
        NoticeText.Kind.EMAIL -> Intent.ACTION_SENDTO
        NoticeText.Kind.LINK -> Intent.ACTION_VIEW
    }
    return try {
        context.startActivity(Intent(action, Uri.parse(tap.target)))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
