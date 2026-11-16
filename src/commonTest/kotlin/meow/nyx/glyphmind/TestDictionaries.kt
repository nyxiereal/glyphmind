package meow.nyx.glyphmind

import kotlinx.coroutines.runBlocking
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

internal fun fixtureBytes(name: String): ByteArray =
    SystemFileSystem.source(Path("build/dict-packs", name)).buffered().use {
        it.readByteArray()
    }

internal val testRomanizer =
    LyricsRomanizer(
        DictionaryPacks("build/test-installed", { pack ->
            fixtureBytes(
                if (pack ==
                    Dictionaries.japanese
                ) {
                    "japanese.gjp"
                } else {
                    "mandarin.bin"
                },
            )
        }),
    )

internal fun prepareTestDictionaries() =
    runBlocking {
        testRomanizer.prepareDictionariesIfNeeded("君のことが好き", setOf("Japanese"))
        testRomanizer.prepareDictionariesIfNeeded("你好世界", setOf("Chinese"))
        Unit
    }
