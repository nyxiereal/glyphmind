// Metrolist Project (C) 2026. GPL-3.0-only. See NOTICE.md.
package meow.nyx.glyphmind

import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SongRegressionTest {
    @BeforeTest
    fun installDictionaries() = prepareTestDictionaries()

    @Test
    fun romanizesSongTitlesAcrossEveryEnabledLanguage() =
        runTest {
            val songs =
                listOf(
                    Triple("Japanese", "さくら さくら", "sakura sakura"),
                    Triple("Japanese", "チェリー", "cherii"),
                    Triple("Japanese", "ジェラシー", "jerashii"),
                    Triple("Japanese", "ヴァイオリン", "vaiorin"),
                    Triple("Chinese", "茉莉花", "mò lì huā"),
                    Triple("Korean", "아리랑", "arirang"),
                    Triple("Korean", "같이 걸을까", "gachi georeulkka"),
                    Triple("Korean", "신라의 달밤", "sillaui dalbam"),
                    Triple("Korean", "강강술래", "ganggangsullae"),
                    Triple("Arabic", "يا حبيبي", "ya habibi"),
                    Triple("Hindi", "तुम ही हो", "tum hii ho"),
                    Triple("Hindi", "वन्दे मातरम्", "vande maataram"),
                    Triple("Punjabi", "ਲੌਂਗ ਲਾਚੀ", "laung laachii"),
                    Triple("Punjabi", "ਇੱਕ ਕੁੜੀ", "ikk kurii"),
                    Triple("Thai", "ลอยกระทง", "loi krathong"),
                    Triple("Russian", "В лесу родилась ёлочка", "V lesu rodilas yolochka"),
                    Triple("Ukrainian", "Щедрик", "Shchedryk"),
                    Triple("Ukrainian", "Гей, соколи", "Hey, sokoly"),
                    Triple("Serbian", "Ђурђевдан", "Đurđevdan"),
                    Triple("Bulgarian", "Щурче", "Shturche"),
                    Triple("Belarusian", "Касіў Ясь канюшыну", "Kasiw Yas kanyushynu"),
                    Triple("Kyrgyz", "Өмүр", "Ömür"),
                    Triple("Macedonian", "Јовано, Јованке", "Jovano, Jovanke"),
                )
            for ((language, text, expected) in songs) {
                assertEquals(expected, testRomanizer.romanize(text, text, setOf(language), false), "$language: $text")
                assertNull(testRomanizer.romanize(text, text, emptySet(), false), text)
                assertNull(testRomanizer.romanize(text, text, setOf("unknown-setting"), false), text)
            }
        }

    @Test
    fun detectsPublicDomainSongPassages() {
        val songs =
            listOf(
                "ja" to "さくら さくら 弥生の空は 見渡す限り",
                "ko" to "아리랑 아리랑 아라리요 아리랑 고개로 넘어간다",
                "zh" to "好一朵美丽的茉莉花 芬芳美丽满枝桠",
                "ru" to "В лесу родилась ёлочка В лесу она росла",
                "uk" to "Щедрик щедрик щедрівочка Прилетіла ластівочка",
                "fr" to "Frère Jacques frère Jacques Dormez-vous dormez-vous",
                "es" to "Para bailar la bamba se necesita una poca de gracia",
                "pl" to "Wlazł kotek na płotek i mruga Ładna to piosenka niedługa",
                "de" to "Alle meine Entchen schwimmen auf dem See",
                "en" to "Twinkle twinkle little star How I wonder what you are",
            )
        for ((language, text) in songs) {
            assertEquals(language, LanguageDetector.detect(text).language.substringBefore('-'), text)
        }
    }

    @Test
    fun convertsAllEnabledScriptRunsAndPreparesBothCjkPacks() =
        runTest {
            for ((text, expected) in listOf(
                "アリラン 아리랑" to "ariran arirang",
                "你好 아리랑" to "nǐ hǎo arirang",
                "حبيبي Катюша" to "habibi Katyusha",
                "तुम ਹੀ" to "tum hii",
                "你好。ありがとう" to "nǐ hǎo。arigatoo",
            )) {
                val languages = setOf("Japanese", "Chinese", "Korean", "Arabic", "Russian", "Hindi", "Punjabi")
                assertEquals(expected, testRomanizer.romanize(text, text, languages, false), text)
            }
            assertEquals(
                setOf(Dictionaries.core, Dictionaries.japanese, Dictionaries.mandarin),
                testRomanizer.requiredDictionaries("你好。ありがとう", setOf("Japanese", "Chinese")),
            )
            assertEquals(setOf(Dictionaries.core, Dictionaries.japanese), testRomanizer.requiredDictionaries("ﾄﾞﾗｲﾌﾗﾜｰ", setOf("Japanese")))
            assertNull(testRomanizer.romanize("ｻｸﾗ", "ｻｸﾗ", emptySet(), false))
            assertEquals("mò lì huā 아리랑", testRomanizer.romanize("茉莉花 아리랑", "茉莉花 아리랑", setOf("Chinese"), false))
        }

    @Test
    fun timedWordsKeepFlagsBlankAnchorsAndSingleSeparators() =
        runTest {
            for ((text, chunks, language, expected) in listOf(
                listOf("さくら さくら", "さくら|さくら", "Japanese", "sakura sakura"),
                listOf("茉莉花", "茉|莉|花", "Chinese", "mò lì huā"),
                listOf("アリラン 아리랑", "アリラン|아리랑", "Japanese,Korean", "ariran arirang"),
            )) {
                val words =
                    chunks.split('|').mapIndexed { i, chunk ->
                        WordTimestamp(
                            chunk,
                            i.toDouble(),
                            i + 0.75,
                            isBackground = i == 1,
                            isLineTimed =
                                i == 0,
                        )
                    }
                val result = assertNotNull(testRomanizer.romanizeWords(text, text, words, language.split(',').toSet(), false))
                assertEquals(expected, result.first, text)
                assertEquals(words, result.second.mapIndexed { i, word -> word.copy(text = words[i].text) }, text)
            }
            val words = listOf("", "", "か").mapIndexed { i, text -> WordTimestamp(text, i.toDouble(), i + 0.5, hasTrailingSpace = false) }
            val result = assertNotNull(testRomanizer.romanizeWords("か", "か", words, setOf("Japanese"), false))
            assertEquals("ka", result.first)
            assertEquals(listOf(words[0], words[1], words[2].copy(text = "ka")), result.second)
        }

    @Test
    fun canonicalKoreanAndCyrillicFormsKeepTheirReadings() =
        runTest {
            assertEquals("arirang", testRomanizer.romanize("아리랑", "아리랑", setOf("Korean"), false))
            val composed = "В лесу родилась ёлочка"
            val decomposed = "В лесу родилась е\u0308лочка"
            assertEquals(
                testRomanizer.romanize(composed, composed, setOf("Russian"), false),
                testRomanizer.romanize(decomposed, decomposed, setOf("Russian"), false),
            )
        }

    @Test
    fun cyrillicByLineUsesTheLineForEveryTimedWord() =
        runTest {
            val line = "В лесу родилась ёлочка"
            val fullText = ("Щедрик щедрик щедрівочка Прилетіла ластівочка\n").repeat(5) + line
            val enabled = setOf("Russian", "Ukrainian")
            assertEquals("V lesu rodylas yolochka", testRomanizer.romanize(fullText, line, enabled, false))
            assertEquals("V lesu rodilas yolochka", testRomanizer.romanize(fullText, line, enabled, true))
            val words = line.split(' ').mapIndexed { i, text -> WordTimestamp(text, i.toDouble(), i + 0.5) }
            assertEquals("V lesu rodilas yolochka", testRomanizer.romanizeWords(fullText, line, words, enabled, true)?.first)
        }

    @Test
    fun timedGuidesUseEachPassagesCjkLanguage() =
        runTest {
            val chinese = "好一朵美丽的茉莉花芬芳美丽满枝桠"
            val text = "さくら 아리랑 $chinese"
            val words = listOf("さくら", "아리랑", chinese).mapIndexed { i, value -> WordTimestamp(value, i.toDouble(), i + 0.75) }
            val result = assertNotNull(testRomanizer.romanizeWords(text, text, words, setOf("Japanese", "Chinese", "Korean"), false))
            assertEquals("sakura", result.second[0].text)
            assertEquals("arirang", result.second[1].text)
            assertEquals(testRomanizer.romanizeMandarin(chinese), result.second[2].text)

            val mixed = "君の 아리랑"
            val context = "我们一起唱歌\n你好世界\n美丽的茉莉花\n$mixed"
            val mixedWords = listOf(WordTimestamp("君", 0.0, 0.5, false), WordTimestamp("の", 0.5, 1.0), WordTimestamp("아리랑", 1.0, 2.0))
            val mixedResult =
                assertNotNull(testRomanizer.romanizeWords(context, mixed, mixedWords, setOf("Japanese", "Chinese", "Korean"), false))
            assertEquals("kimi no arirang", mixedResult.first)
            assertEquals("kimi", mixedResult.second[0].text.trim())
        }

    @Test
    fun legacyJapanesePreparationUsesTheSamePassagesAsRomanization() =
        runTest {
            val text = "東京 아리랑아리랑"
            val languages = setOf("Japanese", "Chinese")
            val romanizer = LyricsRomanizer()
            var preparations = 0
            assertEquals(setOf(Dictionaries.core, Dictionaries.japanese), romanizer.requiredDictionaries(text, languages))
            assertEquals(
                true,
                romanizer.prepareJapaneseRomanizationIfNeeded(text, languages) {
                    preparations++
                    true
                },
            )
            assertEquals(1, preparations)
        }

    @Test
    fun cyrillicCanonicalFormsAndUppercaseDigraphsMatch() =
        runTest {
            for ((language, text, expected) in listOf(
                Triple("Macedonian", "Ѓурѓовден", "Gjurgjovden"),
                Triple("Macedonian", "Г\u0301ург\u0301овден", "Gjurgjovden"),
                Triple("Macedonian", "Ќе се вратам", "Kje se vratam"),
                Triple("Macedonian", "К\u0301е се вратам", "Kje se vratam"),
                Triple("Bulgarian", "Очите ѝ", "Ochite i"),
                Triple("Bulgarian", "Очите и\u0300", "Ochite i"),
                Triple("Russian", "МАРШ ПЛАЧ", "MARSH PLACH"),
                Triple("Macedonian", "НОЌ", "NOKJ"),
            )) {
                assertEquals(expected, testRomanizer.romanize(text, text, setOf(language), false), text)
            }
        }
}
