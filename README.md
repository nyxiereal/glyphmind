# glyphmind

Pure common Kotlin romanization and local language detection for lyrics. Targets are JVM, iOS arm64, iOS Simulator arm64 and iOS x64. Android consumes the JVM variant. There is no Android target, HTTP client, JavaScript or platform transliteration API.

## Install

```kotlin
repositories {
    maven("https://jitpack.io") {
        content { includeGroup("com.github.nyxiereal.glyphmind") }
    }
}

commonMain.dependencies {
    implementation("com.github.nyxiereal.glyphmind:glyphmind:0.3.0")
}
```

Kotlin 2.4.21 and coroutines 1.11.0 match Metrolist. The only other runtime dependency is kotlinx-io 0.9.1 for common filesystem operations. JitPack uses JDK 21 and Gradle module metadata. JitPack publishes the multiplatform modules under the `com.github.nyxiereal.glyphmind` group.

## API

```kotlin
import meow.nyx.glyphmind.DictionaryFetch
import meow.nyx.glyphmind.DictionaryPacks
import meow.nyx.glyphmind.LanguageDetector
import meow.nyx.glyphmind.LyricsRomanizer

fun dictionaries(
    storageDirectory: String,
    fetch: DictionaryFetch,
): DictionaryPacks = DictionaryPacks(storageDirectory, fetch)

suspend fun example(packs: DictionaryPacks): String? {
    val engine = LyricsRomanizer(packs)
    LanguageDetector.prepare(packs)
    val detection = LanguageDetector.detect("君のことが好き")
    val lyrics = "君のことが好き"
    val languages = setOf("Japanese", "Chinese")
    engine.prepareDictionariesIfNeeded(lyrics, languages)
    return engine.romanize(lyrics, lyrics, languages, cyrillicByLine = false)
}
```

`Detection` contains a BCP-47 `language` and a `Float` confidence score. It can return `zh` when Chinese is clear but its writing system is uncertain. `detectLines` preserves order and returns `unknown` for punctuation, empty or uncertain lines. `languageShare` weights each line's decision by letter count, retains uncertain letters under `unknown`, and ignores lines without letters. There is no default language. `hasForeignPassage(text, targetLanguage)` checks whole lines, script runs and overlapping three-word passages. It treats regional tags as the same base language. Same-script windows require adjacent agreement and a 0.95 margin score that survives surrounding context; distinct foreign scripts can use two-letter passages.

`LyricsRomanizer()` keeps source text unchanged until downloaded core data is available. `LanguageDetector.prepare(packs)` downloads and verifies core before synchronous detection. Romanizer preparation also installs core, then Japanese or Mandarin data when needed. Before core is ready, detection returns `unknown`, language shares are empty and foreign-passage checks return false. Hosts must await preparation and handle its failure before making translation decisions. There are no bundled lookup tables or detector weights. `requiredDictionaries` lets a host inspect download needs. Downloads run only through the supplied `DictionaryFetch`, one inclusive byte range of at most 1 MiB per call, which maps to an HTTP `Range: bytes=first-last` request. Return exactly the requested bytes, bound the response to the range length, honor cancellation and apply per-request HTTP timeouts. Completed ranges persist across failures, so a slow or interrupted connection resumes instead of restarting. Preparation throws on failed installs so the host can report or retry the failure while retaining fallback text. Construct one long-lived romanizer per application storage directory.

`romanizeWords` accepts Glyphmind `WordTimestamp` values and preserves their timing and flags. `alignRomanizationAnchors`, `romanizeIsolatedWord`, `romanizeKana`, `romanizeJapanese`, `romanizeMandarin`, `stripAccents` and `isPurelyLatinScript` expose the ported behavior. The enabled-language names match Metrolist's settings: Japanese, Chinese, Korean, Arabic, Hindi, Punjabi, Thai, Russian, Ukrainian, Serbian, Bulgarian, Belarusian, Kyrgyz and Macedonian. Unknown setting names enable no additional conversion.

Mixed-script lines convert each enabled script. Kana width and voicing, modern decomposed Hangul, Arabic hamza and common decomposed Cyrillic letters receive equivalent readings. Indic vowel signs replace inherent vowels, and Korean handles liaison, liquid/nasal assimilation and palatalization. Cyrillic uses the selected language's mappings. One enabled Cyrillic language selects it explicitly; with several enabled, `cyrillicByLine` chooses line or song detection, with Russian as the fallback when enabled.

Japanese uses a Kotlin port of Kuromoji NORMAL-mode Viterbi tokenization. Confident Han-only passage detection can override the song-level Japanese/Chinese heuristic; single characters and uncertain passages retain that context. Mandarin uses the pinned phrase readings with traditional-character corrections and preserves foreign words and supplementary characters. Dictionary and pronunciation ambiguities still apply. [Song review and remaining limits](docs/song-review.md) records the regression coverage.

