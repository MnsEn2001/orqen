# Orqen 1.2.10 — Wake phrases and speaker interruption

- **Settings → Appearance & Language → AI call wake phrases** lists Thai and English defaults, including Orqen, Hello, Are you there?, ฮัลโหล, ออแคน, สวัสดี, ยังอยู่ไหม, and ได้ยินไหม. Add or remove up to eight phrases in local settings; duplicate and invalid phrases are rejected.
- **Open calls only:** Say the wake phrase on its own, with an optional Thai polite ending. Recognition is local and does not forward the phrase as a command. The existing explicit Orqen-name-plus-request path remains for Global Call. Global and Project call standby only runs while the app is visible, mic is on, audio focus is available, and the existing up-to-90-second standby has not expired. Use the mic button after standby ends. The feature does not start a call or listen after hang-up.
- **Barge-in:** Global and Project speaker paths use echo-cancelled capture with local speech confirmation on supported devices, not loudness alone. Noise-relative sensitivity and a shorter window can start recognition when speech is quieter or has brief gaps. Keeps a small bounded PCM buffer for recognizer startup, uses the current spoken range for echo checks when TTS supplies it, cuts shorter retry delays, and pauses earlier for clearly spoken interruption commands or strongly novel text. Partials can stop TTS but are not submitted as user requests. No PCM is saved/sent. The existing permission, audio focus, lifecycle controls and tap-to-interrupt fallback remain.
- Not an assertion of identical behavior to OpenAI voice. Audio capture, echo cancellation, Android speech engine, speaker volume and Bluetooth/device behavior vary. No handset measurement was performed.

## Handset checks

1. In the appearance/language category add a phrase, reopen settings and confirm it remains. Then remove it.
2. In a live Global or Project call, enter standby, then say ฮัลโหล, ยังอยู่ไหม, and the custom phrase separately; verify conversation resumes. Verify ambient phrases and muted/ended calls do not wake.
3. While AI speaks through the loudspeaker, say เดี๋ยวก่อน normally, and separately ask a new question in one continuous utterance. Listen for interruption and check that the full question, not any partial, is sent. Check that loud TTS with no person talking does not interrupt itself. Repeat with headphones and verify the manual fallback.
