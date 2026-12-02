// SPDX-License-Identifier: GPL-3.0-only
package meow.nyx.glyphmind

import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class FreshTimingTest {
    @BeforeTest
    fun installDictionaries() = prepareTestDictionaries()

    @Test
    fun mandarinPassageKeepsMandarinGuidesAndAnEmojiAnchor() =
        runTest {
            val words = listOf("你好", "😀", "世界").mapIndexed { i, text -> WordTimestamp(text, i.toDouble(), i + 0.75) }
            val result = assertNotNull(testRomanizer.romanizeWords("你好 😀 世界", "你好 😀 世界", words, setOf("Japanese", "Chinese"), false))
            assertEquals("nǐ hǎo 😀 shì jiè", result.first)
            assertEquals(listOf("nǐ hǎo", "😀", "shì jiè"), result.second.map { it.text })
        }

    @Test
    fun wordsUseTheLinesPassageBoundaries() =
        runTest {
            val words = listOf(WordTimestamp("你好。君", 0.0, 1.0, false), WordTimestamp("の", 1.0, 2.0, false))
            val result = assertNotNull(testRomanizer.romanizeWords("你好。君の", "你好。君の", words, setOf("Japanese", "Chinese"), false))
            assertEquals("nǐ hǎo。kimi no", result.first)
            assertEquals(listOf("nǐ hǎo。kimi ", "no"), result.second.map { it.text })
        }

    @Test
    fun combiningMarksSplitAcrossTimestampsDoNotRestoreBrokenGuides() =
        runTest {
            for (engine in listOf(LyricsRomanizer(), testRomanizer)) {
                for (chunks in listOf(listOf("ウ", "\u3099", "ァ"), listOf("ｳ", "ﾞ", "ｧ"), listOf("ウ", "", "\u3099", "ァ"))) {
                    val text = chunks.joinToString("")
                    val words =
                        chunks.mapIndexed { i, chunk ->
                            WordTimestamp(chunk, i.toDouble(), i + 0.75, false, isBackground = i % 2 == 1, isLineTimed = i == 0)
                        }
                    val result = assertNotNull(engine.romanizeWords(text, text, words, setOf("Japanese"), false))
                    assertEquals("va", result.first, chunks.toString())
                    assertEquals("va", result.second.joinToString("") { it.text }, chunks.toString())
                    assertEquals(words, result.second.mapIndexed { i, word -> word.copy(text = words[i].text) })
                    assertEquals("", result.second[chunks.indexOfLast { it == "\u3099" || it == "ﾞ" }].text)
                }
            }
        }

    @Test
    fun disabledScriptsRemainExactTimedAnchors() =
        runTest {
            val words = listOf("さくら", "아리랑", "茉莉花").mapIndexed { i, text -> WordTimestamp(text, i.toDouble(), i + 0.75) }
            val text = "さくら 아리랑 茉莉花"
            val result = assertNotNull(testRomanizer.romanizeWords(text, text, words, setOf("Chinese"), false))
            assertEquals("さくら 아리랑 mò lì huā", result.first)
            assertEquals(listOf("さくら", "아리랑", "mò lì huā"), result.second.map { it.text })
        }

    @Test
    fun halfwidthSokuonKeepsTheSameTimestampAsFullwidth() =
        runTest {
            for (engine in listOf(LyricsRomanizer(), testRomanizer)) {
                for (chunks in listOf(listOf("わ", "ら", "っ", "て"), listOf("ﾜ", "ﾗ", "ｯ", "ﾃ"))) {
                    val text = chunks.joinToString("")
                    val words = chunks.mapIndexed { i, chunk -> WordTimestamp(chunk, i.toDouble(), i + 0.75, false) }
                    val result = assertNotNull(engine.romanizeWords(text, text, words, setOf("Japanese"), false))
                    assertEquals("waratte", result.first)
                    assertEquals(listOf("wa", "ra", "t", "te"), result.second.map { it.text })
                }
            }
        }
}
