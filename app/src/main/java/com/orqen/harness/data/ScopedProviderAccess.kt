package com.orqen.harness.data

import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.credentialScope

/**
 * Returns the active secret that belongs to [profile]'s own credential scope.
 * Custom providers keep their key per profile id and base URL, so editing either
 * one never reads another profile's key or a legacy mixed key.
 */
internal fun ApiKeyVault.forProvider(profile: ProviderProfile): String? =
    profile.credentialScope()?.let { scope -> get(scope) }

/** Lists only display metadata for the exact provider profile scope. */
internal fun ApiKeyVault.keysForProvider(profile: ProviderProfile): List<ApiKeyInfo> =
    profile.credentialScope()?.let(::list).orEmpty()
