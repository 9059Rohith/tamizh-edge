# Tamizh Edge 0.2 | Evidence and remaining work

Test date: 9 December 2026. The scope is the fictional five-stop route. The software can demonstrate speech, confirmation and offline queueing. There is no defensible percentage for general dialect understanding or overall production readiness.

## What changed

- The signed Compact package is 91,546,582 bytes. The original package was 222,859,725 bytes. The reduction is 58.9%. Both include 64-bit ARM and x86_64 libraries. Compact includes three INT8 recognition graphs and 26 pre-rendered Tamil replies. The full build includes three more graphs for synthesis. The choice trades open-ended speech generation for storage and predictable reply cost.
- The parser now normalizes Tamil digits, more colloquial forms, English delivery terms and Romanized Tamil. It rejects unsupported dates, duplicate numbers and some negated instructions. In the explicit two-number repair, the rejected number must match the pending order. Replay cannot save an operation or extend its deadline.
- Unsupported phrases can be associated with address lookup or remaining count. The device keeps a SHA-256 digest and the selected action. Hashes are guessable and apply across this installation. Use **Forget personal phrases** to remove them. This is local vocabulary adaptation. It does not learn pronunciations or assign speakers to districts.
- Practice changes now affect the local route and survive a restart. Reset restores the initial practice route. The connected app indicates that a route is a snapshot, explains sync errors and distinguishes saved requests from accepted changes.
- The startup sequence shows a lightweight native logo, then mounts Compose after the window has a chance to accept focus. The app refreshes less often when idle, suspends polling in the background and animates the ring only during listening. Automated checks use a separate route-ready signal so the logo is not counted as an interactive screen.

## Measurements

### Android 15 on a 2 GB x86_64 emulator

An intermediate build displayed Android input-dispatch timeouts despite returning successful activity launch times. After the startup changes, six consecutive airplane-mode process launches reached the interactive screen. The app reported 4,670, 3,828, 1,084, 3,729, 3,652 and 1,003 ms from activity initialization to its post-composition frame marker. This excludes earlier process initialization. Android's first-frame times include the splash screen and were not used as route readiness. These six observations cannot exclude occasional stalls.

The first next-address sample logged 5,615 ms for local recognition and 93 ms for cached reply preparation. The subsequent count, rescheduling and correction samples logged respectively 1,150 + 31, 794 + 274 and 615 + 59 ms. Sampled PSS across those four turns was 58–138 MiB. These are point samples under variable desktop load. They are not peak memory, a microphone-to-speaker measurement, a p95 or a handset guarantee. The emulator has no audio output device.

### Human speech audit

