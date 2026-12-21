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
        assertEquals(AppUpdates.Info(240, "0.1.240",
            "https://github.com/naanumv/mns-public/releases/download/ngo-0.1.240/NGO-Manager-0.1.240.apk", "AB12", 31457280,
            true, "Notices open several classes."), info)
    }

    @Test
    fun whatsNewIsSaidInTheAppsLanguage() {
        val both = AppUpdates.parse(published.replace("\"publishedAt\"", "\"notesDv\": \"ދިވެހިން\", \"publishedAt\""))!!
        assertEquals("ދިވެހިން", both.notesIn("dv"))
        assertEquals("Notices open several classes.", both.notesIn("en"))
        // Only one language written: that one is shown either way.
        val english = AppUpdates.parse(published)!!
        assertEquals("Notices open several classes.", english.notesIn("dv"))
        assertEquals("ދިވެހިން", english.copy(notes = "", notesDv = "ދިވެހިން").notesIn("en"))
    }

    @Test
    fun onlyASecureAddressIsEverDownloaded() {
        assertNull(AppUpdates.parse(published.replace("https://github.com", "http://github.com")))
    }

    @Test
    fun aDownloadIsUsedOnlyWhenItIsThePublishedFile() {
        val bytes = "NGO Manager".toByteArray()
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = hash.joinToString("") { "%02X".format(it) }
        val info = AppUpdates.parse(published)!!.copy(sha256 = hex, size = bytes.size.toLong())
        assertNull(AppUpdates.sameFile(info, bytes.size.toLong(), hash))
        assertEquals(AppUpdates.Problem.DAMAGED, AppUpdates.sameFile(info, bytes.size - 1L, hash))
        assertEquals(AppUpdates.Problem.DAMAGED, AppUpdates.sameFile(info.copy(sha256 = "00"), bytes.size.toLong(), hash))
    }

    @Test
    fun onlyNgoManagersOwnKeyIsAccepted() {
        assertFalse(AppUpdates.isOurCertificate("another key".toByteArray()))
    }

    @Test
    fun onlyANewerVersionIsOffered() {
        val info = AppUpdates.parse(published)
        assertTrue(AppUpdates.isNewer(info, 235))
        assertFalse(AppUpdates.isNewer(info, 240))
        assertFalse(AppUpdates.isNewer(null, 1))
    }

    @Test
    fun aFileThatIsNotAPublishedVersionIsNeverUsed() {
        assertNull(AppUpdates.parse("<html>Not found</html>"))
        assertNull(AppUpdates.parse("""{"versionName": "0.1.240"}"""))
    }

    /**
     * Owner, 2026-12-21: the installer-session way said "Please confirm", then showed "Update?" and installed nothing.
     * Now Android's own installer screen is opened with the file (as Telegram does), and asked to say when it closes.
     */
    @Test
    fun androidsInstallerIsGivenTheFile_andAsksBack() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val file = java.io.File(app.cacheDir, "update").apply { mkdirs() }.resolve("NGO-Manager-0.1.300.apk").apply { writeText("x") }
        val intent = AppUpdates.installerFor(app, file)
        assertEquals(android.content.Intent.ACTION_INSTALL_PACKAGE, intent.action)
        assertEquals("content", intent.data?.scheme)
        assertEquals(app.packageName + ".files", intent.data?.authority)
        assertTrue(intent.getBooleanExtra(android.content.Intent.EXTRA_RETURN_RESULT, false))
        assertTrue(intent.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
