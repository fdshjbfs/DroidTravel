// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core

import org.droidtravel.core.device.BootloaderState
import org.droidtravel.core.device.FlavorKind
import org.droidtravel.core.device.SkinDetector
import org.droidtravel.core.catalog.CatalogCodec
import org.droidtravel.core.providers.LineageBuildParser
import org.droidtravel.core.util.Sha256
import java.io.ByteArrayInputStream
import org.junit.Test

class ParsersTest {

    // ---- build parser (shape is an assumption based on the docs; see LineageBuildParser KDoc) ----

    @Test
    fun `parser reads files array and picks the zip`() {
        val body = """
            [{"version":"22.2","build_type":"nightly","date":"2026-11-02","datetime":"2026-11-02T03:00:00Z",
              "files":[{"filename":"boot.img","size":1,"sha256":"00"},
                       {"filename":"lineage-22.2-x.zip","size":999,
                        "sha256":"BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"}]}]
        """.trimIndent()
        val b = LineageBuildParser.parse(body).single()
        assertEquals("lineage-22.2-x.zip", b.fileName)
        assertEquals("nightly", b.type)
        assertEquals("2026-11-02", b.date)
        assertEquals(999L, b.sizeBytes)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", b.sha256)
    }

    @Test
    fun `parser accepts wrapped object and flat builds`() {
        val body = """{"builds":[{"version":"21.0","filename":"a.zip","sha256":"not-a-hash","datetime":1700000000}]}"""
        val b = LineageBuildParser.parse(body).single()
        assertEquals("a.zip", b.fileName)
        assertNull(b.sha256, "a malformed checksum must be dropped, not displayed")
        assertEquals("2023-11-14", b.date)
    }

    @Test
    fun `parser survives garbage`() {
        listOf("", "not json", "{}", "[]", "[1,2,3]", """{"builds":"x"}""", """[{"version":"1"}]""").forEach {
            assertTrue(LineageBuildParser.parse(it).isEmpty(), "input: $it")
        }
    }

    @Test
    fun `parser keeps newest five builds first`() {
        val items = (1..8).joinToString(",") { """{"version":"v$it","filename":"f$it.zip","date":"2026-01-0$it"}""" }
        val builds = LineageBuildParser.parse("[$items]")
        assertEquals(5, builds.size)
        assertEquals("f8.zip", builds.first().fileName)
    }

    // ---- sha256 ----

    @Test
    fun `sha256 of abc matches the standard test vector`() {
        val h = Sha256.compute(ByteArrayInputStream("abc".toByteArray()))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", h)
    }

    @Test
    fun `sha256 reports progress`() {
        var last = 0L
        Sha256.compute(ByteArrayInputStream(ByteArray(200_000))) { last = it }
        assertEquals(200_000L, last)
    }

    @Test
    fun `expected hash can be pasted bare or as a sha256sum line`() {
        val h = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(h, Sha256.extract("  $h  \n"))
        assertEquals(h, Sha256.extract("${h.uppercase()}  lineage-22.2.zip"))
        assertNull(Sha256.extract("ba7816bf"))
        assertNull(Sha256.extract(h + "0")) // 65 hex chars is not a SHA-256
        assertTrue(Sha256.matches(h, "$h  file.zip"))
        assertTrue(!Sha256.matches(h, "0".repeat(64)))
        assertTrue(!Sha256.matches(h, "garbage"))
    }

    // ---- bootloader + skin ----

    @Test
    fun `bootloader state from verified boot properties`() {
        assertEquals(BootloaderState.LOCKED, BootloaderState.from(mapOf("ro.boot.verifiedbootstate" to "green")))
        assertEquals(BootloaderState.LOCKED_CUSTOM_KEY, BootloaderState.from(mapOf("ro.boot.verifiedbootstate" to "yellow")))
        assertEquals(BootloaderState.UNLOCKED, BootloaderState.from(mapOf("ro.boot.verifiedbootstate" to "orange")))
        assertEquals(BootloaderState.UNLOCKED, BootloaderState.from(mapOf("ro.boot.flash.locked" to "0")))
        assertEquals(BootloaderState.LOCKED, BootloaderState.from(mapOf("ro.boot.flash.locked" to "1")))
        assertEquals(BootloaderState.UNKNOWN, BootloaderState.from(emptyMap()))
    }

    @Test
    fun `skin detection formats Samsung One UI and prefers HyperOS over MIUI`() {
        val rules = CatalogCodec.parseSkinRules(RealCatalog.skinsText)

        val samsung = SkinDetector.detect(mapOf("ro.build.version.oneui" to "60101"), rules)!!
        assertEquals("Samsung One UI", samsung.name)
        assertEquals("6.1.1", samsung.version)
        assertEquals(FlavorKind.OEM_SKIN, samsung.kind)

        val xiaomi = SkinDetector.detect(
            mapOf("ro.mi.os.version.name" to "OS2.0", "ro.miui.ui.version.name" to "V150"), rules,
        )!!
        assertEquals("hyperos", xiaomi.id)

        val lineage = SkinDetector.detect(mapOf("ro.lineage.version" to "22.2-20261101-NIGHTLY-shiba"), rules)!!
        assertEquals(FlavorKind.CUSTOM_ROM, lineage.kind)

        assertNull(SkinDetector.detect(mapOf("ro.product.model" to "Pixel 8"), rules))
    }
}
