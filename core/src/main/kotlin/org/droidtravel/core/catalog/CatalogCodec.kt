// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.catalog

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import org.droidtravel.core.device.SkinRule

/** Thrown when a catalog file is malformed. The message names the exact place (`roms[1].source.url`). */
class CatalogFormatException(message: String) : IllegalArgumentException(message)

/**
 * Reads the catalog JSON files.
 *
 * Decoding is done by hand on the JSON tree on purpose, and it is strict: an unknown key is an error.
 * A typo in a contributor's pull request (`"insall"` instead of `"install"`) must fail the tests instead of being
 * silently ignored. It also keeps the module free of compiler plugins.
 */
object CatalogCodec {

    fun parseCatalog(text: String): Catalog {
        val o = root(text)
        val catalog = Catalog(
            schemaVersion = o.int("schemaVersion"),
            updated = o.str("updated"),
            roms = o.objList("roms").map(::rom),
        )
        o.done()
        return catalog
    }

    fun parseLineageIndex(text: String): LineageIndex {
        val o = root(text)
        val index = LineageIndex(
            schemaVersion = o.int("schemaVersion"),
            source = o.str("source"),
            generated = o.str("generated"),
            devices = o.objList("devices").map { d ->
                IndexedDevice(
                    codename = d.str("codename"),
                    vendor = d.optStr("vendor").orEmpty(),
                    name = d.optStr("name").orEmpty(),
                    models = d.optStrList("models"),
                    lastBranch = d.optStr("lastBranch"),
                    installMethod = d.optStr("installMethod"),
                    isAB = d.optBool("isAB"),
                ).also { d.done() }
            },
        )
        o.done()
        return index
    }

    fun parseSkinRules(text: String): List<SkinRule> {
        val o = root(text)
        o.int("schemaVersion")
        val rules = o.objList("rules").map { r ->
            SkinRule(
                id = r.str("id"),
                name = r.str("name"),
                kind = r.str("kind").also { if (it != "oem_skin" && it != "custom_rom") r.fail("kind must be oem_skin or custom_rom") },
                detectProp = r.str("detectProp"),
                versionProp = r.optStr("versionProp"),
                versionFormat = r.optStr("versionFormat"),
            ).also { r.done() }
        }
        o.done()
        return rules
    }

    // ---- catalog pieces ----

    private fun rom(o: Obj): RomProject {
        val rom = RomProject(
            id = o.str("id"),
            name = o.str("name"),
            homepage = o.str("homepage"),
            license = o.optStr("license"),
            description = o.optStrMap("description"),
            source = source(o.obj("source")),
            links = o.optObj("links")?.let { l ->
                RomLinks(l.optStr("device"), l.optStr("install"), l.optStr("downloads")).also { l.done() }
            } ?: RomLinks(),
            requirements = o.optStrList("requirements"),
        )
        o.done()
        return rom
    }

    private fun source(o: Obj): RomSource {
        val s = when (val type = o.str("type")) {
            "lineage_api" -> RomSource.LineageApi(apiBase = o.str("apiBase"))
            "http_probe" -> RomSource.HttpProbe(url = o.str("url"))
            "static_list" -> RomSource.StaticList(
                verifiedOn = o.str("verifiedOn"),
                verifiedFrom = o.str("verifiedFrom"),
                devices = o.objList("devices").map { d ->
                    StaticDevice(d.str("codename"), d.str("name"), d.optStrList("models")).also { d.done() }
                },
            )
            else -> o.fail("unknown source type '$type' (expected lineage_api, static_list or http_probe)")
        }
        o.done()
        return s
    }

    private fun root(text: String): Obj {
        val element = try {
            Json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            throw CatalogFormatException("invalid JSON: ${e.message}")
        } catch (e: IllegalArgumentException) {
            throw CatalogFormatException("invalid JSON: ${e.message}")
        }
        return Obj(element as? JsonObject ?: throw CatalogFormatException("top level must be an object"), "$")
    }

    /** A JSON object that remembers which keys were read, so [done] can reject leftovers. */
    private class Obj(private val o: JsonObject, private val path: String) {
        private val used = mutableSetOf<String>()

        fun fail(msg: String): Nothing = throw CatalogFormatException("$path: $msg")

        private fun raw(key: String): JsonElement? {
            used += key
            return o[key]?.takeIf { it !is JsonNull }
        }

        fun optStr(key: String): String? {
            val e = raw(key) ?: return null
            val p = e as? JsonPrimitive
            if (p == null || !p.isString) fail("'$key' must be a string")
            return p.content
        }

        fun str(key: String): String = optStr(key) ?: fail("missing '$key'")

        fun int(key: String): Int {
            val p = raw(key) as? JsonPrimitive ?: fail("missing '$key'")
            return if (p.isString) fail("'$key' must be a number") else p.intOrNull ?: fail("'$key' must be an integer")
        }

