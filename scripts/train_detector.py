#!/usr/bin/env python3
"""Train a quantized character 1..5-gram classifier on pinned FLORES and Tatoeba training splits.

The checksum-pinned test splits are evaluation-only. No lyrics are training data.
Requires Python with Unicode 16.0.0 and NumPy 2.5.4; no network is used after the FLORES and Unihan archives are cached.
"""
import argparse
from collections import Counter
import hashlib
import gzip
import json
import math
import re
from pathlib import Path
import struct
import tarfile
import unicodedata
import urllib.request
import numpy as np
from generate_mandarin_table import han_variants

ROOT = Path(__file__).resolve().parents[1]
SOURCE = "https://dl.fbaipublicfiles.com/nllb/flores200_dataset.tar.gz"
TATOEBA_SHA256 = "1215f0be4c38c74d6d89c6b90831edde9ea0f4ec9d224ba243479d145c4b2e65"
SHA256 = "b8b0b76783024b85797e5cc75064eb83fc5288b41e9654dabc7be6ae944011f6"
WIDTH = 0xa000 - 0x4e00
SCALE = 12
THRESHOLD = 0.55
# FLORES identifiers are a corpus mapping, not an application locale fallback.
LANGUAGES = {
    "ar": "arb_Arab", "be": "bel_Cyrl", "bg": "bul_Cyrl", "bn": "ben_Beng",
    "bs": "bos_Latn", "ca": "cat_Latn", "cs": "ces_Latn", "da": "dan_Latn",
    "de": "deu_Latn", "el": "ell_Grek", "en": "eng_Latn", "es": "spa_Latn",
    "et": "est_Latn", "fa": "pes_Arab", "fi": "fin_Latn", "fil": "tgl_Latn",
    "fr": "fra_Latn", "he": "heb_Hebr", "hi": "hin_Deva", "hr": "hrv_Latn",
    "hu": "hun_Latn", "id": "ind_Latn", "it": "ita_Latn", "ja": "jpn_Jpan",
    "ko": "kor_Hang", "ky": "kir_Cyrl", "lt": "lit_Latn", "lv": "lvs_Latn",
    "mk": "mkd_Cyrl", "ml": "mal_Mlym", "mr": "mar_Deva", "ms": "zsm_Latn",
    "nb": "nob_Latn", "ne": "npi_Deva", "nl": "nld_Latn", "nn": "nno_Latn",
    "pa": "pan_Guru", "pl": "pol_Latn", "pt": "por_Latn", "ro": "ron_Latn",
    "ru": "rus_Cyrl", "si": "sin_Sinh", "sk": "slk_Latn", "sl": "slv_Latn",
    "sr": "srp_Cyrl", "sv": "swe_Latn", "ta": "tam_Taml", "te": "tel_Telu",
    "th": "tha_Thai", "tr": "tur_Latn", "uk": "ukr_Cyrl", "ur": "urd_Arab",
    "vi": "vie_Latn", "zh-Hans": "zho_Hans", "zh-Hant": "zho_Hant",
}
LABELS = sorted(LANGUAGES)

def script(c):
    n = ord(c)
    if 0x3040 <= n <= 0x30ff or 0xff66 <= n <= 0xff9d: return "Kana"
    if 0x3400 <= n <= 0x9fff or 0xf900 <= n <= 0xfaff: return "Han"
    if 0xac00 <= n <= 0xd7a3 or 0x1100 <= n <= 0x11ff: return "Hang"
    if 0x0400 <= n <= 0x052f: return "Cyrl"
    if 0x0600 <= n <= 0x06ff or 0x0750 <= n <= 0x077f or 0x08a0 <= n <= 0x08ff: return "Arab"
    for lo, hi, name in [(0x900,0x97f,"Deva"),(0x980,0x9ff,"Beng"),(0xa00,0xa7f,"Guru"),(0xb80,0xbff,"Taml"),(0xc00,0xc7f,"Telu"),(0xd00,0xd7f,"Mlym"),(0xd80,0xdff,"Sinh"),(0xe00,0xe7f,"Thai"),(0x370,0x3ff,"Grek"),(0x590,0x5ff,"Hebr")]:
        if lo <= n <= hi: return name
    if n <= 0x024f or 0x1e00 <= n <= 0x1eff: return "Latn"
    return "unknown"

