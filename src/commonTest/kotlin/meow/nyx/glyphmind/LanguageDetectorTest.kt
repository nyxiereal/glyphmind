package meow.nyx.glyphmind

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LanguageDetectorTest {
    @BeforeTest
    fun prepareCoreData() = prepareTestDictionaries()

    @Test
    fun heldoutAccuracy() {
        val correct = heldout.count { (language, text) -> LanguageDetector.detect(text).language == language }
        assertTrue(correct.toDouble() / heldout.size >= 0.94, "$correct / ${heldout.size}")
    }

    @Test
    fun emptyAndUncertainLinesNeverDefaultToEnglish() {
        for (text in listOf("", "123 🎵!?", "x")) assertEquals("unknown", LanguageDetector.detect(text).language, text)
        assertEquals(emptyMap(), LanguageDetector.languageShare(listOf("...", "")))
    }

    @Test
    fun mixedPassagesRequireConfidentShortWindows() {
        assertFalse(LanguageDetector.hasForeignPassage("Eu quero cantar esta canção", "pt-BR"))
        assertTrue(LanguageDetector.hasForeignPassage("I will remember this song forever 忘れない", "en"))
        assertTrue(LanguageDetector.hasForeignPassage("Je garde cette chanson dans mon cœur I will remember you", "fr"))
    }

    @Test
    fun monolingualSongsDoNotAcquireForeignPassagesFromOneShortWindow() {
        for (text in listOf("Like a diamond in the sky", "My Bonnie lies over the ocean")) {
            assertFalse(LanguageDetector.hasForeignPassage(text, "en"), text)
        }
        assertFalse(LanguageDetector.hasForeignPassage("Ще не вмерла України і слава, і воля", "uk"))
        assertTrue(LanguageDetector.hasForeignPassage("Je garde cette chanson dans mon cœur\nI will remember you", "fr"))
    }

    @Test
    fun shortSameScriptLinesRequireCorroboration() {
        val text = "Au clair de la lune,\nMon ami Pierrot,\nPrête-moi ta plume\nPour écrire un mot."
        assertEquals("fr", LanguageDetector.detect(text).language)
        assertFalse(LanguageDetector.hasForeignPassage(text, "fr"))
        assertFalse(LanguageDetector.hasForeignPassage(text.replace('\n', ' '), "fr"))
        assertTrue(LanguageDetector.hasForeignPassage("Je garde cette chanson dans mon cœur\nI will remember you", "fr"))
    }

    @Test
    fun supplementaryLettersKeepTheirSharesAndPythonFeatures() {
        val shares = LanguageDetector.languageShare(listOf("Amazing grace how sweet the sound", "𠀀𠀁"))
        assertEquals(28f / 30f, shares["en"])
        assertEquals(2f / 30f, shares["unknown"])
        assertEquals(mapOf("unknown" to 1f), LanguageDetector.languageShare(listOf("𠀀𠀁")))
        val result = LanguageDetector.detect("𠮷野家")
        assertEquals("ja", result.language)
        assertEquals(0.9631106f, result.confidence, 0.00001f)
        assertEquals(emptyMap(), LanguageDetector.languageShare(listOf("😀🎵🧡𝄞")))
    }

    @Test
    fun detectsShortForeignScriptRuns() {
        for (passage in listOf("너를", "愛你", "ヤー")) {
            assertTrue(LanguageDetector.hasForeignPassage("How I wonder what you are $passage", "en"), passage)
        }
    }

    @Test
    fun uppercaseTurkishAndHalfwidthKanaFollowTheirTrainingScripts() {
        assertEquals("tr", LanguageDetector.detect("O SINAVI GEÇTİ Mİ?").language)
        assertEquals("ja", LanguageDetector.detect("ｻｸﾗ ｻｸﾗ").language)
    }

    @Test
    fun sharedChineseCharactersCanIdentifyTheLanguageWithoutAWritingSystem() {
        assertEquals("zh", LanguageDetector.detect("你好").language)
        assertEquals("zh", LanguageDetector.detect("你好世界").language)
        assertEquals("zh-Hans", LanguageDetector.detect("好一朵美丽的茉莉花 芬芳美丽满枝桠").language)
    }

    @Test
    fun chineseScriptFollowsDistinctCharacters() {
        assertEquals("zh-Hans", LanguageDetector.detect("我爱你").language)
        assertEquals("zh-Hant", LanguageDetector.detect("我愛你").language)
        assertEquals("zh", LanguageDetector.detect("我爱你我愛你").language)
        assertEquals("ja", LanguageDetector.detect("東京").language)
    }

    @Test
    fun fullwidthLatinAndWordBoundariesMatchPlainText() {
        val plain = LanguageDetector.detect("I will remember you")
        assertEquals("en", plain.language)
        assertEquals(plain, LanguageDetector.detect("Ｉ ｗｉｌｌ ｒｅｍｅｍｂｅｒ ｙｏｕ"))
        assertEquals(plain, LanguageDetector.detect("I... will! remember, you"))
    }

    @Test
    fun shortRelatedLanguageWindowsNeedIndependentEvidence() {
        assertFalse(LanguageDetector.hasForeignPassage("Di mana kau berada sekarang", "id"))
        assertFalse(LanguageDetector.hasForeignPassage("Jeg kan ikke leve uten deg", "nb"))
        assertTrue(LanguageDetector.hasForeignPassage("Jeg kan ikke leve uden dig", "nb"))
        assertTrue(LanguageDetector.hasForeignPassage("Jeg elsker deg mer enn du vet\nJeg kan ikke leve uden dig", "nb"))
    }

    @Test
    fun shortRefrainsDoNotTriggerTranslation() {
        for (text in listOf(
            "Oh, oh OH!",
            "ooh ooh ooh",
            "oh yeah",
            "da da da",
            "la la la",
            "boom boom boom",
            "hello hello",
            "baby baby baby",
        )) {
            assertEquals("unknown", LanguageDetector.detect(text).language, text)
            assertFalse(LanguageDetector.hasForeignPassage(text, "en"), text)
        }
        assertEquals("unknown", LanguageDetector.detect("永遠 love").language)
        assertEquals("en", LanguageDetector.detect("Oh, I will remember you").language)
    }

    @Test
    fun sharedScriptsAndDistinctWords() {
        assertEquals("sr", LanguageDetector.detect("Uvek ću biti uz tebe").language)
        assertEquals("sr", LanguageDetector.detect("Увек ћу бити уз тебе").language)
        assertEquals("nb", LanguageDetector.detect("Jeg elsker deg").language)
        assertEquals("da", LanguageDetector.detect("Jeg elsker dig").language)
        assertEquals("nn", LanguageDetector.detect("Eg elskar deg").language)
        assertEquals("id", LanguageDetector.detect("Aku bisa melihat").language)
        assertEquals("ms", LanguageDetector.detect("Saya mahu pulang").language)
    }

    @Test
    fun sharesCountLettersAndPreserveLineOrder() {
        val lines = listOf("あいうえお", "가나다", "123")
        assertEquals(listOf("ja", "ko", "unknown"), LanguageDetector.detectLines(lines).map { it.language })
        assertEquals(mapOf("ja" to 0.625f, "ko" to 0.375f), LanguageDetector.languageShare(lines))
    }
}
