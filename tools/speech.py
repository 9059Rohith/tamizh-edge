"""Reference inference for pre-normalized Tamil phrases and speech round-trip tests."""

from pathlib import Path
import json, re, sys, unicodedata
import numpy as np
import onnxruntime as ort
import sherpa_onnx as so
import soundfile as sf
from scipy.signal import resample_poly

ASSETS = Path(__file__).resolve().parents[1] / "android/app/src/main/assets"


class Voice:
    def __init__(self):
        opt = ort.SessionOptions()
        opt.intra_op_num_threads = 2
        self.cfg = json.loads((ASSETS / "config.json").read_text(encoding="utf8"))
        self.enc, self.flow, self.voc = [
            ort.InferenceSession(
                str(ASSETS / (x + ".onnx")), opt, providers=["CPUExecutionProvider"]
            )
            for x in ["text_encoder", "flow_decoder", "vocoder"]
        ]

    def speak(self, text, speaker=14):
        symbols = self.cfg["vocab"]["symbols"]
        tokens = [0]
        for c in unicodedata.normalize("NFC", text.strip()):
            tokens.extend([symbols.index("c:" + c), 0])
        mu, logw, cond = self.enc.run(
            None,
            {
                k: np.asarray(v, dtype=np.int64)
                for k, v in dict(
                    tokens=[tokens],
                    token_lengths=[len(tokens)],
                    language=[7],
                    speaker=[speaker],
                    style=[0],
                ).items()
            },
        )
        ends = np.cumsum(
            np.ceil(np.exp(logw[0, 0])) * (0.9596 if speaker == 14 else 0.9784)
        )
        n = int(ends[-1])
        padded = n + (n % 2)
        features = np.zeros((1, 100, padded), dtype=np.float32)
        features[:, :, :n] = mu[:, :, np.searchsorted(ends, np.arange(n), side="right")]
        mask = np.ones((1, 1, padded), dtype=np.float32)
        mask[:, :, n:] = 0
        x = (
            np.random.default_rng(42).standard_normal(features.shape, dtype=np.float32)
            * 0.667
        )
        for i in range(4):
            x += (
                0.25
                * self.flow.run(
                    None,
                    dict(
                        x=x,
                        mask=mask,
                        mu=features,
                        t=np.asarray([i / 4], np.float32),
                        cond=cond,
                    ),
                )[0]
            )
        real, imag = self.voc.run(None, {"mel": x[:, :, :n] * 2.31622293 - 2.48624461})
        frames = np.fft.irfft(real[0] + 1j * imag[0], axis=0).T
        win = np.hanning(1025)[:-1]
        pcm = np.zeros((n - 1) * 256 + 1024)
        weight = np.zeros_like(pcm)
        for i, frame in enumerate(frames):
            a = slice(i * 256, i * 256 + 1024)
            pcm[a] += frame * win
            weight[a] += win**2
        return np.clip(pcm[512:-512] / weight[512:-512], -1, 1).astype(np.float32)


class Ears:
    def __init__(self):
        self.engine = so.OnlineRecognizer.from_transducer(
            tokens=str(ASSETS / "tokens.txt"),
            encoder=str(ASSETS / "encoder.int8.onnx"),
            decoder=str(ASSETS / "decoder.int8.onnx"),
            joiner=str(ASSETS / "joiner-ta.int8.onnx"),
            num_threads=2,
            sample_rate=16000,
            feature_dim=80,
            decoding_method="greedy_search",
        )

    def hear(self, wave):
        stream = self.engine.create_stream()
        stream.accept_waveform(16000, np.pad(wave, (0, 16000)))
        stream.input_finished()
        while self.engine.is_ready(stream):
            self.engine.decode_stream(stream)
        return re.sub(r"<[^>]*>", "", self.engine.get_result(stream)).strip()


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    voice = Voice()
    ears = Ears()
    for i, phrase in enumerate(
        [
            "அடுத்த முகவரி என்ன?",
            "இன்னும் எத்தனை இருக்கிறது?",
            "நாற்பத்தி இரண்டு நாளைக்கு மாற்று.",
            "இல்லை இருபத்தி நான்கு.",
            "ஆம் உறுதி செய்.",
            "மாற்ற வேண்டாம்.",
            "அடுத்தது என்ன?",
            "எத்தனை மீதம்?",
            "நாளைக்கு மாற்று.",
            "சரி.",
            "ரத்து செய்.",
            "இருபத்து நான்கு நாளைக்கு மாற்று.",
        ]
    ):
        wave = resample_poly(voice.speak(phrase, 15), 2, 3).astype(np.float32)
        out = ASSETS / "examples"
        out.mkdir(exist_ok=True)
        sf.write(out / f"clip{i}.wav", wave, 16000, subtype="PCM_16")
        print(i, phrase, "→", ears.hear(wave), flush=True)