## Dictionary packs

Core is pinned to GitHub release tag `dict-v2`. The compatible Japanese and Mandarin packs retain their `dict-v1` URLs. All packs download separately and are absent from library artifacts. See [formats and installation](docs/packs.md) for checksums, staging, atomic rename and failure behavior. Core includes the existing Arabic lexicon and all script lookup tables. No separately sourced Arabic or Hindi exception dataset has been integrated.

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `core.gmd` | 706,349 | `0829fe3116cf0b04f490fc249ba552c54b4b203f40cb06aad5280d6264d7adfd` |
| `japanese.gjp` | 14,488,108 | `cc2436efdc09470f779e62eb370c92c28e6e3be9ab58bc1684329fb496bae4d8` |
| `mandarin.bin` | 264,352 | `ed3f75c21aadf72819f226ab47d17ccc35166c1acc2e2d0ae1d0801ea77f4fa0` |

## Detector model and accuracy

The downloaded model uses hashed character 1-5 grams with 12,288 bins and signed 8-bit weights per language. Script checks narrow the candidates before scoring. Shared Unicode 16 tables classify letters and marks and lowercase code points, including supplementary characters, consistently across JVM, Native and Python. Core supplies the model and Unicode tables after verified preparation, without platform resource APIs. Confidence is an uncalibrated score margin with a 0.55 acceptance threshold, not a probability of correctness.

Training combines FLORES-200 dev rows 1-800 with a committed, attributed Tatoeba snapshot. The Tatoeba split is selected by a stable text hash before training. FLORES devtest and Tatoeba test rows are excluded from fitting. All download URLs, source checksums, snapshot checksums and model checksums are committed. [NOTICE.md](NOTICE.md) records authors, transformations and license terms.

The binary model is **676,406 bytes**, within the **706,349-byte** core download. Measured exact-tag accuracy, counting unknown and script-unspecified `zh` as incorrect, is **96.03%** on FLORES devtest and **91.90%** on the held-out Tatoeba sample. These are sentence benchmarks, not measured lyric accuracy.

Short words, names, code-switching, Bosnian/Croatian, Indonesian/Malay and Scandinavian languages are harder. Latin Serbian and Arabic-script Malay are not separately trained classes. Chinese text shared by both writing systems may be unknown or receive either Chinese tag. Hindi in Latin script is not a trained class. Do not treat a confident score as a semantic guarantee or use unknown as English. Applications should keep manual translation available.

| Language | FLORES accuracy | FLORES unknown | Tatoeba n | Tatoeba accuracy | Tatoeba unknown |
| --- | ---: | ---: | ---: | ---: | ---: |
| ar | 100.0% | 0.0% | 500 | 99.2% | 0.6% |
| be | 100.0% | 0.0% | 500 | 98.6% | 0.4% |
| bg | 99.3% | 0.2% | 500 | 94.2% | 2.8% |
| bn | 100.0% | 0.0% | 500 | 100.0% | 0.0% |
| bs | 82.2% | 12.5% | 155 | 16.1% | 16.8% |
| ca | 99.8% | 0.0% | 500 | 93.8% | 2.4% |
| cs | 98.5% | 0.6% | 500 | 90.6% | 4.4% |
| da | 96.8% | 1.9% | 500 | 79.8% | 10.4% |
| de | 99.7% | 0.2% | 500 | 99.4% | 0.0% |
| el | 100.0% | 0.0% | 500 | 100.0% | 0.0% |
| en | 99.9% | 0.0% | 500 | 99.4% | 0.2% |
| es | 99.8% | 0.0% | 500 | 93.6% | 3.8% |
| et | 99.8% | 0.0% | 500 | 98.0% | 0.6% |
| fa | 100.0% | 0.0% | 500 | 99.4% | 0.2% |
| fi | 100.0% | 0.0% | 500 | 98.2% | 0.6% |
| fil | 99.9% | 0.0% | 500 | 99.2% | 0.8% |
| fr | 99.7% | 0.2% | 500 | 98.0% | 0.6% |
| he | 100.0% | 0.0% | 500 | 100.0% | 0.0% |
| hi | 99.9% | 0.0% | 500 | 98.2% | 0.8% |
| hr | 9.7% | 19.5% | 500 | 64.6% | 23.4% |
| hu | 99.9% | 0.1% | 500 | 98.0% | 0.6% |
| id | 90.9% | 6.1% | 500 | 74.6% | 13.0% |
| it | 99.9% | 0.0% | 500 | 97.2% | 1.2% |
| ja | 100.0% | 0.0% | 500 | 100.0% | 0.0% |
| ko | 99.8% | 0.1% | 500 | 100.0% | 0.0% |
| ky | 99.9% | 0.1% | 92 | 100.0% | 0.0% |
| lt | 100.0% | 0.0% | 500 | 97.2% | 1.2% |
| lv | 100.0% | 0.0% | 500 | 99.4% | 0.4% |
| mk | 99.4% | 0.3% | 500 | 93.4% | 3.0% |
| ml | 100.0% | 0.0% | 79 | 100.0% | 0.0% |
| mr | 100.0% | 0.0% | 500 | 99.2% | 0.6% |
| ms | 53.8% | 21.7% | 500 | 65.8% | 16.0% |
| nb | 91.4% | 4.6% | 500 | 75.6% | 11.8% |
| ne | 99.8% | 0.1% | 489 | 99.6% | 0.4% |
| nl | 99.8% | 0.0% | 500 | 97.0% | 1.0% |
| nn | 93.8% | 3.5% | 500 | 78.6% | 10.0% |
| pa | 99.9% | 0.0% | 25 | 100.0% | 0.0% |
| pl | 99.9% | 0.0% | 500 | 99.4% | 0.0% |
| pt | 99.7% | 0.1% | 500 | 97.4% | 1.2% |
| ro | 99.9% | 0.0% | 500 | 98.0% | 0.8% |
| ru | 99.2% | 0.2% | 500 | 96.2% | 1.8% |
| si | 100.0% | 0.0% | 9 | 100.0% | 0.0% |
| sk | 99.7% | 0.2% | 500 | 86.4% | 6.8% |
| sl | 99.7% | 0.2% | 345 | 84.1% | 8.1% |
| sr | 84.1% | 5.7% | 500 | 35.0% | 18.0% |
| sv | 99.6% | 0.4% | 500 | 92.6% | 3.2% |
| ta | 100.0% | 0.0% | 51 | 100.0% | 0.0% |
| te | 99.7% | 0.0% | 37 | 100.0% | 0.0% |
| th | 99.9% | 0.0% | 500 | 99.8% | 0.0% |
| tr | 100.0% | 0.0% | 500 | 99.4% | 0.2% |
| uk | 100.0% | 0.0% | 500 | 95.2% | 2.2% |
| ur | 100.0% | 0.0% | 285 | 99.6% | 0.4% |
| vi | 100.0% | 0.0% | 500 | 99.8% | 0.2% |
| zh-Hans | 93.8% | 0.6% | 265 | 78.9% | 0.4% |
| zh-Hant | 93.4% | 0.8% | 287 | 77.0% | 1.7% |

