/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 * Ported from Metrolist; contributors include l6t9. See NOTICE.md and upstream history.
 */

package meow.nyx.glyphmind

/** Spelling rules approximate syllable boundaries and silent letters without a pronunciation dictionary. */

private val initialConsonant: Map<Char, String>
    get() = DataTables.chars("Thai.initialConsonant")

private val finalConsonant: Map<Char, String>
    get() = DataTables.chars("Thai.finalConsonant")

private const val SARA_A = '\u0e30'
private const val MAI_HAN_AKAT = '\u0e31'
private const val SARA_AA = '\u0e32'
private const val SARA_AM = '\u0e33'
private const val SARA_I = '\u0e34'
private const val SARA_II = '\u0e35'
private const val SARA_UE = '\u0e36'
private const val SARA_UEE = '\u0e37'
private const val SARA_U = '\u0e38'
private const val SARA_UU = '\u0e39'
private const val SARA_E = '\u0e40'
private const val SARA_AE = '\u0e41'
private const val SARA_O = '\u0e42'
private const val SARA_AI_MAIMUAN = '\u0e43'
private const val SARA_AI_MAIMALAI = '\u0e44'
private const val MAITAIKHU = '\u0e47' // The shortening mark has no sound of its own.
private const val O_ANG = '\u0e2d'
private const val WO_WAEN = '\u0e27'
private const val RO_RUA = '\u0e23'
private const val YO_YAK = '\u0e22'
private const val NIKHAHIT = '\u0e4d' // Nikhahit can combine with sara aa.
private const val HO_NAM = '\u0e2b' // Ho hip can act as a silent tone-class modifier.
private const val THANTHAKHAT = '\u0e4c' // Thanthakhat silences the preceding consonant.

private val leadingVowels: Set<Char>
    get() = DataTables.charSet("Thai.leadingVowels")

private val skipChars: Set<Char>
    get() = DataTables.charSet("Thai.skipChars")

private val decomposedSaraAm = Regex("\u0e4d([\u0e48-\u0e4b]*)\u0e32")
private val thaiRunRegex = Regex("[\u0e00-\u0e7f]+")

private val topBottomVowels: Set<Char>
    get() = DataTables.charSet("Thai.topBottomVowels")

private val clusterSecond: Map<Char, String>
    get() = DataTables.chars("Thai.clusterSecond")

// Only these consonants can lead an r, l or w cluster.
private val clusterLeaders: Set<Char>
    get() = DataTables.charSet("Thai.clusterLeaders")

// A silent leading ho hip raises the tone class of these low-class sonorants.
private val lowSonorantsAfterHo: Set<Char>
    get() = DataTables.charSet("Thai.lowSonorantsAfterHo")

private fun StringBuilder.addSpace() {
    if (isNotEmpty() && last() != ' ') append(' ')
}

internal fun romanizeThai(input: String): String {
    if (!DataTables.isReady) return input
    return input.replace(thaiRunRegex) { romanizeThaiRun(it.value) }
}

