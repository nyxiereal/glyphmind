# Song regression review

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

The detector is statistical and its margin is not a calibrated probability. The Russian "Kalinka" refrain still scores as Ukrainian, and short shared Cyrillic titles such as "Hei, sokoly" can receive the wrong language. The regression matrix selects a single Cyrillic language explicitly for these readings. Enabling several languages leaves automatic selection subject to detection errors. No classifier exceptions or training data were added for the tested songs.

Unvoweled Arabic does not determine every vowel, dialect or suffix. Hindi/Punjabi internal and exceptional final schwa deletion needs lexical data. Korean epenthesis and some morphology-dependent readings, including 신문로 and 잡혀, remain approximate. Thai word boundaries and silent letters also need lexical data. Japanese proper names and ambiguous dictionary readings, and Mandarin phrases absent from the pinned dictionary, can still be wrong. The library therefore cannot claim fully correct readings for arbitrary songs.

JVM tests exercise the common implementation. Linux can compile the three iOS libraries and their tests, but cannot execute the iOS tests.

## Reference rules

- [Unicode normalization](https://unicode.org/reports/tr15/), [Indic scripts](https://www.unicode.org/versions/Unicode17.0.0/core-spec/chapter-12/) and [East Asian scripts](https://www.unicode.org/versions/Unicode17.0.0/core-spec/chapter-18/).
- [National Institute of Korean Language romanization](https://www.korean.go.kr/front_eng/roman/roman_01.do).
- [Library of Congress Hindi](https://www.loc.gov/catdir/cpso/romanization/hindi.pdf), [Punjabi](https://www.loc.gov/catdir/cpso/romanization/panjabi.pdf), [Ukrainian](https://www.loc.gov/catdir/cpso/romanization/ukrainia.pdf) and [Serbian/Macedonian](https://www.loc.gov/catdir/cpso/romanization/serbian-macedonian.pdf) tables.
- [UNGEGN Thai rules](https://unstats.un.org/unsd/ungegn/working_groups/wg5/documents/wgrr4thai.pdf).
- Taiwan Ministry of Education readings for [音樂](https://dict.revised.moe.edu.tw/dictView.jsp?ID=156330), [重慶](https://dict.revised.moe.edu.tw/dictView.jsp?ID=126839) and [乾燥](https://dict.revised.moe.edu.tw/dictView.jsp?ID=69957).
- Shogakukan's [小鮒 dictionary entry](https://kotobank.jp/word/%E5%B0%8F%E9%AE%92-504069).
