"""Synthetic regression fixtures only. Do not interpret as dialect accuracy."""

from pathlib import Path
import re
import numpy as np
import soundfile as sf
from speech import ASSETS, Ears

engine = Ears()
rng = np.random.default_rng(407)
rows = []
for condition in ("clean", "20", "10", "5"):
    for index in range(6):
        x, sr = sf.read(ASSETS / f"examples/clip{index}.wav", dtype="float32")
        assert sr == 16000
        if condition != "clean":
            std = np.sqrt(np.mean(x**2)) / 10 ** (int(condition) / 20)
            x = np.clip(x + rng.normal(0, std, x.shape), -1, 1).astype(np.float32)
        words = re.sub(r"^\s*<?ta>", "", engine.hear(x)).strip()
        rows.append(f"{condition}\t{index}\t{words or '[empty]'}")
        print(condition, index, flush=True)
out = (
    Path(__file__).resolve().parents[1]
    / "android/app/src/test/resources/recognition.tsv"
)
out.parent.mkdir(exist_ok=True, parents=True)
out.write_text("\n".join(rows) + "\n", encoding="utf8")
