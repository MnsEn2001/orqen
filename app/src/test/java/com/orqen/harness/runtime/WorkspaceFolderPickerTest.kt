package com.orqen.harness.runtime

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.activity.result.contract.ActivityResultContracts
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [34])
class WorkspaceFolderPickerTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun androidTreeResultCopiesIntoChosenProjectDirectory() {
        val context = RuntimeEnvironment.getApplication()
        val asset = byteArrayOf(7, 4, 11)
        val source = tmp.newFile("source.png").apply { writeBytes(asset) }
        val providerAuthority = "orqen.tests.folder"
        val tree = DocumentsContract.buildTreeDocumentUri(providerAuthority, "chosen")
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                               selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
                check(uri.pathSegments.take(2) == listOf("tree", "chosen"))
                val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
                check(columns.toList() == projection?.toList())
                return MatrixCursor(columns).apply {
                    when (uri.pathSegments.drop(2)) {
                        listOf("document", "chosen") -> addRow(arrayOf("chosen", "cave_fang", Document.MIME_TYPE_DIR))
                        listOf("document", "chosen", "children") -> addRow(arrayOf("idle", "01_idle", Document.MIME_TYPE_DIR))
                        listOf("document", "idle", "children") -> addRow(arrayOf("sprite", "ภาพ.png", "image/png"))
                        else -> error("Unexpected query")
                    }
                }
            }
            override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
                check(uri == DocumentsContract.buildDocumentUriUsingTree(tree, "sprite") && mode == "r")
                return ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = error("Read only")
            override fun insert(uri: Uri, values: ContentValues?) = error("Read only")
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = error("Read only")
        }
        provider.attachInfo(context, ProviderInfo().apply {
            authority = providerAuthority
            packageName = context.packageName
            exported = true
        })
        ShadowContentResolver.registerProviderInternal(providerAuthority, provider)
        val picker = ActivityResultContracts.OpenDocumentTree()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, picker.createIntent(context, null).action)
        val picked = requireNotNull(picker.parseResult(Activity.RESULT_OK, Intent().setData(tree)))
        val project = tmp.newFolder("game")
        project.resolve("assets/monsters").mkdirs()
        val imported = WorkspaceFolderImport.copyIntoWorkspace(
            context.contentResolver, picked, project.toPath(), "assets/monsters", check = {}, beforePublish = {},
        )
        assertEquals("cave_fang", imported)
        assertArrayEquals(asset, project.resolve("assets/monsters/cave_fang/01_idle/ภาพ.png").readBytes())
        assertFalse(project.resolve("attachments").exists())
    }
}
