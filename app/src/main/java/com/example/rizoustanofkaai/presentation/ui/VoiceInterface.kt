package com.example.rizoustanofkaai.presentation.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.layer.GraphicsLayer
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

private val VoiceInk = Color(0xFF29163F)
private val Violet = Color(0xFFB69AF9)
private val Copper = Color(0xFFFFB18D)

@Composable
internal fun VoiceDock(
    state: RizoState,
    onStart: () -> Boolean,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
    backdrop: GraphicsLayer,
    backdropPosition: () -> Offset?,
    modifier: Modifier = Modifier,
    voiceReview: @Composable () -> Unit,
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
    val dark = colors.background.luminance() < .5f
    val glass = when {
        active && dark -> listOf(Color(0xFF56374A), Color(0xFF482D48), Color(0xFF55384D))
        active -> listOf(Color(0xFFF8C7B8), Color(0xFFFAE3F3), Color(0xFFEDC4E6))
        dark -> listOf(Color(0xFF48325E), Color(0xFF342842), Color(0xFF48325E))
        else -> listOf(Color(0xFFEBD9FB), Color(0xFFFAEFFA), Color(0xFFECDCF7))
    }
    val rim = if (active) {
        listOf(Color(0xFFEAA7CF), Color(0xFFFFCBA9), Color(0xFFD180BF), Color(0xFFEAA7CF))
    } else {
        listOf(Color(0xFFA3B7F9), Color(0xFFDDBBFF), Color(0xFFA278DB), Color(0xFFA3B7F9))
    }
    val energy by animateFloatAsState(
        when (phase) {
            CapturePhase.Recording -> 1f
            CapturePhase.Transcribing -> .88f
            CapturePhase.Retry -> .68f
            CapturePhase.Ready -> .63f
        },
        tween(360),
        label = "voice capsule glow",
    )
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
        modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            voiceReview()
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
                Modifier.fillMaxWidth()
                    .voiceGlass(40.dp, glass.mapIndexed { index, color ->
                        color.copy(alpha = if (index == 1) .74f else .82f)
                    }, rim, { energy }, backdrop, backdropPosition)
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
