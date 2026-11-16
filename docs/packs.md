# Dictionary packs

Run `./gradlew buildDictionaryPacks` with Python 3 and JDK 21. It downloads checksum-pinned Maven Central and Unicode inputs into `build/`, then writes `build/dict-packs/japanese.gjp`, `mandarin.bin` and `manifest.json`. Repeated builds must match `data/packs.json`; the script rejects drift. Upload the two pack files under the fixed GitHub release tag `dict-v1`. Keep the accompanying notices accessible with those assets.

All integers are big-endian. Strings use an unsigned 16-bit UTF-8 byte length. Runtime checks exact size and SHA-256 before parsing either format.

## GJP1

The Japanese pack starts with `GJP1`, a 32-bit reading count and the reading strings. A 16-bit connection matrix dimension precedes its signed 16-bit row-major costs. Next are an 8-bit category count and each category's invoke/group bytes, 16-bit unknown-entry count and entries. A 32-bit run count precedes character-category runs: 32-bit length, 8-bit category count and ordered category IDs. Runs cover all 65,536 UTF-16 units.

A 32-bit surface count precedes lexicographically sorted surface records. Each has a 16-bit shared UTF-16 prefix length, a UTF-8 suffix, a 16-bit entry count and its entries in upstream order. Entries have 16-bit left/right IDs, signed 16-bit cost and a 32-bit reading index. The reader reconstructs immutable arrays and binary-searches candidate prefixes. The Viterbi search preserves NORMAL-mode unknown grouping, connection costs, tie order and splitting at Japanese comma/full stop. Unknown kanji keep the entire input unchanged, as in Metrolist.

## MPY1

The Mandarin format is unchanged from Metrolist. Its header contains `MPY1`, a 16-bit syllable count and strings, a 16-bit alphabet count and UTF-16 characters, 8-bit syllable/alphabet index widths, a 16-bit character-run count and a 32-bit phrase count.

Remaining bits are MSB-first, with zero padding only at EOF. Character runs store 16-bit start/length followed by syllable indices. Sorted phrases store 4-bit shared-prefix and suffix lengths, suffix alphabet indices, and per-character override bits and syllable indices.

## Installation

`DictionaryPacks` accepts a storage directory and a suspend fetch callback. The callback receives the pinned URL and expected size. It must bound the HTTP response and propagate cancellation. Glyphmind verifies the bytes, writes `.<id>.staging/pack.bin`, verifies the written file, and atomically renames the staging directory to `<id>`. Failed and cancelled installs remove staging data. A process-wide coroutine mutex serializes installs, including separate store instances. Already installed packs are verified before reuse.

Use one application process per storage directory. Installation is atomic on filesystems supported by `kotlinx-io` atomic move; a filesystem that rejects atomic moves causes installation to fail. Storage errors propagate to the host, which can keep rule-based romanization available and retry later. Host storage should be persistent, outside evictable caches, and excluded from backup where appropriate.

No additional Arabic, Hindi or other exception pack ships in 0.1.0. These languages retain the small Metrolist rules. No separately sourced exception dataset has been integrated and measured against those rules.
