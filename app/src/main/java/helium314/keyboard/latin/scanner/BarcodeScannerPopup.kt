// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Rational
import android.util.Size
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.PopupWindow
import android.widget.Toast
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExposureState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import helium314.keyboard.latin.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Popup-based barcode scanner that runs WITHIN the keyboard's window.
 *
 * Key advantage: InputConnection is NEVER broken because we don't start a
 * separate Activity. commitText() works immediately after scanning on ALL
 * devices (Huawei, Samsung, Lenovo, etc.).
 */
class BarcodeScannerPopup(
    private val anchorView: View,
    private val onResult: (String) -> Unit
) {
    private val context = anchorView.context
    private var popupWindow: PopupWindow? = null
    private var cameraExecutor: ExecutorService? = null
    private var barcodeAnalyzer: BarcodeAnalyzer? = null
    private var camera: Camera? = null
    private var isScanned = false
    private var isFlashOn = false
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private val lifecycleOwner = PopupLifecycleOwner()
    private val handler = Handler(Looper.getMainLooper())
    private var scannerFrameView: ScannerFrameView? = null

    private val focusRunnable = object : Runnable {
        override fun run() {
            triggerFocus()
            handler.postDelayed(this, 2000)
        }
    }

    fun show() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(context, "Camera permission is required", Toast.LENGTH_LONG).show()
            return
        }

        try {
            val layout = LayoutInflater.from(context)
                .inflate(R.layout.popup_barcode_scanner, null)

            val previewView = layout.findViewById<PreviewView>(R.id.popup_preview_view)
            val btnFlash = layout.findViewById<ImageButton>(R.id.popup_btn_flash)
            val btnSwitch = layout.findViewById<ImageButton>(R.id.popup_btn_switch_camera)
            val btnClose = layout.findViewById<ImageButton>(R.id.popup_btn_close)
            scannerFrameView = layout.findViewById<ScannerFrameView>(R.id.popup_scanner_frame)

            // Popup covers the full screen
            popupWindow = PopupWindow(
                layout,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            ).apply {
                // NOT focusable → EditText keeps focus → InputConnection stays valid!
                isFocusable = false
                isTouchable = true
                isOutsideTouchable = false
                setBackgroundDrawable(null)
            }

            // Button handlers
            btnClose.setOnClickListener { dismiss() }

            btnFlash.setOnClickListener {
                if (camera?.cameraInfo?.hasFlashUnit() == true) {
                    isFlashOn = !isFlashOn
                    camera?.cameraControl?.enableTorch(isFlashOn)
                    drawFlashIcon(btnFlash, isFlashOn)
                }
            }

            btnSwitch.setOnClickListener {
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                    CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                isScanned = false
                isFlashOn = false
                drawFlashIcon(btnFlash, false)
                handler.removeCallbacks(focusRunnable)
                startCamera(previewView, btnFlash, btnSwitch)
            }

            // Touch-to-focus on preview
            previewView.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    val factory = previewView.meteringPointFactory
                    val point = factory.createPoint(event.x, event.y)
                    camera?.cameraControl?.startFocusAndMetering(
                        FocusMeteringAction.Builder(point).build()
                    )
                }
                true
            }

            // Show popup anchored to the full screen
            popupWindow?.showAtLocation(anchorView, Gravity.CENTER, 0, 0)

            // Draw initial icons after layout
            layout.post {
                drawFlashIcon(btnFlash, false)
                drawSwitchIcon(btnSwitch)
                drawCloseIcon(btnClose)
            }

            // Start camera
            cameraExecutor = Executors.newSingleThreadExecutor()
            lifecycleOwner.handleStart()
            startCamera(previewView, btnFlash, btnSwitch)

            Log.d("IchironScan", "Popup scanner shown (IC preserved)")

        } catch (e: Exception) {
            Log.e("IchironScan", "Failed to show popup scanner: ${e.message}", e)
            dismiss()
        }
    }

    private fun startCamera(previewView: PreviewView, btnFlash: ImageButton, btnSwitch: ImageButton) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()

                // Show/hide switch button based on camera availability
                val hasBack = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                val hasFront = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                btnSwitch.visibility = if (hasBack && hasFront) View.VISIBLE else View.GONE

                val previewResolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    ).build()

                val analysisResolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1920, 1080),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    ).build()

                val preview = Preview.Builder()
                    .setResolutionSelector(previewResolution).build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }

                barcodeAnalyzer?.close()
                val scanRegion = scannerFrameView?.getScanFrameNormalized()
                barcodeAnalyzer = BarcodeAnalyzer(
                    scanRegionNormalized = scanRegion,
                    onDetection = { detection ->
                        handler.post { scannerFrameView?.updateDetection(detection) }
                    }
                ) { barcode ->
                    if (!isScanned) {
                        isScanned = true
                        handler.removeCallbacks(focusRunnable)
                        handler.post {
                            val value = barcode.rawValue ?: ""
                            Log.d("IchironScan", "Popup scan result: $value")
                            // Hold the detection overlay visible for 1 second so the user
                            // can see which barcode/QR was recognised before the popup closes.
                            handler.postDelayed({
                                dismiss()
                                if (value.isNotEmpty()) {
                                    onResult(value)
                                }
                            }, 1000L)
                        }
                    }
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(cameraExecutor!!, barcodeAnalyzer!!) }

                // ViewPort aligns the analysis image crop with exactly what PreviewView
                // is displaying, so that normalised barcode coordinates map to correct
                // screen positions in the overlay.
                val displayMetrics = context.resources.displayMetrics
                val vpW = previewView.width.takeIf { it > 0 } ?: displayMetrics.widthPixels
                val vpH = previewView.height.takeIf { it > 0 } ?: displayMetrics.heightPixels
                val displayRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val viewPort = ViewPort.Builder(Rational(vpW, vpH), displayRotation).build()
                val useCaseGroup = UseCaseGroup.Builder()
                    .addUseCase(preview)
                    .addUseCase(imageAnalysis)
                    .setViewPort(viewPort)
                    .build()

                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                    useCaseGroup
                )

                // Flash button state
                if (camera?.cameraInfo?.hasFlashUnit() == true) {
                    btnFlash.visibility = View.VISIBLE
                    btnFlash.isEnabled = true
                    btnFlash.alpha = 1.0f
                } else {
                    btnFlash.isEnabled = false
                    btnFlash.alpha = 0.3f
                    isFlashOn = false
                    drawFlashIcon(btnFlash, false)
                }

                // Auto-focus
                camera?.let { cam ->
                    applyExposureForGlossyLabel(cam)
                    previewView.post {
                        triggerFocus()
                        handler.postDelayed(focusRunnable, 1500)
                    }
                }

            } catch (e: Exception) {
                Log.e("IchironScan", "Camera start failed: ${e.message}", e)
                handler.post { dismiss() }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun dismiss() {
        handler.removeCallbacks(focusRunnable)
        barcodeAnalyzer?.close()
        barcodeAnalyzer = null

        try {
            ProcessCameraProvider.getInstance(context).get(500, TimeUnit.MILLISECONDS).unbindAll()
        } catch (_: Exception) {}

        lifecycleOwner.handleDestroy()

        cameraExecutor?.shutdownNow()
        cameraExecutor = null

        scannerFrameView = null

        try {
            popupWindow?.dismiss()
        } catch (_: Exception) {}
        popupWindow = null

        Log.d("IchironScan", "Popup scanner dismissed")
    }

    private fun applyExposureForGlossyLabel(cam: Camera) {
        try {
            val state: ExposureState = cam.cameraInfo.exposureState
            if (!state.isExposureCompensationSupported) return
            val range = state.exposureCompensationRange
            val target = (range.lower + (range.upper - range.lower) * 0.35f)
                .toInt().coerceIn(range.lower, -1)
            cam.cameraControl.setExposureCompensationIndex(target)
        } catch (e: Exception) {
            Log.w("IchironScan", "Exposure not available: ${e.message}")
        }
    }

    private fun triggerFocus() {
        val cam = camera ?: return
        val pv = popupWindow?.contentView?.findViewById<PreviewView>(R.id.popup_preview_view) ?: return
        val cx = pv.width / 2f
        val cy = pv.height / 2f
        if (cx == 0f || cy == 0f) return
        val point = pv.meteringPointFactory.createPoint(cx, cy, 0.15f)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        )
            .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    // ── Icon drawing (same as BarcodeScannerActivity) ──

    private fun drawFlashIcon(view: ImageButton, isOn: Boolean) {
        view.post {
            val w = view.width.toFloat().takeIf { it > 0 } ?: return@post
            val h = view.height.toFloat().takeIf { it > 0 } ?: return@post
            val bmp = android.graphics.Bitmap.createBitmap(w.toInt(), h.toInt(),
                android.graphics.Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val cx = w / 2f; val cy = h / 2f; val r = w * 0.28f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isOn) Color.YELLOW else Color.WHITE; style = Paint.Style.FILL
            }
            val path = Path().apply {
                moveTo(cx + r * 0.25f, cy - r * 1.1f)
                lineTo(cx - r * 0.55f, cy + r * 0.15f)
                lineTo(cx + r * 0.05f, cy + r * 0.05f)
                lineTo(cx - r * 0.25f, cy + r * 1.1f)
                lineTo(cx + r * 0.55f, cy - r * 0.15f)
                lineTo(cx - r * 0.05f, cy - r * 0.05f)
                close()
            }
            c.drawPath(path, p)
            view.setImageDrawable(BitmapDrawable(context.resources, bmp))
        }
    }

    private fun drawSwitchIcon(view: ImageButton) {
        view.post {
            val w = view.width.toFloat().takeIf { it > 0 } ?: return@post
            val h = view.height.toFloat().takeIf { it > 0 } ?: return@post
            val bmp = android.graphics.Bitmap.createBitmap(w.toInt(), h.toInt(),
                android.graphics.Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val cx = w / 2f; val cy = h / 2f; val r = w * 0.28f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; strokeWidth = w * 0.08f
                style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
            }
            c.drawArc(
                android.graphics.RectF(cx - r, cy - r, cx + r, cy + r),
                40f, 280f, false, p
            )
            val arrowPath = Path().apply {
                val ax = cx + r * 0.78f; val ay = cy - r * 0.62f
                moveTo(ax - r * 0.28f, ay - r * 0.15f)
                lineTo(ax + r * 0.18f, ay + r * 0.22f)
                lineTo(ax + r * 0.15f, ay - r * 0.38f)
                close()
            }
            c.drawPath(arrowPath, Paint(p).apply { style = Paint.Style.FILL })
            view.setImageDrawable(BitmapDrawable(context.resources, bmp))
        }
    }

    private fun drawCloseIcon(view: ImageButton) {
        view.post {
            val w = view.width.toFloat().takeIf { it > 0 } ?: return@post
            val h = view.height.toFloat().takeIf { it > 0 } ?: return@post
            val bmp = android.graphics.Bitmap.createBitmap(w.toInt(), h.toInt(),
                android.graphics.Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val cx = w / 2f; val cy = h / 2f; val r = w * 0.22f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; strokeWidth = w * 0.08f
                style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
            }
            c.drawLine(cx - r, cy - r, cx + r, cy + r, p)
            c.drawLine(cx + r, cy - r, cx - r, cy + r, p)
            view.setImageDrawable(BitmapDrawable(context.resources, bmp))
        }
    }

    /**
     * Simple LifecycleOwner for CameraX — manages camera lifecycle without an Activity.
     */
    private class PopupLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry

        fun handleStart() {
            registry.currentState = Lifecycle.State.STARTED
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun handleDestroy() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}
