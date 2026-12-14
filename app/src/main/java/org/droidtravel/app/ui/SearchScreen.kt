// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.droidtravel.app.R
import org.droidtravel.core.catalog.Codename
import org.droidtravel.core.catalog.DeviceDirectory
import org.droidtravel.core.catalog.DirectoryEntry

/** Look up firmware for phones other than the one in your hand: by name, codename or model number. */
@Composable
fun SearchScreen(
    directory: DeviceDirectory?,
    onPick: (DirectoryEntry) -> Unit,
    onPickCodename: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query, directory) { directory?.search(query).orEmpty() }
    val typed = query.trim()
    // Offer to try a codename that is not in our directory (the project's server may still know it).
    val offerRaw = Codename.isValid(typed) && typed.length >= 2 && results.none { it.codename.equals(typed, ignoreCase = true) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            stringResource(R.string.search_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(64) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.search_hint)) },
            supportingText = { Text(stringResource(R.string.search_help)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (offerRaw) {
                item(key = "raw") {
                    Text(
                        text = stringResource(R.string.search_use_codename, typed),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().clickable { onPickCodename(typed) }.padding(vertical = 14.dp),
                    )
                    HorizontalDivider()
                }
            }
            items(results, key = { it.codename }) { entry ->
                Column(
                    Modifier.fillMaxWidth().clickable { onPick(entry) }.padding(vertical = 12.dp),
                ) {
                    Text(
                        text = listOf(entry.vendor, entry.name).filter { it.isNotBlank() }.joinToString(" ").ifBlank { entry.codename },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = buildString {
                            append(entry.codename)
                            if (entry.models.isNotEmpty()) append(" · ").append(entry.models.take(3).joinToString(", "))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
            }
            if (typed.length >= 2 && results.isEmpty() && !offerRaw) {
                item(key = "none") {
                    Text(
                        stringResource(R.string.search_none),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
    }
}
