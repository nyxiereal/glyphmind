/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 * Ported from Metrolist; contributors include l6t9. See NOTICE.md and upstream history.
 */

package meow.nyx.glyphmind

private const val MAX_PREFIX_DEPTH = 64

private val sunLetters: Set<Char>
    get() = DataTables.charSet("Arabic.sunLetters")

private val sunLetterRoman: Map<Char, String>
    get() = DataTables.chars("Arabic.sunLetterRoman")

private val consonantRoman: Map<Char, String>
    get() = DataTables.chars("Arabic.consonantRoman")

private val arabicIndicDigits: Map<Char, String>
    get() = DataTables.chars("Arabic.arabicIndicDigits")

private val nounPronounSuffixes: List<Pair<String, String>>
    get() = DataTables.pairs("Arabic.nounPronounSuffixes")

private val fixedEndings: List<Pair<String, String>>
    get() = DataTables.pairs("Arabic.fixedEndings")

private val commonWords: Map<String, String>
    get() = DataTables.map("Arabic.commonWords")

private val diacriticSet: Set<Char>
    get() = DataTables.charSet("Arabic.diacriticSet")

private val vowelMarkSet: Set<Char>
    get() = DataTables.charSet("Arabic.vowelMarkSet")

private fun vowelSound(mark: Char?): String =
    when (mark) {
        '\u064e' -> "a"
        '\u064f' -> "u"
        '\u0650' -> "i"
        '\u064b' -> "an"
        '\u064c' -> "un"
        '\u064d' -> "in"
        '\u0670' -> "aa"
        else -> ""
    }

private val nonPrefixedExceptions: Set<String>
    get() = DataTables.set("Arabic.nonPrefixedExceptions")

private val articlePrefixes: List<Pair<String, String>>
    get() = DataTables.pairs("Arabic.articlePrefixes")
private val alifVowels: Set<Char>
    get() = DataTables.charSet("Arabic.alifVowels")

private val tatweelRegex = Regex("[\u0640]")
private val decomposedHamzaRegex = Regex("([اوي])([\u064b-\u0652\u0670]*)([\u0653-\u0655])")

private fun Char?.isArabicVowelOrAlif(): Boolean = this != null && this in alifVowels

private fun Char?.isConsonant(): Boolean = this != null && this in consonantRoman

private fun isArabicChar(c: Char): Boolean =
    (c in '\u0600'..'\u06ff' || c in '\u0750'..'\u077f' || c in '\u08a0'..'\u08ff') &&
        (c.isLetter() || c.category == CharCategory.NON_SPACING_MARK)

internal fun romanizeArabic(text: String): String {
    if (!DataTables.isReady) return text
    if (text.isBlank()) return text

    val normalized =
        text
            .replace(tatweelRegex, "")
            .replace(decomposedHamzaRegex) { match ->
                val composed =
                    when (match.groupValues[1] + match.groupValues[3]) {
                        "ا\u0653" -> "آ"
                        "ا\u0654" -> "أ"
                        "ا\u0655" -> "إ"
                        "و\u0654" -> "ؤ"
                        "ي\u0654" -> "ئ"
                        else -> return@replace match.value
                    }
                composed + match.groupValues[2]
            }.map { arabicIndicDigits[it] ?: it.toString() }
            .joinToString("")

    val tokens = mutableListOf<String>()
    val sb = StringBuilder()
    var currentIsArabic: Boolean? = null

    for (ch in normalized) {
        val isAr = isArabicChar(ch)
        when {
            currentIsArabic == null -> {
                currentIsArabic = isAr
                sb.append(ch)
            }

            currentIsArabic == isAr -> {
                sb.append(ch)
            }

            else -> {
                tokens.add(sb.toString())
                sb.clear()
                currentIsArabic = isAr
                sb.append(ch)
            }
        }
    }
    if (sb.isNotEmpty()) tokens.add(sb.toString())

    val result = StringBuilder()
    for (i in tokens.indices) {
        val token = tokens[i]
        if (token.any(::isArabicChar)) {
            val hasNextWord = i + 2 < tokens.size && tokens[i + 1].all { it.isWhitespace() && it != '\n' && it != '\r' }
            result.append(romanizeArabicWord(token, hasNextWord))
        } else {
            result.append(token)
        }
    }

    return result.toString()
}

