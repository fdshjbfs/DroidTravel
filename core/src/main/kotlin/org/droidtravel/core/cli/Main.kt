// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.cli

import kotlinx.coroutines.runBlocking
import org.droidtravel.core.catalog.CatalogCodec
import org.droidtravel.core.catalog.Codename
import org.droidtravel.core.catalog.DeviceDirectory
import org.droidtravel.core.compat.CompatibilityChecker
import org.droidtravel.core.device.DeviceQuery
import org.droidtravel.core.util.JavaHttpFetcher
import org.droidtravel.core.util.NoNetworkFetcher
import java.io.File
import kotlin.system.exitProcess

/**
 * Check a phone from the command line — handy for catalog contributors and for debugging providers.
 *
 *   ./gradlew :core:run --args="shiba"
 *   ./gradlew :core:run --args="SM-G973F"
 *   ./gradlew :core:run --args="--offline beyond1lte"
 */
fun main(args: Array<String>) = runBlocking {
    val offline = "--offline" in args
    val target = args.firstOrNull { !it.startsWith("--") }
    if (target == null) {
        System.err.println("usage: run --args=\"[--offline] <codename | model number>\"")
        exitProcess(2)
    }

    val dir = File(System.getProperty("catalog.dir") ?: "catalog")
    val catalog = CatalogCodec.parseCatalog(File(dir, "roms.json").readText())
    val index = CatalogCodec.parseLineageIndex(File(dir, "lineage_devices.json").readText())
    val directory = DeviceDirectory.build(index, catalog)

    // A model number resolves to a codename through the directory; otherwise treat the input as a codename.
    val byModel = directory.byModel(target)
    val query = if (byModel.isNotEmpty()) {
        DeviceQuery(codename = "", model = target)
    } else if (Codename.isValid(target)) {
        DeviceQuery(codename = target)
    } else {
        System.err.println("'$target' is neither a valid codename nor a known model number")
        exitProcess(2)
    }

    val fetcher = if (offline) NoNetworkFetcher else JavaHttpFetcher("DroidTravel-CLI/0.1")
    val checker = CompatibilityChecker.create(catalog.roms, fetcher, index, directory)

    println("Query: codename='${query.codename}' model='${query.model}'${if (offline) " (offline)" else ""}")
    for (r in checker.check(query)) {
        println()
        println("${r.rom.name}: ${r.verdict}")
        if (r.codename != null) println("  matched codename : ${r.codename}${r.deviceName?.let { " ($it)" } ?: ""} via ${r.origin}")
        if (r.evidence != null) println("  evidence         : ${r.evidence}")
        println("  reasons          : ${r.reasons.joinToString()}")
        r.note?.let { println("  list verified on : $it") }
        r.links?.install?.let { println("  install guide    : $it") }
        for (b in r.builds) println("  build            : ${b.version} ${b.type.orEmpty()} ${b.date.orEmpty()} ${b.fileName} sha256=${b.sha256 ?: "?"}")
    }
}
