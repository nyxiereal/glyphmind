# Song regression review

## Dictionary v3

### Detection

We ran each detector on the same sentences, without language hints or a restricted candidate list. The comparison uses the 50 base languages all four models cover. It drops Kyrgyz, Malayalam, Nepali and Sinhala, merges both Chinese scripts into `zh`, maps `tl` to `fil` and `no` to `nb`, and counts abstentions as misses. The [full report](../data/accuracy.json) scores the two Chinese scripts separately.

| Detector | FLORES devtest, 51,612 | Tatoeba test, 22,950 | Tatoeba up to 20 letters, 10,385 |
| --- | ---: | ---: | ---: |
| [fastText](https://fasttext.cc/docs/en/language-identification.html) lid.176.ftz | 94.16% | 85.18% | 81.10% |
| fastText lid.176.bin | 95.06% | 89.26% | 86.28% |
| [Lingua](https://github.com/pemistahl/lingua-py) 2.2.0 | 97.44% | 91.31% | 87.48% |
| Glyphmind 0.3.0 | 95.93% | 92.17% | 90.00% |
| Glyphmind with dict-v3 | 97.80% | 95.36% | 94.05% |

The JVM and the Python evaluator agreed on the top label and on the score within 0.000001 across all 79,279 corpus sentences. We used the default Lingua model and the first fastText prediction. Training overlap differs across tools. For example, fastText uses Tatoeba. Two FLORES devtest strings also occur in Glyphmind training rows. Removing those two leaves the overall result unchanged to two decimal places.

The largest gains include Malay on FLORES and Serbian on Tatoeba. Bosnian fell from 82.2% to 68.1% on FLORES while Croatian rose from 9.7% to 47.1%. Croatian fell from 64.6% to 51.4% on Tatoeba while Bosnian rose from 16.1% to 24.5%. The detector can mistake romanized Japanese for another language.

We also passed each sentence's own language to `hasForeignPassage`. Warnings fell from 3,958 to 2,918 on FLORES and from 1,047 to 400 on Tatoeba. These counts include genuine quotations in another language. We chose the threshold on the remaining FLORES dev rows after the 800 training rows. A separate check appended up to five words in a second language to 3,743 dev sentences across 19 languages. Detected switches rose from 2,601 to 2,940. Natural bilingual singing can switch languages in other ways.

### Romanization

| Reference | Glyphmind 0.3.0 | Glyphmind with dict-v3 | ICU 78.3 | pypinyin 0.56.0 |
| --- | ---: | ---: | ---: | ---: |
| [Dakshina](https://github.com/google-research-datasets/dakshina) Hindi | 30.84% | 34.40% | 24.36% | |
| Dakshina Punjabi | 33.80% | 38.68% | 20.64% | |
| [CC-CEDICT](https://www.mdbg.net/chinese/dictionary?page=cc-cedict) simplified with tones | 93.82% | 93.84% | 89.81% | 94.50% |
| CC-CEDICT traditional with tones | 91.36% | 93.68% | 89.58% | 91.79% |

Each word ran alone with its language enabled. For each Dakshina v1.0 test lexicon we counted any attested spelling for each of 2,500 distinct words after lowercasing. ICU used Any-Latin followed by Latin-ASCII and Lower. A valid spelling can be absent, especially when conventions for long vowels differ.

For CC-CEDICT we used the 2026-12-31 export, SHA-256 `d13eb526e54faa693ee37bd44f7ff3d0fc3cea6008474cc7c6722bde0e9299bc`. We compared 109,088 unambiguous pairs of multi-character headwords per script with one syllable per Han character. We compared lowercase NFC readings without whitespace, kept ü distinct and counted tone marks. ICU used Han-Latin. Pypinyin used Style.TONE without tone sandhi. These dictionaries can share sources and disagree on spoken and citation tones. The scores measure dictionary agreement.

The new Korean cases include 신문로 and 잡혀. Thai distinguishes the double ร in กรรม from the two syllables in ควรรัก. Traditional Chinese phrase lookup uses Unihan variants with matching base readings and retains the original character outside a phrase. The Taiwan Ministry of Education distinguishes [執著](https://dict.revised.moe.edu.tw/dictView.jsp?ID=113631) from the [particle 著](https://dict.revised.moe.edu.tw/dictView.jsp?ID=7707).

## Earlier song checks

The review used three independent reviewers for detection, East Asian romanization and timing, and Arabic/Indic/Thai/Cyrillic rules. Separate implementation workers handled kana/Mandarin, Indic/Arabic/Thai and Korean. A final reviewer checked the integrated changes.

`SongRegressionTest` exercises 23 song titles across every enabled romanization language, ten public-domain song passages for detection, disabled settings, mixed scripts, dictionary requirements, empty timed anchors and timing flags. Focused script tests cover Unicode equivalence and official romanization examples. These cases are regression checks, not a representative lyric-accuracy benchmark.

## Corrected examples

| Case | Corrected behavior |
| --- | --- |
| Japanese "Sakura Sakura", "Cherry", "Jealousy" and voiced kana | `sakura sakura`, `cherii`, `jerashii`; halfwidth and decomposed kana also convert |
| "Furusato" compound 小鮒 | `kobuna`, replacing the split dictionary reading `shoo funa` |
| Chinese "Mo Li Hua" | `mò lì huā`; Chinese text can receive `zh` when the writing system is uncertain |
| Korean "Arirang", "Gachi georeulkka", "Sillaui dalbam", "Ganggangsullae" | Liaison, palatalization and liquid assimilation apply; modern decomposed Hangul matches composed text |
| Hindi "Tum Hi Ho" and "Vande Mataram" | `tum hii ho`, `vande maataram` |
| Punjabi "Laung Laachi" and "Ikk Kudi" | `laung laachii`, `ikk kurii` |
| Thai "Loi Krathong" | `loi krathong`; tone marks and short-vowel boundaries no longer break parsing |
| Ukrainian "Shchedryk", Bulgarian "Shturche", Serbian "Đurđevdan", Belarusian "Kasiw Yas kanyushynu", Kyrgyz "Ömür", Macedonian "Jovano, Jovanke" | Language-specific Cyrillic mappings and previously missing letters convert |
| English "Twinkle, Twinkle, Little Star" and "My Bonnie" | An isolated three-word classifier error no longer triggers a foreign-passage warning |
| Timed lyrics and mixed Japanese/Korean/Chinese/Arabic/Russian lines | Enabled scripts convert, empty anchors stay empty, separators occur once, and timestamps and flags remain intact |
| Mandarin followed by emoji or foreign words | Surrogate pairs, accents and disabled scripts remain intact |

## Remaining limits

The detector is statistical and its margin is not a calibrated probability. The Russian "Kalinka" refrain still scores as Ukrainian, and short shared Cyrillic titles such as "Hei, sokoly" can receive the wrong language. The regression matrix selects a single Cyrillic language explicitly for these readings. Enabling several languages leaves automatic selection subject to detection errors. Short same-script foreign phrases can fail corroboration even when detected correctly alone. No classifier exceptions or training data were added for the tested songs.

Unvoweled Arabic does not determine every vowel, dialect or suffix. Hindi/Punjabi internal and exceptional final schwa deletion needs lexical data. Korean compound boundaries and morphology can still be ambiguous. Thai word boundaries and silent letters also need lexical data. Japanese proper names and ambiguous dictionary readings, and Mandarin phrases absent from the pinned dictionary, can still be wrong. The library therefore cannot claim fully correct readings for arbitrary songs.

JVM tests exercise the common implementation. Linux can compile the three iOS libraries and their tests, but cannot execute the iOS tests.

## Earlier recheck

A second review reproduced a false foreign-passage warning in the French song "Au clair de la lune" and lost supplementary letters in language shares. Short same-script lines now use the same corroboration as other windows. Detection, feature hashing and shares iterate Unicode code points.

Timed word guides now retain the whole passage's Japanese or Mandarin choice and intersect the line's passage boundaries. Split kana voicing marks normalize across timestamps, halfwidth small tsu keeps its timing, and unchanged text stays in its own anchor. Fresh rule fixtures also cover Arabic hamza, vocalized waw and ta marbuta endings; Thai vowel sequences and syllable boundaries; Korean final h before s; canonical Cyrillic forms and uppercase digraphs. Arabic and Thai preserve foreign whitespace.

A direct Kotlin/Native host probe also exposed supplementary-character truncation in its Unicode category regex. The detector now uses shared Unicode 16 category and lowercase tables instead. The regression passes on both JVM and the Native host. Python and JVM features and predictions agree on 2,281 checked inputs, including supplementary-character cases. At that point the model and Japanese and Mandarin pack hashes stayed the same. Version 0.2.0 moves the model and script tables into a separate core download.

The final recheck passes 94 JVM tests, 191 timestamp partitions, all three iOS production/test compilations, the corpus accuracy check and lint. The Native host matches Python's category and lowercase oracle on all 1,114,112 Unicode code points and passes 35 Arabic, Thai, Korean and Indic rule cases.

Both published packs were downloaded afresh and their checksums verified. Cold installation, reuse after restart, failure propagation and retry passed. Another 4,000 API invariant checks over 500 deterministic mixed-Unicode inputs passed. These checks do not replace the remaining linguistic limits above or establish iOS runtime behavior.

## Reference rules

- [Unicode normalization](https://unicode.org/reports/tr15/), [Indic scripts](https://www.unicode.org/versions/Unicode17.0.0/core-spec/chapter-12/) and [East Asian scripts](https://www.unicode.org/versions/Unicode17.0.0/core-spec/chapter-18/).
- [National Institute of Korean Language romanization](https://www.korean.go.kr/front_eng/roman/roman_01.do).
- [Library of Congress Arabic](https://www.loc.gov/catdir/cpso/romanization/arabic.pdf), [Hindi](https://www.loc.gov/catdir/cpso/romanization/hindi.pdf), [Punjabi](https://www.loc.gov/catdir/cpso/romanization/panjabi.pdf), [Ukrainian](https://www.loc.gov/catdir/cpso/romanization/ukrainia.pdf) and [Serbian/Macedonian](https://www.loc.gov/catdir/cpso/romanization/serbian-macedonian.pdf) tables.
- [UNGEGN Thai rules](https://unstats.un.org/unsd/ungegn/working_groups/wg5/documents/wgrr4thai.pdf).
- Taiwan Ministry of Education readings for [音樂](https://dict.revised.moe.edu.tw/dictView.jsp?ID=156330), [重慶](https://dict.revised.moe.edu.tw/dictView.jsp?ID=126839) and [乾燥](https://dict.revised.moe.edu.tw/dictView.jsp?ID=69957).
- Shogakukan's [小鮒 dictionary entry](https://kotobank.jp/word/%E5%B0%8F%E9%AE%92-504069).

## Downloaded-data validation

Version 0.2.0 passes 98 JVM tests and all three iOS production/test compilations after moving the lookup data. All 98 tests also pass on a temporary Linux Kotlin/Native host target. Core lifecycle tests cover verification for each storage instance, offline restart, corrupt-download retry, cancellation and binary format rejection. The earlier song and rule checks still pass with downloaded fixtures. A separate fresh JVM process verifies cold no-data fallbacks, all three pack installs, offline restart and failed-fetch retry. iOS runtime behavior remains untested.
