package com.orqen.harness.runtime

import com.orqen.harness.model.DevStack
import kotlinx.coroutines.CancellationException

enum class DevStackInstallStatus {
    QUEUED, INSTALLING, INSTALLED, FAILED, INTERRUPTED;
    val active get() = this == QUEUED || this == INSTALLING
}

data class DevStackInstallItem(
    val stack: DevStack,
    val status: DevStackInstallStatus,
    val error: String? = null,
    val progress: RuntimeInstallProgress? = null,
)

internal fun optionalInstallOrder(requested: Iterable<DevStack>): List<DevStack> =
    requested.filter { it != DevStack.WEB }.distinct()

internal fun recoverDevStackInstalls(items: List<DevStackInstallItem>): List<DevStackInstallItem> =
    items.map { if (it.status.active) it.copy(status = DevStackInstallStatus.INTERRUPTED, progress = null) else it }

internal fun retryableDevStacks(items: List<DevStackInstallItem>, installed: Set<DevStack>): List<DevStack> =
    optionalInstallOrder(items.filter {
        it.status in setOf(DevStackInstallStatus.FAILED, DevStackInstallStatus.INTERRUPTED) && it.stack !in installed
    }.map { it.stack })

internal fun nextDevStackBatch(items: List<DevStackInstallItem>, requested: Iterable<DevStack>): List<DevStackInstallItem> {
    val order = optionalInstallOrder(requested)
    val active = order.map { DevStackInstallItem(it, DevStackInstallStatus.QUEUED) }
    // Keep completed and unselected retry history; only explicit selections become pending.
    return active + items.filter { it.stack !in order && !it.status.active }
}

internal suspend fun runDevStackInstalls(
    requested: Iterable<DevStack>,
    install: suspend (DevStack, suspend (RuntimeInstallProgress) -> Unit) -> Unit,
    update: (DevStackInstallItem) -> Unit,
) {
    for (stack in optionalInstallOrder(requested)) {
        update(DevStackInstallItem(stack, DevStackInstallStatus.INSTALLING))
        try {
            install(stack) { progress ->
                update(DevStackInstallItem(stack, DevStackInstallStatus.INSTALLING, progress = progress))
            }
            update(DevStackInstallItem(stack, DevStackInstallStatus.INSTALLED))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            val detail = error.message?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()?.take(260)
            update(DevStackInstallItem(stack, DevStackInstallStatus.FAILED, error = detail))
        }
    }
}