        fun optBool(key: String): Boolean? {
            val p = raw(key) as? JsonPrimitive ?: return null
            return if (p.isString) fail("'$key' must be true or false") else p.booleanOrNull ?: fail("'$key' must be true or false")
        }

        fun obj(key: String): Obj = optObj(key) ?: fail("missing '$key'")

        fun optObj(key: String): Obj? {
            val e = raw(key) ?: return null
            return Obj(e as? JsonObject ?: fail("'$key' must be an object"), "$path.$key")
        }

        fun objList(key: String): List<Obj> {
            val a = raw(key) as? JsonArray ?: fail("'$key' must be an array")
            return a.mapIndexed { i, e -> Obj(e as? JsonObject ?: fail("'$key[$i]' must be an object"), "$path.$key[$i]") }
        }

        fun optStrList(key: String): List<String> {
            val e = raw(key) ?: return emptyList()
            val a = e as? JsonArray ?: fail("'$key' must be an array of strings")
            return a.map { x ->
                val p = x as? JsonPrimitive
                if (p == null || !p.isString) fail("'$key' must contain only strings")
                p.content
            }
        }

        fun optStrMap(key: String): Map<String, String> {
            val e = raw(key) ?: return emptyMap()
            val m = e as? JsonObject ?: fail("'$key' must be an object of strings")
            return m.mapValues { (k, v) ->
                val p = v as? JsonPrimitive
                if (p == null || !p.isString) fail("'$key.$k' must be a string")
                p.content
            }
        }

        fun done() {
            val extra = o.keys - used
            if (extra.isNotEmpty()) fail("unknown key(s): ${extra.sorted().joinToString()}")
        }
    }
}

/** Checks a catalog the way a reviewer would. Returns human-readable problems; empty list = OK. */
object CatalogValidator {
    val ALLOWED_REQUIREMENTS = setOf("unlocked_bootloader", "backup_data", "computer_with_usb", "stock_firmware_first")

    private val ID = Regex("^[a-z0-9_]+$")
    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun validate(catalog: Catalog, index: LineageIndex? = null): List<String> {
        val errors = mutableListOf<String>()
        if (catalog.schemaVersion != 1) errors += "schemaVersion must be 1"
        if (!DATE.matches(catalog.updated)) errors += "updated must be YYYY-MM-DD"
        if (catalog.roms.isEmpty()) errors += "roms must not be empty"

        val ids = mutableSetOf<String>()
        for (rom in catalog.roms) {
            val p = "rom '${rom.id}'"
            if (!ID.matches(rom.id)) errors += "$p: id must match [a-z0-9_]+"
            if (!ids.add(rom.id)) errors += "$p: duplicate id"
            if (rom.name.isBlank()) errors += "$p: name is blank"
            if (!rom.homepage.startsWith("https://")) errors += "$p: homepage must be https"
            if (rom.description["en"].isNullOrBlank()) errors += "$p: description.en is required"
            for (r in rom.requirements) if (r !in ALLOWED_REQUIREMENTS) errors += "$p: unknown requirement '$r'"

            listOf("device" to rom.links.device, "install" to rom.links.install, "downloads" to rom.links.downloads)
                .forEach { (k, v) -> if (v != null && !v.startsWith("https://")) errors += "$p: links.$k must be https" }

            when (val s = rom.source) {
                is RomSource.LineageApi ->
                    if (!s.apiBase.startsWith("https://")) errors += "$p: apiBase must be https"
                is RomSource.HttpProbe -> {
                    if (!s.url.startsWith("https://")) errors += "$p: probe url must be https"
                    if ("{codename}" !in s.url) errors += "$p: probe url must contain {codename}"
                }
                is RomSource.StaticList -> {
                    if (!DATE.matches(s.verifiedOn)) errors += "$p: verifiedOn must be YYYY-MM-DD"
                    if (!s.verifiedFrom.startsWith("https://")) errors += "$p: verifiedFrom must be an https URL of the official list"
                    if (s.devices.isEmpty()) errors += "$p: devices must not be empty"
                    val seen = mutableSetOf<String>()
                    for (d in s.devices) {
                        if (!Codename.isValid(d.codename)) errors += "$p: invalid codename '${d.codename}'"
                        if (!seen.add(d.codename.lowercase())) errors += "$p: duplicate codename '${d.codename}'"
                        if (d.name.isBlank()) errors += "$p: device '${d.codename}' has no name"
                    }
                }
            }
        }

        if (index != null) {
            val seen = mutableSetOf<String>()
            for (d in index.devices) {
                if (!Codename.isValid(d.codename)) errors += "index: invalid codename '${d.codename}'"
                if (!seen.add(d.codename.lowercase())) errors += "index: duplicate codename '${d.codename}'"
            }
        }
        return errors
    }
}
