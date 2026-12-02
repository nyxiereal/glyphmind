// SPDX-License-Identifier: GPL-3.0-only
package meow.nyx.glyphmind

import kotlinx.coroutines.flow.MutableStateFlow

/** Immutable, checksum-pinned core data shared by the process after preparation. */
internal object DataTables {
    private val current = MutableStateFlow<CoreData?>(null)
    val isReady: Boolean get() = current.value != null
    val modelBytes: ByteArray get() = requireNotNull(current.value).model

    suspend fun prepare(store: DictionaryPacks): Boolean {
        if (store.coreReady.value && isReady) return true
        val bytes = store.install(Dictionaries.core)
        load(bytes)
        store.coreReady.value = true
        return true
    }

    fun loadInstalled(store: DictionaryPacks): Boolean {
        if (store.coreReady.value && isReady) return true
        val bytes = store.readInstalled(Dictionaries.core) ?: return false
        load(bytes)
        store.coreReady.value = true
        return true
    }

    internal fun load(bytes: ByteArray) {
        if (!isReady) current.compareAndSet(null, CoreData(bytes))
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> table(name: String): T = requireNotNull(current.value) { "Core data has not been prepared" }.tables.getValue(name) as T

    fun map(name: String): Map<String, String> = table(name)

    fun chars(name: String): Map<Char, String> = table(name)

    fun charSet(name: String): Set<Char> = table(name)

    fun set(name: String): Set<String> = table(name)

    fun list(name: String): Array<String> = table(name)

    fun pairs(name: String): List<Pair<String, String>> = table(name)

    fun string(name: String): String = table(name)

    fun ints(name: String): IntArray = requireNotNull(current.value).integers.getValue(name)
}

internal class CoreData(
    bytes: ByteArray,
) {
    val model: ByteArray
    val integers: Map<String, IntArray>
    val tables: Map<String, Any>

    init {
        val input = BinaryInput(bytes)
        require(input.readInt() == 0x474d4431) { "Unsupported core format" }
        model = input.readBytes(input.readInt())
        require(model.size >= 8 && BinaryInput(model).readInt() == 0x474c4431) { "Unsupported detector format" }
        integers =
            listOf("Unicode.letterBounds", "Unicode.markBounds", "Unicode.lowercaseRanges").associateWith {
                val count = input.readInt()
                require(count in 0..input.remaining / 4)
                IntArray(count) { input.readInt() }
            }
        val loaded = mutableMapOf<String, Any>()
        repeat(input.readUnsignedShort()) {
            val name = input.readUTF()
            val kind = input.readUnsignedByte()
            val count = input.readInt()
            require(count in 0..input.remaining / 4)
            val rows = List(count) { input.readUTF() to input.readUTF() }
            require(rows.map { it.first }.toSet().size == rows.size) { "Duplicate core keys" }
            val table: Any =
                when (kind) {
                    0 -> {
                        rows.toMap()
                    }

                    1 -> {
                        rows.associate {
                            require(it.first.length == 1)
                            it.first.single() to it.second
                        }
                    }

                    2 -> {
                        rows
                            .map {
                                require(it.first.length == 1)
                                it.first.single()
                            }.toSet()
                    }

                    3 -> {
                        rows.map { it.first }.toSet()
                    }

                    4 -> {
                        rows
                    }

                    5 -> {
                        rows
                            .mapIndexed { index, row ->
                                require(row.first == index.toString())
                                row.second
                            }.toTypedArray()
                    }

                    6 -> {
                        rows.single().second
                    }

                    else -> {
                        error("Unsupported core table kind")
                    }
                }
            require(loaded.put(name, table) == null) { "Duplicate core tables" }
        }
        tables = loaded
        input.requireEnd()
    }
}
