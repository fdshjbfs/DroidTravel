// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.data

import android.content.Context
import org.droidtravel.core.catalog.Catalog
import org.droidtravel.core.catalog.CatalogCodec
import org.droidtravel.core.catalog.DeviceDirectory
import org.droidtravel.core.catalog.LineageIndex
import org.droidtravel.core.device.SkinRule

/** Everything bundled in the APK's assets (the repo's /catalog folder), parsed once. */
class AppData(
    val catalog: Catalog,
    val index: LineageIndex,
    val skinRules: List<SkinRule>,
    val directory: DeviceDirectory,
) {
    companion object {
        fun load(context: Context): AppData {
            fun read(name: String) = context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val catalog = CatalogCodec.parseCatalog(read("roms.json"))
            val index = CatalogCodec.parseLineageIndex(read("lineage_devices.json"))
            val skins = CatalogCodec.parseSkinRules(read("skins.json"))
            return AppData(catalog, index, skins, DeviceDirectory.build(index, catalog))
        }
    }
}
