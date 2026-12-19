# Antigravity direct Google sign-in — Orqen 1.1.100

## Findings and implementation

- Orqen 1.1.99 could wait for an interactive CLI menu before publishing the Google URL. The pinned Antigravity CLI 1.5.20 does not expose the direct `login --no-browser` command; its `login --help` returned top-level usage in the local ARM64 test.
- Pin Google's ARM64 Antigravity CLI 1.5.31, verified against the official release manifest and SHA-512 (115,205,542-byte runtime download), independent of the Orqen APK. Keep the existing version installer and credential storage. On an older installation, the Login button uses the existing updater and indicates that the user should tap Login again after the update.
- When the installed CLI advertises the flag, invoke Google's `agy login --no-browser` with pipes instead of waiting on an interactive terminal. Preserve the old terminal path if the installed CLI does not advertise it. The trusted Google link is opened by Android's external browser flow; the reopen and copy actions remain in the same login attempt. The code is written as a line into that same CLI process. A zero exit is not signed-in proof: the app verifies actual model-list evidence.
- No app-constructed OAuth URL, custom redirect, auto-submitted Google credentials or embedded sign-in browser. Do not share the provider URL or one-time code. Temporary CLI output is app-private and removed.

Reference: [Google Antigravity CLI commands](https://antigravity.google/docs/cli/reference/).

## Verification boundary

- Linux/QEMU, ARM64 official binaries, glibc 2.31: 1.5.20 top-level help versus 1.5.31 direct help; the new binary printed a verified Google OAuth origin and required query fields and remained waiting for an authorization code on piped stdin. No real code, credentials or account were used. This does not verify Android/PRoot, the browser activity on a handset, auth code exchange, persistence or account model entitlement.
- Automated checks cover direct versus legacy command mode, one-line code input, OAuth parsing and existing Android browser Intent/security fixtures. See VERIFICATION.md for full Gradle and APK results.

## Handset checklist

1. Install the signed APK over Orqen 1.1.99. If asked to update Antigravity CLI, wait for 1.5.31 and then tap Login again.
2. Confirm Android opens the Google page once. If auto-launch fails but the link is shown, re-open it or paste the link in Chrome. Return to the same attempt with the one-time code.
3. Verify model discovery and restart persistence; retry/cancel should not generate duplicate sessions. Log only visible status and versions, never authorization material.
