"""Validate installed audio and dialogue content in the two distribution APKs."""
import json
import re
import io
import wave
import sys
import zipfile
import hashlib
from pathlib import Path
import numpy as np

for path in map(Path, sys.argv[1:]):
    with zipfile.ZipFile(path) as apk:
        assert apk.testzip() is None
        def read(name):
            return apk.read("assets/" + name)
        index = json.loads(read("prompts/index.json"))
        dialogue = json.loads(read("dialogue.json"))
        required = {"help","hello","thanks","no","focus","end","unclear"}
        required.update(f"count{i}" for i in range(6))
        required.update(f"{kind}{i}" for kind in ("time","who","place") for i in (42,24,44,45,46))
        assert required == set(dialogue)
        for choices in dialogue.values():
            assert len(choices) in (1, 3)
            for text in choices:
                assert text in index
        for text, name in index.items():
            audio = np.frombuffer(read("prompts/"+name), dtype="<i2")
            assert 6000 < len(audio) < 240000 and max(abs(audio))>200, text
        for n in range(26):
            with wave.open(io.BytesIO(read(f"examples/clip{n}.wav"))) as clip:
                assert (clip.getframerate(),clip.getsampwidth(),clip.getnchannels()) == (16000,2,1)
                assert clip.getnframes()>3000
        manifest=json.loads((Path(__file__).resolve().parents[1]/"models.json").read_text())
        for file in manifest["files"]:
            name=Path(file["path"]).name
            if not name.endswith(".onnx"):
                continue
            if "Compact" in path.name and name in ("text_encoder.onnx","flow_decoder.onnx","vocoder.onnx"):
                assert "assets/"+name not in apk.namelist()
            else:
                assert hashlib.sha256(read(name)).hexdigest()==file["sha256"]
        print(path.name, path.stat().st_size, len(index), "responses", len(dialogue), "keys, 26 clips. Model hashes OK.")
