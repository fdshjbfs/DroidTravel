// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.device

/**
 * What we know about a phone when asking "which ROMs fit it?".
 * [codename] is the main key (Android's `Build.DEVICE`). [alternates] are other names the phone reports
 * and are treated as weaker evidence. [model] (`Build.MODEL`) lets us cross-check the variant.
 */
data class DeviceQuery(
    val codename: String,
    val model: String = "",
    val alternates: List<String> = emptyList(),
)

enum class BootloaderState { LOCKED, LOCKED_CUSTOM_KEY, UNLOCKED, UNKNOWN;

    companion object {
        /**
         * Uses only properties an ordinary app can read (no root).
         * `ro.boot.verifiedbootstate`: green = locked + stock keys, yellow = locked + custom key,
         * orange = unlocked. `ro.boot.flash.locked`: 1 = locked, 0 = unlocked.
         */
        fun from(props: Map<String, String>): BootloaderState {
            when (props["ro.boot.verifiedbootstate"]?.lowercase()) {
                "green" -> return LOCKED
                "yellow" -> return LOCKED_CUSTOM_KEY
                "orange" -> return UNLOCKED
            }
            return when (props["ro.boot.flash.locked"]) {
                "1" -> LOCKED
                "0" -> UNLOCKED
                else -> UNKNOWN
            }
        }
    }
}

enum class FlavorKind { OEM_SKIN, CUSTOM_ROM }

/** "Samsung One UI 6.1.1", "LineageOS 22.2-..." — what the phone is running on top of Android. */
data class SystemFlavor(val id: String, val name: String, val version: String?, val kind: FlavorKind)

/** One detection rule from `catalog/skins.json`. */
data class SkinRule(
    val id: String,
    val name: String,
    /** `oem_skin` or `custom_rom`. */
    val kind: String,
    /** System property whose presence (non-blank) means "this system is running". */
    val detectProp: String,
    /** Property to read the version from; defaults to [detectProp]. */
    val versionProp: String? = null,
    /** `null` = show as is; `int_major_minor_patch` = 60101 -> 6.1.1 (Samsung One UI). */
    val versionFormat: String? = null,
)

object SkinDetector {
    /** The first matching rule wins, so order in `skins.json` matters (HyperOS before MIUI). */
    fun detect(props: Map<String, String>, rules: List<SkinRule>): SystemFlavor? {
        for (r in rules) {
            val marker = props[r.detectProp]
            if (marker.isNullOrBlank()) continue
            val raw = props[r.versionProp ?: r.detectProp]?.takeIf { it.isNotBlank() }
            val kind = if (r.kind == "custom_rom") FlavorKind.CUSTOM_ROM else FlavorKind.OEM_SKIN
            return SystemFlavor(r.id, r.name, formatVersion(raw, r.versionFormat), kind)
        }
        return null
    }

    internal fun formatVersion(raw: String?, format: String?): String? {
        if (raw == null) return null
        if (format == "int_major_minor_patch") {
            val n = raw.toIntOrNull() ?: return raw
            return "${n / 10000}.${n % 10000 / 100}.${n % 100}"
        }
        return raw
    }
}
