package mv.mns.ngo.ui.finance

import android.graphics.BitmapFactory
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import mv.mns.ngo.data.ReceiptReading

/**
 * Reads the text on a receipt photo on the phone (Google's text recognition from Google Play services): nothing
 * is sent anywhere to be read. Latin letters and digits only, as bank receipts print them; Thaana is not read.
 */
internal object ReceiptText {
    sealed interface Result {
        data class Read(val lines: List<ReceiptReading.Line>) : Result
        /** [message]: why, in plain words (a text resource). */
        data class Problem(val message: Int) : Result
    }

    suspend fun read(bytes: ByteArray): Result {
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return Result.Problem(R.string.finance_receipt_failed)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val lines = text.textBlocks.flatMap { it.lines }.map { line ->
                val box = line.boundingBox
                ReceiptReading.Line(line.text, box?.left ?: 0, box?.top ?: 0, box?.right ?: 0, box?.bottom ?: 0)
            }
            if (lines.isEmpty()) Result.Problem(R.string.finance_read_nothing) else Result.Read(lines)
        } catch (error: MlKitException) {
            // The reading part is still being fetched by Google Play services (first days after installing), or missing.
            Result.Problem(if (error.errorCode == MlKitException.UNAVAILABLE) R.string.finance_read_not_ready else R.string.finance_read_failed)
        } catch (error: Exception) {
            Result.Problem(R.string.finance_read_failed)
        } finally {
            recognizer.close()
        }
    }
}
