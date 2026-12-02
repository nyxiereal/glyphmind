/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 */

package meow.nyx.glyphmind

private val indicConsonants: Map<Char, String>
    get() = DataTables.chars("Indic.indicConsonants")

private val indicNuktaConsonants: Map<Char, String>
    get() = DataTables.chars("Indic.indicNuktaConsonants")

private val indicIndependentVowels: Map<Char, String>
    get() = DataTables.chars("Indic.indicIndependentVowels")

private val indicVowelSigns: Map<Char, String>
    get() = DataTables.chars("Indic.indicVowelSigns")

internal fun romanizeIndic(
    text: String,
    punjabi: Boolean,
): String {
    if (!DataTables.isReady) return text
    val scriptBase = if (punjabi) 0x0a00 else 0x0900

    // Both Unicode blocks align their shared letters and vowel signs at the same offsets.
    fun letterAt(index: Int): Char? {
        val ch = text.getOrNull(index) ?: return null
        return if (ch.code in scriptBase..scriptBase + 0x7f) (ch.code - scriptBase + 0x0900).toChar() else null
    }

    val out = StringBuilder(text.length * 2)
    var index = 0
    var wordHasVowel = false
    var doubleNextConsonant = false
    while (index < text.length) {
        val letter = letterAt(index)
        var consonant = indicConsonants[letter]
        if (consonant != null) {
            var next = index + 1
            if (letterAt(next) == '़') {
                consonant = if (punjabi && letter == 'स') "sh" else indicNuktaConsonants[letter] ?: consonant
                next++
            }
            if (doubleNextConsonant) out.append(consonant.first())
            doubleNextConsonant = false
            out.append(consonant)

            val following = letterAt(next)
            val vowel =
                when {
                    following == '्' -> {
                        next++
                        if (text.getOrNull(next) == '\u200c' || text.getOrNull(next) == '\u200d') next++
                        ""
                    }

                    following in indicVowelSigns -> {
                        indicVowelSigns.getValue(following!!).also { next++ }
                    }

                    // shortcut: drop a final schwa after an earlier vowel; Sanskrit retention and internal deletion need a dictionary.
                    wordHasVowel && following !in indicConsonants && following !in indicIndependentVowels &&
                        following != 'ं' && following != 'ँ' && following != 'ः' && !(punjabi && following == '॰') -> {
                        ""
                    }

                    else -> {
                        "a"
                    }
                }
            out.append(vowel)
            if (vowel.isNotEmpty()) wordHasVowel = true
            index = next
            continue
        }

        val independentVowel = indicIndependentVowels[letter]
        when {
            independentVowel != null -> {
                out.append(independentVowel)
                wordHasVowel = true
            }

            punjabi && letter == 'ॱ' -> {
                doubleNextConsonant = true
            }

            // Addak doubles the next consonant.
            letter == 'ं' || letter == 'ँ' || (punjabi && letter == '॰') -> {
                out.append('n')
            }

            letter == 'ः' -> {
                out.append('h')
            }

            letter in indicVowelSigns -> {
                out.append(indicVowelSigns.getValue(letter!!))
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
