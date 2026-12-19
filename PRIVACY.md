# Orqen Privacy Policy

**Effective date:** December 15, 2026

Orqen is a derivative work of the MIT-licensed Orqen project. The original
copyright and license notice is preserved in [LICENSE](LICENSE); this policy describes
the Orqen build only.

Orqen is a local-first Android development workspace. This policy explains what information the app handles, where it is stored, and when information leaves the device.

## Information handled by the app

Orqen may handle the following information when you choose to provide it:

- AI-provider API keys and connection settings
- Prompts, AI responses, and conversation history
- Project files, imported documents, images, audio, and other attachments
- Terminal commands, command output, file changes, checkpoints, and diagnostic logs
- Basic device compatibility information such as Android version, processor architecture, memory, and available storage

## Local storage

Projects, conversations, attachments, runtime files, terminal history, and diagnostics are stored in the app's private storage on your device. Provider API keys are encrypted using a key managed by Android Keystore before they are persisted.

Orqen does not currently include advertising or analytics SDKs and does not operate a first-party user account system.

## Information sent off the device

When you use an AI feature, the content required to answer your request may be transmitted to the provider you configured. Depending on the task, that content can include prompts, conversation context, relevant source code, file paths, file contents, tool results, and attachments. The provider processes that information under its own privacy policy and terms.

Voice is optional. Orqen uses on-device Android speech recognition and installed offline text-to-speech only after an explicit call starts. It does not retain raw audio or select a paid speech API. An active call can continue in an Android foreground service with a visible end-call action. Operating-system restrictions still apply.

Recognized speech and call replies are saved as text locally in a private, no-backup call history scoped to the originating project chat. Private turns do not become messages in the project transcript. When you assign work, its instructions go through the normal project agent and its work records; the main conversation shows a work marker, progress and results. You can explicitly post an AI-generated summary. Deleting the corresponding chat also removes its call history. Private replies may use a short excerpt from that chat, and only an explicitly referenced image from it may be sent, re-encoded without original metadata, to the selected model for visual analysis. The configured provider's privacy and usage policies still apply to inputs it receives.

While a call is open, Android may re-arm the on-device recognizer after silence. The standby mode requires the wake name or an exact resume/hang-up phrase before it leaves standby; starting, switching or stopping project work by voice is separately gated by explicit addressing and a selected project. This is not speaker identification and cannot guarantee that background speech is recognized as someone else. On devices with acoustic echo cancellation, a short-lived in-memory level monitor during playback can stop the audio when it detects sustained input. It does not transcribe, retain, or send that PCM. No microphone is kept open intentionally after ending the call.

The app-level assistant has a local text transcript separate from project chat and call history. It can list Orqen projects. It does not enumerate all phone files or read another app's private storage. Optional text/JSON search uses only a document explicitly chosen in Android's picker, with bounded text read and no provider request for the search itself. Search results shown in the assistant text chat can be saved in that chat's local history.

During runtime setup and maintenance, the app connects to software distribution services—including Ubuntu, Anthropic, Node.js, Composer, App Dev For All's Android development assets, and configured Linux package repositories—to download required components. Those services may receive standard network information such as your IP address, request time, requested file, and user-agent information.

Orqen does not sell personal information. It does not send projects or conversations to the Orqen developer unless you explicitly share them, submit diagnostics, or use a future opt-in backup or support feature.

## Permissions

- **Internet and network state:** Download runtime components and communicate with your selected AI provider.
- **Notifications:** Report user-started setup and coding tasks running in the foreground or background.
- **Foreground service and wake lock:** Keep a user-started task active long enough to complete and prevent interruption while work is actively running.
- **Microphone:** Used for speech-to-text only after you explicitly start voice input. Not required for text chat. An active voice call can listen while the app is not visible; you can end it from the notification.
- **Document picker access:** Import only files and folders you explicitly select through Android's system picker.
- **Install packages:** Submit an Android APK built in your selected project to Android's system installer. Android asks you to allow this source and confirm installation; Orqen cannot silently install apps.

Notification permission and battery-optimization exemption are requested in context and can be declined. Some background features may be less reliable without them.

## Retention and deletion

Local information remains on the device until you delete the relevant project, clear it from the app, or uninstall Orqen. Uninstalling the app removes its private local data according to Android's behavior.

Information already transmitted to an AI provider is governed by that provider's retention and deletion policies. Contact the provider directly for requests concerning information held by that provider.

## Security

Orqen uses app-private Android storage, Android Keystore-backed credential encryption, HTTPS for external services, and checksum verification for supported runtime downloads. No system can guarantee complete security. Code executed inside the local Linux environment should be limited to projects and dependencies you trust.

## Children

Orqen is a developer tool and is not directed to children under 13. The app does not knowingly collect personal information from children.

## Changes to this policy

This policy may be updated as Orqen changes. Material changes will be reflected by updating the effective date and publishing the revised policy at the same public URL.

## Contact

For privacy questions or requests, open an issue at [github.com/EnJirad/Orgen/issues](https://github.com/EnJirad/Orgen/issues).

### App-wide assistant controls

Recognized or typed app commands use explicit local routes, not executable model output. Counts, saved MCP names and installed skill names come from app state. Credentials are not read out by the assistant. Featured skill installs require source review and confirmation. MCP forms are staged for review; the assistant does not transmit new credentials on its own. The recommended setting command only enables global automatic context compaction when disabled. During a call Orqen requests a supported built-in audio route and relinquishes that route when the call ends.

### Custom provider profiles

Custom credentials are scoped to one named profile and its saved base URL. Changing that URL does not send the previous key or private headers to the new destination. Older shared Custom pools are not auto-assigned to new profiles. Credentials use the encrypted key vault; ordinary settings contain profile metadata but not those secrets.

Call time/date answers come directly from the device clock and local time zone without asking a model. A silent in-memory playback buffer helps Android settle its audio route before speech; it contains no recorded microphone or response audio.
