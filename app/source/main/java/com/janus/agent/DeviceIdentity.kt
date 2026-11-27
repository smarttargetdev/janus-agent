package com.janus.agent

import android.content.Context
import java.util.UUID

/** Gera e persiste um deviceId estável, usado para identificar este agente junto ao backend. */
object DeviceIdentity {
    private const val PREFS = "janus_agent_prefs"
    private const val KEY_DEVICE_ID = "device_id"

    fun getOrCreate(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (existing != null) return existing

        val newId = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, newId).apply()
        return newId
    }
}
