// Metrolist Project (C) 2026. GPL-3.0-only. See NOTICE.md.
package meow.nyx.glyphmind

import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class EastAsianRomanizerTest {
    @BeforeTest
    fun installDictionaries() = prepareTestDictionaries()

    @Test
    fun normalizesKanaWidthAndVoicing() {
        assertEquals("ドライフラワー", normalizeKana("ﾄﾞﾗｲﾌﾗﾜｰ"))
        assertEquals("ヴァンパイア", normalizeKana("ｳﾞｧﾝﾊﾟｲｱ"))
        assertEquals("がぱゔガパヴ", normalizeKana("か\u3099は\u309aう\u3099カ\u3099ハ\u309aウ\u3099"))
        assertEquals("がぱガパ", normalizeKana("か\u309bは\u309cカ\u309bハ\u309c"))
        assertEquals("ヷヸヹヺゞヾ", normalizeKana("ワ\u3099ヰ\u3099ヱ\u3099ヲ\u3099ゝ\u3099ヽ\u3099"))
    }

    @Test
    fun kanaNormalizationPreservesOtherText() {
        val surrounding = "Ａ①ﬃ café e\u0301 中文 아리랑 😀 ｡｢｣､･ "
        assertEquals(surrounding + "ガ", normalizeKana(surrounding + "ｶﾞ"))
        assertEquals("A\u3099\u309bア\u3099", normalizeKana("A\u3099\u309bｱﾞ"))
        assertEquals("ヴァンパイア が", normalizeKana("ヴァンパイア が"))
    }

    @Test
    fun romanizesVoicedAndHalfwidthKana() {
        val romanizer = LyricsRomanizer()
        assertEquals("vanpaia", romanizer.romanizeKana("ヴァンパイア"))
        assertEquals("vu", romanizer.romanizeKana("ヴ"))
        assertEquals("ga", romanizer.romanizeKana("か\u3099"))
        assertEquals("doraifurawaa", romanizer.romanizeKana("ﾄﾞﾗｲﾌﾗﾜｰ"))
        assertEquals("doraifurawaa", romanizer.romanizeJapanese("ﾄﾞﾗｲﾌﾗﾜｰ"))
    }

    @Test
    fun routesHalfwidthAndVoicedJapaneseLyrics() =
        runTest {
            val romanizer = LyricsRomanizer()
            for ((input, expected) in listOf("ヴ" to "vu", "ﾄﾞﾗｲﾌﾗﾜｰ" to "doraifurawaa", "か\u3099" to "ga")) {
                assertEquals(expected, romanizer.romanize(input, input, setOf("Japanese"), false), input)
            }
        }

    @Test
    fun usesSimplifiedPhraseReadingsForTraditionalVariants() {
        for ((traditional, simplified) in listOf("音樂" to "音乐", "重慶" to "重庆", "乾燥" to "干燥", "銀行" to "银行")) {
            assertEquals(testRomanizer.romanizeMandarin(simplified), testRomanizer.romanizeMandarin(traditional), traditional)
        }
        assertEquals("yīn yuè chóng qìng gān zào yín háng", testRomanizer.romanizeMandarin("音樂 重慶 乾燥 銀行"))
    }

    @Test
    fun phraseAliasesPreserveAmbiguousReadings() {
        assertEquals("lè zhòng qián", testRomanizer.romanizeMandarin("樂 重 乾"))
        assertEquals("qián kūn qián lóng qián qián", testRomanizer.romanizeMandarin("乾坤 乾隆 乾乾"))
        assertEquals("jīng jīng qián qián", testRomanizer.romanizeMandarin("兢兢乾乾"))
    }

    @Test
    fun preservesForeignWordsAndSupplementaryCharactersInMandarin() {
        assertEquals("mò lì huā 😀", testRomanizer.romanizeMandarin("茉莉花😀"))
        assertEquals("mò lì huā café", testRomanizer.romanizeMandarin("茉莉花 café"))
        assertEquals("mò lì huā 아리랑", testRomanizer.romanizeMandarin("茉莉花 아리랑"))
        assertEquals("mò lì huā cafe\u0301 Привет", testRomanizer.romanizeMandarin("茉莉花 cafe\u0301 Привет"))
        assertEquals("qiū líng 鿿 𠀀😀", testRomanizer.romanizeMandarin("㐀〇鿿𠀀😀"))
    }
}
