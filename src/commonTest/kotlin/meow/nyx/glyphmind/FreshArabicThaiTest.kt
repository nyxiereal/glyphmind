/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 */

package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FreshArabicThaiTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun medialHamzaDoesNotLengthenThePreviousVowel() {
        for ((word, expected) in listOf("سَأَلَ" to "sa'ala", "مَسْأَلَة" to "mas'alah", "فَإِنَّ" to "fa'inna")) {
            assertEquals(expected, romanizeArabic(word), word)
            val decomposed = word.replace("أ", "ا\u0654").replace("إ", "ا\u0655")
            assertEquals(expected, romanizeArabic(decomposed), decomposed)
        }
    }

    @Test
    fun writtenWawVowelsOverrideLengthening() {
        for ((word, expected) in listOf("هُوَ" to "huwa", "دُوَل" to "duwal", "هُوِيَّة" to "huwiyyah")) {
            assertEquals(expected, romanizeArabic(word), word)
        }
        assertEquals("quul", romanizeArabic("قُول"))
        assertEquals("qaala", romanizeArabic("قَالَ"))
    }

    @Test
    fun writtenTaMarbutaEndingsKeepTheirConsonant() {
        assertEquals("shajaratan", romanizeArabic("شَجَرَةً"))
        assertEquals("rahmatun", romanizeArabic("رَحْمَةٌ"))
        assertEquals("kalimatun", romanizeArabic("كَلِمَةٌ"))
    }

    @Test
    fun arabicPreservesForeignWhitespace() {
        assertEquals("Café  😀 habibi", romanizeArabic("Café  😀 حبيبي"))
        assertEquals(" \thabibi\nCafé\t  😀 ", romanizeArabic(" \tحبيبي\nCafé\t  😀 "))
        assertEquals("Café\n\t  😀", romanizeArabic("Café\n\t  😀"))
    }

    @Test
    fun thaiPreservesForeignWhitespace() {
        assertEquals("Hello kao\nCafé\t  😀", romanizeThai("Hello เก่า\nCafé\t  😀"))
        assertEquals(" \tkao\n\t  kao ", romanizeThai(" \tเก่า\n\t  เก่า "))
        assertEquals("Café\n\t  😀", romanizeThai("Café\n\t  😀"))
    }

    @Test
    fun leadingThaiVowelsLeaveTheNextVowelBearingOnset() {
        assertEquals("we la", romanizeThai("เวลา"))
    }

    @Test
    fun thaiShortOeVowelsLeaveTheNextOnset() {
        assertEquals("choe kan", romanizeThai("เจอะกัน"))
        assertEquals("yoe mak", romanizeThai("เยอะมาก"))
    }

    @Test
    fun thaiUeConsumesItsSilentCarrier() {
        assertEquals("mue", romanizeThai("มือ"))
        assertEquals("khue", romanizeThai("คือ"))
        assertEquals("chue", romanizeThai("ชื่อ"))
    }

    @Test
    fun thaiFinalYoYakCompletesTheDiphthong() {
        assertEquals("khoei", romanizeThai("เคย"))
        assertEquals("loei", romanizeThai("เลย"))
        assertEquals("koi", romanizeThai("โกย"))
        assertEquals("kueai", romanizeThai("เกือย"))
        assertEquals("khoei ma", romanizeThai("เคยมา"))
    }

    @Test
    fun thaiShortUaIsConsumedOnce() {
        assertEquals("kua", romanizeThai("กัวะ"))
    }

    @Test
    fun thaiSyllabicLettersHaveNoInherentVowel() {
        assertEquals("rue", romanizeThai("ฤ"))
        assertEquals("rue", romanizeThai("ฤๅ"))
        assertEquals("lue", romanizeThai("ฦ"))
        assertEquals("lue", romanizeThai("ฦๅ"))
    }
}
