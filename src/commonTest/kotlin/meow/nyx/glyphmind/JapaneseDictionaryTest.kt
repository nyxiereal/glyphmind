package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JapaneseDictionaryTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun matchesKuromoji090Oracle() {
        val dictionary = JapaneseDictionary(fixtureBytes("japanese.gjp"))
        for ((text, expected) in japaneseOracle) assertEquals(expected, dictionary.tokenize(text), text)
    }

    @Test
    fun offlineFallbackKeepsKanjiAndRomanizesKana() {
        val romanizer = LyricsRomanizer()
        for (text in listOf("君", "君の名前", "𠮷の", " ")) assertEquals(text, romanizer.romanizeJapanese(text))
        assertEquals(romanizer.romanizeKana("かなカタカナ"), romanizer.romanizeJapanese("かなカタカナ"))
        assertEquals("你好", romanizer.romanizeMandarin("你好"))
    }
}
