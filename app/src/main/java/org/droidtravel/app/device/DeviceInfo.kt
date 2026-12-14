// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.device

import org.droidtravel.core.device.BootloaderState
import org.droidtravel.core.device.DeviceQuery
import org.droidtravel.core.device.SystemFlavor

/** What this phone reports about itself. Contains no serial number, IMEI or account data. */
data class DeviceInfo(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val marketName: String?,
    /** `Build.DEVICE` — the main key used to look up ROMs. */
    val codename: String,
    val alternates: List<String>,
    val androidRelease: String,
    val sdkInt: Int,
    val securityPatch: String?,
    val buildDisplay: String,
    val fingerprint: String,
    val soc: String?,
    val hardware: String,
    val flavor: SystemFlavor?,
    val bootloader: BootloaderState,
    val slotSuffix: String?,
    val kernel: String?,
) {
    val displayName: String
        get() = marketName ?: "${brand.replaceFirstChar { it.uppercase() }} $model"

    fun toQuery() = DeviceQuery(codename = codename, model = model, alternates = alternates)

    /** Plain text for bug reports and catalog contributions ("Copy device info"). */
    fun diagnostics(): String = buildString {
        appendLine("Device: $displayName")
        appendLine("Manufacturer: $manufacturer (brand $brand)")
        appendLine("Model: $model")
        appendLine("Codename (Build.DEVICE): $codename")
        if (alternates.isNotEmpty()) appendLine("Other names: ${alternates.joinToString()}")
        appendLine("Android: $androidRelease (API $sdkInt)")
        securityPatch?.let { appendLine("Security patch: $it") }
        flavor?.let { appendLine("System: ${it.name} ${it.version.orEmpty()} [${it.kind}]".trim()) }
        appendLine("Build: $buildDisplay")
        appendLine("Fingerprint: $fingerprint")
        soc?.let { appendLine("SoC: $it") }
        appendLine("Hardware: $hardware")
        appendLine("Bootloader: $bootloader")
        slotSuffix?.let { appendLine("A/B slot: $it") }
        kernel?.let { appendLine("Kernel: $it") }
    }
}