private fun romanizeThaiRun(input: String): String {
    val text = input.replace(decomposedSaraAm, "\u0e33$1")
    val n = text.length
    val out = StringBuilder(n * 2)
    var i = 0
    var joinNextSyllable = false

    fun afterMarks(index: Int): Int {
        var next = index
        while (next < n && (text[next] in skipChars || text[next] == MAITAIKHU)) next++
        return next
    }

    fun isCluster(
        first: Char,
        second: Char?,
    ): Boolean =
        first in clusterLeaders && second in clusterSecond &&
            when {
                second == WO_WAEN -> first in "กขค"
                first == 'ต' -> second == RO_RUA
                first == 'ผ' -> second == 'ล'
                else -> true
            }

    fun isVowelSign(ch: Char?): Boolean = ch in topBottomVowels || ch == SARA_A || ch == SARA_AA || ch == SARA_AM

    fun isVowelO(index: Int): Boolean {
        val following = text.getOrNull(index + 1)
        // The second อ can start อยู่ after the vowel in รออยู่.
        if (following == O_ANG) return text.getOrNull(index + 2) == YO_YAK && isVowelSign(text.getOrNull(afterMarks(index + 3)))
        if (isVowelSign(following)) return false
        // In อยู่ and อยาก the o ang starts a new syllable. In คอย the yo yak is final.
        return following != YO_YAK || !isVowelSign(text.getOrNull(afterMarks(index + 2)))
    }

    fun isDoubleRo(index: Int): Boolean {
        if (text.getOrNull(index) != RO_RUA || text.getOrNull(index + 1) != RO_RUA) return false
        // In ควรรัก the second ro rua starts a syllable with its own vowel.
        val next = afterMarks(index + 2)
        return !isVowelSign(text.getOrNull(next)) && !(text.getOrNull(next) == O_ANG && isVowelO(next))
    }

    fun isClosedUa(index: Int): Boolean =
        text.getOrNull(index) == WO_WAEN && text.getOrNull(index + 1) in finalConsonant && !isDoubleRo(index + 1)

    fun startsNextSyllable(
        index: Int,
        needsCoda: Boolean = false,
    ): Boolean {
        val nextIndex = afterMarks(index + 1)
        val next = text.getOrNull(nextIndex)
        if (isVowelSign(next)) return true
        if (needsCoda) return false
        return (next == O_ANG && isVowelO(nextIndex)) || isCluster(text[index], next)
    }

    fun leadingVowelFallback(ch: Char): String =
        when (ch) {
            SARA_E -> "e"
            SARA_AE -> "ae"
            SARA_O -> "o"
            SARA_AI_MAIMUAN, SARA_AI_MAIMALAI -> "ai"
            else -> ""
        }

    while (i < n) {
        val ch = text[i]

        if (ch in '\u0e50'..'\u0e59') {
            out.append('0' + (ch - '\u0e50'))
            i++
            continue
        }

        if (ch == '\u0e2f' || ch == '\u0e46') {
            out.addSpace()
            out.append(ch)
            i++
            continue
        }

        if (ch !in initialConsonant && ch !in leadingVowels) {
            i++
            continue
        }

        if (!joinNextSyllable) out.addSpace()
        joinNextSyllable = false

        val hasLeadingVowel = ch in leadingVowels
        val leadingCh = if (hasLeadingVowel) ch else null
        if (hasLeadingVowel) i++

        if (i >= n || text[i] !in initialConsonant) {
            if (leadingCh != null) out.append(leadingVowelFallback(leadingCh))
            continue
        }

        var onsetCh = text[i]
        var onset = initialConsonant.getValue(onsetCh)
        i++

        // A leading ho hip can change the tone class without adding a sound.
        if (onsetCh == HO_NAM && i < n && text[i] in lowSonorantsAfterHo && (hasLeadingVowel || !isClosedUa(i))) {
            onsetCh = text[i]
            onset = initialConsonant.getValue(onsetCh)
            i++
        } else if (!hasLeadingVowel && onsetCh == O_ANG && i < n && text[i] == YO_YAK) {
            onsetCh = text[i]
            onset = initialConsonant.getValue(onsetCh)
            i++
        }

        if (i < n && text[i] == THANTHAKHAT) {
            i++
            continue
        }

        // In ดวง and กวน, wo waen is the vowel. In กวาง it belongs to the onset.
        if (isCluster(onsetCh, text.getOrNull(i)) && !isDoubleRo(i)) {
            val vowelWo =
                if (hasLeadingVowel) {
                    (leadingCh == SARA_E || leadingCh == SARA_AE) && text[i] == WO_WAEN && text.getOrNull(i + 1) !in initialConsonant
                } else {
                    isClosedUa(i)
                }
            if (!vowelWo) {
                onset += clusterSecond.getValue(text[i])
                i++
                if (i < n && text[i] == THANTHAKHAT) {
                    i++
                    continue
                }
            }
        }

        var needsCoda = text.getOrNull(i) == MAITAIKHU
        i = afterMarks(i)
        var vowel = StringBuilder()
        var canTakeCoda = true
        var doubleRo = false
        var hasVowel = onsetCh == '\u0e24' || onsetCh == '\u0e26'
        var shortOpenVowel = false
        if (hasVowel && text.getOrNull(i) == '\u0e45') i++

        if (hasLeadingVowel) {
            when {
                leadingCh == SARA_AI_MAIMUAN || leadingCh == SARA_AI_MAIMALAI -> {
                    vowel.append("ai")
                    canTakeCoda = false
                    if (leadingCh == SARA_AI_MAIMALAI && text.getOrNull(i) == YO_YAK && !startsNextSyllable(i)) {
                        if (text.getOrNull(i + 1) !in initialConsonant || isVowelSign(text.getOrNull(i + 2))) i++
                    }
                }

                i < n && text[i] == SARA_AA -> {
                    if (leadingCh == SARA_E) {
                        shortOpenVowel = i + 1 < n && text[i + 1] == SARA_A
                        vowel.append(if (shortOpenVowel) "o" else "ao")
                        canTakeCoda = false
                        i += if (shortOpenVowel) 2 else 1
                    } else {
                        vowel.append(leadingVowelFallback(leadingCh!!))
                    }
                }

                i < n && text[i] == SARA_A -> {
                    vowel.append(leadingVowelFallback(leadingCh!!))
                    shortOpenVowel = true
                    i++
                }

                i < n && text[i] == SARA_UEE -> {
                    // A tone mark can separate the vowel sign from its carrier in the uea sequence.
                    vowel.append("uea")
                    i++
                    var j = i
                    while (j < n && text[j] in skipChars) j++
                    if (j < n && text[j] == O_ANG) i = j + 1
                }

                i < n && text[i] == SARA_II && text.getOrNull(afterMarks(i + 1)) == YO_YAK -> {
                    vowel.append("ia")
                    i = afterMarks(i + 1) + 1
                }

                i < n && text[i] == O_ANG -> {
                    vowel.append("oe")
                    i++
                    if (i < n && text[i] == SARA_A) {
                        shortOpenVowel = true
                        i++
                    }
                }

                i < n && text[i] == SARA_I -> {
                    vowel.append("oe")
                    i++
                }

                else -> {
                    vowel.append(leadingVowelFallback(leadingCh!!))
                }
            }

            i = afterMarks(i)
        } else {
            loop@ while (i < n) {
                val nxt = text[i]
                when {
                    nxt in skipChars -> {
                        i++
                    }

                    nxt == SARA_A -> {
                        vowel.append("a")
                        hasVowel = true
                        shortOpenVowel = true
                        i++
                        break@loop
                    }

                    nxt == MAI_HAN_AKAT -> {
                        val next = afterMarks(i + 1)
                        if (text.getOrNull(next) == WO_WAEN) {
                            vowel.append("ua")
                            canTakeCoda = false
                            i = next + 1
                            if (text.getOrNull(i) == SARA_A) i++
                        } else {
                            vowel.append("a")
                            needsCoda = true
                            i = next
                        }
                        hasVowel = true
                        break@loop
                    }

                    nxt == SARA_I || nxt == SARA_II || nxt == SARA_UE || nxt == SARA_UEE ||
                        nxt == SARA_U || nxt == SARA_UU -> {
                        vowel.append(
                            when (nxt) {
                                SARA_I, SARA_II -> "i"
                                SARA_UE, SARA_UEE -> "ue"
                                else -> "u"
                            },
                        )
                        hasVowel = true
                        i++
                        val carrier = afterMarks(i)
                        if (nxt == SARA_UEE && text.getOrNull(carrier) == O_ANG) {
                            canTakeCoda = false
                            i = carrier + 1
                            break@loop
                        }
                        needsCoda = nxt == SARA_I || nxt == SARA_UE || nxt == SARA_U
                    }

                    nxt == NIKHAHIT -> {
                        i++
                    }

                    nxt == SARA_AM -> {
                        vowel.append("am")
                        canTakeCoda = false
                        hasVowel = true
                        i++
                        break@loop
                    }

                    nxt == SARA_AA -> {
                        vowel.append("a")
                        hasVowel = true
                        i++
                        break@loop
                    }

                    nxt == MAITAIKHU -> {
                        i++
                    }

                    !hasVowel && isDoubleRo(i) -> {
                        vowel.append("a")
                        doubleRo = true
                        hasVowel = true
                        i += 2
                        break@loop
                    }

                    !hasVowel && isClosedUa(i) -> {
                        vowel.append("ua")
                        hasVowel = true
                        needsCoda = true
                        i++
                        break@loop
                    }

                    nxt == O_ANG && !hasVowel && isVowelO(i) -> {
                        vowel.append("o")
                        hasVowel = true
                        i++
                        break@loop
                    }

                    else -> {
                        break@loop
                    }
                }
            }
        }

        // A written vowel starts a new syllable. A possible cluster cannot steal a required final.
        var coda = ""
        if (canTakeCoda && !shortOpenVowel && i < n && text[i] in finalConsonant && !startsNextSyllable(i, needsCoda)) {
            val nxt = text[i++]
            if (text.getOrNull(i) == THANTHAKHAT) {
                i++
            } else {
                if (nxt == YO_YAK && leadingCh == SARA_E && vowel.toString() == "e") vowel = StringBuilder("oe")
                coda = finalConsonant.getValue(nxt)
                while (i < n && text[i] in skipChars) i++
                if (text.getOrNull(i) == THANTHAKHAT) i++
            }
        }

        if (doubleRo && coda.isEmpty()) coda = "n"
        if (!hasLeadingVowel && !hasVowel) {
            // Unwritten vowels are lexical. Approximate closed syllables with o and open syllables with a.
            vowel.append(if (coda.isNotEmpty()) "o" else "a")
        }

        out.append(onset).append(vowel).append(coda)
        // shortcut: join explicit minor -a syllables; lexical word boundaries need a dictionary.
        joinNextSyllable = shortOpenVowel && !hasLeadingVowel
    }

    return out.toString().trim()
}
