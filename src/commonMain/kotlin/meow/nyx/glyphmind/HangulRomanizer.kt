// Metrolist Project (C) 2026. GPL-3.0-only. See NOTICE.md.
package meow.nyx.glyphmind

private const val NO_HANGUL_CODA = ' '
private const val HANGUL_ONSETS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
private const val HANGUL_CODAS = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"
private val hangulInitials = arrayOf("g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h")
private val hangulVowels =
    arrayOf("a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i")

private data class HangulSyllable(
    var onset: Char,
    val vowel: Int,
    var coda: Char,
)

internal fun romanizeHangul(text: String): String {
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
                val code = composed[index++].code - 0xac00
                syllables += HangulSyllable(HANGUL_ONSETS[code / 588], (code % 588) / 28, HANGUL_CODAS[code % 28])
            }
            for (i in 0 until syllables.lastIndex) {
                assimilateHangul(syllables[i], syllables[i + 1])
            }
            syllables.forEachIndexed { i, syllable ->
                val liquid = syllable.onset == 'ㄹ' && syllables.getOrNull(i - 1)?.coda == 'ㄹ'
                append(if (liquid) "l" else hangulInitials[HANGUL_ONSETS.indexOf(syllable.onset)])
                append(hangulVowels[syllable.vowel])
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
// shortcut: inserted ㄴ and morphology-sensitive compounds need lexical readings.
private fun assimilateHangul(
    left: HangulSyllable,
    right: HangulSyllable,
) {
    if (left.coda == NO_HANGUL_CODA) return
    if (right.onset == 'ㅇ') {
        val moved =
            when (left.coda) {
                'ㅇ' -> return
                'ㅎ' -> NO_HANGUL_CODA
                'ㄶ' -> 'ㄴ'
                'ㅀ' -> 'ㄹ'
                else -> hangulCodaParts(left.coda).second
            }
        left.coda =
            if (left.coda in "ㅎㄶㅀ") NO_HANGUL_CODA else hangulCodaParts(left.coda).first
        if (moved != NO_HANGUL_CODA) {
            right.onset =
                if (right.vowel == 20) {
                    when (moved) {
                        'ㄷ' -> 'ㅈ'
                        'ㅌ' -> 'ㅊ'
                        else -> moved
                    }
                } else {
                    moved
                }
        }
        return
    }

    if (left.coda in "ㅎㄶㅀ" && right.onset in "ㄱㄷㅈ") {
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
                else -> 'ㅊ'
            }
        return
    }
    if (left.coda in "ㄷㅌ" && right.onset == 'ㅎ' && right.vowel == 20) {
        left.coda = NO_HANGUL_CODA
        right.onset = 'ㅊ'
        return
    }
    if (left.coda in "ㅎㄶㅀ" && right.onset == 'ㅅ') {
        left.coda =
            when (left.coda) {
                'ㄶ' -> 'ㄴ'
                'ㅀ' -> 'ㄹ'
                else -> NO_HANGUL_CODA
            }
        return
    }

    left.coda = neutralHangulCoda(left.coda)
    if (right.onset == 'ㄹ') {
        when (left.coda) {
            'ㄴ' -> left.coda = 'ㄹ'
            'ㄱ', 'ㄷ', 'ㅂ', 'ㅁ', 'ㅇ' -> right.onset = 'ㄴ'
        }
    }
    if (left.coda == 'ㄹ' && right.onset == 'ㄴ') right.onset = 'ㄹ'
    if (right.onset in "ㄴㅁ") {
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
