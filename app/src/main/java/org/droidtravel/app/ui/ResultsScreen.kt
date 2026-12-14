// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.droidtravel.app.R
import org.droidtravel.core.compat.RomBuild
import org.droidtravel.core.compat.RomCheck
import org.droidtravel.core.compat.Verdict
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(check: CheckState, onBack: () -> Unit) {
    val title = when (check) {
        is CheckState.Done -> check.title
        is CheckState.Running -> check.title
        CheckState.Idle -> ""
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.results_title, title), maxLines = 2) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.results_back))
                }
            },
        )
        when (check) {
            is CheckState.Done -> ResultsList(check.results)
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.results_loading))
                }
            }
        }
    }
}

@Composable
private fun ResultsList(results: List<RomCheck>) {
    // Best matches first, so the most trustworthy option is at the top.
    val sorted = results.sortedBy { it.verdict.ordinal }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "safety") { SafetyCard() }
        items(sorted, key = { it.rom.id }) { RomCard(it) }
        item(key = "disclaimer") {
            Text(
                stringResource(R.string.results_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SafetyCard() {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.safety_title), style = MaterialTheme.typography.titleMedium)
            listOf(R.string.safety_1, R.string.safety_2, R.string.safety_3, R.string.safety_4, R.string.safety_5).forEach {
                Text("• " + stringResource(it), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun RomCard(check: RomCheck) {
    val lang = Locale.getDefault().language
    val uri = LocalUriHandler.current
    val showDetails = check.verdict != Verdict.NOT_SUPPORTED && check.verdict != Verdict.ERROR

    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(check.rom.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                VerdictBadge(check.verdict)
            }
            Text(check.rom.descriptionFor(lang), style = MaterialTheme.typography.bodyMedium)

            // Copy to locals: properties of classes from :core cannot be smart-cast across modules.
            val codename = check.codename
            if (codename != null) {
                Text(
                    stringResource(R.string.matched_as, check.deviceName ?: codename, codename),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            check.reasons.forEach { reason ->
                Text(
                    text = (if (reason.isWarning()) "⚠ " else "✓ ") + stringResource(reason.text()),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            check.note?.let {
                Text(
                    stringResource(R.string.list_verified, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            check.installMethod?.let {
                Text(
                    stringResource(R.string.install_method, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (check.builds.isNotEmpty()) {
                Text(stringResource(R.string.builds_title), style = MaterialTheme.typography.titleSmall)
                check.builds.take(3).forEach { BuildRow(it) }
            }

            if (showDetails && check.rom.requirements.isNotEmpty()) {
                Text(stringResource(R.string.requirements_title), style = MaterialTheme.typography.titleSmall)
                check.rom.requirements.mapNotNull(::requirementText).forEach {
                    Text("• " + stringResource(it), style = MaterialTheme.typography.bodyMedium)
                }
            }

            val links = check.links
            if (showDetails && links != null) {
                links.install?.let { url ->
                    FilledTonalButton(onClick = { uri.openUri(url) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.btn_install_guide))
                    }
                }
                (links.downloads ?: links.device)?.let { url ->
                    OutlinedButton(onClick = { uri.openUri(url) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.btn_downloads))
                    }
                }
                val devicePage = links.device
                if (devicePage != null && links.downloads != null) {
                    OutlinedButton(onClick = { uri.openUri(devicePage) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.btn_device_page))
                    }
                }
            }
            OutlinedButton(onClick = { uri.openUri(check.rom.homepage) }, modifier = Modifier.fillMaxWidth()) {
                Text(check.rom.homepage.removePrefix("https://").trimEnd('/'))
            }
        }
    }
}

@Composable
private fun BuildRow(b: RomBuild) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = listOfNotNull(
                b.version.ifBlank { null },
                b.type,
                b.date,
                b.sizeBytes?.let { Formatter.formatShortFileSize(context, it) },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(b.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val sha = b.sha256
        if (sha != null) {
            Text(stringResource(R.string.build_sha, sha), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { copyToClipboard(context, "SHA-256", sha) }) {
                Text(stringResource(R.string.btn_copy_sha))
            }
        } else {
            Text(
                stringResource(R.string.sha_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
