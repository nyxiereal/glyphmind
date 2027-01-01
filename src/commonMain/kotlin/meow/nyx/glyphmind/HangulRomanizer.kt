// Metrolist Project (C) 2026. GPL-3.0-only. See NOTICE.md.
package meow.nyx.glyphmind

private const val NO_HANGUL_CODA = ' '
private const val VOWEL_EO = 4
private const val VOWEL_YEO = 6
private const val VOWEL_I = 20
private val HANGUL_ONSETS: String
    get() = DataTables.string("Hangul.HANGUL_ONSETS")
private val HANGUL_CODAS: String
    get() = DataTables.string("Hangul.HANGUL_CODAS")
private val hangulInitials: Array<String>
    get() = DataTables.list("Hangul.hangulInitials")
private val hangulVowels: Array<String>
    get() = DataTables.list("Hangul.hangulVowels")
private val hCodas: Set<Char>
    get() = DataTables.charSet("Hangul.hCodas")
private val aspirationOnsets: Set<Char>
    get() = DataTables.charSet("Hangul.aspirationOnsets")
private val palatalCodas: Set<Char>
    get() = DataTables.charSet("Hangul.palatalCodas")
private val nasalOnsets: Set<Char>
    get() = DataTables.charSet("Hangul.nasalOnsets")

private class HangulSyllable(
    val spelling: Char,
) {
    var onset: Char
    val vowel: Int
    var coda: Char

    init {
        val code = spelling.code - 0xac00
        onset = HANGUL_ONSETS[code / 588]
        vowel = (code % 588) / 28
        coda = HANGUL_CODAS[code % 28]
    }
}

internal fun romanizeHangul(text: String): String {
    if (!DataTables.isReady) return text
    val composed = composeModernHangul(text)
    return buildString {
        var index = 0
        while (index < composed.length) {
            if (composed[index] !in '\uac00'..'\ud7a3') {
                append(composed[index++])
                continue
            }
            val syllables = mutableListOf<HangulSyllable>()
            while (index < composed.length && composed[index] in '\uac00'..'\ud7a3') {
                syllables += HangulSyllable(composed[index++])
            }
            for (i in 0 until syllables.lastIndex) {
                assimilateHangul(syllables, i)
            }
            syllables.forEachIndexed { i, syllable ->
                val liquid = syllable.onset == 'ㄹ' && syllables.getOrNull(i - 1)?.coda == 'ㄹ'
                append(if (liquid) "l" else hangulInitials[HANGUL_ONSETS.indexOf(syllable.onset)])
                // After palatalization, ㅕ in 져, 쪄 and 쳐 sounds like ㅓ.
                val vowel = if (syllable.vowel == VOWEL_YEO && syllable.onset in "ㅈㅉㅊ") VOWEL_EO else syllable.vowel
                append(hangulVowels[vowel])
                append(
                    when (neutralHangulCoda(syllable.coda)) {
                        'ㄱ' -> "k"
                        'ㄴ' -> "n"
                        'ㄷ' -> "t"
                        'ㄹ' -> "l"
                        'ㅁ' -> "m"
                        'ㅂ' -> "p"
                        'ㅇ' -> "ng"
                        else -> ""
                    },
                )
            }
        }
    }
}

private fun composeModernHangul(text: String): String =
    buildString {
        var index = 0
        while (index < text.length) {
            val char = text[index++]
            var syllable = char.code
            if (char in '\u1100'..'\u1112' && text.getOrNull(index) in '\u1161'..'\u1175') {
                syllable = 0xac00 + (char.code - 0x1100) * 588 + (text[index++].code - 0x1161) * 28
            }
            if (syllable in 0xac00..0xd7a3 && (syllable - 0xac00) % 28 == 0 && text.getOrNull(index) in '\u11a8'..'\u11c2') {
                syllable += text[index++].code - 0x11a7
            }
            append(syllable.toChar())
        }
    }

