package com.orqen.harness.runtime

import com.orqen.harness.runtime.WorkspaceTransfer.Mode
import com.orqen.harness.runtime.WorkspaceTransfer.Problem
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceTransferTest {
    @get:Rule val temporary = TemporaryFolder()
    private val root: Path get() = temporary.root.toPath().toRealPath()

    private fun read(path: Path) = path.toFile().readText()

    private fun folder(relative: String) = Files.createDirectories(root.resolve(relative))
    private fun write(relative: String, text: String): Path {
        val path = root.resolve(relative)
        Files.createDirectories(path.parent)
        path.toFile().writeText(text)
        return path
    }

    @Test fun copiesCheckedFilesAndFoldersWithNestedContentsAndLeavesUncheckedEntriesAlone() {
        val source = write("รายงาน.txt", "ภาษาไทย")
        val contents = ByteArray(300_000) { it.toByte() }
        val large = folder("assets/sub").resolve("image.bin")
        Files.write(large, contents)
        folder("assets/empty")
        val unchecked = write("unselected.txt", "keep")
        val target = folder("archive/monthly")
        val count = WorkspaceTransfer.run(root, setOf("รายงาน.txt", "assets", "assets/sub/image.bin"),
            "archive/monthly", Mode.COPY)
        assertEquals(2, count)
        assertEquals("ภาษาไทย", read(source))
        assertEquals("ภาษาไทย", read(target.resolve("รายงาน.txt")))
        assertArrayEquals(contents, Files.readAllBytes(target.resolve("assets/sub/image.bin")))
        assertArrayEquals(contents, Files.readAllBytes(large))
        assertTrue(Files.isDirectory(target.resolve("assets/empty")))
        assertTrue(Files.exists(unchecked))
        assertFalse(Files.exists(target.resolve("unselected.txt")))
        assertFalse(Files.list(target).use { it.anyMatch { p -> WorkspaceTransfer.stagingName(p.fileName.toString()) } })
    }

    @Test fun movesBatchToProjectRootLeavingUnselectedAndAlreadyAtRootInPlace() {
        val child = write("details/session/logo.svg", "art")
        val directory = folder("drafts/ready")
        val story = write("drafts/ready/one.txt", "story")
        val unchecked = write("drafts/leave.txt", "leave")
        val alreadyAtRoot = write("already.md", "keep")
        assertEquals(2, WorkspaceTransfer.run(root, setOf("details/session/logo.svg", "drafts/ready", "already.md"), "", Mode.MOVE))
        assertFalse(Files.exists(child))
        assertFalse(Files.exists(directory))
        assertFalse(Files.exists(story))
        assertEquals("art", read(root.resolve("logo.svg")))
        assertEquals("story", read(root.resolve("ready/one.txt")))
        assertEquals("keep", read(alreadyAtRoot))
        assertEquals("leave", read(unchecked))
    }

    @Test fun copiesNestedFileToRootWithoutAlteringItsOriginal() {
        val original = write("nested/document.txt", "version")
        assertEquals(1, WorkspaceTransfer.run(root, setOf("nested/document.txt"), "", Mode.COPY))
        assertEquals("version", read(root.resolve("document.txt")))
        assertEquals("version", read(original))
    }

    @Test fun collisionsAreRejectedForTheEntireBatchWithoutOverwritingOrMerging() {
        val a = write("a.txt", "untouched")
        val b = write("src/b.txt", "new")
        val prior = write("dst/b.txt", "existing")
        assertEquals(Problem.COLLISION, assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, linkedSetOf("a.txt", "src/b.txt"), "dst", Mode.MOVE)
        }.problem)
        assertEquals("existing", read(prior))
        assertTrue(Files.exists(a))
        assertTrue(Files.exists(b))
        assertFalse(Files.exists(root.resolve("dst/a.txt")))
    }

    @Test fun duplicateBasenamesFromDifferentDirectoriesDoNotWriteEitherCopy() {
        write("a/doc.txt", "a")
        write("b/doc.txt", "b")
        val target = folder("dst")
        assertEquals(Problem.COLLISION, assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("a/doc.txt", "b/doc.txt"), "dst", Mode.COPY)
        }.problem)
        assertEquals(0L, Files.list(target).use { it.count() })
    }

    @Test fun preventsSameLocationAndRecursiveMoveEvenWithAFileAlsoSelected() {
        val source = folder("src/nested")
        write("keep.txt", "test")
        assertEquals(Problem.SAME_FOLDER, assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("keep.txt"), "", Mode.MOVE)
        }.problem)
        assertEquals(Problem.INSIDE_SELECTION, assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("keep.txt", "src"), "src/nested", Mode.MOVE)
        }.problem)
        assertTrue(Files.exists(source))
        assertTrue(Files.exists(root.resolve("keep.txt")))
    }

    @Test fun rejectsSiblingProjectTraversalAndSymlinkSourcesOrDestinations() {
        val home = folder("home")
        val first = folder("home/one")
        val second = folder("home/two")
        val item = write("home/one/item.txt", "private")
        Files.createSymbolicLink(first.resolve("linked-folder"), second)
        Files.createSymbolicLink(first.resolve("linked-file"), item)
        for (path in listOf("../two", second.toString(), "linked-folder")) {
            assertThrows(WorkspaceTransfer.Rejected::class.java) {
                WorkspaceTransfer.run(first, setOf("item.txt"), path, Mode.MOVE)
            }
        }
        Files.createDirectory(first.resolve("dst"))
        assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(first, setOf("linked-file"), "dst", Mode.COPY)
        }
        assertTrue(Files.exists(home.resolve("one/item.txt")))
        assertEquals(0L, Files.list(second).use { it.count() })
    }

    @Test fun protectsNestedMetadataAndDoesNotTransferTorunInternalFiles() {
        val metadata = write("repo/.git/config", "private")
        val key = write("repo/.signing/release.p12", "private")
        val target = folder("dst")
        for (mode in Mode.entries) {
            assertEquals(Problem.PROTECTED, assertThrows(WorkspaceTransfer.Rejected::class.java) {
                WorkspaceTransfer.run(root, setOf("repo"), "dst", mode)
            }.problem)
        }
        assertTrue(Files.exists(metadata))
        assertTrue(Files.exists(key))
        assertEquals(0L, Files.list(target).use { it.count() })
    }

    @Test fun manuallyMovesNormalConfigurationFilesAndSecretsNamedDirectoriesWithoutChangingImportPolicy() {
        val env = write("app/.env", "LOCAL_TEST_VALUE=fixture")
        val properties = write("app/gradle.properties", "org.gradle.parallel=true")
        val nestedNotes = write("app/assets/attachments/notes.txt", "project asset")
        val dst = folder("config/secrets")
        assertNull(WorkspaceUpload.parent(root, "config/secrets"))
        assertEquals(1, WorkspaceTransfer.run(root, setOf("app"), "config/secrets", Mode.MOVE))
        assertFalse(Files.exists(env))
        assertFalse(Files.exists(properties))
        assertFalse(Files.exists(nestedNotes))
        assertEquals("LOCAL_TEST_VALUE=fixture", read(dst.resolve("app/.env")))
        assertEquals("org.gradle.parallel=true", read(dst.resolve("app/gradle.properties")))
        assertEquals("project asset", read(dst.resolve("app/assets/attachments/notes.txt")))
    }

    @Test fun copiesLocalConfigToRootAndAllowsPathsLongerThanTheZipImportPolicy() {
        val subdir = (1..36).joinToString("/") { "dir${it}-nested" }
        val original = write("$subdir/.npmrc", "fixture settings")
        assertEquals(1, WorkspaceTransfer.run(root, setOf("$subdir/.npmrc"), "", Mode.COPY))
        assertEquals("fixture settings", read(root.resolve(".npmrc")))
        assertEquals("fixture settings", read(original))
    }

    @Test fun reportsWhichPathWasMissingOrProtectedInsteadOfOneGenericMessage() {
        folder("dst")
        write("source/.signing/signing.data", "fixture")
        val blocked = assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("source"), "dst", Mode.MOVE)
        }
        assertEquals(Problem.PROTECTED, blocked.problem)
        assertEquals("source/.signing", blocked.entry)
        val missing = assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("removed.txt"), "dst", Mode.COPY)
        }
        assertEquals(Problem.MISSING, missing.problem)
        assertEquals("removed.txt", missing.entry)
        assertEquals(0L, Files.list(root.resolve("dst")).use { it.count() })
    }

    @Test fun cannotPlaceAnOrdinaryFolderIntoAReservedControlLocation() {
        val attachments = folder("assets/attachments")
        write("assets/attachments/notes.txt", "ordinary")
        val rejected = assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("assets/attachments"), "", Mode.MOVE)
        }
        assertEquals(Problem.PROTECTED, rejected.problem)
        assertEquals("attachments", rejected.entry)
        assertTrue(Files.exists(attachments))
        assertFalse(Files.exists(root.resolve("attachments")))
    }

    /** Simulates a filesystem that reports change time rather than birth time. */
    private fun changingRootTimestamp(rootPath: Path, hideKey: Boolean = false): (Path) -> BasicFileAttributes = { path ->
        val actual = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        object : BasicFileAttributes by actual {
            override fun creationTime(): FileTime = if (path == rootPath) {
                FileTime.fromMillis(1000L + Files.list(path).use { it.count() } * 1000L)
            } else actual.creationTime()

            override fun fileKey(): Any? = if (hideKey) null else actual.fileKey()
        }
    }

    @Test fun movesMultipleFoldersToRootWhenDirectoryTimestampChangesAfterEachMove() {
        val from = listOf("incoming/audio/a.txt", "incoming/art/b.txt", "draft/text/c.txt")
        from.forEach { write(it, it) }
        val reader = changingRootTimestamp(root)
        val beforeKey = reader(root).fileKey()
        val beforeTime = reader(root).creationTime()
        assertEquals(3, WorkspaceTransfer.run(root, linkedSetOf("incoming/audio", "incoming/art", "draft/text"),
            "", Mode.MOVE, readAttributes = reader))
        assertEquals(beforeKey, reader(root).fileKey())
        assertNotEquals(beforeTime, reader(root).creationTime())
        for (file in from) {
            assertFalse(Files.exists(root.resolve(file)))
            assertEquals(file, read(root.resolve(file.split('/').drop(1).joinToString("/"))))
        }
    }

    @Test fun copyStagingDoesNotInvalidateKeylessRootWhenPosixIdentityIsAvailable() {
        write("in/a.txt", "a")
        write("in/b.txt", "b")
        val timestampChanges = mutableSetOf<FileTime>()
        val reportedAttributes = changingRootTimestamp(root, hideKey = true)
        val count = WorkspaceTransfer.run(root, setOf("in/a.txt", "in/b.txt"), "", Mode.COPY,
            readAttributes = { path ->
                reportedAttributes(path).also { if (path == root) timestampChanges += it.creationTime() }
            },
            fallbackKey = { path ->
                val native = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
                native.getValue("dev") to native.getValue("ino")
            })
        assertEquals(2, count)
        assertTrue(timestampChanges.size >= 3)
        assertEquals("a", read(root.resolve("a.txt")))
        assertEquals("b", read(root.resolve("b.txt")))
        assertTrue(Files.exists(root.resolve("in/a.txt")))
    }

    @Test fun differentDirectoryAtSamePathStillFailsBeforePublishing() {
        folder("dst")
        val source = write("incoming/art/a.txt", "art")
        var guardCalls = 0
        val rejected = assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("incoming/art"), "dst", Mode.MOVE) {
                if (++guardCalls == 2) {
                    Files.move(root.resolve("dst"), root.resolve("original-dst"))
                    folder("dst")
                }
            }
        }
        assertEquals(Problem.CHANGED, rejected.problem)
        assertTrue(Files.exists(source))
        assertEquals(0L, Files.list(root.resolve("dst")).use { it.count() })
    }

    @Test fun rejectsProviderThatCannotSupplyAStableIdentity() {
        val file = write("incoming/a.txt", "a")
        val err = assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("incoming/a.txt"), "", Mode.MOVE,
                readAttributes = changingRootTimestamp(root, hideKey = true))
        }
        assertEquals(Problem.UNAVAILABLE, err.problem)
        assertTrue(Files.exists(file))
        assertFalse(Files.exists(root.resolve("a.txt")))
    }

    @Test fun asksBeforeMergingOrReplacingAndLeavesEveryPathUntouched() {
        val old = write("src/config.txt", "old")
        val update = write("incoming/src/config.txt", "new")
        val ask = assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("incoming/src"), "", Mode.MOVE, reportMerge = true)
        }
        assertEquals(Problem.MERGE_REQUIRED, ask.problem)
        assertEquals("old", read(old))
        assertEquals("new", read(update))
    }

    @Test fun mergesConfirmedMoveWithoutRemovingOldOnlyOrRewritingIdenticalFiles() {
        val oldOnly = write("src/keep.txt", "keep")
        val same = write("src/same.txt", "same")
        Files.setLastModifiedTime(same, FileTime.fromMillis(1600000000000))
        write("src/config.txt", "old")
        write("incoming/src/config.txt", "new")
        write("incoming/src/same.txt", "same")
        write("incoming/src/sub/new.txt", "new asset")
        folder("incoming/src/empty")
        assertEquals(1, WorkspaceTransfer.run(root, setOf("incoming/src"), "", Mode.MOVE, mergeApproved = true))
        assertFalse(Files.exists(root.resolve("incoming/src")))
        assertEquals("new", read(root.resolve("src/config.txt")))
        assertEquals("keep", read(oldOnly))
        assertEquals(FileTime.fromMillis(1600000000000), Files.getLastModifiedTime(same))
        assertEquals("new asset", read(root.resolve("src/sub/new.txt")))
        assertTrue(Files.isDirectory(root.resolve("src/empty")))
    }

    @Test fun confirmedCopyKeepsTheUploadedFolder() {
        write("src/old.txt", "old")
        val from = write("incoming/src/old.txt", "updated")
        write("incoming/src/another.txt", "added")
        WorkspaceTransfer.run(root, setOf("incoming/src"), "", Mode.COPY, mergeApproved = true)
        assertTrue(Files.exists(from))
        assertEquals("updated", read(root.resolve("src/old.txt")))
        assertEquals("added", read(root.resolve("src/another.txt")))
    }

    @Test fun incompatibleNestedTypeStopsBeforeAnythingIsChanged() {
        val existing = write("src/nested", "old file")
        val incoming = write("incoming/src/nested/new.txt", "new")
        val extra = write("incoming/src/added.txt", "added")
        val e = assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.run(root, setOf("incoming/src"), "", Mode.MOVE, mergeApproved = true)
        }
        assertEquals(Problem.COLLISION, e.problem)
        assertEquals("old file", read(existing))
        assertTrue(Files.exists(incoming))
        assertTrue(Files.exists(extra))
        assertFalse(Files.exists(root.resolve("src/added.txt")))
    }

    @Test fun updateRollbackRestoresBothUploadedAndExistingVersions() {
        val originalA = write("a.txt", "old a")
        val originalB = write("b.txt", "old b")
        val newA = write("incoming/a.txt", "new a")
        val newB = write("incoming/b.txt", "new b")
        assertThrows(IOException::class.java) {
            WorkspaceTransfer.run(root, linkedSetOf("incoming/a.txt", "incoming/b.txt"), "", Mode.MOVE, mergeApproved = true) {
                if (read(originalA) == "new a") throw IOException("interrupted")
            }
        }
        assertEquals("old a", read(originalA))
        assertEquals("old b", read(originalB))
        assertEquals("new a", read(newA))
        assertEquals("new b", read(newB))
    }

    @Test fun deletesExactlyTheSelectedFilesAndDirectories() {
        val single = write("single.txt", "remove")
        val nested = write("selected/assets/image.txt", "remove")
        val keep = write("untouched/keep.txt", "keep")
        assertEquals(2, WorkspaceTransfer.delete(root, linkedSetOf("single.txt", "selected", "selected/assets/image.txt")))
        assertFalse(Files.exists(single))
        assertFalse(Files.exists(nested))
        assertFalse(Files.exists(root.resolve("selected")))
        assertEquals("keep", read(keep))
    }

    @Test fun protectedChildAbortsWholeBatchDeletion() {
        val remove = write("safe.txt", "unchanged")
        val internal = write("parent/.signing/contents", "protected")
        assertEquals(Problem.PROTECTED, assertThrows(WorkspaceTransfer.Rejected::class.java) {
            WorkspaceTransfer.delete(root, setOf("safe.txt", "parent"))
        }.problem)
        assertEquals("unchanged", read(remove))
        assertEquals("protected", read(internal))
    }

    @Test fun interruptedBulkDeletionRestoresStagedItems() {
        val a = write("a.txt", "before")
        val b = write("b.txt", "before")
        assertThrows(IOException::class.java) {
            WorkspaceTransfer.delete(root, linkedSetOf("a.txt", "b.txt")) {
                if (!Files.exists(a)) throw IOException("interrupted")
            }
        }
        assertEquals("before", read(a))
        assertEquals("before", read(b))
    }

    @Test fun ifPublishFailsHalfwayMovesAlreadyPublishedItemsBack() {
        val sources = listOf(write("a.txt", "a"), write("b.txt", "b"))
        val target = folder("dst")
        assertThrows(IOException::class.java) {
            WorkspaceTransfer.run(root, linkedSetOf("a.txt", "b.txt"), "dst", Mode.MOVE) {
                if (Files.exists(target.resolve("a.txt"))) throw IOException("workspace lost owner")
            }
        }
        assertEquals(listOf("a", "b"), sources.map(::read))
        assertEquals(0L, Files.list(target).use { it.count() })
    }

    @Test fun ifCopyCannotFinishRemovesStagingAndPreservesOriginals() {
        val first = write("a.txt", "a")
        val target = folder("dst")
        val second = write("b.txt", "b")
        assertThrows(IOException::class.java) {
            WorkspaceTransfer.run(root, linkedSetOf("a.txt", "b.txt"), "dst", Mode.COPY, check = {
                if (Files.exists(target.resolve("a.txt"))) throw IOException("interrupted")
            })
        }
        assertEquals("a", read(first))
        assertEquals("b", read(second))
        assertEquals(0L, Files.list(target).use { it.count() })
    }
}
