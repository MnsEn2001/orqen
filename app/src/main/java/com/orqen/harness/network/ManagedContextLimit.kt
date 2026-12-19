package com.orqen.harness.network

/** Local preflight rejection: no generation request or tool side effect was issued. */
internal class ManagedContextLimit : IllegalStateException("ORQEN_MANAGED_BUDGET: context")
