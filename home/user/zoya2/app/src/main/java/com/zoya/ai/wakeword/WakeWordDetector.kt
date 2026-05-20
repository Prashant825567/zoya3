package com.zoya.ai.wakeword

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.*
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Offline wake-word detector using Vosk.
 * Detects: "zoya", "hey zoya", "hello zoya" completely offline.
 * 
 * IMPORTANT: Place vosk-model-small-en-us-0.15 folder in app/src/main/assets/
 * Download from: https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip
 */
class WakeWordDetector(
    private val context: Context,
    private val onWakeWordDetected: () -> Unit
) {
    companion object {
        private const val TAG = "WakeWordDetector"
        private const val SAMPLE_RATE = 16000
        private const val BUFFER_SIZE = 4096
        private const val MODEL_DIR_NAME = "vosk-model-small-en-us-0.15"
    }

    private var audioRecord: AudioRecord? = null
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var isListening = false
    private var listeningJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        LibVosk.setLogLevel(LogLevel.INFO)
    }

    fun start() {
        if (isListening) return
        isListening = true
        Log.d(TAG, "Starting wake-word detection...")

        listeningJob = scope.launch {
            try {
                val modelPath = prepareModel()
                if (modelPath == null) {
                    Log.e(TAG, "Model not found in assets! Wake-word disabled.")
                    isListening = false
                    return@launch
                }

                model = Model(modelPath)
                recognizer = Recognizer(model, SAMPLE_RATE.toFloat())

                val bufferSize = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )

                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize * 2
                )

                audioRecord?.startRecording()
                Log.d(TAG, "Wake-word detector ACTIVE — listening for 'zoya'")

                val buffer = ByteArray(BUFFER_SIZE)
                while (isListening && coroutineContext.isActive) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0) {
                        if (recognizer?.acceptWaveForm(buffer, read) == true) {
                            val result = recognizer?.result ?: ""
                            if (result.isNotBlank()) {
                                Log.d(TAG, "Recognized: $result")
                                if (containsWakeWord(result)) {
                                    Log.d(TAG, "🔥 WAKE WORD DETECTED!")
                                    isListening = false
                                    withContext(Dispatchers.Main) {
                                        onWakeWordDetected()
                                    }
                                    break
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Wake-word error: ${e.message}", e)
            } finally {
                cleanup()
            }
        }
    }

    fun stop() {
        isListening = false
        listeningJob?.cancel()
        listeningJob = null
        cleanup()
    }

    private fun cleanup() {
        try { audioRecord?.stop(); audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        recognizer?.close()
        recognizer = null
        model?.close()
        model = null
        Log.d(TAG, "Wake-word detector STOPPED")
    }

    private fun containsWakeWord(text: String): Boolean {
        val lower = text.lowercase().trim()
        return lower.contains("zoya")
    }

    private fun prepareModel(): String? {
        val filesDir = context.filesDir
        val modelDir = filesDir.resolve(MODEL_DIR_NAME)

        // If already extracted, use it
        if (modelDir.exists() && modelDir.resolve("am").exists()) {
            Log.d(TAG, "Model already extracted: ${modelDir.absolutePath}")
            return modelDir.absolutePath
        }

        // Try to copy from assets
        return try {
            copyAssetFolder(MODEL_DIR_NAME, modelDir)
            if (modelDir.resolve("am").exists()) {
                Log.d(TAG, "Model extracted to: ${modelDir.absolutePath}")
                modelDir.absolutePath
            } else {
                Log.e(TAG, "Model copy incomplete — am folder missing")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Copy error: ${e.message}")
            null
        }
    }

    private fun copyAssetFolder(srcPath: String, destDir: File) {
        val assetManager = context.assets
        val items = assetManager.list(srcPath) ?: return
        destDir.mkdirs()
        for (item in items) {
            val src = "$srcPath/$item"
            val dest = destDir.resolve(item)
            val nested = assetManager.list(src)
            if (nested.isNullOrEmpty()) {
                assetManager.open(src).use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
            } else {
                dest.mkdirs()
                copyAssetFolder(src, dest)
            }
        }
    }
}
