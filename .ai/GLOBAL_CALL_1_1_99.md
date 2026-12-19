# 1.1.99 — Floating Global AI Call and wake-by-name

Base: the delivered 1.1.98 source ZIP, SHA-256 `afe61737510a18994d1faa9e74164d5e83bce6073fc0de265c3da40fd71516da`.

## Why it happened

- The old root layout put the call capsule in a dedicated row and added status-bar padding while a Global call existed; that remeasured and pushed down every screen and exposed the dark band. The new compact control is drawn above the same-size app destination, can be dragged in both directions, and respects insets. Its drag/tap handlers cover only the control, not the rest of the app. This is an **in-app** overlay; no Android draw-over-other-apps permission.
- Call playback on the phone speaker could be interrupted by the amplitude-only detector reacting to its own TTS; some replies also lost their end at a character cap. Global speaker mode now uses the explicit Interrupt control rather than trusting amplitude alone; earpiece automatic interruption is unchanged. The sanitized Global model reply (up to 5,000 characters) is played in Android-sized chunks, and the watchdog is per chunk and respects speech speed. The speaker route and its interruption behavior should be validated separately from the earpiece.
- The old silence path destroyed the recognizer at the first pause. During active foreground Global calls the new wake-only state uses the on-device recognizer and only forwards a command addressed to Orqen. Noise or unaddressed speech is not sent to the model. The standby is limited to 90 seconds or eight attempts, whichever ends first; device behavior may end it earlier. Android’s [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer) is not an always-on detector. Bounded standby is distinct from manual mute, interrupted audio focus, or leaving the app; those stop wake-only capture. Tap the mic to resume if the wake window ended or Android does not offer speech recognition.

## Global Assistant settings approval

- 1.1.98 classified every settings batch as a mandatory review, even when the only values were two appearance colors and the user had selected Full Access. On minimized Global calls the approval UI existed only inside the call panel. These are separate failure paths, and the source does not prove which one happened on a particular handset.
- A batch of ordinary validated changes now follows the same access mode as a single update: Full/Trusted do not re-prompt for two normal color changes, Ask prompts, and Read-only cannot write. Any budget-sensitive key still requires review, as do writes after untrusted data and existing separately reviewed actions. The root now shows reviews for the exact Global call even while its control is minimized within Orqen. Tool results distinguish missing approval, invalid input, stale settings and session/access changes.

## Physical Android checklist (not run in Workspace)

1. Start a Global call; open Project A, B and Settings while still speaking. Check that layout/status-bar height stays unchanged and taps outside the capsule reach the current screen. Drag the capsule in both directions and check the keyboard, rotation, display cutouts and the compact call panel.
2. In speaker mode, ask for a multi-sentence explanation, wait for the answer to finish, and then use the Interrupt control to interrupt a second answer. Repeat on earpiece; verify the focused notification.
3. Let the call enter wake-only standby. Say an unrelated sentence; confirm no response or transcript item. Say “Orqen”, “all can”, or “ออแคน”; verify wake, then ask a question. Test name + command, taps after timeout, manual mute, leaving the app, permission changes and an interrupting normal call.
4. Check that an OEM with unavailable on-device recognition falls back to the visible mic control. Check Android microphone indicator and audible tone behavior. No always-on listening, system-level overlay, or provider performance is implied.
