# Orqen local Godot preview
The game icon opens a local player panel instead of the GitHub Actions timeline. A Godot project needs a unique `project.godot` and a declared main scene, but does not need Git, an Android export configuration, or a GitHub account.

## Android installation and use
1. Install the standard Orqen ARM64 Linux runtime, then open the game icon and use **Install local Godot**. It downloads the pinned Godot 4.7.2 ARM64 Linux editor (~77 MB), validates the official release SHA-256, and reuses the installation. This download is not an Actions run.
2. From a trusted game project, select **Run local headless test** or **Prepare and play game**. Orqen stages a disposable copy, imports resources and exports a fresh Android-profile PCK. It does not alter the source or the project's export presets.
3. On Android 11 or later, the embedded Godot 4.7.2 debug Android player opens in the `:godot_preview` process. Use the in-game controls menu to stop, request a restart from current files, or toggle full screen. After return, the game panel can display a bounded tail of the last runtime log. Restart uses the same trusted-game check before repackaging.
4. The user-facing controls do not imply equivalent agent tools. Managed agents can request a genuine local `verify_godot` with explicit permission to execute project code; pass evidence is a source fingerprint. Missing local runtime and actual test failure are distinct. A headless pass is not a gameplay, release APK, or GPU/touch attestation.

## Boundary and compatibility
The stock Android template rejects a filesystem path passed directly to `--main-pack`. On Android 11+, Orqen uses the platform's public ResourcesLoader/AssetsProvider API to expose only its own generated PCK as a read-only Android asset. The host checks that AssetManager can open this exact asset before starting the engine. Android 9/10 can still use the headless test when the Linux runtime supports it, but not the embedded player. Real Android resource loading and rendering require validation on a phone.

The game process is separate to contain crashes, but shares the application UID. The preview limits staged files, does not bind the agent bridge, uses separate headless settings and routes ordinary Android game saves to a per-project directory. These are not a sandbox for untrusted game scripts or a guarantee that those scripts cannot read app data. Run only code you trust. Orqen does not advertise autonomous interactive run/stop/restart, screenshot, input injection, live scene inspection or performance tools in this revision.

The first-run helper needs a working ARM64 Linux runtime on the phone; incompatible devices or missing Linux libraries may prevent it from starting. C#, custom runtime modules, GDExtension, external packs and native libraries are not supported by this preview. Android publishing and release signing are separate. Existing GitHub Actions for other projects are unchanged.

## Reproducible test
From the repository root, run `GODOT_BIN=godot4 bash tests/godot-local-preview-smoke.sh` with official Godot 4.7.2 and Linux tools. It imports a small project, exports a PCK with the Android preset, loads that PCK in headless Godot, checks a packaged JSON asset and a button callback, exits, edits the game, and repeats against the new pack. This is a desktop engine test, not a device test.

## Device acceptance (still required)
On a real ARM64 Android device: install with the established identity; prepare and play the fixture; tap the actual button; verify stop, restart after an edit, full screen, log and project-specific saves. Turn off networking after setup and repeat. Confirm a bad GDScript fails honestly, a native engine crash leaves Orqen responsive, and the preview process releases resources. Do not report these as passed until measured.

In 1.1.76 and later, the highest owner-verified workspace permission lets you choose “Always allow this game” on the first Godot prompt. Orqen remembers the exact project and game folder for local headless checks and player launches you start from the game panel. It never opens a player automatically in the foreground. You can forget the permission in the game panel; changing the permission level down clears saved game trust. Enabling the highest level alone does not approve untrusted scripts.

## Visual smoke test

Godot Test Studio has separate Headless, Automatic visual test and Play actions. The visual action adds a probe only to a disposable pack and runs it through the embedded Android renderer (Android 11+). It captures the opening viewport; if exactly one supported Start / Play / Thai equivalent button is visible, it sends an in-viewport simulated press and captures another frame. It reports the button signal and main scene identity separately. No ambiguous button is clicked. A dark frame is a review hint, not proof of a bug, and these screenshots do not verify a release APK, hardware touch, design accuracy, or the rest of the game. Visual runs use separate app-private save data and never send screenshots to a server.

With a desktop display and Godot 4 installed, run `python3 scripts/godot-visual-fixture.py --through-pack` for rendered positive and black/no-button fixtures. Use `--parse-only` where no renderer is available. These are desktop checks, not physical Android verification.
