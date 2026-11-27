package com.janus.agent.capture

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.janus.agent.network.CameraFacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "CameraCaptureManager"

/**
 * Encapsula CameraX para gravar vídeo por um período determinado ou tirar
 * uma foto, escolhendo a câmera frontal ou traseira. Precisa ser operado a
 * partir de um LifecycleOwner (um LifecycleService, por exemplo).
 */
class CameraCaptureManager(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner
) {

    private var cameraProvider: ProcessCameraProvider? = null

    private suspend fun getCameraProvider(): ProcessCameraProvider {
        cameraProvider?.let { return it }
        return suspendCancellableCoroutine { cont ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    cameraProvider = provider
                    cont.resume(provider)
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    private fun selectorFor(facing: CameraFacing): CameraSelector =
        if (facing == CameraFacing.FRONT) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

    /** Tira uma foto e retorna o arquivo salvo (JPEG). */
    suspend fun takePhoto(facing: CameraFacing): File {
        val provider = getCameraProvider()
        val imageCapture = ImageCapture.Builder().build()

        provider.unbindAll()
        provider.bindToLifecycle(lifecycleOwner, selectorFor(facing), imageCapture)

        val outputDir = File(context.cacheDir, "janus").apply { mkdirs() }
        val outputFile = File(outputDir, "photo_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()

        return suspendCancellableCoroutine { cont ->
            imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        provider.unbindAll()
                        cont.resume(outputFile)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        provider.unbindAll()
                        cont.resumeWithException(exception)
                    }
                }
            )
        }
    }

    /** Grava vídeo por [durationSeconds] segundos e retorna o arquivo salvo (MP4). */
    suspend fun recordVideo(facing: CameraFacing, durationSeconds: Int): File {
        val provider = getCameraProvider()
        val recorder = Recorder.Builder().build()
        val videoCapture = VideoCapture.withOutput(recorder)

        provider.unbindAll()
        provider.bindToLifecycle(lifecycleOwner, selectorFor(facing), videoCapture)

        val outputDir = File(context.cacheDir, "janus").apply { mkdirs() }
        val outputFile = File(outputDir, "video_${System.currentTimeMillis()}.mp4")
        val outputOptions = FileOutputOptions.Builder(outputFile).build()

        var activeRecording: Recording? = null
        var recordingError: Throwable? = null

        activeRecording = videoCapture.output
            .prepareRecording(context, outputOptions)
            .apply {
                // withAudioEnabled() requer RECORD_AUDIO; habilitado por padrão no agente.
            }
            .withAudioEnabled()
            .start(ContextCompat.getMainExecutor(context)) { event ->
                when (event) {
                    is VideoRecordEvent.Finalize -> {
                        if (event.hasError()) {
                            recordingError = RuntimeException(
                                "Erro ao finalizar gravação: ${event.error}"
                            )
                        }
                    }
                    else -> Unit
                }
            }

        try {
            delay(durationSeconds * 1000L)
        } finally {
            activeRecording.stop()
            // Pequena espera para garantir que o Finalize seja processado e o arquivo fechado.
            delay(300)
            provider.unbindAll()
        }

        recordingError?.let { throw it }
        if (!outputFile.exists() || outputFile.length() == 0L) {
            throw IllegalStateException("Arquivo de vídeo não foi gravado corretamente")
        }
        return outputFile
    }

    fun release() {
        cameraProvider?.unbindAll()
    }
}
