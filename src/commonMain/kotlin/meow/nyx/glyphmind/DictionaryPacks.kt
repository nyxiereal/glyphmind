// SPDX-License-Identifier: GPL-3.0-only
package meow.nyx.glyphmind

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

data class DictionaryPack(
    val id: String,
    val url: String,
    val size: Long,
    val sha256: String,
) {
    init {
        require(id.matches(Regex("[a-z0-9-]+")))
        require(size in 1..64L * 1024 * 1024)
        require(sha256.matches(Regex("[0-9a-f]{64}")))
    }
}

object Dictionaries {
    val core =
        DictionaryPack(
            "core-v3",
            "https://github.com/nyxiereal/glyphmind/releases/download/dict-v3/core.gmd",
            1028898,
            "36e87b112f2c7d0d5749044b6017f9d5628fd33b258594c0d28699efea9271e4",
        )
    val japanese =
        DictionaryPack(
            "japanese-v1",
            "https://github.com/nyxiereal/glyphmind/releases/download/dict-v1/japanese.gjp",
            14488108,
            "cc2436efdc09470f779e62eb370c92c28e6e3be9ab58bc1684329fb496bae4d8",
        )
    val mandarin =
        DictionaryPack(
            "mandarin-v1",
            "https://github.com/nyxiereal/glyphmind/releases/download/dict-v1/mandarin.bin",
            264352,
            "ed3f75c21aadf72819f226ab47d17ccc35166c1acc2e2d0ae1d0801ea77f4fa0",
        )
}

/**
 * Fetches the inclusive byte [range] of [pack], as an HTTP `Range: bytes=first-last` request does.
 * The host must bound the response to the range length and propagate cancellation.
 */
fun interface DictionaryFetch {
    suspend fun fetch(
        pack: DictionaryPack,
        range: LongRange,
    ): ByteArray
}

/** Installs immutable, verified packs. Instances share an in-process installation lock. */
class DictionaryPacks internal constructor(
    storageDirectory: String,
    private val fetch: DictionaryFetch,
    private val chunkSize: Long,
    private val move: (Path, Path) -> Unit,
) {
    constructor(
        storageDirectory: String,
        fetch: DictionaryFetch,
    ) : this(storageDirectory, fetch, CHUNK_SIZE, SystemFileSystem::atomicMove)

    init {
        require(chunkSize > 0)
    }

    private val fileSystem = SystemFileSystem
    private val root = Path(storageDirectory)
    internal val coreReady = MutableStateFlow(false)

    fun readInstalled(pack: DictionaryPack): ByteArray? =
        try {
            val path = Path(root, pack.id, "pack.bin")
            if (fileSystem.metadataOrNull(path)?.size != pack.size) {
                null
            } else {
                fileSystem.source(path).buffered().use { source ->
                    val bytes = source.readByteArray(pack.size.toInt())
                    bytes.takeIf { source.exhausted() && verify(pack, it) }
                }
            }
        } catch (_: IOException) {
            null
        }

    /** Downloads in [chunkSize] ranges. Completed ranges survive failures, so slow connections resume instead of restarting. */
    suspend fun install(pack: DictionaryPack): ByteArray =
        installMutex.withLock {
            readInstalled(pack)?.let { return@withLock it }
            fileSystem.createDirectories(root)
            val partial = Path(root, ".${pack.id}.part")
            val staging = Path(root, ".${pack.id}.staging")
            val target = Path(root, pack.id)
            deleteTree(staging)
            try {
                var offset = fileSystem.metadataOrNull(partial)?.takeIf { it.isRegularFile }?.size ?: 0L
                if (offset > pack.size) {
                    deleteTree(partial)
                    offset = 0L
                }
                while (offset < pack.size) {
                    val range = offset until minOf(offset + chunkSize, pack.size)
                    val chunk = fetch.fetch(pack, range)
                    require(chunk.size.toLong() == range.last - range.first + 1) { "Dictionary range size mismatch: ${pack.id}" }
                    fileSystem.sink(partial, append = true).buffered().use { it.write(chunk) }
                    offset = range.last + 1
                }
                val bytes = fileSystem.source(partial).buffered().use { it.readByteArray() }
                if (!verify(pack, bytes)) {
                    deleteTree(partial)
                    throw IllegalArgumentException("Dictionary size or SHA-256 mismatch: ${pack.id}")
                }
                fileSystem.createDirectories(staging)
                fileSystem.atomicMove(partial, Path(staging, "pack.bin"))
                deleteTree(target)
                move(staging, target)
                bytes
            } finally {
                deleteTree(staging)
            }
        }

    private fun deleteTree(path: Path) {
        val metadata = fileSystem.metadataOrNull(path) ?: return
        if (metadata.isDirectory) fileSystem.list(path).forEach(::deleteTree)
        fileSystem.delete(path)
    }

    private companion object {
        const val CHUNK_SIZE = 1024L * 1024L
        val installMutex = Mutex()

        fun verify(
            pack: DictionaryPack,
            bytes: ByteArray,
        ): Boolean = bytes.size.toLong() == pack.size && sha256(bytes) == pack.sha256
    }
}
