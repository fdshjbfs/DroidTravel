// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.providers

import org.droidtravel.core.catalog.Codename
import org.droidtravel.core.catalog.LineageIndex
import org.droidtravel.core.catalog.RomProject
import org.droidtravel.core.catalog.RomSource
import org.droidtravel.core.compat.Evidence
import org.droidtravel.core.compat.RomBuild
import org.droidtravel.core.util.HttpFetcher
import java.io.IOException

/** What a project's own data says about one codename. */
sealed interface ProviderAnswer {
    data class Found(
        /** Canonical spelling from the source (e.g. `FP4`, not `fp4`). */
        val codename: String,
        val evidence: Evidence,
        val displayName: String? = null,
        val builds: List<RomBuild> = emptyList(),
        /** Model numbers the project lists for this codename; empty = unknown. */
        val models: List<String> = emptyList(),
        val lastBranch: String? = null,
        val installMethod: String? = null,
        val outdatedBranch: Boolean = false,
        /** True when the live request failed and we answered from the bundled copy. */
        val networkError: Boolean = false,
        /** For static lists: the date (YYYY-MM-DD) the project's list was last checked by a maintainer. */
        val note: String? = null,
    ) : ProviderAnswer

    data object NotFound : ProviderAnswer

    data class Failed(val message: String) : ProviderAnswer
}

interface RomProvider {
    suspend fun lookup(codename: String): ProviderAnswer
}

object ProviderFactory {
    fun create(rom: RomProject, fetcher: HttpFetcher, lineageIndex: LineageIndex?): RomProvider =
        when (val s = rom.source) {
            is RomSource.LineageApi -> LineageApiProvider(s.apiBase, fetcher, lineageIndex)
            is RomSource.StaticList -> StaticListProvider(s)
            is RomSource.HttpProbe -> HttpProbeProvider(s.url, fetcher)
        }
}

/** Fixed list published by the project (e.g. GrapheneOS supports only certain Pixels). Works offline. */
class StaticListProvider(private val source: RomSource.StaticList) : RomProvider {
    override suspend fun lookup(codename: String): ProviderAnswer {
        val d = source.devices.firstOrNull { it.codename.equals(codename, ignoreCase = true) }
            ?: return ProviderAnswer.NotFound
        return ProviderAnswer.Found(
            codename = d.codename,
            evidence = Evidence.PROJECT_DEVICE_LIST,
            displayName = d.name,
            models = d.models,
            note = source.verifiedOn,
        )
    }
}

/**
 * LineageOS updater API. Strongest evidence we can get: the server returns actual builds for the codename.
 * When the request fails, we still answer from the bundled wiki index, but mark it as weak.
 */
class LineageApiProvider(
    apiBase: String,
    private val fetcher: HttpFetcher,
    private val index: LineageIndex?,
) : RomProvider {

    private val base = apiBase.trimEnd('/')

    override suspend fun lookup(codename: String): ProviderAnswer {
        val wiki = index?.find(codename)
        val canonical = wiki?.codename ?: codename
        if (!Codename.isValid(canonical)) return ProviderAnswer.NotFound

        val latest = index?.latestBranch()
        val last = wiki?.lastBranch?.toDoubleOrNull()
        val outdated = latest != null && last != null && last < latest - OUTDATED_GAP

        fun wikiOnly(networkError: Boolean): ProviderAnswer =
            if (wiki == null) {
                ProviderAnswer.NotFound
            } else {
                ProviderAnswer.Found(
                    codename = wiki.codename,
                    evidence = Evidence.WIKI_ENTRY_ONLY,
                    displayName = wiki.name.ifBlank { null },
                    models = wiki.models,
                    lastBranch = wiki.lastBranch,
                    installMethod = wiki.installMethod,
                    outdatedBranch = outdated,
                    networkError = networkError,
                )
            }

        val response = try {
            fetcher.get("$base/devices/${Codename.encode(canonical)}/builds")
        } catch (e: IOException) {
            return if (wiki != null) wikiOnly(networkError = true) else ProviderAnswer.Failed(e.message ?: "network error")
        }

        return when (response.code) {
            200 -> {
                val builds = LineageBuildParser.parse(response.body)
                if (builds.isEmpty()) {
                    wikiOnly(networkError = false)
                } else {
                    ProviderAnswer.Found(
                        codename = wiki?.codename ?: canonical,
                        evidence = Evidence.BUILDS_LISTED,
                        displayName = wiki?.name?.ifBlank { null },
                        builds = builds,
                        models = wiki?.models.orEmpty(),
                        lastBranch = wiki?.lastBranch,
                        installMethod = wiki?.installMethod,
                    )
                }
            }
            404 -> wikiOnly(networkError = false)
            else -> if (wiki != null) wikiOnly(networkError = true) else ProviderAnswer.Failed("HTTP ${response.code}")
        }
    }

    private companion object {
        /** A device whose last branch is more than 2 major releases behind the newest one is flagged as outdated. */
        const val OUTDATED_GAP = 2.0
    }
}

/**
 * For projects with one documentation page per codename (e.g. /e/OS).
 * Page exists = the device is *mentioned*; it does not prove that current builds exist. Hence weak evidence.
 */
class HttpProbeProvider(
    private val urlTemplate: String,
    private val fetcher: HttpFetcher,
) : RomProvider {

    override suspend fun lookup(codename: String): ProviderAnswer {
        if (!Codename.isValid(codename)) return ProviderAnswer.NotFound
        val url = urlTemplate.replace("{codename}", Codename.encode(codename))
        return try {
            var r = fetcher.get(url, headOnly = true)
            // Some servers do not implement HEAD.
            if (r.code == 405 || r.code == 501) r = fetcher.get(url)
            when {
                r.code in 200..299 -> ProviderAnswer.Found(codename, Evidence.DOC_PAGE_ONLY)
                r.code == 404 || r.code == 410 -> ProviderAnswer.NotFound
                else -> ProviderAnswer.Failed("HTTP ${r.code}")
            }
        } catch (e: IOException) {
            ProviderAnswer.Failed(e.message ?: "network error")
        }
    }
}
