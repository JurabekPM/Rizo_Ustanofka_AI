package com.example.rizoustanofkaai.presentation.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.rizoustanofkaai.R
import com.example.rizoustanofkaai.presentation.ProductDraft
import com.example.rizoustanofkaai.presentation.RizoViewModel

@Composable
internal fun RizoScreen(model: RizoViewModel, onMicrophone: () -> Boolean, onExport: () -> Unit) {
    val state = model.state
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val listLayer = rememberGraphicsLayer()
    var listPosition by remember { mutableStateOf<Offset?>(null) }
    val voiceDraft = state.draft?.takeIf { it.fromVoice }
    BackHandler(enabled = voiceDraft != null && !state.writing, onBack = model::closeDraft)
    var barHeight by remember { mutableIntStateOf(0) }
    var dockHeight by remember { mutableIntStateOf(0) }
    var heroHeight by remember { mutableIntStateOf(0) }
    var listHeadingHeight by remember { mutableIntStateOf(0) }
    val collapse = remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / heroHeight.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        }
    }
    val compact by remember { derivedStateOf { collapse.value >= 1f } }
    val topPadding = if (barHeight == 0) 56.dp else with(density) { barHeight.toDp() }
    val bottomPadding = if (dockHeight == 0) 78.dp else with(density) { dockHeight.toDp() }
    Box(
        Modifier.fillMaxSize().background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().onGloballyPositioned { listPosition = it.positionInRoot() }.drawWithContent {
                    listLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(listLayer)
                },
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = topPadding,
                    end = 16.dp,
                    bottom = bottomPadding + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Spacer(Modifier.height(VoiceOrbSpace).onSizeChanged { heroHeight = it.height })
                }
                item {
                    if (compact) {
                        Spacer(Modifier.height(if (listHeadingHeight == 0) 48.dp else with(density) { listHeadingHeight.toDp() }))
                    } else {
                        Row(
                            Modifier.fillMaxWidth().onSizeChanged { listHeadingHeight = it.height }.padding(start = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Text(
                                    stringResource(R.string.products),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.onBackground,
                                )
                                Text(
                                    stringResource(R.string.product_count, state.products.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            ExportButton(state.canStart && state.products.isNotEmpty(), onExport)
                        }
                    }
                }
                when {
                    state.loading -> item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    state.loadFailed -> item {
                        TextButton(onClick = model::reload) { Text(stringResource(R.string.retry)) }
                    }
                    state.products.isEmpty() -> item { EmptyList() }
                    else -> items(state.products, key = { it.id }) { product ->
                        Surface(
                            onClick = { model.openDraft(product) },
                            enabled = state.canStart,
                            shape = RoundedCornerShape(15.dp),
                            color = colors.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 8.dp).heightIn(min = 36.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(product.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                SmallIcon(R.drawable.ic_edit, tint = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            InventoryAppBar(
                title = state.installation?.name.orEmpty(),
                onBack = model::closeInstallation,
                canGoBack = state.canLeave,
                compact = compact,
                products = state.products.size,
                enabled = state.canStart,
                listLayer = listLayer,
                onManualEntry = { model.openDraft() },
                onExport = onExport,
                modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { barHeight = it.height },
            )
            VoiceOrb(
                state.capture,
                { model.microphoneLevel },
                Modifier.align(Alignment.TopCenter)
                    .padding(top = topPadding)
                    .size(VoiceOrbSpace)
                    .graphicsLayer {
                        val progress = collapse.value
                        scaleX = 1f - .17f * progress
                        scaleY = scaleX
                        translationY = -22.dp.toPx() * progress
                        alpha = 1f - .34f * progress
                    },
            )
            VoiceDock(
                state,
                onMicrophone,
                model::finishRecording,
                model::pauseRecording,
                model::retryRecording,
                model::discardRecording,
                listLayer,
                { listPosition },
                Modifier.align(Alignment.BottomEnd).onSizeChanged { dockHeight = it.height },
            ) {
                voiceDraft?.let { draft ->
                    VoiceResult(
                        draft,
                        state.writing,
                        state.notice,
                        onSave = { text ->
                            model.changeDraft(text)
                            model.saveDraft()
                        },
                        model::closeDraft,
                        listLayer,
                        { listPosition },
                    )
                }
            }
        }
    }
    state.draft?.takeUnless { it.fromVoice }?.let { draft -> ProductEditor(draft, state.writing, state.notice, model) }
}

@Composable
internal fun ExportButton(enabled: Boolean, onExport: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onExport,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        SmallIcon(R.drawable.ic_download)
        Spacer(Modifier.size(4.dp))
        Text(stringResource(R.string.export_excel))
    }
}

@Composable
private fun EmptyList() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                SmallIcon(R.drawable.ic_list, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(stringResource(R.string.empty_products), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ProductEditor(draft: ProductDraft, busy: Boolean, notice: Int?, model: RizoViewModel) {
    val valid = draft.nameToSave != null
    val title = when {
        draft.productId != null -> R.string.edit_title
        else -> R.string.manual_title
    }
    AlertDialog(
        onDismissRequest = model::closeDraft,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = draft.text,
                    onValueChange = model::changeDraft,
                    label = { Text(stringResource(R.string.product_name)) },
                    placeholder = { Text(stringResource(R.string.product_example)) },
                    enabled = !busy,
                    isError = draft.nameTooLong,
                    supportingText = if (draft.nameTooLong) {
                        { Text(stringResource(R.string.product_too_long)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (valid && !busy) model.saveDraft() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                notice?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (draft.productId != null) {
                    TextButton(onClick = model::removeProduct, enabled = !busy) {
                        Text(stringResource(R.string.remove_product), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = model::saveDraft, enabled = valid && !busy) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = model::closeDraft, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun SmallIcon(resource: Int, tint: Color = androidx.compose.material3.LocalContentColor.current) {
    Icon(painterResource(resource), contentDescription = null, modifier = Modifier.size(20.dp), tint = tint)
}
