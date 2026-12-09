"""Local speech benchmark for consented, speaker-disjoint Tamil field recordings.

CSV columns: audio,region,speaker,split,reference,consent
Paths relative to the manifest. Does not save audio or transcripts. Use pseudonyms.
"""
import argparse
import csv
import math
from collections import defaultdict
from pathlib import Path
import numpy as np
import soundfile as sf
from scipy.signal import resample_poly
from evaluate_tamil import clean, edit
from speech import Ears


def validate(rows):
    seen = {}
    for row in rows:
        if row["consent"] != "yes" or not row["region"].strip() or not row["speaker"].strip():
            raise ValueError("A region, speaker pseudonym and explicit consent are required")
        if row["split"] not in {"train", "dev", "test"}:
            raise ValueError("Unexpected split")
        if seen.setdefault(row["speaker"], row["split"]) != row["split"]:
            raise ValueError("Speaker appears in multiple splits")
        if not clean(row["reference"]):
            raise ValueError("Missing reference transcript")
    if "test" not in seen.values():
        raise ValueError("No held-out speech")


def run(path):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        rows = list(csv.DictReader(stream))
    validate(rows)
    ears = Ears()
    by_region = defaultdict(lambda: [set(), 0, 0, 0, 0, 0])
    for row in rows:
        if row["split"] != "test":
            continue
        audio, rate = sf.read(path.parent / row["audio"], dtype="float32", always_2d=True)
        if not 0.15 <= len(audio)/rate <= 30 or not np.isfinite(audio).all():
            raise ValueError("Invalid clip or duration outside 0.15 to 30 seconds")
        div = math.gcd(16000, rate)
        samples = resample_poly(audio.mean(axis=1), 16000//div, rate//div)
        hypothesis = clean(ears.hear(samples.astype(np.float32)).removeprefix("ta>"))
        ref = clean(row["reference"])
        agg = by_region[row["region"]]
        agg[0].add(row["speaker"])
        agg[1] += 1
        agg[2] += edit(ref.split(), hypothesis.split())
        agg[3] += len(ref.split())
        agg[4] += edit(ref.replace(" ", ""), hypothesis.replace(" ", ""))
        agg[5] += len(ref.replace(" ", ""))
    for region,(speakers,n,we,w,ce,c) in sorted(by_region.items()):
        print(f"{region} | {len(speakers)} speakers | {n} clips | WER {we/w:.2%} | CER {ce/c:.2%}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    run(parser.parse_args().manifest)
