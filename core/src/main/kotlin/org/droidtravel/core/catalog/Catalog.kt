// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.catalog

import java.net.URLEncoder

/** Root of `catalog/roms.json` — the list of ROM projects DroidTravel knows about. */
data class Catalog(
    val schemaVersion: Int,
    val updated: String,
    val roms: List<RomProject>,
)

data class RomProject(
    val id: String,
    val name: String,
    val homepage: String,
    val license: String? = null,
    /** Language code -> text. `en` is required, others optional. */
    val description: Map<String, String> = emptyMap(),
    val source: RomSource,
    val links: RomLinks = RomLinks(),
    /** Keys from [CatalogValidator.ALLOWED_REQUIREMENTS]; the UI translates them. */
    val requirements: List<String> = emptyList(),
) {
    fun descriptionFor(lang: String): String = description[lang] ?: description["en"].orEmpty()
}

/**
 * How DroidTravel asks a project "do you support this device?".
 * Adding a new project usually means picking one of these three and writing a JSON entry — no code.
 */
sealed interface RomSource {

    /** LineageOS-style updater API: `{apiBase}/devices/{codename}/builds` returns real builds. */
    data class LineageApi(val apiBase: String) : RomSource

    /** The project publishes a fixed list of devices. We keep a copy and record when it was verified. */
    data class StaticList(
        val verifiedOn: String,
        val verifiedFrom: String,
        val devices: List<StaticDevice>,
    ) : RomSource

    /** The project has one documentation page per codename; we only check that the page exists (weak evidence). */
    data class HttpProbe(val url: String) : RomSource
}

data class StaticDevice(
    val codename: String,
    val name: String,
    val models: List<String> = emptyList(),
)

/** URL templates. `{codename}` is replaced with the (URL-encoded) device codename. */
data class RomLinks(
    val device: String? = null,
    val install: String? = null,
    val downloads: String? = null,
) {
    fun resolve(codename: String): ResolvedLinks = ResolvedLinks(
        device = device?.let { fill(it, codename) },
        install = install?.let { fill(it, codename) },
        downloads = downloads?.let { fill(it, codename) },
    )

    private fun fill(template: String, codename: String) =
        template.replace("{codename}", Codename.encode(codename))
}

data class ResolvedLinks(
    val device: String?,
    val install: String?,
    val downloads: String?,
)

object Codename {
    // Only characters that are safe in a URL path segment. Everything user-typed goes through this
    // before it is ever put into a URL.
    private val VALID = Regex("^[A-Za-z0-9][A-Za-z0-9._+-]{0,63}$")

    fun isValid(s: String): Boolean = VALID.matches(s)

    fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
}
