# 1.2.30 — Account models with Orqen-owned tools

The old Antigravity project path was blocked because the native CLI could not mediate each tool call through Orqen. Do not remove that guard. The primary project chat now selects the existing Managed executor while retaining the exact Antigravity account and selected model. Antigravity supplies structured proposals; Kotlin validates them against the currently exposed catalogue and dispatches through the unchanged file and approval engine. No project is mounted into the account CLI; no native shell tools, inherited MCP, project customizations, or permission bypass are enabled.

The same narrow transport feeds the assistant tool loop for Antigravity and Claude account profiles. The ordinary Claude coding runtime and HTTP provider paths remain unchanged. Project calls keep the originating chat and workspace, Global chat and calls keep their independent provider, and the shared permission settings still apply. A malformed proposal, unknown tool, missing account, or unverified Antigravity CLI version fails closed. There is no invisible switch to an API provider. The existing CLI returns text, so structured output conformance varies by live model; a scripted exchange is not live provider verification.

The primary Antigravity run receives ordinary same-chat follow-ups at the next safe provider boundary. The same run and mutation ledger continue; the UI reports the instruction as read only after a valid provider reply. Existing API/Claude primary follow-up behaviour is unchanged.

Current limits: the account transport serializes CLI exchanges, and second-project / durable off-screen Antigravity support is not claimed. The project voice proposal lane remains file-only (explicit eligible work can use the ordinary project composer). Native terminal autonomy, provider-to-provider checkpoint migration, live billing metrics and universal skill/MCP compatibility are not added. The primary Managed runner uses its existing project tool policies and verifiers; providers do not receive OS access just by being selected.

Google references: [Headless CLI](https://antigravity.google/docs/cli/headless/) and [Custom agents](https://antigravity.google/docs/subagents/?app=cli). See VERIFICATION.md for observed results.

## Reviewed MCP calls

The Global assistant can discover a configured server's last verified tools and request an exact call on an enabled, checked HTTPS Streamable HTTP or SSE server assigned to the active agent. The user review names the server, tool, arguments and selected model recipient. Execution rechecks the same configuration, initializes a fresh session and lists the exact tool again before calling it once. No alternate transport replay, redirects, cross-origin legacy SSE endpoint, native stdio launch, resource/blob content, or inherited credentials are admitted on this path. Only bounded redacted result text is returned as untrusted data.

Global MCP grants are not inherited by project sessions. Project-wide provider parity, owner-controlled per-project MCP registry and scoped local/stdio execution are separate work. These checks do not validate any user's actual MCP endpoint.
