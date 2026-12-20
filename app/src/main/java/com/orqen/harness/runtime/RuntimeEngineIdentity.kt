package com.orqen.harness.runtime

import com.orqen.harness.model.AgentKind

/**
 * Names the engine that receives the run, rather than its legacy selection ID
 * or the separately selected provider. Keep the upstream dsh label for its
 * actual installed package and for native dsh execution if that is enabled.
 */
internal object RuntimeEngineIdentity {
    const val ORQEN_HARNESS = "Orqen Harness"

    fun isBuiltIn(kind: AgentKind): Boolean =
        kind == AgentKind.DEEPSEEK_HARNESS && !ExternalRuntimeApproval.canExecuteTools(kind)

    fun label(kind: AgentKind): String = if (isBuiltIn(kind)) ORQEN_HARNESS else kind.title
}
