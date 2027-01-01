# Dictionary packs

Run `./gradlew buildDictionaryPacks` with Python 3 and JDK 21. It downloads checksum-pinned Maven Central and Unicode inputs into `build/`, then writes `build/dict-packs/core.gmd`, `japanese.gjp`, `mandarin.bin` and `manifest.json`. Repeated builds must match `data/packs.json`; the script rejects drift. `./gradlew buildCorePack` rebuilds core from the committed model and JSON tables without downloading upstream datasets. Core also matches `data/core-pack.json` and the model checksum in `data/accuracy.json`.

This version installs `dict-v3` as `core-v3`. Older versions can keep using `core-v2` in the same directory. Japanese and Mandarin retain the compatible `dict-v1` assets. Keep the notices and license texts accessible with each release. Never replace a published pack under the same tag.

All integers are big-endian. Strings use an unsigned 16-bit UTF-8 byte length. Runtime checks exact size and SHA-256 before parsing any format.

## GMD1

Core starts with `GMD1`, a 32-bit model byte count and the GLD2 detector bytes. Three Unicode arrays follow in order: letter boundaries, mark boundaries and lowercase ranges. Each has a 32-bit count followed by signed 32-bit values.

A 16-bit table count precedes the script lookup tables. Each table contains a UTF-8 name, an 8-bit kind, a 32-bit row count and pairs of UTF-8 key/value strings. Kinds 0 through 6 are string maps, character maps, character sets, string sets, ordered pairs, indexed string arrays and strings. The decoder rejects invalid counts, duplicate keys/tables and trailing bytes.

The immutable core includes all romanization lookup collections, Unicode data and detector weights. Algorithms and scalar spelling rules remain in Kotlin. No core data appears in the published JARs, sources or KLIBs.

### GLD2

After the magic, two unsigned 16-bit integers give the profile count and row width. Each profile has a language string and a script string. Profiles with competing languages come first. Each has one row of signed byte weights. Scripts with one candidate need no row. The last row stores signed Unihan variant votes indexed by code point minus U+4E00.

An unsigned 16-bit count precedes the word tables. Each table starts with two 8-bit profile indices and an unsigned 16-bit entry count. Entries pair a 32-bit FNV-1a hash over lowercase code points with a signed byte score. Positive scores favor the first profile.

## GJP1

The Japanese pack starts with `GJP1`, a 32-bit reading count and the reading strings. A 16-bit connection matrix dimension precedes its signed 16-bit row-major costs. Next are an 8-bit category count and each category's invoke/group bytes, 16-bit unknown-entry count and entries. A 32-bit run count precedes character-category runs: 32-bit length, 8-bit category count and ordered category IDs. Runs cover all 65,536 UTF-16 units.

A 32-bit surface count precedes lexicographically sorted surface records. Each has a 16-bit shared UTF-16 prefix length, a UTF-8 suffix, a 16-bit entry count and its entries in upstream order. Entries have 16-bit left/right IDs, signed 16-bit cost and a 32-bit reading index. The reader reconstructs immutable arrays and binary-searches candidate prefixes. The Viterbi search preserves NORMAL-mode unknown grouping, connection costs, tie order and splitting at Japanese comma/full stop. Unknown kanji keep the entire input unchanged, as in Metrolist.

## MPY1

The Mandarin format is unchanged from Metrolist. Its header contains `MPY1`, a 16-bit syllable count and strings, a 16-bit alphabet count and UTF-16 characters, 8-bit syllable/alphabet index widths, a 16-bit character-run count and a 32-bit phrase count.

Remaining bits are MSB-first, with zero padding only at EOF. Character runs store 16-bit start/length followed by syllable indices. Sorted phrases store 4-bit shared-prefix and suffix lengths, suffix alphabet indices, and per-character override bits and syllable indices.

## Installation

`DictionaryPacks` accepts a storage directory and a `DictionaryFetch` callback. The callback receives the pack and an inclusive byte range of at most 1 MiB, and returns exactly those bytes. It must bound the HTTP response and propagate cancellation. Glyphmind appends each range to `.<id>.part`, so a failed or cancelled install keeps completed ranges and the next install resumes from the file's size. After the last range it verifies the size and SHA-256 of the file on disk; a mismatch deletes the partial file and fails, so the next install starts over. A verified file moves into `.<id>.staging/pack.bin`, and the staging directory is atomically renamed to `<id>`. Failed and cancelled installs remove staging data. A process-wide coroutine mutex serializes installs, including separate store instances. Already installed packs are verified before reuse.

Use one application process per storage directory. Installation is atomic on filesystems supported by `kotlinx-io` atomic move; a filesystem that rejects atomic moves causes installation to fail. Storage errors propagate to the host, which can retain source text and retry later. Host storage should be persistent, outside evictable caches, and excluded from backup where appropriate.

`LanguageDetector.prepare(store)` installs core. `LyricsRomanizer.prepareDictionariesIfNeeded` installs core for enabled script passages, then recomputes Japanese and Mandarin requirements with the prepared detector. Core data is immutable and shared after loading. Each store verifies or installs its own core file even when another store has already prepared it. Use one long-lived store for detection and romanization. A synchronous romanizer can load a previously installed core without a download.

Before core is available, romanization preserves source text and detection returns `unknown`. A failed preparation must not become a cached decision that lyrics need no translation. Core includes the existing Arabic lexicon and script tables; no additional exception dataset ships.
