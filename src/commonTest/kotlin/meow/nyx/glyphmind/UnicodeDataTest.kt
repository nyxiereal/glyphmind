// SPDX-License-Identifier: GPL-3.0-only
package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnicodeDataTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun classifiesBmpAndSupplementaryLettersWithoutTruncatingCodePoints() {
        for (point in listOf(0x41, 0x1c89, 0x4e00, 0x10400, 0x1d4d0, 0x20000, 0x20bb7)) {
            assertTrue(UnicodeData.isLetter(point), point.toString(16))
        }
        for (point in listOf(0x40, 0x5b, 0x1d11e, 0x1f9e1, 0x1f600, 0x2a6e0, 0x10ffff)) {
            assertFalse(UnicodeData.isLetter(point), point.toString(16))
        }
        assertTrue(UnicodeData.isMark(0x301))
        assertTrue(UnicodeData.isMark(0x1d165))
        assertFalse(UnicodeData.isMark(0x1d11e))
    }

    @Test
    fun lowercaseMatchesUnicode16IncludingExpandedAndSupplementaryForms() {
        assertEquals("a", UnicodeData.lowercase(0x41))
        assertEquals("i\u0307", UnicodeData.lowercase(0x130))
        assertEquals("\u1c8a", UnicodeData.lowercase(0x1c89))
        assertEquals("𐐨", UnicodeData.lowercase(0x10400))
        assertEquals("𠮷", UnicodeData.lowercase(0x20bb7))
    }
}