def group(code):
    suffix = LANGUAGES[code].split('_')[1]
    return "Han" if suffix in ("Jpan", "Hans", "Hant") else suffix

# The same language can have two script profiles. Scripts with one language need no weights.
PROFILES = [(code, group(code)) for code in LABELS if not code.startswith("zh-")] + [("sr", "Latn"), ("zh", "Han")]
GROUPS = Counter(family for _, family in PROFILES)
PROFILES.sort(key=lambda p: GROUPS[p[1]] == 1)
ACTIVE = sum(GROUPS[family] > 1 for _, family in PROFILES)
CANDIDATES = {family: [i for i, p in enumerate(PROFILES) if p[1] == family] for family in GROUPS}

def tokens(text):
    return ''.join(c.lower() if unicodedata.category(c)[0] in "LM" else ' ' for c in text).split()

def word_hash(word):
    h = 2166136261
    for char in word:
        h = ((h ^ ord(char)) * 16777619) & 0xffffffff
    return h

def word_scores(dev):
    # Compare translations of the same sentences, so topic differences cannot identify the language.
    pairs = [('bs', 'hr'), ('id', 'ms'), ('da', 'nb'), ('da', 'nn'), ('nb', 'nn')]
    result = {}
    for pair in pairs:
        left, right = [Counter(w for line in dev[code][:800] for w in set(tokens(fold_width(line)))) for code in pair]
        prior = left.total() / right.total()
        table = {}
        for word, count in (left + right).items():
            if count < 3: continue
            ratio = math.log((left[word] + 1) / (right[word] + 1) / prior)
            if abs(ratio) >= 1:
                key = word_hash(word)
                assert key not in table
                table[key] = round(SCALE * ratio)
        result[tuple(PROFILES.index((code, 'Latn')) for code in pair)] = table
    return result

def header():
    binary = bytearray(b'GLD2' + struct.pack('>HH', len(PROFILES), WIDTH))
    for profile in PROFILES:
        for field in profile:
            value = field.encode()
            binary.extend(struct.pack('>H', len(value)) + value)
    return binary

def encode(weights, tables):
    binary = header()
    binary.extend(weights.tobytes())
    binary.extend(struct.pack('>H', len(tables)))
    for (left, right), table in tables.items():
        assert left < right
        binary.extend(struct.pack('>BBH', left, right, len(table)))
        for key, value in sorted(table.items()):
            binary.extend(struct.pack('>Ib', key, value))
    assert len(binary) <= 1_000_000
    return binary

def decode(binary):
    prefix = header()
    assert binary.startswith(prefix)
    offset = len(prefix)
    weights = np.frombuffer(binary, dtype=np.int8, count=(ACTIVE + 1)*WIDTH, offset=offset).reshape(ACTIVE + 1, WIDTH)
    offset += weights.size
    tables = {}
    count, = struct.unpack_from('>H', binary, offset)
    offset += 2
    for _ in range(count):
        left, right, size = struct.unpack_from('>BBH', binary, offset)
        offset += 4
        tables[left, right] = dict(struct.iter_unpack('>Ib', binary[offset:offset+5*size]))
        offset += 5*size
    assert offset == len(binary)
    return weights, tables

def features(text, family):
    if family == "Han":
        return np.array([ord(c) - 0x4e00 for c in text if 0x4e00 <= ord(c) <= 0x9fff], dtype=np.int32)
    # Pad words independently. No feature crosses a punctuation or word boundary.
    out = []
    for token in tokens(text):
        word = ' ' + token + ' '
        for i in range(len(word) - 1):
            h = 2166136261
            for j in range(i, min(i + 5, len(word))):
                h = ((h ^ ord(word[j])) * 16777619) & 0xffffffff
                if i or j:
                    out.append(h % WIDTH)
    return np.array(out, dtype=np.int32)

def lacks_latin_evidence(text, mixed):
    words = [w for w in tokens(text) if script(w[0]) == "Latn"]
    if not words or any(not re.fullmatch("[a-z]{1,5}", w) for w in words): return False
    return ((mixed or len(words) > 1) and len(set(words)) == 1 or
            all(re.fullmatch("([ao]+h+|o+|y+e+a+h*|ha+|la+|na+|da+|ra+)", w) for w in words))

