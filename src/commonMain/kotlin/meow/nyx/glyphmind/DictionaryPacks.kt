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

/** The fetch callback must bound downloads to [size] bytes and propagate cancellation. */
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
            "core-v2",
            "https://github.com/nyxiereal/glyphmind/releases/download/dict-v2/core.gmd",
            706349,
            "0829fe3116cf0b04f490fc249ba552c54b4b203f40cb06aad5280d6264d7adfd",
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

/** Installs immutable, verified packs. Instances share an in-process installation lock. */
class DictionaryPacks internal constructor(
    storageDirectory: String,
    private val fetch: suspend (DictionaryPack) -> ByteArray,
    private val move: (Path, Path) -> Unit,
) {
    constructor(
        storageDirectory: String,
        fetch: suspend (DictionaryPack) -> ByteArray,
    ) : this(storageDirectory, fetch, SystemFileSystem::atomicMove)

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

    suspend fun install(pack: DictionaryPack): ByteArray =
        installMutex.withLock {
            readInstalled(pack)?.let { return@withLock it }
            fileSystem.createDirectories(root)
            val staging = Path(root, ".${pack.id}.staging")
            val target = Path(root, pack.id)
            deleteTree(staging)
            try {
                val bytes = fetch(pack)
                require(verify(pack, bytes)) { "Dictionary size or SHA-256 mismatch: ${pack.id}" }
                fileSystem.createDirectories(staging)
                fileSystem.sink(Path(staging, "pack.bin")).buffered().use { it.write(bytes) }
                val written = fileSystem.source(Path(staging, "pack.bin")).buffered().use { it.readByteArray() }
                require(verify(pack, written)) { "Dictionary staging verification failed: ${pack.id}" }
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
        val installMutex = Mutex()

        fun verify(
            pack: DictionaryPack,
            bytes: ByteArray,
        ): Boolean = bytes.size.toLong() == pack.size && sha256(bytes) == pack.sha256
    }
}
