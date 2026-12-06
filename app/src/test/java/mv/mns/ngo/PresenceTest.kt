package mv.mns.ngo

import mv.mns.ngo.data.Presence
import org.junit.Assert.assertEquals
import org.junit.Test

/** Online only while the app is open on the screen and heard from lately; otherwise last seen (owner, 2026-12-06). */
class PresenceTest {
    @Test
    fun onlineWhileOpenAndHeardFrom_elseLastSeen() {
        val at = 1_000_000_000L
        assertEquals(true, Presence(online = true, at = at).onlineAt(at + 60_000))
        // Left the screen: last seen then, at once.
        assertEquals(false, Presence(online = false, at = at).onlineAt(at + 1_000))
        // Said open, then nothing more (the phone switched off): no longer online after a few minutes.
        assertEquals(true, Presence(online = true, at = at).onlineAt(at + Presence.FRESH))
        assertEquals(false, Presence(online = true, at = at).onlineAt(at + Presence.FRESH + 1))
    }
}
