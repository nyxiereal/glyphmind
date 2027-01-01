// SPDX-License-Identifier: GPL-3.0-only
package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JapaneseReadingTest {
    @BeforeTest
    fun prepareDictionaries() = prepareTestDictionaries()

    @Test
    fun keepsMoraicNSeparateFromVowelsAndY() {
        assertEquals("kon'ya", testRomanizer.romanizeJapanese("今夜"))
        assertEquals("ren'ai", testRomanizer.romanizeJapanese("恋愛"))
        assertEquals("shin'yuu", testRomanizer.romanizeKana("しんゆう"))
        assertEquals("nya minna n a n!", testRomanizer.romanizeKana("にゃ みんな ん あ ん!"))
    }

    @Test
    fun doublesTheFollowingConsonantAcrossTokenBoundaries() {
        assertEquals("matcha", testRomanizer.romanizeJapanese("抹茶"))
        assertEquals("hitori botchi", testRomanizer.romanizeJapanese("ひとりぼっち"))
        assertEquals("issho kitte pittsa", testRomanizer.romanizeKana("いっしょ きって ピッツァ"))
        assertEquals("a! a ya", testRomanizer.romanizeKana("あっ! っあ っや"))
    }

    @Test
    fun readsLoanwordPairsWithoutMergingFullSizeVowels() {
        assertEquals("dyuetto", testRomanizer.romanizeJapanese("ﾃﾞｭｴｯﾄ"))
        assertEquals("fyuuchaa", testRomanizer.romanizeJapanese("フューチャー"))
        assertEquals("yeei ieei tsaa tsuaa", testRomanizer.romanizeKana("イェーイ イエーイ ツァー ツアー"))
        assertEquals("va vi ve vo", testRomanizer.romanizeKana("ヷ ヸ ヹ ヺ"))
        assertEquals("yattaa", testRomanizer.romanizeJapanese("やったぁ"))
    }

    @Test
    fun preservesVuWithoutBypassingParticlesOrKanji() {
        assertEquals("vaiorin wa kirei", testRomanizer.romanizeJapanese("ヴァイオリンはきれい"))
        assertEquals("ai to vaiorin", testRomanizer.romanizeJapanese("愛とヴァイオリン"))
        assertEquals("baiorin", testRomanizer.romanizeJapanese("バイオリン"))
    }

    @Test
    fun readsPersonCountersInContext() {
        for (number in listOf("四", "4", "４")) assertEquals("yonin", testRomanizer.romanizeJapanese("${number}人"))
        assertEquals("juu yonin", testRomanizer.romanizeJapanese("十四人"))
        assertEquals("juu ni nin", testRomanizer.romanizeJapanese("十二人"))
        assertEquals("ichi ninmae", testRomanizer.romanizeJapanese("一人前"))
    }

    @Test
    fun contractsOnlyMatchingNumberAndCounterPairs() {
        assertEquals("ippo zutsu、 futari de。", testRomanizer.romanizeJapanese("一歩ずつ、二人で。"))
        assertEquals("moo ikkai", testRomanizer.romanizeJapanese("もう一回"))
        assertEquals("ippai", testRomanizer.romanizeJapanese("一杯"))
        assertEquals("sanbai", testRomanizer.romanizeJapanese("三杯"))
        assertEquals("sanpo", testRomanizer.romanizeJapanese("三歩"))
        assertEquals("nanbon", testRomanizer.romanizeJapanese("何本"))
        assertEquals("san kai", testRomanizer.romanizeJapanese("三回"))
        assertEquals("sangai", testRomanizer.romanizeJapanese("三階"))
        assertEquals("ippunkan", testRomanizer.romanizeJapanese("一分間"))
        assertEquals("juubun da", testRomanizer.romanizeJapanese("十分だ"))
        assertEquals("rokkai", testRomanizer.romanizeJapanese("六回"))
        assertEquals("isshuukan", testRomanizer.romanizeJapanese("一週間"))
        assertEquals("roku satsu", testRomanizer.romanizeJapanese("六冊"))
        assertEquals("ichi byoo", testRomanizer.romanizeJapanese("一秒"))
    }
}
