package com.orqen.harness.ui
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.io.File
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

@Composable internal fun ProjectDeletionStripe() {
    val progress = rememberInfiniteTransition(label = "project-deletion").animateFloat(
        -0.35f, 1.35f, infiniteRepeatable(tween(1350, easing = LinearEasing)), label = "left-to-right")
    val red = Color(0xFFDC2626)
    val pale = red.copy(alpha = 0.30f)
    Canvas(Modifier.fillMaxWidth().height(5.dp)) {
        val center = size.width * progress.value
        drawRect(Brush.horizontalGradient(listOf(pale, red, pale), center - size.width * .34f, center + size.width * .34f))
    }
}

internal fun safeDeleteProjectTree(directory: File) {
    val path = directory.toPath()
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
    Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.delete(file)
            return FileVisitResult.CONTINUE
        }
        override fun postVisitDirectory(dir: Path, exc: java.io.IOException?): FileVisitResult {
            if (exc != null) throw exc
            Files.delete(dir)
            return FileVisitResult.CONTINUE
        }
    })
}
