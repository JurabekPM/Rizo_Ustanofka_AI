package com.example.rizoustanofkaai.presentation.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

@Composable
internal fun Modifier.voiceGlass(
    cornerRadius: Dp,
    tint: List<Color>,
    rim: List<Color>,
    glow: () -> Float,
    backdrop: GraphicsLayer,
    backdropPosition: () -> Offset?,
): Modifier {
    var position by remember { mutableStateOf<Offset?>(null) }
    val frosted = rememberGraphicsLayer()
    return onGloballyPositioned { position = it.positionInRoot() }.drawWithCache {
        val radius = CornerRadius(cornerRadius.toPx().coerceAtMost(size.height / 2))
        val outline = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), radius)) }
        val tintBrush = Brush.linearGradient(tint)
        val rimBrush = Brush.sweepGradient(rim, Offset(size.width / 2, size.height / 2))
        val reflection = Brush.verticalGradient(listOf(Color.White.copy(alpha = .25f), Color.Transparent), endY = size.height * .51f)
        val blur = 6.dp.toPx()
        val frostEffect = if (Build.VERSION.SDK_INT >= 31) BlurEffect(null, blur, blur, TileMode.Clamp) else null
        val bounds = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())
        val haloStrokes = (12 downTo 1).map { step ->
            val spread = (12 - step) / 11f
            Stroke(width = (step * 1.8f).dp.toPx()) to (.009f + .065f * spread * spread)
        }
        val edge = Stroke(1.2.dp.toPx())
        onDrawWithContent {
            val energy = glow().coerceIn(0f, 1f)
            haloStrokes.forEach { (stroke, opacity) ->
                drawRoundRect(rimBrush, cornerRadius = radius, alpha = energy * opacity, style = stroke)
            }
            clipPath(outline) {
                val target = position
                val source = backdropPosition()
                if (frostEffect != null && target != null && source != null && bounds.width > 0 && bounds.height > 0) {
                    frosted.renderEffect = frostEffect
                    frosted.record(size = bounds) {
                        translate(source.x - target.x, source.y - target.y) { drawLayer(backdrop) }
                    }
                    drawLayer(frosted)
                }
                drawRoundRect(tintBrush, cornerRadius = radius)
                drawRoundRect(reflection, cornerRadius = radius)
            }
            drawContent()
            drawRoundRect(rimBrush, cornerRadius = radius, alpha = .40f + energy * .58f, style = edge)
        }
    }
}
