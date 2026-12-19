# 1.2.37 source candidate — independent workspace build lanes

The earlier APK handoff used a short command classifier after real edits,
could drop a deferred turn if an Actions job was occupied, and also ran a
second, delayed auto-publish check using whichever chat was active. Remove the
delayed fallback. Use real, turn-owned changes from a successful agent session
(or a direct APK build request), exclude read-only/plan-only and no-build/no-push
instructions, and run the existing verified Android artifact pipeline once.
Orqen, not the agent, owns the cloud build handoff. A stale APK from a previous
commit/task is not evidence. Missing account, linked repository, or workspace
target blocks the build with a message, not a success state.

Saved project type and selected root choose one lane. Android uses its own
Gradle APK pipeline. Game keeps the game engine or browser game checks; a
Godot root with Android export files does not become an Android app. Existing
explicit APK game targets still have their manual build action. Website uses
its own web tools and preview. In a mixed repository choose the mobile
subfolder as the Android workspace root; a nested sample is not a standalone
build target of the enclosing web workspace. Provider prompts follow the lane,
but project type checks are also enforced in the build entry points.

The parallel project lane stores a successful ordinary Managed APK handoff
under the original project, chat and task. It can start from the originating
chat when the publisher is free; when detached or busy the saved handoff can
be resumed in that chat. There is still one in-app Actions publisher, not
simultaneous APK publishers. Restricted voice/file-only runs cannot publish.
No existing account or repo is changed; the selected GitHub account must
have Actions access. No fallback to a different account.

## Verify on the handset
1. In Settings enable GitHub Actions Build Only with an allowed GitHub account.
2. Open a linked Android app at its real Gradle root. Ask for an ordinary
   source edit in conversational Thai. Verify the same chat shows an Actions
   build for its own repository, branch and commit, then a verified APK.
3. Open a website and a Godot game, including a game with a generated Android
   subfolder. Edit each. Neither should start the Android app pipeline.
4. Finish another ordinary Android project task while working in a different
   project. Check the build belongs only to the originating chat; if not
   launched live, open that chat and explicitly resume the saved build.
5. Verify missing repo/account, Actions disabled, stopped turns and mismatched
   targets cannot surface an old APK as a successful current build.