def detect(text, model):
    weights, tables = model
    text = fold_width(text)
    scripts = Counter(script(c) for c in text if c.isalpha())
    if scripts.total() < 2: return "unknown", 0.0
    family, count = scripts.most_common(1)[0]
    if scripts["Kana"] and scripts["Kana"] + scripts["Han"] >= max(2, count): return "ja", 0.99
    candidates = CANDIDATES.get(family)
    if not candidates or count < 2: return "unknown", 0.0
    if len(candidates) == 1: return PROFILES[candidates[0]][0], 0.99
    if family == "Latn" and lacks_latin_evidence(text, len(scripts) > 1): return "unknown", 0.0
    f = features(text, family)
    if not len(f): return "unknown", 0.0
    scores = weights[np.ix_(candidates, f)].sum(axis=1, dtype=np.int64)
    first, second = sorted(range(len(candidates)), key=lambda i: -int(scores[i]))[:2]
    gap = int(scores[first] - scores[second])
    left, right = sorted((candidates[first], candidates[second]))
    table = tables.get((left, right))
    if table:
        evidence = sum(table.get(word_hash(w), 0) for w in tokens(text))
        gap += (10 if candidates[first] == left else -10) * evidence
        if gap < 0: first = second
    margin = abs(gap) / SCALE / math.sqrt(len(f))
    confidence = 1 - math.exp(-margin / 0.25)
    if confidence < THRESHOLD: return 'unknown', confidence
    language = PROFILES[candidates[first]][0]
    if language == "zh":
        balance = weights[-1, f].sum()
        if balance: language = "zh-Hans" if balance > 0 else "zh-Hant"
    return language, confidence

def fold_width(text):
    return ''.join(chr(ord(c) - 0xfee0) if 'Ａ' <= c <= 'Ｚ' or 'ａ' <= c <= 'ｚ' else c for c in text)

def fit_family(rows, family):
    counts = np.full((len(rows), WIDTH), 0.25)
    examples = []
    for target, lines in enumerate(rows):
        samples = []
        for line in lines:
            f = features(fold_width(line), family)
            if not len(f): continue
            np.add.at(counts[target], f, 1)
            if family != 'Han':
                ids, freq = np.unique(f, return_counts=True)
                samples.append((target, ids, freq, math.sqrt(len(f)), int(freq @ freq)))
        examples.append(samples)
    weights = np.log(counts / counts.sum(axis=1, keepdims=True))
    weights -= weights.mean(axis=0)
    if family == 'Han':
        weights[:, counts.sum(axis=0) == 0.5] = 0
        return weights

    # Refine the log frequencies on close calls with averaged passive-aggressive updates.
    rng = np.random.default_rng(42)
    largest = max(map(len, examples))
    average = np.zeros_like(weights)
    steps = 0
    for _ in range(3):
        batch = [group[i] for group in examples for i in np.resize(rng.permutation(len(group)), largest)]
        for step, index in enumerate(rng.permutation(len(batch))):
            target, ids, freq, length, norm = batch[index]
            scores = weights[:, ids] @ freq
            own = scores[target]
            scores[target] = -np.inf
            rival = scores.argmax()
            loss = 2 * length + scores[rival] - own
            if loss > 0:
                update = min(loss / (2 * norm), 0.06) * freq
                weights[target, ids] += update
                weights[rival, ids] -= update
            if step % 1000 == 0:
                average += weights
                steps += 1
    return average / steps

def train(dev, tatoeba):
    rows = {code: dev[code][:800] + tatoeba[code] for code in LABELS}
    # Tatoeba can assign both Chinese tags to a single sentence.
    rows["zh"] = list(dict.fromkeys(rows["zh-Hans"] + rows["zh-Hant"]))
    weights = np.zeros((ACTIVE + 1, WIDTH), dtype=np.int8)
    for family, indexes in CANDIDATES.items():
        if len(indexes) == 1: continue
        training = []
        for index in indexes:
            code = PROFILES[index][0]
            lines = rows[code]
            if code == "sr":
                lines = [s for s in lines if Counter(script(c) for c in s if c.isalpha()).most_common(1)[0][0] == family]
            training.append(lines)
        result = fit_family(training, family)
        weights[indexes] = np.clip(np.rint(result * SCALE), -127, 127).astype(np.int8)
    traditional, simplified = han_variants()
    for i in range(WIDTH):
        char = chr(0x4e00 + i)
        weights[-1, i] = (char in simplified) - (char in traditional)
    return weights

