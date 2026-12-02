#!/usr/bin/env python3
"""Train a quantized character 1..5-gram classifier on pinned FLORES and Tatoeba training splits.

The checksum-pinned test splits are evaluation-only. No lyrics are training data.
Requires Python with Unicode 16.0.0 and NumPy 2.5.4; no network is used after the archive is cached.
"""
import argparse
import base64
from collections import Counter
import hashlib
import gzip
import json
import math
from pathlib import Path
import re
import struct
import tarfile
import unicodedata
import urllib.request
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
SOURCE = "https://dl.fbaipublicfiles.com/nllb/flores200_dataset.tar.gz"
TATOEBA_SHA256 = "1215f0be4c38c74d6d89c6b90831edde9ea0f4ec9d224ba243479d145c4b2e65"
SHA256 = "b8b0b76783024b85797e5cc75064eb83fc5288b41e9654dabc7be6ae944011f6"
WIDTH = 12288
SCALE = 8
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

GROUPS = [group(code) for code in LABELS]

def normalize(text):
    return " " + re.sub(r" +", " ", ''.join(c.lower() if unicodedata.category(c)[0] in "LM" else ' ' for c in text)).strip() + " "

def features(text):
    text = normalize(text)
    out = []
    for i in range(len(text)):
        h = 2166136261
        for j in range(i, min(i + 5, len(text))):
            h = ((h ^ ord(text[j])) * 16777619) & 0xffffffff
            out.append(h % WIDTH)
    return np.array(out, dtype=np.int32)

def detect(text, weights):
    letters = [c for c in text if c.isalpha()]
    if len(letters) < 2: return "unknown", 0.0
    scripts = Counter(script(c) for c in letters)
    # Kana is unambiguous even when most characters in a Japanese line are Han.
    if scripts['Kana'] and scripts['Kana'] + scripts['Han'] >= max(scripts.values()): return "ja", 0.99
    family = scripts.most_common(1)[0][0]
    candidates = [i for i,g in enumerate(GROUPS) if g == family]
    if not candidates: return "unknown", 0.0
    if len(candidates) == 1: return LABELS[candidates[0]], 0.99
    f = features(text)
    scores = weights[candidates][:, f].sum(axis=1, dtype=np.int64)
    ranking = sorted(range(len(candidates)), key=lambda i: (-int(scores[i]), i))
    margin = float(scores[ranking[0]] - scores[ranking[1]]) / SCALE / math.sqrt(len(f))
    confidence = 1 - math.exp(-margin / 0.25)
    language = LABELS[candidates[ranking[0]]]
    if confidence >= THRESHOLD: return language, confidence
    if language.startswith('zh-'):
        other = next(i for i in ranking if not LABELS[candidates[i]].startswith('zh-'))
        margin = float(scores[ranking[0]] - scores[other]) / SCALE / math.sqrt(len(f))
        chinese_confidence = 1 - math.exp(-margin / 0.25)
        if chinese_confidence >= THRESHOLD: return 'zh', chinese_confidence
    return 'unknown', confidence

def corpus():
    archive = ROOT / 'build/upstream/flores200.tar.gz'
    archive.parent.mkdir(parents=True, exist_ok=True)
    if not archive.exists(): archive.write_bytes(urllib.request.urlopen(SOURCE).read())
    assert hashlib.sha256(archive.read_bytes()).hexdigest() == SHA256
    with tarfile.open(archive) as tar:
        return {split: {code: tar.extractfile(f'./flores200_dataset/{split}/{name}.{split}').read().decode().splitlines() for code,name in LANGUAGES.items()} for split in ('dev','devtest')}

