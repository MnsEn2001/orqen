package com.orqen.harness.runtime

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AgentReleaseMetadataTest {
    @Test fun antigravityUsesAdvertisedArm64VersionRatherThanBaseline() {
        val metadata = JSONObject()
            .put("version", "1.5.30")
            .put("url", "https://storage.googleapis.com/antigravity-public/antigravity-cli/1.5.30-6546581994995712/linux-arm/cli_linux_arm64.tar.gz")
            .put("sha512", "a".repeat(128))
        val release = antigravityArmRelease(metadata) { it == "1.5.19" }
        assertEquals("1.5.30", release.version)
        assertEquals(metadata.getString("url"), release.url)
        assertThrows(IllegalArgumentException::class.java) { antigravityArmRelease(metadata) { true } }
        for (url in listOf(
            release.url.replace("storage.googleapis.com", "example.org"),
            release.url.replace("linux-arm", "linux-x64"),
            release.url.replace("1.5.30", "1.5.29"),
            release.url + "?redirect=true",
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                antigravityArmRelease(JSONObject(metadata.toString()).put("url", url)) { false }
            }
        }
    }

    @Test fun claudeRequiresOfficialRegistryPackageAndArm64ManifestChecksum() {
        val registry = JSONObject().put("name", "@anthropic-ai/claude-code").put("version", "2.1.346")
        val version = claudeLatestVersion(registry)
        val checksum = "b".repeat(64)
        val manifest = JSONObject().put("version", version).put("platforms",
            JSONObject().put("linux-arm64", JSONObject().put("checksum", checksum)))
        val release = claudeArmRelease(version, manifest)
        assertEquals("2.1.346", release.version)
        assertEquals("https://downloads.claude.ai/claude-code-releases/2.1.346/linux-arm64/claude", release.url)
        assertEquals(checksum, release.checksum)
        assertThrows(IllegalArgumentException::class.java) {
            claudeLatestVersion(JSONObject(registry.toString()).put("version", "2.1.346-rc.1"))
        }
        assertThrows(IllegalArgumentException::class.java) { claudeArmRelease("2.1.347", manifest) }
        assertThrows(IllegalArgumentException::class.java) {
            claudeArmRelease(version, JSONObject(manifest.toString()).put("platforms",
                JSONObject().put("linux-arm64", JSONObject().put("checksum", "not-a-checksum"))))
        }
    }
}