Two desktop CPU runs of the same streaming ASR model on [SPRINGLab IndicVoices-R Tamil](https://huggingface.co/datasets/SPRINGLab/IndicVoices-R_Tamil) gave 47.73% WER and 13.86% character error rate on 51 clips totaling 305.52 seconds from 51 speaker IDs in 11 districts. The six Coimbatore clips yielded 55.10% WER. The sample is too small for district ranking. See [aggregate results and row numbers](speech-audit.json) and [scoring code](tools/evaluate_tamil.py).

The audit uses accessible pages from the train split, 2–9 seconds per clip, one item per speaker, at most six per district. Three requested pages were unavailable. Text is NFC-normalized and lowercased, punctuation outside the retained script ranges is removed, words are whitespace-delimited and characters are Unicode code points excluding spaces. Scores sum edit distances and divide by total reference units. General speech and verbatim spelling variation make this different from dispatch task success. IndicVoices appeared in the model training sources and overlap is possible. No human recordings, transcripts or speaker IDs are redistributed.

This sample contains no Madurai, Kanyakumari or Sri Lankan evidence. The [University of Jaffna TaLK release](https://github.com/LTG-UoJ/TaLK-Corpus-Public) supplies anonymized audio under noncommercial terms. It was not bundled, used for commercial training or counted as region-labeled test evidence.

### Synthetic command robustness

[Six synthetic recordings](android/app/src/main/assets/examples), one fixed voice, four audio conditions. Desktop recognition used the bundled recognizer. Each transcript was evaluated by the Android Kotlin policy with a fixed valid preceding turn where required. These cases isolate each command, so confirmation can be evaluated even when the preceding noisy instruction would have failed.

| Condition | Intended outcome | Asked for clarification |
| --- | ---: | ---: |
| Clean | 6/6 | 0 |
| White noise at 20 dB SNR | 4/6 | 2 |
| White noise at 10 dB SNR | 4/6 | 2 |
| White noise at 5 dB SNR | 3/6 | 3 |

None of the seven failed cases proposed or committed an unintended write. Noise distorted cancellation words in all three noisy conditions. The prior proposal was dropped and the user asked to repeat. White noise does not represent traffic, other speakers or reverberation. See [actual output](android/app/src/test/resources/recognition.tsv) and [policy assertions](android/app/src/test/java/org/tamizhedge/app/RecognitionTest.kt).

## Engineering checks

- 17 policy unit tests plus one regression test over the 24 audio conditions passed. The full and compact Android variants compiled, passed release lint and built signed APKs. The Compact APK is the published download.
- 17 API tests passed separately on SQLite and PostgreSQL. They cover revoked orders, optimistic concurrency, supervisor versus driver edits, duplicate confirmations, expired credentials, payload validation, retry identity and restricted feedback. Starlette reported a test client deprecation warning. The Docker daemon was unavailable.
- Browser checks passed against the PostgreSQL service, including sign-in, dashboard filters, detail view, activity, model links, mobile overflow and sign-out. [The earlier end-to-end test](VALIDATION.md) checked a server update and two extra syncs. In this iteration an upgrade preserved the signed-in account and accepted event and refreshed the route. Personal read-only phrase teaching, restart recall and erasure were exercised on an intermediate Compact build.
- The smoke script in [tools](tools/android_smoke.py) requires a disposable emulator. It intentionally changes practice state. Raw credentials and audio from outside speakers are excluded from the repository.

## Open release gates

1. **Regional speech.** Collect consented, speaker-disjoint conversational commands with native review for Coimbatore, Madurai, Kanyakumari, Jaffna and Batticaloa. Measure intent, date and number accuracy, false confirmations, mixed Tamil-English and out-of-scope rejection. Evaluate any fine-tuning on speakers excluded from development.
2. **Voice quality.** Test microphone input and audible responses with people. Conduct blinded naturalness and intelligibility comparisons for each variety. Current responses use one neutral Tamil voice. Dialect-specific synthesis, emotion transfer and general conversation are outside the implemented command set.
3. **Physical devices.** Test 2 GB and 3–4 GB ARM phones with actual phone microphones, background interruptions, cellular loss and thermal load. Measure first meaningful audio, p95, peak PSS and battery during at least 30 minutes of sustained use. Include forced low storage and callback interruptions.
4. **Production operations.** This is a single-driver, single-supervisor demonstration. Multi-tenant identity, token revocation and keystore-backed storage, production TLS setup, migration/backup drills, monitoring, privacy review and commercial rights clearance remain outstanding. There is no public hosted dispatch service or connection to a logistics provider.

## Pilot acceptance checklist

This checklist records individual outcomes against the original 24 scenarios. An API result is identified separately from a handset test. No completion percentage is inferred from the number of unit tests.

| ID | Scenario | Evidence and remaining check |
| --- | --- | --- |
| T01 | Offline boot | The installed Compact app opened six times in airplane mode and answered from practice data. Connected snapshot results are recorded below. |
| T02 | No snapshot | An unlinked installation explicitly shows Offline demo. The practice route contains invented examples and cannot submit them. A missing snapshot while linked needs a more specific error message. |
| T03 | Correct an order | The signed APK recognized both audio samples, retained tomorrow and proposed 24. The two-number English repair also passed a Kotlin test. |
| T04 | Negation | Negative and ambiguous inputs produced no write. The clean cancellation recording cleared the proposal. |
| T05 | Ambiguous customer | A duplicate-name Kotlin fixture required an explicit number. |
| T06 | Duplicate confirmation | The API accepted only one write in concurrent submissions. The app clears the proposal on save. Exact double-tap timing on hardware is untested. |
| T07 | Process death | The practice route retained its confirmed change after a process restart. See connected results below. |
| T08 | Lost acknowledgement | Reposting the same ID three times and 12 simultaneous requests yielded one event. No physical radio failure was induced. |
| T09 | Version conflict | Driver replay after a supervisor change returned a conflict and preserved the supervisor result. |
| T10 | Revoked assignment | A backend test changed the owner, verified denial and checked the order version stayed unchanged. |
| T11 | Key mismatch | An altered operation with the same key returned HTTP 409. |
| T12 | Silence | The emulator microphone yielded No speech detected without offering confirmation. |
| T13 | Code switching | Mixed scripts and numbers passed parser fixtures. Natural code-switched recordings remain untested. |
| T14 | Regional speech | The 51-clip ASR audit and phrasing tests are exploratory. Independent regional task testing remains open. |
| T15 | Snapshot freshness | Connected voice mode shows the saved-route timestamp. No service-level expiry policy has been validated. |
| T16 | Date rollover | A stale proposal cannot be confirmed or revived by replay. The ISO date is visible. Audio says tomorrow rather than speaking the full calendar date. |
| T17 | First audio | Instrumented inference times are available. Physical end-of-speech to audible output is open. |
| T18 | Endurance | A controlled 30-minute heat, memory and battery test on target hardware is open. |
| T19 | Privacy | Operation and feedback schemas reject unexpected audio and transcript fields. Timing logs carry no transcription. Independent traffic and log review is open. |
| T20 | Corrupt update | A one-byte change to the encoder in a temporary copy failed Android signature verification. The installed APK retained its verified digest and still launched. |
| T21 | User isolation | Practice and connected routes use separate state. The pilot has one driver and no multi-employee isolation test. |
| T22 | Regional listening | Blind native-speaker comparison remains open. |
| T23 | Voice confirmation | Readback and replay cannot commit a proposal. Interrupting playback on a real phone still needs a test. |
| T24 | Storage failure | The app handles a full SQLite database with an explicit error. Fault injection under disk exhaustion remains open. |

## Final signed APK retest

The final Compact APK passed the emulator sequence for offline address lookup, replay, count, proposal 42, correction to 24, cancellation, a fresh proposal 42, touch confirmation, the reduced count, process restart, persisted route and reset. A separate silent microphone trial returned a clarification without a confirmation button. No new app ANR was logged during the final run. Earlier development timeouts and the small sample make a physical stability study necessary.

**Connected test on the same 2 GB AVD.** After authenticating, the app was restarted in airplane mode. The cached route and last sync time were available and the next-address audio sample returned Kumar in Gandhipuram. The server already had one event from the earlier pilot. A new request for 42 was confirmed. The process was terminated again. The still-offline app showed a pending entry for 42 and the server remained at one event, with order 42 assigned at version 1. After reconnecting, order 42 was rescheduled at version 2. The server had two events total, exactly one more than before. Further sync left the same version and event count. Order 24 retained its prior state. Chrome browser checks passed again after the change.

[Pending after restart](docs/screens/newPending.png) · [Accepted on reconnect](docs/screens/newAccepted.png) · [PostgreSQL-backed dashboard](docs/screens/dispatch-v02.png)

APK SHA-256 is 1f720fb4375d8538b5b0e88232e8de138df7198dcff86a30fc9307d82de12754.
