package mv.mns.ngo.ui.documents

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset

/**
 * Android's own view for drawing with a finger, for signatures and drawings on a page: it draws the strokes over an
 * optional [background] (the page being designed), and ticks as each stroke starts and ends. With TalkBack on, a double
 * tap and hold passes the finger's movement to it (TalkBack's own way; apps cannot turn exploring off).
 */
internal class FingerDrawView(context: Context, described: String, private val onStroke: (List<Offset>) -> Unit) : View(context) {
    var enabledNow = true
    var strokes: List<List<Offset>> = emptyList()
        set(value) { field = value; invalidate() }
    var background: Bitmap? = null
        set(value) { field = value; invalidate() }
    var inkColour: Int = Color.BLACK
        set(value) { field = value; ink.color = value; invalidate() }
    private var current = mutableListOf<Offset>()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK; strokeWidth = 5f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    init {
        setBackgroundColor(Color.WHITE)
        contentDescription = described
        isFocusable = true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!enabledNow) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                current = mutableListOf(Offset(event.x, event.y))
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            MotionEvent.ACTION_MOVE -> { current.add(Offset(event.x, event.y)); invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (current.size > 1) onStroke(current.toList())
                current = mutableListOf()
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        background?.let { canvas.drawBitmap(it, Rect(0, 0, it.width, it.height), RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG)) }
        (strokes + listOf(current)).filter { it.size > 1 }.forEach { line ->
            val path = Path().apply { moveTo(line.first().x, line.first().y); line.drop(1).forEach { lineTo(it.x, it.y) } }
            canvas.drawPath(path, ink)
        }
    }
}
