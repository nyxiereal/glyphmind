// SPDX-License-Identifier: GPL-3.0-only
package meow.nyx.glyphmind

import kotlin.math.exp
import kotlin.math.sqrt

/** Confidence is a score margin, not a calibrated probability. */
data class Detection(
    val language: String,
    val confidence: Float,
)

object LanguageDetector {
    const val CONFIDENCE_THRESHOLD: Float = 0.55f
    private val model by lazy { Model(DataTables.modelBytes) }

    val isReady: Boolean get() = DataTables.isReady

    /** Installs verified core data, or reuses the supplied store's installed copy. */
    suspend fun prepare(dictionaries: DictionaryPacks): Boolean = DataTables.prepare(dictionaries)

    fun detect(text: String): Detection {
        if (!isReady) return Detection("unknown", 0f)
        val counts =
            codePoints(text)
                .asSequence()
                .filter(UnicodeData::isLetter)
                .groupingBy(::script)
                .eachCount()
        if (counts.values.sum() < 2) return Detection("unknown", 0f)
        val dominant = counts.maxBy { it.value }
        if ((counts["Kana"] ?: 0) > 0 && (counts["Kana"] ?: 0) + (counts["Han"] ?: 0) >= dominant.value) return Detection("ja", 0.99f)
        val candidates = model.groups.indices.filter { model.groups[it] == dominant.key }
        if (candidates.isEmpty()) return Detection("unknown", 0f)
        if (candidates.size == 1) return Detection(model.labels[candidates.single()], 0.99f)
        val features = features(text)
        val scores =
            candidates
                .map { index ->
                    var score = 0L
                    for (feature in features) score += model.weights[index * model.width + feature]
                    index to score
                }.sortedByDescending { it.second }

        fun confidence(runnerUp: Long): Float {
            val margin = (scores[0].second - runnerUp).toDouble() / 8 / sqrt(features.size.toDouble())
            return (1 - exp(-margin / 0.25)).toFloat()
        }
        val language = model.labels[scores.first().first]
        val confidence = confidence(scores[1].second)
        if (confidence >= CONFIDENCE_THRESHOLD) return Detection(language, confidence)
        // Shared Chinese characters can identify the language without identifying its writing system.
        if (language.startsWith("zh-")) {
            val other = scores.first { !model.labels[it.first].startsWith("zh-") }
            val chineseConfidence = confidence(other.second)
            if (chineseConfidence >= CONFIDENCE_THRESHOLD) return Detection("zh", chineseConfidence)
        }
        return Detection("unknown", confidence)
    }

    fun detectLines(lines: List<String>): List<Detection> = lines.map(::detect)

    /** Unknown letters retain their share; punctuation and instrumental lines have zero weight. */
    fun languageShare(lines: List<String>): Map<String, Float> {
        if (!isReady) return emptyMap()
        val counts = mutableMapOf<String, Long>()
        for (line in lines) {
            val letterCount = codePoints(line).count(UnicodeData::isLetter).toLong()
            if (letterCount > 0) {
                val language = detect(line).language
                counts[language] = (counts[language] ?: 0L) + letterCount
            }
        }
        val total = counts.values.sum()
        return if (total == 0L) emptyMap() else counts.mapValues { it.value.toFloat() / total }
    }

    /** Checks script runs and overlapping three-word passages for mixed-language vocals. */
    fun hasForeignPassage(
        text: String,
        targetLanguage: String,
    ): Boolean {
        if (!isReady) return false
        val target = canonicalLanguage(targetLanguage)
        if (target.isBlank() || target == "unknown") return false

        fun foreign(
            passage: String,
            threshold: Float = CONFIDENCE_THRESHOLD,
            minimumLetters: Int = 3,
        ): Boolean {
            if (codePoints(passage)
                    .asSequence()
                    .filter(UnicodeData::isLetter)
                    .take(minimumLetters)
                    .count() < minimumLetters
            ) {
                return false
            }
            val result = detect(passage)
            return result.language != "unknown" && result.confidence >= threshold && canonicalLanguage(result.language) != target
        }
        if (foreign(text)) return true
        val runs = mutableListOf<String>()
        var family: String? = null
        var start = 0
        var index = 0
        for (point in codePoints(text)) {
            if (UnicodeData.isLetter(point)) {
                val next = script(point).let { if (it == "Kana") "Han" else it }
                if (family != null && next != family) {
                    runs.add(text.substring(start, index))
                    start = index
                }
                family = next
            }
            index += if (point > 0xffff) 2 else 1
        }
        runs.add(text.substring(start))
        val targetGroup =
            model.labels.indices
                .firstOrNull { canonicalLanguage(model.labels[it]) == target }
                ?.let { model.groups[it] }
        if (runs.any { passage ->
                val group =
                    codePoints(passage)
                        .firstOrNull(UnicodeData::isLetter)
                        ?.let(::script)
                        ?.let { if (it == "Kana") "Han" else it }
                foreign(passage, minimumLetters = if (targetGroup != null && group != targetGroup) 2 else 3)
            }
        ) {
            return true
        }

        fun corroborated(passage: String): Boolean {
            val words = passage.split(Regex("\\s+|[,;.!?，。！？]")).filter { codePoints(it).any(UnicodeData::isLetter) }
            // Same-script lines and windows both need evidence beyond one short phrase.
            val windows =
                words.windowed(3).map { words ->
                    detect(words.joinToString(" "))
                        .takeIf {
                            it.language != "unknown" && it.confidence >= 0.95f && canonicalLanguage(it.language) != target
                        }?.language
                }
            return windows.zipWithNext().withIndex().any { (index, pair) ->
                val (first, second) = pair
                if (first == null || first != second) return@any false
                val surrounding = words.subList((index - 1).coerceAtLeast(0), (index + 5).coerceAtMost(words.size)).joinToString(" ")
                val expanded = detect(surrounding)
                expanded.language == first && expanded.confidence >= 0.95f
            }
        }
        return corroborated(text) || ('\n' in text && text.lineSequence().any(::corroborated))
    }

