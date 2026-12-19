# Orqen 1.2.0 — Global AI speaker interruption

- Version name rolls from 1.1.99 to 1.2.0 rather than using a patch number of 100. This build supersedes the briefly distributed 1.1.100; it preserves that build's Antigravity CLI 1.5.31 login fix. Version code moves forward to 2102 so it can update either predecessor without removing app data when signed with the same certificate.
- In Global calls on a supported Android 13+ handset, the active, unmuted in-app speaker reply can monitor one microphone using Android acoustic echo cancellation. Sustained sound starts a bounded attempt to recognize speech on the device; the capture buffers a short lead-in so the opening words are not deliberately thrown away. An acoustic trigger alone cannot stop a Global speaker reply. Local recognition must produce a new utterance that does not match the text being read aloud. Stable partials can stop playback before the user finishes; the same capture then finishes the utterance so the user does not need to repeat it. At most five candidate attempts per reply, only on sustained input. No raw audio is saved or sent to a model, and rejected speaker/room audio and text are not added to the chat.
- A normal recognizer waits for the speaker monitor to release the microphone. Turn tickets, permission, focus and foreground guards drop stale callbacks. Existing manual Interrupt, mute, hang-up, wake standby, earpiece and Project call behavior are preserved. AEC availability and local recognizer support for injected audio and Thai are device dependent; manual Interrupt remains available. No system overlay or extra app permissions.
- Android reference: [RecognizerIntent audio input](https://developer.android.com/reference/android/speech/RecognizerIntent#EXTRA_AUDIO_SOURCE).

## Handset acceptance

1. Install the 1.2.0 APK over the current signed release. Keep Orqen in front, mic unmuted, and start a Global AI call with the speaker selected. Confirm long replies play fully when you stay quiet.
2. During a reply, say “เดี๋ยวก่อน ขอถามเรื่องอื่น” without tapping the app. The old reply should stop after Android recognizes your voice, and Orqen should respond to the interruption without requiring repetition.
3. Try a quiet room and a loud speaker; AI echo alone should not stop the reply. Verify mic mute, background, external phone call and a Bluetooth/earpiece transition. On a phone without support, test the manual button.
4. Still verify Antigravity Google sign-in on a real account separately. Do not include OAuth URLs, codes, unrelated ambient speech or credential data in reports.
