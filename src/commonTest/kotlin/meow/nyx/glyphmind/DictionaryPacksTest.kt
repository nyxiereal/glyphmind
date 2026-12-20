package meow.nyx.glyphmind

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DictionaryPacksTest {
    private val bytes = "verified dictionary fixture".encodeToByteArray()
    private val pack = DictionaryPack("test-v1", "https://example.invalid/pack", bytes.size.toLong(), sha256(bytes))

    private val chunk = 1024L * 1024L

    private fun directory() = "build/install-tests/${Random.nextLong().toULong()}"

    @Test
    fun checksSha256AgainstPublishedVectors() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha256(byteArrayOf()))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256("abc".encodeToByteArray()))
        assertEquals("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0", sha256(ByteArray(1_000_000) { 97 }))
    }

    @Test
    fun serializesInstallersAndReusesVerifiedData() =
        runTest {
            val directory = directory()
            var downloads = 0
            val stores =
                List(8) {
                    DictionaryPacks(directory) { _, _ ->
                        downloads++
                        bytes
                    }
                }
            stores.map { async { it.install(pack) } }.awaitAll().forEach { assertContentEquals(bytes, it) }
            assertEquals(1, downloads)
            assertContentEquals(bytes, stores.first().readInstalled(pack))
            assertFalse(SystemFileSystem.exists(Path(directory, ".test-v1.staging")))
        }

    @Test
    fun rejectsWrongSizeAndDigestAndRetriesAfterFailure() =
        runTest {
            for (invalid in listOf(bytes.dropLast(1).toByteArray(), ByteArray(bytes.size))) {
                val directory = directory()
                var response = invalid
                val store = DictionaryPacks(directory) { _, _ -> response }
                assertFailsWith<IllegalArgumentException> { store.install(pack) }
                assertNull(store.readInstalled(pack))
                assertFalse(SystemFileSystem.exists(Path(directory, ".test-v1.staging")))
                response = bytes
                assertContentEquals(bytes, store.install(pack))
            }
        }

    @Test
    fun failedRenameNeverExposesPartialInstall() =
        runTest {
            val directory = directory()
            val store = DictionaryPacks(directory, { _, _ -> bytes }, chunk, { _, _ -> throw IOException("simulated rename failure") })
            assertFailsWith<IOException> { store.install(pack) }
            assertNull(store.readInstalled(pack))
            assertFalse(SystemFileSystem.exists(Path(directory, ".test-v1.staging")))
        }

    @Test
    fun discardsStaleStagingAndResumesInterruptedDownloads() =
        runTest {
            val directory = directory()
            val staging = Path(directory, ".test-v1.staging")
            SystemFileSystem.createDirectories(staging)
            SystemFileSystem.sink(Path(staging, "pack.bin")).buffered().use { it.write(bytes.copyOf(2)) }
            val requested = mutableListOf<LongRange>()
            var failAt = 8L
            val store =
                DictionaryPacks(directory, { _, range ->
                    if (range.first >= failAt) throw IOException("interrupted fetch")
                    requested += range
                    bytes.slice(range)
                }, 4L, SystemFileSystem::atomicMove)
            assertFailsWith<IOException> { store.install(pack) }
            assertNull(store.readInstalled(pack))
            assertFalse(SystemFileSystem.exists(staging))
            failAt = Long.MAX_VALUE
            assertContentEquals(bytes, store.install(pack))
            assertEquals((0L until bytes.size.toLong() step 4).map { it..minOf(it + 3, bytes.lastIndex.toLong()) }, requested)
            assertFalse(SystemFileSystem.exists(Path(directory, ".test-v1.part")))
        }

    @Test
    fun corruptResumedDownloadRestartsFromTheBeginning() =
        runTest {
            val directory = directory()
            SystemFileSystem.createDirectories(Path(directory))
            SystemFileSystem.sink(Path(directory, ".test-v1.part")).buffered().use { it.write(ByteArray(8)) }
            val store = DictionaryPacks(directory, { _, range -> bytes.slice(range) }, 4L, SystemFileSystem::atomicMove)
            assertFailsWith<IllegalArgumentException> { store.install(pack) }
            assertFalse(SystemFileSystem.exists(Path(directory, ".test-v1.part")))
            assertContentEquals(bytes, store.install(pack))
        }

    @Test
    fun cancellationLeavesNoInstallAndCorruptionIsRepaired() =
        runTest {
            val directory = directory()
            val cancelled = DictionaryPacks(directory) { _, _ -> throw CancellationException("cancelled fetch") }
            assertFailsWith<CancellationException> { cancelled.install(pack) }
            assertNull(cancelled.readInstalled(pack))
            assertFalse(SystemFileSystem.exists(Path(directory, ".test-v1.staging")))
            var downloads = 0
            val store =
                DictionaryPacks(directory) { _, _ ->
                    downloads++
                    bytes
                }
            store.install(pack)
            SystemFileSystem.sink(Path(directory, pack.id, "pack.bin")).buffered().use { it.write(ByteArray(bytes.size)) }
            assertNull(store.readInstalled(pack))
            assertContentEquals(bytes, store.install(pack))
            assertEquals(2, downloads)
        }

    @Test
    fun publishesOnlyAfterStagingVerification() =
        runTest {
            val directory = directory()
            lateinit var store: DictionaryPacks
            store =
                DictionaryPacks(directory, { _, _ -> bytes }, chunk, { source, target ->
                    assertNull(store.readInstalled(pack))
                    assertEquals(pack.size, SystemFileSystem.metadataOrNull(Path(source, "pack.bin"))?.size)
                    SystemFileSystem.atomicMove(source, target)
                })
            store.install(pack)
            assertContentEquals(bytes, store.readInstalled(pack))
        }
}
