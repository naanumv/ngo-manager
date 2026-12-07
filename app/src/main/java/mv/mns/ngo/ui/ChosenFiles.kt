package mv.mns.ngo.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/**
 * The name a chosen file is shown and said by ("attendance.xlsx"), as the phone names it (owner, 2026-12-07: a file
 * showed as "document:1000103240"); the last part of its address when the phone gives no name.
 */
fun chosenFileName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
