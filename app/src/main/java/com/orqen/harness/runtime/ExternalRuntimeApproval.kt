package com.orqen.harness.runtime

import android.content.Context
import com.orqen.harness.R
import com.orqen.harness.model.AgentKind

/** Never substitute PRoot for per-action approval: it cannot prevent damage within an app/project. */
internal object ExternalRuntimeApproval {
    const val CONFIGURATION_CODE = "ORQEN_APPROVAL_UNAVAILABLE"
    fun canExecuteTools(kind: AgentKind): Boolean = kind == AgentKind.CLAUDE_CODE
    fun failure(context: Context): String =
        "${com.orqen.harness.ui.AppStrings.get(context, R.string.runtime_approval_unavailable)} ($CONFIGURATION_CODE)"
}