// RR follows sound changes but retains written tense consonants and ㅢ.
private fun assimilateHangul(
    syllables: List<HangulSyllable>,
    index: Int,
) {
    val left = syllables[index]
    val right = syllables[index + 1]
    if (left.coda == NO_HANGUL_CODA) return

    // Insert ㄴ at known compound boundaries before applying nasal or liquid assimilation.
    if (right.onset == 'ㅇ') {
        val next = syllables.getOrNull(index + 2)?.spelling
        val insertN =
            when (right.spelling) {
                '잎' -> true
                '약' -> left.spelling in "알물"
                '여' -> next == '름' || next == '울'
                '이' -> left.spelling == '솜' && next == '불'
                else -> false
            }
        if (insertN) right.onset = 'ㄴ'
    }
    if (right.onset == 'ㅇ') {
        val (remaining, moved) =
            when (left.coda) {
                'ㅇ' -> return
                'ㅎ' -> NO_HANGUL_CODA to 'ㅇ'
                'ㄶ' -> NO_HANGUL_CODA to 'ㄴ'
                'ㅀ' -> NO_HANGUL_CODA to 'ㄹ'
                else -> hangulCodaParts(left.coda)
            }
        left.coda = remaining
        right.onset =
            when {
                right.vowel != VOWEL_I -> moved
                moved == 'ㄷ' -> 'ㅈ'
                moved == 'ㅌ' -> 'ㅊ'
                else -> moved
            }
        return
    }

    if (left.coda in hCodas && (right.onset in aspirationOnsets || right.onset == 'ㅅ')) {
        left.coda =
            when (left.coda) {
                'ㄶ' -> 'ㄴ'
                'ㅀ' -> 'ㄹ'
                else -> NO_HANGUL_CODA
            }
        right.onset =
            when (right.onset) {
                'ㄱ' -> 'ㅋ'
                'ㄷ' -> 'ㅌ'
                'ㅈ' -> 'ㅊ'
                else -> right.onset
            }
        return
    }

    // The suffix -히- aspirates the last consonant. Nouns such as 집현전 retain ㅎ.
    if (right.spelling in "히힌힐힘힙혀혔") {
        val (remaining, moved) = hangulCodaParts(left.coda)
        val aspirated =
            when {
                moved == 'ㄱ' -> 'ㅋ'
                moved == 'ㅂ' -> 'ㅍ'
                moved == 'ㅈ' || moved in palatalCodas -> 'ㅊ'
                else -> null
            }
        if (aspirated != null) {
            left.coda = remaining
            right.onset = aspirated
            return
        }
    }

    left.coda =
        when {
            left.spelling == '밟' -> 'ㅂ'
            left.coda == 'ㄺ' && right.onset == 'ㄱ' && left.spelling !in "닭흙칡삵" -> 'ㄹ'
            else -> neutralHangulCoda(left.coda)
        }
    if (right.onset == 'ㄹ') {
        // A Sino-Korean suffix after a multisyllable base often takes ㄴ.
        val nasalSuffix =
            index > 0 &&
                when (right.spelling) {
                    '란' -> left.spelling !in "찬혼논"
                    '력' -> left.spelling != '권' || syllables[index - 1].spelling == '공'
                    '로' -> left.spelling != '난'
                    else -> right.spelling in "량례론료류"
                }
        when {
            left.coda == 'ㄴ' && !nasalSuffix -> left.coda = 'ㄹ'
            left.coda in "ㄱㄴㄷㅂㅁㅇ" -> right.onset = 'ㄴ'
        }
    }
    if (left.coda == 'ㄹ' && right.onset == 'ㄴ') right.onset = 'ㄹ'
    if (right.onset in nasalOnsets) {
        left.coda =
            when (left.coda) {
                'ㄱ' -> 'ㅇ'
                'ㄷ' -> 'ㄴ'
                'ㅂ' -> 'ㅁ'
                else -> left.coda
            }
    }
}

private fun hangulCodaParts(coda: Char): Pair<Char, Char> =
    when (coda) {
        'ㄳ' -> 'ㄱ' to 'ㅅ'
        'ㄵ' -> 'ㄴ' to 'ㅈ'
        'ㄺ' -> 'ㄹ' to 'ㄱ'
        'ㄻ' -> 'ㄹ' to 'ㅁ'
        'ㄼ' -> 'ㄹ' to 'ㅂ'
        'ㄽ' -> 'ㄹ' to 'ㅅ'
        'ㄾ' -> 'ㄹ' to 'ㅌ'
        'ㄿ' -> 'ㄹ' to 'ㅍ'
        'ㅄ' -> 'ㅂ' to 'ㅅ'
        else -> NO_HANGUL_CODA to coda
    }

private fun neutralHangulCoda(coda: Char): Char =
    when (coda) {
        'ㄲ', 'ㄳ', 'ㄺ', 'ㅋ' -> 'ㄱ'
        'ㄵ', 'ㄶ' -> 'ㄴ'
        'ㅅ', 'ㅆ', 'ㅈ', 'ㅊ', 'ㅌ', 'ㅎ' -> 'ㄷ'
        'ㄼ', 'ㄽ', 'ㄾ', 'ㅀ' -> 'ㄹ'
        'ㄻ' -> 'ㅁ'
        'ㄿ', 'ㅄ', 'ㅍ' -> 'ㅂ'
        else -> coda
    }
