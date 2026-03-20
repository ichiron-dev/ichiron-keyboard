//package helium314.keyboard.latin.suggestions
//
//import android.Manifest
//import android.content.Intent
//import android.content.pm.PackageManager
//import android.graphics.Canvas
//import android.graphics.Color
//import android.graphics.Paint
//import android.graphics.Path
//import android.os.Bundle
//import android.os.Handler
//import android.os.Looper
//import android.util.Size
//import android.view.MotionEvent
//import android.view.View
//import android.widget.Toast
//import androidx.activity.ComponentActivity
//import androidx.activity.result.contract.ActivityResultContracts
//import androidx.camera.core.Camera
//import androidx.camera.core.CameraSelector
//import androidx.camera.core.ExposureState
//import androidx.camera.core.FocusMeteringAction
//import androidx.camera.core.ImageAnalysis
//import androidx.camera.core.Preview
//import androidx.camera.core.resolutionselector.ResolutionSelector
//import androidx.camera.core.resolutionselector.ResolutionStrategy
//import androidx.camera.lifecycle.ProcessCameraProvider
//import androidx.camera.view.PreviewView
//import androidx.core.content.ContextCompat
//import androidx.localbroadcastmanager.content.LocalBroadcastManager
//import helium314.keyboard.latin.R
//import java.util.concurrent.ExecutorService
//import java.util.concurrent.Executors
//import java.util.concurrent.TimeUnit
//
//
//class BarcodeScannerActivity : ComponentActivity() {
//
//    private lateinit var previewView: PreviewView
//    private lateinit var scannerFrame: ScannerFrameView
//    private lateinit var cameraExecutor: ExecutorService
//    private var barcodeAnalyzer: BarcodeAnalyzer? = null
//    private var camera: Camera? = null
//    private var isScanned = false
//    private var isFlashOn = false
//    private var lensFacing = CameraSelector.LENS_FACING_BACK
//
//    private val focusHandler = Handler(Looper.getMainLooper())
//    private val focusRunnable = object : Runnable {
//        override fun run() {
//            triggerFocus()
//            focusHandler.postDelayed(this, 2000)
//        }
//    }
//
//    private val requestPermissionLauncher = registerForActivityResult(
//        ActivityResultContracts.RequestPermission()
//    ) { granted ->
//        if (granted) startCamera()
//        else { Toast.makeText(this, "Camera permission is required", Toast.LENGTH_LONG).show(); finish() }
//    }
//
//    override fun onCreate(savedInstanceState: Bundle?) {
//        super.onCreate(savedInstanceState)
//        try {
////            setContentView(R.layout.activity_barcode_scanner)
////            previewView = findViewById(R.id.preview_view)
////            scannerFrame = findViewById(R.id.scanner_frame)
////
////            // ── 2 threads: 1 สำหรับ analyze, 1 สำหรับ ML Kit callbacks ──
////            cameraExecutor = Executors.newSingleThreadExecutor()
////
////            val btnFlash = findViewById<View>(R.id.btn_flash)
////            drawFlashIcon(btnFlash, false)
////            btnFlash.setOnClickListener {
////                isFlashOn = !isFlashOn
////                camera?.cameraControl?.enableTorch(isFlashOn)
////                drawFlashIcon(btnFlash, isFlashOn)
////            }
////
////            val btnSwitch = findViewById<View>(R.id.btn_switch_camera)
////            drawSwitchIcon(btnSwitch)
////            btnSwitch.setOnClickListener {
////                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
////                    CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
////                isScanned = false; isFlashOn = false
////                scannerFrame.clearDetected()
////                focusHandler.removeCallbacks(focusRunnable)
////                startCamera()
////            }
//
//            setContentView(R.layout.activity_barcode_scanner)
//            previewView = findViewById(R.id.preview_view)
//            scannerFrame = findViewById(R.id.scanner_frame)
//
//            cameraExecutor = Executors.newSingleThreadExecutor()
//
//            val btnFlash = findViewById<View>(R.id.btn_flash)
//            drawFlashIcon(btnFlash, false)
//            btnFlash.setOnClickListener {
//                if (camera?.cameraInfo?.hasFlashUnit() == true) { // ตรวจสอบอีกครั้งก่อนทำงาน
//                    isFlashOn = !isFlashOn
//                    camera?.cameraControl?.enableTorch(isFlashOn)
//                    drawFlashIcon(btnFlash, isFlashOn)
//                }
//            }
//
//            val btnSwitch = findViewById<View>(R.id.btn_switch_camera)
//            drawSwitchIcon(btnSwitch)
//            btnSwitch.setOnClickListener {
//                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
//                    CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
//                isScanned = false
//                isFlashOn = false // รีเซ็ตแฟลชเมื่อสลับกล้อง
//                drawFlashIcon(btnFlash, false)
//                scannerFrame.clearDetected()
//                focusHandler.removeCallbacks(focusRunnable)
//                startCamera()
//            }
//
//            previewView.setOnTouchListener { _, event ->
//                if (event.action == MotionEvent.ACTION_UP) {
//                    val factory = previewView.meteringPointFactory
//                    val point = factory.createPoint(event.x, event.y)
//                    camera?.cameraControl?.startFocusAndMetering(
//                        FocusMeteringAction.Builder(point).build()
//                    )
//                }
//                true
//            }
//
//            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
//                == PackageManager.PERMISSION_GRANTED) startCamera()
//            else requestPermissionLauncher.launch(Manifest.permission.CAMERA)
//
//        } catch (e: Exception) {
//            android.util.Log.e("BarcodeScanner", "onCreate error: ${e.message}", e)
//            finish()
//        }
//    }
//
////    private fun startCamera() {
////        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
////        cameraProviderFuture.addListener({
////            try {
////                val cameraProvider = cameraProviderFuture.get()
////                val resolutionSelector = ResolutionSelector.Builder()
////                    .setResolutionStrategy(ResolutionStrategy(
////                        Size(1280, 720),
////                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
////                    )).build()
////
////                val preview = Preview.Builder()
////                    .setResolutionSelector(resolutionSelector).build()
////                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
////
////                barcodeAnalyzer?.close()
////                barcodeAnalyzer = BarcodeAnalyzer(scannerFrame) { barcode, _, _, _ ->
////                    if (!isScanned) {
////                        isScanned = true
////                        focusHandler.removeCallbacks(focusRunnable)
////                        // ✅ ไม่มี delay เลย — ส่งผลทันที
////                        runOnUiThread { returnResult(barcode.rawValue ?: "") }
////                    }
////                }
////
////                val imageAnalysis = ImageAnalysis.Builder()
////                    .setResolutionSelector(resolutionSelector)
////                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
////                    .build()
////                    .also { it.setAnalyzer(cameraExecutor, barcodeAnalyzer!!) }
////
////                cameraProvider.unbindAll()
////                camera = cameraProvider.bindToLifecycle(
////                    this,
////                    CameraSelector.Builder().requireLensFacing(lensFacing).build(),
////                    preview,
////                    imageAnalysis
////                )
////
////                camera?.let { cam ->
////                    applyExposureForGlossyLabel(cam)
////                    previewView.post {
////                        triggerFocus()
////                        // focus ครั้งแรกเร็ว แล้วค่อย repeat
////                        focusHandler.postDelayed(focusRunnable, 1500)
////                    }
////                }
////
////            } catch (e: Exception) {
////                android.util.Log.e("BarcodeScanner", "Camera start failed: ${e.message}", e)
////                runOnUiThread { finish() }
////            }
////        }, ContextCompat.getMainExecutor(this))
////    }
//
//    private fun startCamera() {
//        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
//        cameraProviderFuture.addListener({
//            try {
//                val cameraProvider = cameraProviderFuture.get()
//
//                // ── 1. ตรวจสอบว่ามีทั้งกล้องหน้าและกล้องหลังหรือไม่ ถ้าไม่มีให้ซ่อนปุ่มสลับ ──
//                val hasBack = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
//                val hasFront = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
//                findViewById<View>(R.id.btn_switch_camera).visibility = if (hasBack && hasFront) View.VISIBLE else View.GONE
//
//                val resolutionSelector = ResolutionSelector.Builder()
//                    .setResolutionStrategy(ResolutionStrategy(
//                        Size(1280, 720),
//                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
//                    )).build()
//
//                val preview = Preview.Builder()
//                    .setResolutionSelector(resolutionSelector).build()
//                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
//
//                barcodeAnalyzer?.close()
//                barcodeAnalyzer = BarcodeAnalyzer(scannerFrame) { barcode, _, _, _ ->
//                    if (!isScanned) {
//                        isScanned = true
//                        focusHandler.removeCallbacks(focusRunnable)
//                        runOnUiThread { returnResult(barcode.rawValue ?: "") }
//                    }
//                }
//
//                val imageAnalysis = ImageAnalysis.Builder()
//                    .setResolutionSelector(resolutionSelector)
//                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
//                    .build()
//                    .also { it.setAnalyzer(cameraExecutor, barcodeAnalyzer!!) }
//
//                cameraProvider.unbindAll()
//                camera = cameraProvider.bindToLifecycle(
//                    this,
//                    CameraSelector.Builder().requireLensFacing(lensFacing).build(),
//                    preview,
//                    imageAnalysis
//                )
//
//                // ── 2. ตรวจสอบแฟลชของกล้องที่กำลังใช้งาน ──
//                val btnFlash = findViewById<View>(R.id.btn_flash)
//                if (camera?.cameraInfo?.hasFlashUnit() == true) {
//                    btnFlash.visibility = View.VISIBLE
//                    btnFlash.isEnabled = true
//                    btnFlash.alpha = 1.0f
//                } else {
//                    // ถ้าไม่มีแฟลช ให้ทำสีจางและกดไม่ได้ (หรือใช้ View.GONE เพื่อซ่อนไปเลย)
//                    btnFlash.isEnabled = false
//                    btnFlash.alpha = 0.3f
//                    isFlashOn = false
//                    drawFlashIcon(btnFlash, false)
//                }
//
//                camera?.let { cam ->
//                    applyExposureForGlossyLabel(cam)
//                    previewView.post {
//                        triggerFocus()
//                        focusHandler.postDelayed(focusRunnable, 1500)
//                    }
//                }
//
//            } catch (e: Exception) {
//                android.util.Log.e("BarcodeScanner", "Camera start failed: ${e.message}", e)
//                runOnUiThread { finish() }
//            }
//        }, ContextCompat.getMainExecutor(this))
//    }
//
//    private fun applyExposureForGlossyLabel(cam: Camera) {
//        try {
//            val state: ExposureState = cam.cameraInfo.exposureState
//            if (!state.isExposureCompensationSupported) return
//            val range = state.exposureCompensationRange
//            val target = (range.lower + (range.upper - range.lower) * 0.35f)
//                .toInt().coerceIn(range.lower, -1)
//            cam.cameraControl.setExposureCompensationIndex(target)
//        } catch (e: Exception) {
//            android.util.Log.w("BarcodeScanner", "Exposure not available: ${e.message}")
//        }
//    }
//
//    private fun triggerFocus() {
//        val cam = camera ?: return
//        val cx = previewView.width / 2f; val cy = previewView.height / 2f
//        if (cx == 0f || cy == 0f) return
//        val point = previewView.meteringPointFactory.createPoint(cx, cy, 0.15f)
//        val action = FocusMeteringAction.Builder(point,
//            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
//            .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
//        cam.cameraControl.startFocusAndMetering(action)
//    }
//
////    private fun returnResult(value: String) {
////        if (isFinishing || value.isEmpty()) return
////        val intent = Intent("helium314.keyboard.BARCODE_RESULT")
////        intent.putExtra("value", value)
////        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
////        finish()
////    }
//
//    private fun returnResult(value: String) {
//        if (isFinishing || value.isEmpty()) return
//
//        // ดึง package name ของแอปที่คีย์บอร์ดกำลังใช้งานอยู่
//        // (ต้องรับมาจาก LatinIME ตอนเปิด Activity หรือดึงจาก InputBinding)
//        val targetPackage = intent.getStringExtra("target_package") ?: "default"
//
//        val intent = Intent("helium314.keyboard.BARCODE_RESULT")
//        intent.putExtra("value", value)
//        intent.putExtra("package", targetPackage) // ส่ง package ไปด้วย
//        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
//        finish()
//    }
//
//    private fun drawFlashIcon(view: View, isOn: Boolean) {
//        view.post {
//            val w = view.width.toFloat().takeIf { it > 0 } ?: return@post
//            val h = view.height.toFloat().takeIf { it > 0 } ?: return@post
//            val bmp = android.graphics.Bitmap.createBitmap(w.toInt(), h.toInt(),
//                android.graphics.Bitmap.Config.ARGB_8888)
//            val c = Canvas(bmp)
//            val cx = w / 2f; val cy = h / 2f; val r = w * 0.28f
//            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
//                color = if (isOn) Color.YELLOW else Color.WHITE; style = Paint.Style.FILL
//            }
//            val path = Path().apply {
//                moveTo(cx + r*.25f, cy - r*1.1f); lineTo(cx - r*.55f, cy + r*.15f)
//                lineTo(cx + r*.05f, cy + r*.05f); lineTo(cx - r*.25f, cy + r*1.1f)
//                lineTo(cx + r*.55f, cy - r*.15f); lineTo(cx - r*.05f, cy - r*.05f); close()
//            }
//            c.drawPath(path, p)
//            view.background = android.graphics.drawable.BitmapDrawable(resources, bmp)
//        }
//    }
//
//    private fun drawSwitchIcon(view: View) {
//        view.post {
//            val w = view.width.toFloat().takeIf { it > 0 } ?: return@post
//            val h = view.height.toFloat().takeIf { it > 0 } ?: return@post
//            val bmp = android.graphics.Bitmap.createBitmap(w.toInt(), h.toInt(),
//                android.graphics.Bitmap.Config.ARGB_8888)
//            val c = Canvas(bmp)
//            val cx = w / 2f; val cy = h / 2f; val r = w * 0.28f
//            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
//                color = Color.WHITE; strokeWidth = w * 0.08f
//                style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
//            }
//            c.drawArc(android.graphics.RectF(cx - r, cy - r, cx + r, cy + r), 40f, 280f, false, p)
//            val arrowPath = Path().apply {
//                val ax = cx + r * 0.78f; val ay = cy - r * 0.62f
//                moveTo(ax - r*.28f, ay - r*.15f); lineTo(ax + r*.18f, ay + r*.22f)
//                lineTo(ax + r*.15f, ay - r*.38f); close()
//            }
//            c.drawPath(arrowPath, Paint(p).apply { style = Paint.Style.FILL })
//            view.background = android.graphics.drawable.BitmapDrawable(resources, bmp)
//        }
//    }
//
//    override fun onPause() {
//        super.onPause()
//        focusHandler.removeCallbacks(focusRunnable)
//        barcodeAnalyzer?.stop()
//        try { ProcessCameraProvider.getInstance(this).get(500, TimeUnit.MILLISECONDS).unbindAll() }
//        catch (_: Exception) {}
//    }
//
//    override fun onDestroy() {
//        super.onDestroy()
//        focusHandler.removeCallbacks(focusRunnable)
//        barcodeAnalyzer?.close()
//        if (::cameraExecutor.isInitialized) {
//            cameraExecutor.shutdownNow()
//            try { cameraExecutor.awaitTermination(500, TimeUnit.MILLISECONDS) } catch (_: Exception) {}
//        }
//    }
//}


// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Size
import android.view.MotionEvent
import android.view.View
import android.widget.ImageButton
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExposureState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.scanner.BarcodeAnalyzer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class BarcodeScannerActivity : ComponentActivity() {

    companion object {
        @Volatile
        @JvmStatic
        var pendingScanResult: String? = null
    }

    private lateinit var previewView: PreviewView
    private lateinit var scannerFrame: ScannerFrameView
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var btnFlash: ImageButton
    private lateinit var btnSwitch: ImageButton

    private var barcodeAnalyzer: BarcodeAnalyzer? = null
    private var camera: Camera? = null
    private var isScanned = false
    private var isFlashOn = false
    private var lensFacing = CameraSelector.LENS_FACING_BACK

    private val focusHandler = Handler(Looper.getMainLooper())
    private val focusRunnable = object : Runnable {
        override fun run() {
            triggerFocus()
            focusHandler.postDelayed(this, 2000)
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera()
        else {
            Toast.makeText(this, "Camera permission is required", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_barcode_scanner)
            previewView = findViewById(R.id.preview_view)
            scannerFrame = findViewById(R.id.scanner_frame)
            btnFlash = findViewById(R.id.btn_flash)
            btnSwitch = findViewById(R.id.btn_switch_camera)

            cameraExecutor = Executors.newSingleThreadExecutor()

            // วาดไอคอนเริ่มต้น
            drawFlashIcon(btnFlash, false)
            btnFlash.setOnClickListener {
                if (camera?.cameraInfo?.hasFlashUnit() == true) {
                    isFlashOn = !isFlashOn
                    camera?.cameraControl?.enableTorch(isFlashOn)
                    drawFlashIcon(btnFlash, isFlashOn)
                }
            }

            drawSwitchIcon(btnSwitch)
            btnSwitch.setOnClickListener {
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                    CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                isScanned = false
                isFlashOn = false
                drawFlashIcon(btnFlash, false)
                scannerFrame.clearDetected()
                focusHandler.removeCallbacks(focusRunnable)
                startCamera()
            }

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

            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
                startCamera()
            } else {
                requestPermissionLauncher.launch(Manifest.permission.CAMERA)
            }

        } catch (e: Exception) {
            android.util.Log.e("IchironScan", "onCreate error: ${e.message}", e)
            finish()
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()

                // ตรวจสอบจำนวนกล้องเพื่อแสดง/ซ่อนปุ่มสลับ
                val hasBack = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                val hasFront = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                btnSwitch.visibility = if (hasBack && hasFront) View.VISIBLE else View.GONE

                val previewResolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(
                        Size(1280, 720),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )).build()

                // Use higher resolution for barcode analysis to improve decode accuracy
                val analysisResolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(
                        Size(1920, 1080),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )).build()

                val preview = Preview.Builder()
                    .setResolutionSelector(previewResolution).build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }

                barcodeAnalyzer?.close()
                barcodeAnalyzer = BarcodeAnalyzer { barcode ->
                    if (!isScanned) {
                        isScanned = true
                        focusHandler.removeCallbacks(focusRunnable)
                        runOnUiThread { returnResult(barcode.rawValue ?: "") }
                    }
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(cameraExecutor, barcodeAnalyzer!!) }

                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                    preview,
                    imageAnalysis
                )

                // ตรวจสอบแฟลช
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

                camera?.let { cam ->
                    applyExposureForGlossyLabel(cam)
                    previewView.post {
                        triggerFocus()
                        focusHandler.postDelayed(focusRunnable, 1500)
                    }
                }

            } catch (e: Exception) {
                android.util.Log.e("IchironScan", "Camera start failed: ${e.message}", e)
                runOnUiThread { finish() }
            }
        }, ContextCompat.getMainExecutor(this))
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
            android.util.Log.w("IchironScan", "Exposure not available: ${e.message}")
        }
    }

    private fun triggerFocus() {
        val cam = camera ?: return
        val cx = previewView.width / 2f
        val cy = previewView.height / 2f
        if (cx == 0f || cy == 0f) return
        val point = previewView.meteringPointFactory.createPoint(cx, cy, 0.15f)
        val action = FocusMeteringAction.Builder(point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    private fun returnResult(value: String) {
        if (isFinishing || value.isEmpty()) return
        pendingScanResult = value
        android.util.Log.d("IchironScan", "Stored pending scan: $value")
        helium314.keyboard.latin.LatinIME.commitPendingScanResult()
        finish()
    }

    private fun drawFlashIcon(view: ImageButton, isOn: Boolean) {
        view.post {
            val w = view.width.toFloat().takeIf { it > 0 } ?: return@post
            val h = view.height.toFloat().takeIf { it > 0 } ?: return@post
            val bmp = android.graphics.Bitmap.createBitmap(w.toInt(), h.toInt(),
                android.graphics.Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val cx = w / 2f
            val cy = h / 2f
            val r = w * 0.28f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isOn) Color.YELLOW else Color.WHITE
                style = Paint.Style.FILL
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
            view.setImageDrawable(BitmapDrawable(resources, bmp))
        }
    }

    private fun drawSwitchIcon(view: ImageButton) {
        view.post {
            val w = view.width.toFloat().takeIf { it > 0 } ?: return@post
            val h = view.height.toFloat().takeIf { it > 0 } ?: return@post
            val bmp = android.graphics.Bitmap.createBitmap(w.toInt(), h.toInt(),
                android.graphics.Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val cx = w / 2f
            val cy = h / 2f
            val r = w * 0.28f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                strokeWidth = w * 0.08f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            c.drawArc(android.graphics.RectF(cx - r, cy - r, cx + r, cy + r), 40f, 280f, false, p)
            val arrowPath = Path().apply {
                val ax = cx + r * 0.78f
                val ay = cy - r * 0.62f
                moveTo(ax - r * 0.28f, ay - r * 0.15f)
                lineTo(ax + r * 0.18f, ay + r * 0.22f)
                lineTo(ax + r * 0.15f, ay - r * 0.38f)
                close()
            }
            c.drawPath(arrowPath, Paint(p).apply { style = Paint.Style.FILL })
            view.setImageDrawable(BitmapDrawable(resources, bmp))
        }
    }

    override fun onPause() {
        super.onPause()
        focusHandler.removeCallbacks(focusRunnable)
        barcodeAnalyzer?.stop()
        try {
            ProcessCameraProvider.getInstance(this).get(500, TimeUnit.MILLISECONDS).unbindAll()
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        focusHandler.removeCallbacks(focusRunnable)
        barcodeAnalyzer?.close()
        if (::cameraExecutor.isInitialized) {
            cameraExecutor.shutdownNow()
            try {
                cameraExecutor.awaitTermination(500, TimeUnit.MILLISECONDS)
            } catch (_: Exception) {}
        }
    }
}
