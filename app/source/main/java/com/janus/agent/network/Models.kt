package com.janus.agent.network

import kotlinx.serialization.Serializable

/** Tipos de captura suportados pelo agente. */
@Serializable
enum class CommandType {
    AUDIO, VIDEO, PHOTO
}

@Serializable
enum class CameraFacing {
    FRONT, BACK
}

/**
 * Comando recebido do backend. Para PHOTO, durationSeconds é ignorado.
 * Para AUDIO, camera é ignorado.
 */
@Serializable
data class Command(
    val id: String,
    val type: CommandType,
    val durationSeconds: Int = 0,
    val camera: CameraFacing = CameraFacing.BACK
)

@Serializable
data class CommandsResponse(
    val commands: List<Command> = emptyList()
)

@Serializable
data class RegisterRequest(
    val deviceId: String,
    val deviceModel: String,
    val appVersion: String
)

@Serializable
data class RegisterResponse(
    val accepted: Boolean,
    val pollIntervalSeconds: Int = 15
)

@Serializable
data class CommandStatusUpdate(
    val status: String, // "started" | "failed"
    val message: String? = null
)
