package helium314.keyboard.latin.suggestions

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import com.google.mlkit.vision.barcode.common.Barcode

/**
 * หลักการ mapping พิกัด (สำคัญมาก):
 *
 * CameraX ส่ง ImageProxy ในแนว landscape เสมอ เช่น imgW=1280, imgH=720
 * แต่กล้องที่โทรศัพท์ถือ portrait จะมี rotation=90
 *
 * ML Kit รับ InputImage.fromMediaImage(mediaImage, rotation=90)
 * แล้วคืน cornerPoints ใน "logical image space" หลัง rotate แล้ว
 * ซึ่งมีขนาด: logicalW = imgH = 720, logicalH = imgW = 1280
 *
 * PreviewView (FILL_CENTER by default) แสดง logical image นั้นบนหน้าจอ
 * โดย scale แบบ FIT_CENTER:
 *   scale = min(viewW/logicalW, viewH/logicalH)
 *   offsetX = (viewW - logicalW*scale) / 2
 *   offsetY = (viewH - logicalH*scale) / 2
 *
 * ดังนั้น mapping: viewX = cornerX * scale + offsetX
 */
class ScannerFrameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // ── Paints ────────────────────────────────────────────────────
    private val dimPaint = Paint().apply { color = Color.argb(150, 0, 0, 0) }
    private val clearPaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val cornerPaint = Paint().apply {
        color = Color.parseColor("#00CC44"); strokeWidth = 8f
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; isAntiAlias = true
    }
    private val frameBorderPaint = Paint().apply {
        color = Color.argb(80, 255, 255, 255); strokeWidth = 1.5f
        style = Paint.Style.STROKE; isAntiAlias = true
    }
    private val barcodeLinePaint = Paint().apply {
        color = Color.parseColor("#4499FF"); strokeWidth = 6f
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; isAntiAlias = true
    }
    private val barcodeFillPaint = Paint().apply {
        color = Color.parseColor("#554499FF"); style = Paint.Style.FILL
    }
    private val dotPaint = Paint().apply {
        color = Color.parseColor("#FFDD00"); style = Paint.Style.FILL; isAntiAlias = true
    }
    private val qrBoxPaint = Paint().apply {
        color = Color.parseColor("#00CC44"); strokeWidth = 5f
        style = Paint.Style.STROKE; isAntiAlias = true
    }
    private val qrFillPaint = Paint().apply {
        color = Color.parseColor("#3300CC44"); style = Paint.Style.FILL
    }

    // ── State ─────────────────────────────────────────────────────
    val frameRect = RectF()
    private val cornerLen = 60f
    private var mappedCorners: Array<PointF>? = null
    private var isQrType = false

    /** true ถ้า barcode ที่ตรวจพบอยู่ใน frameRect */
    var isInsideFrame: Boolean = false
        private set

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val frameW = w * 0.88f
        val frameH = h * 0.38f
        val cx = w / 2f; val cy = h * 0.47f
        frameRect.set(cx - frameW / 2, cy - frameH / 2, cx + frameW / 2, cy + frameH / 2)
        invalidate()
    }

    /**
     * @param imgW  width ของ ImageProxy buffer (landscape, raw)
     * @param imgH  height ของ ImageProxy buffer (landscape, raw)
     * @param rotation  imageProxy.imageInfo.rotationDegrees (90 บนโทรศัพท์ portrait)
     */
    fun showDetectedBarcode(barcode: Barcode, imgW: Int, imgH: Int, rotation: Int) {
        isQrType = barcode.format == Barcode.FORMAT_QR_CODE ||
            barcode.format == Barcode.FORMAT_DATA_MATRIX ||
            barcode.format == Barcode.FORMAT_AZTEC ||
            barcode.format == Barcode.FORMAT_PDF417

        // ขนาด logical image ที่ ML Kit ใช้ (หลัง rotate)
        val logicalW = if (rotation == 90 || rotation == 270) imgH.toFloat() else imgW.toFloat()
        val logicalH = if (rotation == 90 || rotation == 270) imgW.toFloat() else imgH.toFloat()

        // FIT_CENTER scale
        val viewW = width.toFloat(); val viewH = height.toFloat()
        val scale = minOf(viewW / logicalW, viewH / logicalH)
        val offX = (viewW - logicalW * scale) / 2f
        val offY = (viewH - logicalH * scale) / 2f

        // map corners
        val rawCorners = barcode.cornerPoints
        val pts: Array<PointF> = if (rawCorners != null && rawCorners.size == 4) {
            Array(4) { i -> PointF(rawCorners[i].x * scale + offX, rawCorners[i].y * scale + offY) }
        } else {
            val box = barcode.boundingBox ?: run { isInsideFrame = false; postInvalidate(); return }
            arrayOf(
                PointF(box.left  * scale + offX, box.top    * scale + offY),
                PointF(box.right * scale + offX, box.top    * scale + offY),
                PointF(box.right * scale + offX, box.bottom * scale + offY),
                PointF(box.left  * scale + offX, box.bottom * scale + offY)
            )
        }

        // เช็ค center อยู่ใน frameRect ไหม
        val cx = (pts[0].x + pts[2].x) / 2f
        val cy = (pts[0].y + pts[2].y) / 2f
        isInsideFrame = frameRect.contains(cx, cy)

        mappedCorners = pts
        postInvalidate()
    }

    fun clearDetected() {
        mappedCorners = null
        isInsideFrame = false
        postInvalidate()
    }

    // ── Draw ──────────────────────────────────────────────────────
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // dim overlay + punch hole
        val sc = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
        canvas.drawRoundRect(frameRect, 12f, 12f, clearPaint)
        canvas.restoreToCount(sc)

        canvas.drawRoundRect(frameRect, 12f, 12f, frameBorderPaint)
        drawCorners(canvas)

        // แสดง highlight เฉพาะเมื่ออยู่ใน frame
        val corners = mappedCorners
        if (corners != null && isInsideFrame) {
            if (isQrType) drawQrHighlight(canvas, corners)
            else drawBarcodeHighlight(canvas, corners)
        }
    }

    private fun drawBarcodeHighlight(canvas: Canvas, pts: Array<PointF>) {
        // fill
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y)
            lineTo(pts[2].x, pts[2].y); lineTo(pts[3].x, pts[3].y); close()
        }
        canvas.drawPath(path, barcodeFillPaint)

        // center line (midLeft → midRight)
        val mlX = (pts[0].x + pts[3].x) / 2f; val mlY = (pts[0].y + pts[3].y) / 2f
        val mrX = (pts[1].x + pts[2].x) / 2f; val mrY = (pts[1].y + pts[2].y) / 2f
        val bH = Math.hypot((pts[3].x - pts[0].x).toDouble(), (pts[3].y - pts[0].y).toDouble()).toFloat()
        barcodeLinePaint.strokeWidth = (bH * 0.25f).coerceIn(4f, 16f)
        canvas.drawLine(mlX, mlY, mrX, mrY, barcodeLinePaint)

        val dotR = barcodeLinePaint.strokeWidth * 0.8f
        canvas.drawCircle(mlX, mlY, dotR, dotPaint)
        canvas.drawCircle(mrX, mrY, dotR, dotPaint)
    }

    private fun drawQrHighlight(canvas: Canvas, pts: Array<PointF>) {
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y)
            lineTo(pts[2].x, pts[2].y); lineTo(pts[3].x, pts[3].y); close()
        }
        canvas.drawPath(path, qrFillPaint)
        canvas.drawPath(path, qrBoxPaint)
    }

    private fun drawCorners(canvas: Canvas) {
        val l = frameRect.left; val t = frameRect.top
        val r = frameRect.right; val b = frameRect.bottom; val cl = cornerLen
        canvas.drawLine(l, t + cl, l, t, cornerPaint); canvas.drawLine(l, t, l + cl, t, cornerPaint)
        canvas.drawLine(r - cl, t, r, t, cornerPaint); canvas.drawLine(r, t, r, t + cl, cornerPaint)
        canvas.drawLine(l, b - cl, l, b, cornerPaint); canvas.drawLine(l, b, l + cl, b, cornerPaint)
        canvas.drawLine(r - cl, b, r, b, cornerPaint); canvas.drawLine(r, b, r, b - cl, cornerPaint)
    }
}
