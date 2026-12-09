# Tamizh Edge 0.3 • What the speech demo measures

## Try it without knowing Tamil

Install [Compact](https://github.com/9059Rohith/tamizh-edge/releases/download/v0.3.0/Tamizh-Edge-Compact-03.apk) or [Neural](https://github.com/9059Rohith/tamizh-edge/releases/download/v0.3.0/Tamizh-Edge-Neural-03.apk). They share an app ID and signing key. On a fresh installation use the fictional practice route. No login is needed. Choose **Speech options** to change wording. In the Neural package you can also enable live synthesis on a low-memory device. Expect more work per turn.

Turn on airplane mode. Open **Try Tamil** for each request. The app plays the selected WAV and passes its samples through the recognizer. A real microphone uses a different capture path. Both pass the recognized words through the same policy. With a live mic, pause after the request or tap again to finish.

| Section and request | What you should hear about | What it exercises |
|---|---|---|
| Regional • Coimbatore | Kumar in Gandhipuram | Location and conversational wording |
| Chat • Who is it for? | Kumar | Retain the last route reference |
| Chat • What time? | 10:40 | Interpret a time question separately from a count |
| Chat • After that? | Revathi in RS Puram | Advance to the next assigned stop |
| Regional • Madurai | Three pending stops on a fresh route | Count despite a spelling change |
| Route • Move #42 to tomorrow | A question about #42 | The change is only proposed |
| Route • Correction, #24 | A question about #24 | Revise a pending action |
| Route • Don’t change it | No change | Cancel safely |

## Release evidence • 9 December 2026

The two signed Android APKs passed release builds and 26 JVM tests each. Both packages passed archive checks for 26 sample WAV files, 83 cached replies and their included ONNX hashes. The test suite covered 20 new synthetic transcripts, contextual references, expired references, changed recipient data, negative commands, pause detection, old policy tests and 24 clean/noisy conditions. On the six original requests, the intended outcome was returned on 6/6 clean, 4/6 at 20 dB, 4/6 at 10 dB and 3/6 at 5 dB. These small white-noise tests are regression checks only.

The FastAPI suite passed 17 tests on SQLite and the same 17 on PostgreSQL. The React production build and browser checks covered sign-in, filters, order details, models, mobile overflow and sign-out. A Starlette test client deprecation warning remains.

### Installed Android 15 emulator tests

Compact passed all 12 new UI scenarios in airplane mode. Seven regional prompts covered Coimbatore, Madurai, Chennai, Kanyakumari, Nellai, Jaffna and Batticaloa. Five other cases covered recipient, time, next-in-sequence, greeting and help. The first sample measured 22,184 ms on the input path, including model initialization, playback and recognition. Subsequent requests varied substantially. This number is neither a handset result nor pure ASR latency.

Neural upgraded Compact, preserving the chosen wording. One heavily loaded launch after installation produced an Android input-dispatch timeout. A separate UI automation helper timed out as well. The app reached the route marker at 18,773 ms on that launch. A fresh process then reached it in 1,854 ms. With live synthesis explicitly selected, a Jaffna-wording location request and a time follow-up produced Neural mode with 2,812 and 6,942 ms of reply preparation respectively. The two sampled PSS values were 253 and 264 MiB. They are snapshots, not peak memory. Keep cached speech on low-memory phones until measured on hardware.

<p><img src="docs/screens/v3Kongu.png" width="23%" alt="Tamil location result"> <img src="docs/screens/v3Time.png" width="23%" alt="Follow-up on time"> <img src="docs/screens/v3After.png" width="23%" alt="Next recipient"> <img src="docs/screens/v3NeuralTime.png" width="23%" alt="Live synthesis timing"></p>

[Recorded demonstration](https://github.com/9059Rohith/tamizh-edge/releases/download/v0.3.0/Tamizh-Edge-Demo-03.mp4) uses four screen recordings. The exact bundled speech clips were synchronized to the visible states. Waiting periods were shortened, so measure latency from the app logs. Video checks covered decoding, duration, four request windows, four reply windows and visual inspection.

The installed Neural package also passed the practice route regression in cached mode. It proposed #42, corrected to #24, cancelled, confirmed a fresh proposal, reduced the remaining count to two, preserved the change after a process restart and restored three stops on reset. In the connected test, the cached route answered offline. A confirmed change to #44 survived a process restart while the PostgreSQL service still showed two events and version 1. Reconnection produced three events and version 2. Another sync produced no extra event. The emulator lacks a cellular service, so the test toggled airplane mode and Wi-Fi.

Five subsequent fresh app processes reached the interactive voice screen. The route-ready markers were 4102, 2500, 1976, 1878, 1570 ms. The initial timeout remains relevant despite these successful retries.

## Engineering scope

The frontend records mono PCM at 16 kHz. A streaming INT8 transducer produces Tamil text. An adaptive energy threshold can end capture after at least 300 ms of detected speech and 900 ms of trailing quiet. The 12-second maximum and tap-to-stop remain available. Continuous noise can defeat this heuristic. It is separate from the sample player.

Regional forms, Tamil digits and some Romanized input are normalized before the policy runs. For example, எம்புட்டு and எத்தினை can cue quantity. A question about மணிக்கு asks for time even when it contains a quantity word. The read-only focus carries a record ID, version and timestamp. It expires after two minutes without another successful lookup. Replaying a reply does not extend it. A pending write has its own version and confirmation checks. The app never uses a remembered recipient as authorization to deliver an order.

The first six examples retain the original dispatch workflow. The [new controlled inputs](tools/variants.py) are deliberately worded probes. The text, accents and recording conditions are not a balanced regional sample. Some prompts share common Tamil forms. In one test the recognizer rendered எங்கை as எங்கே. In another, எவிடே was lost but the word for “next” survived. Both can produce a useful answer without demonstrating reliable recognition of that particular dialect feature. See the [recognizer outputs](android/app/src/test/resources/variants.tsv).

The reply bank contains 83 Tamil audio clips, including the original 26. It covers three wording preferences where available. Names and appointment times refer only to the five built-in records. Unknown or changed identifying details produce clarification. The Neural APK synthesizes selected Tamil text with the bundled ONNX text encoder, flow decoder and vocoder. It can fall back to cached speech. No speaker cloning, geographic inference, emotion matching or unrestricted chat is implemented. The same ASR weights and voice are used across regions.

## How to audit the results

- Run `python tools/noise_check.py` for the six original requests at clean, 20, 10 and 5 dB conditions. Run `python tools/variants.py` to regenerate the 20 additional examples and inspect their transcripts. The tests use the transcripts as fixed regressions. They do not estimate population accuracy.
- From the Android folder run `gradlew -Pcompact=true testReleaseUnitTest assembleRelease`, then repeat without the compact property for the neural build. From the repository root run `python tools/check_dialogue.py path/to/Tamizh-Edge-Compact-03.apk path/to/Tamizh-Edge-Neural-03.apk` to check packaged model digests, response coverage and audio structure.
- For a separate native-speaker study run `python tools/field_eval.py path/to/manifest.csv`. Use the columns `audio,region,speaker,split,reference,consent`. Use local paths, pseudonyms, self-described varieties, train/dev/test splits and explicit consent. The tool rejects overlapping speaker IDs across splits. It emits aggregate WER and character error rate by region. It does not assess human naturalness or semantic correctness. Keep recordings and private manifests outside this repository.
- The previous [51-clip exploratory audit](speech-audit.json) used training-split data and unchanged ASR weights. The measured 47.73% word error rate is a warning about unfamiliar speech. It must not be quoted as the accuracy of this release or of any single district.
- The [University of Jaffna TaLK public corpus](https://github.com/LTG-UoJ/TaLK-Corpus-Public) is an audio-only release under noncommercial terms with no published reference transcripts in that repository. None of those recordings are included in this app. For a deployment study, obtain rights and assess held-out speakers separately for each variety, including mixed Tamil-English conversations. Measure the recipient, date and action as well as false confirmations. Use local reviewers to rate pronunciation and naturalness blind.

## Deployment limits

A fictional single-route demonstration cannot certify production logistics or natural conversation. Physical ARM devices, microphones in noisy rooms, interruption handling, sustained latency, heat, battery, enrollment security, data rights and native listener judgments still need independent validation. See the [prior pilot report](PILOT-02.md) for earlier regression evidence and operational limitations.
