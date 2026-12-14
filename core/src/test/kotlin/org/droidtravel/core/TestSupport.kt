// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core

import org.droidtravel.core.catalog.Catalog
import org.droidtravel.core.catalog.CatalogCodec
import org.droidtravel.core.catalog.DeviceDirectory
import org.droidtravel.core.catalog.LineageIndex
import org.droidtravel.core.util.HttpFetcher
import org.droidtravel.core.util.HttpResponse
import java.io.File
import java.io.IOException

/** The real catalog files from the repository: tests double as a CI check for contributors' pull requests. */
object RealCatalog {
    private val dir = File(System.getProperty("catalog.dir") ?: error("catalog.dir system property is not set"))
    val catalog: Catalog by lazy { CatalogCodec.parseCatalog(File(dir, "roms.json").readText()) }
    val index: LineageIndex by lazy { CatalogCodec.parseLineageIndex(File(dir, "lineage_devices.json").readText()) }
    val directory: DeviceDirectory by lazy { DeviceDirectory.build(index, catalog) }
    val skinsText: String by lazy { File(dir, "skins.json").readText() }
}

/** Scripted network: URL -> response (or failure). Unknown URLs answer 404. Records every request. */
class FakeFetcher(
    private val responses: Map<String, HttpResponse> = emptyMap(),
    private val failAll: Boolean = false,
) : HttpFetcher {
    val requests = mutableListOf<String>()

    override suspend fun get(url: String, headOnly: Boolean): HttpResponse {
        requests += url
        if (failAll) throw IOException("simulated network failure")
        return responses[url] ?: HttpResponse(404, "")
    }
}
