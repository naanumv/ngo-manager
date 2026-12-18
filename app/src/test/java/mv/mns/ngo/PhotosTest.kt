package mv.mns.ngo

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.Blob
import mv.mns.ngo.data.ChangeRequest
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.ProfilePhoto
import mv.mns.ngo.ui.members.Avatar
import mv.mns.ngo.ui.members.RequestsScreen
import mv.mns.ngo.ui.members.initials
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream

/** Members' photos: made square, said to a screen reader, and approved by looking at them. */
@RunWith(RobolectricTestRunner::class)
class PhotosTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun jpeg(): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it)
    }.toByteArray()

    @Test
    fun theSquareKept_isTheMiddleAcross_andAboveTheMiddleOfAnUprightPicture() {
        assertEquals(Triple(0, 250, 3000), ProfilePhoto.square(3000, 4000))
        assertEquals(Triple(500, 0, 3000), ProfilePhoto.square(4000, 3000))
        assertEquals(Triple(0, 0, 512), ProfilePhoto.square(512, 512))
        // What the rules take (100 KB) and what the app keeps to.
        assertTrue(ProfilePhoto.LIMIT == 102_400)
    }

    @Test
    fun initials_areTheFirstAndLastNames() {
        assertEquals("AA", initials("Aishath  Ali"))
        assertEquals("MS", initials("Muhammad Ali Salih"))
        assertEquals("N", initials("Naanu"))
        assertEquals("", initials("  "))
    }

    @Test
    fun turningPhotosOnOrOff_andTheirApprovalAndRules_isInTheHistory() {
        val before = MemberForm(emptyList())
        assertEquals(listOf("@photos:off"), MemberForm.changes(before, before.copy(photos = false)))
        assertEquals(listOf("@photoapproval:off", "@photorules"),
            MemberForm.changes(before, before.copy(photoApproval = false, photoRules = "Face clearly seen")))
    }

    @Test
    fun aPhotoIsReadAsWhose_andInitialsAreNotRead() {
        val photo = jpeg()
        compose.setContent { NgoTheme { Column {
            Avatar(photo, "Aishath Ali", 96.dp, description = "Photo of Aishath Ali")
            Avatar(null, "Hassan Ali", 96.dp)
        } } }
        compose.onNodeWithContentDescription("Photo of Aishath Ali").assertExists()
        compose.onNodeWithText("HA").assertDoesNotExist()
    }

    @Test
    fun aNewPhotoIsShownToWhoeverApprovesIt() {
        val aminath = Person("p1", "Aminath Ali")
        val request = ChangeRequest("r1", "p1", "Aminath Ali", "aminath@b.mv", mapOf(ChangeRequest.PHOTO to Blob.fromBytes(jpeg())), ChangeRequest.WAITING, null)
        val decided = mutableListOf<Boolean>()
        compose.setContent {
            NgoTheme { RequestsScreen(MemberForm(emptyList()), listOf(Triple(request, aminath, emptyMap())), busy = false, notice = null,
                onDecide = { _, ok -> decided += ok }, onBack = {}) }
        }
        compose.onNodeWithText("New photo").assertExists()
        compose.onNodeWithContentDescription("New photo of Aminath Ali").assertExists()
        compose.onNode(hasText("Approve for Aminath Ali") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf(true), decided)
    }
}
