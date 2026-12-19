# Orqen 1.2.22 — Godot verifier plan evidence

Base: shipped 1.2.21 source ZIP SHA-256 `917e0b84be785fc1ec223c6037dc714e698eb1dd3775277a2d881b1e8b3aaaf5`.

- A saved `run verify_godot` step could keep requiring `syntax_check_passed` even after the game's locally tested snapshot matched. The generic flag could be latched by earlier non-Godot file work, and a legacy blocker using the exact evidence ID could prevent receipt of Godot evidence.
- An explicitly Godot-verifier step may now accept the existing real headless attestation without asking for an unsupported generic parser pass. It can reopen from that specific legacy blocker. This does not accept static inspection, tool completion text, unverified runs, unresolved real parse failures, separate Kotlin checks, gameplay, device rendering or Android/APK evidence.
- A combined step asking to update named WORKLOG and/or ROADMAP also waits for those observed updates; a verifier result alone cannot auto-close it. Keep the existing snapshot identity, approval and retry rules. If files change, validate the new snapshot before relying on the earlier result.
- Resume the same chat/task rather than replaying completed edits. This is an app-side journal fix; it did not change or verify the user's saved game project. Provider 401/402, response limits and approval decisions are separate issues.

See [Verification](VERIFICATION.md) for the exact test scope.
