package com.orqen.harness.runtime

import org.json.JSONObject

internal data class TrustedAgentRelease(val version: String, val url: String, val checksum: String)

private val stableVersion = Regex("[0-9]{1,6}[.][0-9]{1,6}[.][0-9]{1,6}")
private val sha256 = Regex("[A-Fa-f0-9]{64}")
private val sha512 = Regex("[A-Fa-f0-9]{128}")

internal fun claudeLatestVersion(registry: JSONObject): String {
    require(registry.getString("name") == "@anthropic-ai/claude-code") { "Unexpected Claude Code package." }
    return registry.getString("version").also {
        require(it.matches(stableVersion)) { "No compatible stable Claude Code version." }
    }
}

internal fun claudeArmRelease(version: String, manifest: JSONObject): TrustedAgentRelease {
    require(version.matches(stableVersion)) { "No compatible stable Claude Code version." }
    require(!manifest.has("version") || manifest.getString("version") == version) { "Unexpected Claude Code manifest version." }
    val checksum = manifest.getJSONObject("platforms").getJSONObject("linux-arm64").getString("checksum")
    require(checksum.matches(sha256)) { "Invalid Claude Code release checksum." }
    return TrustedAgentRelease(version, "$CLAUDE_RELEASE_BASE/$version/linux-arm64/claude", checksum)
}

internal fun antigravityArmRelease(manifest: JSONObject, isBelowMinimum: (String) -> Boolean): TrustedAgentRelease {
    val version = manifest.getString("version")
    require(version.matches(stableVersion) && !isBelowMinimum(version)) { "No compatible Antigravity release." }
    // Restrict metadata-supplied links to Google's official, versioned Linux ARM64 release bucket.
    val url = manifest.getString("url")
    val expected = Regex.escape("https://storage.googleapis.com/antigravity-public/antigravity-cli/$version") +
        "-[0-9]+/linux-arm/cli_linux_arm64[.]tar[.]gz"
    require(url.matches(Regex(expected))) { "Unexpected Antigravity release URL." }
    val checksum = manifest.getString("sha512")
    require(checksum.matches(sha512)) { "Invalid Antigravity release checksum." }
    return TrustedAgentRelease(version, url, checksum)
}

internal const val CLAUDE_RELEASE_BASE = "https://downloads.claude.ai/claude-code-releases"
