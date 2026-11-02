package mv.mns.ngo.ui.finance

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * A receipt shared into the app (owner, agreed 2026-10-31): the picture is shrunk at once (Android
 * lets the app read a shared picture only for a short while), then waits here until Finance asks
 * what it is for. Only on this phone, never saved anywhere until an entry is saved with it.
 */
object SharedReceipt {
    /** The shrunk picture waiting to be used, or null. Observed, so Home opens Finance when it arrives. */
    var waiting by mutableStateOf<ByteArray?>(null)
        private set

    /** Takes the picture from a share [intent]; true when it was a picture this app could read. */
    fun take(context: Context, intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return false
        val uri: Uri = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)) ?: return false
        waiting = ReceiptImage.shrink(context, uri)
        return waiting != null
    }

    /** The picture was used (or the person chose not to): it is let go. */
    fun done() { waiting = null }
}
