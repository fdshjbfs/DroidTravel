// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.droidtravel.app.BuildConfig
import org.droidtravel.app.R
import org.droidtravel.app.device.DeviceInfo
import org.droidtravel.core.device.BootloaderState
import org.droidtravel.core.device.FlavorKind

@Composable
fun HomeScreen(
    state: UiState,
    onCheck: () -> Unit,
    onOnlineChange: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineMedium)

        val device = state.device
        when {
            state.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
                Text(stringResource(R.string.home_loading))
            }
            state.loadError != null -> Text(
                text = stringResource(R.string.home_load_error, state.loadError),
                color = MaterialTheme.colorScheme.error,
            )
            device != null -> {
                DeviceCard(device)
                if (device.bootloader == BootloaderState.LOCKED) {
                    Text(
                        text = stringResource(R.string.bootloader_locked_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(onClick = onCheck, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.btn_find_roms))
                }
                val context = LocalContext.current
                OutlinedButton(
                    onClick = { copyToClipboard(context, "DroidTravel device info", device.diagnostics()) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.btn_copy_info)) }
                OnlineSwitch(state.online, onOnlineChange)
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.about_footer, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DeviceCard(d: DeviceInfo) {
    val unknown = stringResource(R.string.value_unknown)
    val system = d.flavor?.let { f ->
        val base = listOfNotNull(f.name, f.version).joinToString(" ")
        if (f.kind == FlavorKind.CUSTOM_ROM) stringResource(R.string.system_custom_suffix, base) else base
    } ?: stringResource(R.string.system_plain)

    val bootloader = stringResource(
        when (d.bootloader) {
            BootloaderState.LOCKED -> R.string.bootloader_locked
            BootloaderState.LOCKED_CUSTOM_KEY -> R.string.bootloader_locked_custom
            BootloaderState.UNLOCKED -> R.string.bootloader_unlocked
            BootloaderState.UNKNOWN -> R.string.bootloader_unknown
        },
    )

    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(d.displayName, style = MaterialTheme.typography.titleLarge)
            LabeledValue(stringResource(R.string.label_codename), d.codename)
            LabeledValue(stringResource(R.string.label_model), d.model)
            LabeledValue(stringResource(R.string.label_android), "${d.androidRelease} (API ${d.sdkInt})")
            LabeledValue(stringResource(R.string.label_patch), d.securityPatch ?: unknown)
            LabeledValue(stringResource(R.string.label_system), system)
            LabeledValue(stringResource(R.string.label_build), d.buildDisplay)
            d.soc?.let { LabeledValue(stringResource(R.string.label_soc), it) }
            LabeledValue(stringResource(R.string.label_bootloader), bootloader)
            LabeledValue(
                stringResource(R.string.label_slots),
                d.slotSuffix?.let { stringResource(R.string.value_slot_yes, it) } ?: stringResource(R.string.value_slot_no),
            )
            d.kernel?.let { LabeledValue(stringResource(R.string.label_kernel), it) }
        }
    }
}

@Composable
private fun OnlineSwitch(online: Boolean, onChange: (Boolean) -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.online_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.online_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = online, onCheckedChange = onChange)
        }
    }
}
