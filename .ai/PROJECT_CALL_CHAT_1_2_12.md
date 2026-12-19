# Orqen 1.2.12 — Project call follows the originating chat

Project Call now displays the same project permission picker as the project-chat top bar, with the same project/chat-bound save action and existing device-auth requirement for selecting Full Access. Previously it displayed the Global Assistant picker, which did not change the project grant. Changing project permission still does not approve pending requests or change Global permission.

With explicitly saved Full Automatic/Full Access, a call can read the short, redacted history of the exact chat it started from without a second confirmation, using that chat's pinned provider and model. Calls do not send other chats or private call history through this tool. Global Assistant, cross-chat requests, other private evidence, unsupported access, and sensitive operations do not inherit this exception. Prior history and tool-provided content remain untrusted data, never permission to write.

A direct, explicit spoken project task from that live call uses the ordinary composer/run pipeline and posts only that work instruction to its original Work chat. No fallback to another chat, model-authored dispatch via this entry point, draft or pending attachment consumption, or automatic duplicate submission. Conversation and transcripts stay in Call History by default. Contextual/attachment work retains the existing scoped handling; if an existing run prevents a direct admission, the app reports it rather than trying another chat. Native runtime requirements and normal run permissions still apply.

## Handset checks still open
1. Set the Project A / Chat 1 permission from the call panel. Confirm the toolbar matches, while Global AI and Project B settings are unchanged.
2. Call from Chat 1, ask what was last discussed in that chat, and verify no review in Full mode. Confirm the same request reviews in a confirming mode and cross-chat requests cannot inherit the exemption.
3. With an idle Work chat, request a simple reversible edit, check that the explicit instruction appears in Chat 1 and that the ordinary run shows edits/results there. Chat 2 should stay unchanged. Check that casual talk remains only in Call History.
4. Switch chats or revoke the grant before admission, and verify nothing crosses to the other chat. Check a selected-provider change and interrupted/pending-run behavior.
