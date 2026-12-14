// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.providers

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import org.droidtravel.core.compat.RomBuild
import java.time.Instant

/**
 * Reads the updater API response of a LineageOS-style server.
 *
 * The documented shape (liblineage `updater.v2.Build`) is: `date`, `datetime`, `files[]`, `build_type`,
 * `version`, `os_patch_level`. Field names inside `files[]` are not documented in one place, so this parser
 * is intentionally forgiving: it accepts an array or `{ "builds": [...] }`, several key spellings, and flat
 * builds without `files`. Anything it cannot read is skipped rather than guessed.
 *
 * TODO(contributors): confirm against a live response and tighten — see CONTRIBUTING.md "Verify the API shape".
 */
object LineageBuildParser {
    private const val MAX_BUILDS = 5
    private val HEX64 = Regex("^[0-9a-fA-F]{64}$")
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<RomBuild> {
        val root = try {
            json.parseToJsonElement(body)
        } catch (e: SerializationException) {
            return emptyList()
        } catch (e: IllegalArgumentException) {
            return emptyList()
        }
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["builds"] ?: root["data"]) as? JsonArray ?: return emptyList()
            else -> return emptyList()
        }
        return array.mapNotNull { (it as? JsonObject)?.let(::parseBuild) }
            .sortedByDescending { it.date.orEmpty() }
            .take(MAX_BUILDS)
    }

    private fun parseBuild(o: JsonObject): RomBuild? {
        val files = (o["files"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        val file = files.firstOrNull { (it.str("filename") ?: it.str("name")).orEmpty().endsWith(".zip") }
            ?: files.firstOrNull()
            ?: o
        val fileName = file.str("filename") ?: file.str("name") ?: file.str("filepath")?.substringAfterLast('/')
            ?: return null
        return RomBuild(
            version = o.str("version").orEmpty(),
            type = o.str("type") ?: o.str("build_type"),
            date = dateOf(o["datetime"] ?: o["date"]),
            fileName = fileName,
            sizeBytes = (file["size"] as? JsonPrimitive)?.longOrNull,
            sha256 = file.str("sha256")?.takeIf { HEX64.matches(it) }?.lowercase(),
        )
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    /** `datetime` may be Unix seconds or an ISO string; we show only the date part (`YYYY-MM-DD`). */
    private fun dateOf(e: JsonElement?): String? {
        val p = e as? JsonPrimitive ?: return null
        val s = p.contentOrNull ?: return null
        val seconds = s.toLongOrNull()
        return if (seconds != null) {
            Instant.ofEpochSecond(seconds).toString().substring(0, 10)
        } else {
            s.take(10)
        }
    }
}