    private fun canonicalLanguage(code: String): String =
        when (val base = code.lowercase().replace('_', '-').substringBefore('-')) {
            "iw" -> "he"
            "in" -> "id"
            "tl" -> "fil"
            "no" -> "nb"
            else -> base
        }

    private fun features(text: String): IntArray {
        val normalized =
            buildString {
                append(' ')
                for (point in codePoints(text)) {
                    if (UnicodeData.isLetter(point) || UnicodeData.isMark(point)) {
                        append(UnicodeData.lowercase(point))
                    } else if (last() != ' ') {
                        append(' ')
                    }
                }
                if (length == 1 || last() != ' ') append(' ')
            }.let(::codePoints)
        val result = ArrayList<Int>(normalized.size * 5)
        for (i in normalized.indices) {
            var hash = 2166136261u.toInt()
            for (j in i until minOf(i + 5, normalized.size)) {
                hash = (hash xor normalized[j]) * 16777619
                result.add((hash.toUInt() % model.width.toUInt()).toInt())
            }
        }
        return result.toIntArray()
    }

    private class Model(
        data: ByteArray,
    ) {
        val labels: Array<String>
        val groups: Array<String>
        val width: Int
        val weights: ByteArray

        init {
            val input = BinaryInput(data)
            require(input.readInt() == 0x474c4431)
            val count = input.readUnsignedShort()
            width = input.readUnsignedShort()
            labels = Array(count) { "" }
            groups = Array(count) { "" }
            repeat(count) {
                labels[it] = input.readUTF()
                groups[it] = input.readUTF()
            }
            weights = data.copyOfRange(input.position, data.size)
            require(weights.size == count * width)
        }
    }

    private fun firstCodePoint(
        text: String,
        index: Int = 0,
    ): Int {
        val first = text[index]
        val second = text.getOrNull(index + 1)
        return if (first.isHighSurrogate() && second != null && second.isLowSurrogate()) {
            0x10000 + ((first.code - 0xd800) shl 10) + second.code - 0xdc00
        } else {
            first.code
        }
    }

    private fun codePoints(text: String): IntArray {
        val result = IntArray(text.length)
        var index = 0
        var size = 0
        while (index < text.length) {
            val point = firstCodePoint(text, index)
            result[size++] = point
            index += if (point > 0xffff) 2 else 1
        }
        return if (size == result.size) result else result.copyOf(size)
    }

    private fun script(codePoint: Int): String =
        when (codePoint) {
            in 0x3040..0x30ff, in 0xff66..0xff9d -> "Kana"
            in 0x3400..0x9fff, in 0xf900..0xfaff -> "Han"
            in 0xac00..0xd7a3, in 0x1100..0x11ff -> "Hang"
            in 0x0400..0x052f -> "Cyrl"
            in 0x0600..0x06ff, in 0x0750..0x077f, in 0x08a0..0x08ff -> "Arab"
            in 0x0900..0x097f -> "Deva"
            in 0x0980..0x09ff -> "Beng"
            in 0x0a00..0x0a7f -> "Guru"
            in 0x0b80..0x0bff -> "Taml"
            in 0x0c00..0x0c7f -> "Telu"
            in 0x0d00..0x0d7f -> "Mlym"
            in 0x0d80..0x0dff -> "Sinh"
            in 0x0e00..0x0e7f -> "Thai"
            in 0x0370..0x03ff -> "Grek"
            in 0x0590..0x05ff -> "Hebr"
            in 0x0000..0x024f, in 0x1e00..0x1eff -> "Latn"
            else -> "unknown"
        }
}