def corpus():
    archive = ROOT / 'build/upstream/flores200.tar.gz'
    archive.parent.mkdir(parents=True, exist_ok=True)
    if not archive.exists(): archive.write_bytes(urllib.request.urlopen(SOURCE).read())
    assert hashlib.sha256(archive.read_bytes()).hexdigest() == SHA256
    with tarfile.open(archive) as tar:
        return {split: {code: tar.extractfile(f'./flores200_dataset/{split}/{name}.{split}').read().decode().splitlines() for code,name in LANGUAGES.items()} for split in ('dev','devtest')}

def evaluate(rows, model):
    result = {}
    for code in LABELS:
        values = rows[code]
        predictions = [detect(t, model)[0] for t in values]
        result[code] = {'n':len(values), 'correct':sum(p == code for p in predictions), 'unknown':predictions.count('unknown')}
    return result

def main():
    assert unicodedata.unidata_version == "16.0.0", "Need Unicode 16.0.0 to match the common Kotlin detector"
    parser = argparse.ArgumentParser()
    parser.add_argument('--check', action='store_true')
    parser.add_argument('--update-report', action='store_true', help='Evaluate the committed model without fitting it again')
    args = parser.parse_args()
    data = corpus()
    out = ROOT / 'data'; out.mkdir(exist_ok=True)
    snapshot = (out / 'tatoeba-2026-11-14.tsv.gz').read_bytes()
    assert hashlib.sha256(snapshot).hexdigest() == TATOEBA_SHA256
    tatoeba = {split: {code: [] for code in LABELS} for split in ('train', 'test')}
    for row in gzip.decompress(snapshot).decode().splitlines():
        code, split, sid, owner, text = row.split('\t', 4)
        tatoeba[split][code].append(text)

    if not (args.check or args.update_report):
        weights = train(data["dev"], tatoeba["train"])
        binary = encode(weights, word_scores(data["dev"]))
        (out / 'detector.bin').write_bytes(binary)
        # First 20 devtest rows per language, selected before evaluating the model.
        sample=[(code,line) for code in LABELS for line in data['devtest'][code][:20] + tatoeba['test'][code][:20]]
        (out/'heldout.tsv').write_text(''.join(code+'\t'+line+'\n' for code,line in sample))
        # Escape JSON strings are also valid Kotlin strings except dollar interpolation.
        kt='// FLORES-200 and Tatoeba held-out rows. CC-BY-SA-4.0 and CC-BY-2.0-FR. See NOTICE.md.\npackage meow.nyx.glyphmind\n\ninternal val heldout = listOf(\n'
        kt+=''.join('    '+json.dumps(code)+' to '+json.dumps(line,ensure_ascii=False).replace('$','\\$')+',\n' for code,line in sample)+')\n'
        test=ROOT/'src/commonTest/kotlin/meow/nyx/glyphmind';test.mkdir(parents=True,exist_ok=True);(test/'Heldout.kt').write_text(kt)
    binary=(out/'detector.bin').read_bytes()
    model = decode(binary)
    report={'corpus':SOURCE,'corpus_sha256':SHA256,'training_split':'dev rows 1..800','evaluation_split':'devtest','model_bytes':len(binary),'model_sha256':hashlib.sha256(binary).hexdigest(),'per_language':evaluate(data['devtest'],model), 'tatoeba_sha256':TATOEBA_SHA256, 'tatoeba_per_language':evaluate(tatoeba['test'],model)}
    report['accuracy']=sum(v['correct'] for v in report['per_language'].values())/sum(v['n'] for v in report['per_language'].values())
    report['tatoeba_accuracy']=sum(v['correct'] for v in report['tatoeba_per_language'].values())/sum(v['n'] for v in report['tatoeba_per_language'].values())
    if args.check:
        assert report==json.loads((out/'accuracy.json').read_text()), 'Accuracy or model changed'
        assert report['accuracy'] >= 0.97 and report['tatoeba_accuracy'] >= 0.94
    else: (out/'accuracy.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report,indent=2))

if __name__=='__main__': main()
