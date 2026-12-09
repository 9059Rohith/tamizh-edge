"""Read-only ASR audit. No audio, identifiers or transcripts are written to disk."""

import concurrent.futures
import io
import json
import math
import re
import unicodedata
from collections import Counter
from pathlib import Path
import requests
from speech import Ears, sf, resample_poly, np

DATASET = "SPRINGLab/IndicVoices-R_Tamil"


def fetch(offset):
    url = "https://datasets-server.huggingface.co/rows"
    params = dict(
        dataset=DATASET, config="default", split="train", offset=offset, length=100
    )
    r = requests.get(url, params=params, timeout=40)
    r.raise_for_status()
    return r.json()["rows"]


def clean(t):
    return " ".join(
        re.sub(
            r"[^\u0b80-\u0bff0-9a-z ]", " ", unicodedata.normalize("NFC", t.lower())
        ).split()
    )


def edit(a, b):
    prev = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        row = [i]
        for j, y in enumerate(b, 1):
            row.append(min(prev[j] + 1, row[-1] + 1, prev[j - 1] + (x != y)))
        prev = row
    return prev[-1]


def decode(item):
    src = item["audio"][0]["src"]
    assert src.startswith(
        (
            "https://datasets-server.huggingface.co/assets/",
            "https://datasets-server.huggingface.co/cached-assets/",
        )
    )
    r = requests.get(src, timeout=40)
    r.raise_for_status()
    w, sr = sf.read(io.BytesIO(r.content), dtype="float32")
    if w.ndim > 1:
        w = w.mean(axis=1)
    g = math.gcd(sr, 16000)
    return resample_poly(w, 16000 // g, sr // g).astype(np.float32)


if __name__ == "__main__":
    pool = concurrent.futures.ThreadPoolExecutor(4)
    rows = []
    for future in [
        pool.submit(fetch, x)
        for x in [0, 100, 200, 300, 400, 500, 1000, 2000, 3000, 6000]
    ]:
        try:
            rows.extend(future.result())
        except Exception as e:
            print("Skipped page", type(e).__name__)
    if not rows:
        r = requests.get(
            "https://datasets-server.huggingface.co/first-rows",
            params=dict(dataset=DATASET, config="default", split="train"),
            timeout=30,
        )
        r.raise_for_status()
        rows = r.json()["rows"]
    chosen = []
    seen = set()
    counts = Counter()
    for entry in rows:
        x = entry["row"]
        d = x["district"]
        s = x["speaker_id"]
        if (
            counts[d] >= 6
            or s in seen
            or not (2 <= x["duration"] <= 9)
            or not clean(x["verbatim"])
        ):
            continue
        chosen.append((entry["row_idx"], x))
        seen.add(s)
        counts[d] += 1
    print("Selected", counts, flush=True)
    jobs = [(i, x, pool.submit(decode, x)) for i, x in chosen]
    asr = Ears()
    results = []
    failed = []
    for i, x, job in jobs:
        try:
            w = job.result()
        except Exception as e:
            failed.append(i)
            print("Audio unavailable", i, type(e).__name__)
            continue
        ref = clean(x["verbatim"])
        hyp = clean(re.sub(r"^\s*<?ta>", "", asr.hear(w)))
        a, b = ref.replace(" ", ""), hyp.replace(" ", "")
        results.append(
            dict(
                row=i,
                district=x["district"],
                seconds=round(len(w) / 16000, 2),
                words=len(ref.split()),
                word_errors=edit(ref.split(), hyp.split()),
                chars=len(a),
                char_errors=edit(a, b),
            )
        )
        if len(results) % 10 == 0:
            print(len(results), "processed", flush=True)
    assert results

    def score(rr):
        return dict(
            clips=len(rr),
            seconds=round(sum(x["seconds"] for x in rr), 2),
            wer=round(
                sum(x["word_errors"] for x in rr) / sum(x["words"] for x in rr), 4
            ),
            cer=round(
                sum(x["char_errors"] for x in rr) / sum(x["chars"] for x in rr), 4
            ),
        )

    out = dict(
        dataset=DATASET,
        split="train",
        revision=chosen[0][1]["audio"][0]["src"].split("/--/")[1].split("/")[0],
        summary=score(results),
        districts={
            d: score([x for x in results if x["district"] == d])
            for d in sorted(set(x["district"] for x in results))
        },
        unavailable=failed,
        observations=results,
    )
    print(out["summary"], out["districts"])
    Path("speech-audit.json").write_text(
        json.dumps(out, indent=2) + "\n", encoding="utf8"
    )
