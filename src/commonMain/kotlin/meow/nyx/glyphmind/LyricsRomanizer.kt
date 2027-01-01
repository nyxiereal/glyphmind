/*
 * Metrolist Project (C) 2026
 * SPDX-License-Identifier: GPL-3.0-only
 * Ported from Metrolist; contributors include l6t9. See NOTICE.md and upstream history.
 */

package meow.nyx.glyphmind

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class LyricsRomanizer(
    private val dictionaries: DictionaryPacks? = null,
) {
    private fun ensureData(): Boolean = DataTables.isReady || dictionaries?.let(DataTables::loadInstalled) == true

    private fun containsKana(text: String): Boolean = text.any { it in 'ぁ'..'ゖ' || it in 'ァ'..'ヺ' || it in 'ｦ'..'ﾝ' }

    private val preparationMutex = Mutex()
    private val japanese = MutableStateFlow<JapaneseDictionary?>(null)
    private val mandarin = MutableStateFlow<MandarinTable?>(null)

    private fun installedJapanese(): JapaneseDictionary? {
        japanese.value?.let { return it }
        val loaded = dictionaries?.readInstalled(Dictionaries.japanese)?.let(::JapaneseDictionary) ?: return null
        japanese.compareAndSet(null, loaded)
        return japanese.value
    }

    private fun installedMandarin(): MandarinTable? {
        mandarin.value?.let { return it }
        val loaded = dictionaries?.readInstalled(Dictionaries.mandarin)?.let(::MandarinTable) ?: return null
        mandarin.compareAndSet(null, loaded)
        return mandarin.value
    }

    /** Downloads packs needed by enabled romanization. Install failures propagate to the host. */
    suspend fun prepareDictionariesIfNeeded(
        fullText: String,
        enabledLanguages: Set<String>,
    ): Boolean =
        preparationMutex.withLock {
            val store = dictionaries ?: return@withLock false
            if (requiredDictionaries(fullText, enabledLanguages).isEmpty()) return@withLock false
            DataTables.prepare(store)
            val packs = requiredDictionaries(fullText, enabledLanguages)
            for (pack in packs) {
                if (pack == Dictionaries.japanese && japanese.value == null) japanese.value = JapaneseDictionary(store.install(pack))
                if (pack == Dictionaries.mandarin && mandarin.value == null) mandarin.value = MandarinTable(store.install(pack))
            }
            packs.isNotEmpty()
        }

    fun requiredDictionaries(
        fullText: String,
        enabledLanguages: Set<String>,
    ): Set<DictionaryPack> =
        buildSet {
            val needsCore =
                fullText.any { char ->
                    when (val script = romanizationScript(char)) {
                        "CJK" -> "Japanese" in enabledLanguages || "Chinese" in enabledLanguages
                        "Cyrillic" -> enabledLanguages.any { it in cyrillicLanguages }
                        else -> script != null && script in enabledLanguages
                    }
                } || (containsJapaneseKanji(fullText) && ("Japanese" in enabledLanguages || "Chinese" in enabledLanguages))
            if (needsCore) add(Dictionaries.core)
            val prefersJapanese = prefersJapaneseHanReading(fullText, enabledLanguages)
            fullText.lineSequence().forEach { line ->
                romanizeScriptRuns(normalizeKana(line)) { part, _ ->
                    if (usesJapaneseReading(part, enabledLanguages, prefersJapanese)) {
                        add(Dictionaries.japanese)
                    } else if ("Chinese" in enabledLanguages && containsJapaneseKanji(part)) {
                        add(Dictionaries.mandarin)
                    }
                    part
                }
            }
        }

    fun romanizeMandarin(text: String): String = if (ensureData()) installedMandarin()?.romanize(text) ?: text else text

    fun romanizeJapanese(text: String): String {
        if (text.isBlank() || !ensureData()) return text
        val normalized = normalizeKana(text)
        val tokenizer = installedJapanese() ?: return if (containsJapaneseKanji(normalized)) text else romanizeKana(normalized)
        val tokens = tokenizer.tokenize(normalized)
        val compounds = DataTables.map("Lyrics.japaneseCompounds")
        var skipUntil = 0
        val readings =
            tokens.mapIndexedNotNull { i, token ->
                if (i < skipUntil) return@mapIndexedNotNull null
                for ((surface, reading) in compounds) {
                    if (!surface.startsWith(token.surface)) continue
                    var end = i
                    val joinedSurface = StringBuilder()
                    while (end < tokens.size && joinedSurface.length < surface.length) joinedSurface.append(tokens[end++].surface)
                    if (joinedSurface.toString() == surface) {
                        skipUntil = end
                        return@mapIndexedNotNull reading
                    }
                }
                val next = tokens.getOrNull(i + 1)
                if (next != null) {
                    val counter =
                        if (next.surface == "人") personCounterReading(tokens, i) else contractedCounterReading(token, next)
                    if (counter != null) {
                        skipUntil = i + 2
                        return@mapIndexedNotNull counter
                    }
                }
                // IPADIC changes ヴ to バ in words such as ヴァイオリン. Keep the spelling local to the loanword.
                if ('ヴ' in token.surface && token.surface.all { it in 'ァ'..'ヺ' || it == 'ー' }) return@mapIndexedNotNull token.surface
                if (token.reading.isBlank() && containsJapaneseKanji(token.surface)) return text
                token.reading.ifBlank { token.surface }.takeIf(String::isNotBlank)
            }
        val joined =
            buildString {
                readings.forEachIndexed { i, reading ->
                    append(reading)
                    val next = readings.getOrNull(i + 1) ?: return@forEachIndexed
                    // IPADIC can split off a small kana or a colloquial long vowel, as in いーよ and やったぁ.
                    if (reading.last() !in "っッ" && next.first() !in "ーぁぃぅぇぉゃゅょァィゥェォャュョ") append(' ')
                }
            }
        return romanizeKana(joined)
            .replace(Regex(" {2,}"), " ")
            .replace(Regex("\\s+([、，。！？,.!?;:」』）】〉》])"), "$1")
            .replace(Regex("([「『（【〈《])\\s+"), "$1")
            .replace(Regex("([、，。！？,.!?;:])(?=[a-zA-Z0-9])"), "$1 ")
            .trim()
    }

    // IPADIC splits 一人/二人 into 一/イチ + 人/ニン; 十一人 and 千二人 keep the regular reading.
    private fun personCounterReading(
        tokens: List<JapaneseDictionary.Token>,
        index: Int,
    ): String? {
        val number = tokens[index].surface
        if (number == "四" || number == "4" || number == "４") return "ヨニン"
        val previous = tokens.getOrNull(index - 1)?.surface?.lastOrNull()
        if (previous != null && previous in japaneseNumerals) return null
        return DataTables.map("Lyrics.personCounters")[number]
    }

    private val japaneseNumerals: String get() = DataTables.string("Lyrics.japaneseNumerals")

    private val maxAlignmentCells = 250_000L
    private val kana: Map<String, String> get() = DataTables.map("Lyrics.kana")

    private val cyrillic: Map<Char, String> get() = DataTables.chars("Lyrics.cyrillic")

    fun stripAccents(text: String): String {
        if (!ensureData()) return text
        val accents = DataTables.chars("Lyrics.accents")
        return text.map { accents[it] ?: it.toString() }.joinToString("")
    }

    fun romanizeIsolatedWord(text: String): String {
        if (text.isBlank() || !ensureData()) return text
        val enabledLanguages = cyrillicLanguages + setOf("Japanese", "Chinese", "Korean", "Arabic", "Hindi", "Punjabi", "Thai")
        val raw =
            romanizeScriptRuns(normalizeKana(text)) { part, _ ->
                romanizeLine(text, part, enabledLanguages, detectionText = part) ?: part
            }.ifBlank { text }
        return stripAccents(raw)
    }

    suspend fun prepareJapaneseRomanizationIfNeeded(
        fullText: String,
        enabledLanguages: Set<String>,
        prepare: suspend () -> Boolean = {
            dictionaries?.let { store ->
                DataTables.prepare(store)
                japanese.value = JapaneseDictionary(store.install(Dictionaries.japanese))
                true
            } ?: false
        },
    ): Boolean {
        if (Dictionaries.japanese !in requiredDictionaries(fullText, enabledLanguages)) {
            return false
        }
        return prepare()
    }

    private fun usesJapaneseReading(
        line: String,
        enabledLanguages: Set<String>,
        prefersJapaneseHan: Boolean?,
    ): Boolean {
        if ("Japanese" !in enabledLanguages) return false
        if (containsKana(line)) return true
        if (!containsJapaneseKanji(line)) return false
        if ("Chinese" !in enabledLanguages) return true
        // Latin ad libs should not decide how to read the Han characters.
        val han = line.filter { it in '\u4e00'..'\u9fff' }
        if (han.length < 2) return prefersJapaneseHan == true
        val detection = LanguageDetector.detect(han)
        if (prefersJapaneseHan != null && han.length <= 2 && detection.confidence < 0.95f) return prefersJapaneseHan
        return when (detection.language) {
            "ja" -> true
            "zh", "zh-Hans", "zh-Hant" -> false
            else -> prefersJapaneseHan == true
        }
    }

    suspend fun romanize(
        fullText: String,
        line: String,
        enabledLanguages: Set<String>,
        cyrillicByLine: Boolean,
    ): String? =
        withContext(Dispatchers.Default) {
            if (!ensureData()) return@withContext null
            val input = if ("Japanese" in enabledLanguages) normalizeKana(line) else line
            romanizeScriptRuns(input) { part, _ ->
                romanizeLine(fullText, part, enabledLanguages, detectionText = if (cyrillicByLine) line else fullText) ?: part
            }.takeIf { it.isNotBlank() && it != line }
        }

    private fun romanizeLine(
        fullText: String,
        line: String,
        enabledLanguages: Set<String>,
        detectionText: String,
    ): String? {
        val hasCjk = containsJapaneseKanji(line)
        val isJapanese =
            "Japanese" in enabledLanguages &&
                (
                    containsKana(line) ||
                        (hasCjk && usesJapaneseReading(line, enabledLanguages, prefersJapaneseHanReading(fullText, enabledLanguages)))
                )
        val isChinese = !isJapanese && "Chinese" in enabledLanguages && hasCjk

        return when {
            isJapanese -> {
                romanizeJapanese(line)
            }

            isChinese -> {
                romanizeMandarin(line)
            }

            "Korean" in enabledLanguages && line.any { it in '\uac00'..'\ud7a3' || it in '\u1100'..'\u11ff' } -> {
                romanizeHangul(line)
            }

            "Arabic" in enabledLanguages && line.any { it in '\u0600'..'\u06ff' } -> {
                romanizeArabic(line)
            }

            "Hindi" in enabledLanguages && line.any { it in '\u0900'..'\u097f' } -> {
                romanizeIndic(line, punjabi = false)
            }

            "Punjabi" in enabledLanguages && line.any { it in '\u0a00'..'\u0a7f' } -> {
                romanizeIndic(line, punjabi = true)
            }

            "Thai" in enabledLanguages && line.any { it in '\u0e00'..'\u0e7f' } -> {
                romanizeThai(line)
            }

            enabledLanguages.any { it in cyrillicLanguages } && detectionText.any { it in '\u0400'..'\u04ff' } -> {
                romanizeCyrillic(line, detectionText, enabledLanguages)
            }

            else -> {
                null
            }
        }?.takeIf { it.isNotBlank() && it != line }
    }

    private fun romanizationScript(char: Char): String? =
        when (char.code) {
            in 0x3040..0x30ff, in 0x3400..0x9fff, in 0xf900..0xfaff, in 0xff66..0xff9f -> "CJK"
            in 0xac00..0xd7a3, in 0x1100..0x11ff -> "Korean"
            in 0x0600..0x06ff -> "Arabic"
            in 0x0900..0x097f -> "Hindi"
            in 0x0a00..0x0a7f -> "Punjabi"
            in 0x0e00..0x0e7f -> "Thai"
            in 0x0400..0x052f -> "Cyrillic"
            else -> if (char.isLetter()) "Other" else null
        }

    private fun romanizationRuns(text: String): List<IntRange> {
        val scripts = text.mapNotNull(::romanizationScript).filterNot { it == "Other" }.toSet()
        val mixedCjkPassages = "CJK" in scripts && text.any { it in "。！？!?;；\n" } && containsKana(text)
        if (scripts.size < 2 && !mixedCjkPassages) return listOf(text.indices)
        return buildList {
            var start = 0
            var script: String? = null

            fun appendRun(end: Int) {
                if (start < end) add(start until end)
                start = end
            }
            for (index in text.indices) {
                if (mixedCjkPassages && text[index] in "。！？!?;；\n") {
                    appendRun(index + 1)
                    script = null
                    continue
                }
                val next = romanizationScript(text[index]) ?: continue
                if (script != null && next != script) appendRun(index)
                script = next
            }
            appendRun(text.length)
        }
    }

    private fun romanizeScriptRuns(
        text: String,
        convert: (String, Int) -> String,
    ): String {
        val runs = romanizationRuns(text)
        if (runs.size == 1) return convert(text, 0)
        return runs.joinToString("") { range ->
            val part = text.substring(range)
            val leading = part.takeWhile(Char::isWhitespace)
            leading + convert(part.trim(), range.first + leading.length) +
                if (part.isNotBlank()) part.takeLastWhile(Char::isWhitespace) else ""
        }
    }

    suspend fun romanizeWords(
        fullText: String,
        line: String,
        words: List<WordTimestamp>,
        enabledLanguages: Set<String>,
        cyrillicByLine: Boolean,
    ): Pair<String, List<WordTimestamp>>? =
        withContext(Dispatchers.Default) {
            if (words.isEmpty()) return@withContext null
            val sourceText = words.joinToString("") { it.text + if (it.hasTrailingSpace) " " else "" }
            val lineToProcess = sourceText.trim().ifBlank { line }
            val lineRoman = romanize(fullText, lineToProcess, enabledLanguages, cyrillicByLine) ?: return@withContext null

            val prefersJapanese = prefersJapaneseHanReading(fullText, enabledLanguages)
            val isJapanese = usesJapaneseReading(normalizeKana(lineToProcess), enabledLanguages, prefersJapanese)
            val guideTexts = normalizeTimedKana(words, "Japanese" in enabledLanguages)
            val guideSource = guideTexts.mapIndexed { i, text -> text + if (words[i].hasTrailingSpace) " " else "" }.joinToString("")
            val passages =
                romanizationRuns(guideSource).map { range ->
                    val passage = guideSource.substring(range)
                    val japanese = usesJapaneseReading(passage, enabledLanguages, prefersJapanese)
                    val chinese = !japanese && "Chinese" in enabledLanguages && containsJapaneseKanji(passage)
                    Triple(range, japanese, chinese)
                }

            var sourceOffset = 0
            val isolatedGuides =
                words
                    .mapIndexed { wordIndex, word ->
                        val wordOffset = sourceOffset
                        val wordEnd = wordOffset + guideTexts[wordIndex].length
                        sourceOffset = wordEnd + if (word.hasTrailingSpace) 1 else 0
                        passages.joinToString("") { (range, japanesePassage, chinesePassage) ->
                            val start = maxOf(wordOffset, range.first)
                            val end = minOf(wordEnd, range.last + 1)
                            if (start >= end) return@joinToString ""
                            val part = guideSource.substring(start, end)
                            val leading = part.takeWhile(Char::isWhitespace)
                            val trailing = if (part.isNotBlank()) part.takeLastWhile(Char::isWhitespace) else ""
                            val content = part.trim()
                            val converted =
                                when {
                                    japanesePassage -> {
                                        romanizeJapanese(content)
                                    }

                                    chinesePassage -> {
                                        romanizeMandarin(content)
                                    }

                                    else -> {
                                        romanizeLine(
                                            fullText,
                                            content,
                                            enabledLanguages,
                                            detectionText = if (cyrillicByLine) lineToProcess else fullText,
                                        ) ?: content
                                    }
                                }
                            leading + converted + trailing
                        }
                    }.let { if (isJapanese) doubleSplitSokuon(words, it) else it }
            val aligned = alignRomanizationAnchors(lineRoman, isolatedGuides, words)
            val romanWords =
                words.mapIndexed { i, word ->
                    val alignedText = aligned[i]
                    word.copy(text = if (word.hasTrailingSpace) alignedText.trimEnd() else alignedText)
                }

            val wordJoinedText = romanWords.joinToString("") { it.text + if (it.hasTrailingSpace) " " else "" }.trim()
            val finalRomanText = if (wordJoinedText.isNotBlank()) wordJoinedText else lineRoman

            Pair(finalRomanText, romanWords)
        }

    private fun normalizeTimedKana(
        words: List<WordTimestamp>,
        enabled: Boolean,
    ): List<String> {
        if (!enabled) return words.map { it.text }
        val texts = words.map { normalizeKana(it.text) }.toMutableList()
        for (index in 1 until texts.size) {
            while (texts[index].firstOrNull()?.let { it in "\u3099\u309a\u309b\u309c" } == true) {
                var previous = index - 1
                while (previous > 0 && texts[previous].isEmpty() && !words[previous].hasTrailingSpace) previous--
                if (words[previous].hasTrailingSpace || texts[previous].isEmpty()) break
                val composed = normalizeKana(texts[previous].last().toString() + texts[index].first())
                if (composed.length != 1) break
                texts[previous] = texts[previous].dropLast(1) + composed
                texts[index] = texts[index].drop(1)
            }
        }
        return texts
    }

    // A small tsu split from its following syllable has no kana to double, so borrow the next guide's consonant.
    private fun doubleSplitSokuon(
        words: List<WordTimestamp>,
        guides: List<String>,
    ): List<String> =
        guides.mapIndexed { i, guide ->
            val endsWithSokuon =
                words[i]
                    .text
                    .let(::normalizeKana)
                    .trimEnd()
                    .lastOrNull()
                    ?.let { it == 'っ' || it == 'ッ' } == true
            val consonant = guides.getOrNull(i + 1)?.firstOrNull()?.let(::doubledConsonant)
            if (endsWithSokuon && !words[i].hasTrailingSpace && consonant != null) guide + consonant else guide
        }

    private fun doubledConsonant(initial: Char): Char? =
        when (initial) {
            'c' -> 't'
            in "bdfghjkpstvz" -> initial
            else -> null
        }

    private fun prefersJapaneseHanReading(
        fullText: String,
        enabledLanguages: Set<String>,
    ): Boolean? {
        if ("Chinese" !in enabledLanguages) return true
        if ("Japanese" !in enabledLanguages) return false
        var japaneseLines = 0
        var hanOnlyLines = 0
        fullText.lineSequence().forEach { line ->
            when {
                containsKana(line) -> japaneseLines++
                line.any { it in '\u3400'..'\u9fff' } -> hanOnlyLines++
            }
        }
        if (japaneseLines == 0 && hanOnlyLines < 2) return null
        return japaneseLines > 0 && japaneseLines >= hanOnlyLines
    }

    fun alignRomanizationAnchors(
        fullText: String,
        romanizedGuides: List<String>,
        words: List<WordTimestamp>,
    ): List<String> {
        val n = fullText.length
        val m = romanizedGuides.size

        if (m == 0) return emptyList()
        if (n == 0) return romanizedGuides.map { "" }
        if ((m + 1L) * (n + 1L) > maxAlignmentCells) return romanizedGuides

        if (m == 1) return listOf(fullText)
        if (romanizedGuides.all { it.isBlank() }) {
            val first = words.indexOfFirst { it.text.isNotBlank() }.coerceIn(0, m - 1)
            return List(m) { if (it == first) fullText else "" }
        }

        var previous = DoubleArray(n + 1) { Double.MAX_VALUE }
        var current = DoubleArray(n + 1)
        val path = Array(m) { IntArray(n + 1) }

        previous[0] = 0.0
        for (i in romanizedGuides.indices) {
            val word = words.getOrNull(i)
            val original = word?.text.orEmpty()
            val isolated = romanizedGuides[i]
            val unchanged = isolated == original && isolated.isNotBlank() && fullText.contains(isolated.trim())
            val isLatin = word != null && isPurelyLatinScript(original)
            val trailingSpace = word?.hasTrailingSpace == true
            // Supply a neutral vowel or silent onset to read a jamo split from its syllable.
            val jamo = isolated.singleOrNull()?.takeIf { !unchanged && isolated == original && DataTables.isReady }
            val guide =
                when (jamo) {
                    in '\u1100'..'\u1112' -> romanizeHangul("${jamo}ᅡ").dropLast(1)
                    in '\u1161'..'\u1175' -> romanizeHangul("ᄋ$jamo")
                    in '\u11a8'..'\u11c2' -> romanizeHangul("아$jamo").drop(1)
                    else -> isolated
                }
            val minLen =
                when {
                    isLatin && unchanged -> (guide.length - 1).coerceAtLeast(1)
                    guide.isNotEmpty() && guide.isBlank() && fullText.contains(guide) -> 1
                    else -> 0
                }
            val maxLen =
                when {
                    guide.isEmpty() -> if (trailingSpace) 1 else 0
                    isLatin -> guide.length + 3
                    else -> (guide.length * 3 + 3).coerceAtLeast(15)
                }

            // The consonant borrowed by a small tsu can disappear before a vowel.
            val skipCost =
                when {
                    guide.isBlank() -> 0.0
                    original.length == 1 && original[0] in "っッｯ" -> 1.5
                    isLatin -> 50.0
                    else -> guide.trim().length * 1.8 + 0.5
                }

            for (j in 0..n) {
                var bestLocalCost = Double.MAX_VALUE
                var bestPrevJ = -1

                for (len in minLen..minOf(j, maxLen)) {
                    val k = j - len
                    if (previous[k] == Double.MAX_VALUE) continue

                    val candidate = fullText.substring(k, j)
                    if (guide.isEmpty() && candidate.isNotBlank()) continue
                    if (unchanged && candidate.trim() != guide.trim()) continue
                    val segmentCost = if (candidate.isBlank()) skipCost else calculateMatchCost(candidate, guide, isLatin)
                    val spaceBonus = if (trailingSpace && candidate.endsWith(' ')) 1.0 else 0.0
                    val totalCost = previous[k] + segmentCost - spaceBonus

                    if (totalCost < bestLocalCost || (totalCost == bestLocalCost && candidate == guide)) {
                        bestLocalCost = totalCost
                        bestPrevJ = k
                    }
                }

                current[j] = bestLocalCost
                path[i][j] = bestPrevJ
            }
            val temp = previous
            previous = current
            current = temp
        }

        if (previous[n] == Double.MAX_VALUE) return romanizedGuides

        val results = MutableList(m) { "" }
        var end = n
        for (i in romanizedGuides.indices.reversed()) {
            val start = path[i][end]
            results[i] = fullText.substring(start, end)
            end = start
        }
        return results
    }

    private fun calculateMatchCost(
        candidate: String,
        guide: String,
        isLatin: Boolean,
    ): Double {
        val cTrim = candidate.trim()
        val gTrim = guide.trim()

        val cLower = stripAccents(cTrim.lowercase())
        val gLower = stripAccents(gTrim.lowercase())

        if (isLatin) {
            val dist = levenshteinDistance(cLower, gLower).toDouble()
            return dist * 50.0 + (kotlin.math.abs(candidate.length - guide.length) * 0.5)
        }

        val gLatin = gLower.filter { char -> char.isWhitespace() || char in 'a'..'z' || char in '0'..'9' }
        val cjkCount = gLower.count { char -> char.code >= 0x3000 }
        val hasTrailingSpace = candidate.endsWith(" ")
        val bonus = if (hasTrailingSpace) -0.5 else 0.0

        if (cjkCount > 0) {
            val expectedLen = (gLatin.length + cjkCount * 2).coerceAtLeast(1)
            val lenDiff = kotlin.math.abs(cTrim.length - expectedLen)
            val latinDist =
                if (gLatin.isNotEmpty()) {
                    val cLatin = cLower.filter { char -> char.isWhitespace() || char in 'a'..'z' || char in '0'..'9' }
                    levenshteinDistance(cLatin, gLatin).toDouble()
                } else {
                    0.0
                }
            return latinDist * 5.0 + (lenDiff * 0.8) + bonus
        }

        val dist = levenshteinDistance(cLower, gLower).toDouble()
        val lenDiff = kotlin.math.abs(cTrim.length - gTrim.length)
        return dist + (lenDiff * 0.8) + bonus
    }

    private fun levenshteinDistance(
        s1: String,
        s2: String,
    ): Int {
        if (s1 == s2) return 0
        if (s1.isEmpty()) return s2.length
        if (s2.isEmpty()) return s1.length

        val row = IntArray(s2.length + 1) { it }
        for (i in s1.indices) {
            var diagonal = row[0]
            row[0] = i + 1
            for (j in s2.indices) {
                val above = row[j + 1]
                row[j + 1] = minOf(above + 1, row[j] + 1, diagonal + if (s1[i] == s2[j]) 0 else 1)
                diagonal = above
            }
        }
        return row.last()
    }

    fun isPurelyLatinScript(text: String): Boolean {
        if (text.isBlank()) return true
        return text.all { char ->
            char.isWhitespace() || char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"
        }
    }

    private val cyrillicLanguages = setOf("Russian", "Ukrainian", "Serbian", "Bulgarian", "Belarusian", "Kyrgyz", "Macedonian")

    private fun romanizeCyrillic(
        text: String,
        detectionText: String,
        enabledLanguages: Set<String>,
    ): String {
        val languages = enabledLanguages.intersect(cyrillicLanguages)
        val language =
            if (languages.size == 1) {
                languages.single()
            } else {
                val sample =
                    buildString(detectionText.length) {
                        for (char in detectionText) {
                            append(if (char in '\u0400'..'\u052f' || char.isWhitespace()) char else ' ')
                        }
                    }
                val detected = LanguageDetector.detect(sample).language
                val name =
                    when (detected) {
                        "uk" -> "Ukrainian"
                        "bg" -> "Bulgarian"
                        "be" -> "Belarusian"
                        "ky" -> "Kyrgyz"
                        "mk" -> "Macedonian"
                        "sr" -> "Serbian"
                        "ru" -> "Russian"
                        else -> null
                    }
                name?.takeIf { it in languages } ?: "Russian".takeIf { it in languages } ?: return text
            }
        val overrides = if (language == "Russian") emptyMap() else DataTables.chars("Lyrics.cyrillic$language")
        val base = cyrillic
        val beforeYe =
            when (language) {
                "Russian" -> "аеёиоуыэюяйъь"
                "Belarusian" -> "аеёіоуыэюяўь"
                else -> null
            }
        val normalized =
            text
                .replace("е\u0308", "ё")
                .replace("Е\u0308", "Ё")
                .replace("и\u0306", "й")
                .replace("И\u0306", "Й")
                .replace("і\u0308", "ї")
                .replace("І\u0308", "Ї")
                .replace("у\u0306", "ў")
                .replace("У\u0306", "Ў")
                .replace("г\u0301", "ѓ")
                .replace("Г\u0301", "Ѓ")
                .replace("к\u0301", "ќ")
                .replace("К\u0301", "Ќ")
                .replace("и\u0300", "ѝ")
                .replace("И\u0300", "Ѝ")
                .replace("е\u0300", "ѐ")
                .replace("Е\u0300", "Ѐ")

        fun neighbor(
            index: Int,
            step: Int,
        ): Char? {
            var i = index + step
            while (i in normalized.indices && normalized[i] in '\u0300'..'\u036f') i += step
            return normalized.getOrNull(i)?.takeIf { it in '\u0400'..'\u052f' }
        }

        return buildString(normalized.length) {
            normalized.forEachIndexed { index, char ->
                if (char !in '\u0400'..'\u052f') {
                    append(char)
                    return@forEachIndexed
                }
                val lower = char.lowercaseChar()
                val previous = neighbor(index, -1)
                val mapped =
                    when {
                        lower == 'е' && beforeYe != null && (previous == null || previous.lowercaseChar() in beforeYe) -> "ye"
                        lower == 'г' && previous?.lowercaseChar() == 'з' && language == "Ukrainian" -> "gh"
                        else -> overrides[lower] ?: base[lower]
                    }
                append(
                    when {
                        mapped == null -> char.toString()
                        !char.isUpperCase() -> mapped
                        previous?.isUpperCase() == true || neighbor(index, 1)?.isUpperCase() == true -> mapped.uppercase()
                        else -> mapped.replaceFirstChar(Char::uppercaseChar)
                    },
                )
            }
        }
    }

    fun romanizeKana(text: String): String {
        if (!ensureData()) return text
        val readings = kana
        val normalized =
            buildString(text.length) {
                for (char in normalizeKana(text)) append(if (char in 'ァ'..'ヶ') (char.code - 0x60).toChar() else char)
            }
        return buildString(normalized.length * 2) {
            var index = 0
            while (index < normalized.length) {
                val char = normalized[index]
                if (char == 'ー') {
                    val lastVowel = lastOrNull()?.lowercaseChar()?.takeIf { it in "aeiou" }
                    if (lastVowel != null) append(lastVowel)
                    index++
                    continue
                }
                if (char == 'っ') {
                    index++
                    continue
                }
                val pair =
                    if (index + 1 < normalized.length && normalized[index + 1] in "ゃゅょぁぃぅぇぉゎ") {
                        val key = normalized.substring(index, index + 2)
                        readings[key]
                    } else {
                        null
                    }
                val reading = pair ?: readings[char.toString()]
                if (reading == null) {
                    append(char)
                } else {
                    val initial = reading.first()
                    when (normalized.getOrNull(index - 1)) {
                        'ん' -> if (initial in "aeiouy") append('\'')
                        'っ' -> doubledConsonant(initial)?.let { append(it) }
                    }
                    append(reading)
                }
                index += if (pair == null) 1 else 2
            }
        }
    }
}
