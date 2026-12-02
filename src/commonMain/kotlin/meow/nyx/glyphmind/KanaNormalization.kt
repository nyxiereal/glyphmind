// SPDX-License-Identifier: GPL-3.0-only
// Metrolist Project (C) 2026, contributors including l6t9. See NOTICE.md.
package meow.nyx.glyphmind

private const val FULLWIDTH_KANA = "ヲァィゥェォャュョッーアイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワン"

internal fun normalizeKana(text: String): String =
    buildString(text.length) {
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
                        when (previous) {
                            in "かきくけこさしすせそたちつてとはひふへほカキクケコサシスセソタチツテトハヒフヘホ" -> (previous.code + 1).toChar()
                            'う' -> 'ゔ'
                            'ウ' -> 'ヴ'
                            'ゝ' -> 'ゞ'
                            'ヽ' -> 'ヾ'
                            in 'ワ'..'ヲ' -> (previous.code + 8).toChar()
                            else -> null
                        }
                    }

                    char == '\u309a' || char == '\u309c' -> {
                        if (previous in "はひふへほハヒフヘホ") (previous.code + 2).toChar() else null
                    }

                    else -> {
                        null
                    }
                }
            if (composed == null) append(char) else set(lastIndex, composed)
        }
    }
