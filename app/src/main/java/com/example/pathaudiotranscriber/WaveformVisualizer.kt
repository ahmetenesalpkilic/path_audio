package com.example.pathaudiotranscriber

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable
fun WaveformVisualizer(
    amplitudes: List<Float>,
    currentPosition: Long,
    totalDuration: Long,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "WaveformAnimation")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "PhaseShift"
    )

    val waveHeightMultiplier by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.2f,
        animationSpec = tween(500),
        label = "WaveHeight"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Canvas(modifier = modifier.fillMaxWidth().height(64.dp)) {
        if (amplitudes.isEmpty()) return@Canvas

        val width = size.width
        val height = size.height
        val barCount = 40 // Daha modern görünüm için bar sayısını sabitleyelim
        val barWidth = width / barCount
        val progress = if (totalDuration > 0) currentPosition.toFloat() / totalDuration else 0f
        val activeBarIndex = (progress * barCount).toInt()

        for (i in 0 until barCount) {
            // Dinamik dalga efekti: Sinüs dalgası + Rastgelelik
            val animationOffset = if (isPlaying) {
                sin(phase + i * 0.5f) * 15f
            } else 0f
            
            // Temel yükseklik (dosya verisinden veya varsayılan)
            val baseAmplitude = amplitudes.getOrNull(i % amplitudes.size) ?: 0.5f
            val barHeight = (baseAmplitude * height * 0.6f + animationOffset) * waveHeightMultiplier
            
            val x = i * barWidth
            val color = if (i <= activeBarIndex) primaryColor else secondaryColor.copy(alpha = 0.3f)
            
            // Yuvarlatılmış çubuklar yerine modern "pill" tasarımı
            drawRoundRect(
                color = color,
                topLeft = Offset(x + (barWidth * 0.2f), (height - barHeight.coerceAtLeast(4.dp.toPx())) / 2),
                size = Size(barWidth * 0.6f, barHeight.coerceAtLeast(4.dp.toPx())),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
            )
            
            // Aktif bar üzerine hafif bir parlama (Glow)
            if (i == activeBarIndex && isPlaying) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryColor.copy(alpha = 0.5f), Color.Transparent),
                        center = Offset(x + barWidth / 2, height / 2),
                        radius = barWidth * 2
                    ),
                    radius = barWidth * 2,
                    center = Offset(x + barWidth / 2, height / 2)
                )
            }
        }
    }
}

fun generateAmplitudesForFile(filePath: String?): List<Float> {
    if (filePath == null) return emptyList()
    val seed = filePath.hashCode().toLong()
    val random = java.util.Random(seed)
    return List(60) { 0.2f + random.nextFloat() * 0.6f }
}
