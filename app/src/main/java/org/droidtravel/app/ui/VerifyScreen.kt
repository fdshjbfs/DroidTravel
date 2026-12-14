// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.ui

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.droidtravel.app.R
import org.droidtravel.core.util.Sha256
import java.io.IOException

/** Computes the SHA-256 of a downloaded file on the phone and compares it with the project's published checksum. */
@Composable
fun VerifyScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var expected by rememberSaveable { mutableStateOf("") }
    var fileName by remember { mutableStateOf<String?>(null) }
    var computing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var hash by remember { mutableStateOf<String?>(null) }
    var readError by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val (name, size) = queryMeta(context.contentResolver, uri)
            fileName = name ?: uri.lastPathSegment
            computing = true
            hash = null
            readError = false
            progress = 0f
            val result: String? = withContext(Dispatchers.IO) {
                try {
                    var lastPercent = -1
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        Sha256.compute(input) { read ->
                            if (size > 0) {
                                val percent = (read * 100 / size).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) { // update the UI only when the percentage changes
                                    lastPercent = percent
                                    progress = percent / 100f
                                }
                            }
                        }
                    }
                } catch (e: IOException) {
                    null
                } catch (e: SecurityException) {
                    null
                }
            }
            hash = result
            readError = result == null
            computing = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.verify_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.verify_desc), style = MaterialTheme.typography.bodyMedium)

        OutlinedTextField(
            value = expected,
            onValueChange = { expected = it.take(300) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.verify_expected)) },
            minLines = 2,
        )

        Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !computing, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.verify_pick))
        }

        fileName?.let { Text(stringResource(R.string.verify_file, it), style = MaterialTheme.typography.bodyMedium) }

        if (computing) {
            Text(stringResource(R.string.verify_computing))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        if (readError) {
            Text(stringResource(R.string.verify_read_error), color = MaterialTheme.colorScheme.error)
        }

        val computed = hash
        if (computed != null) {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.verify_result), style = MaterialTheme.typography.titleSmall)
                    SelectionContainer { Text(computed, style = MaterialTheme.typography.bodyMedium) }
                    OutlinedButton(onClick = { copyToClipboard(context, "SHA-256", computed) }) {
                        Text(stringResource(R.string.btn_copy_sha))
                    }
                    VerifyVerdict(computed, expected)
                }
            }
        }
    }
}

@Composable
private fun VerifyVerdict(computed: String, expectedText: String) {
    when {
        expectedText.isBlank() ->
            Text(stringResource(R.string.verify_enter_expected), style = MaterialTheme.typography.bodyMedium)
        Sha256.extract(expectedText) == null ->
            Text(stringResource(R.string.verify_bad_expected), color = MaterialTheme.colorScheme.error)
        Sha256.matches(computed, expectedText) ->
            Text("✓ " + stringResource(R.string.verify_match), style = MaterialTheme.typography.titleMedium)
        else ->
            Text(
                "✗ " + stringResource(R.string.verify_mismatch),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
    }
}

private fun queryMeta(resolver: ContentResolver, uri: Uri): Pair<String?, Long> {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val s = c.getColumnIndex(OpenableColumns.SIZE)
            val name = if (n >= 0) c.getString(n) else null
            val size = if (s >= 0 && !c.isNull(s)) c.getLong(s) else -1L
            return name to size
        }
    }
    return null to -1L
}
