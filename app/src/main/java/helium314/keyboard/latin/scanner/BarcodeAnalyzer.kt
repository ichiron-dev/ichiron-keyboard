// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.scanner

import android.graphics.RectF
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Holds the detected barcode/QR position in normalized (0..1) view coordinates.
 * [isQrCode] = true → draw quadrilateral frame; false → draw center line along long axis.
 */
data class BarcodeDetection(
    val isQrCode: Boolean,
    /** 4 corner points in normalized (0..1) view coordinates (clockwise from top-left). */
    val corners: List<Pair<Float, Float>>
)

class BarcodeAnalyzer(
    /** Normalized (0..1) scan region in VIEW coordinates. Null = accept anywhere. */
    private val scanRegionNormalized: RectF? = null,
    /** Called every analysis frame with the current detection (null = nothing in scan frame). */
    private val onDetection: ((BarcodeDetection?) -> Unit)? = null,
    private val onResult: (Barcode) -> Unit
) : ImageAnalysis.Analyzer {

    private val processing = AtomicBoolean(false)
    private val stopped = AtomicBoolean(false)

    // Double-confirm: require same value read consecutively to prevent misreads
    @Volatile private var lastValue: String? = null
    @Volatile private var confirmCount = 0
    private val requiredConfirms = 2

    fun stop() { stopped.set(true) }
    fun close() { stopped.set(true); scanner.close() }

    private val options = BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
            Barcode.FORMAT_QR_CODE,
            Barcode.FORMAT_CODE_128,
            Barcode.FORMAT_CODE_39,
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODABAR,
            Barcode.FORMAT_ITF
        )
        .build()

    private val scanner = BarcodeScanning.getClient(options)

    @ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        if (stopped.get() || processing.get()) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image ?: run {
            imageProxy.close()
            return
        }

        processing.set(true)

        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                var detected: BarcodeDetection? = null
                for (barcode in barcodes) {
                    val value = barcode.rawValue ?: continue

                    if (!isBarcodeInScanRegion(barcode, imageProxy)) {
                        android.util.Log.d("IchironScan", "Barcode '$value' outside scan frame — ignored")
                        continue
                    }

                    val corners = mapCornerPoints(barcode, imageProxy)
                    detected = BarcodeDetection(barcode.format == Barcode.FORMAT_QR_CODE, corners)

                    if (value == lastValue) {
                        confirmCount++
                        if (confirmCount >= requiredConfirms) {
                            android.util.Log.d("IchironScan",
                                "Barcode confirmed ($confirmCount reads): $value format=${barcode.format}")
                            onResult(barcode)
                        }
                    } else {
                        android.util.Log.d("IchironScan",
                            "Barcode candidate: $value (prev=$lastValue)")
                        lastValue = value
                        confirmCount = 1
                    }
                    break
                }
                onDetection?.invoke(detected)
            }
            .addOnCompleteListener {
                processing.set(false)
                imageProxy.close()
            }
    }

    /**
     * ML Kit processes the image AFTER applying [rotationDegrees] internally, so the returned
     * corner/bounding-box coordinates are already in the display-oriented (rotated) space.
     * For rotation 90° or 270° the display width = sensor height and vice versa.
     * We normalise directly by the display dimensions — NO additional rotation needed.
     */
    private fun normalizeToView(x: Float, y: Float, imageProxy: ImageProxy): Pair<Float, Float> {
        val rotation = imageProxy.imageInfo.rotationDegrees
        val displayW = if (rotation == 90 || rotation == 270)
            imageProxy.height.toFloat() else imageProxy.width.toFloat()
        val displayH = if (rotation == 90 || rotation == 270)
            imageProxy.width.toFloat() else imageProxy.height.toFloat()
        return Pair(
            (x / displayW).coerceIn(0f, 1f),
            (y / displayH).coerceIn(0f, 1f)
        )
    }

    /**
     * Maps barcode corner points from sensor coordinates to normalized view coordinates.
     * Falls back to synthesized corners from [boundingBox] if [cornerPoints] is unavailable.
     */
    private fun mapCornerPoints(barcode: Barcode, imageProxy: ImageProxy): List<Pair<Float, Float>> {
        val rawPoints: List<Pair<Float, Float>> = barcode.cornerPoints
            ?.takeIf { it.size >= 4 }
            ?.map { Pair(it.x.toFloat(), it.y.toFloat()) }
            ?: barcode.boundingBox?.let { bbox ->
                listOf(
                    Pair(bbox.left.toFloat(),  bbox.top.toFloat()),
                    Pair(bbox.right.toFloat(), bbox.top.toFloat()),
                    Pair(bbox.right.toFloat(), bbox.bottom.toFloat()),
                    Pair(bbox.left.toFloat(),  bbox.bottom.toFloat())
                )
            } ?: return emptyList()

        return rawPoints.map { (x, y) -> normalizeToView(x, y, imageProxy) }
    }

    /**
     * Returns true if the barcode center (in view coordinates) falls inside [scanRegionNormalized].
     */
    private fun isBarcodeInScanRegion(barcode: Barcode, imageProxy: ImageProxy): Boolean {
        val region = scanRegionNormalized ?: return true
        val bbox = barcode.boundingBox ?: return true
        val (viewNX, viewNY) = normalizeToView(bbox.exactCenterX(), bbox.exactCenterY(), imageProxy)
        return viewNX >= region.left && viewNX <= region.right &&
               viewNY >= region.top  && viewNY <= region.bottom
    }
}
