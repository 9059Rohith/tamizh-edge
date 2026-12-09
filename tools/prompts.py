"""Render offline fallback responses using the same disclosed voice."""

from speech import Voice, ASSETS
import hashlib, numpy as np, json

voice = Voice()
phrases = [
    "தயவு செய்து ஆர்டர் எண்ணை மீண்டும் சொல்லுங்கள்.",
    "எந்த மாற்றமும் செய்யவில்லை.",
    "இந்த கைபேசியில் சேமிக்கப்பட்டது.",
    "இன்று வேலை முடிந்தது.",
    "இது பயிற்சி மட்டும்.",
]
phrases += [
    "இன்று மீதமுள்ள எண்ணிக்கை " + w + "."
    for w in ["பூஜ்ஜியம்", "ஒன்று", "இரண்டு", "மூன்று", "நான்கு", "ஐந்து"]
]
for n, place in zip(
    ["நாற்பத்து இரண்டு", "இருபத்து நான்கு", "நாற்பத்து நான்கு", "நாற்பத்து ஐந்து", "நாற்பத்து ஆறு"],
    ["காந்திபுரம்", "ஆர் எஸ் புரம்", "பீளமேடு", "சாய்பாபா காலனி", "ஹோப் காலேஜ்"],
):
    phrases.extend(
        [f"ஆர்டர் {n} நாளைக்கு மாற்றவா?", f"ஆர்டர் {n} கொடுக்கப்பட்டதா?", f"{n}. முகவரி {place}."]
    )
d = ASSETS / "prompts"
d.mkdir(exist_ok=True)
mapping = json.loads((d / "index.json").read_text(encoding="utf8")) if (d / "index.json").exists() else {}
for j, text in enumerate(phrases):
    sample = voice.speak(text)
    assert np.isfinite(sample).all() and np.max(abs(sample)) > 0.01
    mapping[text] = f"p{j}.raw"
    (d / mapping[text]).write_bytes((sample * 32767).astype("<i2").tobytes())
(d / "index.json").write_text(json.dumps(mapping, ensure_ascii=False), encoding="utf8")
print(len(mapping), "spoken prompts")
