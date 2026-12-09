# Android pilot validation

## Release 0.1.0

The signed APK was installed on an Android 15 (API 35) x86_64 emulator with 3 GB configured RAM. The emulator had no audio output device. The checks inspected model outputs, generated PCM sample counts, UI state and the server database through its authenticated API. There was no microphone or listening test.

### Offline correction test

1. Connected the driver to the local FastAPI service running with PostgreSQL. Both orders were assigned at version 1. The activity log was empty.
2. Enabled cached Tamil replies and switched the emulator to airplane mode. Submitted synthetic Tamil audio through the bundled speech recognizer asking to move order 42 to tomorrow. The app displayed the order and date.
3. Submitted a second Tamil clip correcting the number to 24. The proposal retained the date. Tapped Confirm. The app showed pending. The server still had zero events and the two original assignments.
4. Stopped the app process and relaunched it. The emulator displayed application-not-responding dialogs during startup. After connectivity returned, the pending change reached the server. Relaunching showed the accepted entry in the app. The test did not independently observe the pending screen between the restart and reconnection.
5. Requested two further syncs. The API showed exactly one accepted event. Order 24 was rescheduled for 10 December 2026 at version 2. Order 42 remained assigned on 9 December at version 1. The Android route and the authenticated supervisor console reflected these states.

The [recording](https://github.com/9059Rohith/tamizh-edge/releases/download/v0.1.0/Tamizh-Edge-demo.mp4) uses time-compressed screen captures, a cut across the startup retries, a replay of the synthetic inputs and cached reply audio, and a browser screenshot after acceptance. It is unsuitable for measuring response time.

### Measurements and limitations

The host was heavily loaded. Android system components also stopped responding during emulator startup. The cause of app startup delays is unresolved. Do not infer hardware suitability from these timings.

| Synthetic sample | Input processing | Reply preparation | Sampled process PSS |
| --- | ---: | ---: | ---: |
| Move 42, first use | 61,495 ms | 636 ms cached | 141 MiB |
| Correct to 24 | 8,478 ms | 111 ms cached | 140 MiB |

Before the foreground contrast fix, the same inference code on the emulator produced 62,208 PCM samples for the next-address response and 50,176 for the remaining-count response with neural synthesis. Their input and reply preparation times were respectively 107,498 + 54,661 ms and 16,355 + 20,488 ms. The app's reply timer does not include recognition. PSS is a sample, not peak memory.

### Repeated checks

- Five Kotlin policy tests passed, including cancellation and ambiguous inputs. Android release lint and signature verification passed after correcting the network configuration.
- Twelve service tests passed on SQLite and on PostgreSQL. SQLite was run again after formatting.
- Chrome checks against the PostgreSQL-backed console passed before and after the order change. These covered authentication, filters, order details, activity, model links, sign-out and mobile overflow. No console errors were reported in these runs.
- Docker orchestration, a physical ARM device, low-memory process eviction, natural regional speech, noisy microphones, battery and thermal measurements remain unverified. The pilot needs these checks before field use.
