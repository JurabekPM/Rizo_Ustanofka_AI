package com.example.rizoustanofkaai.presentation.ui

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.rizoustanofkaai.R
import com.example.rizoustanofkaai.presentation.ProductDraft
import kotlinx.coroutines.delay

private val Word = Regex("\\S+")
private val ResultInk = Color(0xFFFAF3FF)
private val IncomingInk = Color(0xFFC4B7FF)
private val ResultTint = listOf(Color(0xEF2F2042), Color(0xF020192F), Color(0xF0272541))
private val ResultRim = listOf(Color(0xFFA8BAFF), Color(0xFF879FE2), Color(0xFFAB7BEF), Color(0xFFE9B9FF), Color(0xFFA8BAFF))

@Composable
internal fun VoiceResult(
    draft: ProductDraft,
    busy: Boolean,
    notice: Int?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    backdrop: GraphicsLayer,
    backdropPosition: () -> Offset?,
) {
    val original = remember { draft.text }
    val field = rememberTextFieldState(initialText = original)
    val text = field.text.toString()
    val editedDraft = draft.copy(text = text)
    val ends = remember {
        val words = Word.findAll(original).map { it.range.last + 1 }.toList()
        (words.take(5) + original.length).distinct()
    }
    var revealed by remember {
        val motionEnabled = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()
        mutableIntStateOf(if (motionEnabled) 1 else ends.size + 1)
    }
    LaunchedEffect(Unit) {
        while (revealed <= ends.size) {
            delay(105)
            if (revealed <= ends.size) revealed++
        }
    }
    val shownChunks = revealed
    val isRevealing = shownChunks in 1..ends.size && text == original
    val energy by animateFloatAsState(if (isRevealing) .98f else .47f, tween(410), label = "voice result glow")
    val transform = remember(shownChunks, isRevealing) {
        if (!isRevealing) null else {
            val start = ends.getOrElse(shownChunks - 2) { 0 }
            val end = ends[shownChunks - 1]
            OutputTransformation {
                if (asCharSequence().toString() == original) {
                    addStyle(SpanStyle(color = IncomingInk), start, end)
                    if (end < length) addStyle(SpanStyle(color = Color.Transparent), end, length)
                }
            }
        }
    }
    val valid = editedDraft.nameToSave != null && !busy
    val fieldLabel = stringResource(R.string.product_name)
    Column(
        Modifier.fillMaxWidth()
            .voiceGlass(20.dp, ResultTint, ResultRim, { energy }, backdrop, backdropPosition)
            .padding(start = 13.dp, end = 10.dp, top = 9.dp, bottom = 7.dp),
    ) {
        Text(
            stringResource(R.string.review_title),
            style = MaterialTheme.typography.labelMedium,
            color = IncomingInk,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        BasicTextField(
            state = field,
            enabled = !busy,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = ResultInk),
            outputTransformation = transform,
            cursorBrush = SolidColor(IncomingInk),
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { performDefaultAction ->
                if (valid) {
                    performDefaultAction()
                    onSave(text)
                }
            },
            modifier = Modifier.fillMaxWidth()
                .onFocusChanged { if (it.isFocused) revealed = ends.size + 1 }
                .semantics { contentDescription = fieldLabel }
                .padding(top = 7.dp, bottom = 4.dp),
        )
        val message = if (editedDraft.nameTooLong) R.string.product_too_long else notice?.takeIf { text == draft.text }
        message?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFC0CB))
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = ResultInk),
            ) { Text(stringResource(R.string.cancel)) }
            Button(
                onClick = { onSave(text) },
                enabled = valid,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE8D8FC), contentColor = Color(0xFF312245)),
            ) { Text(stringResource(R.string.save)) }
        }
    }
}
