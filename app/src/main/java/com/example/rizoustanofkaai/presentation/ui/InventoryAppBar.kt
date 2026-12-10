package com.example.rizoustanofkaai.presentation.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.rizoustanofkaai.R
import kotlin.math.ceil

@Composable
internal fun InventoryAppBar(
    title: String,
    onBack: () -> Unit,
    canGoBack: Boolean,
    compact: Boolean,
    products: Int,
    enabled: Boolean,
    listLayer: GraphicsLayer,
    onManualEntry: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val background = colors.background
    val blurredRows = rememberGraphicsLayer()
    Row(
        modifier.fillMaxWidth()
            .drawWithCache {
                val fadeEnd = size.height + 29.dp.toPx()
                val fadeSize = Size(size.width, fadeEnd)
                val layerSize = IntSize(ceil(size.width).toInt(), ceil(fadeEnd).toInt())
                val bounds = Rect(0f, 0f, size.width, fadeEnd)
                val radius = 7.dp.toPx()
                val effect = if (Build.VERSION.SDK_INT >= 31) BlurEffect(null, radius, radius, TileMode.Clamp) else null
                val mask = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (compact) .69f else .34f),
                    .46f to Color.White.copy(alpha = .52f),
                    .77f to Color.White.copy(alpha = .17f),
                    1f to Color.Transparent,
                    endY = fadeEnd,
                )
                val tint = Brush.verticalGradient(
                    0f to background.copy(alpha = .94f),
                    .42f to background.copy(alpha = .80f),
                    .7f to background.copy(alpha = .38f),
                    1f to background.copy(alpha = 0f),
                    endY = fadeEnd,
                )
                val shadow = Brush.verticalGradient(
                    0f to Color.Transparent,
                    .52f to Color(0x17543A70),
                    .74f to Color(0x0B543A70),
                    1f to Color.Transparent,
                    endY = fadeEnd,
                )
                val paint = Paint()
                onDrawBehind {
                    if (effect != null && layerSize.width > 0 && layerSize.height > 0) {
                        // Reuse the list's drawing in a layer limited to the height of the glass.
                        blurredRows.renderEffect = effect
                        blurredRows.record(size = layerSize) {
                            drawRect(background)
                            drawLayer(listLayer)
                        }
                        drawIntoCanvas { canvas ->
                            canvas.saveLayer(bounds, paint)
                            drawLayer(blurredRows)
                            drawRect(mask, size = fadeSize, blendMode = BlendMode.DstIn)
                            canvas.restore()
                        }
                    }
                    drawRect(tint, size = fadeSize)
                    if (compact) drawRect(shadow, size = fadeSize)
                }
            }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp),
    ) {
        IconButton(onClick = onBack, enabled = canGoBack) {
            Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.back_to_installations))
        }
        Text(
            if (compact) stringResource(R.string.product_count, products) else title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onBackground,
            fontWeight = FontWeight.SemiBold,
        )
        TextButton(
            onClick = onManualEntry,
            enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Text(stringResource(R.string.manual_entry_short))
        }
        if (compact) {
            Surface(color = colors.primaryContainer.copy(alpha = .63f), shape = RoundedCornerShape(13.dp)) {
                ExportButton(enabled && products > 0, onExport)
            }
        }
    }
}
