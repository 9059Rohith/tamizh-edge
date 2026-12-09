"""Build the offline response bank. Only the five demo records are spoken."""
from speech import ASSETS, Voice, np, json
from hashlib import sha256

dest = ASSETS / "prompts"
index = json.loads((dest / "index.json").read_text(encoding="utf8"))
bank = {
    "hello": ["வணக்கம்! அடுத்து எங்கே போகணும்னு சொல்லவா?",
              "வணக்கங்க! அடுத்த முகவரி சொல்லட்டுமா?",
              "வணக்கம்! அடுத்த முகவரியைச் சொல்லவா?"],
    "help": ["முகவரி, நேரம், மீதி வேலை பற்றி கேட்கலாம்.",
             "முகவரி, நேரம், மீதி வேலை பற்றி கேளுங்க.",
             "முகவரி, நேரம், மீதி வேலை பற்றி கேளுங்கோ."],
    "focus": ["எந்த ஆர்டர்? எண்ணைச் சொல்லுங்கள்.", "எந்த ஆர்டருங்க? எண்ணைச் சொல்லுங்க.", "எந்த ஆர்டர்? எண்ணைச் சொல்லுங்கோ."],
    "end": ["இதுதான் கடைசி இடம்."],
    "thanks": ["மகிழ்ச்சி! வேறு ஏதாவது உதவி வேண்டுமா?"],
    "no": ["சரி, எதையும் மாற்றவில்லை.", "சரிங்க, எதையும் மாத்தல.", "சரி, எதையும் மாற்றவில்லை."],
    "unclear": ["சரியாகக் கேட்கவில்லை. மறுபடி சொல்லுங்கள்.", "சரியா கேட்கலங்க. திரும்ப சொல்லுங்க.", "சரியாகக் கேட்கவில்லை. திரும்பச் சொல்லுங்கோ."],
}
for i, word in enumerate(["", "ஒரு", "இரண்டு", "மூன்று", "நான்கு", "ஐந்து"]):
    unit = "இடம்" if i == 1 else "இடங்கள்"
    bank[f"count{i}"] = [f"இன்னும் {word} {unit} இருக்கிறது.", f"இன்னும் {word} இடம் இருக்குங்க.", f"இன்னும் {word} {unit} இருக்கு."] if i else ["இன்றைக்கு எல்லாம் முடிந்தது."]
for oid,name,place,clock in [
    (42,"குமார்","காந்திபுரம்","பத்து மணி நாற்பது நிமிடம்"),
    (24,"ரேவதி","ஆர் எஸ் புரம்","பதினொன்று மணி இருபது நிமிடம்"),
    (44,"மணிகண்டன்","பீளமேடு","பன்னிரண்டு மணி பதினைந்து நிமிடம்"),
    (45,"சுந்தர்","சாய்பாபா காலனி","ஒன்பது மணி பதினைந்து நிமிடம்"),
    (46,"ஜீவா","ஹோப் காலேஜ்","ஒன்பது மணி நாற்பத்தைந்து நிமிடம்"),
]:
    bank[f"place{oid}"] = [f"{place}. பெறுபவர் {name}.", f"{place} பகுதியுங்க. பெறுபவர் {name}.", f"{place}. பெறுபவர் பெயர் {name}."]
    bank[f"who{oid}"] = [f"பெறுபவர் பெயர் {name}."]
    bank[f"time{oid}"] = [f"குறித்த நேரம் {clock}."]
voice = Voice()
for text in dict.fromkeys(t for phrases in bank.values() for t in phrases):
    path = "d" + sha256(text.encode()).hexdigest()[:12] + ".raw"
    if not (dest / path).is_file():
        pcm = voice.speak(text)
        assert np.isfinite(pcm).all() and np.max(abs(pcm)) > 0.01
        (dest / path).write_bytes((pcm * 32767).astype("<i2").tobytes())
    index[text] = path
    print(path, text, flush=True)
(dest/"index.json").write_text(json.dumps(index,ensure_ascii=False),encoding="utf8")
(ASSETS/"dialogue.json").write_text(json.dumps(bank,ensure_ascii=False,indent=2),encoding="utf8")
