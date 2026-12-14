// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core

import kotlinx.coroutines.runBlocking
import org.droidtravel.core.catalog.DeviceDirectory
import org.droidtravel.core.compat.CompatibilityChecker
import org.droidtravel.core.compat.Evidence
import org.droidtravel.core.compat.ModelCheck
import org.droidtravel.core.compat.Origin
import org.droidtravel.core.compat.Reason
import org.droidtravel.core.compat.RomCheck
import org.droidtravel.core.compat.Verdict
import org.droidtravel.core.device.DeviceQuery
import org.droidtravel.core.util.HttpResponse
import org.junit.Test

class CompatibilityCheckerTest {

    private val api = "https://download.lineageos.org/api/v2/devices"

    private val buildsJson = """
        [{"version":"23.2","type":"nightly","datetime":1781000000,
          "files":[{"filename":"lineage-23.2-shiba.zip","size":1234567,
                    "sha256":"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"}]}]
    """.trimIndent()

    private fun run(fetcher: FakeFetcher, query: DeviceQuery): Map<String, RomCheck> = runBlocking {
        val checker = CompatibilityChecker.create(
            RealCatalog.catalog.roms, fetcher, RealCatalog.index, RealCatalog.directory,
        )
        checker.check(query).associateBy { it.rom.id }
    }

    private fun okEverywhere(codename: String, builds: String = buildsJson) = FakeFetcher(
        mapOf(
            "$api/$codename/builds" to HttpResponse(200, builds),
            "https://doc.e.foundation/devices/$codename/" to HttpResponse(200, ""),
        ),
    )

    @Test
    fun `Pixel 8 exact codename is COMPATIBLE with LineageOS and GrapheneOS, only UNVERIFIED for e-OS doc page`() {
        val r = run(okEverywhere("shiba"), DeviceQuery(codename = "shiba", model = "Pixel 8"))

        val lineage = r.getValue("lineageos")
        assertEquals(Verdict.COMPATIBLE, lineage.verdict)
        assertEquals(Evidence.BUILDS_LISTED, lineage.evidence)
        assertEquals(1, lineage.builds.size)
        assertEquals("2026-06-09", lineage.builds[0].date)
        assertEquals("https://wiki.lineageos.org/devices/shiba/install/", lineage.links?.install)

        assertEquals(Verdict.COMPATIBLE, r.getValue("grapheneos").verdict)
        assertEquals(Evidence.PROJECT_DEVICE_LIST, r.getValue("grapheneos").evidence)

        // A doc page proves the device is mentioned, not that builds exist — never better than UNVERIFIED.
        assertEquals(Verdict.UNVERIFIED, r.getValue("eos").verdict)
        assertTrue(Reason.DOC_PAGE_ONLY in r.getValue("eos").reasons)
    }

    @Test
    fun `Samsung S10 whose Build DEVICE differs is found by model number and marked PROBABLE not COMPATIBLE`() {
        // On stock firmware the S10 reports codename "beyond1", but LineageOS calls it "beyond1lte".
        val fetcher = FakeFetcher(mapOf("$api/beyond1lte/builds" to HttpResponse(200, buildsJson)))
        val r = run(fetcher, DeviceQuery(codename = "beyond1", model = "SM-G973F"))

        val lineage = r.getValue("lineageos")
        assertEquals(Verdict.PROBABLE, lineage.verdict)
        assertEquals("beyond1lte", lineage.codename)
        assertEquals(Origin.BY_MODEL, lineage.origin)
        assertTrue(Reason.MATCHED_BY_MODEL in lineage.reasons)

        assertEquals(Verdict.NOT_SUPPORTED, r.getValue("grapheneos").verdict)
    }

    @Test
    fun `exact codename but model missing from the project list downgrades to UNVERIFIED`() {
        // beyond1lte lists SM-G973F/SM-G973N; a phone claiming another model might be another hardware variant.
        val fetcher = FakeFetcher(mapOf("$api/beyond1lte/builds" to HttpResponse(200, buildsJson)))
        val r = run(fetcher, DeviceQuery(codename = "beyond1lte", model = "SM-G973U"))

        val lineage = r.getValue("lineageos")
        assertEquals(Verdict.UNVERIFIED, lineage.verdict)
        assertTrue(Reason.MODEL_NOT_LISTED in lineage.reasons)
    }

    @Test
    fun `model number match ignores case and the DS suffix`() {
        val fetcher = FakeFetcher(mapOf("$api/beyond1lte/builds" to HttpResponse(200, buildsJson)))
        val r = run(fetcher, DeviceQuery(codename = "beyond1lte", model = "sm-g973f/ds"))
        assertEquals(Verdict.COMPATIBLE, r.getValue("lineageos").verdict)
        assertTrue(Reason.MODEL_LISTED in r.getValue("lineageos").reasons)
    }

    @Test
    fun `alternate name alone never gives COMPATIBLE`() {
        val fetcher = FakeFetcher(mapOf("$api/shiba/builds" to HttpResponse(200, buildsJson)))
        val r = run(fetcher, DeviceQuery(codename = "someVendorName", alternates = listOf("shiba")))
        val lineage = r.getValue("lineageos")
        assertEquals(Verdict.PROBABLE, lineage.verdict)
        assertEquals(Origin.ALTERNATE, lineage.origin)
    }