private fun romanizeArabicWord(
    word: String,
    hasNextWord: Boolean,
    depth: Int = 0,
): String {
    if (word.isBlank()) return word

    val cleanWord = word.replace("ـ", "")
    if (depth >= MAX_PREFIX_DEPTH) return romanizeArabicWordBase(cleanWord, hasNextWord)
    val unvoweled = cleanWord.filter { it !in '\u064b'..'\u0652' && it != '\u0670' }

    commonWords[unvoweled]?.let { reading ->
        if (cleanWord == unvoweled) return reading
        // A lone mark can confirm a dictionary reading without supplying the missing vowels.
        if (cleanWord.length == unvoweled.length + 1) {
            if (reading.endsWith("an") && (cleanWord.endsWith("\u064bا") || cleanWord.endsWith("ا\u064b"))) return reading
            val shadda = cleanWord.indexOf('\u0651')
            if (shadda > 0) {
                val sound = consonantRoman[cleanWord[shadda - 1]]
                if (sound != null && sound + sound in reading) return reading
            }
        }
    }

    checkArticleAndPrepositions(cleanWord)?.let { (prefixRom, remainder) ->
        return prefixRom + romanizeArabicWord(remainder, hasNextWord, depth + 1)
    }

    // Written vowels take precedence over guessed prefixes and dictionary readings.
    if (cleanWord.any { it in vowelMarkSet || it == '\u0652' }) {
        return romanizeArabicWordBase(cleanWord, hasNextWord)
    }

    checkSinglePrepositionPrefix(cleanWord, hasNextWord, depth)?.let { return it }

    checkPronounSuffix(unvoweled, cleanWord)?.let { return it }

    if (unvoweled == cleanWord) {
        checkFixedEnding(unvoweled)?.let { return it }
    }

    return romanizeArabicWordBase(cleanWord, hasNextWord)
}

private fun articleEnd(
    word: String,
    prefix: String,
): Int? {
    var i = 0
    for ((index, letter) in prefix.withIndex()) {
        val ch = word.getOrNull(i) ?: return null
        if (ch != letter && !(letter == 'ا' && ch == 'ٱ')) return null
        i++
        // The kasra on the lam in وَالِد rules out the article.
        val expected =
            when {
                index == prefix.lastIndex -> '\u0652'
                index != 0 -> continue
                letter == 'ب' || letter == 'ل' -> '\u0650'
                else -> '\u064e'
            }
        if (word.getOrNull(i) == expected) i++
    }
    return i.takeIf { i < word.length && word[i] in '\u0621'..'\u064a' }
}

private fun checkArticleAndPrepositions(cleanWord: String): Pair<String, String>? {
    for ((pref, prepRom) in articlePrefixes) {
        val start = articleEnd(cleanWord, pref) ?: continue
        val firstChar = cleanWord[start]
        val prefix = prepRom.ifEmpty { "a" }
        if (firstChar !in sunLetters) return "${prefix}l-" to cleanWord.substring(start)

        val sunRom = sunLetterRoman[firstChar] ?: "l"
        var end = start + 1
        while (end < cleanWord.length && cleanWord[end] in diacriticSet) end++
        val marks = cleanWord.substring(start + 1, end).filter { it != '\u0651' }
        return "$prefix$sunRom-" to (firstChar + marks + cleanWord.substring(end))
    }
    return null
}

