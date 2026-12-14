// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.device

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.droidtravel.core.device.BootloaderState
import org.droidtravel.core.device.SkinDetector
import org.droidtravel.core.device.SkinRule
import java.util.concurrent.TimeUnit

/** Reads system properties the way any normal app can: no root, no special permissions. */
object SystemProps {
    private val LINE = Regex("^\\[([^\\]]+)]: \\[(.*)]$")

    /** One `getprop` call returning all properties, parsed into a map. Empty map if it fails. */
    fun readAll(): Map<String, String> = try {
        val process = ProcessBuilder("/system/bin/getprop").redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().use { it.readText() }
        if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroy()
        text.lineSequence()
            .mapNotNull { line -> LINE.matchEntire(line)?.let { it.groupValues[1] to it.groupValues[2] } }
            .toMap()
    } catch (e: Exception) {
        emptyMap()
    }
}

object DeviceScanner {

    suspend fun scan(skinRules: List<SkinRule>): DeviceInfo = withContext(Dispatchers.IO) {
        val props = SystemProps.readAll()
        fun prop(key: String): String? = props[key]?.takeIf { it.isNotBlank() }

        // Other names the phone uses for itself. Weaker evidence than Build.DEVICE, see Origin.ALTERNATE.
        val alternates = listOfNotNull(
            prop("ro.product.vendor.device"),
            prop("ro.product.odm.device"),
            prop("ro.product.system.device"),
            prop("ro.product.name"),
        ).filter { !it.equals(Build.DEVICE, ignoreCase = true) }.distinct()

        DeviceInfo(
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            model = Build.MODEL,
            marketName = prop("ro.product.marketname") ?: prop("ro.config.marketing_name"),
            codename = Build.DEVICE,
            alternates = alternates,
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH.takeIf { it.isNotBlank() },
            buildDisplay = Build.DISPLAY,
            fingerprint = Build.FINGERPRINT,
            soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
                    .filter { it.isNotBlank() && it != Build.UNKNOWN }
                    .joinToString(" ")
                    .ifBlank { null }
            } else {
                null
            },
            hardware = Build.HARDWARE,
            flavor = SkinDetector.detect(props, skinRules),
            bootloader = BootloaderState.from(props),
            slotSuffix = prop("ro.boot.slot_suffix"),
            kernel = System.getProperty("os.version"),
        )
    }
}
