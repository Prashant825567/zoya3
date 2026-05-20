package com.zoya.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.zoya.ai.data.SessionState
import com.zoya.ai.service.ZoyaService
import com.zoya.ai.ui.MainScreen
import com.zoya.ai.ui.theme.ZoyaTheme
import com.zoya.ai.viewmodel.ZoyaViewModel

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_WAKE_WORD_TRIGGERED = "wake_word_triggered"
        private const val TAG = "MainActivity"
    }

    private val viewModel: ZoyaViewModel by viewModels()

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val micGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) viewModel.onPermissionGranted()
        else viewModel.onPermissionDenied()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate — intent extras: ${intent?.extras?.keySet()}")

        // Start foreground service immediately
        startZoyaService()

        setContent {
            ZoyaTheme {
                Surface(Modifier.fillMaxSize(), color = ZoyaTheme.colors.background) {
                    MainScreen(viewModel) { requestPermissions() }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        val fromWakeWord = intent.getBooleanExtra(EXTRA_WAKE_WORD_TRIGGERED, false)
        if (fromWakeWord) {
            Log.d(TAG, "🔥 Opened from wake word!")
            // Stop wake-word detection in service (Gemini will take over)
            ZoyaService.instance?.stopWakeWordDetection()
            ZoyaService.instance?.updateNotification("🟡 Zoya — Connecting...", "Waking up...")

            // Auto-connect to Gemini
            if (viewModel.userData.value != null) {
                viewModel.onToggleConnection { }  // Permission already granted
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Sync: if service is in wake-word mode, UI should show WAKE_LISTENING
        val serviceState = ZoyaService.currentServiceState
        if (viewModel.state.value == SessionState.DISCONNECTED) {
            // Don't force — let user tap to connect
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        viewModel.disconnect()
        // Don't stop service — it stays alive for wake-word in background
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val allGranted = permissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) viewModel.onPermissionGranted()
        else requestPermissions.launch(permissions.toTypedArray())
    }

    /** Start the foreground service for wake-word detection */
    private fun startZoyaService() {
        val intent = Intent(this, ZoyaService::class.java).apply {
            action = ZoyaService.ACTION_START_WAKE_WORD
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}
