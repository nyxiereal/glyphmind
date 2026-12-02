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
        assertTrue(correct.toDouble() / heldout.size >= 0.80, "$correct / ${heldout.size}")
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
        assertEquals(0.594930f, result.confidence, 0.00001f)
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
        assertEquals("zh", LanguageDetector.detect("好一朵美丽的茉莉花 芬芳美丽满枝桠").language)
    }

    @Test
    fun sharesCountLettersAndPreserveLineOrder() {
        val lines = listOf("あいうえお", "가나다", "123")
        assertEquals(listOf("ja", "ko", "unknown"), LanguageDetector.detectLines(lines).map { it.language })
        assertEquals(mapOf("ja" to 0.625f, "ko" to 0.375f), LanguageDetector.languageShare(lines))
    }
}
