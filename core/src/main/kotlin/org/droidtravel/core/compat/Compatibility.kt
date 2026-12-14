// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.compat

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.droidtravel.core.catalog.Codename
import org.droidtravel.core.catalog.DeviceDirectory
import org.droidtravel.core.catalog.LineageIndex
import org.droidtravel.core.catalog.ResolvedLinks
import org.droidtravel.core.catalog.RomProject
import org.droidtravel.core.device.DeviceQuery
import org.droidtravel.core.providers.ProviderAnswer
import org.droidtravel.core.providers.ProviderFactory
import org.droidtravel.core.providers.RomProvider
import org.droidtravel.core.util.HttpFetcher

/**
 * How sure are we that a ROM fits the phone?
 *
 * The app never says "safe to flash". The strongest wording is [COMPATIBLE]: the project itself lists this exact
 * codename (and, where the project publishes model numbers, this exact model).
 */
enum class Verdict {
    /** Codename matches exactly, the project's own data confirms it, and the model is not contradicted. */
    COMPATIBLE,

    /** The project confirms the device, but we reached it by a weaker route (alternate name or model number). */
    PROBABLE,

    /** Some data exists but it is not enough to confirm (only a doc page, no live builds, model not listed, offline). */
    UNVERIFIED,

    /** The project does not list this device. */
    NOT_SUPPORTED,

    /** We could not ask the project (network problem) and have no local data. */
    ERROR,
}

/** How the matching codename was found. Only [PRIMARY] can lead to [Verdict.COMPATIBLE]. */
enum class Origin { PRIMARY, ALTERNATE, BY_MODEL }

enum class Evidence {
    /** The live server returned real builds for this codename. Strong. */
    BUILDS_LISTED,

    /** The device is in the project's official device list. Strong. */
    PROJECT_DEVICE_LIST,

    /** Only the bundled wiki copy knows the device; no live builds were found. Weak. */
    WIKI_ENTRY_ONLY,

    /** Only a documentation page exists for this codename. Weak. */
    DOC_PAGE_ONLY;

    val isStrong: Boolean get() = this == BUILDS_LISTED || this == PROJECT_DEVICE_LIST
}

/** Machine-readable explanations; the UI turns them into translated sentences. */
enum class Reason {
    CODENAME_MATCH,
    MATCHED_ALTERNATE_NAME,
    MATCHED_BY_MODEL,
    MODEL_LISTED,
    MODEL_NOT_LISTED,
    BUILDS_AVAILABLE,
    IN_PROJECT_LIST,
    WIKI_ENTRY_ONLY,
    DOC_PAGE_ONLY,
    NO_CURRENT_BUILDS,
    OUTDATED_BRANCH,
    NETWORK_ERROR,
    NOT_FOUND,
}

data class RomBuild(
    val version: String,
    val type: String?,
    val date: String?,
    val fileName: String,
    val sizeBytes: Long?,
    /** Lower-case hex, 64 chars, or null when the server did not provide one. */
    val sha256: String?,
)

data class RomCheck(
    val rom: RomProject,
    val verdict: Verdict,
    /** The codename that actually matched (may differ from the phone's own `Build.DEVICE`). */
    val codename: String? = null,
    val deviceName: String? = null,
    val origin: Origin? = null,
    val evidence: Evidence? = null,
    val reasons: List<Reason> = emptyList(),
    val builds: List<RomBuild> = emptyList(),
    val lastBranch: String? = null,
    val installMethod: String? = null,
    val note: String? = null,
    val links: ResolvedLinks? = null,
)

internal enum class ModelCheck { LISTED, NOT_LISTED, NOT_APPLICABLE }

internal data class Candidate(val codename: String, val origin: Origin)

