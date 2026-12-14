// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core

import org.droidtravel.core.catalog.CatalogCodec
import org.droidtravel.core.catalog.CatalogValidator
import org.droidtravel.core.catalog.Codename
import org.droidtravel.core.catalog.RomSource
import org.junit.Test

class CatalogTest {

    @Test
    fun `bundled catalog passes validation`() {
        val errors = CatalogValidator.validate(RealCatalog.catalog, RealCatalog.index)
        assertTrue(errors.isEmpty(), "Catalog problems:\n" + errors.joinToString("\n"))
    }

    @Test
    fun `bundled catalog contains the first three projects`() {
        val ids = RealCatalog.catalog.roms.map { it.id }
        assertEquals(listOf("lineageos", "grapheneos", "eos"), ids)
    }

    @Test
    fun `index has real devices with model numbers`() {
        val shiba = RealCatalog.index.find("shiba")
        assertEquals("Pixel 8", shiba?.name)
        val s10 = RealCatalog.index.find("beyond1lte")
        assertTrue(s10!!.models.contains("SM-G973F"))
    }

    @Test
    fun `skin rules file parses`() {
        val rules = CatalogCodec.parseSkinRules(RealCatalog.skinsText)
        assertTrue(rules.isNotEmpty())
        assertEquals(rules.map { it.id }.toSet().size, rules.size, "duplicate skin rule ids")
        // HyperOS devices also carry MIUI properties, so HyperOS must be checked first.
        assertTrue(rules.indexOfFirst { it.id == "hyperos" } < rules.indexOfFirst { it.id == "miui" })
    }

    @Test
    fun `validator catches broken entries`() {
        val bad = CatalogCodec.parseCatalog(
            """
            {"schemaVersion":1,"updated":"2026-12-13","roms":[
              {"id":"Bad Id","name":"X","homepage":"http://insecure.example","description":{},
               "source":{"type":"http_probe","url":"https://example.org/no-placeholder"},
               "requirements":["fly_to_moon"]}
            ]}
            """.trimIndent(),
        )
        val errors = CatalogValidator.validate(bad)
        assertTrue(errors.any { "id must match" in it })
        assertTrue(errors.any { "homepage must be https" in it })
        assertTrue(errors.any { "description.en" in it })
        assertTrue(errors.any { "{codename}" in it })
        assertTrue(errors.any { "fly_to_moon" in it })
    }

    @Test
    fun `unknown json keys are rejected so typos do not slip through`() {
        val ex = runCatching {
            CatalogCodec.parseCatalog("""{"schemaVersion":1,"updated":"2026-12-13","roms":[],"surprise":1}""")
        }
        assertTrue(ex.isFailure)
    }

    @Test
    fun `codename validation blocks url tricks`() {
        assertTrue(Codename.isValid("shiba"))
        assertTrue(Codename.isValid("FP4"))
        assertTrue(Codename.isValid("a6020"))
        listOf("", "../etc", "a/b", "a b", "x?y=1", "x#y", "-lead", "a".repeat(65)).forEach {
            assertTrue(!Codename.isValid(it), "should reject '$it'")
        }
    }

    @Test
    fun `static list verification date and source are present`() {
        val graphene = RealCatalog.catalog.roms.first { it.id == "grapheneos" }.source as RomSource.StaticList
        assertEquals("2026-12-12", graphene.verifiedOn)
        assertTrue(graphene.devices.any { it.codename == "shiba" })
    }

    @Test
    fun `link templates fill and encode the codename`() {
        val lineage = RealCatalog.catalog.roms.first { it.id == "lineageos" }
        val links = lineage.links.resolve("shiba")
        assertEquals("https://wiki.lineageos.org/devices/shiba/install/", links.install)
        assertEquals("https://download.lineageos.org/devices/shiba/builds", links.downloads)
    }
}
