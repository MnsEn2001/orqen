# Orqen 1.2.27 — Git Push from a concurrent project's Files tab

Base: exact shipped 1.2.26 Source ZIP SHA-256 95cdea1a4bd35c7e6e8de4610c71f828694b36dcdb1a19aa97a59f71f3883612.

- The concurrent Files view previously omitted the Git callbacks. It now has Commit & Push in its header. Press it, review the exact owner/repo and current local branch, and confirm. No command is sent through the active project's terminal, and another project's run need not stop.
- The separate runner checks the selected project's bound workspace, Git metadata, the effective fetch and push origin, currently checked-out branch and connected GitHub username before mutation, and rechecks before network push. It uses fixed arguments, no repo hook execution, no shared Git configuration or arbitrary remote helpers, and no force, pull, rebase or branch switch.
- The existing publisher's staging exclusions apply; recognizable private staged files or chat attachments block commit and push. This is not a scan of secrets in existing history. An unsuccessful remote push can leave a completed local commit, as with ordinary Git. Raw command output is not shown in the concurrent card.
- Tests use safe simulated Git and local directory fixtures. Real GitHub auth/push on Android remains unverified. This new path covers a standard Git checkout with a single matching GitHub HTTPS origin. Nonstandard configs, non-GitHub origins, detached HEAD, unlinked folders and missing sign-in get explicit guidance; existing full-workspace tools are unchanged. It does not expand native Terminal/build concurrency.

Manual Android acceptance: while A runs, open B → Files → Commit & Push. Check B's displayed repository and branch before doing anything. A should keep working; change B's origin/branch before confirming and verify it refuses. Use only a disposable GitHub repository when testing the real push.
