// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core

import org.junit.Assert

// kotlin.test-style helpers on top of plain JUnit 4, so the tests need no extra dependency.

fun assertTrue(actual: Boolean, message: String? = null) = Assert.assertTrue(message, actual)

fun <T> assertEquals(expected: T, actual: T, message: String? = null) = Assert.assertEquals(message, expected, actual)

fun assertNull(actual: Any?, message: String? = null) = Assert.assertNull(message, actual)

fun <T : Any> assertNotNull(actual: T?, message: String? = null): T {
    Assert.assertNotNull(message, actual)
    return actual!!
}
