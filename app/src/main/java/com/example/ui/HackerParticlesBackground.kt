package com.example.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.GloryOrange
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianBg
import kotlin.math.PI
import kotlin.math.sin

private data class HackerParticle(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val driftAmp: Float,
    val alpha: Float,
    val isGoldSpark: Boolean,
)

@Composable
fun HackerParticlesBackground(
    isRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val particles = remember {
        List(28) { idx ->
            val seed = (idx * 73 + 19) % 100
            HackerParticle(
                xFrac = ((idx * 37 + 11) % 97) / 97f,
                yOffset = ((idx * 53 + 7) % 100) / 100f,
                speed = 0.65f + (seed % 5) * 0.28f,
                radiusDp = 1.2f + (idx % 4) * 0.75f,
                driftAmp = 0.012f + (idx % 3) * 0.008f,
                alpha = 0.22f + (idx % 5) * 0.12f,
                isGoldSpark = idx % 7 == 0,
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "hacker_particles")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRunning) 7500 else 11500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "particle_phase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aura_pulse",
    )

    Box(modifier = modifier.background(ObsidianBg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            // Top & bottom crimson hacker aura glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CrimsonStop.copy(alpha = (if (isRunning) 0.22f else 0.14f) * pulse),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.5f, h * 0.14f),
                    radius = (w * 0.85f).coerceAtLeast(1f),
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GloryOrange.copy(alpha = 0.12f * pulse),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.5f, h * 0.92f),
                    radius = (w * 0.75f).coerceAtLeast(1f),
                ),
            )

            // Subtle hacker cyber matrix grid lines
            val gridStep = 36.dp.toPx()
            val gridColor = CrimsonStop.copy(alpha = 0.055f)
            var gx = 0f
            while (gx < w) {
                drawLine(color = gridColor, start = Offset(gx, 0f), end = Offset(gx, h), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = 0f
            while (gy < h) {
                drawLine(color = gridColor, start = Offset(0f, gy), end = Offset(w, gy), strokeWidth = 1f)
                gy += gridStep
            }

            // Rising glowing crimson embers & sparks
            for (p in particles) {
                val travel = (p.yOffset - (phase * p.speed)) % 1f
                val yFrac = if (travel < 0f) travel + 1f else travel
                val sway = sin((phase * 2f * PI + p.yOffset * 9f).toDouble()).toFloat() * p.driftAmp
                val x = ((p.xFrac + sway).coerceIn(0.02f, 0.98f)) * w
                val y = yFrac * h
                val baseColor = if (p.isGoldSpark) MoltenGold else CrimsonStop
                val rPx = p.radiusDp.dp.toPx()

                // Soft outer glow
                drawCircle(
                    color = baseColor.copy(alpha = p.alpha * 0.28f),
                    radius = rPx * 3.1f,
                    center = Offset(x, y),
                )
                // Bright core spark
                drawCircle(
                    color = baseColor.copy(alpha = (p.alpha * (0.75f + 0.25f * pulse)).coerceAtMost(0.9f)),
                    radius = rPx,
                    center = Offset(x, y),
                )
            }
        }
    }
}
