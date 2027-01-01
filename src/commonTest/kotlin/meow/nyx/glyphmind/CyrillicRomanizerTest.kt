// Metrolist Project (C) 2026. GPL-3.0-only. See NOTICE.md.
package meow.nyx.glyphmind

import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CyrillicRomanizerTest {
    @BeforeTest
    fun installDictionaries() = prepareTestDictionaries()

    private suspend fun checkReading(
        language: String,
        text: String,
        expected: String,
    ) {
        assertEquals(expected, testRomanizer.romanize(text, text, setOf(language), false), "$language: $text")
    }

    @Test
    fun russianEUsesThePrecedingLetter() =
        runTest {
            checkReading("Russian", "Если море, её небо", "Yesli more, yeyo nebo")
            checkReading("Russian", "моё счастье, съезд", "moyo schastye, syezd")
            checkReading("Russian", "поезд, поёт, поэт", "poyezd, poyot, poet")
            checkReading("Russian", "ЕСТЬ! е-еле, ле\u0301то", "YEST! ye-yele, le\u0301to")
            checkReading("Russian", "Е\u0301СТЬ, РЕ\u0301ЧЬ, DJЕлена", "YE\u0301ST, RE\u0301CH, DJYelena")
        }

    @Test
    fun timedSyllablesUseTheWholeWordForE() =
        runTest {
            val words =
                listOf("мо", "ре", "по", "езд").mapIndexed { i, part ->
                    WordTimestamp(part, i.toDouble(), i + 0.5, hasTrailingSpace = i == 1)
                }
            val text = "море поезд"
            val result = testRomanizer.romanizeWords(text, text, words, setOf("Russian"), false)
            assertEquals("more poyezd", result?.first)
            assertEquals(listOf("mo", "re", "po", "yezd"), result?.second?.map { it.text })
        }

    @Test
    fun belarusianERetainsItsGlideAfterShortUAndApostrophes() =
        runTest {
            checkReading("Belarusian", "Еду ў лес, мае надзеі", "Yedu w les, maye nadzei")
            checkReading("Belarusian", "Заслаўе, аб’ект", "Zaslawye, ab’yekt")
            checkReading("Ukrainian", "Ера, моє небо", "Era, moye nebo")
        }

    @Test
    fun ukrainianZghAndZhRemainDistinct() =
        runTest {
            checkReading("Ukrainian", "Згода, розгін, ЖИТТЯ, ЗГАДАЙ", "Zghoda, rozghin, ZHYTTYA, ZGHADAY")
            checkReading("Ukrainian", "з гори, ґанок", "z hory, ganok")
            checkReading("Russian", "Жизнь, взгляд", "Zhizn, vzglyad")
        }

    @Test
    fun southSlavicLettersUseTheirOwnAlphabet() =
        runTest {
            checkReading("Serbian", "Хвала, Џез, ЉУБАВ", "Hvala, Džez, LJUBAV")
            checkReading("Bulgarian", "Хубава, щастие", "Hubava, shtastie")
            checkReading("Macedonian", "Охрид, ѕвезда, Џез, ЏЕБ", "Ohrid, dzvezda, Dzhez, DZHEB")
            checkReading("Macedonian", "Сѐ, се\u0300, СЀ, СЕ\u0300", "Se, se, SE, SE")
            checkReading("Russian", "Холод", "Kholod")
        }

    @Test
    fun kyrgyzZheUsesJWithoutChangingOtherDigraphs() =
        runTest {
            checkReading("Kyrgyz", "Жүрөгүм, жаңы жыл", "Jürögüm, jangy jyl")
            checkReading("Kyrgyz", "Бишкек, Чүй", "Bishkek, Chüy")
        }
}