def evaluate(rows, weights):
    result = {}
    for code in LABELS:
        values = rows[code]
        predictions = [detect(t, weights)[0] for t in values]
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
        counts = np.full((len(LABELS), WIDTH), 0.25, dtype=np.float64)
        for i,code in enumerate(LABELS):
            for line in data['dev'][code][:800] + tatoeba['train'][code]:
                if code == 'ja':
                    line = ''.join(c for c in line if script(c) == 'Han')
                np.add.at(counts[i], features(line), 1)
        logs = np.log(counts / counts.sum(axis=1)[:,None])
        for family in set(GROUPS):
            indexes = [i for i,g in enumerate(GROUPS) if g==family]
            logs[indexes] -= logs[indexes].mean(axis=0)
        weights = np.clip(np.rint(logs * SCALE), -127, 127).astype(np.int8)
        binary = bytearray(b'GLD1' + struct.pack('>HH', len(LABELS),WIDTH))
        for code,family in zip(LABELS,GROUPS):
            for s in (code,family):
                b=s.encode(); binary.extend(struct.pack('>H',len(b))); binary.extend(b)
        binary.extend(weights.tobytes())
        assert len(binary) <= 1_000_000
        (out / 'detector.bin').write_bytes(binary)
        encoded=base64.b64encode(binary).decode()
        source='// Generated by scripts/train_detector.py. FLORES-200 and Tatoeba. CC-BY-SA-4.0 and CC-BY-2.0-FR. See NOTICE.md.\npackage meow.nyx.glyphmind\n\nimport kotlin.io.encoding.Base64\n\ninternal val detectorData: ByteArray by lazy { Base64.decode(detectorChunks().joinToString("")) }\n\nprivate fun detectorChunks(): List<String> = listOf(\n'
        source+=''.join('    "'+encoded[i:i+16000]+'",\n' for i in range(0,len(encoded),16000))+')\n'
        (ROOT/'src/commonMain/kotlin/meow/nyx/glyphmind/DetectorModel.kt').write_text(source)
        # First 20 devtest rows per language, selected before evaluating the model.
        sample=[(code,line) for code in LABELS for line in data['devtest'][code][:20] + tatoeba['test'][code][:20]]
        (out/'heldout.tsv').write_text(''.join(code+'\t'+line+'\n' for code,line in sample))
        # Escape JSON strings are also valid Kotlin strings except dollar interpolation.
        kt='// FLORES-200 and Tatoeba held-out rows. CC-BY-SA-4.0 and CC-BY-2.0-FR. See NOTICE.md.\npackage meow.nyx.glyphmind\n\ninternal val heldout = listOf(\n'
        kt+=''.join('    '+json.dumps(code)+' to '+json.dumps(line,ensure_ascii=False).replace('$','\\$')+',\n' for code,line in sample)+')\n'
        test=ROOT/'src/commonTest/kotlin/meow/nyx/glyphmind';test.mkdir(parents=True,exist_ok=True);(test/'Heldout.kt').write_text(kt)
    binary=(out/'detector.bin').read_bytes()
    weights=np.frombuffer(binary[-len(LABELS)*WIDTH:],dtype=np.int8).reshape(len(LABELS),WIDTH)
    report={'corpus':SOURCE,'corpus_sha256':SHA256,'training_split':'dev rows 1..800','evaluation_split':'devtest','model_bytes':len(binary),'model_sha256':hashlib.sha256(binary).hexdigest(),'per_language':evaluate(data['devtest'],weights), 'tatoeba_sha256':TATOEBA_SHA256, 'tatoeba_per_language':evaluate(tatoeba['test'],weights)}
    report['accuracy']=sum(v['correct'] for v in report['per_language'].values())/sum(v['n'] for v in report['per_language'].values())
    report['tatoeba_accuracy']=sum(v['correct'] for v in report['tatoeba_per_language'].values())/sum(v['n'] for v in report['tatoeba_per_language'].values())
    if args.check:
        assert report==json.loads((out/'accuracy.json').read_text()), 'Accuracy or model changed'
        assert report['accuracy']>=0.80
    else: (out/'accuracy.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report,indent=2))

if __name__=='__main__': main()
