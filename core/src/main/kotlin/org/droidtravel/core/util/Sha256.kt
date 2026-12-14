// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.util

import java.io.InputStream
import java.security.MessageDigest

/** Checksum helpers for verifying a downloaded ROM before flashing it. */
object Sha256 {
    private val HEX64 = Regex("(?<![0-9a-fA-F])[0-9a-fA-F]{64}(?![0-9a-fA-F])")

    /** Streams the input; [onProgress] gets the number of bytes read so far. Does not close the stream. */
    fun compute(input: InputStream, onProgress: (Long) -> Unit = {}): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
            total += n
            onProgress(total)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Pulls a SHA-256 out of pasted text: a bare hash, or a `.sha256sum` line like `<hash>  file.zip`. */
    fun extract(text: String): String? = HEX64.find(text)?.value?.lowercase()

    fun matches(actual: String, expectedText: String): Boolean {
        val expected = extract(expectedText) ?: return false
        return actual.equals(expected, ignoreCase = true)
    }
}
