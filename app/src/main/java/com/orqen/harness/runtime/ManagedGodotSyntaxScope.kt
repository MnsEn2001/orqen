package com.orqen.harness.runtime

import com.orqen.harness.data.CentralMemoryPolicy
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/** Identify evidence for one primary Godot project, not sibling or hidden files. */
internal class ManagedGodotSyntaxScope(private val workspace: Path, private val root: Path) {
    val id = CentralMemoryPolicy.hash(root.toString())

    fun contains(path: String): Boolean = runCatching {
        val relative = Paths.get(path)
        val target = workspace.resolve(relative).normalize()
        !relative.isAbsolute && ManagedSyntaxPlan.isGodotPath(path) && target.startsWith(root) &&
            root.relativize(target).none { it.toString().startsWith(".") } &&
            generateSequence(target) { it.parent?.takeIf { parent -> parent != root } }
                .takeWhile { it != root }.none { candidate ->
                    Files.isSymbolicLink(candidate) ||
                        candidate != target && Files.isRegularFile(candidate.resolve("project.godot"))
                }
    }.getOrDefault(false)

    fun legacyGodotChecks(remaining: Set<String>): Set<String> {
        val found = mutableSetOf<String>()
        var seen = 0
        runCatching {
            Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (++seen > 4_000) return FileVisitResult.TERMINATE
                    return if (dir != root && (dir.fileName.toString().startsWith(".") ||
                            Files.isRegularFile(dir.resolve("project.godot")))) FileVisitResult.SKIP_SUBTREE
                    else FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (++seen > 4_000) return FileVisitResult.TERMINATE
                    val path = workspace.relativize(file).toString()
                    if (attrs.isRegularFile && contains(path)) {
                        val hash = CentralMemoryPolicy.hash(path)
                        if (hash in remaining) found += hash
                    }
                    return if (found.size == remaining.size) FileVisitResult.TERMINATE else FileVisitResult.CONTINUE
                }
            })
        }
        return found
    }
}
