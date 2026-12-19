package com.orqen.harness.network

import java.io.Closeable
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.FutureTask
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * A coroutine deadline must not have to wait for blocking socket I/O to unwind.
 * Separate bounded pools prevent a cancelled call or blocked disconnect from
 * consuming all of the app's shared IO threads.
 */
internal object ManagedProviderDeadline {
    private fun pool(name: String) = ThreadPoolExecutor(2, 2, 20L, TimeUnit.SECONDS,
        ArrayBlockingQueue(4), { task -> Thread(task, name).apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()).apply { allowCoreThreadTimeOut(true) }
    private val workers = pool("Orqen-provider")
    private val cleanup = pool("Orqen-provider-close")

    suspend fun <T> await(block: ((Closeable) -> Unit) -> T): T = suspendCancellableCoroutine { continuation ->
        val cancelled = AtomicBoolean(false)
        val closeable = AtomicReference<Closeable?>()
        fun closeLater() {
            val socket = closeable.getAndSet(null) ?: return
            runCatching { cleanup.execute { runCatching { socket.close() } } }
        }
        val task = FutureTask<Unit> {
            val result = runCatching {
                block { socket ->
                    closeable.set(socket)
                    if (cancelled.get()) closeLater()
                }
            }
            closeable.set(null)
            continuation.resumeWith(result)
        }
        continuation.invokeOnCancellation {
            cancelled.set(true)
            task.cancel(true)
            workers.remove(task)
            closeLater()
        }
        if (!continuation.isActive) return@suspendCancellableCoroutine
        try {
            workers.execute(task)
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            continuation.resumeWith(Result.failure(ManagedProviderFailure.forStatus(0)))
        }
    }
}
