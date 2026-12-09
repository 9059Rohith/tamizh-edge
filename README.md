# Tamizh Edge

A Tamil voice assistant for a fictional delivery route in Coimbatore. The Android pilot recognizes short Tamil requests locally, reads back a proposed action, and keeps confirmed requests in Room until a FastAPI server accepts them. A React console displays server state. This is an independent demonstration, with no connection to a live logistics provider.

[Compact APK](https://github.com/9059Rohith/tamizh-edge/releases/download/v0.3.0/Tamizh-Edge-Compact-03.apk) · [Neural APK](https://github.com/9059Rohith/tamizh-edge/releases/download/v0.3.0/Tamizh-Edge-Neural-03.apk) · [Watch the demo](https://github.com/9059Rohith/tamizh-edge/releases/download/v0.3.0/Tamizh-Edge-Demo-03.mp4) · [0.3 tests and limitations](PILOT-03.md) · [Model hashes](models.json)

**Choose one build.** Compact includes local recognition and 83 offline Tamil responses. Neural adds live synthesis. Both install on Android 8+ with ARM64 or x86_64. Low-memory devices default to cached speech. The Neural package has an override under **Speech options**.

**Try a conversation in airplane mode.** Start with **Try Tamil → Regional → Coimbatore**, then open **Chat** in the same picker for **Who is it for?**, **What time?** and **After that?**. Use **Speech options** to choose wording. All examples are synthetic. Regional labels describe prompts for evaluation. The recognizer does not identify a speaker’s district or reproduce their accent.

### Earlier 0.2 screenshots

<p><img src="docs/screens/releaseHome.png" width="23%" alt="Compact voice screen"> <img src="docs/screens/release24.png" width="23%" alt="Corrected order"> <img src="docs/screens/releasePersist.png" width="23%" alt="Practice route after restart"> <img src="docs/screens/releaseSilent.png" width="23%" alt="Silent microphone handled"></p>

## Try without a server

Install the signed APK on Android 8+ with an arm64-v8a or x86_64 runtime. Allow the microphone only to speak. Practice mode uses five fictional records and never uploads practice operations. Tap the microphone, speak and pause or tap again to stop. Keyboard input also accepts short English commands. No English speech model is bundled.

Tap **Try Tamil** if you do not speak Tamil. Each option plays and recognizes a synthetic 16 kHz recording to the actual recognition model. It does not inject a transcript. Wait until the microphone returns to idle before starting another turn.

1. Choose **Next address**, then **How many remain?**
2. Choose **Move #42 to tomorrow**. Check the proposed order and date.
3. Choose **Correction · #24**. The proposed number should change. No write has occurred.
4. Choose **Confirm** or **Don’t change it**. Inspect **Sync**. Practice records are kept separate and cleared when connecting.
5. In **Route**, select an assigned stop to propose an action without voice. **Sync → Reset practice route** restores the original stops. The full build also offers a switch for cached Tamil replies.
6. Use **Hear again** to replay a response. You can also type a command such as `order 42 naalaiku maathu` or `௪௨ நாளைக்கு மாற்று`. Try `No, 24. Don’t change 42.` while order 42 is awaiting confirmation.
7. When the app does not understand a phrase, it can offer to remember it for address lookup or counting. This saves a local hash of the normalized words and the selected meaning. A hash of a short phrase may be guessable. Avoid entering sensitive text. Erase these device-wide shortcuts in **Sync → Forget personal phrases**. They cannot authorize a write.

## Start the dashboard and API

Use a current Docker Compose installation. From the checkout:

```sh
python tools/configure.py
docker compose up --build
```

Open http://127.0.0.1:18765 and use ADMIN_PASSWORD from the newly generated local .env. Documentation is at /docs. The phone uses DRIVER_PASSWORD. For an Android emulator on the same machine use http://10.0.2.2:18765 under **Sync**. With a trusted USB test phone use `adb reverse tcp:18765 tcp:18765` and enter http://127.0.0.1:18765. Other endpoints require HTTPS. Do not expose the pilot directly to the public internet.

No Docker? Build the console with Node 24 and run the API locally with Python 3.12. Generate .env once as above. The local default is SQLite. For PostgreSQL set DATABASE_URL to a SQLAlchemy postgresql+psycopg URL pointing to a dedicated, empty database.

```sh
cd web
npm ci
npm run build
cd ..
python -m pip install -r backend/requirements.txt
python -m uvicorn backend.main:app --host 127.0.0.1 --port 18765 --env-file .env
```

After connecting, put the phone in airplane mode. Propose and confirm a reschedule. Check that the phone shows pending while the dashboard remains unchanged. Restore connectivity and tap **Sync now** or allow WorkManager to retry. An expired token requires another sign-in to the same server. If someone already delivered that order, the request is marked as a conflict. Review the server snapshot before acting again. Do not treat a local acknowledgement as a server commit.

## Build from source

Install JDK 17, Android SDK platform 36 and Android build tools. Set ANDROID_HOME. Fetch the pinned binaries before building. The script verifies SHA-256, downloads the model files and the static sherpa-onnx AAR, and executes no model repository code. Allow extra disk space for build intermediates.

```sh
python tools/fetch.py
cd android
./gradlew -Pcompact=true testDebugUnitTest assembleDebug
```

Omit `-Pcompact=true` to build the full neural version. The download step obtains both model sets. Compact excludes the synthesis graphs and their runtime when packaging. Windows uses gradlew.bat. The debug APK appears in app/build/outputs/apk/debug. To sign your own release set TE_STORE to a private keystore path, TE_PASS to the store and key password, and use a key named pilot. Use assembleRelease. Keep signing material out of the repository. APK signing protects this version's bundled model pack. There is no remote hot swap of model code.

## Reproduce the v0.2 checks

- `python tools/evaluate_tamil.py` downloads public samples for an exploratory CPU audit. It writes only row numbers and aggregate scoring metadata to speech-audit.json. Dataset availability affects selection. Do not treat this training-split audit as an independent benchmark.
- `python tools/noise_check.py` regenerates synthetic ASR transcript fixtures at four noise levels. Both scripts require the downloaded model assets and tools/requirements.txt.
- `python tools/android_smoke.py` exercises an isolated Android emulator named TamizhEdgeQA. Use a disposable unlinked AVD, a clean practice route and a 720 × 1520 viewport at 256 dpi. Set ANDROID_SERIAL to its emulator serial, EDGE_DISPOSABLE_AVD=1, and EDGE_QA_DIR to a local directory containing Tamizh-Edge-Compact.apk. The script installs the APK, changes emulator connectivity, exercises the practice orders and saves screenshots there. Do not use personal data.

## Tests and experiments

- Run `python -m pytest tests -q` from the repository root. An isolated SQLite file is created by default. An optional TEST_DATABASE_URL must target a disposable PostgreSQL database named edge_test. Tests drop and rebuild its test tables.
- For synthetic voice reproduction install tools/requirements.txt and run `python tools/speech.py` and `python tools/prompts.py` after fetching graphs. These regenerate synthetic speech assets. Never interpret a synthetic loopback as a native dialect benchmark.
- The Kotlin policy tests check correction, cancellation, ambiguity, named order restrictions and timeout. The desktop CLI and Android use separate implementations of the same inference stages.
- Backend routes include /v1/login, /v1/assignments, /v1/operations, /v1/operations/{key}, /v1/feedback and /v1/packs/manifest. OpenAPI describes payloads. A version check and a unique operation key protect updates against stale writes and retries.

## What is implemented

The ASR path uses [Indic-Lekhan](https://huggingface.co/Henil1/indic-lekhan), a streaming INT8 transducer with a Tamil joiner. The full speech renderer uses [Indic Tiny TTS Tamil](https://huggingface.co/sulabhkatiyar/indic-tiny-tts-tamil) with a local Tamil character encoder, duration expansion, four flow steps and inverse FFT overlap-add. The constrained response set also has cached speech. For provenance and licenses see [credits](android/app/src/main/assets/CREDITS.txt), [model terms](android/app/src/main/assets/tts-LICENSE.md) and [runtime notices](android/app/src/main/assets/third-party.txt).

The policy uses a small reviewed-in-code list of variants and a state machine. The responses are Tamil with English text glosses. Named orders and places are limited to the demo route. There is no trained regional classifier, voice cloning, automatic dialect impersonation or general-purpose language model. Real field audio, independent native reviewers in India and Sri Lanka, mobile thermal and battery measurements and production security review are still required. Do not use for real deliveries.

## Operating boundaries

One pilot supervisor and one driver share a fixed route. Server credentials are environment variables, and access tokens expire after 12 hours. Android stores the token in app-private preferences with backup disabled. Use managed accounts, keystore-backed secrets, audited retention and revocation, production migrations, monitoring, backups and TLS before any real customer use. The API does not accept recordings. Activity and feedback counters cover server submissions, not speech accuracy. Timings in the app measure local reply preparation and sampled PSS, not end-to-end acoustic latency or peak RAM.
