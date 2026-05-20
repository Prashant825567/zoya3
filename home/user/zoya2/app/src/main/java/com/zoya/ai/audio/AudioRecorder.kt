package com.zoya.ai.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import android.media.AudioTimestamp

/**
 * AudioRecorder with echo cancellation.
 * When AI is speaking (playback active), mic is auto-muted
 * to prevent the feedback loop (AI voice → mic → Gemini → AI voice loop).
 */
class AudioRecorder {

    companion object {
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val TAG = "AudioRecorder"
    }

    private var audioRecord: AudioRecord? = null
    private var isRecording = false

    /**
     * When AI is speaking, we pause sending mic data to WebSocket.
     * This prevents the AI's own voice from being picked up by the mic
     * and creating a feedback loop.
     */
    @Volatile
    var isAiSpeaking = false

    /**
     * Start recording. Returns a Flow of audio chunks.
     * When isAiSpeaking = true, chunks are NOT emitted (mic auto-muted).
     */
    fun startRecording(): Flow<ByteArray> = flow {
        val bufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        val buffer = ByteArray(bufferSize)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,  // Better echo cancellation
            SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            bufferSize * 2
        )

        audioRecord?.startRecording()
        isRecording = true

        try {
            while (coroutineContext.isActive && isRecording) {
                val bytesRead = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (bytesRead > 0) {
                    // Only emit when AI is NOT speaking (prevents echo loop)
                    if (!isAiSpeaking) {
                        emit(buffer.copyOf(bytesRead))
                    }
                }
            }
        } finally {
            stopRecording()
        }
    }.flowOn(androidx.coroutines.Dispatchers.IO)

    fun stopRecording() {
        isRecording = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Stop error: ${e.message}")
        }
        audioRecord = null
    }
}
