package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SkillLibraryTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun readsPortableMetadataAndPreservesReferences() {
        val root = temporary.newFolder()
        unpackSkillArchive(zip(
            "sample/SKILL.md" to "---\nname: sample\ndescription: >-\n  Read the reference.\n---\nUse references/token.txt.\n",
            "sample/references/token.txt" to "skill-marker",
        ), root)
        val directory = File(root, "sample")
        assertEquals("sample" to "Read the reference.", readSkill(directory))
        assertEquals("skill-marker", File(directory, "references/token.txt").readText())
    }

    @Test fun installsOnceAndPersistsScopeDisableAndRemoval() {
        val root = temporary.newFolder()
        val cache = temporary.newFolder()
        val archive = zip("test-skill/SKILL.md" to
            "---\nname: test-skill\ndescription: A test skill.\n---\nRead the reference.\n")
        val library = SkillLibrary(root, cache)
        library.stageZip { archive.inputStream() }.use { source ->
            library.install(source.choices.single(), source.source, "one")
            assertThrows(IllegalArgumentException::class.java) {
                library.install(source.choices.single(), source.source, "two")
            }
        }
        val reopened = SkillLibrary(root, cache)
        val installed = reopened.enabled("one").single()
        assertTrue(reopened.enabled("two").isEmpty())
        reopened.configure(installed, null, false)
        assertTrue(reopened.enabled("one").isEmpty())
        reopened.configure(reopened.installed().single(), null, true)
        assertEquals("test-skill", reopened.enabled("two").single().name)
        reopened.uninstall(reopened.installed().single())
        assertTrue(SkillLibrary(root, cache).installed().isEmpty())
    }

    @Test fun assistantTogglePreservesExactProjectScope() {
        val root = temporary.newFolder()
        val cache = temporary.newFolder()
        val library = SkillLibrary(root, cache)
        val archive = zip("approved/SKILL.md" to "---\nname: approved\ndescription: Sample skill.\n---\n")
        library.stageZip { archive.inputStream() }.use { source ->
            library.install(source.choices.single(), source.source, "project-a")
        }
        assertEquals(null, library.configureEnabledByName("../approved", false))
        assertEquals(false, library.configureEnabledByName("approved", false)?.enabled)
        assertTrue(library.enabled("project-a").isEmpty())
        assertEquals("project-a", library.configureEnabledByName("approved", true)?.projectId)
        assertEquals("approved", library.enabled("project-a").single().name)
        assertTrue(library.enabled("project-b").isEmpty())
    }

    @Test fun reviewedRemovalRejectsAChangedRevisionAndDoesNotRemoveAnotherScope() {
        val library = SkillLibrary(temporary.newFolder(), temporary.newFolder())
        val source = temporary.newFolder().apply {
            File(this, "SKILL.md").writeText("---\nname: sample\ndescription: Local fixture.\n---\nInitial guidance.")
        }
        library.install(source, "ZIP import", null)
        val approved = requireNotNull(library.verifyAppSkill("sample"))
        assertEquals(64, approved.revision.length)
        File(approved.skill.directory, "note.txt").writeText("A new revision")
        assertFalse(library.uninstallReviewed("sample", approved.revision))
        val reviewedAgain = requireNotNull(library.verifyAppSkill("sample"))
        assertEquals(2, reviewedAgain.fileCount)
        assertTrue(library.uninstallReviewed("sample", reviewedAgain.revision))
        assertTrue(library.installed().isEmpty())
        library.install(source, "ZIP import", "project-x")
        assertEquals(null, library.verifyAppSkill("sample"))
        assertFalse(library.uninstallReviewed("sample", reviewedAgain.revision))
        assertEquals("project-x", library.installed().single().projectId)
    }

    @Test fun pinnedUpdateRequiresSameCatalogFamilyAndPromotesDisabledSnapshot() {
        val library = SkillLibrary(temporary.newFolder(), temporary.newFolder())
        val entry = featuredSkills.single { it.name == "frontend-design" }
        val oldSource = entry.url.replace(Regex("/tree/[0-9a-f]{40}/"), "/tree/${"a".repeat(40)}/")
        val source = temporary.newFolder().apply {
            File(this, "SKILL.md").writeText("---\nname: frontend-design\ndescription: Local fixture.\n---\nInitial guidance.")
        }
        library.install(source, oldSource, null)
        val before = requireNotNull(library.verifyAppSkill(entry.name))
        assertEquals(entry, library.reviewedFeaturedUpdate(entry.name, before.revision))
        assertEquals(null, library.reviewedFeaturedUpdate(entry.name, "0".repeat(64)))
        File(source, "SKILL.md").appendText(" Updated.")
        assertFalse(library.replaceReviewedFeatured(source, entry.name, before.revision, entry.url.replace("anthropics", "other")))
        assertThrows(IllegalStateException::class.java) {
            library.replaceReviewedFeatured(source, entry.name, before.revision, entry.url) { error("cancelled") }
        }
        assertEquals(before.revision, library.verifyAppSkill(entry.name)?.revision)
        assertTrue(library.replaceReviewedFeatured(source, entry.name, before.revision, entry.url))
        val after = requireNotNull(library.verifyAppSkill(entry.name))
        assertFalse(after.skill.enabled)
        assertEquals(entry.url, after.skill.source)
        assertFalse(after.revision == before.revision)
        assertEquals(null, library.reviewedFeaturedUpdate(entry.name, after.revision))
        assertTrue(library.enabled("project-x").isEmpty())
    }

    @Test fun interruptedPromotionRecoversPriorRevisionButNeverRevivesRemovedSkill() {
        val root = temporary.newFolder()
        val library = SkillLibrary(root, temporary.newFolder())
        val source = temporary.newFolder().apply {
            File(this, "SKILL.md").writeText("---\nname: sample\ndescription: Local fixture.\n---\n")
        }
        library.install(source, "ZIP import", null)
        val before = requireNotNull(library.verifyAppSkill("sample"))
        Files.move(File(root, "sample").toPath(), File(root, ".featured-prior-sample").toPath())
        assertEquals(before.revision, library.verifyAppSkill("sample")?.revision)
        File(root, "sample").copyRecursively(File(root, ".featured-prior-sample"))
        assertTrue(library.uninstallReviewed("sample", before.revision))
        assertTrue(library.installed().isEmpty())
    }

    @Test fun assistantVerificationRefusesSymlinksWithoutReadingTheirTargets() {
        val library = SkillLibrary(temporary.newFolder(), temporary.newFolder())
        val source = temporary.newFolder().apply {
            File(this, "SKILL.md").writeText("---\nname: sample\ndescription: Local fixture.\n---\n")
        }
        library.install(source, "ZIP import", null)
        val before = requireNotNull(library.verifyAppSkill("sample"))
        val outside = temporary.newFile().apply { writeText("external content") }
        Files.createSymbolicLink(File(before.skill.directory, "linked").toPath(), outside.toPath())
        assertEquals(null, library.verifyAppSkill("sample"))
        assertFalse(library.uninstallReviewed("sample", before.revision))
        assertEquals("external content", outside.readText())
    }

    @Test fun assistantSearchUsesOnlyFeaturedMetadata() {
        val matching = AssistantSkillLifecycle.search("frontend")
        assertEquals(1, matching.length())
        assertEquals("frontend-design", matching.getJSONObject(0).getString("name"))
        assertFalse(matching.getJSONObject(0).has("source"))
        assertEquals(0, AssistantSkillLifecycle.search("https://different.example/skill").length())
    }

    @Test fun rejectsMalformedMetadataAndArchiveTraversal() {
        val root = temporary.newFolder()
        File(root, "SKILL.md").writeText("---\nname: ../escape\ndescription: invalid\n---\n")
        assertThrows(IllegalArgumentException::class.java) { readSkill(root) }
        assertThrows(IllegalArgumentException::class.java) {
            unpackSkillArchive(zip("../escaped.txt" to "outside"), root)
        }
        assertFalse(File(root.parentFile, "escaped.txt").exists())
    }

    @Test fun pinnedFolderImportExtractsOnlyTheRequestedDirectory() {
        val root = temporary.newFolder()
        unpackSkillArchive(zip(
            "repository-sha/README.md" to "skip",
            "repository-sha/skills/target/SKILL.md" to "keep",
            "repository-sha/skills/target/references/proof" to "keep",
        ), root, "skills/target")
        assertFalse(File(root, "repository-sha/README.md").exists())
        assertTrue(File(root, "repository-sha/skills/target/references/proof").isFile)
    }

    @Test fun sharedMcpConfigurationKeepsExistingServersAndRejectsCollisions() {
        val existing = """{"mcpServers":{"custom":{"command":"custom-tool"}}}"""
        val result = JSONObject(mergeSkillMcp(existing, "rea", JSONObject().put("command", "node")))
            .getJSONObject("mcpServers")
        assertEquals("custom-tool", result.getJSONObject("custom").getString("command"))
        assertEquals("node", result.getJSONObject("rea").getString("command"))
        assertThrows(IllegalStateException::class.java) {
            mergeSkillMcp(existing, "custom", JSONObject())
        }
    }

    @Test fun deepSeekUsesTheSdkInsertOverlay() {
        val settings = JSONArray(deepSeekSkillMcp("rea", JSONObject().put("command", "node")))
        val entry = settings.getJSONObject(0).getJSONArray("insert").getJSONObject(0)
        assertEquals("@deepseek-ai/dsh-mcp-client", entry.getString("name"))
        assertEquals("stdio", entry.getJSONObject("config").getString("transport"))
        assertEquals("rea", entry.getJSONObject("config").getString("serverName"))
    }

    private fun zip(vararg entries: Pair<String, String>): File {
        val target = temporary.newFile()
        ZipOutputStream(target.outputStream()).use { output ->
            for ((name, content) in entries) {
                output.putNextEntry(ZipEntry(name))
                output.write(content.toByteArray())
                output.closeEntry()
            }
        }
        return target
    }
}
