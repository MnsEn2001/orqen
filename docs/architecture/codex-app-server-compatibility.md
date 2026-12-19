# Codex App Server compatibility assessment

**Decision:** Keep the existing Orqen runtimes. Codex App Server is a reasonable optional future driver, not a supported Android/PRoot runtime in this release. There is no new registry entry, bundled CLI, compatibility flag, credential mapping, or second model/tool loop.

## Reference contracts

- [Codex App Server documentation](https://learn.chatgpt.com/docs/app-server): JSON-RPC-style stdio, initialization, thread identities, life cycle, approval requests and token reporting.
- [Public App Server source and notes at 6837a0f](https://github.com/openai/codex/tree/6837a0f91427b6e31a8b360befacdab0552bbc36/codex-rs/app-server): reconnect replay is best-effort, not an exactly-once contract.
- [Codex CLI rust-v0.177.4 release](https://github.com/openai/codex/releases/tag/rust-v0.177.4): pinned binary used in this compatibility check.
- [OpenAI App Server authentication guide](https://developers.openai.com/siwc/token-sharing-open-source/codex-app-server): optional user-authorized authentication is a distinct integration. A listed model is not proof of entitlement or successful inference.

Prefer the pinned binary's generated schema over assumptions about main. The tested release schema includes `thread/start`, `thread/read`, `thread/resume`, `thread/turns/list`, `thread/items/list`, `thread/compact/start`, `turn/start`, `turn/steer`, and `turn/interrupt`. It exposes item start/completion notifications, assistant deltas, turn completion, token usage updates, and server-originated approval requests. These are protocol surfaces, not a proof that every method can run in Android.

## Proposed boundary, after compatibility is verified

| Codex concept | Orqen binding |
|---|---|
| `initialize` then `initialized` | One handshake per pinned App Server transport. Start a long-lived driver process through the existing runtime launcher. Fail closed if the required protocol or permission capability is absent. |
| Thread | Durable mapping from Orqen project and chat to the provider route, App Server thread ID, and approved workspace. Reopen only with the same identity and compatible provider. |
| Turn | Map each turn ID to the existing run/task attempt. Accept terminal status only for that turn; runtime completion does not satisfy the Orqen verification/build gate. |
| Item and deltas | Record significant lifecycle evidence by thread/turn/item, batch text deltas, and reconcile a reconnect with persisted item snapshots. Handle missing starts/replayed items without duplicating UI output or a file action. |
| Approval server requests | Route through the existing explicit approval UI and bind the decision to the requesting session/turn/item. Do not reuse a stale approval after cancellation or when scope has changed. |
| `thread/read`, paginated history, `thread/resume` | Read history without taking action. Resume the thread when the owner asks to continue. Reconcile incomplete operations before retry; a stored thread ID is not proof the original process or tool survived. |
| `turn/steer` and `turn/interrupt` | Forward only to the currently owned turn; use the existing cancellation/recovery policy to bound shutdown. |
| Compaction and usage | Request model-native compaction only on a supported route; retain original Orqen history and preserve the tool/item ledger. Treat provider usage separately from estimates. |

The natural integration seam is the existing `RuntimeBridge`/`AgentRegistry`, hosted by `AgentRunHost`; `RuntimeInstaller` supplies the current guest environment and Android launcher. Codex owns the model/tool loop for a Codex turn, while Orqen owns task identity, verification, foreground/recovery state, and its durable timeline. Do not run a managed Orqen tool loop around App Server or make a blocking IPC response itself count as successful work. PRoot supplies guest execution and pathname translation; do not treat it as a sufficient isolation guarantee.

## Actual checks

The development host was Debian Linux x86_64; no ARM64 Android device, Orqen guest session, or ADB target was connected. No application credentials or live inference were used; smoke attempts used a new local test home and directory.

| Check | Result |
|---|---|
| Official ARM64 Linux distribution | Downloaded the stable `codex-aarch64-unknown-linux-musl.tar.gz` asset. Its SHA-256 matched GitHub release metadata (`191243322a421a9d6004051abae7258438566b726ac748d91a10c6aaf01bfeff`). The executable is a stripped statically linked AArch64 ELF, with no program interpreter. |
| ARM64 userspace under QEMU 10.0.13 | `--version` reported `codex-cli 0.177.4`; release-generated JSON schemas were written; the stdio App Server answered `initialize` as Linux/aarch64. |
| ARM64 thread creation under QEMU user mode | Blocked at a child exec during the sandboxed instruction-loading step: `Exec format error (os error 8)`. No successful turn, tool run, or on-device resume is inferred. |
| PRoot launch | An extracted, checksum-verified Debian PRoot 5.1.0 test running the same ARM64 binary through QEMU failed on this host with `ptrace(TRACEME): Operation not permitted`. This does not measure Android ptrace policy or the Orqen Android launcher. No host permissions or production sandbox settings were altered. |
| Native x86_64 App Server | The isolated stdio handshake succeeded with both the preinstalled `0.172.0-alpha.2` and the checksum-verified stable `0.177.4` release. A read-only `thread/start` did not complete in this setup because the sandbox helper rejected its App Server socket directory. An explicit Unix listener reported the same socket-directory error. |

## Required before opt-in enablement

1. Verify a pinned release inside Orqen's **actual** ARM64 Android PRoot guest, not just under desktop emulation. Exercise every subprocess dependency: helper discovery, stdio framing, sandbox initialization, and authenticated inference. Record device/OS and ABI.
2. In an isolated test project, exercise thread creation then restart/resume, read-only and workspace-write controls, an approval accepted and denied, path/symlink constraints, cancellation during a running tool, and process death after a tool may have changed state. Confirm no duplicated mutation and no tool can reach a neighboring workspace or credentials. If platform enforcement is unavailable, keep the route disabled rather than using an unrestricted fallback.
3. Confirm item replay and output boundaries, usage reporting, memory/disk impact of the runtime package, app-private credentials, and explicit per-profile opt-in. Keep existing runtimes as fallbacks. A working `initialize` handshake is not enough to expose the integration.
