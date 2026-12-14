// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.droidtravel.app.R
import org.droidtravel.core.compat.Reason
import org.droidtravel.core.compat.Verdict

@StringRes
fun Verdict.label(): Int = when (this) {
    Verdict.COMPATIBLE -> R.string.verdict_compatible
    Verdict.PROBABLE -> R.string.verdict_probable
    Verdict.UNVERIFIED -> R.string.verdict_unverified
    Verdict.NOT_SUPPORTED -> R.string.verdict_not_supported
    Verdict.ERROR -> R.string.verdict_error
}

@StringRes
fun Reason.text(): Int = when (this) {
    Reason.CODENAME_MATCH -> R.string.reason_codename_match
    Reason.MATCHED_ALTERNATE_NAME -> R.string.reason_alternate
    Reason.MATCHED_BY_MODEL -> R.string.reason_by_model
    Reason.MODEL_LISTED -> R.string.reason_model_listed
    Reason.MODEL_NOT_LISTED -> R.string.reason_model_not_listed
    Reason.BUILDS_AVAILABLE -> R.string.reason_builds
    Reason.IN_PROJECT_LIST -> R.string.reason_in_list
    Reason.WIKI_ENTRY_ONLY -> R.string.reason_wiki_only
    Reason.DOC_PAGE_ONLY -> R.string.reason_doc_page
    Reason.NO_CURRENT_BUILDS -> R.string.reason_no_builds
    Reason.OUTDATED_BRANCH -> R.string.reason_outdated
    Reason.NETWORK_ERROR -> R.string.reason_network
    Reason.NOT_FOUND -> R.string.reason_not_found
}

/** Maps the catalog's requirement keys to text. Unknown keys are skipped (the validator rejects them in CI). */
@StringRes
fun requirementText(key: String): Int? = when (key) {
    "unlocked_bootloader" -> R.string.req_unlocked_bootloader
    "backup_data" -> R.string.req_backup_data
    "computer_with_usb" -> R.string.req_computer_with_usb
    "stock_firmware_first" -> R.string.req_stock_firmware_first
    else -> null
}

/** Reasons that mean "be careful" get a warning mark so they are not missed in a long list. */
fun Reason.isWarning(): Boolean = when (this) {
    Reason.MATCHED_ALTERNATE_NAME, Reason.MATCHED_BY_MODEL, Reason.MODEL_NOT_LISTED, Reason.WIKI_ENTRY_ONLY,
    Reason.DOC_PAGE_ONLY, Reason.NO_CURRENT_BUILDS, Reason.OUTDATED_BRANCH, Reason.NETWORK_ERROR,
    Reason.NOT_FOUND -> true
    Reason.CODENAME_MATCH, Reason.MODEL_LISTED, Reason.BUILDS_AVAILABLE, Reason.IN_PROJECT_LIST -> false
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}

/** A colored pill with text — the verdict is never conveyed by color alone. */
@Composable
fun VerdictBadge(verdict: Verdict, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (verdict) {
        Verdict.COMPATIBLE -> scheme.primaryContainer to scheme.onPrimaryContainer
        Verdict.PROBABLE -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        Verdict.UNVERIFIED -> scheme.secondaryContainer to scheme.onSecondaryContainer
        Verdict.NOT_SUPPORTED -> scheme.errorContainer to scheme.onErrorContainer
        Verdict.ERROR -> scheme.surfaceVariant to scheme.onSurfaceVariant
    }
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = container, contentColor = content) {
        Text(
            text = stringResource(verdict.label()),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun LabeledValue(label: String, value: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp).weight(0.4f),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
    }
}
