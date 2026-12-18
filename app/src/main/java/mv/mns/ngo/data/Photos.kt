package mv.mns.ngo.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Members' photos (owner, 2026-12-18): one small square picture per member at
 * organizations/{org}/photos/{person}, kept in the database like receipts so no paid file storage is needed.
 * A member's own new photo is sent for approval as a change ([ChangeRequest.PHOTO]) unless the organisation
 * lets members put it straight away ([MemberForm.photoApproval] off); see the database rules.
 */
class PhotosSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun doc(orgId: String, person: String) = db.document("organizations/$orgId/photos/$person")

    /** The member's photo (null when none), live. */
    fun watch(orgId: String, person: String): Flow<Result<ByteArray?>> =
        doc(orgId, person).watch { if (it.exists()) it.getBlob("jpeg")?.toBytes() else null }

    /** Puts the member's own photo, where the organisation needs no approval for photos. */
    suspend fun put(orgId: String, person: String, jpeg: ByteArray, actor: Actor): ActionResult = attempt(orgId, actor) {
        doc(orgId, person).set(mapOf("jpeg" to Blob.fromBytes(jpeg), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    /** Takes the photo off (the member's own, at any time, or by those who change people). */
    suspend fun remove(orgId: String, person: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        doc(orgId, person).delete().await()
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> Unit): ActionResult = try {
        // Asked of the server first, so that offline it is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}

/** Making a member's photo on the phone: the right way up, square, small. */
object ProfilePhoto {
    /** Pixels on each side: sharp on any phone's profile picture, small to keep. */
    const val SIDE = 512
    /** The most the database rules take (100 KB); the app aims well under it. */
    const val LIMIT = 102_400
    private const val AIM = 70_000

    /**
     * The square kept from a picture [width] by [height]: as wide as the picture's shorter side, in the middle
     * across and, for an upright picture, a little above the middle (where a face usually is). left, top, side.
     */
    fun square(width: Int, height: Int): Triple<Int, Int, Int> {
        val side = minOf(width, height)
        return Triple((width - side) / 2, (height - side) / 4, side)
    }

    /** The picture at [uri] as a square JPEG of at most [LIMIT] bytes; null when it cannot be read. */
    fun make(context: Context, uri: Uri): ByteArray? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIDE) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val turn = resolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        val upright = if (turn == 0) decoded
            else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
        val (left, top, side) = square(upright.width, upright.height)
        val cut = Bitmap.createBitmap(upright, left, top, side, side)
        val small = if (side > SIDE) Bitmap.createScaledBitmap(cut, SIDE, SIDE, true) else cut
        var quality = 85
        var bytes: ByteArray
        do {
            bytes = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
            quality -= 10
        } while (bytes.size > AIM && quality >= 45)
        bytes.takeIf { it.size <= LIMIT }
    }.getOrNull()

    /** Where a photo taken with the camera is put first (the app's own cache, shared with the camera app only). */
    fun cameraFile(context: Context): File = File(context.cacheDir, "shared").apply { mkdirs() }.let { File(it, "photo.jpg") }

    fun uriOf(context: Context, file: File): Uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
}
