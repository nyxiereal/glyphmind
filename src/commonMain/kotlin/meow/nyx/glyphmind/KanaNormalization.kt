// SPDX-License-Identifier: GPL-3.0-only
// Metrolist Project (C) 2026, contributors including l6t9. See NOTICE.md.
package meow.nyx.glyphmind

private val FULLWIDTH_KANA: String
    get() = DataTables.string("Kana.FULLWIDTH_KANA")
private val voicedPairs: Map<Char, String>
    get() = DataTables.chars("Kana.voicedPairs")
private val semiVoicedPairs: Map<Char, String>
    get() = DataTables.chars("Kana.semiVoicedPairs")

internal fun normalizeKana(text: String): String {
    if (!DataTables.isReady) return text
    return buildString(text.length) {
        for (original in text) {
            val char =
                when (original) {
                    in '\uff66'..'\uff9d' -> FULLWIDTH_KANA[original.code - 0xff66]
                    '\uff9e' -> '\u3099'
                    '\uff9f' -> '\u309a'
                    else -> original
                }
            val previous = lastOrNull()
            val composed =
                when {
                    previous == null -> {
                        null
                    }

                    char == '\u3099' || char == '\u309b' -> {
                        voicedPairs[previous]?.single()
                    }

                    char == '\u309a' || char == '\u309c' -> {
                        semiVoicedPairs[previous]?.single()
                    }

                    else -> {
                        null
                    }
                }
            if (composed == null) append(char) else set(lastIndex, composed)
        }
    }
}
