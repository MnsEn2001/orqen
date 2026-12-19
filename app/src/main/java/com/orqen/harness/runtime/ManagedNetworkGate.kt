package com.orqen.harness.runtime

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first

internal interface ManagedNetworkGate {
    fun offline(): Boolean
    suspend fun awaitDefaultNetwork()
}

internal class AndroidManagedNetworkGate(context: Context) : ManagedNetworkGate {
    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    // No default route, rather than "Internet not validated": some configured providers
    // are reachable on a LAN or VPN even if Android's public connectivity probe fails.
    override fun offline(): Boolean =
        connectivity?.let { cm -> runCatching { cm.activeNetwork == null }.getOrDefault(false) } ?: false

    override suspend fun awaitDefaultNetwork() {
        val cm = connectivity ?: return
        callbackFlow {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { trySend(Unit) }
            }
            val registered = runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess
            // Recheck after registration to close the check/subscribe race.
            if (!registered || !offline()) trySend(Unit)
            awaitClose { if (registered) runCatching { cm.unregisterNetworkCallback(callback) } }
        }.first()
    }
}