private fun checkSinglePrepositionPrefix(
    cleanWord: String,
    hasNextWord: Boolean,
    depth: Int,
): String? {
    val lettersOnly = cleanWord.filter { it !in diacriticSet }
    if (lettersOnly.length <= 3) return null
    if (nonPrefixedExceptions.any { lettersOnly.startsWith(it) }) return null

    val first = cleanWord.first()
    val prefRom =
        when (first) {
            'و' -> "wa-"
            'ف' -> "fa-"
            'ب' -> "bi-"
            'ك' -> "ka-"
            else -> return null
        }
    var remainder = cleanWord.substring(1)
    remainder = remainder.dropWhile { it in diacriticSet }
    val unvoweledRemainder = remainder.filter { it !in '\u064b'..'\u0652' && it != '\u0670' }

    commonWords[unvoweledRemainder]?.let { dictHit ->
        return prefRom.removeSuffix("-") + dictHit
    }

    return prefRom + romanizeArabicWord(remainder, hasNextWord, depth + 1)
}

private fun checkPronounSuffix(
    unvoweled: String,
    cleanWord: String,
): String? {
    if (unvoweled != cleanWord) return null
    if (unvoweled.length < 4) return null

    for ((suffix, suffixRom) in nounPronounSuffixes) {
        if (unvoweled.length <= suffix.length + 1) continue
        if (!unvoweled.endsWith(suffix)) continue
        val base = unvoweled.removeSuffix(suffix)

        commonWords[base]?.let { baseRom ->
            return baseRom + suffixRom
        }
        if (base.length >= 2) {
            val baseRom = romanizeArabicWordBase(base, true)
            return baseRom + suffixRom
        }
    }
    return null
}

private fun checkFixedEnding(unvoweled: String): String? {
    for ((ending, endingRom) in fixedEndings) {
        if (unvoweled.length <= ending.length + 1) continue
        if (!unvoweled.endsWith(ending)) continue
        val base = unvoweled.removeSuffix(ending)
        val baseRom = commonWords[base] ?: romanizeArabicWordBase(base, true)
        return baseRom + endingRom
    }
    return null
}

private fun romanizeArabicWordBase(
    word: String,
    hasNextWord: Boolean,
): String {
    val isVoweled = word.any { it in '\u064b'..'\u0652' || it == '\u0670' }
    if (!isVoweled) {
        commonWords[word]?.let { return it }
        return romanizeUnvoweledWord(word, hasNextWord)
    }
    return romanizeVoweledWord(word, hasNextWord)
}

private fun romanizeVoweledWord(
    word: String,
    hasNextWord: Boolean,
): String {
    val sb = StringBuilder()
    var i = 0
    val n = word.length
    var prevLetter: Char? = null
    var prevVowelMark: Char? = null

    while (i < n) {
        val ch = word[i]
        if (ch in diacriticSet) {
            i++
            continue
        }

        var j = i + 1
        var hasShadda = false
        var hasSukun = false
        var vowelMark: Char? = null
        while (j < n && word[j] in diacriticSet) {
            if (word[j] == '\u0651') {
                hasShadda = true
            } else if (word[j] == '\u0652') {
                hasSukun = true
            } else if (word[j] in vowelMarkSet) {
                vowelMark = word[j]
            }
            j++
        }
        val nextLetter = word.getOrNull(j)
        val prev = prevLetter

        val charRom =
            when (ch) {
                'ا', 'أ', 'إ', 'آ', 'ٱ' -> {
                    when {
                        ch == 'آ' -> {
                            "aa"
                        }

                        ch == 'ا' && vowelMark == '\u064b' -> {
                            ""
                        }

                        i == 0 -> {
                            when {
                                vowelMark != null -> ""
                                ch == 'إ' -> "i"
                                else -> "a"
                            }
                        }

                        ch == 'أ' || ch == 'إ' -> {
                            "'"
                        }

                        else -> {
                            when (prevVowelMark) {
                                '\u064b' -> ""
                                '\u064e' -> "a"
                                else -> "aa"
                            }
                        }
                    }
                }

                'ع' -> {
                    if (i == 0 && vowelMark != null) {
                        ""
                    } else if (i == 0) {
                        "a"
                    } else {
                        "'"
                    }
                }

                'و' -> {
                    when {
                        vowelMark != null || hasShadda -> "w"
                        prevVowelMark == '\u064f' -> "u"
                        hasSukun || prevVowelMark == '\u064e' || i == 0 || prev.isArabicVowelOrAlif() -> "w"
                        nextLetter == null || nextLetter.isArabicVowelOrAlif() -> "u"
                        else -> "w"
                    }
                }

                'ي' -> {
                    when {
                        i == 0 || prev == null -> "y"
                        vowelMark != null || hasShadda || hasSukun || prevVowelMark == '\u064e' -> "y"
                        else -> "i"
                    }
                }

                'ى' -> {
                    if (prevVowelMark == '\u064b' || vowelMark == '\u064b') "" else "a"
                }

                'ة' -> {
                    if (hasNextWord || vowelMark != null) "t" else "h"
                }

                'ء', 'ؤ', 'ئ' -> {
                    "'"
                }

                else -> {
                    consonantRoman[ch] ?: ch.toString()
                }
            }

        sb.append(charRom)
        if (hasShadda && charRom.isNotEmpty() && charRom != "'") {
            sb.append(charRom)
        }
        sb.append(vowelSound(vowelMark))

        // Plural verbs end in a silent alif after -uu or -aw.
        if (ch == 'و' && nextLetter == 'ا' && j == n - 1 && vowelMark == null && !hasShadda &&
            (prevVowelMark == '\u064f' || hasSukun)
        ) {
            break
        }

        prevLetter = ch
        prevVowelMark = vowelMark
        i = j
    }

    return sb.toString()
}

