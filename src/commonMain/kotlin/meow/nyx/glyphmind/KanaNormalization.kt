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

// IPADIC supplies separate readings for the numeral and counter, before sound changes.
internal fun contractedCounterReading(
    number: JapaneseDictionary.Token,
    counter: JapaneseDictionary.Token,
): String? {
    val prefix =
        when (number.surface.singleOrNull()) {
            '一', '１', '1' -> "イッ"
            '三', '３', '3' -> "サン"
            '六', '６', '6' -> "ロッ"
            '八', '８', '8' -> "ハッ"
            '十' -> "ジュッ"
            '百' -> "ヒャッ"
            '千', '万', '何' -> number.reading.takeIf { it.endsWith('ン') } ?: return null
            else -> return null
        }
    val nasal = prefix.endsWith('ン')
    val suffix =
        when (counter.surface) {
            "歩" -> "ポ"
            "本" -> if (nasal) "ボン" else "ポン"
            "杯" -> if (nasal) "バイ" else "パイ"
            "匹" -> if (nasal) "ビキ" else "ピキ"
            "分", "分間" -> if (counter.reading.startsWith("フン")) "プ" + counter.reading.drop(1) else return null
            "階" -> if (nasal) "ガイ" else "カイ"
            "回", "個", "曲", "件" -> if (nasal) return null else counter.reading
            "冊", "歳", "週間", "通", "点" -> if (nasal || prefix == "ロッ" || prefix == "ヒャッ") return null else counter.reading
            else -> return null
        }
    return prefix + suffix
}
