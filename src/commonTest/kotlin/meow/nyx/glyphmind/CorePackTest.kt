// SPDX-License-Identifier: GPL-3.0-only
package meow.nyx.glyphmind

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CorePackTest {
    private fun directory() = "build/core-tests/${Random.nextLong().toULong()}"

    @Test
    fun preparesEveryStoreEvenWhenAnotherStoreLoadedTheCore() =
        runTest {
            val bytes = fixtureBytes("core.gmd")
            repeat(2) {
                val root = directory()
                var requests = 0
                val store =
                    DictionaryPacks(root) { pack, _ ->
                        assertEquals(Dictionaries.core, pack)
                        requests++
                        bytes
                    }
                assertTrue(LanguageDetector.prepare(store))
                assertTrue(LanguageDetector.prepare(store))
                assertEquals(1, requests)
                assertTrue(SystemFileSystem.exists(Path(root, Dictionaries.core.id, "pack.bin")))
                val restarted = DictionaryPacks(root) { _, _ -> error("Installed core must work offline") }
                assertTrue(LanguageDetector.prepare(restarted))
                assertEquals("ja", LanguageDetector.detect("さくらさくら").language)
            }
        }

    @Test
    fun rejectsBadDataAndRetriesTheSameStore() =
        runTest {
            val bytes = fixtureBytes("core.gmd")
            val root = directory()
            var response = ByteArray(bytes.size)
            val store = DictionaryPacks(root) { _, _ -> response }
            assertFailsWith<IllegalArgumentException> { LanguageDetector.prepare(store) }
            assertFalse(SystemFileSystem.exists(Path(root, Dictionaries.core.id)))
            response = bytes
            assertTrue(LanguageDetector.prepare(store))
        }

    @Test
    fun cancellationIsNeverConvertedIntoReady() =
        runTest {
            val root = directory()
            val store = DictionaryPacks(root) { _, _ -> throw CancellationException("cancelled download") }
            assertFailsWith<CancellationException> { LanguageDetector.prepare(store) }
            assertFalse(store.coreReady.value)
            assertFalse(SystemFileSystem.exists(Path(root, Dictionaries.core.id)))
        }

    @Test
    fun parserRejectsWrongFormatAndTrailingBytes() {
        val bytes = fixtureBytes("core.gmd")
        assertFails { CoreData(bytes.copyOf().also { it[0] = 0 }) }
        assertFails { CoreData(bytes + byteArrayOf(0)) }
        assertEquals("GLD1", CoreData(bytes).model.copyOfRange(0, 4).decodeToString())
    }
}