private fun romanizeUnvoweledWord(
    word: String,
    hasNextWord: Boolean,
): String {
    val sb = StringBuilder()
    val n = word.length
    var i = 0

    while (i < n) {
        val ch = word[i]
        val next = word.getOrNull(i + 1)

        if ((ch == 'ا' || ch == 'أ') && next == 'و' && i + 2 <= n) {
            val afterDiphthong = word.getOrNull(i + 2)
            if (afterDiphthong == null || afterDiphthong.isConsonant() || afterDiphthong.isArabicVowelOrAlif().not()) {
                sb.append("aw")
                i += 2
                continue
            }
        }
        if ((ch == 'ا' || ch == 'أ') && next == 'ي' && i + 2 <= n) {
            val afterDiphthong = word.getOrNull(i + 2)
            if (afterDiphthong == null || afterDiphthong.isConsonant()) {
                sb.append("ay")
                i += 2
                continue
            }
        }

        val prevChar = word.getOrNull(i - 1)
        val nextChar = word.getOrNull(i + 1)
        val thirdChar = word.getOrNull(i + 2)

        val charRom =
            when (ch) {
                'ا', 'أ', 'إ', 'آ', 'ٱ' -> {
                    when {
                        ch == 'آ' -> "aa"
                        ch == 'إ' -> "i"
                        else -> "a"
                    }
                }

                'ع' -> {
                    if (i == 0) "a" else "'"
                }

                'و' -> {
                    when {
                        i == 0 || prevChar.isArabicVowelOrAlif() -> "w"
                        nextChar == null || nextChar.isArabicVowelOrAlif() -> "u"
                        else -> "w"
                    }
                }

                'ي' -> {
                    when {
                        i == 0 || prevChar.isArabicVowelOrAlif() -> "y"
                        nextChar == null || nextChar.isArabicVowelOrAlif() -> "i"
                        else -> "y"
                    }
                }

                'ى' -> {
                    "a"
                }

                'ة' -> {
                    if (hasNextWord) "t" else "h"
                }

                'ء', 'ؤ', 'ئ' -> {
                    "'"
                }

                else -> {
                    consonantRoman[ch] ?: ch.toString()
                }
            }

        sb.append(charRom)

        val isCurrentConsonant = ch.isConsonant()
        val isNextConsonant = nextChar.isConsonant()
        val isThirdConsonantOrEnd = thirdChar == null || thirdChar.isConsonant()

        if (isCurrentConsonant && isNextConsonant && isThirdConsonantOrEnd && i < n - 1) {
            sb.append("a")
        }
        i++
    }

    return sb.toString()
}
