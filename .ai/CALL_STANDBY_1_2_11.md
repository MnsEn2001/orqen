# Orqen 1.2.11 — waking a minimized call

- Orqen 1.2.10 used a missing-language message for unclassified Android SpeechRecognizer errors, including disconnections. Errors now distinguish missing/unsupported language, service/audio failures, and microphone permission. An eligible engine failure during wake-only standby gets at most one automatic recovery in the original bounded local standby window. Temporary unavailability of a locale that has already successfully transcribed speech in this call can use that same recovery. No online recognizer or language substitution.
- The call panel and floating capsule are views into the same service. On temporary Activity backgrounding during wake standby, the service closes the microphone and only re-arms on return with the original deadline/remaining attempts if still eligible. Muting, hanging up, external audio focus conflicts and expired standby do not re-arm it. No background wake capture and no new timers outside the existing window.
- Antigravity Google-account route remains conversation-only. Orqen uses a tool-free CLI custom agent without any Orqen tool bridge. Signing in or granting Full Access is not a tool integration. Guidance points to explicitly choosing a configured tool-capable API profile; Orqen does not silently switch providers or broaden CLI permissions.

## Handset checks still open
1. In Thai, dial once, allow standby, minimize the panel while staying in Orqen, and say ฮัลโหล or ออแคน. Repeat navigating to a project and back. Confirm the same session responds and subsequent speech works.
2. Leave Orqen during standby, return before the original window expires, and test waking. Repeat with mute, an incoming call, and after the original window expires; no automatic capture in those cases.
3. Test after removing/downloading the offline speech model and compare true language errors with transient Android recognition errors.
4. Check the account-only hint with a real Antigravity account; then explicitly choose a configured tool-capable API and perform a read-only project check with the correct scope.
