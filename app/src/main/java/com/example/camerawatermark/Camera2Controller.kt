package com.example.camerawatermark

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import android.view.TextureView
import java.nio.ByteBuffer
import java.util.Arrays

class Camera2Controller(
    private val context: Context,
    private val textureView: TextureView,
    private val onError: (String) -> Unit
) {
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK
    private var cameraId: String? = null
    private var maxJpegSize: Size? = null
    private var pendingCallback: ((ByteArray) -> Unit)? = null

    private val textureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { openCamera(lensFacing) }
        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
    }

    fun start() {
        startBackgroundThread()
        if (textureView.isAvailable) openCamera(lensFacing) else textureView.surfaceTextureListener = textureListener
    }

    fun stop() {
        stopBackgroundThread()
        captureSession?.close(); captureSession = null
        cameraDevice?.close(); cameraDevice = null
        imageReader?.close(); imageReader = null
    }

    fun switchCamera() {
        lensFacing = if (lensFacing == CameraCharacteristics.LENS_FACING_BACK) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        captureSession?.close(); captureSession = null
        cameraDevice?.close(); cameraDevice = null
        imageReader?.close(); imageReader = null
        openCamera(lensFacing)
    }

    fun getSensorDescription(): String {
        val s = maxJpegSize
        return if (s != null) "Camera2 • ${s.width}×${s.height}" else "Camera2 • ready"
    }

    @SuppressLint("MissingPermission")
    private fun openCamera(facing: Int) {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        try {
            val ids = manager.cameraIdList
            var bestId: String? = null
            var bestFocal = 0f
            for (id in ids) {
                val ch = manager.getCameraCharacteristics(id)
                val f = ch.get(CameraCharacteristics.LENS_FACING) ?: continue
                if (f != facing) continue
                val focals = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                val maxFocal = focals?.maxOrNull() ?: 0f
                if (bestId == null || maxFocal > bestFocal) { bestId = id; bestFocal = maxFocal }
            }
            if (bestId == null) { onError("ไม่พบกล้อง"); return }
            cameraId = bestId
            val ch = manager.getCameraCharacteristics(bestId)
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)
            maxJpegSize = jpegSizes?.maxByOrNull { it.width.toLong() * it.height.toLong() }
            val targetSize = maxJpegSize ?: Size(1920, 1080)
            imageReader = ImageReader.newInstance(targetSize.width, targetSize.height, ImageFormat.JPEG, 2).apply {
                setOnImageAvailableListener({ reader ->
                    val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        val buf: ByteBuffer = image.planes[0].buffer
                        val bytes = ByteArray(buf.remaining())
                        buf.get(bytes)
                        pendingCallback?.invoke(bytes)
                        pendingCallback = null
                    } finally { image.close() }
                }, backgroundHandler)
            }
            manager.openCamera(bestId, stateCallback, backgroundHandler)
        } catch (e: Exception) { onError(e.message ?: "openCamera ล้มเหลว") }
    }

    private val stateCallback = object : CameraDevice.StateCallback() {
        override fun onOpened(camera: CameraDevice) { cameraDevice = camera; createSession() }
        override fun onDisconnected(camera: CameraDevice) { camera.close() }
        override fun onError(camera: CameraDevice, error: Int) { camera.close(); onError("Camera2 error: $error") }
    }

    private fun createSession() {
        val device = cameraDevice ?: return
        val reader = imageReader ?: return
        val st = textureView.surfaceTexture ?: return
        val previewSize = choosePreviewSize()
        st.setDefaultBufferSize(previewSize.width, previewSize.height)
        val previewSurface = Surface(st)
        val readerSurface = reader.surface
        val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
            addTarget(previewSurface)
            set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
            set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        }
        device.createCaptureSession(Arrays.asList(previewSurface, readerSurface), object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(session: CameraCaptureSession) {
                if (cameraDevice == null) return
                captureSession = session
                try { session.setRepeatingRequest(builder.build(), null, backgroundHandler) } catch (e: Exception) { onError("setRepeatingRequest ล้มเหลว") }
            }
            override fun onConfigureFailed(session: CameraCaptureSession) { onError("createCaptureSession ล้มเหลว") }
        }, backgroundHandler)
    }

    private fun choosePreviewSize(): Size {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cameraId ?: return Size(1920, 1080)
        val ch = manager.getCameraCharacteristics(id)
        val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(SurfaceTexture::class.java) ?: return Size(1920, 1080)
        return sizes.minByOrNull { kotlin.math.abs(it.width - 1920) + kotlin.math.abs(it.height - 1080) } ?: sizes.first()
    }

    fun capturePhoto(onCaptured: (ByteArray) -> Unit, onError: (String) -> Unit) {
        val device = cameraDevice ?: return onError("กล้องไม่พร้อม")
        val reader = imageReader ?: return onError("imageReader ไม่พร้อม")
        val st = textureView.surfaceTexture ?: return onError("surface ไม่พร้อม")
        try {
            pendingCallback = onCaptured
            val previewSurface = Surface(st)
            val requestBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                set(CaptureRequest.JPEG_QUALITY, 100.toByte())
                set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            }
            captureSession?.capture(requestBuilder.build(), null, backgroundHandler)
        } catch (e: Exception) { onError(e.message ?: "ถ่ายภาพล้มเหลว") }
    }

    private fun startBackgroundThread() {
        backgroundThread = HandlerThread("Camera2BG").also { it.start() }
        backgroundHandler = Handler(backgroundThread!!.looper)
    }

    private fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        try { backgroundThread?.join() } catch (e: InterruptedException) {}
        backgroundThread = null; backgroundHandler = null
    }
}
