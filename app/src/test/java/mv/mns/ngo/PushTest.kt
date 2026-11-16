package mv.mns.ngo

import mv.mns.ngo.data.Push
import org.junit.Assert.assertEquals
import org.junit.Test

/** Sending notifications in the background (owner, 2026-11-15): what is tried again, and what is not. */
class PushTest {
    @Test
    fun sentRefusedOrTriedAgain() {
        assertEquals(Push.Sent.DONE, Push.outcome(200))
        assertEquals(Push.Sent.DONE, Push.outcome(204))
        // Signed out, no access, or a mistake in what was sent: trying again would not help.
        listOf(400, 401, 403, 404, 422).forEach { assertEquals(Push.Sent.REFUSED, Push.outcome(it)) }
        // The bot waking, busy or briefly down: tried again later.
        listOf(429, 500, 502, 503, 504).forEach { assertEquals(Push.Sent.AGAIN, Push.outcome(it)) }
    }
}
