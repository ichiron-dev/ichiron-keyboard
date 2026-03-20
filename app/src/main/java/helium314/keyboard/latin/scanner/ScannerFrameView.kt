// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.scanner

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.hypot

class ScannerFrameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val dp = context.resources.displayMetrics.density

    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.FILL
    }

    // Corner brackets — white, thicker for visibility
    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f * dp
        strokeCap = Paint.Cap.SQUARE
    }

    // Red overlay drawn on detected barcode/QR
    private val detectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 50, 50)
        strokeWidth = 3f * dp
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }

    private val frameRect = RectF()
    private val cornerLen = 24f * dp

    // Current barcode/QR detection — null means nothing detected
    private var currentDetection: BarcodeDetection? = null

    init {
        // Required for PorterDuff.Mode.CLEAR to work with hardware acceleration
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    /** Called from the main thread whenever a new detection result arrives. */
    fun updateDetection(detection: BarcodeDetection?) {
        currentDetection = detection
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val frameWidth = w * 0.95f
        val frameHeight = h * 0.40f
        val left = (w - frameWidth) / 2f
        val top = h * 0.26f
        frameRect.set(left, top, left + frameWidth, top + frameHeight)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Save layer so CLEAR mode works correctly
        val saveCount = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)

        // Dark overlay covering entire view
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), overlayPaint)

        // Cut out transparent scan rectangle
        val radius = 4f * dp
        canvas.drawRoundRect(frameRect, radius, radius, clearPaint)

        canvas.restoreToCount(saveCount)

        // Corner brackets (drawn after restore — always visible over overlay)
        drawCorners(canvas)

        // Dynamic detection overlay — only drawn when a barcode/QR is detected
        drawDetection(canvas)
    }

    private fun drawDetection(canvas: Canvas) {
        val detection = currentDetection ?: return
        val corners = detection.corners
        if (corners.size < 4) return

        // Convert normalized (0..1) coords to pixel coords
        val pts = corners.map { (nx, ny) -> Pair(nx * width, ny * height) }

        if (detection.isQrCode) {
            // Draw quadrilateral frame tracing the 4 corners of the QR code
            val path = Path()
            path.moveTo(pts[0].first, pts[0].second)
            for (i in 1 until pts.size) {
                path.lineTo(pts[i].first, pts[i].second)
            }
            path.close()
            canvas.drawPath(path, detectionPaint)
        } else {
            // Draw a center line along the long axis of the 1D barcode.
            // ML Kit cornerPoints: [TL, TR, BR, BL] (clockwise from top-left of barcode).
            // Long axis = direction of the longer pair of opposite edges.
            val e01x = pts[1].first - pts[0].first
            val e01y = pts[1].second - pts[0].second
            val len01 = hypot(e01x, e01y).toFloat()

            val e12x = pts[2].first - pts[1].first
            val e12y = pts[2].second - pts[1].second
            val len12 = hypot(e12x, e12y).toFloat()

            // Center of barcode
            val cx = pts.map { it.first }.average().toFloat()
            val cy = pts.map { it.second }.average().toFloat()

            // Unit vector along long axis + half-length for line extent
            val ldx: Float; val ldy: Float; val halfLen: Float
            if (len01 >= len12) {
                ldx = e01x / len01; ldy = e01y / len01; halfLen = len01 / 2f
            } else {
                ldx = e12x / len12; ldy = e12y / len12; halfLen = len12 / 2f
            }

            canvas.drawLine(
                cx - ldx * halfLen, cy - ldy * halfLen,
                cx + ldx * halfLen, cy + ldy * halfLen,
                detectionPaint
            )
        }
    }

    private fun drawCorners(canvas: Canvas) {
        val l = frameRect.left
        val t = frameRect.top
        val r = frameRect.right
        val b = frameRect.bottom
        val cl = cornerLen

        // Top-left
        canvas.drawLine(l, t + cl, l, t, cornerPaint)
        canvas.drawLine(l, t, l + cl, t, cornerPaint)

        // Top-right
        canvas.drawLine(r - cl, t, r, t, cornerPaint)
        canvas.drawLine(r, t, r, t + cl, cornerPaint)

        // Bottom-left
        canvas.drawLine(l, b - cl, l, b, cornerPaint)
        canvas.drawLine(l, b, l + cl, b, cornerPaint)

        // Bottom-right
        canvas.drawLine(r - cl, b, r, b, cornerPaint)
        canvas.drawLine(r, b, r, b - cl, cornerPaint)
    }

    /**
     * Returns the scan frame as normalized coordinates (0..1) relative to this view.
     * Used by BarcodeAnalyzer to restrict scanning to this region.
     */
    fun getScanFrameNormalized(): RectF {
        if (width == 0 || height == 0) {
            return RectF(0.025f, 0.26f, 0.975f, 0.66f)
        }
        return RectF(
            frameRect.left / width,
            frameRect.top / height,
            frameRect.right / width,
            frameRect.bottom / height
        )
    }
}
