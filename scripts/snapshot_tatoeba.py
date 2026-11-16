#!/usr/bin/env python3
"""Capture a small attributed Tatoeba export snapshot. Training reads the committed snapshot.

This acquisition script requires current exports to match data/tatoeba-sources.json
when that manifest exists. It never silently accepts a newer weekly export.
"""
import bz2
import concurrent.futures
import gzip
import hashlib
import heapq
import json
from pathlib import Path
import time
import urllib.request
import zipfile
from train_detector import ROOT, LANGUAGES

CACHE=ROOT/'build/upstream/tatoeba'; CACHE.mkdir(parents=True,exist_ok=True)
ALIASES={'arb':'ara','zho':'cmn'}
SOURCES={code:ALIASES.get(name[:3],name[:3]) for code,name in LANGUAGES.items()}
pins=ROOT/'data/tatoeba-sources.json'
PINNED=json.loads(pins.read_text()) if pins.exists() else {}
traditional=set();simplified=set()
with zipfile.ZipFile(ROOT/'build/desktop-slim/Unihan.zip') as z:
 for l in z.read('Unihan_Variants.txt').decode().splitlines():
  if l.startswith('#') or not l: continue
  cp,field,*_=l.split('\t')
  if field=='kSimplifiedVariant':traditional.add(chr(int(cp[2:],16)))
  if field=='kTraditionalVariant':simplified.add(chr(int(cp[2:],16)))
both=traditional&simplified;traditional-=both;simplified-=both

def capture(lang):
 url=f'https://downloads.tatoeba.org/exports/per_language/{lang}/{lang}_sentences_detailed.tsv.bz2'
 p=CACHE/(lang+'.bz2'); modified=''
 for attempt in range(4):
  try:
   if not p.exists():
    with urllib.request.urlopen(url,timeout=60) as r:
     modified=r.headers.get('Last-Modified','');data=r.read()
    p.write_bytes(data)
   data=p.read_bytes();sha=hashlib.sha256(data).hexdigest()
   if lang in PINNED: assert PINNED[lang]['sha256']==sha,lang
   heaps={'train':[],'test':[]};seen=set()
   for line in bz2.decompress(data).decode().splitlines():
    cols=line.split('\t')
    if len(cols)<4:continue
    sid,_,text,user=cols[:4]
    norm=text.casefold().strip()
    if norm in seen or not (8 <= len(text) <= 200) or sum(c.isalpha() for c in text)<4:continue
    seen.add(norm)
    rank=int.from_bytes(hashlib.sha256(norm.encode()).digest()[:8],'big')
    split='test' if rank%10==0 else 'train';limit=500 if split=='test' else 5000
    row=(-rank,sid,user,text)
    if len(heaps[split])<limit:heapq.heappush(heaps[split],row)
    elif row>heaps[split][0]:heapq.heapreplace(heaps[split],row)
   result=[]
   for split,rows in heaps.items():
    for _,sid,user,text in sorted(rows):
     codes=[c for c,iso in SOURCES.items() if iso==lang]
     if lang=='cmn':
      diff=sum(c in simplified for c in text)-sum(c in traditional for c in text)
      codes=['zh-Hans'] if diff>0 else ['zh-Hant'] if diff<0 else codes
     result.extend((c,split,sid,user,text) for c in codes)
   print(lang,len(result),flush=True)
   return lang,{'url':url,'sha256':sha,'bytes':len(data),'last_modified':PINNED.get(lang,{}).get('last_modified',modified)},result
  except Exception as e:
   if attempt==3: raise
   print(lang,str(e),flush=True);time.sleep(2)

if __name__=='__main__':
 records=[];manifest={}
 with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
  for lang,source,rows in pool.map(capture,sorted(set(SOURCES.values()))):manifest[lang]=source;records.extend(rows)
 raw=''.join('\t'.join(row)+'\n' for row in sorted(records)).encode()
 packed=gzip.compress(raw,mtime=0)
 (ROOT/'data/tatoeba-2026-11-14.tsv.gz').write_bytes(packed)
 pins.write_text(json.dumps(manifest,indent=2,sort_keys=True)+'\n')
 print('snapshot',len(packed),hashlib.sha256(packed).hexdigest())
