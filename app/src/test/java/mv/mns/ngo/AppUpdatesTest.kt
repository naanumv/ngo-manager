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
     * Owner, 2026-12-21: "Please confirm" was said, Android's screen never came and "Update now" stayed unavailable.
     * Android's request to confirm is kept (not opened from the background, which Android may silently refuse); the
     * page shows it, and "Update now" stays usable to show it again.
     */
    @Test
    fun androidsConfirmationIsKeptForThePage_notOpenedFromTheBackground() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val confirm = android.content.Intent("android.content.pm.action.CONFIRM_INSTALL")
        AppUpdates.InstallReceiver().onReceive(app, android.content.Intent()
            .putExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION)
            .putExtra(android.content.Intent.EXTRA_INTENT, confirm))
        assertNull(org.robolectric.Shadows.shadowOf(app).nextStartedActivity)
        val step = AppUpdates.step.value
        assertTrue(step.toString(), step is AppUpdates.Step.Installing && step.confirm?.action == confirm.action)
        // Shown from a screen the person is looking at.
        AppUpdates.confirm(app, step.let { it as AppUpdates.Step.Installing }.confirm!!)
        assertEquals(confirm.action, org.robolectric.Shadows.shadowOf(app).nextStartedActivity?.action)
        // Cancelled on Android's screen: said, and the person may try again.
        AppUpdates.InstallReceiver().onReceive(app, android.content.Intent()
            .putExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED))
        assertEquals(AppUpdates.Step.Failed(AppUpdates.Problem.INSTALLER), AppUpdates.step.value)
        AppUpdates.clearStep()
    }
}
