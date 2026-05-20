package com.zoya.ai.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.zoya.ai.MainActivity
import com.zoya.ai.wakeword.WakeWordDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Foreground Service for Zoya AI.
 * - Shows persistent notification
 * - Handles wake-word detection in background using Vosk (offline)
 * - When wake word detected → opens MainActivity and signals connection
 */
class ZoyaService : Service() {

    companion object {
        private const val TAG = "ZoyaService"
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "zoya_service_channel"
        const val EXTRA_FROM_SERVICE = "from_service"

        @Volatile var instance: ZoyaService? = null

        /** Shared state for notification text */
        @Volatile var currentServiceState: ServiceState = ServiceState.WAKE_LISTENING
            private set
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var wakeWordDetector: WakeWordDetector? = null
    private var currentTitle = "🎙️ Zoya — Tap to chat"
    private var currentText = "Say 'Zoya' to wake | Tap to chat"

    override fun onCreate() {
        super.onCreate()
        instance = this
        Log.d(TAG, "Service created")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopWakeWordDetection()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_WAKE_WORD -> {
                startWakeWordDetection()
            }
        }

        // Start as foreground
        if (!isForegroundNotificationActive()) {
            startForegroundCompat(buildNotification())
        }

        // Ensure wake-word is running
        if (wakeWordDetector == null) {
            startWakeWordDetection()
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        instance = null
        stopWakeWordDetection()
        serviceScope.cancel()
        Log.d(TAG, "Service destroyed")
        super.onDestroy()
    }

    private fun isForegroundNotificationActive(): Boolean {
        // Simple check — if we have a valid instance, we're foreground
        return true
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Zoya AI Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Zoya AI background service for wake-word detection"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_FROM_SERVICE, true)
        }
        val tapPending = PendingIntent.getActivity(
            this, 0, tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, ZoyaService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(currentTitle)
            .setContentText(currentText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(tapPending)
            .setOngoing(true)
            .setShowWhen(false)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_delete, "Stop", stopPending)
            .build()
    }

    fun updateNotification(title: String, text: String) {
        currentTitle = title
        currentText = text
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFICATION_ID, buildNotification())
        } catch (e: Exception) {
            Log.e(TAG, "Notification update failed: ${e.message}")
        }
    }

    fun startWakeWordDetection() {
        Log.d(TAG, "Starting wake-word detection")
        currentServiceState = ServiceState.WAKE_LISTENING
        updateNotification(
            "🎙️ Zoya bolne ka intezar kar rahi hu",
            "Tap to chat • Say 'Zoya' to wake"
        )

        wakeWordDetector?.stop()
        wakeWordDetector = WakeWordDetector(this) {
            Log.d(TAG, "🔥 WAKE WORD DETECTED in service!")
            stopWakeWordDetection()

            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_FROM_SERVICE, true)
                putExtra(MainActivity.EXTRA_WAKE_WORD_TRIGGERED, true)
            }
            startActivity(openIntent)
        }
        wakeWordDetector?.start()
    }

    fun stopWakeWordDetection() {
        Log.d(TAG, "Stopping wake-word detection")
        wakeWordDetector?.stop()
        wakeWordDetector = null
    }

    fun resumeWakeWordDetection() {
        if (wakeWordDetector == null) {
            startWakeWordDetection()
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    enum class ServiceState {
        DISCONNECTED, CONNECTING, LISTENING, THINKING, SPEAKING, IDLE, WAKE_LISTENING
    }

    companion object {
        const val ACTION_STOP_SERVICE = "com.zoya.ai.action.STOP_SERVICE"
        const val ACTION_START_WAKE_WORD = "com.zoya.ai.action.START_WAKE_WORD"
    }
}
