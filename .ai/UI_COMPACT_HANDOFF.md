# Compact chat and audio UI — 1.1.91 source integration

## Changes to validate in the integrated build

- Project Chat keeps its message actions and top-bar Android/Game actions. The composer keeps the same attachment pipeline, adds a Swarms entry to the plus menu, retains the existing project permission control, and displays a provider-bound model chooser before the existing trailing call/stop/send controls.
- Model discovery is on demand (opening an empty list or Refresh); successful catalogs are cached in process, never hardcoded, and keyed to provider/profile/endpoint/protocol/agent. The chosen model is stored per project/chat and sent in the existing run request for that chat. The UI locks selection until active work finishes; changing model does not restart a task. Unsupported catalog paths (native Antigravity or Claude subscription) are not faked.
- Project work cards get verified-success and failed badges, expandable event details, stable chat/segment keys and disk-backed explicit group folding with bounded storage. Plan/log events with no success receipt do not get green checks. The UI keeps existing diff/change/report surfaces; not every log or event has its own diff payload.
- Main assistant and call transcript share the existing message theme surface and expandable receipt card; assistant tools are ordered by saved turn ID and first receipt timestamp. No model calls to fabricate activity text; only registered/saved receipts are displayed. Old rows without timestamps remain accessible.
- Call waveform reads existing recognizer RMS callbacks from a separate throttled flow. No extra microphone, biometric signal storage, synthetic voice amplitude, or AI request. Speaking/thinking/paused remain status-only: Android TTS does not expose reliable synchronized playback amplitude here. Call speaker routing is unchanged; mic, output and end controls use existing service commands.
- Global assistant still accepts only its previously supported user-granted text/JSON documents. No new access to photos/video or ungranted storage in that composer.

## Verification status

- Added tests for outcome/unknown semantics, scope keys, model catalog isolation, transcript grouping and stable keys, RMS normalization/smoothing and rate limiting.
- Ran `git diff --check` against the UI source. Integrated Gradle and physical Android test results must be recorded by whoever verifies release; do not treat this file as build evidence.
- On-device checks still needed: folding/re-entry during live work (including failed collapsed indicator), rotation/large fonts and accessibility, microphone amplitude and mute, routing with speaker/earpiece/Bluetooth, keyboard constraints, provider catalog refresh and next-run exact model, and timeline performance for many receipts.
