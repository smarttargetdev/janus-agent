package com.janus.agent.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.janus.agent.DeviceIdentity
import com.janus.agent.R
import com.janus.agent.capture.AudioCaptureManager
import com.janus.agent.capture.CameraCaptureManager
import com.janus.agent.network.CommandStatusUpdate
import com.janus.agent.network.CommandType
import com.janus.agent.network.Command
import com.janus.agent.network.RegisterRequest
import com.janus.agent.network.RetrofitClient
import com.janus.agent.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

private const val TAG = "AgentService"
private const val CHANNEL_ID = "janus_agent_channel"
private const val NOTIFICATION_ID = 1
private const val DEFAULT_POLL_INTERVAL_SECONDS = 15

class AgentService : LifecycleService() {

    private lateinit var deviceId: String
    private lateinit var cameraManager: CameraCaptureManager
    private lateinit var audioManager: AudioCaptureManager
    private var pollJob: Job? = null
    private var pollIntervalSeconds = DEFAULT_POLL_INTERVAL_SECONDS
    private var isBusy = false

    override fun onCreate() {
        super.onCreate()
        deviceId = DeviceIdentity.getOrCreate(applicationContext)
        cameraManager = CameraCaptureManager(applicationContext, this)
        audioManager = AudioCaptureManager(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        startForeground(NOTIFICATION_ID, buildNotification(), foregroundServiceType())

        if (pollJob == null) {
            registerDeviceAndStartPolling()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        pollJob?.cancel()
        cameraManager.release()
        super.onDestroy()
    }

    private fun foregroundServiceType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }

    private fun registerDeviceAndStartPolling() {
        lifecycleScope.launch {
            try {
                val response = RetrofitClient.api.registerDevice(
                    RegisterRequest(
                        deviceId = deviceId,
                        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                        appVersion = com.janus.agent.BuildConfig.VERSION_NAME
                    )
                )
                response.body()?.pollIntervalSeconds?.let { pollIntervalSeconds = it }
            } catch (e: Exception) {
                Log.w(TAG, "Falha ao registrar dispositivo, seguindo com poll padrão", e)
            }
            startPollingLoop()
        }
    }

    private fun startPollingLoop() {
        pollJob = lifecycleScope.launch {
            while (true) {
                try {
                    if (!isBusy) {
                        val response = RetrofitClient.api.fetchPendingCommands(deviceId)
                        val commands = response.body()?.commands.orEmpty()
                        for (command in commands) {
                            handleCommand(command)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Erro ao consultar comandos pendentes", e)
                }
                delay(pollIntervalSeconds * 1000L)
            }
        }
    }

    private suspend fun handleCommand(command: Command) {
        isBusy = true
        updateNotification("Executando comando ${command.type}")
        try {
            RetrofitClient.api.updateCommandStatus(
                deviceId, command.id, CommandStatusUpdate(status = "started")
            )

            val (file, mimeType) = when (command.type) {
                CommandType.AUDIO ->
                    audioManager.recordAudio(command.durationSeconds) to "audio/mp4"
                CommandType.VIDEO ->
                    cameraManager.recordVideo(command.camera, command.durationSeconds) to "video/mp4"
                CommandType.PHOTO ->
                    cameraManager.takePhoto(command.camera) to "image/jpeg"
            }

            uploadResult(command.id, file, mimeType)
            file.delete()
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao executar comando ${command.id}", e)
            try {
                RetrofitClient.api.updateCommandStatus(
                    deviceId, command.id,
                    CommandStatusUpdate(status = "failed", message = e.message)
                )
            } catch (_: Exception) {
                // melhor esforço: não bloquear o loop de polling por falha ao reportar erro
            }
        } finally {
            isBusy = false
            updateNotification(getString(R.string.notification_text))
        }
    }

    private suspend fun uploadResult(commandId: String, file: File, mimeType: String) {
        val requestBody = file.asRequestBody(mimeType.toMediaType())
        val part = MultipartBody.Part.createFormData("file", file.name, requestBody)
        RetrofitClient.api.uploadResult(deviceId, commandId, part, mimeType)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .build()
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, AgentService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AgentService::class.java))
        }
    }
}
