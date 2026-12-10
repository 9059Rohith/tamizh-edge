# Tamizh Edge for Datarig

This Android 0.4 showcase uses the cream, evergreen and pastel surfaces of the VaakMitra Android project. The app preserves the offline Tamil dispatch workflow, regional wording samples, optional local neural voice and supervisor sync. The circular garden illustration is an optimized copy of the user-supplied [VaakMitra artwork](https://github.com/9059Rohith/ASD-NEW/blob/codex/vaakmitra-android/frontend/public/assets/vowel-studio/pippin-garden.png). Review artwork rights before commercial redistribution.

[Get the slide deck, demonstration and signed Android packages](https://github.com/9059Rohith/tamizh-edge/releases/tag/v0.4.0). Compact and Neural share the same application ID and pilot signing identity. Install one edition on Android 8+ with ARM64 or x86_64. Choose Compact for the offline cached-voice demonstration.

1. Open the fictional practice route in airplane mode. In Speech options choose Conversational.
2. Open Try Tamil, then Regional, then the Coimbatore location request. The app plays a bundled Tamil WAV, recognizes its samples and answers with Kumar’s stop.
3. Open Chat and ask What time? The answer uses the previous order. Open Regional and play the Madurai quantity question to hear the number of assigned stops.
4. For a write, expand an assigned order on the Route tab and choose Move to tomorrow. A proposal appears on the Voice tab. Cancel or confirm explicitly. The Sync tab shows the local activity and connectivity state.

The slide deck links the original model cards and the [speech validation report](PILOT-03.md). The regional examples use one synthetic input voice. District classification, native-speaker slang accuracy and physical low-end handset performance remain open validation questions.

## Release checks

Both signed 0.4 APKs installed on an Android 15 emulator. In airplane mode Compact answered the Coimbatore stop query, retained the order for the time question and counted the remaining stops from the Madurai prompt. The local Compact reply preparation took 253, 35 and 120 ms respectively. Sampled process PSS at turn completion was 133–137 MiB. The Neural edition also recognized the Jaffna wording sample and synthesized a respectful Tamil reply locally in 2,853 ms, with 253 MiB sampled PSS. These are individual emulator observations. They do not establish peak memory, handset latency or dialect accuracy.

Release checks also exercised the route-change confirmation and cancellation, route and sync screens, both release unit-test configurations, backend tests, and the supervisor console login, filtering and logout. The screen gallery includes captures of both editions and the console. The 22-second captioned film combines the three Compact screen recordings with the input and reply audio for each turn. Waiting periods have been shortened.
