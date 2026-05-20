package com.zoya.ai.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zoya.ai.data.SessionState
import kotlin.math.sin

/**
 * Audio visualizer with state-based colors:
 * - CONNECTING: Yellow
 * - LISTENING (user speaking): Purple
 * - THINKING: Blue
 * - SPEAKING (AI speaking): Pink
 */
@Composable
fun AudioVisualizer(state: SessionState) {
    val barCount = 32
    val infiniteTransition = rememberInfiniteTransition(label = "visualizer")

    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 100f,
        animationSpec = infiniteRepeatable(
            animation = tween(10000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    // Color based on state
    val barColor = when (state) {
        SessionState.CONNECTING -> Color(0xFFFACC15)       // Yellow
        SessionState.LISTENING -> Color(0xFFA855F7)        // Purple (user)
        SessionState.THINKING -> Color(0xFF3B82F6)         // Blue (thinking)
        SessionState.SPEAKING -> Color(0xFFEC4899)         // Pink (AI)
        SessionState.WAKE_LISTENING -> Color(0xFFFACC15)    // Yellow
        else -> Color(0xFF64748B)
    }

    if (state == SessionState.DISCONNECTED || state == SessionState.IDLE) {
        Spacer(modifier = Modifier.height(64.dp))
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val position = i.toFloat() / barCount

            val height = when (state) {
                SessionState.SPEAKING -> {
                    val wave1 = sin((time * 0.8f + i * 0.4f).toDouble()).toFloat() * 0.5f + 0.5f
                    val wave2 = sin((time * 1.2f + i * 0.6f).toDouble()).toFloat() * 0.3f + 0.5f
                    val wave3 = sin((time * 0.5f + i * 0.2f).toDouble()).toFloat() * 0.2f + 0.5f
                    val combined = (wave1 + wave2 + wave3) / 3f
                    6f + combined * 42f
                }
                SessionState.LISTENING -> {
                    val wave = sin((time * 0.3f + i * 0.3f).toDouble()).toFloat() * 0.5f + 0.5f
                    4f + wave * 20f
                }
                SessionState.THINKING -> {
                    val wave = sin((time * 0.6f + i * 0.5f).toDouble()).toFloat() * 0.5f + 0.5f
                    4f + wave * 24f
                }
                SessionState.CONNECTING -> {
                    val wave = sin((time * 0.4f + i * 0.4f).toDouble()).toFloat() * 0.5f + 0.5f
                    3f + wave * 10f
                }
                else -> 4f
            }

            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(height.dp)
                    .clip(RoundedCornerShape(50))
                    .background(barColor.copy(alpha = 0.7f))
            )
        }
    }
}
