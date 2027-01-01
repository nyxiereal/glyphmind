// SPDX-License-Identifier: GPL-3.0-only
// Metrolist Project (C) 2026, contributors including l6t9. See NOTICE.md.
package meow.nyx.glyphmind

internal fun MandarinTable.romanize(text: String): String {
    if (!DataTables.isReady) return text
    val key = text.phraseKey()
    val tokens = mutableListOf<String>()
    var index = 0
    while (index < text.length) {
        val char = text[index]
        if (char <= ' ') {
            index++
            continue
        }
        var end = index + 1
        if (char.isMandarinCharacter()) {
            val context = key.contextReading(index)
            // In 牵着手 and 流着眼泪 the particle belongs to the preceding verb.
            val particle = context == "zhe" && end < text.length && text[end] in "手眼"
            val limit = if (particle) 1 else minOf(maxPhraseLength, text.length - index)
            var phrase: String? = null
            for (length in limit downTo 2) {
                phrase = phraseReading(text.substring(index, index + length), key, index)
                if (phrase != null) {
                    end = index + length
                    break
                }
            }
            tokens += phrase ?: context ?: characters[char.code] ?: char.toString()
        } else {
            if (char.isPinyinWordChar()) {
                while (end < text.length && !text[end].isMandarinCharacter() && text[end].isPinyinWordChar()) end++
            }
            tokens += text.substring(index, end)
        }
        index = end
    }
    return tokens
        .joinToString(" ")
        .replace(Regex(" {2,}"), " ")
        .replace(Regex("\\s+([，。！？,.!?;:])"), "$1")
        .replace(Regex("([，。！？,.!?;:])\\s+"), "$1")
}

private fun Char.isMandarinCharacter() =
    this == '〇' || this in '\u3400'..'\u4dbf' || this in '\u4e00'..'\u9fff' || this in '\uf900'..'\ufaff'

private fun Char.isPinyinWordChar() =
    isLetterOrDigit() || this == '\'' || isHighSurrogate() || isLowSurrogate() ||
        category == CharCategory.NON_SPACING_MARK || category == CharCategory.COMBINING_SPACING_MARK ||
        category == CharCategory.ENCLOSING_MARK

// Fold only for phrase lookup. A single character keeps its original reading.
private fun String.phraseKey(): String {
    val aliases = DataTables.chars("Mandarin.aliases")
    return CharArray(length) { index ->
        aliases[this[index]]?.single() ?: this[index]
    }.concatToString()
}

private fun MandarinTable.phraseReading(
    phrase: String,
    key: String,
    index: Int,
): String? {
    phrases[phrase]?.let { return it }
    if (key.regionMatches(index, phrase, 0, phrase.length)) return null
    val reading = phrases[key.substring(index, index + phrase.length)] ?: return null
    // 乾 aliases the dry reading of 干, while qián and 幹 readings stay distinct.
    val restrictions = DataTables.chars("Mandarin.aliasReadings")
    if (phrase.any { it in restrictions }) {
        val syllables = reading.split(' ')
        if (phrase.indices.any { i -> restrictions[phrase[i]]?.let { it != syllables[i] } == true }) return null
    }
    return reading
}

private fun String.contextReading(index: Int): String? {
    val before = getOrNull(index - 1) ?: ' '
    val after = getOrNull(index + 1) ?: ' '
    val char = this[index]
    return when {
        char in "数數" && after == '着' -> "shǔ"
        char == '着' && before in "不得" && index >= 2 && this[index - 2] in "睡找看听摸够夠猜" -> "zháo"
        char == '着' && before in "醒隔哼數数發发叫圍围揹拿忍照閃闪追待默浪下看听想望爱愛唱说說哭笑抱等牵牽握拉挽挥揮陪伴带帶走跑站坐躺靠留守藏记写寫读讀背跟穿伸闭閉睁睜含流飘飄吹梦夢住开開随隨顺順念忆憶对對" -> "zhe"
        char == '觉' && before == '着' && index >= 3 && this[index - 2] in "不得" && this[index - 3] == '睡' -> "jiào"
        char == '得' && before in "须須" && index >= 2 && this[index - 2] == '必' -> "děi"
        char == '得' && before in "我你他她们們还" && after in "走去来來回离離说說学學做忘放等看听唱" -> "děi"
        char == '得' && before in "变變" -> "de"
        char == '得' && after.isMandarinCharacter() && before in "爱愛恨唱跳跑走笑哭睡看听说說伤傷痛飞飛放活过過" -> "de"
        char == '长' && (after in "髮路裙" || before in "多很太好") -> "cháng"
        char == '重' && after in "来來回" -> "chóng"
        else -> null
    }
}

internal class MandarinTable(
    data: ByteArray,
) {
    val characters = arrayOfNulls<String>(65536)
    val phrases = HashMap<String, String>()
    val maxPhraseLength: Int

    init {
        BinaryInput(data).let { input ->
            check(input.readInt() == 0x4d505931)
            val syllables = Array(input.readUnsignedShort()) { input.readUTF() }
            val alphabet = CharArray(input.readUnsignedShort()) { input.readChar() }
            val syllableWidth = input.readUnsignedByte()
            val charWidth = input.readUnsignedByte()
            val runs = input.readUnsignedShort()
            val phraseCount = input.readInt()
            val bits = PinyinBits(input)
            repeat(runs) {
                val start = bits.read(16)
                repeat(bits.read(16)) { offset -> characters[start + offset] = syllables[bits.read(syllableWidth)] }
            }
            var previous = ""
            repeat(phraseCount) {
                val prefix = bits.read(4)
                val suffix = bits.read(4)
                val phrase = previous.take(prefix) + CharArray(suffix) { alphabet[bits.read(charWidth)] }.concatToString()
                phrases[phrase] =
                    phrase
                        .map { char ->
                            if (bits.read(1) == 1) syllables[bits.read(syllableWidth)] else characters[char.code] ?: char.toString()
                        }.joinToString(" ")
                previous = phrase
            }
        }
        maxPhraseLength = phrases.keys.maxOf(String::length)
    }
}

private class PinyinBits(
    private val input: BinaryInput,
) {
    private var value = 0
    private var length = 0

    fun read(width: Int): Int {
        while (length < width) {
            value = (value shl 8) or input.readUnsignedByte()
            length += 8
        }
        length -= width
        val result = value ushr length
        value = value and ((1 shl length) - 1)
        return result
    }
}
