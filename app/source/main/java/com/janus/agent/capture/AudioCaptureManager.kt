package com.janus.agent.capture

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.delay
import java.io.File

/** Grava áudio (formato M4A/AAC) usando MediaRecorder por um período determinado. */
class AudioCaptureManager(private val context: Context) {

    suspend fun recordAudio(durationSeconds: Int): File {
        val outputDir = File(context.cacheDir, "janus").apply { mkdirs() }
        val outputFile = File(outputDir, "audio_${System.currentTimeMillis()}.m4a")

        @Suppress("DEPRECATION")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }

        recorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128_000)
            setAudioSamplingRate(44_100)
            setOutputFile(outputFile.absolutePath)
        }

        try {
            recorder.prepare()
            recorder.start()
            delay(durationSeconds * 1000L)
        } finally {
            try {
                recorder.stop()
            } catch (e: RuntimeException) {
                // stop() pode lançar se a gravação durou tempo insuficiente; o arquivo
                // parcial ainda é tratado abaixo.
            }
            recorder.release()
        }

        if (!outputFile.exists() || outputFile.length() == 0L) {
            throw IllegalStateException("Arquivo de áudio não foi gravado corretamente")
        }
        return outputFile
    }
}
