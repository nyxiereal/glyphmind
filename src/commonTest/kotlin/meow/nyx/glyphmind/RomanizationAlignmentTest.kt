// SPDX-License-Identifier: GPL-3.0-only
package meow.nyx.glyphmind

import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class RomanizationAlignmentTest {
    @BeforeTest
    fun prepareDictionaries() = prepareTestDictionaries()

    @Test
    fun silentIndicMarksDoNotTakeTheNextConsonantOrDuplicateSpaces() =
        runTest {
            checkAlignment("Hindi", "क|् |क|्", "k| |k|")
            checkAlignment("Hindi", "क|्|ष|ि", "k||sh|i")
            checkAlignment("Hindi", "क|़|ि", "q||i")
            checkAlignment("Hindi", "म|ै|ं", "m|ai|n")
            checkAlignment("Punjabi", "ਪ|੍|ਰ|ੇ|ਮ", "p||r|e|m")
        }

    @Test
    fun conjoiningJamoKeepTheVowelAndCodaOnTheirTimestamps() =
        runTest {
            checkAlignment("Korean", "ᄋ|ᅡ", "|a")
            checkAlignment("Korean", "ᄋ|ᅡ|ᆫ|ᄂ|ᅧ|ᆼ", "|a|n|n|yeo|ng")
            checkAlignment("Korean", "ᄋ|ᅡ |가", "|a |ga")
        }

    @Test
    fun smallTsuDoesNotRepeatVowelsOrStealTheFollowingSyllable() =
        runTest {
            checkAlignment("Japanese", "っ|あ", "|a")
            checkAlignment("Japanese", "あ|っ|あ", "a||a")
            checkAlignment("Japanese", "い|っ|ち|ゃ|う", "i|t|ch|a|u")
            checkAlignment("Japanese", "い|ー |よ", "ii| |yo")
        }

    @Test
    fun preservesDisabledTextAndEmptyTimestampsAroundAShortReading() =
        runTest {
            checkAlignment("Korean", "さくら ||ᄋ|ᅡ|", "さくら |||a|")
            checkAlignment("Russian", "д|е|н|ь |и |н|о|ч|ь", "d|e|n| |i |n|o|ch|")
        }

    @Test
    fun emptyGuidesKeepTheWholeReadingOnlyOnce() {
        val words = listOf(WordTimestamp("", 0.0, 0.1), WordTimestamp("あ", 0.1, 0.5))
        assertEquals(listOf("", "a"), testRomanizer.alignRomanizationAnchors("a", listOf("", ""), words))
        assertEquals(listOf("", ""), testRomanizer.alignRomanizationAnchors("", listOf("", "a"), words))
    }

    private suspend fun checkAlignment(
        language: String,
        source: String,
        expected: String,
    ) {
        val words =
            source.split('|').mapIndexed { i, chunk ->
                WordTimestamp(chunk.trimEnd(), i.toDouble(), i + 0.75, chunk.endsWith(' '), isBackground = i % 2 == 1, isLineTimed = i == 0)
            }
        val text = source.replace("|", "")
        val result = assertNotNull(testRomanizer.romanizeWords(text, text, words, setOf(language), false))
        val readings = expected.split('|')
        assertEquals(expected.replace("|", ""), result.first, source)
        assertEquals(words.mapIndexed { i, word -> word.copy(text = readings[i].trimEnd()) }, result.second, source)
    }
}
