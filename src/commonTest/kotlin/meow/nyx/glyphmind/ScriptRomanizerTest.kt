/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 */

package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ScriptRomanizerTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun hindiVowelSignsReplaceTheInherentVowel() {
        assertEquals("tum hii ho", romanizeIndic("तुम ही हो", punjabi = false))
        assertEquals("kaa ki kii ku kuu ke kai ko kau", romanizeIndic("का कि की कु कू के कै को कौ", punjabi = false))
    }

    @Test
    fun hindiViramaSuppressesTheInherentVowel() {
        assertEquals("vande maataram", romanizeIndic("वन्दे मातरम्", punjabi = false))
        assertEquals("shakti", romanizeIndic("शक्ति", punjabi = false))
        assertEquals("shakti", romanizeIndic("शक्\u200dति", punjabi = false))
    }

    @Test
    fun punjabiVowelSignsAddakAndRraFormSyllables() {
        assertEquals("laung laachii", romanizeIndic("ਲੌਂਗ ਲਾਚੀ", punjabi = true))
        assertEquals("ikk kurii", romanizeIndic("ਇੱਕ ਕੁੜੀ", punjabi = true))
        assertEquals("pakkaa", romanizeIndic("ਪੱਕਾ", punjabi = true))
    }

    @Test
    fun devanagariNuktaFormsHaveTheSameReading() {
        val composed = "क़ ख़ ग़ ज़ ड़ ढ़ फ़ य़ ऩ ऱ ऴ"
        val decomposed = "क़ ख़ ग़ ज़ ड़ ढ़ फ़ य़ ऩ ऱ ऴ"
        assertEquals("qa kha gha za ra rha fa ya na ra la", romanizeIndic(composed, punjabi = false))
        assertEquals(romanizeIndic(composed, punjabi = false), romanizeIndic(decomposed, punjabi = false))
        assertEquals("qilaa", romanizeIndic("क़िला", punjabi = false))
    }

    @Test
    fun gurmukhiNuktaFormsHaveTheSameReading() {
        val composed = "ਲ਼ ਸ਼ ਖ਼ ਗ਼ ਜ਼ ਫ਼"
        val decomposed = "ਲ਼ ਸ਼ ਖ਼ ਗ਼ ਜ਼ ਫ਼"
        assertEquals("la sha kha gha za fa", romanizeIndic(composed, punjabi = true))
        assertEquals(romanizeIndic(composed, punjabi = true), romanizeIndic(decomposed, punjabi = true))
        assertEquals("shaam", romanizeIndic("ਸ਼ਾਮ", punjabi = true))
    }

    @Test
    fun indicFinalSchwaHandlingPreservesWrittenVowelsAndOtherText() {
        assertEquals("ka kam kaa ki", romanizeIndic("क कम का कि", punjabi = false))
        assertEquals("Hello 1.2, tum hii ho!", romanizeIndic("Hello 1.2, तुम ही हो!", punjabi = false))
        assertEquals("तुम hii", romanizeIndic("तुम ਹੀ", punjabi = true))
    }

    @Test
    fun thaiToneAndShorteningMarksDoNotInterruptVowels() {
        assertEquals("kao", romanizeThai("เก่า"))
        assertEquals("kaeo", romanizeThai("แก้ว"))
        assertEquals("pen", romanizeThai("เป็น"))
        assertEquals(romanizeThai("เสียง"), romanizeThai("เสี่ยง"))
    }

    @Test
    fun thaiSaraAmAcceptsItsDecomposedSpelling() {
        assertEquals("kam", romanizeThai("กำ"))
        assertEquals(romanizeThai("กำ"), romanizeThai("กํา"))
        assertEquals(romanizeThai("น้ำ"), romanizeThai("นํ้า"))
    }

    @Test
    fun thaiShortOpenVowelsDoNotConsumeTheNextOnset() {
        assertEquals("ko sa mui", romanizeThai("เกาะสมุย"))
        assertEquals("loi krathong", romanizeThai("ลอยกระทง"))
        assertEquals("kradan", romanizeThai("กระดาน"))
    }

    @Test
    fun arabicWrittenVowelsOverrideInferredPrefixesAndSuffixes() {
        assertEquals("bahibbak", romanizeArabic("بَحِبَّك"))
        assertEquals("bihubbiki", romanizeArabic("بِحُبِّكِ"))
    }

    @Test
    fun arabicHamzaFormsHaveTheSameReading() {
        assertEquals("uhibbuk", romanizeArabic("أحبك"))
        assertEquals(romanizeArabic("أحبك"), romanizeArabic("ا\u0654حبك"))
        assertEquals(romanizeArabic("أَحِبُّكَ"), romanizeArabic("اَ\u0654حِبُّكَ"))
        for ((composed, decomposed) in listOf("إ" to "ا\u0655", "آ" to "ا\u0653", "ؤ" to "و\u0654", "ئ" to "ي\u0654")) {
            assertEquals(romanizeArabic(composed), romanizeArabic(decomposed))
        }
    }

    @Test
    fun arabicPunctuationEndsWordsAndPreservesLatinPunctuation() {
        assertEquals("habibi، ya", romanizeArabic("حبيبي، يا"))
        assertEquals("habibi؟", romanizeArabic("حبيبي؟"))
        assertEquals("Habibi 1.2 habibi", romanizeArabic("Habibi 1.2 حبيبي"))
        assertEquals("Hello ! habibi", romanizeArabic("Hello ! حبيبي"))
    }
}
