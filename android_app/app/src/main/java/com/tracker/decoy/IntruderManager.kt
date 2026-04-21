package com.tracker.decoy

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import java.io.File
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.common.util.concurrent.ListenableFuture

object IntruderManager {
    private const val TAG = "IntruderManager"
    private var imageCapture: ImageCapture? = null

    /**
     * Initializes a silent camera capture session using the ProcessLifecycle.
     */
    fun capture(context: Context) {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Camera permission not granted")
            return
        }

        val cameraProviderFuture: ListenableFuture<ProcessCameraProvider> = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

                // setup ImageCapture
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

                cameraProvider.unbindAll()

                // Bind to ProcessLifecycleOwner for maximum stability
                cameraProvider.bindToLifecycle(
                    ProcessLifecycleOwner.get(), cameraSelector, imageCapture
                )

                takePhoto(context)
            } catch (exc: Exception) {
                Log.e(TAG, "Use case binding failed", exc)
                // Silent failure - do not show Toast
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun takePhoto(context: Context) {
        val imageCapture = imageCapture ?: return

        val intruderDir = File(context.filesDir, "intruders")
        if (!intruderDir.exists()) intruderDir.mkdirs()

        val filename = "intruder_${System.currentTimeMillis()}.jpg"
        val photoFile = File(intruderDir, filename)

        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onError(exc: ImageCaptureException) {
                    Log.e(TAG, "Photo capture failed: ${exc.message}", exc)
                    // Silent failure - do not show Toast
                }

                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    Log.d(TAG, "Photo capture succeeded: ${photoFile.absolutePath}")
                    SecureStorage.setHasNewIntruders(true)
                    // Silent success - do not show Toast
                }
            }
        )
    }

    fun getCapturedPhotos(context: Context): List<File> {
        val intruderDir = File(context.filesDir, "intruders")
        if (!intruderDir.exists()) return emptyList()
        return intruderDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }
    
    fun deletePhoto(file: File) {
        if (file.exists()) file.delete()
    }

    fun clearAllPhotos(context: Context) {
        val intruderDir = File(context.filesDir, "intruders")
        if (intruderDir.exists()) {
            intruderDir.listFiles()?.forEach { it.delete() }
        }
    }
}
