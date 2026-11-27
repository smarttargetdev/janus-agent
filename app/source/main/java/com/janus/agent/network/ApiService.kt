package com.janus.agent.network

import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Contrato assumido com o backend (webapi Node.js). Ajuste os paths/campos
 * conforme a API real do projeto Janus for definida.
 */
interface ApiService {

    @POST("api/devices/register")
    suspend fun registerDevice(@Body body: RegisterRequest): Response<RegisterResponse>

    @GET("api/devices/{deviceId}/commands")
    suspend fun fetchPendingCommands(@Path("deviceId") deviceId: String): Response<CommandsResponse>

    @POST("api/devices/{deviceId}/commands/{commandId}/status")
    suspend fun updateCommandStatus(
        @Path("deviceId") deviceId: String,
        @Path("commandId") commandId: String,
        @Body body: CommandStatusUpdate
    ): Response<Unit>

    @Multipart
    @POST("api/devices/{deviceId}/commands/{commandId}/upload")
    suspend fun uploadResult(
        @Path("deviceId") deviceId: String,
        @Path("commandId") commandId: String,
        @Part file: MultipartBody.Part,
        @Query("mimeType") mimeType: String
    ): Response<ResponseBody>
}