    @Test
    fun `unknown device is NOT_SUPPORTED everywhere`() {
        val r = run(FakeFetcher(), DeviceQuery(codename = "nosuchphone", model = "XYZ-1"))
        assertTrue(r.values.all { it.verdict == Verdict.NOT_SUPPORTED })
        assertTrue(r.values.all { Reason.NOT_FOUND in it.reasons })
    }

    @Test
    fun `network failure falls back to the bundled wiki copy as UNVERIFIED and never as COMPATIBLE`() {
        val r = run(FakeFetcher(failAll = true), DeviceQuery(codename = "shiba", model = "Pixel 8"))

        val lineage = r.getValue("lineageos")
        assertEquals(Verdict.UNVERIFIED, lineage.verdict)
        assertEquals(Evidence.WIKI_ENTRY_ONLY, lineage.evidence)
        assertTrue(Reason.NETWORK_ERROR in lineage.reasons)

        // Static lists work offline and stay strong evidence.
        assertEquals(Verdict.COMPATIBLE, r.getValue("grapheneos").verdict)
        // No local data for /e/OS: we cannot say anything.
        assertEquals(Verdict.ERROR, r.getValue("eos").verdict)
    }

    @Test
    fun `wiki entry without live builds is UNVERIFIED with a no-current-builds reason`() {
        // Server answers 200 with an empty list: the device exists in the wiki, but nothing is downloadable now.
        val fetcher = FakeFetcher(mapOf("$api/shiba/builds" to HttpResponse(200, "[]")))
        val lineage = run(fetcher, DeviceQuery(codename = "shiba")).getValue("lineageos")
        assertEquals(Verdict.UNVERIFIED, lineage.verdict)
        assertTrue(Reason.NO_CURRENT_BUILDS in lineage.reasons)
    }

    @Test
    fun `old abandoned devices are flagged as outdated`() {
        val old = RealCatalog.index.devices.first { (it.lastBranch?.toDoubleOrNull() ?: 99.0) <= 17.1 }
        val fetcher = FakeFetcher(mapOf("$api/${old.codename}/builds" to HttpResponse(200, "[]")))
        val lineage = run(fetcher, DeviceQuery(codename = old.codename)).getValue("lineageos")
        assertTrue(Reason.OUTDATED_BRANCH in lineage.reasons, "expected outdated flag for ${old.codename} (${old.lastBranch})")
    }

    @Test
    fun `GrapheneOS lookup is case-insensitive and returns the canonical codename`() {
        val r = run(FakeFetcher(failAll = true), DeviceQuery(codename = "SHIBA"))
        assertEquals("shiba", r.getValue("grapheneos").codename)
    }

    @Test
    fun `hostile input never reaches the network`() {
        val fetcher = FakeFetcher()
        val r = run(fetcher, DeviceQuery(codename = "../../etc/passwd", alternates = listOf("a b", "x?y")))
        assertTrue(fetcher.requests.isEmpty(), "requests were: ${fetcher.requests}")
        assertTrue(r.values.all { it.verdict == Verdict.NOT_SUPPORTED })
    }

    @Test
    fun `at most five candidates are tried`() {
        val q = DeviceQuery(codename = "a1", alternates = listOf("a2", "a3", "a4", "a5", "a6", "a7"))
        val checker = CompatibilityChecker(emptyList(), emptyMap(), DeviceDirectory(emptyList()))
        assertEquals(5, checker.candidates(q).size)
    }

    @Test
    fun `decision table`() {
        val d = CompatibilityChecker.Companion
        assertEquals(Verdict.COMPATIBLE, d.decide(Evidence.BUILDS_LISTED, Origin.PRIMARY, ModelCheck.LISTED))
        assertEquals(Verdict.COMPATIBLE, d.decide(Evidence.PROJECT_DEVICE_LIST, Origin.PRIMARY, ModelCheck.NOT_APPLICABLE))
        assertEquals(Verdict.PROBABLE, d.decide(Evidence.BUILDS_LISTED, Origin.BY_MODEL, ModelCheck.LISTED))
        assertEquals(Verdict.PROBABLE, d.decide(Evidence.BUILDS_LISTED, Origin.ALTERNATE, ModelCheck.NOT_APPLICABLE))
        assertEquals(Verdict.UNVERIFIED, d.decide(Evidence.BUILDS_LISTED, Origin.PRIMARY, ModelCheck.NOT_LISTED))
        assertEquals(Verdict.UNVERIFIED, d.decide(Evidence.WIKI_ENTRY_ONLY, Origin.PRIMARY, ModelCheck.LISTED))
        assertEquals(Verdict.UNVERIFIED, d.decide(Evidence.DOC_PAGE_ONLY, Origin.PRIMARY, ModelCheck.NOT_APPLICABLE))
    }

    @Test
    fun `directory search finds phones by name codename and model`() {
        val dir = RealCatalog.directory
        assertEquals("shiba", dir.search("pixel 8").first { it.name == "Pixel 8" }.codename)
        assertEquals("shiba", dir.search("shiba").first().codename)
        assertTrue(dir.search("SM-G973F").any { it.codename == "beyond1lte" })
        assertTrue(dir.search("x").isEmpty())
        assertNotNull(dir.byCodename("SHIBA"))
        assertNull(dir.byCodename("nosuchphone"))
    }
}
