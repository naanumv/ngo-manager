package mv.mns.ngo.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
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
    val taps = NoticeText.taps(line)
    if (taps.isEmpty()) return emptyList()
    // Small buttons side by side under the line (reviewer, 2026-12-21: each one full-width took much room); each its
    // own button for screen readers, with the same words as before.
    val each = taps.mapIndexed { j, tap ->
        val (words, icon) = when (tap.kind) {
            NoticeText.Kind.PHONE -> stringResource(R.string.notice_tap_call, tap.text) to R.drawable.ic_tap_call
            NoticeText.Kind.EMAIL -> stringResource(R.string.notice_tap_email, tap.text) to R.drawable.ic_tap_email
            NoticeText.Kind.LINK -> stringResource(R.string.notice_tap_link, tap.text) to R.drawable.ic_tap_link
        }
        ClassicRow.Chip("$id-$j", words, icon) { if (!openTap(context, tap)) onNoApp() }
    }
    // Several emails in one line (owner, 2026-12-06: a list kept for sending to all): all of them at once, first.
    val emails = taps.filter { it.kind == NoticeText.Kind.EMAIL }.map { it.text }.distinct()
    val all = if (emails.size < 2) emptyList() else {
        val copied = stringResource(R.string.notice_emails_copied)
        listOf(
            ClassicRow.Chip("$id-all-write", pluralStringResource(R.plurals.notice_emails_write_all, emails.size, emails.size), R.drawable.ic_tap_email) {
                if (!writeToAll(context, emails)) onNoApp()
            },
            ClassicRow.Chip("$id-all-copy", pluralStringResource(R.plurals.notice_emails_copy_all, emails.size, emails.size), R.drawable.ic_tap_copy) {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                clip?.setPrimaryClip(android.content.ClipData.newPlainText("emails", emails.joinToString(", ")))
                android.widget.Toast.makeText(context, copied, android.widget.Toast.LENGTH_SHORT).show()
            })
    }
    return listOf(ClassicRow.Chips("$id-taps", all + each))
}

/** The email app opened with every one of [emails] as Bcc, so nobody sees the others' addresses. */
private fun writeToAll(context: Context, emails: List<String>): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:?bcc=" + Uri.encode(emails.joinToString(","))))
        .putExtra(Intent.EXTRA_BCC, emails.toTypedArray()))
    true
} catch (_: ActivityNotFoundException) {
    false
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
