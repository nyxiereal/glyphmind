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

    fun startsNextSyllable(index: Int): Boolean {
        val next = text.getOrNull(afterMarks(index + 1))
        return next in topBottomVowels || next == SARA_A || next == SARA_AA || next == SARA_AM ||
            (text[index] in clusterLeaders && next in clusterSecond)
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

        // A silent leading ho hip modifies the next sonorant; leading o ang modifies yo yak in a fixed word set.
        if (onsetCh == HO_NAM && i < n && text[i] in lowSonorantsAfterHo) {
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

        if (onsetCh in clusterLeaders && i < n && text[i] in clusterSecond) {
            val next2 = if (i + 1 < n) text[i + 1] else null
            val looksLikeCluster =
                next2 == null ||
                    next2 in topBottomVowels || next2 == SARA_A || next2 == SARA_AA ||
                    next2 == SARA_AM || next2 in skipChars || next2 == THANTHAKHAT ||
                    next2 in finalConsonant || next2 in leadingVowels
            if (looksLikeCluster) {
                onset += clusterSecond.getValue(text[i])
                i++
                if (i < n && text[i] == THANTHAKHAT) {
                    i++
                    continue
                }
            }
        }

        i = afterMarks(i)
        var vowel = StringBuilder()
        var coda = ""
        var hasVowel = onsetCh == '\u0e24' || onsetCh == '\u0e26'
        var shortOpenVowel = false
        if (hasVowel && text.getOrNull(i) == '\u0e45') i++

        if (hasLeadingVowel) {
            when {
                i < n && text[i] == SARA_AA -> {
                    if (leadingCh == SARA_E) {
                        shortOpenVowel = i + 1 < n && text[i + 1] == SARA_A
                        vowel.append(if (shortOpenVowel) "o" else "ao")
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
            if (!shortOpenVowel && leadingCh != SARA_AI_MAIMUAN && leadingCh != SARA_AI_MAIMALAI &&
                i < n && text[i] in finalConsonant && !startsNextSyllable(i)
            ) {
                val nxt = text[i]
                val after = i + 1
                if (after < n && text[after] == THANTHAKHAT) {
                    i += 2
                } else {
                    if (nxt == YO_YAK && leadingCh == SARA_E && vowel.toString() == "e") {
                        vowel = StringBuilder("oe")
                    }
                    coda = finalConsonant.getValue(nxt)
                    i++
                    while (i < n && text[i] in skipChars) i++
                    if (i < n && text[i] == THANTHAKHAT) i++
                }
            }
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
                        if (i + 1 < n && text[i + 1] == WO_WAEN &&
                            (i + 2 >= n || text[i + 2] !in initialConsonant || text[i + 2] in finalConsonant)
                        ) {
                            vowel.append("ua")
                            hasVowel = true
                            i += 2
                            if (i < n && text[i] == SARA_A) {
                                shortOpenVowel = true
                                i++
                                break@loop
                            }
                        } else {
                            vowel.append("a")
                            hasVowel = true
                            i++
                        }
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
                        if (nxt == SARA_UEE && text.getOrNull(carrier) == O_ANG) i = carrier + 1
                    }

                    nxt == NIKHAHIT -> {
                        i++
                    }

                    nxt == SARA_AM -> {
                        vowel.append("am")
                        hasVowel = true
                        i++
                        break@loop
                    }

                    nxt == SARA_AA -> {
                        vowel.append("a")
                        hasVowel = true
                        i++
                        if (i < n && text[i] == WO_WAEN && (i + 1 >= n || text[i + 1] !in initialConsonant)) {
                            vowel.append("o")
                            i++
                        }
                        break@loop
                    }

                    nxt == MAITAIKHU -> {
                        i++
                    }

                    nxt == WO_WAEN && !hasVowel -> {
                        // Bare consonant plus wo waen and yo yak gives uai; wo waen alone needs a pronunciation dictionary.
                        if (i + 1 < n && text[i + 1] == YO_YAK &&
                            (i + 2 >= n || text[i + 2] !in initialConsonant || text[i + 2] in finalConsonant)
                        ) {
                            vowel.append("uai")
                            hasVowel = true
                            i += 2
                        }
                        break@loop
                    }

                    nxt in leadingVowels -> {
                        break@loop
                    }

                    nxt == O_ANG && !hasVowel -> {
                        val peek = i + 1
                        val isVowelNucleus =
                            peek >= n || text[peek] in finalConsonant ||
                                text[peek] in skipChars || text[peek] == THANTHAKHAT
                        if (isVowelNucleus) {
                            vowel.append("o")
                            hasVowel = true
                            i++
                        }
                        break@loop
                    }

                    else -> {
                        break@loop
                    }
                }
            }

            // A consonant carrying a vowel sign starts the next syllable rather than closing this one.
            if (!shortOpenVowel && i < n && text[i] in finalConsonant) {
                val nxt = text[i]
                val after = i + 1
                val afterCh = if (after < n) text[after] else null
                when {
                    startsNextSyllable(i) -> {}

                    after < n && afterCh == THANTHAKHAT -> {
                        i += 2
                    }

                    else -> {
                        coda = finalConsonant.getValue(nxt)
                        i++
                        while (i < n && text[i] in skipChars) i++
                        if (i < n && text[i] == THANTHAKHAT) i++
                    }
                }
            }

            if (!hasVowel) {
                // Unwritten vowels are lexical; approximate closed syllables with o and open syllables with a.
                vowel.append(if (coda.isNotEmpty()) "o" else "a")
            }
        }

        out.append(onset).append(vowel).append(coda)
        // shortcut: join explicit minor -a syllables; lexical word boundaries need a dictionary.
        joinNextSyllable = shortOpenVowel && !hasLeadingVowel
    }

    return out.toString().trim()
}
