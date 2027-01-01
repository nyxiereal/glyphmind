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
        val points = codePoints(text)
        val counts = mutableMapOf<String, Int>()
        for (point in points) {
            if (UnicodeData.isLetter(point)) {
                val family = script(point)
                counts[family] = (counts[family] ?: 0) + 1
            }
        }
        val dominant = counts.maxByOrNull { it.value } ?: return Detection("unknown", 0f)
        val kana = counts["Kana"] ?: 0
        if (kana > 0 && kana + (counts["Han"] ?: 0) >= maxOf(2, dominant.value)) return Detection("ja", 0.99f)
        if (dominant.value < 2) return Detection("unknown", 0f)
        val candidates = model.candidates[dominant.key] ?: return Detection("unknown", 0f)
        if (candidates.size == 1) return Detection(model.labels[candidates.single()], 0.99f)
        val han = dominant.key == "Han"
        val normalized = if (han) points else normalize(points)
        if (dominant.key == "Latn" && lacksLatinEvidence(normalized, counts.size > 1)) return Detection("unknown", 0f)
        val features = if (han) hanFeatures(points) else features(normalized)
        if (features.isEmpty()) return Detection("unknown", 0f)
        var winner = -1
        var runnerUp = -1
        var best = Long.MIN_VALUE
        var second = Long.MIN_VALUE
        for (index in candidates) {
            val offset = index * model.width
            var score = 0L
            for (feature in features) score += model.weights[offset + feature]
            if (score > best) {
                second = best
                runnerUp = winner
                best = score
                winner = index
            } else if (score > second) {
                second = score
                runnerUp = index
            }
        }
        var gap = best - second
        val pair = minOf(winner, runnerUp) to maxOf(winner, runnerUp)
        model.wordScores[pair]?.let { table ->
            val evidence = wordScore(normalized, table)
            gap += if (winner == pair.first) evidence else -evidence
            if (gap < 0) winner = runnerUp
        }
        val margin = kotlin.math.abs(gap).toDouble() / 12 / sqrt(features.size.toDouble())
        val confidence = (1 - exp(-margin / 0.25)).toFloat()
        if (confidence < CONFIDENCE_THRESHOLD) return Detection("unknown", confidence)
        val language = model.labels[winner]
        if (language != "zh") return Detection(language, confidence)

        // The last row records Unihan variants. Shared characters give no evidence for either script.
        val variants = model.weights.size - model.width
        val balance = features.sumOf { model.weights[variants + it].toInt() }
        val tag =
            when {
                balance > 0 -> "zh-Hans"
                balance < 0 -> "zh-Hant"
                else -> "zh"
            }
        return Detection(tag, confidence)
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

        val targetGroups = model.groupsByLanguage[target].orEmpty()

        fun foreign(
            passage: String,
            distinctScript: Boolean = false,
        ): Boolean {
            val minimum = if (distinctScript) 2 else 3
            if (codePoints(passage).count(UnicodeData::isLetter) < minimum) return false
            val result = detect(passage)
            val threshold = if (distinctScript) CONFIDENCE_THRESHOLD else 0.95f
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
        for (passage in runs) {
            val group = codePoints(passage).firstOrNull(UnicodeData::isLetter)?.let(::script)
            val distinct = targetGroups.isNotEmpty() && (if (group == "Kana") "Han" else group) !in targetGroups
            if ((distinct || runs.size > 1) && foreign(passage, distinct)) return true
        }

        fun corroborated(
            passage: String,
            line: Boolean = false,
        ): Boolean {
            val words = passage.split(wordBreak).filter { codePoints(it).any(UnicodeData::isLetter) }
            if (words.size < 4) return false
            if (line && foreign(passage)) return true
            // A distinctive word can decide both overlapping windows in a closely related pair.
            var previous: String? = null
            for (i in 0..words.size - 3) {
                val result = detect(words.subList(i, i + 3).joinToString(" "))
                val language = canonicalLanguage(result.language)
                if (result.confidence < 0.95f || language == "unknown" || language == target) {
                    previous = null
                    continue
                }
                if (previous == language && !model.hasWordTable(target, language)) {
                    val surrounding = words.subList(maxOf(0, i - 2), minOf(words.size, i + 4)).joinToString(" ")
                    val expanded = detect(surrounding)
                    if (canonicalLanguage(expanded.language) == language && expanded.confidence >= 0.95f) return true
                }
                previous = language
            }
            return false
        }
        return corroborated(text) || ('\n' in text && text.lineSequence().any { corroborated(it, line = true) })
    }

    private val wordBreak = Regex("\\s+|[,;.!?，。！？]")
    private val adLib = Regex("(?:[ao]+h+|o+|y+e+a+h*|ha+|la+|na+|da+|ra+)")

    // Repeating a short refrain adds no evidence about its language.
    private fun lacksLatinEvidence(
        points: IntArray,
        mixed: Boolean,
    ): Boolean {
        var first: String? = null
        var start = 1
        var repeated = true
        var onlyAdLibs = true
        for (i in 1 until points.size) {
            if (points[i] != ' '.code) continue
            if (script(points[start]) == "Latn") {
                if (i - start > 5 || (start until i).any { points[it] !in 'a'.code..'z'.code }) return false
                val word = buildString { for (j in start until i) append(points[j].toChar()) }
                if (first == null) first = word
                if (first != word) repeated = false
                if (!adLib.matches(word)) onlyAdLibs = false
                if (!repeated && !onlyAdLibs) return false
            }
            start = i + 1
        }
        return first != null && (onlyAdLibs || (repeated && (mixed || first.length + 2 < points.size)))
    }

    private fun canonicalLanguage(code: String): String =
        when (val base = code.lowercase().replace('_', '-').substringBefore('-')) {
            "iw" -> "he"
            "in" -> "id"
            "tl" -> "fil"
            "no" -> "nb"
            else -> base
        }

    private fun hanFeatures(points: IntArray): IntArray {
        val result = IntArray(points.size)
        var size = 0
        for (point in points) {
            if (point in 0x4e00..0x9fff) result[size++] = point - 0x4e00
        }
        return result.copyOf(size)
    }

    private fun normalize(points: IntArray): IntArray =
        buildString {
            append(' ')
            for (point in points) {
                if (UnicodeData.isLetter(point) || UnicodeData.isMark(point)) {
                    append(UnicodeData.lowercase(point))
                } else if (last() != ' ') {
                    append(' ')
                }
            }
            if (length == 1 || last() != ' ') append(' ')
        }.let(::codePoints)

    // Only the two leading profiles compete on distinctive whole words.
    private fun wordScore(
        normalized: IntArray,
        table: Map<Int, Int>,
    ): Long {
        var score = 0L
        var hash = 2166136261u.toInt()
        for (i in 1 until normalized.size) {
            val point = normalized[i]
            if (point == ' '.code) {
                score += table[hash] ?: 0
                hash = 2166136261u.toInt()
            } else {
                hash = (hash xor point) * 16777619
            }
        }
        return score * 10
    }

    private fun features(normalized: IntArray): IntArray {
        val result = IntArray(normalized.size * 5)
        var size = 0
        for (i in normalized.indices) {
            var hash = 2166136261u.toInt()
            for (j in i until minOf(i + 5, normalized.size)) {
                hash = (hash xor normalized[j]) * 16777619
                if (normalized[j] == ' '.code && j == i) continue
                result[size++] = (hash.toUInt() % model.width.toUInt()).toInt()
                if (normalized[j] == ' '.code) break
            }
        }
        return result.copyOf(size)
    }

    private class Model(
        data: ByteArray,
    ) {
        val labels: Array<String>
        val wordScores: Map<Pair<Int, Int>, Map<Int, Int>>
        val groupsByLanguage: Map<String, List<String>>
        val candidates: Map<String, List<Int>>
        val width: Int
        val weights: ByteArray

        fun hasWordTable(
            a: String,
            b: String,
        ): Boolean =
            wordScores.keys.any { (left, right) ->
                (labels[left] == a && labels[right] == b) || (labels[left] == b && labels[right] == a)
            }

        init {
            val input = BinaryInput(data)
            require(input.readInt() == 0x474c4432)
            val count = input.readUnsignedShort()
            width = input.readUnsignedShort()
            labels = Array(count) { "" }
            val groups = Array(count) { "" }
            repeat(count) {
                labels[it] = input.readUTF()
                groups[it] = input.readUTF()
            }
            groupsByLanguage = groups.indices.groupBy({ canonicalLanguage(labels[it]) }, { groups[it] })
            candidates = groups.indices.groupBy { groups[it] }
            val active = candidates.values.filter { it.size > 1 }.flatten()
            require(width == 0xa000 - 0x4e00 && active.all { it < active.size })
            weights = input.readBytes((active.size + 1) * width)
            wordScores =
                buildMap {
                    repeat(input.readUnsignedShort()) {
                        val left = input.readUnsignedByte()
                        val right = input.readUnsignedByte()
                        require(left < right && right < active.size && groups[left] == groups[right])
                        val table =
                            buildMap<Int, Int> {
                                repeat(input.readUnsignedShort()) {
                                    require(put(input.readInt(), input.readUnsignedByte().toByte().toInt()) == null)
                                }
                            }
                        require(put(left to right, table) == null)
                    }
                }
            input.requireEnd()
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
            result[size++] = if (point in 0xff21..0xff3a || point in 0xff41..0xff5a) point - 0xfee0 else point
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
