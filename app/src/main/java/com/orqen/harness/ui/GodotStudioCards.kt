package com.orqen.harness.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.runtime.GodotVisualProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun StudioPill(label: String) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun StudioActionCard(
    icon: ImageVector, title: Int, description: Int, enabled: Boolean, primary: Boolean = false, onClick: () -> Unit,
) {
    OutlinedCard(
        onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor =
            if (primary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Icon(icon, null, Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(description), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun StudioVisualResult(result: GodotVisualProbe.Result) {
    OutlinedCard {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(stringResource(R.string.godot_studio_visual), style = MaterialTheme.typography.titleMedium)
            val frameStatus = when {
                result.before == null -> R.string.godot_studio_no_frame
                result.before.dark || result.after?.dark == true -> R.string.godot_studio_dark_frame
                else -> R.string.godot_studio_frame_ok
            }
            StudioPill(stringResource(frameStatus))
            Text(stringResource(when (result.interaction) {
                GodotVisualProbe.Interaction.AMBIGUOUS -> R.string.godot_studio_button_ambiguous
                GodotVisualProbe.Interaction.NOT_FOUND -> R.string.godot_studio_button_missing
                GodotVisualProbe.Interaction.NO_RESPONSE -> R.string.godot_studio_button_no_response
                GodotVisualProbe.Interaction.RESPONDED -> if (result.sceneChanged)
                    R.string.godot_studio_scene_changed else R.string.godot_studio_button_only
            }), style = MaterialTheme.typography.bodyMedium)
            result.before?.let { StudioFrame(R.string.godot_studio_before, it) }
            result.after?.let { StudioFrame(R.string.godot_studio_after, it) }
            Text(stringResource(R.string.godot_studio_visual_limits), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StudioFrame(label: Int, frame: GodotVisualProbe.Frame) {
    val bitmap by produceState<ImageBitmap?>(null, frame.png) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(frame.png.path, options)
                if (options.outWidth !in 1..960 || options.outHeight !in 1..960) null
                else BitmapFactory.decodeFile(frame.png.path)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
    bitmap?.let {
        Image(it, stringResource(label), Modifier.fillMaxWidth().heightIn(max = 260.dp), contentScale = ContentScale.Fit)
    }
}
