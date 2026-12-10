package com.example.rizoustanofkaai.presentation.ui

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.rizoustanofkaai.presentation.CapturePhase
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal val VoiceOrbSpace = 166.dp

@Composable
internal fun VoiceOrb(phase: CapturePhase, microphoneLevel: () -> Float, modifier: Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    val level by rememberUpdatedState(microphoneLevel)
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    LaunchedEffect(phase) {
        val moving = phase == CapturePhase.Recording || phase == CapturePhase.Transcribing
        val allowsMotion = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()
        if (!moving || !allowsMotion) {
            time = 0f
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        var last = start
        while (isActive) {
            withFrameNanos { now ->
                if (now - last >= 28_000_000) {
                    time = (now - start) / 1_000_000_000f
                    last = now
                }
            }
        }
    }
    Spacer(modifier.drawWithCache {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension * .347f
        val haloRadius = size.minDimension * .5f
        val ambientTint = when (phase) {
            CapturePhase.Recording -> Color(0xFFBF74CE)
            CapturePhase.Transcribing -> Color(0xFF768CF5)
            CapturePhase.Retry -> Color(0xFFD190AD)
            CapturePhase.Ready -> Color(0xFFA278EB)
        }
        val halo = Brush.radialGradient(
            0f to ambientTint.copy(alpha = if (dark) .73f else .56f),
            .68f to ambientTint.copy(alpha = if (dark) .32f else .25f),
            1f to Color.Transparent,
            center = center, radius = haloRadius,
        )
        val core = Brush.radialGradient(
            .0f to Color(0xFF9A65D4), .26f to Color(0xFF5A3A85),
            .67f to Color(0xFF2A204B), 1f to Color(0xFF131329),
            center = center - Offset(radius * .37f, radius * .39f), radius = radius * 1.44f,
        )
        val blueReflection = Brush.radialGradient(
            listOf(Color(0xAA73C9FF), Color(0x387A72FF), Color.Transparent),
            center + Offset(radius * .65f, radius * .60f), radius * 1.03f,
        )
        val rim = Brush.sweepGradient(
            listOf(Color(0xAFA192F7), Color(0xEDA6DDFF), Color(0x67788BE1), Color(0x60A06EDB), Color(0xE1F8D6FF), Color(0xAFA192F7)),
            center,
        )
        val strands = Brush.linearGradient(
            listOf(Color(0x35BA8AEC), Color(0xDDF5C6FF), Color(0xBCAEA3FE), Color(0xD9A6E8FF)),
            center - Offset(radius, radius * .18f), center + Offset(radius, radius * .35f),
        )
        val shell = Path().apply {
            for (point in 0..120) {
                val angle = (2 * PI * point / 120).toFloat()
                val distance = radius * (1f + .04f * sin(angle * 3f + 1.18f) + .022f * cos(angle * 5f - .8f))
                val x = center.x + cos(angle) * distance
                val y = center.y + sin(angle) * distance
                if (point == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        val bands = List(15) { Path() }
        val main = Stroke(1.12.dp.toPx())
        val fine = Stroke(.54.dp.toPx())
        val outline = Stroke(.85.dp.toPx())
        val reflection = Stroke(2.5.dp.toPx())
        onDrawBehind {
            val volume = if (phase == CapturePhase.Recording) level().coerceIn(0f, 1f) else 0f
            val moving = phase == CapturePhase.Recording || phase == CapturePhase.Transcribing
            drawCircle(halo, haloRadius, center, alpha = if (moving) .96f else .76f)
            scale(1f + volume * .095f, pivot = center) {
                drawPath(shell, rim, alpha = .18f, style = reflection)
                drawPath(shell, core)
                drawPath(shell, blueReflection)
                clipPath(shell) {
                    bands.forEachIndexed { index, path ->
                        val band = (index - 7) / 7f
                        path.reset()
                        for (point in 0..90) {
                            val x = 2.18f * point / 90f - 1.09f
                            val wave = sin(x * 3.13f + time * 2.2f + 1.57f + band * .53f) * (.29f + volume * .19f)
                            val spacing = .25f + .12f * cos(x * 2.9f + band)
                            val y = center.y + (-x * .25f + wave + band * spacing + .04f) * radius
                            val horizontal = center.x + x * radius
                            if (point == 0) path.moveTo(horizontal, y) else path.lineTo(horizontal, y)
                        }
                        drawPath(path, strands, alpha = .31f + .49f * (1f - abs(band)), style = if (index == 7) main else fine)
                    }
                }
                drawPath(shell, rim, style = outline)
            }
        }
    })
}