Each FLORES language has 1,012 held-out sentences. Small Tatoeba sample sizes for some scripts make their percentages less informative. `data/accuracy.json` records exact counts. `commonTest` checks an accuracy floor on the committed held-out subset and covers empty input, script routing and letter-weighted shares.

## Reproduce and test

Use JDK 21, Python with Unicode 16.0.0 data, such as CPython 3.14, and the pinned NumPy in `scripts/requirements.txt` for training. The normal Kotlin build compiles algorithms and pack pins. It does not embed model weights, lookup tables or corpora and does not download them. Tests that need dictionaries read `build/dict-packs/`.

```sh
./gradlew buildDictionaryPacks # Build all packs; buildCorePack rebuilds only core.
python3 -m pip install -r scripts/requirements.txt
./gradlew trainDetector checkModelAccuracy
python3 scripts/train_detector.py --update-report # Re-evaluate the committed model after inference changes.
python3 scripts/generate_unicode.py --check
ktlint --format 'src/**/*.kt' '*.kts'
./gradlew jvmTest compileTestKotlinIosArm64 compileTestKotlinIosSimulatorArm64 publishToMavenLocal
```

`kotlin.native.enableKlibsCrossCompilation=true` allows all three Apple klibs and their publications to build on Linux. Simulator execution needs macOS; provision `build/dict-packs/` in the test process's working directory before running native tests. The Apple test compilation does not establish simulator runtime behavior.

`data/core-tables.json`, `data/unicode16.json` and `data/detector.bin` are the reproducible core inputs. The core builder checks the committed model checksum and rejects any pack that differs from `data/core-pack.json`. Regeneration does not write Kotlin lookup data.

`scripts/snapshot_tatoeba.py` documents snapshot acquisition and checks upstream export pins before accepting data. Weekly URLs change, so routine reproduction uses the committed snapshot. Japanese fixtures come from `scripts/ExportJapanese.java` using the pinned JVM artifacts; `data/japanese-input.txt` and `data/japanese-oracle.tsv` retain the inputs and results.

## License

Glyphmind code is **GPL-3.0-only**, including the port from Metrolist contributors such as l6t9. Third-party source and data terms remain applicable. The derived model uses CC-BY-SA-4.0 with Tatoeba CC-BY-2.0-FR attribution; dictionary terms are documented separately. Read [LICENSE](LICENSE), [NOTICE.md](NOTICE.md) and [licenses/](licenses/) before redistributing. JVM and source artifacts include the license texts under `META-INF/glyphmind/`.
