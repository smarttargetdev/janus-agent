package com.janus.agent.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.janus.agent.DeviceIdentity
import com.janus.agent.databinding.ActivityMainBinding
import com.janus.agent.service.AgentService

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val requiredPermissions: Array<String>
        get() {
            val perms = mutableListOf(
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            return perms.toTypedArray()
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            AgentService.start(this)
            binding.statusText.text = "Serviço rodando (device: ${deviceIdShort()})"
        } else {
            binding.statusText.text = "Permissões de câmera/áudio são necessárias para o agente funcionar"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.statusText.text = "Device: ${deviceIdShort()}"

        binding.startButton.setOnClickListener {
            if (hasAllPermissions()) {
                AgentService.start(this)
                binding.statusText.text = "Serviço rodando (device: ${deviceIdShort()})"
            } else {
                permissionLauncher.launch(requiredPermissions)
            }
        }

        binding.stopButton.setOnClickListener {
            AgentService.stop(this)
            binding.statusText.text = "Serviço parado"
        }
    }

    private fun hasAllPermissions(): Boolean =
        requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun deviceIdShort(): String =
        DeviceIdentity.getOrCreate(applicationContext).take(8)
}
