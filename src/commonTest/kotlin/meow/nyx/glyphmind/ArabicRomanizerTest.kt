/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 */

package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ArabicRomanizerTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun markedArticlesAssimilateSunLettersOnce() {
        assertEquals("ash-shamsu", romanizeArabic("اَلشَّمْسُ"))
        assertEquals("ash-shamsu", romanizeArabic("ٱلشَّمْسُ"))
        assertEquals("bish-shamsi", romanizeArabic("بِالشَّمْسِ"))
        assertEquals("lish-shamsi", romanizeArabic("لِلشَّمْسِ"))
        assertEquals("wal-qamaru", romanizeArabic("وَالْقَمَرُ"))
        assertEquals("lil-qamari", romanizeArabic("لِلْقَمَرِ"))
        assertEquals("al-hubbu", romanizeArabic("اَلْحُبُّ"))
    }

    @Test
    fun stemVowelsRuleOutArticlePrefixes() {
        assertEquals("waalidii", romanizeArabic("وَالِدِي"))
        assertEquals("iltaqaa", romanizeArabic("اِلْتَقَى"))
    }

    @Test
    fun distinguishesGlidesFromLongVowels() {
        assertEquals("bayt layl ayn", romanizeArabic("بَيْت لَيْل عَيْن"))
        assertEquals("kayfa", romanizeArabic("كَيْفَ"))
        assertEquals("hayy", romanizeArabic("حَيّ"))
        assertEquals("aynii", romanizeArabic("عَيْنِي"))
        assertEquals("habiibii", romanizeArabic("حَبِيبِي"))
        assertEquals("sawt", romanizeArabic("صَوْت"))
        assertEquals("uulaa", romanizeArabic("أُولَى"))
    }

    @Test
    fun pluralWawHasASilentFinalAlif() {
        assertEquals("qaaluu", romanizeArabic("قَالُوا"))
        assertEquals("da'aw", romanizeArabic("دَعَوْا"))
        assertEquals("nawaa", romanizeArabic("نَوَا"))
        assertEquals("dawaa'", romanizeArabic("دَوَاء"))
    }

    @Test
    fun tanwinCanSitOnEitherSideOfTheFinalAlif() {
        assertEquals("shukran", romanizeArabic("شُكْرًا"))
        assertEquals("shukran", romanizeArabic("شُكْراً"))
        assertEquals("fatan", romanizeArabic("فَتًى"))
        assertEquals("fatan", romanizeArabic("فَتىً"))
        assertEquals("fataa", romanizeArabic("فَتَى"))
    }

    @Test
    fun taMarbutaStopsAtPhraseBoundaries() {
        assertEquals("madiinat as-salam", romanizeArabic("مَدِينَة السلام"))
        assertEquals("madiinah، ya", romanizeArabic("مَدِينَة، يا"))
        assertEquals("madiinah\nya", romanizeArabic("مَدِينَة\nيا"))
        assertEquals("madiinah love ya", romanizeArabic("مَدِينَة love يا"))
    }

    @Test
    fun aSingleMatchingMarkKeepsDictionaryVowels() {
        assertEquals("shukran shukran", romanizeArabic("شكراً شكرًا"))
        assertEquals("hubb hubbak allah", romanizeArabic("حبّ حبّك اللّه"))
        assertEquals("habba", romanizeArabic("حَبَّ"))
        assertEquals("habb", romanizeArabic("حَبّ"))
    }
}
