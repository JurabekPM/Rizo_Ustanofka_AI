package com.example.rizoustanofkaai.presentation.ui

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.rizoustanofkaai.BuildConfig
import com.example.rizoustanofkaai.R
import com.example.rizoustanofkaai.presentation.RizoViewModel
import com.example.rizoustanofkaai.products.domain.Installation
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.text.DateFormat
import java.util.Date

@Composable
internal fun InstallationHome(model: RizoViewModel) {
    val state = model.state
    val colors = MaterialTheme.colorScheme
    var creating by rememberSaveable { mutableStateOf(false) }
    var changingServer by rememberSaveable { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.installations),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground,
                )
                TextButton(onClick = { changingServer = true }, enabled = state.canLeave) {
                    Text(stringResource(R.string.server_settings))
                }
            }
            Button(
                onClick = { creating = true },
                enabled = state.available,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.new_installation)) }

            state.notice?.let {
                Text(
                    stringResource(it),
                    Modifier.padding(top = 12.dp),
                    color = colors.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(20.dp))
                state.loadFailed -> TextButton(onClick = model::reload) { Text(stringResource(R.string.retry)) }
                state.installations.isEmpty() -> Text(
                    stringResource(R.string.no_installations),
                    Modifier.padding(top = 18.dp),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(top = 18.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.installations, key = { it.id }) { installation ->
                        InstallationCard(installation, state.available) { model.openInstallation(installation) }
                    }
                }
            }
        }
    }
    if (creating) {
        NewInstallationDialog(
            onDismiss = { creating = false },
            onCreate = {
                creating = false
                model.createInstallation(it)
            },
        )
    }
    if (changingServer) {
        ServerSettingsDialog(
            initialAddress = model.serverAddress?.url.orEmpty(),
            onDismiss = { changingServer = false },
            onSave = model::saveServerAddress,
            fromQr = model::scannedServerAddress,
        )
    }
}

@Composable
private fun InstallationCard(installation: Installation, enabled: Boolean, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(installation.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            val count = stringResource(R.string.product_count, installation.productCount)
            val detail = if (installation.createdAt == 0L) count else {
                val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(installation.createdAt))
                stringResource(R.string.installation_details, count, date)
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun NewInstallationDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val validName = Installation.nameForSaving(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_installation)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.shop_name)) },
                isError = name.isNotBlank() && validName == null,
                supportingText = {
                    if (name.isNotBlank() && validName == null) Text(stringResource(R.string.shop_name_too_long))
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { validName?.let(onCreate) }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(enabled = validName != null, onClick = { validName?.let(onCreate) }) {
                Text(stringResource(R.string.create_installation))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ServerSettingsDialog(
    initialAddress: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Boolean,
    fromQr: (String) -> String?,
) {
    var address by rememberSaveable { mutableStateOf(initialAddress) }
    var invalid by rememberSaveable { mutableStateOf(false) }
    var scanMessage by rememberSaveable { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val scanPrompt = stringResource(R.string.server_qr_prompt)
    val focus = LocalFocusManager.current
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { payload ->
            val scanned = fromQr(payload)
            if (scanned == null) {
                scanMessage = R.string.server_qr_invalid
            } else {
                address = scanned
                invalid = false
                scanMessage = R.string.server_qr_ready
            }
        }
    }
    val save = {
        if (onSave(address)) onDismiss() else invalid = true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.server_settings)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        invalid = false
                        scanMessage = null
                    },
                    label = { Text(stringResource(R.string.server_address)) },
                    placeholder = {
                        Text(stringResource(if (BuildConfig.DEBUG) R.string.server_lan_example else R.string.server_https_example))
                    },
                    supportingText = {
                        val hint = when {
                            invalid -> R.string.server_address_invalid
                            BuildConfig.DEBUG -> R.string.server_address_debug_hint
                            else -> R.string.server_address_https_hint
                        }
                        Text(stringResource(hint))
                    },
                    isError = invalid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
                        scanMessage = R.string.server_qr_camera_missing
                    } else {
                        focus.clearFocus()
                        scan.launch(
                            ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                .setCaptureActivity(ServerQrCaptureActivity::class.java)
                                .setPrompt(scanPrompt)
                                .setBeepEnabled(false)
                                .setBarcodeImageEnabled(false),
                        )
                    }
                }) {
                    Text(stringResource(R.string.server_qr_scan))
                }
                scanMessage?.let {
                    Text(
                        stringResource(it),
                        color = if (it == R.string.server_qr_ready) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(enabled = address.isNotBlank(), onClick = save) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
