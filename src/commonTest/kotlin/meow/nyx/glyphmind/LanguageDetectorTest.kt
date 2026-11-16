package meow.nyx.glyphmind

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LanguageDetectorTest {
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
    fun sharesCountLettersAndPreserveLineOrder() {
        val lines = listOf("あいうえお", "가나다", "123")
        assertEquals(listOf("ja", "ko", "unknown"), LanguageDetector.detectLines(lines).map { it.language })
        assertEquals(mapOf("ja" to 0.625f, "ko" to 0.375f), LanguageDetector.languageShare(lines))
    }
}
