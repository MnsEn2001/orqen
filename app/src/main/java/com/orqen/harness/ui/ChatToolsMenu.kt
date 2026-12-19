package com.orqen.harness.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orqen.harness.R

/** Maximum number of attachments the composer accepts in one go. */
private const val MAX_MEDIA_ITEMS = 10

/**
 * The composer's left-hand tools button.
 *
 * Replaces the old attach-only icon with a "+" that opens an anchored menu over the button:
 *  - Photo/video: Android Photo Picker (no storage permission needed), still falling back to a
 *    plain document picker on devices whose picker cannot hand back media.
 *  - Take photo: keeps the previous camera flow.
 *  - Any file: Storage Access Framework with the wildcard type.
 *
 * The launchers live here so the host screen only supplies callbacks, and every picked Uri is
 * handed to the same [onPickedUris] path the app already used.
 */
@Composable
fun ChatToolsButton(
    attachmentLimitReached: Boolean,
    onPickedUris: (List<Uri>) -> Unit,
    onTakePhoto: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSwarms: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_MEDIA_ITEMS),
    ) { uris -> if (uris.isNotEmpty()) onPickedUris(uris) }

    // Any MIME type: the agent decides what it can actually read, and the app says so plainly
    // rather than pretending an unreadable file was analysed.
    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> if (uris.isNotEmpty()) onPickedUris(uris) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) onPickedUris(listOf(uri)) }

    Box(modifier) {
        Box(
            modifier = Modifier.width(40.dp).height(46.dp)
                .clickable(enabled = !attachmentLimitReached || onOpenSwarms != null, role = Role.Button) { menuOpen = true },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(29.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.chat_tools_menu),
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                enabled = !attachmentLimitReached,
                text = { Text(stringResource(R.string.chat_tools_photo_video)) },
                leadingIcon = { Icon(Icons.Default.PhotoLibrary, null) },
                onClick = {
                    menuOpen = false
                    runCatching {
                        mediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                        )
                    }.onFailure {
                        // A picker without the photo-picker module: fall back to the SAF picker.
                        runCatching { anyFilePicker.launch(arrayOf("image/*", "video/*")) }
                    }
                },
            )
            DropdownMenuItem(
                enabled = !attachmentLimitReached,
                text = { Text(stringResource(R.string.chat_take_photo)) },
                leadingIcon = { Icon(Icons.Default.PhotoCamera, null) },
                onClick = { menuOpen = false; onTakePhoto() },
            )
            DropdownMenuItem(
                enabled = !attachmentLimitReached,
                text = { Text(stringResource(R.string.chat_tools_any_file)) },
                leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                onClick = {
                    menuOpen = false
                    runCatching { anyFilePicker.launch(arrayOf("*/*")) }
                },
            )
            DropdownMenuItem(
                enabled = !attachmentLimitReached,
                text = { Text(stringResource(R.string.chat_tools_folder_upload)) },
                leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                onClick = { menuOpen = false; runCatching { folderPicker.launch(null) } },
            )
            onOpenSwarms?.let { open ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_tools_swarms)) },
                    onClick = { menuOpen = false; open() },
                )
            }
        }
    }
}
