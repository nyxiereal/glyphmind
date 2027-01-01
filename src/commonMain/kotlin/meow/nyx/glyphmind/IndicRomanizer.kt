/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 */

package meow.nyx.glyphmind

internal fun romanizeIndic(
    text: String,
    punjabi: Boolean,
): String {
    if (!DataTables.isReady) return text
    val consonants = DataTables.chars("Indic.indicConsonants")
    val nuktaConsonants = DataTables.chars("Indic.indicNuktaConsonants")
    val independentVowels = DataTables.chars("Indic.indicIndependentVowels")
    val vowelSigns = DataTables.chars("Indic.indicVowelSigns")
    val scriptBase = if (punjabi) 0x0a00 else 0x0900

    // Both Unicode blocks align their shared letters and vowel signs at the same offsets.
    fun letterAt(index: Int): Char? {
        val ch = text.getOrNull(index) ?: return null
        return if (ch.code in scriptBase..scriptBase + 0x7f) (ch.code - scriptBase + 0x0900).toChar() else null
    }

    fun isJoiner(index: Int): Boolean = text.getOrNull(index) == '\u200c' || text.getOrNull(index) == '\u200d'

    fun afterVirama(index: Int): Int = if (isJoiner(index + 1)) index + 2 else index + 1

    fun afterConsonant(index: Int): Int = if (letterAt(index + 1) == '़') index + 2 else index + 1

    fun isNasal(letter: Char?): Boolean = letter == 'ं' || letter == 'ँ' || (punjabi && letter == '॰')

    // Resolve the right syllable first so deleting a schwa never forces two adjacent deletions.
    val hasVowel = BooleanArray(text.length)
    var explicitFinalVirama = false
    for (index in text.indices.reversed()) {
        val letter = letterAt(index)
        if (letter == null || letter !in consonants) {
            // A word ending in a written virama often follows Sanskrit pronunciation, as in मातरम्.
            if (letter == '्') {
                if (letterAt(afterVirama(index)) !in consonants) explicitFinalVirama = true
            } else if (explicitFinalVirama && !isJoiner(index) && letter != '़' &&
                !isNasal(letter) && letter !in vowelSigns && letter !in independentVowels
            ) {
                explicitFinalVirama = false
            }
            continue
        }
        val next = afterConsonant(index)
        val following = letterAt(next)
        val previous = letterAt(if (isJoiner(index - 1)) index - 2 else index - 1)
        val bePrefix =
            text.startsWith("बे", index - 2) && letterAt(index - 3) == null &&
                letter != 'च' && letter != 'ल' && !text.startsWith("हतर", index)
        val afterPrefix = !punjabi && (bePrefix || text.startsWith("इंद्र", index - 5))
        val afterNasal =
            letter in 'क'..'म' && (previous == 'ं' || (punjabi && previous == '॰' && following != null && following !in "यरलव"))
        hasVowel[index] =
            when {
                following == '्' -> false
                explicitFinalVirama -> true
                following in vowelSigns || following in independentVowels -> true
                isNasal(following) || following == 'ः' || (punjabi && following == 'ॱ') -> true
                !punjabi && letter == 'य' && previous != null && previous in "िीृुूइईऋउऊ" -> true
                !punjabi && previous == '्' && letter in "यरलवञ" -> true
                following in consonants -> previous == '्' || afterPrefix || afterNasal || !hasVowel[next]
                else -> false
            }
    }

    val out = StringBuilder(text.length * 2)
    var index = 0
    var wordHasVowel = false
    var doubleNextConsonant = false
    while (index < text.length) {
        val letter = letterAt(index)
        var consonant = consonants[letter]
        if (consonant != null) {
            var next = afterConsonant(index)
            if (next == index + 2) {
                consonant = if (punjabi && letter == 'स') "sh" else nuktaConsonants[letter] ?: consonant
            } else if (!punjabi && letter == 'ज' && letterAt(next) == '्') {
                val second = afterVirama(next)
                if (letterAt(second) == 'ञ') {
                    consonant = "gy"
                    index = second
                    next = afterConsonant(index)
                }
            }
            if (doubleNextConsonant) out.append(consonant.first())
            doubleNextConsonant = false
            out.append(consonant)

            val following = letterAt(next)
            val vowel =
                when {
                    following == '्' -> {
                        next = afterVirama(next)
                        ""
                    }

                    following in vowelSigns -> {
                        vowelSigns.getValue(following!!).also { next++ }
                    }

                    !wordHasVowel || hasVowel[index] -> {
                        "a"
                    }

                    else -> {
                        ""
                    }
                }
            out.append(vowel)
            if (vowel.isNotEmpty()) wordHasVowel = true
            index = next
            continue
        }

        val independentVowel = independentVowels[letter]
        when {
            independentVowel != null -> {
                out.append(independentVowel)
                wordHasVowel = true
            }

            // Addak doubles the next consonant.
            punjabi && letter == 'ॱ' -> {
                doubleNextConsonant = true
            }

            isNasal(letter) -> {
                val next = letterAt(index + 1)
                // Hindi chandrabindu marks a nasal vowel even before a labial, as in साँप.
                val labial = next != null && next in "पफबभमफ़"
                out.append(if (labial && (punjabi || letter != 'ँ')) 'm' else 'n')
            }

            letter == 'ः' -> {
                out.append('h')
            }

            letter in vowelSigns -> {
                out.append(vowelSigns.getValue(letter!!))
                wordHasVowel = true
            }

            letter == '्' -> {}

            else -> {
                out.append(text[index])
                wordHasVowel = false
                doubleNextConsonant = false
            }
        }
        index++
    }
    return out.toString()
}
