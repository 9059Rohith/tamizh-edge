"""Generate synthetic wording tests. These are not regional speaker recordings."""
from speech import ASSETS, Ears, Voice, resample_poly, np, sf

requests = [
    "அடுத்த இடம் எங்குங்க?", "இன்னும் எம்புட்டு பாக்கி?",
    "அடுத்து எங்க போகணும்?", "அடுத்த வீடு எங்க இருக்கு?",
    "இன்னும் எத்தனை இருக்கு?", "அடுத்தது எங்கை?",
    "இன்னும் எத்தினை இருக்கு?", "அதுக்கு அப்புறம் எங்க?",
    "யாருக்கு கொடுக்கணும்?", "எத்தனை மணிக்கு?",
    "வணக்கம்", "எனக்கு உதவி வேணும்", "அடுத்து எங்கிட்டு போகணும்?",
    "அடுத்த முகவரி சொல்லுங்கோ", "மிச்சம் எவ்வளவு இருக்கு?",
    "அடுத்தது எங்கன?", "அடுத்தது எவிடே?", "அடுத்து எங்க போணும்?",
    "அடுத்தது எங்கேங்க?", "இன்னும் எத்தனை இருக்கு சொல்லுங்கோ",
]
if __name__ == "__main__":
    voice, ears = Voice(), Ears()
    for i, request in enumerate(requests, 6):
        audio = resample_poly(voice.speak(request, 15), 2, 3).astype(np.float32)
        path = ASSETS / "examples" / f"clip{i}.wav"
        sf.write(path, audio, 16000, subtype="PCM_16")
        print(i, request, "=>", ears.hear(sf.read(path, dtype="float32")[0]), flush=True)
