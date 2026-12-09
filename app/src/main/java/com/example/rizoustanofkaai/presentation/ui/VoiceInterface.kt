package com.example.rizoustanofkaai.presentation.ui

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.rizoustanofkaai.R
import com.example.rizoustanofkaai.presentation.CapturePhase
import com.example.rizoustanofkaai.presentation.RizoState
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

private val VoiceInk = Color(0xFF29163F)
private val Violet = Color(0xFFB69AF9)
private val Copper = Color(0xFFFFB18D)
internal val VoiceOrbSpace = 158.dp

@Composable
internal fun VoicePrompt(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.voice_title),
        modifier.fillMaxWidth().padding(top = VoiceOrbSpace, bottom = 11.dp),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
}

@Composable
internal fun VoiceDock(
    state: RizoState,
    onStart: () -> Boolean,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val phase = state.capture
    val colors = MaterialTheme.colorScheme
    val active = phase == CapturePhase.Recording
    val enabled = active || state.canStart
    val label = if (active && state.seconds > 0) stringResource(R.string.recording_timer, state.seconds)
    else stringResource(
        when (phase) {
            CapturePhase.Ready -> R.string.hold_to_record
            CapturePhase.Recording -> R.string.release_to_finish
            CapturePhase.Transcribing -> R.string.transcribing
            CapturePhase.Retry -> R.string.retry_recording
        }
    )
    val action = stringResource(if (active) R.string.finish_recording else R.string.record)
    val start by rememberUpdatedState(onStart)
    val finish by rememberUpdatedState(onFinish)
    val cancel by rememberUpdatedState(onCancel)
    val canStart by rememberUpdatedState(state.canStart)
    val shape = CircleShape
    val dark = colors.background.luminance() < .5f
    val glass = when {
        active && dark -> listOf(Color(0xFF56374A), Color(0xFF482D48), Color(0xFF55384D))
        active -> listOf(Color(0xFFF8C7B8), Color(0xFFFAE3F3), Color(0xFFEDC4E6))
        dark -> listOf(Color(0xFF48325E), Color(0xFF342842), Color(0xFF48325E))
        else -> listOf(Color(0xFFEBD9FB), Color(0xFFFAEFFA), Color(0xFFECDCF7))
    }
    val input = if (phase == CapturePhase.Retry) {
        Modifier.clickable(role = Role.Button, onClick = onRetry)
    } else {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (!canStart) return@awaitEachGesture
                down.consume()
                if (!start()) return@awaitEachGesture
                var released = false
                try {
                    val up = waitForUpOrCancellation()
                    up?.consume()
                    released = up?.id == down.id
                } finally {
                    if (released) finish() else cancel()
                }
            }
        }.semantics(mergeDescendants = true) {
            role = Role.Button
            if (!enabled) disabled()
            else onClick(label = action) {
                if (active) onFinish() else onStart()
                true
            }
        }.onKeyEvent { event ->
            if (event.key != Key.Spacebar && event.key != Key.Enter) return@onKeyEvent false
            if (event.type == KeyEventType.KeyDown) return@onKeyEvent true
            if (event.type != KeyEventType.KeyUp) return@onKeyEvent false
            if (active) onFinish() else if (state.canStart) onStart()
            true
        }.focusable(enabled)
    }
    Box(
        modifier.fillMaxWidth().navigationBarsPadding(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 19.dp, top = 4.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (state.draft == null) {
                state.notice?.let { notice ->
                    val success = notice == R.string.export_success
                    val hint = notice == R.string.hold_to_record_hint
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (success || hint) colors.primaryContainer else colors.errorContainer,
                        contentColor = if (success || hint) colors.onPrimaryContainer else colors.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(stringResource(notice), style = MaterialTheme.typography.bodySmall)
                            if (phase == CapturePhase.Retry) {
                                TextButton(onClick = onDiscard, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                    Text(stringResource(R.string.discard_recording))
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.widthIn(max = 208.dp).fillMaxWidth()
                    .shadow(7.dp, shape, clip = false, ambientColor = Color(0x55482A69), spotColor = Color(0x66482A69))
                    .clip(shape)
                    .background(Brush.horizontalGradient(glass.mapIndexed { index, color ->
                        color.copy(alpha = if (index == 1) .74f else .82f)
                    }))
                    .border(1.dp, if (active) Color(0xAAB2768F) else Color(0xB3A78EBF), shape)
                    .then(input)
                    .heightIn(min = 56.dp)
                    .padding(start = 7.dp, end = 11.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .background(Brush.linearGradient(
                            if (active) listOf(Copper, Color(0xFFF190BD)) else listOf(Color(0xFFE0C6FF), Color(0xFFBC97F4))
                        ))
                        .border(1.dp, Color.White.copy(alpha = .28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (phase == CapturePhase.Transcribing) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = VoiceInk, strokeWidth = 2.dp)
                    } else {
                        Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(19.dp), tint = VoiceInk)
                    }
                }
                Text(
                    label,
                    Modifier.weight(1f).padding(horizontal = 5.dp),
                    color = colors.onBackground,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                SignalMark(Modifier.size(22.dp, 19.dp), color = if (active && dark) Copper else colors.primary)
            }
        }
    }
}

@Composable
internal fun SignalMark(modifier: Modifier = Modifier, color: Color = Violet) {
    Canvas(modifier) {
        val lengths = floatArrayOf(.25f, .56f, .94f, .56f, .25f)
        for ((index, length) in lengths.withIndex()) {
            val x = size.width * (index + 1) / (lengths.size + 1)
            val dy = size.height * length / 2f
            drawLine(color, Offset(x, center.y - dy), Offset(x, center.y + dy), 1.65.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun VoiceOrb(phase: CapturePhase, microphoneLevel: () -> Float, modifier: Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    val level by rememberUpdatedState(microphoneLevel)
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
        val radius = size.minDimension * .397f
        val center = Offset(size.width / 2, size.height / 2)
        val glow = Brush.radialGradient(
            .0f to Color(0x826B3DAD), .63f to Color(0x407241A6), 1f to Color.Transparent,
            center = center + Offset(0f, radius * .09f), radius = radius * 1.28f,
        )
        val core = Brush.sweepGradient(
            listOf(
                Color(0xFF9474E7), Color(0xFF5833A4), Color(0xFF362450), Color(0xFFA572E6),
                Color(0xFFF1B4CA), Color(0xFF7250CA), Color(0xFF9474E7),
            ),
            center,
        )
        val highlights = Brush.radialGradient(
            listOf(Color(0xCBFCF1FF), Color(0x57E7CBFF), Color.Transparent),
            center - Offset(radius * .32f, radius * .74f), radius * 1.25f,
        )
        val warmth = Brush.radialGradient(
            listOf(Color(0xAFFAB49C), Color(0x65D36EA1), Color.Transparent),
            center + Offset(radius * .58f, radius * .52f), radius,
        )
        val strands = Brush.linearGradient(
            listOf(Color(0x50F2DAFF), Color(0xC0E9D2FF), Color(0xA1A38CF7), Color(0xCCFFCBB1)),
            center - Offset(radius, radius * .6f), center + Offset(radius * .88f, radius * .61f),
        )
        val sphere = Path().apply {
            addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
        }
        val bands = List(27) { Path() }
        val thick = Stroke(width = .76.dp.toPx())
        val thin = Stroke(width = .43.dp.toPx())
        val samples = FloatArray(63) { it / 62f }
        onDrawBehind {
            val energy = if (phase == CapturePhase.Recording) level() else 0f
            val t = time
            drawCircle(glow, radius * 1.27f, center + Offset(0f, radius * .09f))
            scale(1f + .075f * energy, pivot = center) {
                drawCircle(core, radius, center)
                drawCircle(highlights, radius, center)
                drawCircle(warmth, radius, center)
                clipPath(sphere) {
                    bands.forEachIndexed { band, path ->
                        path.reset()
                        samples.forEachIndexed { index, sample ->
                            val x = center.x + (2f * sample - 1f) * radius
                            val bend = (.18f + .11f * energy) * sin(6.35f * sample + band * .067f + t * 1.8f) +
                                .11f * sin(10.3f * sample - band * .13f - t) * sin(PI.toFloat() * sample)
                            val y = center.y + (-.69f + band * .055f + bend) * radius
                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, strands, alpha = .72f + .15f * energy, style = if (band % 6 == 0) thick else thin)
                    }
                }
                drawCircle(Color(0x73ECDCFF), radius - .5.dp.toPx(), center, style = thin)
            }
        }
    })
}
