package mv.mns.ngo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The published version (ngo/update.json, written by .github/scripts/publish_update.py) as the app reads it. */
@RunWith(RobolectricTestRunner::class)
class AppUpdatesTest {
    private val published = """{"versionCode": 240, "versionName": "0.1.240",
        "url": "https://github.com/naanumv/mns-public/releases/download/ngo-0.1.240/NGO-Manager-0.1.240.apk",
        "sha256": "ab12", "size": 31457280, "important": true, "notes": " Notices open several classes. ",
        "publishedAt": "2026-12-07T08:00:00Z", "publishedBy": "Telegram bot", "publishRun": 77}"""

    @Test
    fun aPublishedVersionIsRead() {
        val info = AppUpdates.parse(published)!!
        assertEquals(AppUpdates.Info(240, "0.1.240", "https://github.com/naanumv/mns-public/releases/download/ngo-0.1.240/NGO-Manager-0.1.240.apk",
            "AB12", 31457280, true, "Notices open several classes."), info)
    }

    @Test
    fun onlyANewerVersionIsOffered() {
        val info = AppUpdates.parse(published)
        assertTrue(AppUpdates.isNewer(info, 235))
        assertFalse(AppUpdates.isNewer(info, 240))
        assertFalse(AppUpdates.isNewer(null, 1))
    }

    @Test
    fun anAddressThatIsNotHttpsOrAFileThatIsNotOneIsNeverUsed() {
        assertNull(AppUpdates.parse(published.replace("https://github.com", "http://github.com")))
        assertNull(AppUpdates.parse("<html>Not found</html>"))
        assertNull(AppUpdates.parse("""{"versionName": "0.1.240"}"""))
    }
}
