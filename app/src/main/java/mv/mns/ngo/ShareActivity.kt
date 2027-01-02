package mv.mns.ngo

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Where a share or "Open with" arrives (a receipt from the bank app, text, a Word file). It takes what was shared at
 * once, then opens the app in its own window and closes (owner, 2027-01-01). Before, the app itself opened inside the
 * sharing app's window: Recents showed it as that app, and the share stayed with the app's window, so opening it again
 * from Recents, or signing out and in (which starts the screen again), offered the same receipt a second time. Now the
 * app's window never holds a share, so each share is taken exactly once.
 */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Opened again from Recents, a share is not new: nothing is taken twice.
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) {
            mv.mns.ngo.ui.finance.SharedReceipt.take(this, intent) || mv.mns.ngo.ui.home.SharedContent.take(this, intent)
        }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
