# GitHub account picker (1.2.36 source candidate)

Settings → GitHub & Build → GitHub accounts, or Projects → GitHub repository
picker → GitHub accounts. “Add another account” starts the existing official
GitHub device flow. Choose the desired account on GitHub's page; reauthorizing
the same account does not duplicate it. A successful authorization stores only
the verified login label in Orqen preferences. GitHub CLI continues to own
credentials in the app-private runtime.

An explicit switch uses GitHub CLI's host/user selection and verifies the
authenticated login through the existing GitHub account endpoint before exposing
repositories. If a switch fails, only the previous identity may be restored;
do not silently try another account. Signing out removes only the selected
account. While adding/switching, the app clears stale repository selection and
permission previews and guards in-flight GitHub operations. The cloud-build-only
toggle is reset when the selected account changes and must be explicitly enabled
again. Switching does not grant Actions permission or lift GitHub restrictions.

App-mediated linked repositories and authenticated imports remember the account
that verified or imported them. Migrate known stored links before a switch.
When a known project is associated with another account, switch back to that
account before app-mediated push/build/relink/remote deletion. Existing Git
remotes, workspace folders, and saved runs are not rewritten. A new, unbound
project uses the selected account. Standalone interactive terminal commands
still use the runtime's active GitHub CLI account; the app does not intercept
arbitrary terminal commands.

No repositories or workflows were created, pushed, or deleted while verifying
this change. Device login, private repo listing, real switches, all app routes,
and APK install-over still need Android verification.
