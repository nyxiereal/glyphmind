/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 */

package meow.nyx.glyphmind

private val indicConsonants =
    mapOf(
        'क' to "k",
        'ख' to "kh",
        'ग' to "g",
        'घ' to "gh",
        'ङ' to "ng",
        'च' to "ch",
        'छ' to "chh",
        'ज' to "j",
        'झ' to "jh",
        'ञ' to "ny",
        'ट' to "t",
        'ठ' to "th",
        'ड' to "d",
        'ढ' to "dh",
        'ण' to "n",
        'त' to "t",
        'थ' to "th",
        'द' to "d",
        'ध' to "dh",
        'न' to "n",
        'ऩ' to "n",
        'प' to "p",
        'फ' to "ph",
        'ब' to "b",
        'भ' to "bh",
        'म' to "m",
        'य' to "y",
        'र' to "r",
        'ऱ' to "r",
        'ल' to "l",
        'ळ' to "l",
        'ऴ' to "l",
        'व' to "v",
        'श' to "sh",
        'ष' to "sh",
        'स' to "s",
        'ह' to "h",
        'क़' to "q",
        'ख़' to "kh",
        'ग़' to "gh",
        'ज़' to "z",
        'ड़' to "r",
        'ढ़' to "rh",
        'फ़' to "f",
        'य़' to "y",
    )

private val indicNuktaConsonants =
    mapOf('क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z", 'ड' to "r", 'ढ' to "rh", 'फ' to "f")

private val indicIndependentVowels =
    mapOf(
        'अ' to "a",
        'आ' to "aa",
        'इ' to "i",
        'ई' to "ii",
        'उ' to "u",
        'ऊ' to "uu",
        'ऋ' to "ri",
        'ॠ' to "rii",
        'ऌ' to "li",
        'ॡ' to "lii",
        'ऍ' to "e",
        'ऎ' to "e",
        'ए' to "e",
        'ऐ' to "ai",
        'ऑ' to "o",
        'ऒ' to "o",
        'ओ' to "o",
        'औ' to "au",
    )

private val indicVowelSigns =
    mapOf(
        'ा' to "aa",
        'ि' to "i",
        'ी' to "ii",
        'ु' to "u",
        'ू' to "uu",
        'ृ' to "ri",
        'ॄ' to "rii",
        'ॢ' to "li",
        'ॣ' to "lii",
        'ॅ' to "e",
        'ॆ' to "e",
        'े' to "e",
        'ै' to "ai",
        'ॉ' to "o",
        'ॊ' to "o",
        'ो' to "o",
        'ौ' to "au",
    )

internal fun romanizeIndic(
    text: String,
    punjabi: Boolean,
): String {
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
