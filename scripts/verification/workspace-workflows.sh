#!/usr/bin/env bash
# Deterministic release checks for the workspace router; no GitHub writes / engine installs.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$root"
exec bash ./gradlew :app:testOnlineReleaseUnitTest \
    --tests '*MainStartupRegressionTest' \
    --tests '*WorkspaceBuildLaneTest' \
    --tests '*WorkspaceWorkflowTest' \
    --tests '*ProjectTopBarActionTest' \
    --tests '*ManagedWorkWorkflowTest' \
    --tests '*ManagedGodotSyntaxScopeTest' \
    --tests '*ManagedWebsiteEndToEndTest' \
    --tests '*CloudBuildEngineTest' \
    --tests '*CloudBuildSyncTest' "$@"