class CompatibilityChecker(
    private val roms: List<RomProject>,
    private val providers: Map<String, RomProvider>,
    private val directory: DeviceDirectory,
) {

    /** Asks every ROM project in parallel. One failing project never hides the others. */
    suspend fun check(query: DeviceQuery): List<RomCheck> = coroutineScope {
        val candidates = candidates(query)
        roms.map { rom -> async { checkOne(rom, candidates, query) } }.awaitAll()
    }

    internal fun candidates(query: DeviceQuery): List<Candidate> {
        val out = LinkedHashMap<String, Candidate>()
        fun add(code: String, origin: Origin) {
            if (Codename.isValid(code)) out.putIfAbsent(code.lowercase(), Candidate(code, origin))
        }
        add(query.codename, Origin.PRIMARY)
        query.alternates.forEach { add(it, Origin.ALTERNATE) }
        directory.byModel(query.model).forEach { add(it.codename, Origin.BY_MODEL) }
        return out.values.take(MAX_CANDIDATES)
    }

    private suspend fun checkOne(rom: RomProject, candidates: List<Candidate>, query: DeviceQuery): RomCheck {
        val provider = providers[rom.id]
        var failure = false
        if (provider != null) {
            for (c in candidates) {
                when (val a = provider.lookup(c.codename)) {
                    is ProviderAnswer.Found -> return foundResult(rom, c, a, query)
                    ProviderAnswer.NotFound -> Unit
                    is ProviderAnswer.Failed -> failure = true
                }
            }
        }
        return if (failure) {
            RomCheck(rom, Verdict.ERROR, reasons = listOf(Reason.NETWORK_ERROR))
        } else {
            RomCheck(rom, Verdict.NOT_SUPPORTED, reasons = listOf(Reason.NOT_FOUND))
        }
    }

    private fun foundResult(rom: RomProject, c: Candidate, a: ProviderAnswer.Found, query: DeviceQuery): RomCheck {
        val modelCheck = when {
            c.origin == Origin.BY_MODEL -> ModelCheck.LISTED
            a.models.isEmpty() || query.model.isBlank() -> ModelCheck.NOT_APPLICABLE
            a.models.any { DeviceDirectory.normalizeModel(it) == DeviceDirectory.normalizeModel(query.model) } -> ModelCheck.LISTED
            else -> ModelCheck.NOT_LISTED
        }

        val reasons = buildList {
            add(
                when (c.origin) {
                    Origin.PRIMARY -> Reason.CODENAME_MATCH
                    Origin.ALTERNATE -> Reason.MATCHED_ALTERNATE_NAME
                    Origin.BY_MODEL -> Reason.MATCHED_BY_MODEL
                },
            )
            when (modelCheck) {
                ModelCheck.LISTED -> if (c.origin != Origin.BY_MODEL) add(Reason.MODEL_LISTED)
                ModelCheck.NOT_LISTED -> add(Reason.MODEL_NOT_LISTED)
                ModelCheck.NOT_APPLICABLE -> Unit
            }
            when (a.evidence) {
                Evidence.BUILDS_LISTED -> add(Reason.BUILDS_AVAILABLE)
                Evidence.PROJECT_DEVICE_LIST -> add(Reason.IN_PROJECT_LIST)
                Evidence.WIKI_ENTRY_ONLY -> {
                    add(Reason.WIKI_ENTRY_ONLY)
                    add(if (a.networkError) Reason.NETWORK_ERROR else Reason.NO_CURRENT_BUILDS)
                }
                Evidence.DOC_PAGE_ONLY -> add(Reason.DOC_PAGE_ONLY)
            }
            if (a.outdatedBranch) add(Reason.OUTDATED_BRANCH)
        }

        return RomCheck(
            rom = rom,
            verdict = decide(a.evidence, c.origin, modelCheck),
            codename = a.codename,
            deviceName = a.displayName,
            origin = c.origin,
            evidence = a.evidence,
            reasons = reasons,
            builds = a.builds,
            lastBranch = a.lastBranch,
            installMethod = a.installMethod,
            note = a.note,
            links = rom.links.resolve(a.codename),
        )
    }

    companion object {
        private const val MAX_CANDIDATES = 5

        /**
         * The whole safety policy in one place:
         * weak evidence never gives better than UNVERIFIED; a model that is not on the project's list
         * downgrades to UNVERIFIED (it may be a different hardware variant); only an exact codename match
         * with strong evidence is COMPATIBLE.
         */
        internal fun decide(evidence: Evidence, origin: Origin, model: ModelCheck): Verdict = when {
            !evidence.isStrong -> Verdict.UNVERIFIED
            model == ModelCheck.NOT_LISTED -> Verdict.UNVERIFIED
            origin == Origin.PRIMARY -> Verdict.COMPATIBLE
            else -> Verdict.PROBABLE
        }

        fun create(
            roms: List<RomProject>,
            fetcher: HttpFetcher,
            lineageIndex: LineageIndex?,
            directory: DeviceDirectory,
        ): CompatibilityChecker {
            val providers = roms.associate { it.id to ProviderFactory.create(it, fetcher, lineageIndex) }
            return CompatibilityChecker(roms, providers, directory)
        }
    }
}
