// SPDX-License-Identifier: GPL-3.0-only
// Metrolist Project (C) 2026, contributors including l6t9. See NOTICE.md.
package meow.nyx.glyphmind

private val aliases: Map<Char, String>
    get() = DataTables.chars("Mandarin.aliases")
private val aliasReadings: Map<Char, String>
    get() = DataTables.chars("Mandarin.aliasReadings")

internal fun MandarinTable.romanize(text: String): String {
    if (!DataTables.isReady) return text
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
            var phrase: String? = null
            for (length in minOf(this.maxPhraseLength, text.length - index) downTo 2) {
                phrase = phraseReading(text.substring(index, index + length))
                if (phrase != null) {
                    end = index + length
                    break
                }
            }
            tokens += phrase ?: this.characters[char.code] ?: char.toString()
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

private fun MandarinTable.phraseReading(phrase: String): String? {
    phrases[phrase]?.let { return it }
    val simplified =
        phrase
            .map { char -> aliases[char]?.single() ?: char }
            .joinToString("")
    if (simplified == phrase) return null
    val reading = phrases[simplified] ?: return null
    // 乾 aliases the dry reading of 干, while qián and 幹 readings stay distinct.
    if (phrase.any { it in aliasReadings }) {
        val syllables = reading.split(' ')
        if (phrase.indices.any { index -> aliasReadings[phrase[index]]?.let { it != syllables[index] } == true }) return null
    }
    return reading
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
