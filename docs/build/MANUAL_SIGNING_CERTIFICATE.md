# Orqen direct release signing

The current direct APK lineage starts with Orqen 1.2.39 (2142), package com.orqen.harness.
The pinned certificate is 7c8ae729930dd91da4eafd14c3e7588153663a09a54234c1d1b232a6bf39ba3a (also in manual-signing-fingerprint.txt).
The 1.2.37 (2140) and 1.2.38 (2141) direct releases used a different certificate; this build cannot update them in place.

- Restore the complete owner-only recovery bundle into the project root's ignored .signing/ directory.
- Never delete, regenerate, overwrite, force-add or publish the keystore, password file or recovery ZIP. Do not include them in APK or source delivery archives. Maintain a private, recoverable copy outside temporary build machines.
- Build with :app:assembleOnlineRelease -PmanualAppUpdates=true, then use scripts/sign-orqen-release.sh UNSIGNED.apk SIGNED.apk with the Android SDK configured.
- The signer script verifies the pinned certificate, package identity and output signatures. It reads the existing signer and fails closed if missing or different. Bump versionCode for subsequent releases using this same cert.
- This does not change the GitHub Actions signer or its credentials.
